<#
======================================================================
 Monitoreo del SGA (Semana 16, Plan de Monitoreo)
 Revisa el servidor de base de datos y deja:
   - un reporte legible:       <Carpeta>\reportes\monitoreo_AAAAMMDD_HHMM.txt
   - el histórico de KPIs:     <Carpeta>\historico_kpi.csv   (para ver tendencias)
   - la copia de la bitácora:  <Carpeta>\bitacora\Auditoria_AAAAMM.csv e IntentoAcceso_AAAAMM.csv
     (una restauración ya no puede borrar la historia: observación 6 de la Tabla 22)
   - una alerta en el Visor de eventos (Aplicación, origen SGA_Monitoreo) si algo falla.
   - el estado general en la tabla EstadoOperacion (script 07): el SGA lo muestra al
     director al iniciar sesión (notificación activa).
   - un panel dashboard.html con la tendencia de los últimos 30 días (se abre en el navegador).
 Código de salida: 0 = todo OK, 1 = alerta, 2 = crítico.

 Uso (PowerShell como administrador, con una cuenta de Windows con acceso a SQL Server):
   powershell -ExecutionPolicy Bypass -File 05_monitoreo_sga.ps1
   powershell -ExecutionPolicy Bypass -File 05_monitoreo_sga.ps1 -Integridad   # semanal: DBCC CHECKDB
 Lo programa 06_programar_tareas.ps1 (equivalente de un cron job en Windows).
======================================================================
#>
param(
    [string]$Servidor = "localhost,1433",
    [string]$BaseDatos = "BD_GestionAcademica_Pitagoras",
    [string]$Servicio = 'MSSQL$SQLEXPRESS',
    [string]$Carpeta = "C:\SGA\monitoreo",
    [int]$UmbralRespuestaMs = 2000,       # RNF05
    [double]$UmbralDiscoLibreGB = 5,
    [double]$LimiteDatosGB = 10,          # límite de datos de SQL Server Express
    [int]$MaxHorasSinRespaldo = 26,       # respaldo diario + 2 h de margen
    [int]$MaxFallidos24h = 20,
    [int]$UmbralCpuPct = 85,              # promedio de 5 muestras de 1 s
    [int]$UmbralMemoriaPct = 90,
    [string]$CarpetaLogs = "C:\SGA\app\logs",   # logs de la aplicación en este equipo
    [switch]$Integridad
)

$ErrorActionPreference = "Stop"
$inicio = Get-Date
$sello = $inicio.ToString("yyyyMMdd_HHmm")
foreach ($d in @($Carpeta, "$Carpeta\reportes", "$Carpeta\bitacora")) {
    if (-not (Test-Path $d)) { New-Item -ItemType Directory -Path $d | Out-Null }
}
$resultados = New-Object System.Collections.Generic.List[object]

function Registrar([string]$indicador, $valor, [string]$umbral, [string]$estado, [string]$detalle) {
    $resultados.Add([pscustomobject]@{
        Indicador = $indicador; Valor = $valor; Umbral = $umbral; Estado = $estado; Detalle = $detalle })
}

$cadena = "Server=$Servidor;Database=$BaseDatos;Integrated Security=True;Encrypt=True;" +
          "TrustServerCertificate=True;Connect Timeout=10"

function Consultar([string]$sql) {
    $cn = New-Object System.Data.SqlClient.SqlConnection $cadena
    try {
        $cn.Open()
        $cmd = $cn.CreateCommand()
        $cmd.CommandText = $sql
        $cmd.CommandTimeout = 600
        $tabla = New-Object System.Data.DataTable
        $tabla.Load($cmd.ExecuteReader())
        return , $tabla
    } finally {
        $cn.Dispose()
    }
}

function Ejecutar([string]$sql, [hashtable]$parametros) {
    $cn = New-Object System.Data.SqlClient.SqlConnection $cadena
    try {
        $cn.Open()
        $cmd = $cn.CreateCommand()
        $cmd.CommandText = $sql
        foreach ($k in $parametros.Keys) { $null = $cmd.Parameters.AddWithValue($k, $parametros[$k]) }
        return $cmd.ExecuteNonQuery()
    } finally {
        $cn.Dispose()
    }
}

