package ec.com.antenasur.security.acceso;

import java.util.regex.Pattern;

/**
 * Formato admitido para el nombre de usuario, antes de consultar el realm. Cubre cédulas, RUC,
 * correos y nombres cortos (admin). No es la defensa contra SQL Injection (las consultas usan
 * parámetros): descarta entradas que nunca son un usuario y que solo aparecen en ataques.
 */
public final class FormatoUsuario {

    public static final int MAXIMO = 100;
    /** Límite de la clave enviada: evita procesar textos enormes. */
    public static final int MAXIMO_CLAVE = 256;

    private static final Pattern ADMITIDO = Pattern.compile("[\\p{L}\\p{M}\\p{Nd}._@+-]{1," + MAXIMO + "}");

    private FormatoUsuario() {
    }

    public static String normalizar(String usuario) {
        return usuario == null ? "" : usuario.trim();
    }

    public static boolean valido(String usuario) {
        return usuario != null && ADMITIDO.matcher(usuario).matches();
    }

    public static boolean claveValida(String clave) {
        return clave != null && !clave.isEmpty() && clave.length() <= MAXIMO_CLAVE;
    }
}
