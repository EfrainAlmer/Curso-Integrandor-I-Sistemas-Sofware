/* =====================================================================
   Estado de la operación (Plan de Monitoreo y Plan de Mantenimiento, S16-S17).
   Notificación activa: 05_monitoreo_sga.ps1 y 08_prueba_restauracion.ps1 escriben aquí
   su resultado y el SGA lo muestra al director al iniciar sesión. Así una alerta no
   depende de que alguien abra el Visor de eventos del servidor.
   Ejecutar DESPUÉS de 04, conectado como ADMINISTRADOR (autenticación de Windows).
   Se puede ejecutar varias veces sin efectos adicionales.
   ===================================================================== */
USE BD_GestionAcademica_Pitagoras;
GO
IF OBJECT_ID(N'dbo.EstadoOperacion', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.EstadoOperacion (
        EstadoId  INT IDENTITY(1,1) CONSTRAINT PK_EstadoOperacion PRIMARY KEY,
        FechaHora DATETIME2(0)  NOT NULL CONSTRAINT DF_EstadoOperacion_Fecha DEFAULT SYSDATETIME(),
        Equipo    NVARCHAR(64)  NOT NULL,
        Tipo      VARCHAR(15)   NOT NULL CONSTRAINT CK_EstadoOperacion_Tipo
                                CHECK (Tipo IN ('MONITOREO', 'RESTAURACION')),
        Estado    VARCHAR(10)   NOT NULL CONSTRAINT CK_EstadoOperacion_Estado
                                CHECK (Estado IN ('OK', 'ALERTA', 'CRITICO')),
        Resumen   NVARCHAR(400) NOT NULL
    );
    CREATE INDEX IX_EstadoOperacion_Tipo_Fecha ON dbo.EstadoOperacion (Tipo, FechaHora DESC);
END
GO
/* La aplicación solo lee este estado: lo escriben los scripts del servidor con la
   cuenta de Windows de las tareas programadas (mínimo privilegio). */
DENY INSERT, UPDATE, DELETE ON dbo.EstadoOperacion TO sga_app;
GO
