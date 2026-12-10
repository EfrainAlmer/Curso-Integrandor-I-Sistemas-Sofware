package pe.edu.pitagoras.sga.util;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Despliegue: la cuenta del director de producción no usa ninguna clave conocida. */
class PreparacionProduccionTest {

    private static final String CLAVE_DE_PRUEBA = "Pitagoras2026";

    @Test
    void credencial_hashVerificaLaClaveYCumpleLaPolitica() {
        PreparacionProduccion.Credencial c = PreparacionProduccion.nuevaCredencial();
        assertTrue(c.hash().startsWith("$2b$12$"), "BCrypt costo 12, como el resto de cuentas");
        assertTrue(BCryptUtil.verificar(c.clave().toCharArray(), c.hash()));
        assertTrue(c.clave().length() >= 8);
        assertTrue(c.clave().chars().anyMatch(Character::isLetter));
        assertTrue(c.clave().chars().anyMatch(Character::isDigit));
    }

    @Test
    void credencial_esDistintaEnCadaEjecucionYNoEsLaDePrueba() {
        PreparacionProduccion.Credencial a = PreparacionProduccion.nuevaCredencial();
        PreparacionProduccion.Credencial b = PreparacionProduccion.nuevaCredencial();
        assertNotEquals(a.clave(), b.clave());
        assertNotEquals(CLAVE_DE_PRUEBA, a.clave());
        assertTrue(!BCryptUtil.verificar(CLAVE_DE_PRUEBA.toCharArray(), a.hash()));
    }
}
