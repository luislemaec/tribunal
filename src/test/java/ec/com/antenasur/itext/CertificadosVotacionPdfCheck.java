package ec.com.antenasur.itext;

import com.itextpdf.text.pdf.PdfName;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import ec.com.antenasur.dto.CertificadoVotacionDTO;
import ec.com.antenasur.dto.MesaDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.RecintoDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.regex.Pattern;

/** Ejecutable sin contenedor; datos ficticios y recursos del WAR. */
public class CertificadosVotacionPdfCheck {
    public static void main(String[] args) throws Exception {
        ReporteMesaDTO reporte = new ReporteMesaDTO();
        ProcesoElectoralDTO proceso = new ProcesoElectoralDTO();
        proceso.setId(7);
        proceso.setNombre("Elecciones generales de prueba 2027");
        reporte.setProceso(proceso);
        RecintoDTO recinto = new RecintoDTO();
        recinto.setNombre("Unidad Educativa de Prueba");
        recinto.setProvinciaNombre("Chimborazo");
        recinto.setCantonNombre("Riobamba");
        recinto.setUbicacionNombre("Parroquia electoral de prueba");
        reporte.setRecinto(recinto);
        MesaDTO mesa = new MesaDTO();
        mesa.setId(12);
        mesa.setNombre("12");
        reporte.setMesa(mesa);
        var recursos = new CertificadosVotacionPDF.Recursos(
                Files.readAllBytes(Path.of("src/main/resources/img/logo-tec-azul.svg")));
        var fecha = new SimpleDateFormat("yyyy-MM-dd").parse("2027-02-21");
        List<CertificadoVotacionDTO> personas = new ArrayList<>();
        for (int i = 1; i <= 51; i++) {
            personas.add(new CertificadoVotacionDTO(i,
                    "MARIA JOSE ALEJANDRA", "APELLIDO PRIMERO APELLIDO SEGUNDO " + i,
                    "SN-" + i, "Iglesia Evangelica de la Comunidad de Prueba",
                    "Comunidad de Prueba", "Parroquia de Prueba", "Canton de Prueba", "Chimborazo"));
        }
        for (int cantidad : new int[]{1, 25, 26, 51}) {
            byte[] pdf = CertificadosVotacionPDF.generar(reporte, personas.subList(0, cantidad), fecha, recursos);
            if (args.length > 0) Files.write(Path.of(args[0]), pdf);
            PdfReader lector = new PdfReader(pdf);
            var objetos = lector.getPageN(1).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.XOBJECT);
            boolean logoVectorial = false;
            int emblemas = 0;
            for (var clave : objetos.getKeys()) {
                var objeto = (com.itextpdf.text.pdf.PdfDictionary) PdfReader.getPdfObject(objetos.get(clave));
                if (PdfName.IMAGE.equals(objeto.getAsName(PdfName.SUBTYPE))) {
                    int ancho = objeto.getAsNumber(PdfName.WIDTH).intValue();
                    int alto = objeto.getAsNumber(PdfName.HEIGHT).intValue();
                    boolean marcaAgua = ancho == 1580 && alto == 516;
                    boolean emblema = ancho == 300 && alto == 300;
                    // La transparencia del PNG llega como una máscara (SMask) aparte: se cuenta solo la imagen.
                    if (emblema && objeto.get(PdfName.SMASK) != null) emblemas++;
                    comprobar(marcaAgua || emblema,
                            "Rasters autorizados: marca de agua oficial y emblema de CONPOCIIECH");
                }
                var recursosObjeto = objeto.getAsDict(PdfName.RESOURCES);
                if (recursosObjeto != null && recursosObjeto.getAsDict(PdfName.SHADING) != null) logoVectorial = true;
            }
            comprobar(logoVectorial, "Logo vectorial con degradado PDF");
            // Una sola imagen del emblema por página, reutilizada en los 25 certificados.
            comprobar(emblemas == 1, "Emblema de CONPOCIIECH incluido una sola vez");
            comprobar(lector.getNumberOfPages() == 2 * ((cantidad + CertificadosVotacionPDF.POR_HOJA - 1) / CertificadosVotacionPDF.POR_HOJA), "Pares frente/reverso");
            var preferencias = lector.getCatalog().getAsDict(PdfName.VIEWERPREFERENCES);
            comprobar(PdfName.DUPLEXFLIPSHORTEDGE.equals(preferencias.getAsName(PdfName.DUPLEX)), "Duplex borde corto (A3 horizontal)");
            comprobar(PdfName.NONE.equals(preferencias.getAsName(PdfName.PRINTSCALING)), "Sin escalado");
            var codigos = new HashSet<String>();
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                boolean frente = pagina % 2 == 1;
                int inicio = (pagina - 1) / 2 * CertificadosVotacionPDF.POR_HOJA;
                int esperados = Math.min(CertificadosVotacionPDF.POR_HOJA, cantidad - inicio);
                comprobar(Math.abs(lector.getPageSize(pagina).getWidth() - 420 * CertificadosVotacionPDF.MM) < 0.5, "Ancho A3 horizontal (420 mm)");
                comprobar(Math.abs(lector.getPageSize(pagina).getHeight() - 297 * CertificadosVotacionPDF.MM) < 0.5, "Alto A3 horizontal (297 mm)");
                String texto = PdfTextExtractor.getTextFromPage(lector, pagina);
                if (frente) {
                    comprobar(texto.split("CERTIFICADO DE VOTACI", -1).length - 1 == esperados, "Titulos");
                    comprobar(!texto.contains("21/02/2027") && !texto.contains("FECHA DE SUFRAGIO"), "Sin fecha impresa");
                    comprobar(texto.contains("MARIA JOSE ALEJANDRA APELLIDO PRIMERO")
                            && !texto.contains("APEL\n") && !texto.contains("SEGUNDO"),
                            "Nombre recortado por palabras completas");
                    comprobar(!texto.contains("PRESIDENTA/E") && !texto.contains("Este documento"), "Frente sin texto del reverso");
                    comprobar(texto.contains("Riobamba"), "Ubicacion del recinto en el anverso");
                    for (int fila = 1; fila <= esperados; fila++) {
                        int persona = inicio + fila;
                        comprobar(Pattern.compile("(?:^|\\s)SN-" + persona + "(?:\\s|$)")
                                .matcher(texto).find(), "Persona completa en la pagina correspondiente");
                        String codigo = CertificadosVotacionPDF.codigo(7, 12, persona);
                        comprobar(codigos.add(codigo), "Codigo unico por certificado");
                    }
                    var fuentes = lector.getPageN(pagina).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.FONT);
                    String nombres = fuentes.getKeys().stream().map(k -> fuentes.getAsDict(k)
                            .getAsName(PdfName.BASEFONT).toString()).reduce("", String::concat);
                    comprobar(nombres.contains("Montserrat-Regular") && nombres.contains("Montserrat-Medium")
                            && nombres.contains("Montserrat-Bold") && !nombres.contains("Light"), "Fuentes institucionales");
                    comprobar(!texto.contains("CONSULTA QR"), "Frente sin texto QR");
                } else {
                    comprobar(texto.split("PRESIDENTA/E", -1).length - 1 == esperados, "Firmas completas");
                    comprobar(texto.split("Este documento acredita", -1).length - 1 == esperados, "Texto reverso");
                    comprobar(!texto.contains("CERTIFICADO DE VOTACI") && !texto.contains("SN-"), "Reverso sin datos frontales");
                    // La ubicación del recinto consta solo en el anverso; el reverso detalla la pertenencia.
                    comprobar(!texto.contains("Riobamba"), "Ubicacion del recinto solo en el anverso");
                    comprobar(texto.contains("Iglesia Evangelica"), "Conserva informacion de iglesia");
                    // El código se imprime solo como Code 128 (sin texto legible); se valida a 300 ppp
                    // con verificarBarrasRasterizadas cuando se indica la imagen.
                }
                // Cada certificado se ubica por su marco interior (3 pt dentro del borde de corte):
                // tamaño real sin escalar y posición exacta en anverso y reverso (columnas espejadas).
                String contenido = new String(lector.getPageContent(pagina), StandardCharsets.ISO_8859_1);
                var rectangulos = Pattern.compile("([\\d.]+) ([\\d.]+) ([\\d.]+) ([\\d.]+) re").matcher(contenido);
                int marcos = 0;
                while (rectangulos.find()) {
                    float ancho = Float.parseFloat(rectangulos.group(3));
                    float alto = Float.parseFloat(rectangulos.group(4));
                    if (Math.abs(ancho - (CertificadosVotacionPDF.ANCHO - 6)) > 0.02
                            || Math.abs(alto - (CertificadosVotacionPDF.ALTO - 6)) > 0.02) continue;
                    comprobar(Math.abs(Float.parseFloat(rectangulos.group(1)) - 3
                            - CertificadosVotacionPDF.x(marcos, !frente)) < 0.02, "Posicion horizontal duplex");
                    comprobar(Math.abs(Float.parseFloat(rectangulos.group(2)) - 3
                            - CertificadosVotacionPDF.y(marcos)) < 0.02, "Posicion vertical duplex");
                    marcos++;
                }
                comprobar(marcos == esperados, "Un marco por certificado, en su posicion");
                // Sin la antigua línea punteada sobre el borde: el corte se guía por las marcas del margen.
                comprobar(!contenido.contains("[2 2] 0 d"), "Sin linea punteada sobre los certificados");
            }
            lector.close();
            if (cantidad == 21 && args.length > 0) Files.write(Path.of(args[0]), pdf);
        }
        // Retícula A3: 5 x 5 a tamaño real con calles de 4 mm, márgenes de al menos 10 mm y las
        // marcas de corte (2 mm + 5 mm fuera de la retícula) dentro de la hoja.
        var hoja = CertificadosVotacionPDF.HOJA;
        float mm = CertificadosVotacionPDF.MM;
        comprobar(CertificadosVotacionPDF.POR_HOJA == 25, "25 certificados por hoja A3");
        comprobar(Math.abs(CertificadosVotacionPDF.ANCHO - 75 * mm) < 0.01
                && Math.abs(CertificadosVotacionPDF.ALTO - 50 * mm) < 0.01, "Certificado 75 x 50 mm sin escalar");
        float margenLateral = (hoja.getWidth() - CertificadosVotacionPDF.ANCHO_RETICULA) / 2;
        float margenVertical = (hoja.getHeight() - CertificadosVotacionPDF.ALTO_RETICULA) / 2;
        comprobar(margenLateral >= CertificadosVotacionPDF.MARGEN_MINIMO
                && margenVertical >= CertificadosVotacionPDF.MARGEN_MINIMO, "Margen minimo de 10 mm");
        comprobar(margenLateral > 7 * mm && margenVertical > 7 * mm, "Marcas de corte dentro de la hoja");
        for (int i = 0; i < CertificadosVotacionPDF.POR_HOJA; i++) {
            if (i % CertificadosVotacionPDF.COLUMNAS > 0) {
                comprobar(Math.abs(CertificadosVotacionPDF.x(i, false) - CertificadosVotacionPDF.x(i - 1, false)
                        - CertificadosVotacionPDF.ANCHO - 4 * mm) < 0.01, "Calle horizontal de 4 mm");
            }
            if (i >= CertificadosVotacionPDF.COLUMNAS) {
                comprobar(Math.abs(CertificadosVotacionPDF.y(i - CertificadosVotacionPDF.COLUMNAS)
                        - CertificadosVotacionPDF.y(i) - CertificadosVotacionPDF.ALTO - 4 * mm) < 0.01, "Calle vertical de 4 mm");
            }
            // Volteo por el borde corto: el reverso cae exactamente detrás de su anverso.
            comprobar(Math.abs(CertificadosVotacionPDF.x(i, true) + CertificadosVotacionPDF.x(i, false)
                    + CertificadosVotacionPDF.ANCHO - hoja.getWidth()) < 0.01, "Reverso espejado por el borde corto");
        }
        String codigo = CertificadosVotacionPDF.codigo(7, 12, 1);
        comprobar(codigo.equals(CertificadosVotacionPDF.codigo(7, 12, 1)), "Codigo estable");
        comprobar(!codigo.equals(CertificadosVotacionPDF.codigo(8, 12, 1)), "Codigo por proceso");
        comprobar(!codigo.equals(CertificadosVotacionPDF.codigo(7, 13, 1)), "Codigo por mesa");
        try {
            CertificadosVotacionPDF.generar(reporte, List.of(), fecha, recursos);
            throw new AssertionError("No debe generar padron vacio");
        } catch (IllegalArgumentException esperado) { }
        if (args.length > 1) verificarBarrasRasterizadas(Path.of(args[1]));
        System.out.println("OK: 1, 25, 26 y 51 personas; A3 horizontal 5 x 5; medidas reales; calles de 4 mm; duplex borde corto; fuentes; codigos; caras separadas.");
    }

    /** Compara cada barra y espacio del PNG a 300 dpi, incluido checksum y stop. */
    private static void verificarBarrasRasterizadas(Path imagen) throws Exception {
        var png = javax.imageio.ImageIO.read(imagen.toFile());
        float escala = 300f / 72;
        for (int i = 0; i < CertificadosVotacionPDF.POR_HOJA; i++) {
            int y = Math.round((CertificadosVotacionPDF.HOJA.getHeight() - CertificadosVotacionPDF.y(i) - 18) * escala);
            int izquierda = Math.round((CertificadosVotacionPDF.x(i, true) + 8) * escala);
            int derecha = Math.round((CertificadosVotacionPDF.x(i, true)
                    + CertificadosVotacionPDF.ANCHO - 8) * escala);
            List<Integer> anchos = new ArrayList<>();
            boolean negroAnterior = false;
            int longitud = 0;
            for (int x = izquierda; x < derecha; x++) {
                boolean negro = (png.getRGB(x, y) & 255) < 128;
                if (negro != negroAnterior) {
                    if (!anchos.isEmpty() || negroAnterior) anchos.add(longitud);
                    longitud = 0;
                    negroAnterior = negro;
                }
                longitud++;
            }
            String codigo = CertificadosVotacionPDF.codigo(7, 12, i + 1);
            byte[] barras = com.itextpdf.text.pdf.Barcode128.getBarsCode128Raw(
                    com.itextpdf.text.pdf.Barcode128.getRawText(codigo, false));
            int totalBarras = 0;
            int modulos = 0;
            for (byte barra : barras) if (barra > 0) { totalBarras++; modulos += barra; }
            comprobar(anchos.size() == totalBarras, "Barras completas a 300 dpi");
            float modulo = anchos.stream().mapToInt(Integer::intValue).sum() / (float) modulos;
            for (int j = 0; j < totalBarras; j++) {
                comprobar(Math.abs(anchos.get(j) - barras[j] * modulo) < 1.2,
                        "Ancho de modulo legible a 300 dpi");
            }
        }
        System.out.println("OK: 25 codigos de barras rasterizados a 300 dpi, sin perdida de modulos.");
    }

    private static void comprobar(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }
}
