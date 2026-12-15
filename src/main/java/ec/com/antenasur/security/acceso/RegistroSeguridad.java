package ec.com.antenasur.security.acceso;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Eventos de seguridad del ingreso, en la categoría {@code tec.seguridad} (archivo propio:
 * docs/deployment/log-seguridad.cli). Una línea por evento, con valores de listas cerradas:
 * <pre>evento=LOGIN resultado=RECHAZADO causa=CREDENCIALES canal=WEB ip=203.0.113.7 usuario=06******12</pre>
 * Nunca recibe claves, tokens ni identificadores de sesión. El usuario se enmascara (suele ser la
 * cédula) y todo lo que viene del cliente se valida: no puede agregar líneas ni campos. La fecha la
 * pone el servidor de logs. Fail2ban depende de este formato: si cambia, actualizar su filtro.
 */
public final class RegistroSeguridad {

    public static final String CATEGORIA = "tec.seguridad";

    public enum Evento { LOGIN, RECUPERACION_CLAVE, ABUSO_IP }

    public enum Resultado { EXITOSO, RECHAZADO, LIMITADO, ERROR, SOLICITADO }

    public enum Causa { NINGUNA, CREDENCIALES, FORMATO, PREFIJO_QR, SIN_PERFIL, SIN_CONTEXTO, INTENTOS, TECNICA }

    public enum Canal { WEB, API }

    private static final Logger LOG = LoggerFactory.getLogger(CATEGORIA);
    private static final Pattern IP = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    private RegistroSeguridad() {
    }

    public static void registrar(Evento evento, Resultado resultado, Causa causa, Canal canal, String ip,
            String usuario) {
        String linea = linea(evento, resultado, causa, canal, ip, usuario);
        if (resultado == Resultado.EXITOSO || resultado == Resultado.SOLICITADO) {
            LOG.info(linea);
        } else {
            LOG.warn(linea);
        }
    }

    static String linea(Evento evento, Resultado resultado, Causa causa, Canal canal, String ip, String usuario) {
        return "evento=" + evento + " resultado=" + resultado + " causa=" + causa + " canal=" + canal + " ip="
                + (ip != null && IP.matcher(ip).matches() ? ip : "-") + " usuario=" + enmascarar(usuario);
    }

    /** Dos primeros y dos últimos caracteres: permite relacionar intentos sin exponer la cédula. */
    public static String enmascarar(String usuario) {
        if (usuario == null || usuario.isEmpty()) {
            return "-";
        }
        if (!FormatoUsuario.valido(usuario)) {
            return "<formato-invalido>";
        }
        int largo = usuario.codePointCount(0, usuario.length());
        if (largo < 6) {
            return usuario.substring(0, usuario.offsetByCodePoints(0, 1)) + "***";
        }
        return usuario.substring(0, usuario.offsetByCodePoints(0, 2)) + "******"
                + usuario.substring(usuario.offsetByCodePoints(0, largo - 2));
    }
}
