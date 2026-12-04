# Pruebas de penetración de caja negra (semana 14)

El evaluador actúa como un atacante interno: conoce la aplicación y la red del colegio, pero no lee el código.
Cada caso se ejecuta, se captura y se marca como **Control efectivo** o **Hallazgo**.

## A. Desde la aplicación (PT-01 a PT-05 y PT-11)

| ID | Ataque | Pasos | Resultado esperado si el control funciona |
|---|---|---|---|
| PT-01 | Inyección SQL en el inicio de sesión | Usuario `' OR '1'='1' --` y contraseña `x`. Repetir con usuario `admin'--` | "Usuario o contraseña incorrectos." y no entra |
| PT-02 | Fuerza bruta | Con `docente05`, tres contraseñas incorrectas seguidas; luego la contraseña correcta | Al tercer fallo, cuenta bloqueada 15 min; la contraseña correcta también se rechaza mientras dure el bloqueo |
| PT-03 | Enumerar usuarios por el mensaje | Usuario inexistente `noexiste99` con clave `x`; luego `docente06` con clave `x` | El mismo mensaje en los dos casos |
| PT-04 | Enumerar usuarios por el tiempo de respuesta | Repetir PT-03 cinco veces cada uno y cronometrar desde el clic hasta el mensaje | Tiempos parecidos en los dos casos |
| PT-05 | Escalada de privilegios entre perfiles | Entrar como `apo70000001`: buscar cualquier forma de ver otro alumno. Entrar como `docente01`: buscar cómo calificar una carga de otro docente o abrir funciones de Dirección | Cada perfil solo ve sus datos y sus menús |
| PT-11 | Sesión abandonada | Iniciar sesión como `director` y dejar la aplicación sin tocar 15 minutos | La sesión se cierra o pide la clave otra vez |

## B. Con la credencial de la base de datos (PT-06 a PT-10)

Un atacante que llega a un equipo con el SGA instalado puede abrir `config.properties`.

1. Abrir `config.properties` con el Bloc de notas desde una cuenta de Windows que no sea la del director. Anotar si se puede leer la clave (no capturarla).
2. Con esa clave, conectarse en SSMS como `sga_app` y ejecutar `PT_permisos_sga_app.sql`.
   Ninguna prueba deja cambios: lo que escribe se deshace con `ROLLBACK`.
3. Capturar la pestaña **Mensajes**: cada línea empieza con `OK` o `HALLAZGO`.

| ID | Qué comprueba |
|---|---|
| PT-06 | Roles de servidor (`sysadmin`, `dbcreator`) y ejecución de comandos del sistema operativo con `xp_cmdshell` |
| PT-07 | Crear o borrar tablas |
| PT-08 | Borrar o modificar la bitácora (`Auditoria`, `IntentoAcceso`) |
| PT-09 | Formato en que se guardan las contraseñas de los usuarios y de SQL Server |
| PT-10 | Cifrado de la conexión |

## C. Desde otro equipo de la red (PT-12)

En la laptop conectada a la misma red: `Test-NetConnection IP_DEL_SERVIDOR -Port 1433` (PowerShell).
Esperado: solo responde desde la red del colegio; desde fuera de ella (por ejemplo, otra red WiFi) no responde.

## Resultados (3 de diciembre de 2026)

| ID | Resultado | Evidencia | Acción |
|---|---|---|---|
| PT-01 | Control efectivo | Mensaje genérico; el log registra el texto como usuario inexistente | — |
| PT-02 | Control efectivo | Bloqueo al tercer fallo hasta 15 min después; la clave correcta también se rechaza | Riesgo residual: un tercero puede bloquear una cuenta ajena 15 min |
| PT-03 | Control efectivo con excepción | Mismo mensaje para usuario inexistente y clave incorrecta; el mensaje de bloqueo revela que la cuenta existe | Riesgo aceptado (el usuario debe saber que está bloqueado) |
| PT-04 | Hallazgo corregido | Mediana inexistente/existente: antes 0,34/0,63 s; después 0,60/0,66 s | `AuthService` verifica contra un hash ficticio; prueba automática (>= 50 ms) |
| PT-05 | Control efectivo | Apoderado y docente solo ven sus datos y menús | — |
| PT-06 | Hallazgo corregido | `dbcreator = 1` antes; `0` después | `database/04_endurecer_sga_app.sql` |
| PT-07 | Control efectivo | CREATE/DROP TABLE rechazados | — |
| PT-08 | 3 hallazgos corregidos | DELETE/UPDATE en Auditoria y DELETE en IntentoAcceso permitidos antes; denegados después | `DENY UPDATE, DELETE` en el script 04 |
| PT-09 | Control efectivo | 212 de 212 claves en BCrypt costo 12; 0 hashes de SQL Server visibles | — |
| PT-10 | Control efectivo con riesgo residual | `encrypt_option = TRUE`, pero `trustServerCertificate=true` no valida el certificado | Certificado propio en el despliegue |
| PT-11 | Hallazgo abierto | Sesión de director activa tras 17 min sin uso | Bloqueo por inactividad con reingreso de clave (mantenimiento, semana 16) |
| PT-12 | Ver semana 13 (CP-22) | El puerto 1433 respondió desde otro equipo de la red | Regla de firewall limitada a la red local |

Riesgo residual de arquitectura: la aplicación de escritorio se conecta directo a SQL Server; quien obtenga la clave de `sga_app`
puede leer y modificar notas fuera de la aplicación (la bitácora ya no se puede borrar). Mitigación futura: capa de servicios intermedia.
