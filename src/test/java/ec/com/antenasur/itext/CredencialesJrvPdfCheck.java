package ec.com.antenasur.itext;

import com.itextpdf.text.PageSize;
import com.itextpdf.text.pdf.PdfName;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import ec.com.antenasur.dto.CredencialJrvDTO;
import ec.com.antenasur.dto.MesaDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.RecintoDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Verificación ejecutable sin contenedor de las credenciales de la JRV, con datos ficticios y los
 * recursos del WAR: medidas CR80, páginas anverso/reverso, doble cara, datos dinámicos, textos
 * extensos sin desbordes y Code 128 con módulo legible. {@code args[0]}: ruta opcional del PDF.
 */
public class CredencialesJrvPdfCheck {
    public static void main(String[] args) throws Exception {
        ReporteMesaDTO contexto = new ReporteMesaDTO();
        ProcesoElectoralDTO proceso = new ProcesoElectoralDTO();
        proceso.setId(5);
        proceso.setNombre("Elecciones generales de prueba 2026");
        contexto.setProceso(proceso);
        RecintoDTO recinto = new RecintoDTO();
        recinto.setId(3);
        recinto.setNombre("Unidad Educativa Intercultural Bilingüe de la Comunidad de Prueba");
        contexto.setRecinto(recinto);
        MesaDTO mesa = new MesaDTO();
        mesa.setId(12);
        mesa.setNombre("MESA 12");
        contexto.setMesa(mesa);

        String[] cargos = { "PRESIDENTE DE MESA", "SECRETARIO DE MESA", "TESORERO DE MESA", "VOCAL DE MESA" };
        List<CredencialJrvDTO> credenciales = new ArrayList<>();
        for (int i = 0; i < cargos.length; i++) {
            // Nombres extensos en la primera y la última para probar el ajuste automático.
            String apellidos = i == 0 ? "GUAMÁN PILCO DE LA CRUZ CHIMBORAZO" : "APELLIDO PRUEBA " + (i + 1);
            String nombres = i == 3 ? "MARÍA JOSÉ ALEJANDRA DEL ROSARIO" : "NOMBRE";
            String folio = String.format("CJ-PE05-M012-%s-V01", cargos[i].substring(0, 3));
            credenciales.add(new CredencialJrvDTO(apellidos, nombres, "06000000" + (10 + i), cargos[i], folio));
        }

        for (int cantidad : new int[] { 1, 4, 9, 10 }) {
            List<CredencialJrvDTO> lote = new ArrayList<>();
            for (int i = 0; i < cantidad; i++) {
                CredencialJrvDTO base = credenciales.get(i % 4);
                lote.add(new CredencialJrvDTO(base.apellidos(), base.nombres(), base.cedula(), base.cargo(),
                        base.folio().replace("-V01", String.format("-V%02d", i / 4 + 1))));
            }
            byte[] pdf = CredencialesJrvPDF.generar(contexto, lote);
            if (args.length > 0 && cantidad == 4) Files.write(Path.of(args[0]), pdf);
            // Fondo vectorial y emblema optimizado: una mesa (4 credenciales) pesa menos de 100 KB.
            if (cantidad == 4) comprobar(pdf.length < 100_000, "PDF liviano: " + pdf.length + " bytes");
            PdfReader lector = new PdfReader(pdf);
            int hojas = (cantidad + CredencialesJrvPDF.POR_HOJA - 1) / CredencialesJrvPDF.POR_HOJA;
            comprobar(lector.getNumberOfPages() == 2 * hojas, "Pares anverso/reverso");
            comprobar(Math.abs(lector.getPageSize(1).getWidth() - PageSize.A4.getWidth()) < 0.1, "Hoja A4");
            var preferencias = lector.getCatalog().getAsDict(PdfName.VIEWERPREFERENCES);
            comprobar(PdfName.DUPLEXFLIPLONGEDGE.equals(preferencias.getAsName(PdfName.DUPLEX)), "Duplex borde largo");
            comprobar(PdfName.NONE.equals(preferencias.getAsName(PdfName.PRINTSCALING)), "Sin escalado");
            // El texto extraído trae los saltos de línea del ajuste: se comparan frases con espacios simples.
            String anverso = PdfTextExtractor.getTextFromPage(lector, 1).replaceAll("\\s+", " ");
            String reverso = PdfTextExtractor.getTextFromPage(lector, 2).replaceAll("\\s+", " ");
            comprobar(anverso.contains("CREDENCIAL OFICIAL"), "Título de la credencial");
            comprobar(anverso.contains("ELECCIONES GENERALES DE PRUEBA 2026"), "Proceso electoral dinámico");
            comprobar(anverso.contains("PRESIDENTE DE MESA"), "Cargo en la franja");
            comprobar(anverso.contains("0600000010"), "Cédula del miembro");
            comprobar(anverso.contains("MESA 12"), "Mesa");
            comprobar(anverso.contains("CJ-PE05-M012-PRE-V01"), "Folio legible bajo el código");
            comprobar(reverso.contains("TÉRMINOS Y CONDICIONES"), "Título del reverso");
            comprobar(reverso.contains("miembro de la Junta Receptora del Voto"), "Disposición corregida");
            comprobar(!reverso.contains("delegado"), "Sin el término «delegado»");
            comprobar(reverso.contains("www.tribunal.conpociiech.org"), "Dirección web institucional");
            lector.close();
        }

        // Medidas físicas CR80 y retícula dentro de la hoja.
        comprobar(Math.abs(CredencialesJrvPDF.ANCHO - 153.01f) < 0.05, "Ancho CR80 (53,98 mm)");
        comprobar(Math.abs(CredencialesJrvPDF.ALTO - 242.65f) < 0.05, "Alto CR80 (85,6 mm)");
        for (int i = 0; i < CredencialesJrvPDF.POR_HOJA; i++) {
            float x = CredencialesJrvPDF.x(i, false), y = CredencialesJrvPDF.y(i);
            comprobar(x >= 20 && x + CredencialesJrvPDF.ANCHO <= PageSize.A4.getWidth() - 20, "Margen horizontal");
            comprobar(y >= 20 && y + CredencialesJrvPDF.ALTO <= PageSize.A4.getHeight() - 20, "Margen vertical");
            // El reverso espeja la columna: al voltear por el borde largo cae sobre su anverso.
            comprobar(Math.abs(CredencialesJrvPDF.x(i, true) + CredencialesJrvPDF.x(i, false) + CredencialesJrvPDF.ANCHO
                    - PageSize.A4.getWidth()) < 0.01, "Reverso espejado");
        }
        // Módulo del Code 128 con el folio más largo esperado (mesa de 4 dígitos, versión 99).
        comprobar(CredencialesJrvPDF.moduloCodigo("CJ-PE99-M9999-SEC-V99") >= CredencialesJrvPDF.MODULO_MINIMO,
                "Módulo del código de barras legible");
        System.out.println("OK: credenciales JRV CR80 (1, 4, 9 y 10), A4 doble cara, datos, reverso y Code 128.");
    }

    private static void comprobar(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }
}
