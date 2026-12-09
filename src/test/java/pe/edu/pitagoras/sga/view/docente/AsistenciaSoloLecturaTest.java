package pe.edu.pitagoras.sga.view.docente;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import pe.edu.pitagoras.sga.model.academico.Periodo;

/**
 * Observación 8 de la Tabla 22: la asistencia de un bimestre cerrado se muestra en solo lectura
 * al abrirla, en lugar de avisar recién al guardar.
 */
class AsistenciaSoloLecturaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);
    private static final List<Periodo> PERIODOS = List.of(
            new Periodo(1, 2026, 1, LocalDate.of(2026, 3, 16), LocalDate.of(2026, 5, 15), true, null, "director"),
            new Periodo(4, 2026, 4, LocalDate.of(2026, 10, 19), LocalDate.of(2026, 12, 18), false, null, null));

    @Test
    void bimestreAbierto_permiteEditar() {
        assertNull(PnlRegistroAsistencia.motivoSoloLectura(HOY, PERIODOS, HOY));
    }

    @Test
    void bimestreCerrado_quedaEnSoloLectura() {
        String motivo = PnlRegistroAsistencia.motivoSoloLectura(LocalDate.of(2026, 4, 24), PERIODOS, HOY);
        assertTrue(motivo.contains("Bimestre 1 - 2026 está cerrado"), motivo);
    }

    @Test
    void fechaFutura_quedaEnSoloLectura() {
        assertTrue(PnlRegistroAsistencia.motivoSoloLectura(HOY.plusDays(1), PERIODOS, HOY).startsWith("Fecha futura"));
    }

    @Test
    void fechaFueraDeLosBimestres_quedaEnSoloLectura() {
        assertTrue(PnlRegistroAsistencia.motivoSoloLectura(LocalDate.of(2026, 7, 1), PERIODOS, HOY)
                .contains("fuera de los bimestres"));
    }
}
