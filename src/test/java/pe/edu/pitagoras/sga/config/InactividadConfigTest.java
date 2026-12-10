package pe.edu.pitagoras.sga.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** PT-11: minutos de inactividad antes de bloquear la pantalla, leídos de config.properties. */
class InactividadConfigTest {

    private static AppConfig config(String valor) {
        Properties p = new Properties();
        if (valor != null) {
            p.setProperty("sesion.inactividadMin", valor);
        }
        return AppConfig.de(p);
    }

    @Test
    void sinClave_usa10Minutos() {
        assertEquals(10, Aplicacion.leerMinutosInactividad(config(null)));
    }

    @Test
    void ceroDesactivaElBloqueo() {
        assertEquals(0, Aplicacion.leerMinutosInactividad(config("0")));
    }

    @Test
    void aceptaValoresDentroDelRango() {
        assertEquals(15, Aplicacion.leerMinutosInactividad(config(" 15 ")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "121", "diez", "2.5"})
    void valorInvalido_detieneElInicio(String valor) {
        assertThrows(IllegalStateException.class, () -> Aplicacion.leerMinutosInactividad(config(valor)));
    }
}
