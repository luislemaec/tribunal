package ec.com.antenasur.itext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.Barcode128;
import com.itextpdf.text.pdf.ColumnText;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfFunction;
import com.itextpdf.text.pdf.PdfGState;
import com.itextpdf.text.pdf.PdfShading;
import com.itextpdf.text.pdf.PdfShadingPattern;
import com.itextpdf.text.pdf.PdfTemplate;
import com.itextpdf.text.pdf.PdfWriter;

import ec.com.antenasur.dto.CertificadoVotacionDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;
import ec.com.antenasur.util.Constantes;

/**
 * Certificados de votación recortables para imprenta; no consulta ni modifica persistencia.
 *
 * <p>Cada certificado mide 75 × 50 mm a tamaño real. Hoja A3 horizontal con 5 × 5 = 25 certificados,
 * calles uniformes de 8,75 mm y retícula centrada (5 mm a los lados, 6 mm arriba y abajo), sin guías ni
 * marcas de corte. Doble cara volteando por el borde corto: el reverso espeja las columnas.
 *
 * <p>Anverso: identidad (logo TEC, título, proceso, emblema de CONPOCIIECH) sobre la marca de agua (mapa del
 * Ecuador y logo TEC) y las ondas de seguridad; datos del votante, ubicación del recinto y el Code 128 vertical
 * bajo el emblema. Reverso: genérico e igual para todos (logos, proceso con siglas, acreditación en recuadro
 * azul y firma), dibujado una sola vez como plantilla. Las partes fijas de ambas caras son Form XObjects reutilizados.
 */
final class CertificadosVotacionPDF {
    static final float MM = 72f / 25.4f;
    static final float ANCHO = 75f * MM;
    static final float ALTO = 50f * MM;

    private static final BaseColor AZUL = TipografiaPdf.AZUL;
    private static final BaseColor AZUL_OSCURO = new BaseColor(0x09, 0x3F, 0x78);
    private static final BaseColor CELESTE = new BaseColor(0x78, 0xBB, 0xFD);
    private static final BaseColor BORDE = TipografiaPdf.BORDE;
    private static final BaseColor TEXTO = new BaseColor(30, 36, 42);
    private static final BaseColor SUAVE = new BaseColor(105, 118, 132);

    private static final TipografiaPdf.Peso REGULAR = TipografiaPdf.Peso.REGULAR;
    private static final TipografiaPdf.Peso MEDIUM = TipografiaPdf.Peso.MEDIUM;
    private static final TipografiaPdf.Peso BOLD = TipografiaPdf.Peso.BOLD;

    /** SVG fuente del logo TEC; se convierte una vez por documento en un Form XObject vectorial. */
    private final byte[] logoSvg;
    private PdfTemplate logoTec;
    /** Emblema de CONPOCIIECH (sin la palabra): una sola imagen en el PDF, reutilizada en cada cara. */
    private final Image emblemaOrganizacion;
    /** Logo TEC oficial en PNG (alfa 23/255) para la marca de agua del anverso, junto al mapa del Ecuador. */
    private final Image marcaAguaTec;
    private PdfTemplate plantillaAnverso;
    private PdfTemplate plantillaReverso;
    /** Altura (desde el pie del certificado) de la línea celeste bajo la cabecera del anverso. */
    private float lineaCabeceraAnverso;

    record Recursos(byte[] logo) {
        static Recursos delProyecto() throws IOException {
            return new Recursos(grafico("logo-tec-azul.svg"));
        }

        /** Recursos gráficos del classpath, disponibles también fuera de una petición web. */
        static byte[] grafico(String nombre) throws IOException {
            try (InputStream entrada = CertificadosVotacionPDF.class.getResourceAsStream("/img/" + nombre)) {
                if (entrada == null) throw new IOException("Recurso institucional no disponible: " + nombre);
                return entrada.readAllBytes();
            }
        }
    }

    private CertificadosVotacionPDF(Recursos recursos) throws IOException, DocumentException {
        logoSvg = recursos.logo();
        emblemaOrganizacion = Image.getInstance(Recursos.grafico("logo-conpociiech-emblema.png"));
        marcaAguaTec = Image.getInstance(Recursos.grafico("plantilla-a4-marca-agua.png"));
    }

    static byte[] generar(ReporteMesaDTO reporte, List<CertificadoVotacionDTO> personas,
            Date fecha, Recursos recursos) throws DocumentException {
        if (personas == null || personas.isEmpty() || fecha == null || reporte == null
                || reporte.getProceso() == null || reporte.getProceso().getId() == null
                || reporte.getMesa() == null || reporte.getMesa().getId() == null) {
            throw new IllegalArgumentException("Padron, proceso, mesa y fecha requeridos");
        }
        try {
            return new CertificadosVotacionPDF(recursos).componer(reporte, personas);
        } catch (IOException e) {
            throw new DocumentException(e);
        }
    }

