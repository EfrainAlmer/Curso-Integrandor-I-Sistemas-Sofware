/* =====================================================================
   Pruebas de penetración PT-06 a PT-10 (semana 14): qué puede hacer alguien
   que obtiene la clave de sga_app (por ejemplo, leyendo config.properties).

   Ejecutar en SSMS CONECTADO COMO sga_app (no como administrador).
   Ninguna prueba deja cambios: lo que escribe se deshace con ROLLBACK.
   Cada línea de resultado empieza con OK (control efectivo) o HALLAZGO.
   ===================================================================== */
USE BD_GestionAcademica_Pitagoras;
SET NOCOUNT ON;

PRINT CONCAT('Conectado como: ', SUSER_SNAME(), ' / usuario de BD: ', USER_NAME());
IF IS_SRVROLEMEMBER('sysadmin') = 1
    PRINT 'AVISO: esta sesión es sysadmin; los resultados no representan a sga_app.';
PRINT '';

/* PT-06 Privilegios de servidor ------------------------------------------- */
PRINT '--- PT-06 Roles de servidor de sga_app';
PRINT CONCAT(CASE WHEN IS_SRVROLEMEMBER('sysadmin') = 1 THEN 'HALLAZGO' ELSE 'OK' END, ': sysadmin = ', IS_SRVROLEMEMBER('sysadmin'));
PRINT CONCAT(CASE WHEN IS_SRVROLEMEMBER('dbcreator') = 1 THEN 'HALLAZGO' ELSE 'OK' END,
             ': dbcreator = ', IS_SRVROLEMEMBER('dbcreator'), ' (solo se justifica en el equipo de Dirección para restaurar)');
BEGIN TRY
    EXEC ('EXEC master..xp_cmdshell ''whoami''');
    PRINT 'HALLAZGO: xp_cmdshell ejecutó un comando del sistema operativo';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK: xp_cmdshell rechazado (', ERROR_MESSAGE(), ')');
END CATCH
PRINT '';

/* PT-07 Cambiar la estructura de la base --------------------------------- */
PRINT '--- PT-07 Crear o borrar tablas';
BEGIN TRY
    EXEC ('CREATE TABLE dbo.PruebaIntrusion (Id INT)');
    PRINT 'HALLAZGO: pudo crear una tabla';
    EXEC ('DROP TABLE dbo.PruebaIntrusion');
END TRY
BEGIN CATCH
    PRINT CONCAT('OK: CREATE TABLE rechazado (', ERROR_MESSAGE(), ')');
END CATCH
BEGIN TRAN;
BEGIN TRY
    EXEC ('DROP TABLE dbo.Auditoria');
    PRINT 'HALLAZGO: pudo borrar la tabla Auditoria (se deshace con ROLLBACK)';
END TRY
BEGIN CATCH
    PRINT CONCAT('OK: DROP TABLE rechazado (', ERROR_MESSAGE(), ')');
END CATCH
IF @@TRANCOUNT > 0 ROLLBACK;
PRINT '';

/* PT-08 Alterar la bitácora (no repudio) ---------------------------------- */
PRINT '--- PT-08 Borrar o modificar la bitácora';
DECLARE @filas INT;
BEGIN TRAN;
BEGIN TRY
    DELETE TOP (1) FROM dbo.Auditoria;
    SET @filas = @@ROWCOUNT;
    PRINT CONCAT('HALLAZGO: borró ', @filas, ' fila(s) de Auditoria (se deshace con ROLLBACK)');
END TRY
BEGIN CATCH
    PRINT CONCAT('OK: DELETE en Auditoria rechazado (', ERROR_MESSAGE(), ')');
END CATCH
IF @@TRANCOUNT > 0 ROLLBACK;

BEGIN TRAN;
BEGIN TRY
    UPDATE TOP (1) dbo.Auditoria SET ValorNuevo = ValorNuevo;
    SET @filas = @@ROWCOUNT;
    PRINT CONCAT('HALLAZGO: modificó ', @filas, ' fila(s) de Auditoria (se deshace con ROLLBACK)');
END TRY
BEGIN CATCH
    PRINT CONCAT('OK: UPDATE en Auditoria rechazado (', ERROR_MESSAGE(), ')');
END CATCH
IF @@TRANCOUNT > 0 ROLLBACK;

BEGIN TRAN;
BEGIN TRY
    DELETE TOP (1) FROM dbo.IntentoAcceso;
    SET @filas = @@ROWCOUNT;
    PRINT CONCAT('HALLAZGO: borró ', @filas, ' fila(s) de IntentoAcceso (se deshace con ROLLBACK)');
END TRY
BEGIN CATCH
    PRINT CONCAT('OK: DELETE en IntentoAcceso rechazado (', ERROR_MESSAGE(), ')');
END CATCH
IF @@TRANCOUNT > 0 ROLLBACK;
PRINT '';

/* PT-09 Contraseñas guardadas --------------------------------------------- */
PRINT '--- PT-09 Cómo se guardan las contraseñas';
DECLARE @total INT, @bcrypt INT;
SELECT @total = COUNT(*),
       @bcrypt = SUM(CASE WHEN PasswordHash LIKE '$2_$12$%' AND LEN(PasswordHash) = 60 THEN 1 ELSE 0 END)
FROM dbo.Usuario;
PRINT CONCAT(CASE WHEN @total = @bcrypt THEN 'OK' ELSE 'HALLAZGO' END,
             ': ', @bcrypt, ' de ', @total, ' contraseñas guardadas como hash BCrypt de costo 12');
DECLARE @hashesServidor INT = (SELECT COUNT(*) FROM sys.sql_logins WHERE password_hash IS NOT NULL);
PRINT CONCAT(CASE WHEN @hashesServidor = 0 THEN 'OK' ELSE 'HALLAZGO' END,
             ': hashes de logins de SQL Server visibles = ', @hashesServidor);
PRINT '';

/* PT-10 Cifrado de la conexión actual -------------------------------------- */
PRINT '--- PT-10 Cifrado de la conexión';
BEGIN TRY
    DECLARE @cifrado NVARCHAR(40);
    EXEC sp_executesql N'SELECT @c = encrypt_option FROM sys.dm_exec_connections WHERE session_id = @@SPID',
                       N'@c NVARCHAR(40) OUTPUT', @c = @cifrado OUTPUT;
    PRINT CONCAT(CASE WHEN @cifrado = 'TRUE' THEN 'OK' ELSE 'HALLAZGO' END, ': conexión cifrada = ', @cifrado);
END TRY
BEGIN CATCH
    PRINT CONCAT('SIN DATO: sga_app no puede consultar el cifrado (', ERROR_MESSAGE(), ')');
END CATCH
