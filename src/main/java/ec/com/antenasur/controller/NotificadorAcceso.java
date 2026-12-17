package ec.com.antenasur.controller;

import java.io.Serializable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.service.UsuarioService;
import ec.com.antenasur.service.UsuarioService.SolicitudRecuperacionClave;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import ec.com.antenasur.util.SendEmail;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;

/**
 * Correo de acceso a una cuenta. Nunca lleva una clave: quien aún no definió la suya recibe un enlace de
 * un solo uso; quien ya la tiene, la indicación de usarla. El enlace no se escribe en logs ni auditoría.
 */
@Dependent
public class NotificadorAcceso implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOG = LoggerFactory.getLogger(NotificadorAcceso.class);

    @Inject
    private UsuarioService usuarioService;

    /** {@code enlace}: solo si el correo no salió, para entregarlo en persona; null si no hay enlace. */
    public record Resultado(boolean enviado, String enlace) implements Serializable {
    }

    public Resultado notificar(Integer usuarioId, String usuario, String correo, String nombres, String asunto,
            String introduccionHtml) {
        return enviar(usuarioService.emitirEnlaceInicial(usuarioId), usuario, correo, nombres, asunto,
                introduccionHtml);
    }

    public Resultado restablecer(Integer usuarioId, String usuario, String correo, String nombres) {
        return enviar(usuarioService.emitirEnlaceRestablecimiento(usuarioId), usuario, correo, nombres,
                "Acceso al sistema", "<p>El administrador del sistema solicit&oacute; que defina una "
                        + "contrase&ntilde;a nueva.</p>");
    }

    private Resultado enviar(SolicitudRecuperacionClave solicitud, String usuario, String correo, String nombres,
            String asunto, String introduccionHtml) {
        String enlace = null;
        boolean enviado = false;
        try {
            enlace = solicitud == null ? null : JsfUtil.getRecoveryPublicBaseUrl() + "/restablecerClave.jsf?token="
                    + URLEncoder.encode(solicitud.token(), StandardCharsets.UTF_8);
            if (correo != null && !correo.isBlank()) {
                enviado = SendEmail.correoAdjunto(List.of(correo.trim()), asunto,
                        cuerpo(nombres, introduccionHtml, usuario, enlace), Constantes.getPathLogo());
            }
        } catch (Exception e) {
            LOG.warn("No se pudo enviar el correo de acceso a {}", usuario, e);
        }
        if (UsuarioDTO.correoEsCedula(correo, usuario)) {
            JsfUtil.addWarningMessageFromBundle("acceso.correo.esCedula", correo);
        }
        return new Resultado(enviado, enviado ? null : enlace);
    }

    static String cuerpo(String nombres, String introduccionHtml, String usuario, String enlace) {
        String acceso = enlace != null
                ? "<p>Defina su contrase&ntilde;a en este enlace. Sirve una sola vez y vence en 72 horas:</p>"
                        + "<p><a href=\"" + html(enlace) + "\">" + html(enlace) + "</a></p>"
                        + "<p>Si ya venci&oacute;, use &laquo;&iquest;Olvid&oacute; su contrase&ntilde;a?&raquo; "
                        + "en la pantalla de ingreso.</p>"
                : "<p><strong>Contrase&ntilde;a:</strong> la que usa actualmente en el sistema. Si no la recuerda, "
                        + "use &laquo;&iquest;Olvid&oacute; su contrase&ntilde;a?&raquo; en la pantalla de "
                        + "ingreso.</p>";
        return "<p><strong>Estimado/a " + html(nombres) + "</strong></p>" + introduccionHtml
                + "<p><strong>Usuario:</strong> " + html(usuario) + "</p>" + acceso
                + "<p>Por su seguridad, no comparta su usuario, su contrase&ntilde;a ni este enlace.</p>"
                + Constantes.FIRMA_CORREO;
    }

    static String html(String valor) {
        return valor == null ? "" : valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
