package pe.edu.pitagoras.sga.service;

import com.google.common.base.Preconditions;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import pe.edu.pitagoras.sga.dao.interfaces.IAuditoriaDAO;
import pe.edu.pitagoras.sga.dao.interfaces.IRespaldoDAO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pe.edu.pitagoras.sga.exception.AccesoDatosException;
import pe.edu.pitagoras.sga.exception.BusinessException;
import pe.edu.pitagoras.sga.model.auth.Rol;
import pe.edu.pitagoras.sga.model.auth.Sesion;
import pe.edu.pitagoras.sga.model.gestion.CopiaSeguridad;
import pe.edu.pitagoras.sga.model.gestion.EventoAuditoria;

/** Bitácora de auditoría (RF09) y copias de seguridad (RF10). Solo Dirección. */
public class AuditoriaService {

    private static final Logger LOG = LoggerFactory.getLogger(AuditoriaService.class);
    private static final int MAX_EVENTOS = 500;

    private final IAuditoriaDAO auditoriaDAO;
    private final IRespaldoDAO respaldoDAO;
    private final String carpetaRespaldo;

    /**
     * @param carpetaRespaldo carpeta del servidor para los .bak; vacía usa la carpeta por defecto de SQL Server.
     */
    public AuditoriaService(IAuditoriaDAO auditoriaDAO, IRespaldoDAO respaldoDAO, String carpetaRespaldo) {
        this.auditoriaDAO = Preconditions.checkNotNull(auditoriaDAO);
        this.respaldoDAO = Preconditions.checkNotNull(respaldoDAO);
        this.carpetaRespaldo = carpetaRespaldo;
    }

    public List<EventoAuditoria> eventos(Sesion sesion, LocalDate desde, LocalDate hasta, String accion) {
        Permisos.exigir(sesion, Rol.DIRECTOR);
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new BusinessException("Revise el rango de fechas.");
        }
        return auditoriaDAO.listar(desde, hasta, accion, MAX_EVENTOS);
    }

    public List<CopiaSeguridad> copias(Sesion sesion) {
        Permisos.exigir(sesion, Rol.DIRECTOR);
        return respaldoDAO.listar();
    }

    public CopiaSeguridad generarCopia(Sesion sesion) {
        Permisos.exigir(sesion, Rol.DIRECTOR);
        return respaldoDAO.generar(carpetaRespaldo, sesion.getUsuarioId());
    }

    public void restaurar(Sesion sesion, CopiaSeguridad copia) {
        Permisos.exigir(sesion, Rol.DIRECTOR);
        if (copia == null || !"EXITOSO".equals(copia.estado())) {
            throw new BusinessException("Seleccione una copia generada correctamente.");
        }
        respaldoDAO.restaurar(copia.ruta(), sesion.getUsuarioId());
    }

    /**
     * Notificación activa del monitoreo: avisos sobre el estado del servidor para mostrar al
     * director al iniciar sesión. Si la tabla aún no existe (script 07 sin ejecutar) no
     * interrumpe el trabajo: lo deja en el log y no muestra avisos.
     */
    public List<String> alertasOperacion(Sesion sesion) {
        Permisos.exigir(sesion, Rol.DIRECTOR);
        try {
            List<String> avisos = AlertasOperacion.mensajes(respaldoDAO.ultimoEstado("MONITOREO").orElse(null),
                    respaldoDAO.ultimoEstado("RESTAURACION").orElse(null), LocalDateTime.now());
            avisos.forEach(a -> LOG.warn("Aviso de operación mostrado al director: {}", a));
            return avisos;
        } catch (AccesoDatosException e) {
            LOG.warn("No se pudo leer el estado del servidor (¿se ejecutó 07_estado_operacion.sql?)", e);
            return List.of();
        }
    }
}
