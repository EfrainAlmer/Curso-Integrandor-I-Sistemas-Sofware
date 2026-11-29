package pe.edu.pitagoras.sga.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.zaxxer.hikari.HikariConfig;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Configuración del pool de conexiones (Semana 14): los tiempos de espera se leen de
 * config.properties y tienen valores por defecto seguros. No abre conexiones reales.
 */
class ConexionBDTest {

    private static AppConfig config(String... claveValor) {
        Properties p = new Properties();
        p.setProperty("db.url", "jdbc:sqlserver://localhost:1433;databaseName=BD_Prueba");
        p.setProperty("db.user", "sga_app");
        p.setProperty("db.password", "clave");
        for (int i = 0; i < claveValor.length; i += 2) {
            p.setProperty(claveValor[i], claveValor[i + 1]);
        }
        return AppConfig.de(p);
    }

    @Test
    void sinPropiedades_usaLosValoresPorDefecto() {
        HikariConfig hc = ConexionBD.crearConfiguracion(config());
        assertEquals(3000, hc.getConnectionTimeout());
        assertEquals(0, hc.getKeepaliveTime());
        assertEquals(3, hc.getMaximumPoolSize());
        assertEquals("sga-pool", hc.getPoolName());
    }

    @Test
    void redLenta_permiteSubirLosTiemposDesdeConfig() {
        HikariConfig hc = ConexionBD.crearConfiguracion(
                config("db.timeoutConexionMs", "10000", "db.keepaliveMs", "60000"));
        assertEquals(10000, hc.getConnectionTimeout());
        assertEquals(60000, hc.getKeepaliveTime());
    }

    @ParameterizedTest(name = "timeout inválido: {0}")
    @ValueSource(strings = {"abc", "-1", "100", "3.5"})
    void timeoutInvalido_seRechazaConMensajeClaro(String valor) {
        assertThrows(IllegalStateException.class,
                () -> ConexionBD.crearConfiguracion(config("db.timeoutConexionMs", valor)));
    }

    @ParameterizedTest(name = "keepalive inválido: {0}")
    @ValueSource(strings = {"1000", "29999", "x"})
    void keepaliveMenorA30Segundos_seRechaza(String valor) {
        assertThrows(IllegalStateException.class,
                () -> ConexionBD.crearConfiguracion(config("db.keepaliveMs", valor)));
    }
}
