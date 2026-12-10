package pe.edu.pitagoras.sga.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Herramienta del despliegue (database/09_preparar_produccion.ps1): genera la clave temporal
 * de la cuenta del director para la base de producción.
 * <p>
 * La clave se genera al azar con {@link GeneradorClave}, se muestra una sola vez en la consola
 * y solo su hash BCrypt se escribe en el archivo indicado. La cuenta se crea con
 * DebeCambiarPassword = 1, de modo que el director define su propia clave en el primer ingreso.
 * Así ninguna clave conocida (como la de las cuentas de prueba) llega a producción.
 * <p>
 * Uso: {@code java -cp sga-1.0-SNAPSHOT.jar pe.edu.pitagoras.sga.util.PreparacionProduccion <archivo-hash>}
 */
public final class PreparacionProduccion {

    /** Clave temporal en texto y su hash BCrypt. */
    record Credencial(String clave, String hash) {
    }

    private PreparacionProduccion() {
    }

    static Credencial nuevaCredencial() {
        String clave = GeneradorClave.generar();
        return new Credencial(clave, BCryptUtil.hashear(clave.toCharArray()));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("Uso: PreparacionProduccion <archivo donde escribir el hash>");
            System.exit(2);
        }
        Credencial c = nuevaCredencial();
        Files.writeString(Path.of(args[0]), c.hash(), StandardCharsets.US_ASCII);
        System.out.println();
        System.out.println("  Clave temporal del director: " + c.clave());
        System.out.println("  Anótela y entréguela en persona. No se guarda en ningún archivo;");
        System.out.println("  el sistema pedirá cambiarla en el primer ingreso.");
        System.out.println();
    }
}
