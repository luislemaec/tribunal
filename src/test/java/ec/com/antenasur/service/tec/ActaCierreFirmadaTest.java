package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayOutputStream;

import jakarta.annotation.security.RolesAllowed;

import org.junit.jupiter.api.Test;

import com.itextpdf.text.Document;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.pdf.PdfWriter;

import ec.com.antenasur.util.Constantes;

/** Carga del acta firmada del cierre: validación del PDF, tipo documental y permiso. */
class ActaCierreFirmadaTest {

    private static byte[] pdf() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document();
        PdfWriter.getInstance(documento, salida);
        documento.open();
        documento.add(new Paragraph("Acta de prueba"));
        documento.close();
        return salida.toByteArray();
    }

    @Test
    void soloAceptaPdfLegible() throws Exception {
        assertNull(ValidadorPdfFirmado.error("acta.PDF", pdf()));
        assertEquals("form.candidatos.acta.error.empty", ValidadorPdfFirmado.error("acta.pdf", new byte[0]));
        assertEquals("form.candidatos.acta.error.only.pdf", ValidadorPdfFirmado.error("acta.jpg", pdf()));
        assertEquals("form.candidatos.acta.error.invalid.pdf",
                ValidadorPdfFirmado.error("acta.pdf", "no es un pdf".getBytes()));
        assertEquals("form.candidatos.acta.error.max.size",
                ValidadorPdfFirmado.error("acta.pdf", new byte[(int) ValidadorPdfFirmado.TAMANIO_MAXIMO + 1]));
    }

    @Test
    void cadaActaTieneSuTipoFirmado() {
        assertEquals(Constantes.TIPO_ACTA_RESULTADOS_FINALES_FIRMADA,
                ActasCierreProcesoService.tipoFirmado(Constantes.TIPO_ACTA_RESULTADOS_FINALES));
        assertEquals(Constantes.TIPO_ACTA_PROCLAMACION_FIRMADA,
                ActasCierreProcesoService.tipoFirmado(Constantes.TIPO_ACTA_PROCLAMACION));
        assertNull(ActasCierreProcesoService.tipoFirmado(Constantes.TIPO_ACTA_PROCLAMACION_FIRMADA));
    }

    @Test
    void soloElTribunalCarga() throws Exception {
        assertArrayEquals(new String[] { CierreProcesoService.ROL_TRIBUNAL }, CierreProcesoService.class
                .getMethod("cargarActaFirmada", Integer.class, String.class, byte[].class, String.class)
                .getAnnotation(RolesAllowed.class).value());
    }
}
