package ec.com.antenasur.security.acceso;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import at.favre.lib.crypto.bcrypt.BCrypt;

/**
 * Verificación BCrypt sin efecto para usuarios que no existen: sin ella la respuesta llega mucho antes
 * que la de un usuario real con clave equivocada, y el tiempo revela qué cédulas tienen cuenta.
 */
public final class ClaveSenuelo {

    /** Mismo costo que PasswordService. El valor es aleatorio y no corresponde a ninguna cuenta. */
    private static final int COSTO = 12;
    private static final byte[] HASH = BCrypt.withDefaults().hash(COSTO,
            UUID.randomUUID().toString().getBytes(StandardCharsets.US_ASCII));

    private ClaveSenuelo() {
    }

    public static void verificar() {
        BCrypt.verifyer().verify("senuelo".getBytes(StandardCharsets.US_ASCII), HASH);
    }
}
