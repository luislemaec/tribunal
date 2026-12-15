package ec.com.antenasur.service.tec;

import com.itextpdf.text.pdf.PdfReader;

/** Regla única para el PDF escaneado de un acta firmada (inscripción de listas y cierre del proceso). */
final class ValidadorPdfFirmado {

    static final long TAMANIO_MAXIMO = 10L * 1024L * 1024L;

    private ValidadorPdfFirmado() {
    }

    /** Clave del mensaje de error, o null si el archivo es un PDF legible de hasta 10 MB. */
    static String error(String nombre, byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            return "form.candidatos.acta.error.empty";
        }
        if (contenido.length > TAMANIO_MAXIMO) {
            return "form.candidatos.acta.error.max.size";
        }
        if (nombre == null || !nombre.toLowerCase().endsWith(".pdf")) {
            return "form.candidatos.acta.error.only.pdf";
        }
        PdfReader lector = null;
        try {
            lector = new PdfReader(contenido);
            return lector.getNumberOfPages() < 1 ? "form.candidatos.acta.error.invalid.pdf" : null;
        } catch (Exception e) {
            return "form.candidatos.acta.error.invalid.pdf";
        } finally {
            if (lector != null) {
                lector.close();
            }
        }
    }
}
