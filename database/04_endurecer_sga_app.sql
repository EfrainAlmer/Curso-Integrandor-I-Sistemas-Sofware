/* =====================================================================
   Endurecimiento de sga_app (semana 14, hallazgos PT-06 y PT-08).
   Ejecutar DESPUÉS de 02, conectado como ADMINISTRADOR (autenticación de Windows).
   Se puede ejecutar varias veces sin efectos adicionales.
   ===================================================================== */

/* PT-08: la bitácora solo admite inserciones (no repudio, auditabilidad).
   La aplicación nunca modifica ni borra filas de Auditoria ni de IntentoAcceso. */
USE BD_GestionAcademica_Pitagoras;
GO
DENY UPDATE, DELETE ON dbo.Auditoria     TO sga_app;
DENY UPDATE, DELETE ON dbo.IntentoAcceso TO sga_app;
GO

/* PT-06: dbcreator solo hace falta para restaurar una copia desde la aplicación.
   Se retira por defecto (mínimo privilegio); para restaurar, el administrador lo
   concede de forma temporal y lo vuelve a retirar al terminar:
     USE master; ALTER SERVER ROLE dbcreator ADD MEMBER sga_app;   -- antes de restaurar
     USE master; ALTER SERVER ROLE dbcreator DROP MEMBER sga_app;  -- después */
USE master;
GO
IF IS_SRVROLEMEMBER('dbcreator', 'sga_app') = 1
    ALTER SERVER ROLE dbcreator DROP MEMBER sga_app;
GO

/* PT-10: cifrado de las conexiones de sga_app (con el SGA abierto). */
SELECT s.session_id, s.program_name, c.encrypt_option, c.client_net_address
FROM sys.dm_exec_sessions s
JOIN sys.dm_exec_connections c ON c.session_id = s.session_id
WHERE s.login_name = 'sga_app';
GO
