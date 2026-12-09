package pe.edu.pitagoras.sga.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import pe.edu.pitagoras.sga.model.gestion.EstadoOperacion;

/**
 * Notificación activa del Plan de Monitoreo: traduce el último estado de las tareas del
 * servidor en avisos para el director. Así una alerta no depende de que alguien abra el
 * Visor de eventos de Windows.
 */
public final class AlertasOperacion {

    /** El monitoreo corre cada hora de 07:00 a 19:00; 26 h sin registro indica que se detuvo. */
    static final long MAX_HORAS_SIN_MONITOREO = 26;
    /** La prueba de restauración es trimestral (cada 13 semanas = 91 días) más un margen. */
    static final long MAX_DIAS_SIN_PRUEBA = 100;
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private AlertasOperacion() {
    }

    /**
     * @param monitoreo    último registro de 05_monitoreo_sga.ps1 o {@code null} si no hay.
     * @param restauracion último registro de 08_prueba_restauracion.ps1 o {@code null} si no hay.
     * @return avisos para el director; vacío si todo está en orden.
     */
    public static List<String> mensajes(EstadoOperacion monitoreo, EstadoOperacion restauracion, LocalDateTime ahora) {
        List<String> avisos = new ArrayList<>();
        if (monitoreo == null) {
            avisos.add("No hay registros del monitoreo automático del servidor. Verifique la tarea «SGA - Monitoreo».");
        } else if (Duration.between(monitoreo.fechaHora(), ahora).toHours() >= MAX_HORAS_SIN_MONITOREO) {
            avisos.add("El monitoreo automático no se ejecuta desde el " + monitoreo.fechaHora().format(FORMATO)
                    + ". Verifique que el servidor esté encendido y la tarea «SGA - Monitoreo».");
        } else if (!"OK".equals(monitoreo.estado())) {
            avisos.add("Monitoreo del " + monitoreo.fechaHora().format(FORMATO) + " en estado " + monitoreo.estado()
                    + ": " + monitoreo.resumen() + " Avise al encargado del servidor.");
        }
        if (restauracion == null) {
            avisos.add("Aún no se ha probado restaurar una copia de seguridad. Ejecute 08_prueba_restauracion.ps1.");
        } else if (!"OK".equals(restauracion.estado())) {
            avisos.add("La prueba de restauración del " + restauracion.fechaHora().format(FORMATO) + " falló: "
                    + restauracion.resumen());
        } else if (Duration.between(restauracion.fechaHora(), ahora).toDays() > MAX_DIAS_SIN_PRUEBA) {
            avisos.add("La última prueba de restauración fue el " + restauracion.fechaHora().format(FORMATO)
                    + "; corresponde repetirla (trimestral).");
        }
        return avisos;
    }
}
