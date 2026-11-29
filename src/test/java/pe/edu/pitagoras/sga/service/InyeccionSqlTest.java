package pe.edu.pitagoras.sga.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.pitagoras.sga.dao.interfaces.IUsuarioDAO;
import pe.edu.pitagoras.sga.exception.AuthException;
import pe.edu.pitagoras.sga.exception.BusinessException;
import pe.edu.pitagoras.sga.util.Validaciones;

/**
 * Pruebas de seguridad contra inyección SQL (Semana 13, RNF03).
 * Verifican tres barreras: la validación de entradas, el login que trata la
 * entrada como dato y la capa DAO que solo usa PreparedStatement.
 */
@ExtendWith(MockitoExtension.class)
class InyeccionSqlTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-26T15:00:00Z"), ZoneOffset.UTC);

    @Mock
    private IUsuarioDAO dao;
    private AuthService service;

    @BeforeEach
    void crearServicio() {
        service = new AuthService(dao, RELOJ);
    }

    // ---------- 1. Login: la carga de inyección no da acceso ----------

    @ParameterizedTest(name = "login con \"{0}\" no ingresa")
    @ValueSource(strings = {
        "' OR '1'='1' --",
        "admin'--",
        "director' OR 1=1; --",
        "'; DROP TABLE Usuario; --"
    })
    void login_conCargaDeInyeccion_noIngresaYMuestraMensajeGenerico(String carga) {
        when(dao.buscarPorUsername(carga.trim())).thenReturn(Optional.empty());

        AuthException ex = assertThrows(AuthException.class,
                () -> service.iniciarSesion(carga, "cualquier1".toCharArray()));

        // El mensaje no revela si el usuario existe ni detalles de la consulta.
        assertEquals("Usuario o contraseña incorrectos.", ex.getMessage());
        // La carga llega al DAO como un valor literal (parámetro), no como parte del SQL.
        verify(dao).buscarPorUsername(carga.trim());
        verify(dao).registrarAcceso(carga.trim(), "FALLIDO");
        verify(dao, never()).reiniciarIntentos(anyInt());
    }

    // ---------- 2. Validación de entradas en formularios ----------

    @ParameterizedTest(name = "usuario rechazado: {0}")
    @ValueSource(strings = {"' OR '1'='1", "admin'--", "docente01; DROP TABLE Nota"})
    void usuario_conCaracteresDeInyeccion_seRechaza(String carga) {
        assertThrows(BusinessException.class, () -> Validaciones.usuario(carga));
    }

    @ParameterizedTest(name = "DNI rechazado: {0}")
    @ValueSource(strings = {"1' OR '1'='1", "70000001--", "7000000;"})
    void dni_conCaracteresDeInyeccion_seRechaza(String carga) {
        assertThrows(BusinessException.class, () -> Validaciones.dni(carga));
    }

    // ---------- 3. Caja blanca: la capa DAO no arma SQL con Statement ----------

    @Test
    void capaDao_usaSoloPreparedStatement_salvoRespaldo() throws IOException {
        Path impl = Paths.get("src", "main", "java", "pe", "edu", "pitagoras", "sga", "dao", "impl");
        List<String> conStatement;
        try (Stream<Path> archivos = Files.list(impl)) {
            conStatement = archivos
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> contiene(p, "createStatement("))
                    .map(p -> p.getFileName().toString())
                    .collect(Collectors.toList());
        }
        // RespaldoDAOImpl es la única excepción documentada: BACKUP/RESTORE no aceptan
        // parámetros y su ruta se valida con lista blanca (RespaldoRutaSeguraTest).
        assertEquals(List.of("RespaldoDAOImpl.java"), conStatement,
                "Solo RespaldoDAOImpl puede usar Statement; el resto debe usar PreparedStatement");
    }

    @Test
    void jdbcSupport_ejecutaConsultasConPreparedStatement() throws IOException {
        Path soporte = Paths.get("src", "main", "java", "pe", "edu", "pitagoras", "sga", "dao", "support",
                "JdbcSupport.java");
        String codigo = Files.readString(soporte, StandardCharsets.UTF_8);
        assertTrue(codigo.contains("prepareStatement("), "JdbcSupport debe usar prepareStatement");
        assertTrue(!codigo.contains("createStatement("), "JdbcSupport no debe usar createStatement");
    }

    private static boolean contiene(Path archivo, String texto) {
        try {
            return Files.readString(archivo, StandardCharsets.UTF_8).contains(texto);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
