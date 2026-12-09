<#
======================================================================
 Prueba de restauración de la última copia de seguridad (Plan de Mantenimiento, 8.4)
 Una copia solo está comprobada cuando se restaura. Este script:
   1. toma la copia .bak más reciente de la carpeta de respaldos,
   2. la restaura en una base de PRUEBA (BD_Prueba_Restauracion): la base en uso no se toca,
   3. verifica su integridad (DBCC CHECKDB) y compara el número de filas con la base en uso,
   4. mide el tiempo total (RTO medido) y elimina la base de prueba,
   5. deja el resultado en <CarpetaRespaldos>\restauracion.log, en la tabla EstadoOperacion
      (el SGA lo muestra al director) y, si falla, en el Visor de eventos (SGA_Respaldo, 503).
 Código de salida: 0 = restauración correcta, 2 = falló.

 Uso (PowerShell como administrador, cuenta de Windows con acceso a SQL Server):
   powershell -ExecutionPolicy Bypass -File 08_prueba_restauracion.ps1 -CarpetaRespaldos C:\SGA\respaldos
 06_programar_tareas.ps1 la programa cada 13 semanas (trimestral).
======================================================================
#>
param(
    [string]$Servidor = "localhost,1433",
    [string]$BaseDatos = "BD_GestionAcademica_Pitagoras",
    [string]$CarpetaRespaldos = "D:\Respaldos\SGA",
    [string]$BasePrueba = "BD_Prueba_Restauracion"
)

$ErrorActionPreference = "Stop"
$inicio = Get-Date
$reloj = [System.Diagnostics.Stopwatch]::StartNew()
$tablas = 'Usuario', 'Alumno', 'CursoSeccion', 'Nota', 'Asistencia', 'Auditoria'

function Cadena([string]$bd) {
    "Server=$Servidor;Database=$bd;Integrated Security=True;Encrypt=True;TrustServerCertificate=True;Connect Timeout=10"
}

function Consultar([string]$bd, [string]$sql, [hashtable]$parametros = @{}) {
    $cn = New-Object System.Data.SqlClient.SqlConnection (Cadena $bd)
    try {
        $cn.Open()
        $cmd = $cn.CreateCommand()
        $cmd.CommandText = $sql
        $cmd.CommandTimeout = 900
        foreach ($k in $parametros.Keys) { $null = $cmd.Parameters.AddWithValue($k, $parametros[$k]) }
        $tabla = New-Object System.Data.DataTable
        $tabla.Load($cmd.ExecuteReader())
        return , $tabla
    } finally {
        $cn.Dispose()
    }
}

function Contar([string]$bd) {
    $r = @{}
    foreach ($t in $tablas) { $r[$t] = [int](Consultar $bd "SELECT COUNT(*) AS N FROM dbo.$t").Rows[0].N }
    return $r
}

function Escapar([string]$texto) { $texto.Replace("'", "''") }