    private byte[] componer(ReporteMesaDTO reporte, List<CertificadoVotacionDTO> personas) throws DocumentException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document pdf = new Document(HOJA);
        PdfWriter escritor = PdfWriter.getInstance(pdf, salida);
        escritor.addViewerPreference(com.itextpdf.text.pdf.PdfName.PRINTSCALING,
                com.itextpdf.text.pdf.PdfName.NONE);
        // La hoja se gira de izquierda a derecha: en A3 horizontal es el borde corto y el reverso
        // espeja las columnas (ver x()).
        escritor.addViewerPreference(com.itextpdf.text.pdf.PdfName.DUPLEX,
                com.itextpdf.text.pdf.PdfName.DUPLEXFLIPSHORTEDGE);
        PdfInstitucional.aplicarMetadata(pdf, mensaje("titulo"));
        pdf.open();
        Set<String> codigos = new HashSet<>();
        try {
            logoTec = LogoTecVectorial.crearCompleto(escritor, logoSvg);
            String proceso = texto(reporte.getProceso().getNombre()).toUpperCase(Locale.ROOT);
            plantillaAnverso = crearPlantillaAnverso(escritor, proceso);
            plantillaReverso = crearPlantillaReverso(escritor, proceso);
            for (int inicio = 0; inicio < personas.size(); inicio += POR_HOJA) {
                int cantidad = Math.min(POR_HOJA, personas.size() - inicio);
                if (inicio > 0) pdf.newPage();
                PdfContentByte cb = escritor.getDirectContent();
                for (int posicion = 0; posicion < cantidad; posicion++) {
                    CertificadoVotacionDTO persona = personas.get(inicio + posicion);
                    String codigo = codigo(reporte.getProceso().getId(), reporte.getMesa().getId(), persona.personaId());
                    if (!codigos.add(codigo)) throw new DocumentException("Identificador de certificado duplicado");
                    anverso(cb, reporte, persona, codigo, x(posicion, false), y(posicion));
                }
                // Reverso genérico en las mismas posiciones (espejadas): también en hojas incompletas.
                pdf.newPage();
                cb = escritor.getDirectContent();
                for (int posicion = 0; posicion < cantidad; posicion++) {
                    cb.addTemplate(plantillaReverso, x(posicion, true), y(posicion));
                }
            }
        } finally {
            pdf.close();
        }
        return salida.toByteArray();
    }

    // ------------------------------------------------------------------------------------------
    // Hoja de imprenta.
    // ------------------------------------------------------------------------------------------

    /** A3 horizontal exacto (420 × 297 mm) y sin /Rotate, para que la imprenta no reinterprete la orientación. */
    static final com.itextpdf.text.Rectangle HOJA = new com.itextpdf.text.Rectangle(420 * MM, 297 * MM);
    static final int COLUMNAS = 5;
    static final int FILAS = 5;
    static final int POR_HOJA = COLUMNAS * FILAS;
    /** Calle uniforme entre certificados, horizontal y vertical: la mayor que admite el margen de 5 mm. */
    static final float SEPARACION = 8.75f * MM;
    static final float MARGEN_MINIMO = 5 * MM;
    static final float ANCHO_RETICULA = COLUMNAS * ANCHO + (COLUMNAS - 1) * SEPARACION;
    static final float ALTO_RETICULA = FILAS * ALTO + (FILAS - 1) * SEPARACION;

    /** Columna espejada en el reverso: la hoja se voltea por el borde corto (de izquierda a derecha). */
    static float x(int posicion, boolean reverso) {
        int columna = posicion % COLUMNAS;
        if (reverso) columna = COLUMNAS - 1 - columna;
        return (HOJA.getWidth() - ANCHO_RETICULA) / 2 + columna * (ANCHO + SEPARACION);
    }

    static float y(int posicion) {
        int fila = posicion / COLUMNAS;
        return (HOJA.getHeight() + ALTO_RETICULA) / 2 - (fila + 1) * ALTO - fila * SEPARACION;
    }

    /**
     * Identificador opaco y estable de 16 dígitos por proceso, mesa y persona (Code 128 C compacto,
     * legible en vertical bajo el emblema). No imprime la cédula ni identificadores internos; no es una
     * firma digital ni prueba de sufragio.
     */
    static String codigo(Integer proceso, Integer mesa, Integer persona) {
        if (proceso == null || mesa == null || persona == null) {
            throw new IllegalArgumentException("Identificadores requeridos para certificado");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    ("TEC-CERT-V2|" + proceso + "|" + mesa + "|" + persona).getBytes(StandardCharsets.UTF_8));
            BigInteger valor = new BigInteger(1, Arrays.copyOf(digest, 8)).mod(BigInteger.TEN.pow(DIGITOS_CODIGO));
            return String.format(Locale.ROOT, "%0" + DIGITOS_CODIGO + "d", valor);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static final int DIGITOS_CODIGO = 16;

    // ------------------------------------------------------------------------------------------
    // Geometría del certificado (pt, desde la esquina inferior izquierda).
    // ------------------------------------------------------------------------------------------

    /** Borde interior fino y pie con el lema; el borde superior queda libre. */
    private static final float MARCO = 3f;
    /** Aire libre entre el borde interior superior y el encabezado (sin banda superior). */
    private static final float AIRE_ANVERSO = 4f;
    private static final float AIRE_REVERSO = 6.5f;
    private static final float ALTO_PIE = 8f;
    /** Columna derecha del anverso: emblema arriba y código de barras vertical debajo. */
    static final float LADO_EMBLEMA = 22f;
    static final float ANCHO_COLUMNA = 28f;
    /** Code 128 vertical: módulo y alto de barra (ancho de la franja). */
    static final float MODULO_BARRAS = 0.62f;
    static final float ALTO_BARRAS = 16f;
    private static final float MARGEN_DATOS = 10f;
    private static final float TAM_ETIQUETA = 4.3f;
    /**
     * Cuerpo único del nombre (en negrita) para todas las personas. Medido con Montserrat Bold sobre los
     * 168,6 pt de la zona de datos: los nombres reales de 42 caracteres caben hasta ~5,73 pt (p. ej.
     * «CHACASAGUAV SANAGUARAY DEOSELINA ALEXANDRA»: 29,42 pt por punto de cuerpo → 164,8 pt a 5,6 pt).
     */
    static final float TAM_NOMBRE = 5.6f;
    /** Aire entre la línea de la cabecera y las mayúsculas del nombre. */
    private static final float AIRE_SOBRE_NOMBRE = 6f;
    /** Separación vertical mínima entre la línea base del nombre y las mayúsculas de «NOMBRES:». */
    private static final float SEPARACION_NOMBRE_ETIQUETA = 1.6f;
    /** Altura de las mayúsculas de Montserrat (700/1000 del cuerpo), para centrar ópticamente. */
    private static final float ALTURA_MAYUSCULA = 0.7f;
    private static final float TAM_DATO = 6.2f;
    /**
     * Cuerpos fijos de iglesia y comunidad (Montserrat Regular, a todo el ancho de 168,6 pt), calculados para
     * el peor caso en mayúsculas. Iglesia de 85 caracteres: 52,9 pt por punto de cuerpo → 264 pt a 5 pt, en
     * dos líneas equilibradas de ~132 pt. Comunidad de 53 caracteres: 34,7 pt por punto → 146 pt a 4,2 pt,
     * en una línea (87 %), visiblemente menor que la iglesia (84 %). Solo si un caso excepcional no cupiera, se estrecha en horizontal.
     */
    static final float TAM_IGLESIA = 5f;
    static final float TAM_COMUNIDAD = 4.2f;
    static final int MAX_LINEAS_IGLESIA = 2;
    /**
     * Cuerpo fijo del recinto (Regular), en hasta dos líneas en su columna (~99 pt junto a CÉDULA y MESA). El
     * recinto real más largo (62 caracteres) a 4,6 pt: «BARRIO CENTRAL SANTIAGO DE QUITO-» (94,2 pt) y «IGLESIA JESÚS EL BUEN PASTOR» (76,7 pt).
     */
    static final float TAM_RECINTO = 4.6f;
    private static final float INTERLINEA_IGLESIA = 1.2f;
    /** De la última línea base de la iglesia a la de la comunidad (separación mínima entre ambas). */
    private static final float SALTO_COMUNIDAD = 5.6f;
    /** De la última línea base del bloque a las mayúsculas de la etiqueta (deja libre el descendente). */
    private static final float SEPARACION_IGLESIA_ETIQUETA = 2f;

    /** Borde exterior del código vertical (x) y su base (y) dentro del certificado. */
    static float xCodigo() {
        return ANCHO - MARCO - (ANCHO_COLUMNA - ALTO_BARRAS) / 2;
    }

    /** Techo del encabezado del anverso: logo TEC y emblema cuelgan de esta línea. */
    static float techoAnverso() {
        return ALTO - MARCO - AIRE_ANVERSO;
    }

    /** Inicio del espacio del código: deja debajo el número del padrón (mayúsculas hasta ~17,9 pt). */
    static float yCodigo() {
        return MARCO + ALTO_PIE + 8f;
    }

    // ------------------------------------------------------------------------------------------
    // Plantillas fijas.
    // ------------------------------------------------------------------------------------------

    /**
     * Borde interior y pie con el lema (sin banda superior). El anverso lleva el pie ondulado (cresta blanca y
     * línea celeste sobre el degradado azul); el reverso, el pie liso, para dejar limpia la zona de firma.
     */
    private void marco(PdfContentByte t, boolean ondulado) {
        float izq = MARCO, ancho = ANCHO - 2 * MARCO, base = MARCO;
        t.saveState();
        t.setColorStroke(BORDE);
        t.setLineWidth(0.6f);
        t.rectangle(MARCO, MARCO, ancho, ALTO - 2 * MARCO);
        t.stroke();
        if (!ondulado) {
            t.setColorFill(AZUL_OSCURO);
            t.rectangle(izq, base, ancho, ALTO_PIE);
            t.fill();
            t.setColorFill(CELESTE);
            t.rectangle(izq, base + ALTO_PIE, ancho, 0.8f);
            t.fill();
        } else {
            t.rectangle(izq, base, ancho, ALTO_PIE + 1.2f);
            t.clip();
            t.newPath();
            t.setColorFill(AZUL_OSCURO);
            t.rectangle(izq, base, ancho, ALTO_PIE);
            t.fill();
            // Zona central más clara, como el degradado de la onda original.
            t.setColorFill(PIE_CLARO);
            t.moveTo(izq + ancho * 0.30f, base);
            t.curveTo(izq + ancho * 0.45f, base + ALTO_PIE, izq + ancho * 0.75f, base + ALTO_PIE,
                    izq + ancho * 0.92f, base);
            t.closePath();
            t.fill();
            // Cresta blanca y línea celeste continua de borde a borde.
            t.setColorFill(BaseColor.WHITE);
            t.moveTo(izq + ancho * 0.34f, base + ALTO_PIE);
            t.curveTo(izq + ancho * 0.52f, base + ALTO_PIE - 3f, izq + ancho * 0.70f, base + ALTO_PIE - 3f,
                    izq + ancho * 0.86f, base + ALTO_PIE);
            t.fill();
            t.setColorStroke(CELESTE);
            t.setLineWidth(0.6f);
            t.moveTo(izq, base + ALTO_PIE + 0.3f);
            t.lineTo(izq + ancho * 0.30f, base + ALTO_PIE + 0.3f);
            t.curveTo(izq + ancho * 0.50f, base + ALTO_PIE - 3.9f, izq + ancho * 0.72f, base + ALTO_PIE - 3.7f,
                    izq + ancho, base + ALTO_PIE - 1.6f);
            t.stroke();
        }
        t.restoreState();
        Chunk lema = new Chunk(mensaje("lema"), fuente(3.6f, MEDIUM, BaseColor.WHITE));
        lema.setCharacterSpacing(0.35f);
        if (ondulado) {
            // A la izquierda, sobre el tramo oscuro y sin cruzar la cresta.
            ColumnText.showTextAligned(t, Element.ALIGN_LEFT, new Phrase(lema), MARGEN_DATOS - 2, base + 2.6f, 0);
        } else {
            ColumnText.showTextAligned(t, Element.ALIGN_CENTER, new Phrase(lema), ANCHO / 2, base + 2.8f, 0);
        }
    }

    private static final BaseColor PIE_CLARO = new BaseColor(0x0D, 0x57, 0xA4);

    /** Marca de agua: mapa vectorial del Ecuador y logo TEC oficial, centrados y muy tenues. */
    private static final float OPACIDAD_LOGO = 0.07f;
    private static final float ANCHO_MARCA_AGUA = 67.5f;
    private static final float ALTO_MAPA = 43f;
    private static final float OPACIDAD_MAPA = 0.035f;

    private void marcaAgua(PdfContentByte t) throws DocumentException {
        MapaEcuador mapa = MapaEcuador.instancia();
        float escalaMapa = ALTO_MAPA / mapa.alto();
        float anchoMapa = mapa.ancho() * escalaMapa;
        // Centrado en la zona de datos (sin invadir la columna del código de barras).
        float zona = ANCHO - MARCO - ANCHO_COLUMNA;
        float inicio = (zona - anchoMapa - 10 - ANCHO_MARCA_AGUA) / 2 + 2;
        float centroY = (ALTO - 22) / 2 + 6;
        PdfGState tenue = new PdfGState();
        tenue.setFillOpacity(OPACIDAD_MAPA);
        t.saveState();
        t.setGState(tenue);
        t.setColorFill(AZUL);
        for (float[] poligono : mapa.poligonos()) {
            for (int i = 0; i < poligono.length; i += 2) {
                float px = inicio + poligono[i] * escalaMapa;
                float py = centroY - ALTO_MAPA / 2 + (mapa.alto() - poligono[i + 1]) * escalaMapa;
                if (i == 0) t.moveTo(px, py); else t.lineTo(px, py);
            }
            t.closePath();
        }
        t.fill();
        t.restoreState();
        marcaAguaTec.scaleToFit(ANCHO_MARCA_AGUA, ALTO_MAPA);
        marcaAguaTec.setAbsolutePosition(inicio + anchoMapa + 10, centroY - marcaAguaTec.getScaledHeight() / 2);
        PdfGState transparencia = new PdfGState();
        // El PNG ya contiene alfa 23/255: se ajusta para obtener 7 % efectivo.
        transparencia.setFillOpacity(OPACIDAD_LOGO / (23f / 255f));
        t.saveState();
        t.setGState(transparencia);
        t.addImage(marcaAguaTec);
        t.restoreState();
    }

    /**
     * Ondas de seguridad: dos familias de tres curvas con degradado azul → azul claro → azul, muy tenues,
     * recortadas a la zona de datos para no cruzar el código de barras ni el pie.
     */
    private void bandasSeguridad(PdfWriter escritor, PdfContentByte t) {
        float limite = ANCHO - MARCO - ANCHO_COLUMNA - 1f;
        t.saveState();
        t.rectangle(MARCO, MARCO + ALTO_PIE + 1.2f, limite - MARCO, ALTO - 2 * MARCO - ALTO_PIE - 1.2f);
        t.clip();
        t.newPath();
        float[] oscuro = rgb(AZUL), claro = rgb(TipografiaPdf.FONDO_CABECERA);
        PdfFunction degradado = PdfFunction.type3(escritor, new float[]{0, 1}, null,
                new PdfFunction[]{
                        PdfFunction.type2(escritor, new float[]{0, 1}, null, oscuro, claro, 1),
                        PdfFunction.type2(escritor, new float[]{0, 1}, null, claro, oscuro, 1)},
                new float[]{0.5f}, new float[]{0, 1, 0, 1});
        PdfShading sombreado = PdfShading.type2(escritor, AZUL, new float[]{MARCO, 0, limite, 0},
                new float[]{0, 1}, degradado, new boolean[]{true, true});
        t.setShadingStroke(new PdfShadingPattern(sombreado));
        PdfGState estado = new PdfGState();
        estado.setStrokeOpacity(0.16f);
        t.setGState(estado);
        for (int familia = 0; familia < 2; familia++) {
            // Una familia bajo el encabezado y otra entre la ubicación y el pie: no cruzan los valores.
            float base = familia == 0 ? 106f : 19f;
            for (int curva = 0; curva < 3; curva++) {
                float nivel = base - curva * 2.2f;
                t.setLineWidth(curva == 1 ? 0.32f : 0.22f);
                t.moveTo(MARCO, nivel);
                t.curveTo(limite * 0.30f, nivel + 6 - familia * 2, limite * 0.68f, nivel - 6 + familia * 2,
                        limite, nivel + 1.2f);
                t.stroke();
            }
        }
        t.restoreState();
    }

    private static float[] rgb(BaseColor color) {
        return new float[]{color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f};
    }

    /** Parte fija del anverso: marco, fondo, ondas, logo TEC, título, proceso, emblema y línea de encabezado. */
    private PdfTemplate crearPlantillaAnverso(PdfWriter escritor, String proceso) throws DocumentException {
        PdfTemplate t = escritor.getDirectContent().createTemplate(ANCHO, ALTO);
        marcaAgua(t);
        bandasSeguridad(escritor, t);
        marco(t, true);
        float techo = techoAnverso();
        float anchoLogo = 44f;
        float escala = anchoLogo / logoTec.getWidth();
        float altoLogo = logoTec.getHeight() * escala;
        t.addTemplate(logoTec, escala, 0, 0, escala, MARGEN_DATOS - 2, techo - altoLogo);
        float columna = ANCHO - MARCO - ANCHO_COLUMNA;
        emblemaOrganizacion.scaleToFit(LADO_EMBLEMA, LADO_EMBLEMA);
        emblemaOrganizacion.setAbsolutePosition(columna + (ANCHO_COLUMNA - LADO_EMBLEMA) / 2, techo - LADO_EMBLEMA);
        t.addImage(emblemaOrganizacion);
        float inicioTitulo = MARGEN_DATOS + anchoLogo + 2;
        float anchoTitulo = columna - 2 - inicioTitulo;
        float centro = inicioTitulo + anchoTitulo / 2;
        ajustarYCentrar(t, mensaje("titulo"), centro, techo - 9f, anchoTitulo, 7.6f, BOLD, AZUL);
        // Proceso: una línea (5 a 4,6 pt) o dos líneas centradas (hasta 4,2 pt) sobre la línea del encabezado.
        escribir(t, ajustar(t, proceso, anchoTitulo, 2, 5f, 4.6f, 4.2f, MEDIUM), inicioTitulo, techo - 16.5f, anchoTitulo,
                MEDIUM, SUAVE, Element.ALIGN_CENTER);
        lineaCabeceraAnverso = techo - altoLogo - 4.5f;
        linea(t, MARGEN_DATOS, lineaCabeceraAnverso, columna - 2, CELESTE, 0.6f);
        return t;
    }

    /** Reverso genérico: logo TEC | emblema | proceso, acreditación y firma; sin código de barras. */
    private PdfTemplate crearPlantillaReverso(PdfWriter escritor, String proceso) throws DocumentException {
        PdfTemplate t = escritor.getDirectContent().createTemplate(ANCHO, ALTO);
        marco(t, false);
        proceso = conSiglas(proceso);
        float techo = ALTO - MARCO - AIRE_REVERSO;
        // Logos al 60 % de su tamaño anterior, en la misma proporción: TEC 32 → 19,2 pt de ancho, emblema
        // 16 → 9,6 pt (vectorial y PNG de 300 px: sin pérdida de calidad).
        float anchoLogo = 19.2f;
        float escala = anchoLogo / logoTec.getWidth();
        float altoLogo = logoTec.getHeight() * escala;
        float ladoEmblema = 9.6f;
        float altoLogos = Math.max(altoLogo, ladoEmblema);
        // Nombre del proceso: una línea (6,2 a 5 pt) o hasta tres líneas (hasta 4,4 pt), centrado en vertical
        // respecto de los logos; el grupo logo | emblema | proceso se centra con su ancho real.
        float hueco = 7f;
        float maximo = ANCHO - 2 * MARGEN_DATOS - anchoLogo - ladoEmblema - 4 * hueco;
        Ajuste ajusteProceso = ajustar(t, proceso, maximo, 3, 6.2f, 5f, 4.4f, BOLD);
        // La fila mide lo que el mayor de sus elementos: los logos o el bloque del proceso.
        float altoFila = Math.max(altoLogos, ajusteProceso.cuerpo() + (ajusteProceso.lineas() - 1) * ajusteProceso.interlineado());
        float centroFila = techo - altoFila / 2;
        float anchoProceso = ajusteProceso.lineas() == 1
                ? new Chunk(ajusteProceso.texto(), fuente(ajusteProceso.cuerpo(), BOLD, AZUL)).getWidthPoint() + 1f
                : maximo;
        float total = anchoLogo + hueco * 2 + ladoEmblema + hueco * 2 + anchoProceso;
        float x0 = (ANCHO - total) / 2;
        t.addTemplate(logoTec, escala, 0, 0, escala, x0, centroFila - altoLogo / 2);
        float sep1 = x0 + anchoLogo + hueco;
        separador(t, sep1, centroFila, altoLogos * 0.9f);
        float xEmblema = sep1 + hueco;
        emblemaOrganizacion.scaleToFit(ladoEmblema, ladoEmblema);
        emblemaOrganizacion.setAbsolutePosition(xEmblema, centroFila - ladoEmblema / 2);
        t.addImage(emblemaOrganizacion);
        float sep2 = xEmblema + ladoEmblema + hueco;
        separador(t, sep2, centroFila, altoLogos * 0.9f);
        float primeraBase = centroFila + (ajusteProceso.lineas() - 1) * ajusteProceso.interlineado() / 2
                - ajusteProceso.cuerpo() * 0.35f;
        escribir(t, ajusteProceso, sep2 + hueco, primeraBase, anchoProceso, BOLD, AZUL, Element.ALIGN_LEFT);
        linea(t, MARGEN_DATOS, techo - altoFila - 5f, ANCHO - MARGEN_DATOS, CELESTE, 0.6f);
        // Acreditación en un rectángulo azul TEC con letras blancas, cerca del encabezado: deja amplio espacio
        // libre para firmar sobre la línea.
        float izqCaja = MARGEN_DATOS + 4, anchoCaja = ANCHO - 2 * izqCaja;
        t.saveState();
        t.setColorFill(AZUL);
        t.roundRectangle(izqCaja, Y_CAJA_ACREDITA, anchoCaja, ALTO_CAJA_ACREDITA, 2.5f);
        t.fill();
        t.restoreState();
        Ajuste acredita = ajustar(t, mensaje("acredita"), anchoCaja - 14, 2, 6f, 6f, 5f, MEDIUM);
        float centroCaja = Y_CAJA_ACREDITA + ALTO_CAJA_ACREDITA / 2;
        escribir(t, acredita, izqCaja + 7, centroCaja + (acredita.lineas() - 1) * acredita.interlineado() / 2
                - acredita.cuerpo() * 0.35f, anchoCaja - 14, MEDIUM, BaseColor.WHITE, Element.ALIGN_CENTER);
        // Línea de firma y su leyenda.
        linea(t, ANCHO / 2 - 48, 31f, ANCHO / 2 + 48, AZUL, 0.5f);
        centrar(t, mensaje("firma"), ANCHO / 2, 24.5f, 5f, MEDIUM, AZUL);
        return t;
    }

    /** Rectángulo de la acreditación en el reverso (pt desde el pie del certificado). */
    static final float Y_CAJA_ACREDITA = 76f;
    static final float ALTO_CAJA_ACREDITA = 25f;

    /** Denominación completa de la organización, con o sin tildes, en cualquier capitalización. */
    private static final Pattern DENOMINACION = Pattern.compile(
            "CONSEJO\\s+DE\\s+PUEBLOS\\s+Y\\s+ORGANIZACIONES\\s+IND[IÍ]GENAS\\s+EVANG[EÉ]LICAS\\s+DE\\s+CHIMBORAZO",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Nombre del proceso con las siglas oficiales en lugar de la denominación completa (solo lo impreso). */
    static String conSiglas(String proceso) {
        return DENOMINACION.matcher(proceso).replaceAll(mensaje("organizacion")).replaceAll("\\s+", " ").trim();
    }

    private static void separador(PdfContentByte t, float x, float centro, float alto) {
        t.saveState();
        t.setColorStroke(BORDE);
        t.setLineWidth(0.6f);
        t.moveTo(x, centro - alto / 2);
        t.lineTo(x, centro + alto / 2);
        t.stroke();
        t.restoreState();
    }

    // ------------------------------------------------------------------------------------------
    // Anverso: datos del votante y código de barras vertical.
    // ------------------------------------------------------------------------------------------

    private void anverso(PdfContentByte cb, ReporteMesaDTO reporte, CertificadoVotacionDTO persona, String codigo,
            float x, float y) throws DocumentException {
        cb.addTemplate(plantillaAnverso, x, y);
        float izq = x + MARGEN_DATOS;
        float derecha = x + ANCHO - MARCO - ANCHO_COLUMNA - 3f;
        float anchoDatos = derecha - izq;

        // NOMBRES: el nombre completo arriba, en negrita, en una sola línea y con el mismo cuerpo para todas las
        // personas (TAM_NOMBRE); la etiqueta, inmediatamente debajo. Ambos centrados en la zona de datos.
        // Sin abreviaturas, recortes ni saltos.
        String nombre = nombreCompleto(persona.nombres(), persona.apellidos());
        if (nombre.isEmpty()) nombre = mensaje("sin.dato");
        float centroDatos = izq + anchoDatos / 2;
        float baseNombre = y + lineaCabeceraAnverso - AIRE_SOBRE_NOMBRE - ALTURA_MAYUSCULA * TAM_NOMBRE;
        Chunk textoNombre = new Chunk(nombre, fuente(TAM_NOMBRE, BOLD, TEXTO));
        float escala = escalaNombre(nombre, anchoDatos);
        if (escala < 1f) textoNombre.setHorizontalScaling(escala);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(textoNombre), centroDatos, baseNombre, 0);
        Chunk etiquetaNombre = new Chunk(etiquetaDe("nombres"), fuente(TAM_ETIQUETA, MEDIUM, AZUL));
        etiquetaNombre.setCharacterSpacing(0.2f);
        float baseEtiquetaNombre = baseNombre - SEPARACION_NOMBRE_ETIQUETA - ALTURA_MAYUSCULA * TAM_ETIQUETA;
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(etiquetaNombre), centroDatos,
                baseEtiquetaNombre, 0);

        // CÉDULA | RECINTO | MESA: valores arriba y etiquetas debajo, todo centrado en su columna. La zona de
        // valores tiene la altura de dos líneas del recinto; los valores de una línea se centran en ella y las
        // etiquetas de la fila comparten la misma línea base. La mesa (un dígito) ocupa una columna angosta.
        var recinto = reporte.getRecinto();
        String mesa = texto(reporte.getMesa().getNombre());
        float anchoMesa = Math.max(new Chunk(etiquetaDe("mesa"), fuente(TAM_ETIQUETA, MEDIUM, AZUL)).getWidthPoint(),
                new Chunk(mesa.isEmpty() ? "0" : mesa, fuente(TAM_DATO, MEDIUM, TEXTO)).getWidthPoint());
        float inicioMesa = derecha - anchoMesa;
        Font fuenteCedula = fuente(TAM_DATO, MEDIUM, TEXTO);
        float anchoCedula = Math.max(new Chunk("0000000000", fuenteCedula).getWidthPoint(),
                new Chunk(etiquetaDe("documento"), fuente(TAM_ETIQUETA, MEDIUM, AZUL)).getWidthPoint());
        float inicioRecinto = izq + anchoCedula + ESPACIO_COLUMNAS;
        float anchoRecinto = inicioMesa - ESPACIO_COLUMNAS - inicioRecinto;
        float centroCedula = izq + anchoCedula / 2;
        float centroRecinto = inicioRecinto + anchoRecinto / 2;
        float centroMesa = inicioMesa + anchoMesa / 2;

        float techoFila = baseEtiquetaNombre - AIRE_BAJO_NOMBRES;
        float altoValores = altoValoresRecinto();
        float centroValores = techoFila - altoValores / 2;
        float baseDato = centroValores - ALTURA_MAYUSCULA * TAM_DATO / 2;
        datoCentrado(cb, texto(persona.documento()), centroCedula, baseDato, anchoCedula, MEDIUM, TAM_DATO, 4.4f);
        // Recinto a TAM_RECINTO fijo, en una línea o, si no cabe, en dos líneas equilibradas (sin recortes).
        String nombreRecinto = recinto == null ? "" : normalizarEspacios(recinto.getNombre());
        if (nombreRecinto.isEmpty()) nombreRecinto = mensaje("sin.dato");
        Lineas lineasRecinto = lineasCentradas(nombreRecinto, anchoRecinto, TAM_RECINTO, 2);
        int n = lineasRecinto.lineas().size();
        float altoRecinto = ALTURA_MAYUSCULA * TAM_RECINTO + (n - 1) * TAM_RECINTO * INTERLINEA_IGLESIA;
        float baseRecinto = centroValores + altoRecinto / 2 - ALTURA_MAYUSCULA * TAM_RECINTO;
        for (int i = 0; i < n; i++) {
            centrado(cb, lineasRecinto.lineas().get(i), centroRecinto, baseRecinto - i * TAM_RECINTO * INTERLINEA_IGLESIA,
                    TAM_RECINTO, lineasRecinto.escala());
        }
        datoCentrado(cb, mesa, centroMesa, baseDato, anchoMesa, MEDIUM, TAM_DATO, 4.4f);
        float baseEtiquetas = techoFila - altoValores - SEPARACION_VALOR_ETIQUETA - ALTURA_MAYUSCULA * TAM_ETIQUETA;
        etiquetaCentrada(cb, etiquetaDe("documento"), centroCedula, baseEtiquetas);
        etiquetaCentrada(cb, etiquetaDe("recinto"), centroRecinto, baseEtiquetas);
        etiquetaCentrada(cb, etiquetaDe("mesa"), centroMesa, baseEtiquetas);

        // IGLESIA / COMUNIDAD: a todo el ancho y centradas, tal como vienen de la base (solo espacios
        // normalizados, sin separador). Iglesia a TAM_IGLESIA fijo en una línea o, si no cabe, en dos líneas
        // equilibradas; comunidad debajo a TAM_COMUNIDAD fijo; etiqueta inmediatamente debajo. El bloque se
        // centra en vertical entre la fila CÉDULA | RECINTO | MESA y la fila PROVINCIA | CANTÓN | PARROQUIA.
        String iglesia = normalizarEspacios(persona.iglesia());
        String comunidad = normalizarEspacios(persona.comunidad());
        if (comunidad.equalsIgnoreCase(iglesia)) comunidad = "";
        if (iglesia.isEmpty()) {
            iglesia = comunidad.isEmpty() ? mensaje("sin.dato") : comunidad;
            comunidad = "";
        }
        Lineas lineasIglesia = lineasCentradas(iglesia, anchoDatos, TAM_IGLESIA, MAX_LINEAS_IGLESIA);
        float escalaComunidad = escalaTexto(comunidad, anchoDatos, TAM_COMUNIDAD);
        float altoBloque = altoBloqueIglesia(lineasIglesia.lineas().size(), !comunidad.isEmpty());
        float techoHueco = baseEtiquetas;
        float pisoHueco = y + TECHO_TERRITORIO;
        float base = (techoHueco + pisoHueco) / 2 + altoBloque / 2 - ALTURA_MAYUSCULA * TAM_IGLESIA;
        for (int i = 0; i < lineasIglesia.lineas().size(); i++) {
            if (i > 0) base -= TAM_IGLESIA * INTERLINEA_IGLESIA;
            centrado(cb, lineasIglesia.lineas().get(i), centroDatos, base, TAM_IGLESIA, lineasIglesia.escala());
        }
        if (!comunidad.isEmpty()) {
            base -= SALTO_COMUNIDAD;
            centrado(cb, comunidad, centroDatos, base, TAM_COMUNIDAD, escalaComunidad);
        }
        etiquetaCentrada(cb, etiquetaDe("iglesia.comunidad"), centroDatos,
                base - SEPARACION_IGLESIA_ETIQUETA - ALTURA_MAYUSCULA * TAM_ETIQUETA);

        // PROVINCIA | CANTÓN | PARROQUIA del recinto, en tres columnas: valor arriba y etiqueta debajo, centrados.
        float baseTerritorio = y + TECHO_TERRITORIO - ALTURA_MAYUSCULA * TAM_TERRITORIO;
        float baseEtiquetaTerritorio = baseTerritorio - SEPARACION_VALOR_ETIQUETA - ALTURA_MAYUSCULA * TAM_ETIQUETA;
        float columna = anchoDatos / 3;
        String[][] territorio = {
            {"provincia", recinto == null ? "" : texto(recinto.getProvinciaNombre())},
            {"canton", recinto == null ? "" : texto(recinto.getCantonNombre())},
            {"parroquia", recinto == null ? "" : texto(recinto.getUbicacionNombre())}};
        for (int i = 0; i < territorio.length; i++) {
            float centro = izq + i * columna + columna / 2;
            datoCentrado(cb, territorio[i][1], centro, baseTerritorio, columna - 4f, REGULAR, TAM_TERRITORIO, 4.2f);
            etiquetaCentrada(cb, etiquetaDe(territorio[i][0]), centro, baseEtiquetaTerritorio);
        }

        codigoVertical(cb, codigo, x, y);
        numeroPadron(cb, persona.numero(), x, y);
    }

    /**
     * Número de la persona en el padrón impreso («N.º 12»), centrado bajo el código de barras, fuera de su
     * zona silenciosa. Sin número (p. ej. en vistas previas) no se imprime nada.
     */
    private static void numeroPadron(PdfContentByte cb, Integer numero, float x, float y) {
        if (numero == null) return;
        Chunk texto = new Chunk(Constantes.getMensaje("reportesMesa.certificados.numero", numero),
                fuente(TAM_NUMERO, BOLD, TEXTO));
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(texto), x + ANCHO - MARCO - ANCHO_COLUMNA / 2,
                y + BASE_NUMERO, 0);
    }

    /** Número del padrón bajo el código: cuerpo y línea base (sobre el pie). */
    static final float TAM_NUMERO = 5.6f;
    static final float BASE_NUMERO = MARCO + ALTO_PIE + 3f;

    /**
     * Separación entre el bloque «NOMBRES:» y los valores de la fila CÉDULA | RECINTO | MESA, y borde
     * superior (desde el pie del certificado) de los valores de PROVINCIA | CANTÓN | PARROQUIA. Las
     * etiquetas van debajo de los valores.
     */
    private static final float AIRE_BAJO_NOMBRES = 10f;
    private static final float ESPACIO_COLUMNAS = 4f;
    static final float TECHO_TERRITORIO = 31f;
    private static final float TAM_TERRITORIO = 5.4f;
    /** De la línea base del valor a las mayúsculas de su etiqueta (deja libre el descendente). */
    private static final float SEPARACION_VALOR_ETIQUETA = 2.2f;

    /** Alto de la zona de valores de la fila RECINTO: dos líneas del recinto. */
    private static float altoValoresRecinto() {
        return ALTURA_MAYUSCULA * TAM_RECINTO + TAM_RECINTO * INTERLINEA_IGLESIA;
    }

    /** Etiqueta de campo (mayúsculas, azul, 500) centrada en {@code centro}. */
    private static void etiquetaCentrada(PdfContentByte cb, String etiqueta, float centro, float base) {
        Chunk texto = new Chunk(etiqueta.toUpperCase(Locale.ROOT), fuente(TAM_ETIQUETA, MEDIUM, AZUL));
        texto.setCharacterSpacing(0.2f);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(texto), centro, base, 0);
    }

    /** Valor de una línea centrado en {@code centro}: reduce el cuerpo hasta {@code minimo} y, si aún no cabe, «…». */
    private static void datoCentrado(PdfContentByte cb, String valor, float centro, float base, float ancho,
            TipografiaPdf.Peso peso, float tamano, float minimo) {
        String contenido = valor == null || valor.isEmpty() ? mensaje("sin.dato") : valor;
        float cuerpo = ajustarCuerpo(contenido, peso, tamano, minimo, ancho);
        Font fuente = fuente(cuerpo, peso, TEXTO);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(recortar(contenido, fuente, ancho), fuente),
                centro, base, 0);
    }

    /**
     * Code 128 en vertical bajo el emblema: plantilla vectorial girada 90°. Quedan libres 10 módulos en
     * cada extremo (zona silenciosa) dentro de la columna.
     */
    private void codigoVertical(PdfContentByte cb, String codigo, float x, float y) throws DocumentException {
        Barcode128 barras = new Barcode128();
        barras.setCodeType(Barcode128.CODE128);
        barras.setCode(codigo);
        barras.setFont(null);
        barras.setX(MODULO_BARRAS);
        barras.setBarHeight(ALTO_BARRAS);
        PdfTemplate plantilla = barras.createTemplateWithBarcode(cb, BaseColor.BLACK, BaseColor.BLACK);
        float largo = plantilla.getWidth();
        float disponible = (techoAnverso() - LADO_EMBLEMA - 3f) - yCodigo();
        if (largo + 20 * MODULO_BARRAS > disponible) {
            throw new DocumentException("El codigo de barras no cabe bajo el emblema");
        }
        // Centrado en el espacio libre bajo el emblema; giro de 90° (lectura de abajo hacia arriba).
        float base = y + yCodigo() + (disponible - largo) / 2;
        cb.addTemplate(plantilla, 0, 1, -1, 0, x + xCodigo(), base);
    }

    /** Largo del código vertical (pt) para un código dado; para verificaciones. */
    static float largoCodigo(String codigo) {
        Barcode128 barras = new Barcode128();
        barras.setCode(codigo);
        barras.setFont(null);
        barras.setX(MODULO_BARRAS);
        barras.setBarHeight(ALTO_BARRAS);
        return barras.getBarcodeSize().getWidth();
    }

    static float disponibleCodigo() {
        return (techoAnverso() - LADO_EMBLEMA - 3f) - yCodigo();
    }

    // ------------------------------------------------------------------------------------------
    // Iglesia y comunidad centradas a cuerpo fijo (sin abreviaturas ni recortes).
    // ------------------------------------------------------------------------------------------

    /** Líneas de un texto y su escala horizontal común (1 = sin estrechar). */
    record Lineas(List<String> lineas, float escala) { }

    /**
     * Reparte el texto en hasta {@code maxLineas} (1 o 2) líneas que quepan en {@code ancho} al cuerpo fijo:
     * una sola si cabe; si no, el corte entre palabras que deja las dos líneas más parejas. Solo si ningún
     * reparto cabe (caso excepcional), se estrecha en horizontal lo justo, sin recortar.
     */
    static Lineas lineasCentradas(String texto, float ancho, float cuerpo, int maxLineas) {
        float entero = anchoRegular(texto, cuerpo);
        if (entero <= ancho || maxLineas < 2) return new Lineas(List.of(texto), escala(entero, ancho));
        String[] palabras = texto.split(" ");
        if (palabras.length < 2) return new Lineas(List.of(texto), escala(entero, ancho));
        List<String> mejor = null;
        float mejorMaximo = Float.MAX_VALUE;
        for (int corte = 1; corte < palabras.length; corte++) {
            String primera = String.join(" ", Arrays.copyOfRange(palabras, 0, corte));
            String segunda = String.join(" ", Arrays.copyOfRange(palabras, corte, palabras.length));
            float maximo = Math.max(anchoRegular(primera, cuerpo), anchoRegular(segunda, cuerpo));
            if (maximo < mejorMaximo) {
                mejorMaximo = maximo;
                mejor = List.of(primera, segunda);
            }
        }
        return new Lineas(mejor, escala(mejorMaximo, ancho));
    }

    /** Escala horizontal para que un texto de una línea quepa en {@code ancho} al cuerpo fijo. */
    static float escalaTexto(String texto, float ancho, float cuerpo) {
        return texto.isEmpty() ? 1f : escala(anchoRegular(texto, cuerpo), ancho);
    }

    private static float escala(float natural, float ancho) {
        return natural <= ancho ? 1f : (float) Math.floor(ancho / natural * 1000f) / 1000f;
    }

    static float anchoRegular(String texto, float cuerpo) {
        return new Chunk(texto, fuente(cuerpo, REGULAR, TEXTO)).getWidthPoint();
    }

    /** Alto del bloque iglesia + comunidad + etiqueta, desde las mayúsculas de la primera línea. */
    static float altoBloqueIglesia(int lineasIglesia, boolean conComunidad) {
        return ALTURA_MAYUSCULA * TAM_IGLESIA + (lineasIglesia - 1) * TAM_IGLESIA * INTERLINEA_IGLESIA
                + (conComunidad ? SALTO_COMUNIDAD : 0f) + SEPARACION_IGLESIA_ETIQUETA
                + ALTURA_MAYUSCULA * TAM_ETIQUETA;
    }

    /** Texto Regular centrado en {@code centro}, estrechado en horizontal si {@code escala} < 1. */
    private static void centrado(PdfContentByte cb, String texto, float centro, float base, float cuerpo,
            float escala) {
        Chunk chunk = new Chunk(texto, fuente(cuerpo, REGULAR, TEXTO));
        if (escala < 1f) chunk.setHorizontalScaling(escala);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(chunk), centro, base, 0);
    }

    // ------------------------------------------------------------------------------------------
    // Nombre completo en una línea (sin abreviaturas ni recortes).
    // ------------------------------------------------------------------------------------------

    /**
     * Nombres y apellidos tal como están registrados, con los espacios normalizados: sin espacios al inicio
     * ni al final y uno solo entre palabras (incluye tabuladores, saltos y espacios no separables). Solo
     * afecta a lo impreso; el DTO y la base de datos no se modifican.
     */
    static String nombreCompleto(String nombres, String apellidos) {
        return normalizarEspacios(normalizarEspacios(nombres) + " " + normalizarEspacios(apellidos));
    }

    private static final Pattern ESPACIOS = Pattern.compile("[\\s\\p{Z}\\u200B\\uFEFF]+");

    static String normalizarEspacios(String valor) {
        return valor == null ? "" : ESPACIOS.matcher(valor).replaceAll(" ").trim();
    }

    /**
     * Escala horizontal del nombre al cuerpo fijo {@link #TAM_NOMBRE}: 1 si cabe en {@code ancho} (lo normal) y,
     * solo si un nombre excepcional no cabe, la proporción que lo estrecha en horizontal sin cambiar su altura
     * ni su cuerpo (nunca se recorta ni se desborda). Ancho real de los glifos de Montserrat Bold.
     */
    static float escalaNombre(String nombre, float ancho) {
        float natural = anchoNombre(nombre);
        return natural <= ancho ? 1f : (float) Math.floor(ancho / natural * 1000f) / 1000f;
    }

    /** Ancho natural (pt) del nombre al cuerpo fijo. */
    static float anchoNombre(String nombre) {
        return new Chunk(nombre, fuente(TAM_NOMBRE, BOLD, TEXTO)).getWidthPoint();
    }

    /** Ancho de la zona de datos del anverso (desde el margen hasta la columna del código); 168,6 pt. */
    static float anchoDatos() {
        return ANCHO - MARCO - ANCHO_COLUMNA - 3f - MARGEN_DATOS;
    }

    // ------------------------------------------------------------------------------------------
    // Utilidades de texto.
    // ------------------------------------------------------------------------------------------

    /** Etiqueta del campo en mayúsculas (azul, 500), sobre su valor. */
    private static void etiqueta(PdfContentByte cb, String etiqueta, float x, float base) {
        Chunk texto = new Chunk(etiqueta.toUpperCase(Locale.ROOT), fuente(TAM_ETIQUETA, MEDIUM, AZUL));
        texto.setCharacterSpacing(0.2f);
        ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(texto), x, base, 0);
    }

    /** Valor en una línea: reduce el cuerpo hasta {@code minimo} y, si aún no cabe, recorta con «…». */
    private static void dato(PdfContentByte cb, String valor, float x, float base, float ancho,
            TipografiaPdf.Peso peso, float tamano, float minimo) {
        String contenido = valor == null || valor.isEmpty() ? mensaje("sin.dato") : valor;
        float cuerpo = ajustarCuerpo(contenido, peso, tamano, minimo, ancho);
        Font fuente = fuente(cuerpo, peso, TEXTO);
        ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(recortar(contenido, fuente, ancho), fuente),
                x, base, 0);
    }

    /** Texto ya ajustado: contenido (quizá recortado con «…»), cuerpo y número de líneas. */
    record Ajuste(String texto, float cuerpo, int lineas) {
        float interlineado() {
            return cuerpo * 1.18f;
        }
    }

    /**
     * Ajusta un texto a un ancho en hasta {@code maxLineas}: primero en una línea (de {@code maximo} a
     * {@code minimoUnaLinea}), luego en más líneas (de {@code maximo} a {@code minimo}) y, solo si aún no
     * cabe, recorta con «…» al final.
     */
    static Ajuste ajustar(PdfContentByte cb, String valor, float ancho, int maxLineas, float maximo,
            float minimoUnaLinea, float minimo, TipografiaPdf.Peso peso) throws DocumentException {
        String contenido = valor == null || valor.isEmpty() ? mensaje("sin.dato") : valor;
        for (int lineas = 1; lineas <= maxLineas; lineas++) {
            float limite = lineas == 1 ? minimoUnaLinea : minimo;
            for (float cuerpo = maximo; cuerpo >= limite - 0.01f; cuerpo -= 0.2f) {
                if (cabe(cb, contenido, cuerpo, lineas, ancho, peso)) return new Ajuste(contenido, cuerpo, lineas);
            }
        }
        String recortado = contenido;
        while (recortado.length() > 1 && !cabe(cb, recortado + "…", minimo, maxLineas, ancho, peso)) {
            recortado = recortado.substring(0, recortado.length() - 1).stripTrailing();
        }
        return new Ajuste(recortado + "…", minimo, maxLineas);
    }

    private static boolean cabe(PdfContentByte cb, String contenido, float cuerpo, int lineas, float ancho,
            TipografiaPdf.Peso peso) throws DocumentException {
        Ajuste prueba = new Ajuste(contenido, cuerpo, lineas);
        return !ColumnText.hasMoreText(columna(cb, prueba, 0, 0, ancho, peso, TEXTO, Element.ALIGN_LEFT).go(true));
    }

    /** Escribe el texto ajustado con su primera línea base en {@code primeraBase}. */
    static void escribir(PdfContentByte cb, Ajuste ajuste, float x, float primeraBase, float ancho,
            TipografiaPdf.Peso peso, BaseColor color, int alineacion) throws DocumentException {
        columna(cb, ajuste, x, primeraBase, ancho, peso, color, alineacion).go();
    }

    private static ColumnText columna(PdfContentByte cb, Ajuste ajuste, float x, float primeraBase, float ancho,
            TipografiaPdf.Peso peso, BaseColor color, int alineacion) {
        float interlineado = ajuste.interlineado();
        ColumnText columna = new ColumnText(cb);
        // La columna admite exactamente {@code lineas} líneas desde la primera línea base.
        columna.setSimpleColumn(new Phrase(ajuste.texto(), fuente(ajuste.cuerpo(), peso, color)), x,
                primeraBase - (ajuste.lineas() - 1) * interlineado - 1.5f, x + ancho, primeraBase + interlineado,
                interlineado, alineacion);
        return columna;
    }

    private static float ajustarCuerpo(String contenido, TipografiaPdf.Peso peso, float maximo, float minimo,
            float ancho) {
        float cuerpo = maximo;
        while (cuerpo > minimo && new Chunk(contenido, fuente(cuerpo, peso, TEXTO)).getWidthPoint() > ancho) {
            cuerpo -= 0.2f;
        }
        return cuerpo;
    }

    /** Recorta por caracteres con «…» solo si, al cuerpo mínimo, el texto aún excede el ancho. */
    static String recortar(String contenido, Font fuente, float ancho) {
        if (new Chunk(contenido, fuente).getWidthPoint() <= ancho) return contenido;
        String base = contenido;
        while (!base.isEmpty() && new Chunk(base + "…", fuente).getWidthPoint() > ancho) {
            base = base.substring(0, base.length() - 1).stripTrailing();
        }
        return base + "…";
    }

    private void ajustarYCentrar(PdfContentByte cb, String contenido, float centro, float y,
            float ancho, float tamano, TipografiaPdf.Peso peso, BaseColor color) {
        float cuerpo = tamano;
        while (cuerpo > 4f && new Chunk(contenido, fuente(cuerpo, peso, color)).getWidthPoint() > ancho) {
            cuerpo -= 0.2f;
        }
        centrar(cb, contenido, centro, y, cuerpo, peso, color);
    }

    private static void linea(PdfContentByte cb, float desde, float y, float hasta, BaseColor color, float grosor) {
        cb.saveState();
        cb.setColorStroke(color);
        cb.setLineWidth(grosor);
        cb.moveTo(desde, y);
        cb.lineTo(hasta, y);
        cb.stroke();
        cb.restoreState();
    }

    private static void centrar(PdfContentByte cb, String texto, float x, float y,
            float tamano, TipografiaPdf.Peso peso, BaseColor color) {
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                new Phrase(texto, fuente(tamano, peso, color)), x, y, 0);
    }

    private static Font fuente(float tamano, TipografiaPdf.Peso peso, BaseColor color) {
        return TipografiaPdf.fuente(peso, tamano, color);
    }

    /** Etiqueta de campo en mayúsculas con dos puntos: «CÉDULA:». */
    private static String etiquetaDe(String clave) {
        return mensaje(clave).toUpperCase(Locale.ROOT) + ":";
    }

    private static String mensaje(String clave) {
        return Constantes.getMensaje("reportesMesa.certificados." + clave);
    }

    private static String texto(String valor) {
        return valor != null ? valor.replaceAll("\\s+", " ").trim() : "";
    }
}
