@echo off
REM ======================================================================
REM  Respaldo diario automatico de BD_GestionAcademica_Pitagoras (RNF07)
REM  Lo programa 06_programar_tareas.ps1 en el Programador de tareas de Windows.
REM  Uso manual:  03_respaldo_diario.bat [carpeta_de_respaldos]
REM  - Copia completa con CHECKSUM y verificacion (RESTORE VERIFYONLY): una copia
REM    que no se puede leer se informa como FALLIDA (buena practica de la Semana 17).
REM  - Conserva las ultimas 7 copias y borra las mas antiguas.
REM  - Si falla, deja el error en respaldo.log y en el Visor de eventos (SGA_Respaldo).
REM  Requiere sqlcmd (viene con SQL Server) y una carpeta de respaldo,
REM  idealmente en una unidad externa (ver Tabla 9 del informe).
REM ======================================================================
setlocal
set SERVIDOR=localhost
set BD=BD_GestionAcademica_Pitagoras
set CARPETA=D:\Respaldos\SGA
if not "%~1"=="" set CARPETA=%~1

if not exist "%CARPETA%" mkdir "%CARPETA%"
for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd_HHmmss"') do set SELLO=%%i
set ARCHIVO=%CARPETA%\%BD%_%SELLO%.bak

REM -E usa la autenticacion de Windows de la cuenta que ejecuta la tarea
sqlcmd -S %SERVIDOR% -E -b -Q "BACKUP DATABASE [%BD%] TO DISK = N'%ARCHIVO%' WITH INIT, CHECKSUM, NAME = N'Respaldo diario SGA'"
if errorlevel 1 goto error
sqlcmd -S %SERVIDOR% -E -b -Q "RESTORE VERIFYONLY FROM DISK = N'%ARCHIVO%' WITH CHECKSUM"
if errorlevel 1 goto error

sqlcmd -S %SERVIDOR% -E -b -d %BD% -Q "INSERT INTO CopiaSeguridad (Ruta, UsuarioId, Estado) SELECT N'%ARCHIVO%', UsuarioId, 'EXITOSO' FROM Usuario WHERE Username = 'director'"
echo [%date% %time%] OK y verificada %ARCHIVO% >> "%CARPETA%\respaldo.log"

REM Conservar solo las 7 copias mas recientes
powershell -NoProfile -Command "Get-ChildItem '%CARPETA%\*.bak' | Sort-Object LastWriteTime -Descending | Select-Object -Skip 7 | Remove-Item -Force"
endlocal
exit /b 0

:error
echo [%date% %time%] ERROR al generar o verificar %ARCHIVO% >> "%CARPETA%\respaldo.log"
sqlcmd -S %SERVIDOR% -E -d %BD% -Q "INSERT INTO CopiaSeguridad (Ruta, UsuarioId, Estado) SELECT N'%ARCHIVO%', UsuarioId, 'FALLIDO' FROM Usuario WHERE Username = 'director'"
eventcreate /T ERROR /ID 502 /L APPLICATION /SO SGA_Respaldo /D "Fallo el respaldo diario del SGA: %ARCHIVO%. Ver %CARPETA%\respaldo.log" >nul 2>&1
endlocal
exit /b 1
