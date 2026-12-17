package ec.com.antenasur.util;

import java.io.Serializable;
import java.util.List;

import jakarta.activation.DataHandler;
import jakarta.activation.FileDataSource;
import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import javax.naming.InitialContext;

public class SendEmail implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String CONTENT_TYPE = "text/html; charset=utf-8";
    private static final java.util.logging.Logger LOG =
            java.util.logging.Logger.getLogger(SendEmail.class.getName());

    /**
     * Enviar Correo a Varios Destinos en lista con adjunto
     *
     * @param emailsDestino List<String>
     * @param asunto String
     * @param mensaje String
     * @param pathAdjunto String
     * @param nombreAdjunto String
     * @return boolean
     */
    public static boolean correoAdjunto(List<String> emailsDestino, String asunto, String mensaje, String pathAdjunto)
            throws Exception {
        try {
            InitialContext ctx = new InitialContext();
            Session session = (Session) ctx.lookup("java:jboss/mail/Rpm");
            // Servidor, cuenta, clave y TLS se configuran en esta sesión de correo de WildFly (docs/correo.md),
            // nunca en el código. El certificado se valida con el almacén de confianza del servidor.
            session.getProperties().putIfAbsent("mail.smtp.starttls.enable", "true");

            mensaje = "<img src='cid:image'>" + mensaje;
            // Se compone la parte del texto
            BodyPart texto = new MimeBodyPart();
            texto.setContent(mensaje, CONTENT_TYPE);

            // Se compone el adjunto con la imagen
            BodyPart adjunto = new MimeBodyPart();
            adjunto.setDataHandler(new DataHandler(new FileDataSource(pathAdjunto)));
            adjunto.setHeader("Content-ID", "<image>");
            adjunto.setFileName("consejo-img");

            // Una MultiParte para agrupar texto e imagen.
            MimeMultipart multiParte = new MimeMultipart();
            multiParte.addBodyPart(texto);
            multiParte.addBodyPart(adjunto);

            MimeMessage message = new MimeMessage(session);

            // Se compone el correo, dando to, from, subject y el
            // contenido.
            // MimeMessage message = new MimeMessage(session);\
            message.setFrom(new InternetAddress(session.getProperties().getProperty("mail.from")));
            for (String email : emailsDestino) {
                message.addRecipient(Message.RecipientType.TO, new InternetAddress(email));
            }
            message.setSubject(asunto);
            message.setContent(multiParte);

            // Se envia el correo.
            Transport t = session.getTransport(session.getProperties().getProperty("mail.transport.protocol"));

            t.connect();
            message.saveChanges();
            t.sendMessage(message, message.getAllRecipients());
            t.close();
            return true;
        } catch (MessagingException e) {
            LOG.warning("No se pudo enviar correo: " + e.getMessage());
        } catch (Throwable e) {
            LOG.warning("Error inesperado al enviar correo: " + e.getMessage());
        }
        return false;
    }
}
