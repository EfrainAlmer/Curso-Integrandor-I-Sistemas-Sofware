# Prueba de carga con 20 usuarios (Apache JMeter)

Plan: `SGA_Carga_20_usuarios.jmx`. Ejecuta contra SQL Server las mismas consultas que usan los DAO del SGA.

| Grupo | Usuarios | Flujo por iteración |
|---|---|---|
| Directores | 2 (`director`, `coordinador`) | Inicio de sesión → panel de indicadores (alumnos, carga, notas del bimestre 4) |
| Docentes | 10 (`docente01`…`docente10`) | Inicio de sesión → guardar calificaciones de una carga → consultar asistencia |
| Apoderados | 8 (`apo70000001`…`apo70000008`) | Inicio de sesión → libreta (notas y asistencia del alumno) |

Cada usuario repite su flujo 10 veces, con pausas de 1 a 3 s, y los 20 entran en 10 s.

## Qué mide y qué no

- Mide el tiempo de respuesta de la base de datos con 20 sesiones simultáneas (consultas, bloqueos y escrituras).
- No mide el BCrypt ni el dibujo de pantallas: ocurren en el equipo de cada usuario y no compiten entre sí.
- "Guardar calificaciones" ejecuta un `UPDATE` real que reescribe el mismo valor: genera bloqueos y registro de transacciones sin cambiar datos.
  Solo elige cargas que ya tienen notas en el bimestre 4 (los datos de prueba dejan sin notas las cargas cuyo Id es múltiplo de 3); el primer registro de notas, que es un `INSERT`, no se mide.
- El pool de JMeter abre sus conexiones antes de empezar, igual que el SGA al iniciar; así el tiempo de conexión TLS no se cuenta como tiempo de inicio de sesión.

## Criterio de aceptación (RNF05)

- 0 % de errores.
- Percentil 95 de cada transacción menor que 2000 ms.

## Ejecución

1. Instalar JMeter 5.6.3 (binarios .zip de jmeter.apache.org) y descomprimir, por ejemplo en `C:\apache-jmeter-5.6.3`.
2. Copiar el controlador JDBC a `lib` de JMeter:
   `copy %USERPROFILE%\.m2\repository\com\microsoft\sqlserver\mssql-jdbc\13.4.0.jre11\mssql-jdbc-13.4.0.jre11.jar C:\apache-jmeter-5.6.3\lib\`
3. Desde la carpeta `pruebas\carga` del proyecto (la carpeta `reporte` no debe existir):
   ```
   C:\apache-jmeter-5.6.3\bin\jmeter -n -t SGA_Carga_20_usuarios.jmx -l resultados.jtl -e -o reporte -Jdb.password=CLAVE_DE_sga_app
   ```
4. Abrir `reporte\index.html` y capturar: *Statistics* (APDEX y tabla) y *Response Times Over Time*.

La contraseña se pasa por línea de comandos y no queda guardada en el plan. `resultados.jtl` y `reporte/` están excluidos del repositorio.
