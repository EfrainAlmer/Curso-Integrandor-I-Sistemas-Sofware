package pe.edu.pitagoras.sga.dao.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import pe.edu.pitagoras.sga.exception.BusinessException;

/**
 * Prueba de seguridad (caja blanca) de la ruta de respaldo (RF10, RNF03).
 * BACKUP/RESTORE concatenan la ruta en el SQL, así que la lista blanca debe
 * rechazar cualquier carga de inyección antes de llegar a SQL Server.
 */
class RespaldoRutaSeguraTest {

    @ParameterizedTest(name = "ruta válida: {0}")
    @ValueSource(strings = {
        "D:\\Respaldos\\SGA\\BD_GestionAcademica_Pitagoras_20261126_190000.bak",
        "C:\\Program Files\\Microsoft SQL Server\\Backup\\sga.bak"
    })
    void rutaValida_seAcepta(String ruta) {
        assertDoesNotThrow(() -> RespaldoDAOImpl.validarRuta(ruta));
    }

    @ParameterizedTest(name = "inyección rechazada: {0}")
    @ValueSource(strings = {
        "D:\\x.bak'; DROP DATABASE BD_GestionAcademica_Pitagoras; --",
        "D:\\x.bak' WITH INIT; EXEC xp_cmdshell 'dir'; --",
        "D:\\x.bak\" OR 1=1",
        "D:\\..\\..\\Windows\\System32\\x.bak"
    })
    void cargaDeInyeccionOTraversal_seRechaza(String ruta) {
        assertThrows(BusinessException.class, () -> RespaldoDAOImpl.validarRuta(ruta));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rutaVacia_seRechaza(String ruta) {
        assertThrows(BusinessException.class, () -> RespaldoDAOImpl.validarRuta(ruta));
    }
}
