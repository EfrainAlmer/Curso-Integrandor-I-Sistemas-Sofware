<#
======================================================================
 Preparar la base para PRODUCCIÓN (Plan de Despliegue, condición previa)
 Elimina los datos y las cuentas de prueba que crea 01_bd_gestion_academica.sql (todas con
 una clave conocida) y deja una sola cuenta de director con una clave temporal ALEATORIA,
 que el sistema obliga a cambiar en el primer ingreso.

 Pasos que hace:
   1. pide escribir BORRAR para confirmar,
   2. hace una copia de seguridad con 03_respaldo_diario.bat,
   3. genera la clave temporal con el JAR del SGA y la muestra UNA vez (solo el hash va a la BD),
   4. ejecuta 09_preparar_produccion.sql y muestra el resumen.

 Uso (PowerShell como administrador, en la carpeta database, con el proyecto empaquetado):
   powershell -ExecutionPolicy Bypass -File 09_preparar_produccion.ps1 -CarpetaRespaldos D:\Respaldos\SGA
 Ejecutar UNA sola vez, en la instalación del colegio y antes de registrar datos reales.
 Para probarlo sin tocar la base en uso: restaure una copia como BD_Prueba_Produccion y use
   -BaseDatos BD_Prueba_Produccion
======================================================================
#>
param(
    [string]$Servidor = "localhost,1433",
    [string]$BaseDatos = "BD_GestionAcademica_Pitagoras",
    [string]$UsuarioDirector = "director",   # 03_respaldo_diario.bat registra las copias a nombre de "director"
    [string]$CarpetaRespaldos = "D:\Respaldos\SGA",
    [string]$Jar = "$PSScriptRoot\..\target\sga-1.0-SNAPSHOT.jar"
)
$ErrorActionPreference = "Stop"

if (-not (Test-Path $Jar)) { throw "No se encontró $Jar. Ejecute antes: mvn package" }
Write-Host ""
Write-Host "Se eliminarán TODOS los usuarios, alumnos, docentes, notas, asistencia y bitácoras" -ForegroundColor Yellow
Write-Host "de $BaseDatos en $Servidor. Solo quedará la cuenta '$UsuarioDirector'." -ForegroundColor Yellow
if ((Read-Host "Escriba BORRAR para continuar") -cne "BORRAR") { Write-Host "Cancelado: no se cambió nada."; exit 1 }

# 1. Copia de seguridad previa (permite volver atrás)
& cmd /c "`"$PSScriptRoot\03_respaldo_diario.bat`" `"$CarpetaRespaldos`""
if ($LASTEXITCODE -ne 0) { throw "La copia de seguridad previa falló: no se cambió nada." }

# 2. Clave temporal aleatoria: se muestra en la consola; al archivo solo va el hash
$archivoHash = Join-Path $env:TEMP ("sga_hash_" + [guid]::NewGuid().ToString("N") + ".txt")
try {
    & java -cp $Jar pe.edu.pitagoras.sga.util.PreparacionProduccion $archivoHash
    if ($LASTEXITCODE -ne 0) { throw "No se pudo generar la clave temporal." }
    $hash = (Get-Content -Raw $archivoHash).Trim()
} finally {
    Remove-Item -ErrorAction SilentlyContinue $archivoHash
}

# 3. Limpieza en una sola transacción
& sqlcmd -S $Servidor -E -b -i "$PSScriptRoot\09_preparar_produccion.sql" `
    -v "USUARIO_DIRECTOR=$UsuarioDirector" "HASH_DIRECTOR=$hash" "CONFIRMACION=BORRAR_DATOS_DE_PRUEBA" "BASE_DATOS=$BaseDatos"
if ($LASTEXITCODE -ne 0) { throw "La preparación falló y se revirtió; la base sigue como estaba." }
Write-Host ""
Write-Host "Listo. Ingrese al SGA como '$UsuarioDirector' con la clave temporal mostrada arriba y cámbiela." -ForegroundColor Green
Write-Host "Luego configure periodos, docentes, carga académica y alumnos desde el perfil director." -ForegroundColor Green
