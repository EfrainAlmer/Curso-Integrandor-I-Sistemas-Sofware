package pe.edu.pitagoras.sga.view.principal;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import pe.edu.pitagoras.sga.config.Aplicacion;
import pe.edu.pitagoras.sga.controller.ApoderadoController;
import pe.edu.pitagoras.sga.controller.DirectorController;
import pe.edu.pitagoras.sga.controller.DocenteController;
import pe.edu.pitagoras.sga.model.auth.Rol;
import pe.edu.pitagoras.sga.model.auth.Sesion;
import pe.edu.pitagoras.sga.view.apoderado.PnlAsistenciaApoderado;
import pe.edu.pitagoras.sga.view.apoderado.PnlLibreta;
import pe.edu.pitagoras.sga.view.apoderado.PnlNotasApoderado;
import pe.edu.pitagoras.sga.view.auth.CambiarClaveDialog;
import pe.edu.pitagoras.sga.view.auth.DialogoReingreso;
import pe.edu.pitagoras.sga.view.auth.LoginFrame;
import pe.edu.pitagoras.sga.view.comun.Mensajes;
import pe.edu.pitagoras.sga.view.comun.PanelModulo;
import pe.edu.pitagoras.sga.view.comun.Tarea;
import pe.edu.pitagoras.sga.view.comun.Tema;
import pe.edu.pitagoras.sga.view.comun.VigilanteInactividad;
import pe.edu.pitagoras.sga.view.director.PnlAuditoriaRespaldo;
import pe.edu.pitagoras.sga.view.director.PnlCargaAcademica;
import pe.edu.pitagoras.sga.view.director.PnlConfigAcademica;
import pe.edu.pitagoras.sga.view.director.PnlDashboard;
import pe.edu.pitagoras.sga.view.director.PnlInscripcion;
import pe.edu.pitagoras.sga.view.director.PnlPeriodos;
import pe.edu.pitagoras.sga.view.director.PnlReportes;
import pe.edu.pitagoras.sga.view.director.PnlUsuarios;
import pe.edu.pitagoras.sga.view.docente.ConCargaSeleccionable;
import pe.edu.pitagoras.sga.view.docente.PnlMiCarga;
import pe.edu.pitagoras.sga.view.docente.PnlRegistroAsistencia;
import pe.edu.pitagoras.sga.view.docente.PnlRegistroNotas;
import pe.edu.pitagoras.sga.view.docente.PnlReportesDocente;

/**
 * Ventana principal con barra lateral. El menú se arma según el rol de la sesión (RF01, RNF03):
 * cada perfil ve solo sus módulos. Los paneles se crean la primera vez que se abren.
 */
public class FrmPrincipal extends JFrame {

    private final transient Aplicacion app;
    private final transient Sesion sesion;
    private final CardLayout tarjetas = new CardLayout();
    private final JPanel contenedor = new JPanel(tarjetas);
    private final JPanel menu = new JPanel();
    private final JPanel avisos = new JPanel();
    private final Map<String, ItemMenu> items = new LinkedHashMap<>();
    private final Map<String, Supplier<PanelModulo>> fabricas = new LinkedHashMap<>();
    private final Map<String, PanelModulo> paneles = new LinkedHashMap<>();
    private String actual;
    private transient VigilanteInactividad vigilante;