# 1. Servicio de SQL Server ------------------------------------------------
try {
    $svc = Get-Service -Name $Servicio
    $estado = if ($svc.Status -eq "Running") { "OK" } else { "CRITICO" }
    Registrar "Servicio SQL Server" $svc.Status "Running" $estado $Servicio
} catch {
    Registrar "Servicio SQL Server" "No encontrado" "Running" "CRITICO" $_.Exception.Message
}

# 1b. CPU y memoria del servidor (S16: métricas de infraestructura) --------
try {
    $muestras = 1..5 | ForEach-Object {
        (Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'").PercentProcessorTime
        Start-Sleep -Seconds 1
    }
    $cpu = [math]::Round(($muestras | Measure-Object -Average).Average, 0)
    $estado = if ($cpu -le $UmbralCpuPct) { "OK" } else { "ALERTA" }
    Registrar "Uso de CPU (%)" $cpu "<= $UmbralCpuPct" $estado "Promedio de 5 muestras de 1 s"

    $so = Get-CimInstance Win32_OperatingSystem
    $memPct = [math]::Round(100 * (1 - $so.FreePhysicalMemory / $so.TotalVisibleMemorySize), 0)
    $sqlMB = 0
    $proc = Get-Process -Name sqlservr -ErrorAction SilentlyContinue
    if ($proc) { $sqlMB = [math]::Round(($proc | Measure-Object WorkingSet64 -Sum).Sum / 1MB, 0) }
    $estado = if ($memPct -le $UmbralMemoriaPct) { "OK" } else { "ALERTA" }
    Registrar "Uso de memoria (%)" $memPct "<= $UmbralMemoriaPct" $estado "SQL Server usa $sqlMB MB"
} catch {
    Registrar "Uso de CPU y memoria" "-" "-" "ALERTA" ("No se pudo medir: " + $_.Exception.Message)
}

# 2. Conexión y tiempo de respuesta ----------------------------------------
$conectado = $false
try {
    $reloj = [System.Diagnostics.Stopwatch]::StartNew()
    $null = Consultar "SELECT COUNT(*) FROM dbo.Usuario"
    $reloj.Stop()
    $ms = [int]$reloj.ElapsedMilliseconds
    $conectado = $true
    $estado = if ($ms -le $UmbralRespuestaMs) { "OK" } else { "ALERTA" }
    Registrar "Tiempo de respuesta de la BD (ms)" $ms "<= $UmbralRespuestaMs" $estado "Conexión con autenticación de Windows"
} catch {
    Registrar "Conexión a la base de datos" "Falló" "Conecta" "CRITICO" $_.Exception.Message
}

if ($conectado) {
    # 3. Tamaño de datos y espacio en disco ----------------------------------
    $t = Consultar ("SELECT CAST(SUM(CASE WHEN type = 0 THEN size END) * 8.0 / 1048576 AS decimal(10,3)) AS DatosGB, " +
        "LEFT(MAX(CASE WHEN type = 0 THEN physical_name END), 1) AS Unidad FROM sys.master_files " +
        "WHERE database_id = DB_ID('$BaseDatos')")
    $datosGB = [double]$t.Rows[0].DatosGB
    $unidad = [string]$t.Rows[0].Unidad
    $pct = [math]::Round(100 * $datosGB / $LimiteDatosGB, 1)
    $estado = if ($pct -lt 80) { "OK" } else { "ALERTA" }
    Registrar "Tamaño de datos (GB)" $datosGB "< 80 % de $LimiteDatosGB GB" $estado "$pct % del límite de SQL Server Express"

    $disco = Get-CimInstance Win32_LogicalDisk -Filter "DeviceID='${unidad}:'"
    $libreGB = [math]::Round($disco.FreeSpace / 1GB, 1)
    $estado = if ($libreGB -ge $UmbralDiscoLibreGB) { "OK" } else { "ALERTA" }
    Registrar "Espacio libre en ${unidad}: (GB)" $libreGB ">= $UmbralDiscoLibreGB" $estado "Unidad de los archivos de datos"

    # 4. Antigüedad del último respaldo completo ------------------------------
    $t = Consultar ("SELECT MAX(backup_finish_date) AS Ultimo FROM msdb.dbo.backupset " +
        "WHERE database_name = '$BaseDatos' AND type = 'D'")
    if ($t.Rows[0].Ultimo -is [DBNull]) {
        Registrar "Horas desde el último respaldo" "Sin respaldos" "<= $MaxHorasSinRespaldo" "CRITICO" "msdb no registra copias completas"
    } else {
        $ultimo = [datetime]$t.Rows[0].Ultimo
        $horas = [math]::Round(((Get-Date) - $ultimo).TotalHours, 1)
        $estado = if ($horas -le $MaxHorasSinRespaldo) { "OK" } else { "ALERTA" }
        Registrar "Horas desde el último respaldo" $horas "<= $MaxHorasSinRespaldo" $estado ("Último: " + $ultimo.ToString("dd/MM/yyyy HH:mm"))
    }

    # 5. Seguridad: intentos de acceso de las últimas 24 horas ----------------
    $t = Consultar ("SELECT SUM(CASE WHEN Resultado = 'EXITOSO' THEN 1 ELSE 0 END) AS Exitosos, " +
        "SUM(CASE WHEN Resultado = 'FALLIDO' THEN 1 ELSE 0 END) AS Fallidos, " +
        "SUM(CASE WHEN Resultado = 'BLOQUEADO' THEN 1 ELSE 0 END) AS Bloqueados " +
        "FROM dbo.IntentoAcceso WHERE Fecha >= DATEADD(HOUR, -24, SYSDATETIME())")
    $exitosos = if ($t.Rows[0].Exitosos -is [DBNull]) { 0 } else { [int]$t.Rows[0].Exitosos }
    $fallidos = if ($t.Rows[0].Fallidos -is [DBNull]) { 0 } else { [int]$t.Rows[0].Fallidos }
    $bloq = if ($t.Rows[0].Bloqueados -is [DBNull]) { 0 } else { [int]$t.Rows[0].Bloqueados }
    $estado = if ($fallidos -le $MaxFallidos24h) { "OK" } else { "ALERTA" }
    Registrar "Inicios de sesión fallidos (24 h)" $fallidos "<= $MaxFallidos24h" $estado "Exitosos: $exitosos; rechazados por bloqueo: $bloq"

    $t = Consultar "SELECT Username, BloqueadoHasta FROM dbo.Usuario WHERE BloqueadoHasta > SYSDATETIME()"
    $lista = ($t.Rows | ForEach-Object { $_.Username + " hasta " + ([datetime]$_.BloqueadoHasta).ToString("HH:mm") }) -join ", "
    $estado = if ($t.Rows.Count -eq 0) { "OK" } else { "ALERTA" }
    Registrar "Cuentas bloqueadas ahora" $t.Rows.Count "0" $estado $lista

    # 6. Actividad registrada en la bitácora (24 h) ----------------------------
    $t = Consultar "SELECT COUNT(*) AS N FROM dbo.Auditoria WHERE FechaCambio >= DATEADD(HOUR, -24, SYSDATETIME())"
    Registrar "Cambios en la bitácora (24 h)" ([int]$t.Rows[0].N) "Informativo" "OK" "Notas, asistencia y configuración"

    # 7. Copia externa de la bitácora (no se pierde con una restauración) -----
    $mes = $inicio.ToString("yyyyMM")
    $marca = "$Carpeta\bitacora\ultima_exportacion.txt"
    $desde = if (Test-Path $marca) { Get-Content $marca -Raw } else { "1900-01-01T00:00:00" }
    $hasta = $inicio.ToString("yyyy-MM-ddTHH:mm:ss")
    $aud = Consultar ("SELECT a.AuditoriaId, a.FechaCambio, u.Username, a.Accion, a.Tabla, a.ClavePrimaria, " +
        "a.ValorAnterior, a.ValorNuevo FROM dbo.Auditoria a JOIN dbo.Usuario u ON u.UsuarioId = a.UsuarioId " +
        "WHERE a.FechaCambio > '$($desde.Trim())' AND a.FechaCambio <= '$hasta' ORDER BY a.AuditoriaId")
    $acc = Consultar ("SELECT IntentoId, Fecha, Username, Resultado FROM dbo.IntentoAcceso " +
        "WHERE Fecha > '$($desde.Trim())' AND Fecha <= '$hasta' ORDER BY IntentoId")
    $columnasAud = 'AuditoriaId', 'FechaCambio', 'Username', 'Accion', 'Tabla', 'ClavePrimaria', 'ValorAnterior', 'ValorNuevo'
    $aud.Rows | Select-Object $columnasAud |
        Export-Csv "$Carpeta\bitacora\Auditoria_$mes.csv" -Append -NoTypeInformation -Encoding UTF8 -Delimiter ";"
    $acc.Rows | Select-Object 'IntentoId', 'Fecha', 'Username', 'Resultado' |
        Export-Csv "$Carpeta\bitacora\IntentoAcceso_$mes.csv" -Append -NoTypeInformation -Encoding UTF8 -Delimiter ";"
    Set-Content -Path $marca -Value $hasta
    Registrar "Bitácora copiada fuera de la BD" ($aud.Rows.Count + $acc.Rows.Count) "Informativo" "OK" "Desde $($desde.Trim())"

    # 8. Integridad física de la base de datos (semanal) ----------------------
    if ($Integridad) {
        try {
            $t = Consultar "DBCC CHECKDB ([$BaseDatos]) WITH NO_INFOMSGS, ALL_ERRORMSGS"
            $estado = if ($t.Rows.Count -eq 0) { "OK" } else { "CRITICO" }
            Registrar "Integridad (DBCC CHECKDB)" $t.Rows.Count "0 errores" $estado "Revisión semanal"
        } catch {
            Registrar "Integridad (DBCC CHECKDB)" "Error" "0 errores" "CRITICO" $_.Exception.Message
        }
    }
}

# 9. Errores registrados por la aplicación (24 h) --------------------------
# Logback escribe "AAAA-MM-DD HH:MM:SS NIVEL clase - mensaje" en logs/sga.log y rota a diario.
if (Test-Path $CarpetaLogs) {
    $desde = $inicio.AddHours(-24)
    $errores = @(Get-ChildItem -Path $CarpetaLogs -Filter "sga*.log" |
        Where-Object { $_.LastWriteTime -ge $desde } |
        ForEach-Object { Get-Content -Path $_.FullName -Encoding UTF8 } |
        Where-Object { $_ -match '^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}) ERROR ' -and
            [datetime]::ParseExact($Matches[1], 'yyyy-MM-dd HH:mm:ss', $null) -ge $desde })
    $estado = if ($errores.Count -eq 0) { "OK" } else { "ALERTA" }
    $detalle = if ($errores.Count -eq 0) { "Sin errores en $CarpetaLogs" } else {
        $t = $errores[-1]; if ($t.Length -gt 110) { $t = $t.Substring(0, 110) + "..." }; "Último: $t" }
    Registrar "Errores en el log de la aplicación (24 h)" $errores.Count "<= 0" $estado $detalle
} else {
    Registrar "Errores en el log de la aplicación (24 h)" "-" "<= 0" "OK" "Este equipo no tiene logs del SGA ($CarpetaLogs)"
}

# Reporte, histórico y alerta ---------------------------------------------
$peor = if ($resultados.Estado -contains "CRITICO") { "CRITICO" } elseif ($resultados.Estado -contains "ALERTA") { "ALERTA" } else { "OK" }
$nl = [Environment]::NewLine
$tabla = $resultados | Format-Table Indicador, Valor, Umbral, Estado, Detalle -AutoSize -Wrap | Out-String -Width 200
$texto = "Monitoreo SGA - " + $inicio.ToString("dd/MM/yyyy HH:mm") + " - equipo " + $env:COMPUTERNAME + $nl +
         "Estado general: $peor" + $nl + $tabla
$archivo = "$Carpeta\reportes\monitoreo_$sello.txt"
Set-Content -Path $archivo -Value $texto -Encoding UTF8
$resultados | Select-Object @{n = 'Fecha'; e = { $inicio.ToString("yyyy-MM-dd HH:mm") } }, Indicador, Valor, Umbral, Estado |
    Export-Csv "$Carpeta\historico_kpi.csv" -Append -NoTypeInformation -Encoding UTF8 -Delimiter ";"

# Panel de monitoreo (S16: visualización): últimos 30 días del histórico en un HTML sin dependencias
try {
    $limite = $inicio.AddDays(-30).ToString("yyyy-MM-dd HH:mm")
    $hist = @(Import-Csv "$Carpeta\historico_kpi.csv" -Delimiter ";" -Encoding UTF8 | Where-Object { $_.Fecha -ge $limite })
    $json = (ConvertTo-Json -InputObject $hist -Compress).Replace("</", "<\/")
    $plantilla = Get-Content -Raw -Encoding UTF8 "$PSScriptRoot\dashboard_plantilla.html"
    $html = $plantilla.Replace("/*DATOS*/[]", $json).Replace("/*GENERADO*/", $inicio.ToString("dd/MM/yyyy HH:mm"))
    Set-Content -Path "$Carpeta\dashboard.html" -Value $html -Encoding UTF8
    $texto += "Panel: $Carpeta\dashboard.html" + $nl
} catch {
    Write-Warning "No se pudo generar el panel de monitoreo: $($_.Exception.Message)"
}
Write-Output $texto

if ($peor -ne "OK") {
    $primero = $resultados | Where-Object { $_.Estado -ne "OK" } | Select-Object -First 1
    $n = @($resultados | Where-Object { $_.Estado -ne "OK" }).Count
    $tipo = if ($peor -eq "CRITICO") { "ERROR" } else { "WARNING" }
    $mensaje = "SGA $peor - $n indicador(es) fuera de umbral; el primero: $($primero.Indicador) = $($primero.Valor). Ver $archivo"
    & eventcreate /T $tipo /ID 501 /L APPLICATION /SO SGA_Monitoreo /D $mensaje 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Warning "No se pudo escribir la alerta en el Visor de eventos: ejecute PowerShell como administrador."
    }
}
# Notificación activa: el SGA muestra este estado al director al iniciar sesión
if ($conectado) {
    $resumen = if ($peor -eq "OK") { "Todos los indicadores dentro de su umbral." } else {
        $fuera = @($resultados | Where-Object { $_.Estado -ne "OK" })
        "$($fuera.Count) indicador(es) fuera de umbral; el primero: $($fuera[0].Indicador) = $($fuera[0].Valor)." }
    try {
        $null = Ejecutar ("INSERT INTO dbo.EstadoOperacion (Equipo, Tipo, Estado, Resumen) " +
            "VALUES (@equipo, 'MONITOREO', @estado, @resumen); " +
            "DELETE FROM dbo.EstadoOperacion WHERE FechaHora < DATEADD(DAY, -365, SYSDATETIME());") `
            @{ '@equipo' = $env:COMPUTERNAME; '@estado' = $peor; '@resumen' = $resumen }
    } catch {
        Write-Warning "No se pudo registrar el estado en EstadoOperacion (¿se ejecutó 07_estado_operacion.sql?): $($_.Exception.Message)"
    }
}
# Reportes de más de 90 días se eliminan (el histórico CSV se conserva)
Get-ChildItem "$Carpeta\reportes\monitoreo_*.txt" | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-90) } | Remove-Item -Force
exit $(if ($peor -eq "CRITICO") { 2 } elseif ($peor -eq "ALERTA") { 1 } else { 0 })
