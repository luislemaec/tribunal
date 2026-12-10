package ec.com.antenasur.security.qr;

import java.io.InputStream;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** La emisión del Acta Parcial informa la causa concreta al Tribunal, nunca el mensaje genérico. */
class MensajeEmisionQrTest {

    private static final String GENERICO = "actaQr.error.no.disponible";

    @Test void cadaCausaDeEmisionTieneMensajePropio() throws Exception {
        Properties mensajes = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/ec/com/antenasur/resources/messages_es.properties")) {
            assertNotNull(in);
            mensajes.load(in);
        }
        for (CausaRechazoQr causa : CausaRechazoQr.values()) {
            String clave = causa.claveMensajeEmision();
            assertNotNull(mensajes.getProperty(clave), "Falta el mensaje " + clave + " de " + causa);
        }
        for (String clave : new String[] { "actaQr.error.emision.sin.presidente",
                "actaQr.error.emision.varios.presidentes", "actaQr.error.emision.presidente.sin.usuario",
                "actaQr.error.emision.presidente.varios.usuarios" })
            assertNotNull(mensajes.getProperty(clave), "Falta el mensaje " + clave);
    }

    @Test void lasCausasDeLaMesaNoUsanElMensajeGenerico() {
        for (CausaRechazoQr causa : new CausaRechazoQr[] { CausaRechazoQr.USUARIO_NO_AUTORIZADO,
                CausaRechazoQr.PRESIDENTE_NO_VIGENTE, CausaRechazoQr.JRV_INCOMPLETA,
                CausaRechazoQr.SUFRAGIO_NO_CONFIGURADO, CausaRechazoQr.MESA_NO_VIGENTE,
                CausaRechazoQr.PROCESO_NO_VIGENTE, CausaRechazoQr.DOCUMENTO_NO_VIGENTE,
                CausaRechazoQr.DOCUMENTO_VERSION_INVALIDA })
            assertNotEquals(GENERICO, causa.claveMensajeEmision(), causa.name());
        assertEquals(GENERICO, CausaRechazoQr.TOKEN_NO_ENCONTRADO.claveMensajeEmision());
    }
}
