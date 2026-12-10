package pe.edu.pitagoras.sga.model.gestion;

import java.time.LocalDateTime;

/**
 * Último resultado de una tarea del servidor (Plan de Monitoreo y Plan de Mantenimiento).
 * Lo escriben 05_monitoreo_sga.ps1 y 08_prueba_restauracion.ps1 en la tabla EstadoOperacion.
 *
 * @param fechaHora cuándo se ejecutó la tarea.
 * @param tipo      MONITOREO o RESTAURACION.
 * @param estado    OK, ALERTA o CRITICO.
 * @param resumen   explicación breve del resultado.
 */
public record EstadoOperacion(LocalDateTime fechaHora, String tipo, String estado, String resumen) {
}
