package pe.edu.pitagoras.sga.config;

import com.google.common.base.Preconditions;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pe.edu.pitagoras.sga.exception.AccesoDatosException;

/**
 * Punto único de acceso a SQL Server. Mantiene un pool HikariCP pequeño
 * (máximo 3 conexiones por estación, RNF05). Los DAO piden la conexión con
 * try-with-resources y al cerrarla vuelve al pool.
 */
public final class ConexionBD {

    private static final Logger LOG = LoggerFactory.getLogger(ConexionBD.class);
    private static final int MAX_CONEXIONES = 3;
    private static final long TIMEOUT_POR_DEFECTO_MS = 3000;

    private static HikariDataSource pool;
    private static AppConfig configuracion;

    private ConexionBD() {
    }

    /**
     * Crea el pool. Se llama una sola vez desde Main.
     *
     * @param config configuración con db.url, db.user y db.password.
     * @throws AccesoDatosException si no se puede conectar a la base de datos.
     */
    public static synchronized void iniciar(AppConfig config) {
        if (pool != null) {
            return;
        }
        HikariConfig hc = crearConfiguracion(config);
        try {
            pool = new HikariDataSource(hc);
        } catch (RuntimeException e) {
            // Nunca se registra la contraseña, solo el motivo técnico.
            throw new AccesoDatosException("No se pudo conectar a la base de datos. "
                    + "Verifique que SQL Server esté encendido y revise config.properties.", e);
        }
        configuracion = config;
        LOG.info("Pool de conexiones iniciado (máximo {} conexiones, espera {} ms)", MAX_CONEXIONES,
                hc.getConnectionTimeout());
    }

    /**
     * Arma la configuración del pool. Los tiempos de espera se pueden ajustar en
     * config.properties sin recompilar (observación 11 de las pruebas, red con latencia):
     * <ul>
     *   <li>{@code db.timeoutConexionMs}: espera máxima para obtener una conexión (por defecto 3000).</li>
     *   <li>{@code db.keepaliveMs}: cada cuánto se prueba una conexión inactiva para que la red
     *       no la cierre; 0 lo desactiva (por defecto). Mínimo 30000 si se activa.</li>
     * </ul>
     *
     * @param config configuración con db.url, db.user y db.password.
     * @return la configuración lista para crear el pool.
     * @throws IllegalStateException si un tiempo no es un número válido.
     */
    static HikariConfig crearConfiguracion(AppConfig config) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.obtener("db.url"));
        hc.setUsername(config.obtener("db.user"));
        hc.setPassword(config.obtener("db.password"));
        hc.setMaximumPoolSize(MAX_CONEXIONES);
        hc.setMinimumIdle(1);
        hc.setConnectionTimeout(leerMilisegundos(config, "db.timeoutConexionMs", TIMEOUT_POR_DEFECTO_MS, 250));
        long keepalive = leerMilisegundos(config, "db.keepaliveMs", 0, 0);
        if (keepalive > 0 && keepalive < 30_000) {
            throw new IllegalStateException("db.keepaliveMs debe ser 0 o al menos 30000 ms");
        }
        hc.setKeepaliveTime(keepalive);
        hc.setPoolName("sga-pool");
        return hc;
    }

    private static long leerMilisegundos(AppConfig config, String clave, long defecto, long minimo) {
        String texto = config.obtenerOpcional(clave, String.valueOf(defecto));
        long valor;
        try {
            valor = Long.parseLong(texto);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(clave + " debe ser un número entero de milisegundos", e);
        }
        if (valor < minimo) {
            throw new IllegalStateException(clave + " debe ser al menos " + minimo + " ms");
        }
        return valor;
    }

    /**
     * @return una conexión del pool; quien la pide debe cerrarla (try-with-resources).
     * @throws AccesoDatosException si el pool no responde.
     */
    public static Connection getConexion() {
        Preconditions.checkState(pool != null, "ConexionBD.iniciar() no fue llamado");
        try {
            return pool.getConnection();
        } catch (SQLException e) {
            throw new AccesoDatosException("No se pudo obtener una conexión a la base de datos", e);
        }
    }

    /**
     * Conexión directa (fuera del pool) a la base master del mismo servidor. Solo la usa
     * la restauración de copias, que no puede ejecutarse conectada a la base que se reemplaza.
     */
    public static Connection abrirConexionMaster() throws SQLException {
        Preconditions.checkState(configuracion != null, "ConexionBD.iniciar() no fue llamado");
        String url = configuracion.obtener("db.url")
                .replaceAll("(?i)databaseName=[^;]*", "databaseName=master");
        return DriverManager.getConnection(url, configuracion.obtener("db.user"),
                configuracion.obtener("db.password"));
    }

    /** Descarta las conexiones abiertas del pool (antes y después de restaurar una copia). */
    public static void liberarConexiones() {
        if (pool != null && pool.getHikariPoolMXBean() != null) {
            pool.getHikariPoolMXBean().softEvictConnections();
        }
    }

    /** Cierra el pool al salir de la aplicación. */
    public static synchronized void cerrar() {
        if (pool != null) {
            pool.close();
            pool = null;
            LOG.info("Pool de conexiones cerrado");
        }
    }
}
