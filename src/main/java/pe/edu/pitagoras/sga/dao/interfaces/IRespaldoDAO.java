package pe.edu.pitagoras.sga.dao.interfaces;

import java.util.List;
import java.util.Optional;
import pe.edu.pitagoras.sga.model.gestion.CopiaSeguridad;
import pe.edu.pitagoras.sga.model.gestion.EstadoOperacion;

/** Copias de seguridad de la base de datos (RF10). */
public interface IRespaldoDAO {

    List<CopiaSeguridad> listar();

    /**
     * Ejecuta BACKUP DATABASE en el servidor y registra el resultado.
     *
     * @param carpeta carpeta del servidor donde se guarda el .bak.
     * @return la copia registrada.
     */
    CopiaSeguridad generar(String carpeta, int usuarioId);

    /** Restaura un .bak del servidor sobre la base actual (desconecta a todos los usuarios). */
    void restaurar(String ruta, int usuarioId);

    /**
     * Último resultado registrado por los scripts del servidor (tabla EstadoOperacion).
     *
     * @param tipo MONITOREO o RESTAURACION.
     */
    Optional<EstadoOperacion> ultimoEstado(String tipo);
}
