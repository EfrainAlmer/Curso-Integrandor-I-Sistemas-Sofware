package pe.edu.pitagoras.sga.dao.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Observación 9 de la Tabla 22: la bitácora muestra nombres en lugar de identificadores internos. */
class AuditoriaDescripcionTest {

    @Test
    void nota_muestraAlumnoAreaSeccionYCompetencia() {
        assertEquals("Cruz Arias, Abigail · Matemática 1.° A · C2", AuditoriaDAOImpl.describir(
                "AlumnoId=1, EvaluacionId=961", "Cruz Arias, Abigail", "Matemática", "1.° A", "2"));
    }

    @Test
    void marcaDeAsistencia_muestraLaFechaEnFormatoLocal() {
        assertEquals("Cruz Arias, Abigail · Matemática 1.° A · 27/11/2026", AuditoriaDAOImpl.describir(
                "AlumnoId=1, CursoSeccionId=1, Fecha=2026-11-27", "Cruz Arias, Abigail", "Matemática", "1.° A", null));
    }

    @Test
    void listaCompletaDeAsistencia_muestraAreaSeccionYFecha() {
        assertEquals("Matemática 1.° A · 05/12/2026", AuditoriaDAOImpl.describir(
                "CursoSeccionId=1, Fecha=2026-12-05", null, "Matemática", "1.° A", null));
    }

    @Test
    void registroQueNoEsDeUnAlumnoNiDeUnArea_seMuestraSinCambios() {
        assertEquals("PeriodoId=3", AuditoriaDAOImpl.describir("PeriodoId=3", null, null, null, null));
    }
}
