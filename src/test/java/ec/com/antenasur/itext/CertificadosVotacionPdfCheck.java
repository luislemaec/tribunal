package ec.com.antenasur.itext;

import com.itextpdf.text.pdf.PdfDictionary;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
        recinto.setNombre("  " + RECINTO_62.replace(" ", "  ") + " ");
        recinto.setProvinciaNombre("Chimborazo");
        recinto.setCantonNombre("Riobamba");
        recinto.setUbicacionNombre("Parroquia electoral de prueba");
        reporte.setRecinto(recinto);
        MesaDTO mesa = new MesaDTO();
        mesa.setId(12);
        mesa.setNombre("3");
        reporte.setMesa(mesa);
        var recursos = new CertificadosVotacionPDF.Recursos(
                Files.readAllBytes(Path.of("src/main/resources/img/logo-tec-azul.svg")));
        var fecha = new SimpleDateFormat("yyyy-MM-dd").parse("2027-02-21");
        List<CertificadoVotacionDTO> personas = new ArrayList<>();
        for (int i = 1; i <= 51; i++) {
            // Nombres reales: el más largo (42 caracteres) y el registrado con espacios repetidos; y uno corto.
            boolean largo = i % 2 == 1;
            personas.add(new CertificadoVotacionDTO(i,
                    largo ? (i % 4 == 1 ? "DEOSELINA ALEXANDRA" : "SEGUNDO    ANTONIO") : "ANA",
                    largo ? (i % 4 == 1 ? "CHACASAGUAV SANAGUARAY" : "TENEVACA       TIXI        ") : "LEMA",
                    "SN-" + i, i % 3 == 0 ? IGLESIA_85 : "Iglesia  Evangélica Bethel",
                    i % 3 == 0 ? COMUNIDAD_53 : "Comunidad San Pedro", "Parroquia de Prueba", "Canton de Prueba",
                    "Chimborazo").conNumero(i));
        }
        for (int cantidad : new int[]{25, 1, 26, 51}) {
            byte[] pdf = CertificadosVotacionPDF.generar(reporte, personas.subList(0, cantidad), fecha, recursos);
            if (args.length > 0 && cantidad == 25) Files.write(Path.of(args[0]), pdf);
            PdfReader lector = new PdfReader(pdf);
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
                comprobar(lector.getPageRotation(pagina) == 0, "Sin /Rotate");

                // Rasters de toda la página, incluidos los de las plantillas (Form XObjects anidados).
                var rasters = new int[3];
                var vistos = new HashSet<Integer>();
                boolean[] logoVectorial = {false};
                recorrer(lector.getPageN(pagina).getAsDict(PdfName.RESOURCES), rasters, vistos, logoVectorial);
                comprobar(rasters[1] == 0, "Rasters autorizados: emblema y marca de agua oficial");
                comprobar(frente == (rasters[2] > 0), "Marca de agua (logo TEC y mapa) solo en el anverso");
                comprobar(rasters[0] == 1, "Emblema de CONPOCIIECH incluido una sola vez");
                comprobar(logoVectorial[0], "Logo vectorial con degradado PDF");

                String texto = PdfTextExtractor.getTextFromPage(lector, pagina);
                if (frente) {
                    comprobar(texto.split("CERTIFICADO DE VOTACI", -1).length - 1 == esperados, "Titulos");
                    comprobar(!texto.contains("certifica que"), "Sin frase «certifica que»");
                    comprobar(!texto.contains("21/02/2027") && !texto.contains("FECHA DE SUFRAGIO"), "Sin fecha impresa");
                    comprobar(!texto.contains("PRESIDENTA/E") && !texto.contains("Este documento"), "Frente sin texto del reverso");
                    comprobar(recintoCompleto(texto) && texto.contains("PROVINCIA:") && texto.contains("CANTÓN:")
                            && texto.contains("PARROQUIA:") && texto.contains("Riobamba") && texto.contains("Chimborazo")
                            && texto.contains("Parroquia electoral"), "Recinto, mesa, provincia, canton y parroquia");
                    comprobar(texto.contains("IGLESIA/COMUNIDAD:") && texto.contains("CÉDULA:")
                            && texto.contains("NOMBRES:"), "Etiquetas en linea");
                    // Iglesia y comunidad en líneas separadas, centradas, sin separador ni espacios repetidos.
                    boolean conCorta = esperados > 1 || (inicio + 1) % 3 != 0;
                    boolean conLarga = esperados >= 3 || (inicio + 1) % 3 == 0;
                    comprobar(!conCorta || (texto.lines().anyMatch(l -> (" " + l + " ").contains(" Iglesia Evangélica Bethel "))
                            && texto.lines().anyMatch(l -> (" " + l + " ").contains(" Comunidad San Pedro "))
                            && !texto.contains("Bethel Comunidad")), "Iglesia y comunidad en lineas separadas");
                    comprobar(!texto.contains(" / "), "Sin separador");
                    if (conLarga) {
                        var lineasLargas = CertificadosVotacionPDF.lineasCentradas(IGLESIA_85,
                                CertificadosVotacionPDF.anchoDatos(), CertificadosVotacionPDF.TAM_IGLESIA, 2);
                        comprobar(lineasLargas.lineas().stream().allMatch(texto::contains) && texto.contains(COMUNIDAD_53),
                                "Iglesia de 85 y comunidad de 53 caracteres completas");
                    }
                    // Nombre completo en una línea, sin abreviar ni recortar, con «NOMBRES:» debajo.
                    for (int numero = inicio + 1; numero <= inicio + esperados; numero++) {
                        String nombre = numero % 2 == 0 ? "ANA LEMA"
                                : numero % 4 == 1 ? "DEOSELINA ALEXANDRA CHACASAGUAV SANAGUARAY"
                                : "SEGUNDO ANTONIO TENEVACA TIXI";
                        comprobar(nombreEnLinea(texto, nombre),
                                "Nombre completo, normalizado, en una linea y con la etiqueta debajo: " + nombre);
                        // Número del padrón bajo el código de barras.
                        comprobar(Pattern.compile("(?:^|\\s)N\\.º " + numero + "(?:\\s|$)").matcher(texto).find(),
                                "Numero del padron en el certificado: " + numero);
                    }
                    List<String> lineasTexto = texto.lines().toList();
                    comprobar(java.util.stream.IntStream.range(0, lineasTexto.size() - 1)
                            .filter(i -> lineasTexto.get(i + 1).startsWith("NOMBRES:")).mapToObj(lineasTexto::get)
                            .noneMatch(l -> l.contains("…") || l.matches(".*\\b\\p{Lu}\\..*")), "Sin recortes ni abreviaturas");
                    for (int fila = 1; fila <= esperados; fila++) {
                        int persona = inicio + fila;
                        comprobar(Pattern.compile("(?:^|\\s)SN-" + persona + "(?:\\s|$)")
                                .matcher(texto).find(), "Persona completa en la pagina correspondiente");
                        String codigo = CertificadosVotacionPDF.codigo(7, 12, persona);
                        comprobar(codigo.length() == 16 && codigo.chars().allMatch(Character::isDigit), "Codigo de 16 digitos");
                        comprobar(codigos.add(codigo), "Codigo unico por certificado");
                        comprobar(!texto.contains(codigo), "Codigo solo como barras");
                    }
                    var fuentes = lector.getPageN(pagina).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.FONT);
                    String nombres = fuentes.getKeys().stream().map(k -> fuentes.getAsDict(k)
                            .getAsName(PdfName.BASEFONT).toString()).reduce("", String::concat);
                    comprobar(nombres.contains("Montserrat-Regular") && nombres.contains("Montserrat-Medium")
                            && !nombres.contains("Light"), "Fuentes institucionales");
                } else {
                    comprobar(texto.split("PRESIDENTA/E", -1).length - 1 == esperados, "Firmas completas");
                    comprobar(texto.split("Este documento acredita", -1).length - 1 == esperados, "Texto reverso");
                    // El nombre del proceso puede ocupar varias líneas en el encabezado del reverso.
                    comprobar(texto.split("ELECCIONES GENERALES DE", -1).length - 1 == esperados
                            && texto.split("PRUEBA 2027", -1).length - 1 == esperados, "Proceso en el reverso");
                    comprobar(!texto.contains("CERTIFICADO DE VOTACI") && !texto.contains("SN-")
                            && !texto.contains("Iglesia"), "Reverso generico, sin datos del votante");
                }
                // Cada certificado se ubica por su plantilla (Form XObject sin escalar, matriz identidad):
                // tamaño real y posición exacta en anverso y reverso (columnas espejadas).
                String contenido = new String(lector.getPageContent(pagina), StandardCharsets.ISO_8859_1);
                var plantillas = Pattern.compile("1 0 0 1 ([\\d.]+) ([\\d.]+) cm\\s*/(\\w+) Do").matcher(contenido);
                int marcos = 0;
                while (plantillas.find()) {
                    comprobar(Math.abs(Float.parseFloat(plantillas.group(1))
                            - CertificadosVotacionPDF.x(marcos, !frente)) < 0.02, "Posicion horizontal duplex");
                    comprobar(Math.abs(Float.parseFloat(plantillas.group(2))
                            - CertificadosVotacionPDF.y(marcos)) < 0.02, "Posicion vertical duplex");
                    marcos++;
                }
                comprobar(marcos == esperados, "Un certificado por posicion, tambien en hojas incompletas");
                // Barras giradas 90°: una por certificado en el anverso; ninguna en el reverso.
                int giradas = contenido.split("0 1 -1 0 ", -1).length - 1;
                comprobar(giradas == (frente ? esperados : 0), "Code 128 vertical solo en el anverso");
                comprobar(!contenido.contains("[2 2] 0 d"), "Sin linea punteada");
                comprobar(!Pattern.compile("(?m)^[\\d.]+ [\\d.]+ m\\s*\\n[\\d.]+ [\\d.]+ l\\s*\\nS").matcher(contenido).find(),
                        "Sin marcas de corte ni guias en la hoja");
            }
            lector.close();
        }
        // Retícula A3: 5 x 5 a tamaño real, calles uniformes de 8,75 mm, márgenes de al menos 5 mm.
        var hoja = CertificadosVotacionPDF.HOJA;
        float mm = CertificadosVotacionPDF.MM;
        comprobar(CertificadosVotacionPDF.POR_HOJA == 25, "25 certificados por hoja A3");
        comprobar(Math.abs(CertificadosVotacionPDF.ANCHO - 75 * mm) < 0.01
                && Math.abs(CertificadosVotacionPDF.ALTO - 50 * mm) < 0.01, "Certificado 75 x 50 mm sin escalar");
        float margenLateral = (hoja.getWidth() - CertificadosVotacionPDF.ANCHO_RETICULA) / 2;
        float margenVertical = (hoja.getHeight() - CertificadosVotacionPDF.ALTO_RETICULA) / 2;
        comprobar(Math.abs(margenLateral - 5 * mm) < 0.01, "Margen lateral de 5 mm");
        comprobar(Math.abs(margenVertical - 6 * mm) < 0.01, "Margen superior e inferior de 6 mm");
        for (int i = 0; i < CertificadosVotacionPDF.POR_HOJA; i++) {
            if (i % CertificadosVotacionPDF.COLUMNAS > 0) {
                comprobar(Math.abs(CertificadosVotacionPDF.x(i, false) - CertificadosVotacionPDF.x(i - 1, false)
                        - CertificadosVotacionPDF.ANCHO - 8.75f * mm) < 0.01, "Calle horizontal de 8,75 mm");
            }
            if (i >= CertificadosVotacionPDF.COLUMNAS) {
                comprobar(Math.abs(CertificadosVotacionPDF.y(i - CertificadosVotacionPDF.COLUMNAS)
                        - CertificadosVotacionPDF.y(i) - CertificadosVotacionPDF.ALTO - 8.75f * mm) < 0.01, "Calle vertical de 8,75 mm");
            }
            // Volteo por el borde corto: el reverso cae exactamente detrás de su anverso.
            comprobar(Math.abs(CertificadosVotacionPDF.x(i, true) + CertificadosVotacionPDF.x(i, false)
                    + CertificadosVotacionPDF.ANCHO - hoja.getWidth()) < 0.01, "Reverso espejado por el borde corto");
        }
        // El código vertical cabe con zonas silenciosas de 10 módulos bajo el emblema.
        String codigo = CertificadosVotacionPDF.codigo(7, 12, 1);
        comprobar(CertificadosVotacionPDF.largoCodigo(codigo) + 20 * CertificadosVotacionPDF.MODULO_BARRAS
                <= CertificadosVotacionPDF.disponibleCodigo(), "Code 128 con zonas silenciosas");
        comprobar(codigo.equals(CertificadosVotacionPDF.codigo(7, 12, 1)), "Codigo estable");
        comprobar(!codigo.equals(CertificadosVotacionPDF.codigo(8, 12, 1)), "Codigo por proceso");
        comprobar(!codigo.equals(CertificadosVotacionPDF.codigo(7, 13, 1)), "Codigo por mesa");
        // Presentación: siglas en el proceso (sin tocar los datos).
        comprobar(CertificadosVotacionPDF.conSiglas("ELECCIONES DEL CONSEJO DE PUEBLOS Y ORGANIZACIONES INDÍGENAS EVANGÉLICAS DE CHIMBORAZO 2026")
                .equals("ELECCIONES DEL CONPOCIIECH 2026"), "Siglas en el proceso");
        comprobar(CertificadosVotacionPDF.nombreCompleto("  ANA\t ", " LEMA  DE  LA\nTORRE ").equals("ANA LEMA DE LA TORRE")
                && CertificadosVotacionPDF.nombreCompleto(null, " LEMA ").equals("LEMA")
                && CertificadosVotacionPDF.nombreCompleto(" ", null).isEmpty(), "Espacios normalizados");
        // Cuerpo único (5,6 pt, negrita) para todas las personas. Ancho real de los glifos de Montserrat Bold (no
        // solo la cantidad de caracteres) sobre los 168,6 pt de la zona de datos: los nombres reales más
        // anchos caben sin compresión; un caso teórico extremo se estrecha en horizontal, nunca se recorta.
        float anchoDatos = CertificadosVotacionPDF.anchoDatos();
        comprobar(Math.abs(anchoDatos - 168.6f) < 0.05f, "Zona de datos de 168,6 pt");
        comprobar(CertificadosVotacionPDF.TAM_NOMBRE == 5.6f, "Cuerpo fijo de 5,6 pt");
        // Iglesia (85 caracteres) y comunidad (53) más extensas, en mayúsculas (peor caso), a cuerpo fijo.
        comprobar(IGLESIA_85.length() == 85 && COMUNIDAD_53.length() == 53, "Longitudes maximas de prueba");
        comprobar(CertificadosVotacionPDF.TAM_COMUNIDAD < CertificadosVotacionPDF.TAM_IGLESIA, "Comunidad menor que iglesia");
        for (String iglesia : new String[]{IGLESIA_85, IGLESIA_85.toLowerCase(java.util.Locale.ROOT)}) {
            var lineas = CertificadosVotacionPDF.lineasCentradas(iglesia, anchoDatos, CertificadosVotacionPDF.TAM_IGLESIA, 2);
            comprobar(lineas.escala() == 1f && lineas.lineas().size() == 2
                    && String.join(" ", lineas.lineas()).equals(iglesia), "Iglesia completa en 2 lineas sin compresion");
            for (String linea : lineas.lineas()) {
                float w = CertificadosVotacionPDF.anchoRegular(linea, CertificadosVotacionPDF.TAM_IGLESIA);
                comprobar(w <= anchoDatos, "Linea de iglesia dentro del ancho");
                System.out.printf("  iglesia %.1f pt: %.1f de %.1f pt | %s%n", CertificadosVotacionPDF.TAM_IGLESIA, w, anchoDatos, linea);
            }
        }
        for (String comunidad : new String[]{COMUNIDAD_53, COMUNIDAD_53.toLowerCase(java.util.Locale.ROOT)}) {
            float w = CertificadosVotacionPDF.anchoRegular(comunidad, CertificadosVotacionPDF.TAM_COMUNIDAD);
            comprobar(w <= anchoDatos && CertificadosVotacionPDF.escalaTexto(comunidad, anchoDatos,
                    CertificadosVotacionPDF.TAM_COMUNIDAD) == 1f, "Comunidad en una linea sin compresion");
            System.out.printf("  comunidad %.1f pt: %.1f de %.1f pt | %s%n", CertificadosVotacionPDF.TAM_COMUNIDAD, w, anchoDatos, comunidad);
        }
        comprobar(RECINTO_62.length() == 62, "Recinto real de 62 caracteres");
        var lineasRecinto = CertificadosVotacionPDF.lineasCentradas(RECINTO_62, 98f, CertificadosVotacionPDF.TAM_RECINTO, 2);
        comprobar(lineasRecinto.escala() == 1f && lineasRecinto.lineas().size() == 2, "Recinto en 2 lineas sin compresion");
        for (String linea : lineasRecinto.lineas()) {
            System.out.printf("  recinto %.1f pt: %.1f de ~98 pt | %s%n", CertificadosVotacionPDF.TAM_RECINTO,
                    CertificadosVotacionPDF.anchoRegular(linea, CertificadosVotacionPDF.TAM_RECINTO), linea);
        }
        comprobar(CertificadosVotacionPDF.lineasCentradas("Iglesia Bethel", anchoDatos, CertificadosVotacionPDF.TAM_IGLESIA, 2)
                .lineas().size() == 1, "Iglesia corta en una linea");
        for (String nombre : new String[]{"CHACASAGUAV SANAGUARAY DEOSELINA ALEXANDRA",
                CertificadosVotacionPDF.nombreCompleto("TENEVACA       TIXI", "       SEGUNDO    ANTONIO"),
                "MARÍA GUADALUPE MAGDALENA CHIMBORAZO PILCO", "WILMER MAURICIO QUISHPE GUAMÁN MANOBANDA M",
                "JOSÉ MANUEL DE LOS ÁNGELES MOROCHO QUISPE", "Wilmer Mauricio Quishpe Guamán Manobanda M"}) {
            float ocupado = CertificadosVotacionPDF.anchoNombre(nombre);
            comprobar(ocupado <= anchoDatos && CertificadosVotacionPDF.escalaNombre(nombre, anchoDatos) == 1f,
                    "Nombre real completo al cuerpo fijo, sin compresion: " + nombre);
            System.out.printf("  %-42s %2d car. -> %.1f de %.1f pt (%.1f %%)%n", nombre, nombre.length(), ocupado,
                    anchoDatos, 100 * ocupado / anchoDatos);
        }
        String extremo = "MMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMMM";
        float escala = CertificadosVotacionPDF.escalaNombre(extremo, anchoDatos);
        comprobar(escala < 1f && CertificadosVotacionPDF.anchoNombre(extremo) * escala <= anchoDatos,
                "Caso extremo: compresion horizontal sin desbordar");
        System.out.printf("  %-42s %2d car. -> escala horizontal %.1f %%%n", extremo, extremo.length(), escala * 100);
        try {
            CertificadosVotacionPDF.generar(reporte, List.of(), fecha, recursos);
            throw new AssertionError("No debe generar padron vacio");
        } catch (IllegalArgumentException esperado) { }
        if (args.length > 1) verificarBarrasRasterizadas(Path.of(args[1]));
        System.out.println("OK: 1, 25, 26 y 51 personas; A3 5 x 5; calles 8,75 mm; margenes 5/6 mm; duplex borde corto; reverso generico; Code 128 vertical.");
    }

    /** Cuenta emblemas (300 × 300 con transparencia) y otros rasters; detecta el logo con sombreado. */
    private static void recorrer(PdfDictionary recursos, int[] rasters, Set<Integer> vistos, boolean[] vectorial) {
        if (recursos == null) return;
        if (recursos.getAsDict(PdfName.SHADING) != null) vectorial[0] = true;
        var objetos = recursos.getAsDict(PdfName.XOBJECT);
        if (objetos == null) return;
        for (var clave : objetos.getKeys()) {
            var referencia = objetos.getAsIndirectObject(clave);
            if (referencia != null && !vistos.add(referencia.getNumber())) continue;
            var objeto = (PdfDictionary) PdfReader.getPdfObject(objetos.get(clave));
            if (PdfName.IMAGE.equals(objeto.getAsName(PdfName.SUBTYPE))) {
                boolean emblema = objeto.getAsNumber(PdfName.WIDTH).intValue() == 300
                        && objeto.getAsNumber(PdfName.HEIGHT).intValue() == 300;
                boolean marcaAgua = objeto.getAsNumber(PdfName.WIDTH).intValue() == 1580
                        && objeto.getAsNumber(PdfName.HEIGHT).intValue() == 516;
                // La transparencia del PNG llega como una máscara aparte (mismo tamaño): se cuenta solo la imagen.
                if (marcaAgua) rasters[2]++;
                else if (!emblema) rasters[1]++;
                else if (objeto.get(PdfName.SMASK) != null) rasters[0]++;
            } else {
                recorrer(objeto.getAsDict(PdfName.RESOURCES), rasters, vistos, vectorial);
            }
        }
    }

    /** Recorre cada código vertical del anverso (PNG a 300 ppp) y compara barra por barra, incluidos checksum y stop. */
    private static void verificarBarrasRasterizadas(Path imagen) throws Exception {
        var png = javax.imageio.ImageIO.read(imagen.toFile());
        float escala = 300f / 72;
        float alto = CertificadosVotacionPDF.HOJA.getHeight();
        for (int i = 0; i < CertificadosVotacionPDF.POR_HOJA; i++) {
            float base = CertificadosVotacionPDF.y(i) + CertificadosVotacionPDF.yCodigo();
            int x = Math.round((CertificadosVotacionPDF.x(i, false) + CertificadosVotacionPDF.xCodigo()
                    - CertificadosVotacionPDF.ALTO_BARRAS / 2) * escala);
            int abajo = Math.round((alto - base) * escala);
            int arriba = Math.round((alto - base - CertificadosVotacionPDF.disponibleCodigo()) * escala);
            List<Integer> anchos = new ArrayList<>();
            boolean negroAnterior = false;
            int longitud = 0;
            for (int y = abajo; y > arriba; y--) {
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
            comprobar(anchos.size() == totalBarras, "Barras completas a 300 dpi (posicion " + i + ")");
            float modulo = anchos.stream().mapToInt(Integer::intValue).sum() / (float) modulos;
            for (int j = 0; j < totalBarras; j++) {
                comprobar(Math.abs(anchos.get(j) - barras[j] * modulo) < 1.2,
                        "Ancho de modulo legible a 300 dpi");
            }
        }
        System.out.println("OK: 25 codigos de barras verticales rasterizados a 300 dpi, sin perdida de modulos.");
    }

    /**
     * El nombre está completo en una línea y la línea siguiente lleva la etiqueta «NOMBRES:» (debajo). El
     * extractor une en una línea los textos de la misma fila de tarjetas.
     */
    /** Denominaciones de longitud máxima (85 y 53 caracteres), en mayúsculas: el peor caso de ancho. */
    private static final String IGLESIA_85 =
            "IGLESIA EVANGÉLICA NACIONAL E INTERNACIONAL BILINGÜE JESUCRISTO ES NUESTRO CONSOLADOR";
    private static final String COMUNIDAD_53 = "IGL.EVANG. KICHWA \"NUEVO PARAISO\" CHACABAMBA QUISHUAR";
    /** Recinto real más largo (62 caracteres). */
    private static final String RECINTO_62 = "BARRIO CENTRAL SANTIAGO DE QUITO- IGLESIA JESÚS EL BUEN PASTOR";

    /** Recinto completo (sin «…»), en las líneas a 5 pt que caben en su columna junto a CÉDULA y MESA. */
    private static boolean recintoCompleto(String texto) {
        var lineas = CertificadosVotacionPDF.lineasCentradas(RECINTO_62, 98f, CertificadosVotacionPDF.TAM_RECINTO, 2);
        return lineas.lineas().size() == 2 && lineas.lineas().stream().allMatch(texto::contains)
                && !texto.contains("IGL…") && !texto.contains("QUITO- IGL");
    }

    private static boolean nombreEnLinea(String texto, String nombre) {
        List<String> lineas = texto.lines().toList();
        for (int i = 0; i + 1 < lineas.size(); i++) {
            String linea = " " + lineas.get(i) + " ";
            if (linea.contains(" " + nombre + " ") && !linea.contains("NOMBRES:")
                    && lineas.get(i + 1).startsWith("NOMBRES:")) {
                return true;
            }
        }
        return false;
    }

    private static float anchoMedium(String texto, float cuerpo) {
        return new com.itextpdf.text.Chunk(texto, TipografiaPdf.fuente(TipografiaPdf.Peso.MEDIUM, cuerpo,
                com.itextpdf.text.BaseColor.BLACK)).getWidthPoint();
    }

    private static void comprobar(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }
}
