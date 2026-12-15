package ec.com.antenasur.service.tec;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ec.com.antenasur.facade.tec.CorreoFacade;
import ec.com.antenasur.itext.UtilHtml;
import ec.com.antenasur.model.tec.Correo;
import ec.com.antenasur.model.tec.PlantillaCorreo;
import ec.com.antenasur.service.AbstractService;
import ec.com.antenasur.util.SendEmail;

@Stateless
public class CorreoService extends AbstractService<Correo, Integer, CorreoFacade> {

    private static final Logger LOG = LoggerFactory.getLogger(CorreoService.class);

    @Inject
    private CorreoFacade correoFacade;

    @Override
    protected CorreoFacade getFacade() {
        return correoFacade;
    }

    /**
     * Construye el HashMap base que las plantillas suelen necesitar:
     * {@code fechaRegistro}, {@code horaRegistro}. Los callers aÃƒÂ±aden los
     * parÃƒ¡metros especÃƒÂ­ficos (nombre, clave, etc.) sobre el resultado.
     */
    public HashMap<String, String> construirParametrosBase() {
        HashMap<String, String> parametros = new HashMap<>();
        String date = new SimpleDateFormat("dd-MM-yyyy HH:mm:ss").format(new Date());
        parametros.put("fechaRegistro", date.substring(0, 10));
        parametros.put("horaRegistro", date.substring(11, 19));
        return parametros;
    }

    /**
     * Procesa la plantilla con los parÃƒ¡metros, envÃƒÂ­a el correo (con adjunto si
     * se indica path) y persiste el registro de notificaciÃƒÂ³n. Los parÃƒ¡metros
     * sensibles se eliminan antes de persistir.
     *
     * @param destinatarios lista de emails destino (no null/vacÃƒÂ­a)
     * @param plantilla plantilla a usar
     * @param parametros sustituciones para la plantilla
     * @param usuarioId id del usuario asociado al envÃƒÂ­o
     * @param pathAdjunto path absoluto del adjunto, o null para sin adjunto
     * @return el {@code Correo} persistido, o null si no se pudo enviar
     */
    public Correo enviarNotificacion(List<String> destinatarios, PlantillaCorreo plantilla,
            HashMap<String, String> parametros, Integer usuarioId, String pathAdjunto) {
        if (destinatarios == null || destinatarios.isEmpty() || plantilla == null) {
            return null;
        }
        String mensajeProcesado = UtilHtml.builTextHTMLToMail(parametros, plantilla.getMensaje());

        HashMap<String, String> parametrosPersistencia = new HashMap<>(parametros);
        parametrosPersistencia.remove("clave");
        parametrosPersistencia.remove("claveTemporal");
        parametrosPersistencia.remove("enlaceRecuperacion");
        Correo registro = new Correo(destinatarios.toString(), usuarioId, plantilla,
                parametrosPersistencia.toString());
        Correo persistido = correoFacade.create(registro);

        try {
            SendEmail.correoAdjunto(destinatarios, plantilla.getAsunto(), mensajeProcesado, pathAdjunto);
        } catch (Exception e) {
            LOG.error("ERROR AL ENVIAR CORREO " + plantilla.getAsunto(), e);
        }
        return persistido;
    }

    /**
     * Igual que {@link #enviarNotificacion}, sin esperar al servidor de correo. En la recuperación de clave,
     * esperarlo revelaría por el tiempo de respuesta que el usuario y el correo son correctos.
     */
    @jakarta.ejb.Asynchronous
    public void enviarNotificacionEnSegundoPlano(List<String> destinatarios, PlantillaCorreo plantilla,
            HashMap<String, String> parametros, Integer usuarioId, String pathAdjunto) {
        try {
            enviarNotificacion(destinatarios, plantilla, parametros, usuarioId, pathAdjunto);
        } catch (RuntimeException e) {
            LOG.error("ERROR AL ENVIAR CORREO EN SEGUNDO PLANO", e);
        }
    }
}