    public FrmPrincipal(Aplicacion app, Sesion sesion) {
        this.app = app;
        this.sesion = sesion;
        setTitle("Gestión Académica - Colegio Pitágoras");
        setSize(1366, 800);
        setMinimumSize(new Dimension(1150, 680));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (puedeSalirDelModulo()) {
                    vigilante.detener();
                    dispose();
                    System.exit(0);
                }
            }
        });

        setLayout(new BorderLayout());
        add(crearBarraLateral(), BorderLayout.WEST);
        contenedor.setBackground(Tema.FONDO);
        JPanel centro = new JPanel(new BorderLayout());
        avisos.setLayout(new BoxLayout(avisos, BoxLayout.Y_AXIS));
        avisos.setBackground(Tema.FONDO);
        centro.add(avisos, BorderLayout.NORTH);
        centro.add(contenedor, BorderLayout.CENTER);
        add(centro, BorderLayout.CENTER);
        add(crearBarraEstado(), BorderLayout.SOUTH);

        registrarModulos();
        abrir(fabricas.keySet().iterator().next());
        vigilante = new VigilanteInactividad(app.minutosInactividad(), this::bloquearPorInactividad);
        vigilante.iniciar();
        if (sesion.getRol() == Rol.DIRECTOR) {
            Tarea.ejecutar(this, () -> app.directorController(sesion).alertasOperacion(), this::mostrarAvisos);
        }
    }

    /**
     * Notificación activa del Plan de Monitoreo: si el monitoreo del servidor detectó un
     * problema, dejó de ejecutarse o falta la prueba de restauración, el director lo ve
     * apenas inicia sesión, sin tener que abrir el Visor de eventos del servidor.
     */
    private void mostrarAvisos(List<String> mensajes) {
        for (String mensaje : mensajes) {
            JPanel fila = new JPanel(new BorderLayout(8, 0));
            fila.setBackground(Tema.ALERTA_SUAVE);
            fila.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, Tema.BORDE),
                    BorderFactory.createEmptyBorder(2, 8, 2, 8)));
            fila.add(Tema.aviso("<html><div style='width:760px'><b>Servidor:</b> " + mensaje + "</div></html>", Tema.ALERTA_SUAVE, Tema.ALERTA),
                    BorderLayout.CENTER);
            JButton cerrar = Tema.botonSecundario("Entendido");
            cerrar.addActionListener(e -> {
                avisos.remove(fila);
                avisos.revalidate();
                avisos.repaint();
            });
            fila.add(cerrar, BorderLayout.EAST);
            fila.setMaximumSize(new Dimension(Integer.MAX_VALUE, fila.getPreferredSize().height));
            avisos.add(fila);
        }
        avisos.revalidate();
        avisos.repaint();
    }

    /**
     * PT-11: oculta el contenido y pide la contraseña de nuevo. Al desbloquear, el usuario sigue
     * donde estaba, con sus cambios sin guardar; si elige salir, vuelve al inicio de sesión.
     */
    private void bloquearPorInactividad() {
        vigilante.pausar();
        contenedor.setVisible(false);
        menu.setVisible(false);
        avisos.setVisible(false);
        org.slf4j.LoggerFactory.getLogger(FrmPrincipal.class)
                .info("Sesión bloqueada por inactividad: usuario={}", sesion.getUsername());
        DialogoReingreso dialogo = new DialogoReingreso(this, app.authController(), sesion.getUsername(),
                app.minutosInactividad());
        dialogo.setVisible(true);
        if (dialogo.isDesbloqueado()) {
            contenedor.setVisible(true);
            menu.setVisible(true);
            avisos.setVisible(true);
            vigilante.reanudar();
        } else {
            vigilante.detener();
            dispose();
            new LoginFrame(app).setVisible(true);
        }
    }

    private void registrarModulos() {
        switch (sesion.getRol()) {
            case DIRECTOR -> {
                DirectorController c = app.directorController(sesion);
                modulo("Panel de indicadores", () -> new PnlDashboard(c));
                modulo("Usuarios", () -> new PnlUsuarios(c));
                modulo("Inscripción de alumnos", () -> new PnlInscripcion(c));
                modulo("Configuración académica", () -> new PnlConfigAcademica(c));
                modulo("Carga académica", () -> new PnlCargaAcademica(c));
                modulo("Periodos", () -> new PnlPeriodos(c));
                modulo("Reportes y exportación", () -> new PnlReportes(c));
                modulo("Auditoría y respaldo", () -> new PnlAuditoriaRespaldo(c));
            }
            case DOCENTE -> {
                DocenteController c = app.docenteController(sesion);
                modulo("Mi carga académica", () -> new PnlMiCarga(c, this::abrirConCarga));
                modulo("Calificaciones", () -> new PnlRegistroNotas(c));
                modulo("Asistencia", () -> new PnlRegistroAsistencia(c));
                modulo("Reportes", () -> new PnlReportesDocente(c));
            }
            case APODERADO -> {
                ApoderadoController c = app.apoderadoController(sesion);
                modulo("Calificaciones", () -> new PnlNotasApoderado(c));
                modulo("Asistencia", () -> new PnlAsistenciaApoderado(c));
                modulo("Libreta de notas", () -> new PnlLibreta(c));
            }
        }
        menu.add(new ItemMenu("Cambiar contraseña", this::cambiarClave));
        menu.add(new ItemMenu("Cerrar sesión", this::cerrarSesion));
        menu.add(Box.createVerticalGlue());
    }

    private void modulo(String nombre, Supplier<PanelModulo> fabrica) {
        ItemMenu item = new ItemMenu(nombre, () -> abrir(nombre));
        items.put(nombre, item);
        fabricas.put(nombre, fabrica);
        menu.add(item);
    }

    private void abrir(String nombre) {
        if (nombre.equals(actual) || !puedeSalirDelModulo()) {
            return;
        }
        PanelModulo panel = paneles.computeIfAbsent(nombre, n -> {
            PanelModulo p = fabricas.get(n).get();
            contenedor.add(p, n);
            return p;
        });
        actual = nombre;
        items.forEach((n, item) -> item.setActivo(n.equals(nombre)));
        tarjetas.show(contenedor, nombre);
        panel.mostrar();
    }

    /** Abre Asistencia o Calificaciones con la sección elegida en Mi carga académica. */
    private void abrirConCarga(String nombre, pe.edu.pitagoras.sga.model.academico.CargaAcademica carga) {
        abrir(nombre);
        if (nombre.equals(actual) && paneles.get(nombre) instanceof ConCargaSeleccionable destino) {
            destino.seleccionarCarga(carga);
        }
    }

    /** Alerta de cambios sin guardar (RF13) antes de cambiar de módulo o salir. */
    private boolean puedeSalirDelModulo() {
        PanelModulo p = actual == null ? null : paneles.get(actual);
        return p == null || !p.tieneCambiosSinGuardar()
                || Mensajes.confirmar(this, "Hay cambios sin guardar en \"" + actual + "\".\n¿Desea descartarlos?");
    }

    private final JLabel lblPersona = new JLabel(" ");

    private JComponent crearBarraLateral() {
        JPanel barra = new JPanel(new BorderLayout());
        barra.setBackground(Tema.MARINO);
        barra.setPreferredSize(new Dimension(250, 0));
        JPanel cab = new JPanel();
        cab.setOpaque(false);
        cab.setLayout(new BoxLayout(cab, BoxLayout.Y_AXIS));
        cab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x34507A)),
                BorderFactory.createEmptyBorder(20, 22, 18, 16)));
        JLabel colegio = new JLabel("Colegio Pitágoras");
        colegio.setForeground(Color.WHITE);
        colegio.setFont(colegio.getFont().deriveFont(Font.BOLD, 18f));
        javax.swing.ImageIcon escudo = Tema.escudo(56);
        if (escudo != null) {
            JLabel logo = new JLabel(escudo);
            logo.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
            cab.add(logo);
        }
        JLabel rol = new JLabel(textoRol(sesion.getRol()));
        rol.setForeground(new Color(0xB8C7DB));
        rol.setFont(rol.getFont().deriveFont(13f));
        lblPersona.setForeground(new Color(0xB8C7DB));
        lblPersona.setFont(lblPersona.getFont().deriveFont(12f));
        cab.add(colegio);
        cab.add(Box.createVerticalStrut(4));
        cab.add(rol);
        cab.add(Box.createVerticalStrut(2));
        cab.add(lblPersona);
        menu.setOpaque(false);
        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        menu.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        barra.add(cab, BorderLayout.NORTH);
        barra.add(menu, BorderLayout.CENTER);
        // El nombre real se consulta en segundo plano para no demorar la apertura.
        Tarea.ejecutar(this, () -> app.nombreParaMostrar(sesion), n -> lblPersona.setText(n.contains(" (") ? n.substring(0, n.indexOf(" (")) : n));
        return barra;
    }

    /** Barra de estado inferior, típica de una aplicación de escritorio. */
    private JComponent crearBarraEstado() {
        JPanel estado = new JPanel(new BorderLayout());
        estado.setBackground(Color.WHITE);
        estado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Tema.BORDE),
                BorderFactory.createEmptyBorder(5, 14, 5, 14)));
        JLabel izq = Tema.subtitulo("Conectado a la base de datos del colegio (red local)  ·  Usuario: "
                + sesion.getUsername());
        JLabel der = Tema.subtitulo("Sistema de Gestión Académica v1.0  ·  "
                + java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        estado.add(izq, BorderLayout.WEST);
        estado.add(der, BorderLayout.EAST);
        return estado;
    }

    private static String textoRol(Rol rol) {
        return switch (rol) {
            case DIRECTOR -> "Director / Coordinador";
            case DOCENTE -> "Docente";
            case APODERADO -> "Alumno / Apoderado";
        };
    }

    private void cambiarClave() {
        new CambiarClaveDialog(this, app.authController(), sesion, false).setVisible(true);
    }

    private void cerrarSesion() {
        if (puedeSalirDelModulo() && Mensajes.confirmar(this, "¿Desea cerrar la sesión?")) {
            vigilante.detener();
            dispose();
            new LoginFrame(app).setVisible(true);
        }
    }
}
