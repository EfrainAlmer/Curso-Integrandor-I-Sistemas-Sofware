package pe.edu.pitagoras.sga.view.comun;

import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import javax.swing.Timer;

/**
 * Detecta la inactividad del usuario (sin teclado ni mouse) y avisa al vencer el plazo
 * (prueba de penetración PT-11: una sesión abandonada quedaba abierta sin límite).
 * Con 0 minutos queda desactivado.
 */
public final class VigilanteInactividad {

    private static final long EVENTOS = AWTEvent.KEY_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK
            | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.MOUSE_WHEEL_EVENT_MASK;

    private final int minutos;
    private final Timer timer;
    private final AWTEventListener oyente;
    private boolean activo;

    /**
     * @param minutos  minutos sin actividad antes de avisar (0 = desactivado).
     * @param alVencer acción que se ejecuta en el hilo de Swing al vencer el plazo.
     */
    public VigilanteInactividad(int minutos, Runnable alVencer) {
        this.minutos = minutos;
        this.timer = new Timer(Math.max(minutos, 1) * 60_000, e -> alVencer.run());
        this.timer.setRepeats(false);
        this.oyente = e -> {
            if (activo) {
                timer.restart();
            }
        };
    }

    /** Empieza a contar; cualquier tecla o movimiento del mouse reinicia el plazo. */
    public void iniciar() {
        if (minutos <= 0) {
            return;
        }
        Toolkit.getDefaultToolkit().addAWTEventListener(oyente, EVENTOS);
        activo = true;
        timer.restart();
    }

    /** Deja de contar mientras la pantalla está bloqueada. */
    public void pausar() {
        activo = false;
        timer.stop();
    }

    /** Vuelve a contar después de desbloquear. */
    public void reanudar() {
        if (minutos > 0) {
            activo = true;
            timer.restart();
        }
    }

    /** Libera el oyente global al cerrar la sesión. */
    public void detener() {
        pausar();
        Toolkit.getDefaultToolkit().removeAWTEventListener(oyente);
    }
}