$estado = "OK"
$detalle = New-Object System.Collections.Generic.List[string]
$copia = $null
try {
    # 1. Copia más reciente ---------------------------------------------------
    $copia = Get-ChildItem -Path $CarpetaRespaldos -Filter "$BaseDatos*.bak" -ErrorAction Stop |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $copia) { throw "No hay copias .bak en $CarpetaRespaldos" }
    $ruta = Escapar $copia.FullName
    $cab = (Consultar master "RESTORE HEADERONLY FROM DISK = N'$ruta'").Rows[0]
    $detalle.Add("Copia: $($copia.Name) ($([math]::Round($copia.Length / 1MB, 1)) MB), creada el " +
        ([datetime]$cab.BackupFinishDate).ToString("dd/MM/yyyy HH:mm"))

    # 2. Restaurar en una base de prueba, con archivos propios ----------------
    $carpetaDatos = [string](Consultar master "SELECT CAST(SERVERPROPERTY('InstanceDefaultDataPath') AS nvarchar(260)) AS R").Rows[0].R
    $archivos = Consultar master "RESTORE FILELISTONLY FROM DISK = N'$ruta'"
    $mover = foreach ($f in $archivos.Rows) {
        $ext = if ($f.Type -eq 'L') { '_log.ldf' } else { '.mdf' }
        "MOVE N'$(Escapar $f.LogicalName)' TO N'$(Escapar (Join-Path $carpetaDatos ($BasePrueba + $ext)))'"
    }
    $null = Consultar master ("IF DB_ID(N'$BasePrueba') IS NOT NULL " +
        "BEGIN ALTER DATABASE [$BasePrueba] SET SINGLE_USER WITH ROLLBACK IMMEDIATE; DROP DATABASE [$BasePrueba]; END")
    $t0 = $reloj.Elapsed.TotalSeconds
    $null = Consultar master ("RESTORE DATABASE [$BasePrueba] FROM DISK = N'$ruta' WITH " +
        ($mover -join ', ') + ", CHECKSUM, RECOVERY")
    $detalle.Add("Restauración: $([math]::Round($reloj.Elapsed.TotalSeconds - $t0, 1)) s")

    # 3. Integridad y comparación de filas -----------------------------------
    $errores = Consultar master "DBCC CHECKDB ([$BasePrueba]) WITH NO_INFOMSGS, ALL_ERRORMSGS"
    if ($errores.Rows.Count -gt 0) { $estado = "CRITICO"; $detalle.Add("DBCC CHECKDB: $($errores.Rows.Count) error(es)") }
    else { $detalle.Add("DBCC CHECKDB: sin errores") }
    $prueba = Contar $BasePrueba
    $actual = Contar $BaseDatos
    foreach ($t in $tablas) {
        $detalle.Add(("{0,-13} copia: {1,7}   base en uso: {2,7}" -f $t, $prueba[$t], $actual[$t]))
    }
    if ($prueba['Usuario'] -eq 0 -or $prueba['Alumno'] -eq 0) {
        $estado = "CRITICO"; $detalle.Add("La copia restaurada no tiene usuarios o alumnos.")
    }
} catch {
    $estado = "CRITICO"
    $detalle.Add("Error: $($_.Exception.Message)")
} finally {
    # 4. Eliminar la base de prueba -----------------------------------------
    try {
        $null = Consultar master ("IF DB_ID(N'$BasePrueba') IS NOT NULL " +
            "BEGIN ALTER DATABASE [$BasePrueba] SET SINGLE_USER WITH ROLLBACK IMMEDIATE; DROP DATABASE [$BasePrueba]; END")
    } catch {
        $detalle.Add("No se pudo eliminar $BasePrueba : $($_.Exception.Message)")
    }
}
$reloj.Stop()
$rto = [math]::Round($reloj.Elapsed.TotalSeconds, 1)
$detalle.Add("Tiempo total (RTO medido): $rto s")

# 5. Registro del resultado ---------------------------------------------------
$nl = [Environment]::NewLine
$texto = "Prueba de restauración SGA - " + $inicio.ToString("dd/MM/yyyy HH:mm") + " - equipo " + $env:COMPUTERNAME + $nl +
         "Resultado: $estado" + $nl + (($detalle | ForEach-Object { "  $_" }) -join $nl) + $nl
Write-Output $texto
if (Test-Path $CarpetaRespaldos) { Add-Content -Path "$CarpetaRespaldos\restauracion.log" -Value $texto -Encoding UTF8 }

$resumen = if ($estado -eq "OK") { "Copia $($copia.Name) restaurada y verificada en $rto s." }
           else { ($detalle | Where-Object { $_ -match '^(Error|DBCC CHECKDB: \d|La copia restaurada)' } | Select-Object -First 1) }
if ([string]::IsNullOrWhiteSpace($resumen)) { $resumen = "La prueba de restauración falló; ver restauracion.log." }
try {
    $null = Consultar $BaseDatos ("INSERT INTO dbo.EstadoOperacion (Equipo, Tipo, Estado, Resumen) " +
        "VALUES (@equipo, 'RESTAURACION', @estado, @resumen)") `
        @{ '@equipo' = $env:COMPUTERNAME; '@estado' = $estado; '@resumen' = $resumen.Substring(0, [math]::Min(400, $resumen.Length)) }
} catch {
    Write-Warning "No se pudo registrar el resultado en EstadoOperacion (¿se ejecutó 07_estado_operacion.sql?): $($_.Exception.Message)"
}
if ($estado -ne "OK") {
    & eventcreate /T ERROR /ID 503 /L APPLICATION /SO SGA_Respaldo /D "SGA - La prueba de restauración falló: $resumen" 2>$null | Out-Null
}
exit $(if ($estado -eq "OK") { 0 } else { 2 })
