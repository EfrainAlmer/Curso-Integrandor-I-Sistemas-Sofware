<#
======================================================================
 Programa las tareas automáticas del SGA en el Programador de tareas de Windows
 (el equivalente de los cron jobs de Linux vistos en la Semana 17).
   SGA - Respaldo diario     todos los días 19:00      03_respaldo_diario.bat
   SGA - Monitoreo           cada hora de 07:00 a 19:00 05_monitoreo_sga.ps1
   SGA - Integridad semanal  domingos 20:00            05_monitoreo_sga.ps1 -Integridad
   SGA - Prueba de restauración  cada 13 semanas, domingo 21:00  08_prueba_restauracion.ps1
 Ejecutar UNA VEZ en el servidor, en PowerShell como administrador:
   powershell -ExecutionPolicy Bypass -File 06_programar_tareas.ps1
 Pide la contraseña de la cuenta de Windows que ejecutará las tareas (debe tener acceso a
 SQL Server con autenticación de Windows). Las tareas corren aunque no haya sesión iniciada.
 Para quitarlas:  Unregister-ScheduledTask -TaskName "SGA - *" -Confirm:$false
======================================================================
#>
param(
    [string]$RutaScripts = $PSScriptRoot,
    [string]$CarpetaRespaldos = "D:\Respaldos\SGA",
    [string]$CarpetaMonitoreo = "C:\SGA\monitoreo"
)
$ErrorActionPreference = "Stop"
$cred = Get-Credential -UserName "$env:USERDOMAIN\$env:USERNAME" -Message "Cuenta que ejecutará las tareas del SGA"
$usuario = $cred.UserName
$clave = $cred.GetNetworkCredential().Password
$ajustes = New-ScheduledTaskSettingsSet -StartWhenAvailable -ExecutionTimeLimit (New-TimeSpan -Hours 1)

function Programar([string]$nombre, [string]$descripcion, $accion, $disparador) {
    Unregister-ScheduledTask -TaskName $nombre -Confirm:$false -ErrorAction SilentlyContinue
    Register-ScheduledTask -TaskName $nombre -Description $descripcion -Action $accion -Trigger $disparador `
        -Settings $ajustes -User $usuario -Password $clave -RunLevel Highest | Out-Null
    Write-Output "Programada: $nombre"
}

$respaldo = New-ScheduledTaskAction -Execute "cmd.exe" `
    -Argument "/c `"`"$RutaScripts\03_respaldo_diario.bat`" `"$CarpetaRespaldos`"`""
Programar "SGA - Respaldo diario" "Copia completa verificada de la BD, conserva 7 (RNF07)" $respaldo `
    (New-ScheduledTaskTrigger -Daily -At "19:00")

$monitoreo = New-ScheduledTaskAction -Execute "powershell.exe" `
    -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$RutaScripts\05_monitoreo_sga.ps1`" -Carpeta `"$CarpetaMonitoreo`""
$cadaHora = New-ScheduledTaskTrigger -Daily -At "07:00"
$cadaHora.Repetition = (New-ScheduledTaskTrigger -Once -At "07:00" -RepetitionInterval (New-TimeSpan -Hours 1) `
    -RepetitionDuration (New-TimeSpan -Hours 12)).Repetition
Programar "SGA - Monitoreo" "KPI del servidor, seguridad y copia de la bitácora (Plan de Monitoreo)" $monitoreo $cadaHora

$integridad = New-ScheduledTaskAction -Execute "powershell.exe" `
    -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$RutaScripts\05_monitoreo_sga.ps1`" -Carpeta `"$CarpetaMonitoreo`" -Integridad"
Programar "SGA - Integridad semanal" "DBCC CHECKDB y monitoreo completo (Plan de Mantenimiento)" $integridad `
    (New-ScheduledTaskTrigger -Weekly -DaysOfWeek Sunday -At "20:00")

$prueba = New-ScheduledTaskAction -Execute "powershell.exe" `
    -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$RutaScripts\08_prueba_restauracion.ps1`" -CarpetaRespaldos `"$CarpetaRespaldos`""
Programar "SGA - Prueba de restauración" "Restaura la última copia en una base de prueba (trimestral, Plan de Mantenimiento)" $prueba `
    (New-ScheduledTaskTrigger -Weekly -WeeksInterval 13 -DaysOfWeek Sunday -At "21:00")

Get-ScheduledTask -TaskName "SGA - *" | Select-Object TaskName, State,
    @{n = 'Próxima ejecución'; e = { (Get-ScheduledTaskInfo $_).NextRunTime } } | Format-Table -AutoSize
