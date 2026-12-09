package pe.edu.pitagoras.sga.dao.impl;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pe.edu.pitagoras.sga.dao.interfaces.IAuditoriaDAO;
import pe.edu.pitagoras.sga.dao.support.JdbcSupport;
import pe.edu.pitagoras.sga.model.gestion.EventoAuditoria;

/**
 * JDBC de la bitácora (solo lectura: los registros se escriben dentro de cada transacción).
 * El registro afectado se muestra con el nombre del alumno, el área y la competencia en lugar de
 * los identificadores internos (observación 9 de la Tabla 22).
 */
public class AuditoriaDAOImpl extends JdbcSupport implements IAuditoriaDAO {

    private static final Pattern FECHA = Pattern.compile("Fecha=(\\d{4}-\\d{2}-\\d{2})");
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Expresión SQL que extrae el número que sigue a "campo=" en ClavePrimaria, o NULL. */
    private static String numero(String campo) {
        String pos = "CHARINDEX('" + campo + "=', a.ClavePrimaria)";
        int largo = campo.length() + 1;
        return "CASE WHEN " + pos + " > 0 THEN TRY_CAST(SUBSTRING(a.ClavePrimaria, " + pos + " + " + largo
                + ", CHARINDEX(',', a.ClavePrimaria + ',', " + pos + ") - " + pos + " - " + largo + ") AS INT) END";
    }

    @Override
    public List<EventoAuditoria> listar(LocalDate desde, LocalDate hasta, String accion, int limite) {
        String sql = "SELECT a.FechaCambio, u.Username, a.Tabla, a.ClavePrimaria, a.ValorAnterior, a.ValorNuevo, "
                + "a.Accion, al.Apellido + ', ' + al.Nombre AS Alumno, c.Nombre AS Curso, ev.CodigoCompetencia, "
                + "g.Nombre + ' ' + se.Nombre AS Seccion "
                + "FROM Auditoria a JOIN Usuario u ON u.UsuarioId = a.UsuarioId "
                + "OUTER APPLY (SELECT " + numero("AlumnoId") + " AS AlumnoId, " + numero("EvaluacionId")
                + " AS EvaluacionId, " + numero("CursoSeccionId") + " AS CursoSeccionId) k "
                + "LEFT JOIN Alumno al ON al.AlumnoId = k.AlumnoId "
                + "LEFT JOIN Evaluacion ev ON ev.EvaluacionId = k.EvaluacionId "
                + "LEFT JOIN CursoSeccion cs ON cs.CursoSeccionId = COALESCE(ev.CursoSeccionId, k.CursoSeccionId) "
                + "LEFT JOIN Curso c ON c.CursoId = cs.CursoId "
                + "LEFT JOIN Seccion se ON se.SeccionId = cs.SeccionId "
                + "LEFT JOIN Grado g ON g.GradoId = se.GradoId "
                + "WHERE a.FechaCambio >= ? AND a.FechaCambio < ? "
                + (accion == null ? "" : "AND a.Accion = ? ")
                + "ORDER BY a.FechaCambio DESC, a.AuditoriaId DESC "
                + "OFFSET 0 ROWS FETCH NEXT ? ROWS ONLY";
        return consultar(sql, ps -> {
            int i = 1;
            ps.setTimestamp(i++, Timestamp.valueOf(desde.atStartOfDay()));
            ps.setTimestamp(i++, Timestamp.valueOf(hasta.plusDays(1).atStartOfDay()));
            if (accion != null) {
                ps.setString(i++, accion);
            }
            ps.setInt(i, limite);
        }, rs -> new EventoAuditoria(fechaHora(rs, "FechaCambio"), texto(rs, "Username"), texto(rs, "Tabla"),
                describir(texto(rs, "ClavePrimaria"), texto(rs, "Alumno"), texto(rs, "Curso"),
                        texto(rs, "Seccion"), texto(rs, "CodigoCompetencia")),
                texto(rs, "ValorAnterior"), texto(rs, "ValorNuevo"), texto(rs, "Accion")),
                "No se pudo consultar la bitácora");
    }

    /**
     * Texto legible del registro afectado: "Cruz Arias, Abigail · Matemática 1.° A · C2", en una
     * marca de asistencia "Cruz Arias, Abigail · Matemática 1.° A · 27/11/2026" y en el registro de
     * una lista completa "Matemática 1.° A · 05/12/2026". Si no se reconoce, devuelve la clave.
     */
    static String describir(String clave, String alumno, String curso, String seccion, String competencia) {
        if (alumno == null && curso == null) {
            return clave;
        }
        StringBuilder sb = new StringBuilder();
        if (alumno != null) {
            sb.append(alumno);
        }
        if (curso != null) {
            sb.append(sb.length() > 0 ? " · " : "").append(curso);
            if (seccion != null) {
                sb.append(' ').append(seccion);
            }
        }
        if (competencia != null) {
            sb.append(" · C").append(competencia.trim());
        }
        Matcher m = clave == null ? null : FECHA.matcher(clave);
        if (m != null && m.find()) {
            try {
                sb.append(" · ").append(LocalDate.parse(m.group(1)).format(DMY));
            } catch (DateTimeParseException e) {
                sb.append(" · ").append(m.group(1));
            }
        }
        return sb.toString();
    }
}
