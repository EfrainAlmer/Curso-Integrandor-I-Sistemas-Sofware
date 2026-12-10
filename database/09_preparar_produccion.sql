/* =====================================================================
   Preparación de la base para PRODUCCIÓN (Plan de Despliegue, condición previa).
   01_bd_gestion_academica.sql carga datos ficticios y cuentas con una clave de prueba
   conocida. Este script los elimina y deja una sola cuenta de director con una clave
   temporal aleatoria que debe cambiarse en el primer ingreso.

   NO lo ejecute directamente: use 09_preparar_produccion.ps1, que hace antes una copia
   de seguridad, genera la clave temporal y pasa estas variables de sqlcmd:
     USUARIO_DIRECTOR  usuario de la cuenta del director (p. ej. director)
     HASH_DIRECTOR     hash BCrypt de la clave temporal (nunca la clave)
     CONFIRMACION      debe ser BORRAR_DATOS_DE_PRUEBA
     BASE_DATOS        BD_GestionAcademica_Pitagoras (o una copia restaurada para probar el script)

   Se conservan: roles, turnos, grados, secciones, áreas y competencias (estructura del
   colegio). Se eliminan: usuarios, docentes, alumnos, carga académica, periodos, notas,
   asistencia, conclusiones, bitácoras, historial de copias y estado de la operación.
   ===================================================================== */
:on error exit
-- sqlcmd abre la sesión con QUOTED_IDENTIFIER OFF; los índices filtrados exigen ON (error 1934)
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
SET NOCOUNT ON;
SET XACT_ABORT ON;
USE [$(BASE_DATOS)];
GO
IF N'$(CONFIRMACION)' <> N'BORRAR_DATOS_DE_PRUEBA'
    THROW 50001, 'Falta la confirmación: no se borró nada.', 1;
IF LEN(N'$(HASH_DIRECTOR)') <> 60 OR LEFT(N'$(HASH_DIRECTOR)', 7) <> N'$2b$12$'
    THROW 50002, 'El hash del director no es un BCrypt de costo 12: no se borró nada.', 1;
IF N'$(USUARIO_DIRECTOR)' LIKE N'%[^a-z0-9._]%' OR LEN(N'$(USUARIO_DIRECTOR)') NOT BETWEEN 4 AND 30
    THROW 50003, 'Usuario no válido (4 a 30 caracteres: minúsculas, números, punto o guion bajo).', 1;
GO
BEGIN TRANSACTION;

DELETE FROM dbo.Nota;
DELETE FROM dbo.ConclusionDescriptiva;
DELETE FROM dbo.DetalleRendimiento;
DELETE FROM dbo.Asistencia;
DELETE FROM dbo.Evaluacion;
DELETE FROM dbo.CursoSeccion;
DELETE FROM dbo.DocenteArea;
DELETE FROM dbo.Alumno;
DELETE FROM dbo.Docente;
DELETE FROM dbo.Periodo;
DELETE FROM dbo.Auditoria;
DELETE FROM dbo.CopiaSeguridad;
DELETE FROM dbo.IntentoAcceso;
IF OBJECT_ID(N'dbo.EstadoOperacion', N'U') IS NOT NULL
    DELETE FROM dbo.EstadoOperacion;
DELETE FROM dbo.Usuario;

-- Los identificadores vuelven a empezar en 1
DBCC CHECKIDENT ('dbo.Evaluacion', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.CursoSeccion', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.Alumno', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.Docente', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.Periodo', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.Auditoria', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.CopiaSeguridad', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.IntentoAcceso', RESEED, 0) WITH NO_INFOMSGS;
DBCC CHECKIDENT ('dbo.Usuario', RESEED, 0) WITH NO_INFOMSGS;

-- Única cuenta: director con clave temporal; el sistema exige cambiarla al ingresar
INSERT INTO dbo.Usuario (Username, PasswordHash, RolId, DebeCambiarPassword)
SELECT N'$(USUARIO_DIRECTOR)', N'$(HASH_DIRECTOR)', RolId, 1
FROM dbo.Rol WHERE Nombre = 'DIRECTOR';

INSERT INTO dbo.Auditoria (Tabla, ClavePrimaria, UsuarioId, ValorNuevo, Accion)
SELECT 'Usuario', CAST(UsuarioId AS VARCHAR(20)), UsuarioId,
       'Base preparada para producción: datos de prueba eliminados', 'CONFIGURAR'
FROM dbo.Usuario WHERE Username = N'$(USUARIO_DIRECTOR)';

COMMIT TRANSACTION;
GO
-- Resumen para el operador
SELECT (SELECT COUNT(*) FROM dbo.Usuario)      AS Usuarios,
       (SELECT COUNT(*) FROM dbo.Alumno)       AS Alumnos,
       (SELECT COUNT(*) FROM dbo.Nota)         AS Notas,
       (SELECT COUNT(*) FROM dbo.Asistencia)   AS Asistencias,
       (SELECT COUNT(*) FROM dbo.Seccion)      AS Secciones,
       (SELECT COUNT(*) FROM dbo.Competencia)  AS Competencias;
GO
