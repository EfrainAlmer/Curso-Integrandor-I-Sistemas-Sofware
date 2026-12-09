package pe.edu.pitagoras.sga.view.auth;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import net.miginfocom.swing.MigLayout;
import pe.edu.pitagoras.sga.controller.AuthController;
import pe.edu.pitagoras.sga.view.comun.Tarea;
import pe.edu.pitagoras.sga.view.comun.Tema;

/**
 * Pantalla bloqueada por inactividad (PT-11): pide de nuevo la contraseña del mismo usuario y
 * conserva el trabajo sin guardar. La verificación pasa por el inicio de sesión normal, así que
 * los intentos fallidos cuentan para el bloqueo de la cuenta.
 */
public class DialogoReingreso extends JDialog {

    private final JPasswordField txtClave = new JPasswordField();
    private boolean desbloqueado;

    public DialogoReingreso(Window padre, AuthController controller, String username, int minutos) {
        super(padre, "Sesión bloqueada", ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        JPanel p = new JPanel(new MigLayout("insets 24, wrap, fillx", "[340!]"));
        p.setBackground(Tema.BLANCO);
        p.add(Tema.seccion("Sesión bloqueada por inactividad"));
        p.add(Tema.subtitulo("<html>No hubo actividad durante " + minutos + " minutos.<br>Usuario: " + username
                + "<br>Ingrese su contraseña para continuar donde se quedó.</html>"), "gapbottom 12");
        txtClave.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Contraseña");
        txtClave.putClientProperty(FlatClientProperties.STYLE, "showRevealButton:true");
        p.add(txtClave, "growx, h 40!");
        JButton desbloquear = Tema.botonPrimario("Desbloquear");
        JButton salir = Tema.botonSecundario("Cerrar sesión");
        p.add(desbloquear, "split 2, growx, h 40!");
        p.add(salir, "growx, h 40!");
        p.add(Tema.subtitulo("Si cierra la sesión, se pierden los cambios sin guardar."));
        setContentPane(p);
        getRootPane().setDefaultButton(desbloquear);

        salir.addActionListener(e -> dispose());
        desbloquear.addActionListener(e -> {
            char[] clave = txtClave.getPassword();
            txtClave.setText("");
            desbloquear.setEnabled(false);
            Tarea.ejecutar(this, () -> controller.iniciarSesion(username, clave), r -> {
                desbloqueado = true;
                dispose();
            }, () -> desbloquear.setEnabled(true));
        });
        pack();
        setResizable(false);
        setLocationRelativeTo(padre);
    }

    public boolean isDesbloqueado() {
        return desbloqueado;
    }
}
