package pe.edu.pitagoras.sga.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import pe.edu.pitagoras.sga.dao.interfaces.IAuditoriaDAO;
import pe.edu.pitagoras.sga.dao.interfaces.IRespaldoDAO;
import pe.edu.pitagoras.sga.exception.AccesoDatosException;
import pe.edu.pitagoras.sga.exception.AccesoDenegadoException;
import pe.edu.pitagoras.sga.model.auth.Rol;
import pe.edu.pitagoras.sga.model.auth.Sesion;
import pe.edu.pitagoras.sga.model.gestion.EstadoOperacion;

/** Notificación activa del Plan de Monitoreo: avisos al director según el estado del servidor. */
class AlertasOperacionTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 9, 8, 0);
    private static final EstadoOperacion MONITOREO_OK = monitoreo(AHORA.minusHours(1), "OK");
    private static final EstadoOperacion PRUEBA_OK = restauracion(AHORA.minusDays(10), "OK");

    private static EstadoOperacion monitoreo(LocalDateTime cuando, String estado) {
        return new EstadoOperacion(cuando, "MONITOREO", estado, "1 indicador(es) fuera de umbral; el primero: Horas desde el último respaldo = 250.5.");
    }

    private static EstadoOperacion restauracion(LocalDateTime cuando, String estado) {
        return new EstadoOperacion(cuando, "RESTAURACION", estado, "Error: No hay copias .bak en D:\\Respaldos\\SGA");
    }

    @Test
    void todoEnOrden_sinAvisos() {
        assertTrue(AlertasOperacion.mensajes(MONITOREO_OK, PRUEBA_OK, AHORA).isEmpty());
    }

    @Test
    void sinRegistrosDeMonitoreo_avisaRevisarLaTarea() {
        List<String> avisos = AlertasOperacion.mensajes(null, PRUEBA_OK, AHORA);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("SGA - Monitoreo"));
    }

    @Test
    void monitoreoDetenidoMasDe26Horas_avisaDesdeCuando() {
        List<String> avisos = AlertasOperacion.mensajes(monitoreo(AHORA.minusHours(27), "OK"), PRUEBA_OK, AHORA);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("no se ejecuta desde el 08/12/2026 05:00"));
    }

    @Test
    void nocheSinMonitoreo_noEsAlerta() {
        // De 19:00 a 07:00 la tarea no corre: 13 h sin registro es lo normal.
        assertTrue(AlertasOperacion.mensajes(monitoreo(AHORA.minusHours(13), "OK"), PRUEBA_OK, AHORA).isEmpty());
    }

    @Test
    void monitoreoEnAlerta_muestraElIndicador() {
        List<String> avisos = AlertasOperacion.mensajes(monitoreo(AHORA.minusHours(1), "ALERTA"), PRUEBA_OK, AHORA);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("ALERTA"));
        assertTrue(avisos.get(0).contains("Horas desde el último respaldo"));
    }

    @Test
    void sinPruebaDeRestauracion_loRecuerda() {
        List<String> avisos = AlertasOperacion.mensajes(MONITOREO_OK, null, AHORA);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("08_prueba_restauracion.ps1"));
    }

    @Test
    void pruebaDeRestauracionFallida_muestraLaCausa() {
        List<String> avisos = AlertasOperacion.mensajes(MONITOREO_OK, restauracion(AHORA.minusDays(1), "CRITICO"), AHORA);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("falló: Error: No hay copias"));
    }

    @Test
    void pruebaDeRestauracionVencida_pideRepetirla() {
        List<String> avisos = AlertasOperacion.mensajes(MONITOREO_OK, restauracion(AHORA.minusDays(101), "OK"), AHORA);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("trimestral"));
    }

    @Test
    void sinTablaDeEstado_noInterrumpeAlDirector() {
        IRespaldoDAO respaldo = mock(IRespaldoDAO.class);
        when(respaldo.ultimoEstado("MONITOREO"))
                .thenThrow(new AccesoDatosException("No se pudo consultar", new SQLException("Invalid object name")));
        AuditoriaService service = new AuditoriaService(mock(IAuditoriaDAO.class), respaldo, "");
        assertTrue(service.alertasOperacion(new Sesion(1, "director", Rol.DIRECTOR, null)).isEmpty());
    }

    @Test
    void soloElDirectorRecibeLosAvisos() {
        IRespaldoDAO respaldo = mock(IRespaldoDAO.class);
        when(respaldo.ultimoEstado("MONITOREO")).thenReturn(Optional.empty());
        AuditoriaService service = new AuditoriaService(mock(IAuditoriaDAO.class), respaldo, "");
        Sesion docente = new Sesion(3, "docente01", Rol.DOCENTE, null);
        assertThrows(AccesoDenegadoException.class, () -> service.alertasOperacion(docente));
    }
}
