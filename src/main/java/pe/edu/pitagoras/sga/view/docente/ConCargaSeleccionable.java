package pe.edu.pitagoras.sga.view.docente;

import pe.edu.pitagoras.sga.model.academico.CargaAcademica;

/**
 * Módulo del docente que puede abrirse con una sección y un área ya elegidas desde
 * "Mi carga académica" (hallazgo de la prueba de usabilidad: 2 de 3 participantes dudaron al
 * ubicar Asistencia).
 */
public interface ConCargaSeleccionable {

    /** Selecciona la carga; si el módulo aún está cargando sus datos, la aplica al terminar. */
    void seleccionarCarga(CargaAcademica carga);
}
