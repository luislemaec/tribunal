package ec.com.antenasur.itext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.ListItem;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.Barcode128;
import com.itextpdf.text.pdf.ColumnText;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfName;
import com.itextpdf.text.pdf.PdfTemplate;
import com.itextpdf.text.pdf.PdfWriter;

import ec.com.antenasur.dto.CredencialJrvDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;
import ec.com.antenasur.util.Constantes;

/**
 * Credenciales oficiales de los miembros de la JRV: tarjeta vertical CR80 (54 × 85,6 mm), anverso y
 * reverso, nueve por hoja A4 para impresión a doble cara (borde largo) y corte.
 *
 * <p>La plantilla gráfica (decoración, logos y textos fijos) se dibuja una vez por cara en un Form
 * XObject y se reutiliza; los datos de cada miembro se escriben aparte, con ajuste automático dentro de
 * áreas fijas. No consulta ni modifica persistencia.
 */
final class CredencialesJrvPDF {

    static final float ANCHO = 53.98f * 72f / 25.4f;
    static final float ALTO = 85.6f * 72f / 25.4f;
    static final int COLUMNAS = 3;
    static final int FILAS = 3;
    static final int POR_HOJA = COLUMNAS * FILAS;

    // Colores oficiales: azul del logo TEC (#004385), azul CONPOCIIECH (#293180) y celeste del emblema.
    private static final BaseColor AZUL = TipografiaPdf.AZUL;
    private static final BaseColor MARINO = FondoCredencialJrv.AZUL_CONPOCIIECH;
    private static final BaseColor CELESTE = FondoCredencialJrv.CELESTE;
    private static final BaseColor TEXTO = new BaseColor(0x1E, 0x24, 0x2A);
    private static final BaseColor SUAVE = new BaseColor(0x5A, 0x64, 0x6E);

    private static final TipografiaPdf.Peso REGULAR = TipografiaPdf.Peso.REGULAR;
    private static final TipografiaPdf.Peso MEDIUM = TipografiaPdf.Peso.MEDIUM;
    private static final TipografiaPdf.Peso BOLD = TipografiaPdf.Peso.BOLD;

    /** Margen interior visible: ningún texto dinámico se acerca más al borde de corte. */
    static final float MARGEN = 11f;
    private static final float ANCHO_UTIL = ANCHO - 2 * MARGEN;

    /** Code 128: módulo mínimo aceptado (0,16 mm) y zona silenciosa de 10 módulos por lado. */
    static final float MODULO_MINIMO = 0.45f;
    private static final float MODULO_MAXIMO = 0.8f;
    private static final float ALTO_BARRAS = 15f;

    private final byte[] logoSvg;
    private final Image emblema;
    private PdfTemplate logoTec;
    private PdfTemplate fondoAnverso;
    private PdfTemplate fondoReverso;

    private CredencialesJrvPDF(byte[] logoSvg, Image emblema) {
        this.logoSvg = logoSvg;
        this.emblema = emblema;
    }

    static byte[] generar(ReporteMesaDTO contexto, List<CredencialJrvDTO> credenciales) throws DocumentException {
        if (contexto == null || contexto.getProceso() == null || contexto.getMesa() == null
                || credenciales == null || credenciales.isEmpty()) {
            throw new IllegalArgumentException("Proceso, mesa y miembros requeridos");
        }
        try {
            return new CredencialesJrvPDF(CertificadosVotacionPDF.Recursos.grafico("logo-tec-azul.svg"),
                    Image.getInstance(CertificadosVotacionPDF.Recursos.grafico("logo-conpociiech-emblema-150.png")))
                    .componer(contexto, credenciales);
        } catch (IOException e) {
            throw new DocumentException(e);
        }
    }

    private byte[] componer(ReporteMesaDTO contexto, List<CredencialJrvDTO> credenciales) throws DocumentException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document pdf = new Document(PageSize.A4, 0, 0, 0, 0);
        PdfWriter escritor = PdfWriter.getInstance(pdf, salida);
        // Tamaño real al imprimir y reverso alineado al voltear por el borde largo.
        escritor.addViewerPreference(PdfName.PRINTSCALING, PdfName.NONE);
        escritor.addViewerPreference(PdfName.DUPLEX, PdfName.DUPLEXFLIPLONGEDGE);
        PdfInstitucional.aplicarMetadata(pdf, mensaje("titulo"));
        pdf.open();
        Set<String> folios = new HashSet<>();
        try {
            logoTec = LogoTecVectorial.crearCompleto(escritor, logoSvg);
            fondoAnverso = crearFondo(escritor, true);
            fondoReverso = crearFondo(escritor, false);
            String proceso = texto(contexto.getProceso().getNombre()).toUpperCase(Locale.ROOT);
            String recinto = contexto.getRecinto() != null ? texto(contexto.getRecinto().getNombre()) : "";
            String mesa = texto(contexto.getMesa().getNombre());
            for (int inicio = 0; inicio < credenciales.size(); inicio += POR_HOJA) {
                int cantidad = Math.min(POR_HOJA, credenciales.size() - inicio);
                if (inicio > 0) pdf.newPage();
                PdfContentByte cb = escritor.getDirectContent();
                for (int i = 0; i < cantidad; i++) {
                    CredencialJrvDTO c = credenciales.get(inicio + i);
                    if (c.folio() == null || !folios.add(c.folio())) {
                        throw new DocumentException("Folio de credencial vacío o duplicado");
                    }
                    anverso(cb, c, proceso, recinto, mesa, x(i, false), y(i));
                    marcasCorte(cb, x(i, false), y(i));
                }
                pdf.newPage();
                cb = escritor.getDirectContent();
                for (int i = 0; i < cantidad; i++) {
                    reverso(cb, x(i, true), y(i));
                    marcasCorte(cb, x(i, true), y(i));
                }
            }
        } finally {
            pdf.close();
        }
        return salida.toByteArray();
    }

    /*
     * Impresión y recorte: 8 mm entre credenciales, 2 mm de sangrado (el fondo sale de la línea de
     * corte para tolerar desvíos) y marcas de corte de 3 mm en las esquinas, fuera del sangrado.
     */
    static final float MM = 72f / 25.4f;
    static final float SEPARACION = 8 * MM;
    static final float SANGRADO = 2 * MM;
    private static final float LARGO_MARCA = 3 * MM;
    /** Zona segura: textos y barras quedan al menos 3 mm dentro de la línea de corte. */
    static final float ZONA_SEGURA = 3 * MM;

    /** Columna espejada en el reverso para que cada cara coincida al imprimir a doble cara. */
    static float x(int posicion, boolean reverso) {
        int columna = posicion % COLUMNAS;
        if (reverso) columna = COLUMNAS - 1 - columna;
        float total = COLUMNAS * ANCHO + (COLUMNAS - 1) * SEPARACION;
        return (PageSize.A4.getWidth() - total) / 2 + columna * (ANCHO + SEPARACION);
    }

    static float y(int posicion) {
        int fila = posicion / COLUMNAS;
        float total = FILAS * ALTO + (FILAS - 1) * SEPARACION;
        return (PageSize.A4.getHeight() + total) / 2 - (fila + 1) * ALTO - fila * SEPARACION;
    }

    /** Marcas de corte en las cuatro esquinas, prolongando los bordes fuera del sangrado. */
    private static void marcasCorte(PdfContentByte cb, float x, float y) {
        float d = SANGRADO + 1.5f;
        cb.saveState();
        cb.setColorStroke(BaseColor.BLACK);
        cb.setLineWidth(0.25f);
        for (float bx : new float[] { x, x + ANCHO }) {
            for (float by : new float[] { y, y + ALTO }) {
                float hx = bx == x ? -1 : 1, vy = by == y ? -1 : 1;
                cb.moveTo(bx + hx * d, by);
                cb.lineTo(bx + hx * (d + LARGO_MARCA), by);
                cb.moveTo(bx, by + vy * d);
                cb.lineTo(bx, by + vy * (d + LARGO_MARCA));
            }
        }
        cb.stroke();
        cb.restoreState();
    }

    // ------------------------------------------------------------------------------------------
    // Plantilla gráfica (fija): decoración, logos y textos institucionales.
    // ------------------------------------------------------------------------------------------

    /**
     * Plantilla de una cara del tamaño de la credencial más el sangrado. Se dibuja en coordenadas de
     * la tarjeta (origen en la esquina de corte) y se coloca en (x - SANGRADO, y - SANGRADO).
     */
    private PdfTemplate crearFondo(PdfWriter escritor, boolean anverso) throws DocumentException {
        PdfTemplate t = escritor.getDirectContent().createTemplate(ANCHO + 2 * SANGRADO, ALTO + 2 * SANGRADO);
        t.concatCTM(1, 0, 0, 1, SANGRADO, SANGRADO);
        // Fondo vectorial oficial (mismo para ambas caras), con sangrado incluido.
        FondoCredencialJrv.dibujar(t, escritor, ANCHO, ALTO);
        // Logos lado a lado, bajo la banda superior y fuera de las esquinas decorativas.
        float baseNombre = logos(t, ALTO - TECHO_LOGOS);
        if (anverso) {
            centrar(t, mensaje("oficial"), ANCHO / 2, ALTO - BASE_OFICIAL, 8.6f, BOLD, AZUL, ANCHO_UTIL);
        } else {
            // Reverso: título, disposiciones de uso y dirección web sobre el área blanca.
            float baseTitulo = baseNombre - 14;
            centrar(t, mensaje("reverso.titulo"), ANCHO / 2, baseTitulo, 7.4f, BOLD, AZUL, ANCHO_UTIL);
            linea(t, ANCHO / 2 - 18, baseTitulo - 4.5f, ANCHO / 2 + 18, CELESTE, 0.8f);
            disposiciones(t, baseTitulo - 9, BASE_WEB + 9);
            centrar(t, mensaje("web"), ANCHO / 2, BASE_WEB, 6.2f, BOLD, MARINO, ANCHO - 2 * 24);
        }
        return t;
    }

    /*
     * Zonas libres del fondo (medidas sobre el diseño original, en pt de la tarjeta): banda
     * superior ~12 y hexágonos superiores izquierdos hasta ~28 desde arriba; diagonal superior
     * derecha que deja libre x < 127 a 31 pt del borde; triángulo inferior izquierdo de ~54 pt de alto
     * en el borde (45 pt de ancho) y hexágonos inferiores derechos de ~25 pt desde x = 128.
     */
    private static final float BASE_WEB = 50f;

    /**
     * Logo TEC (vectorial) a la izquierda y emblema de CONPOCIIECH con su nombre a la derecha, alineados
     * al centro del emblema. Devuelve la línea base del nombre, para ubicar lo que sigue debajo.
     */
    private float logos(PdfContentByte t, float techo) throws DocumentException {
        float anchoTec = 54;
        float escala = anchoTec / logoTec.getWidth();
        float altoTec = logoTec.getHeight() * escala;
        float ladoEmblema = 27;
        // El emblema queda a la izquierda de la diagonal superior derecha del fondo.
        float centroEmblema = 108;
        float centroBloque = techo - ladoEmblema / 2;
        t.addTemplate(logoTec, escala, 0, 0, escala, 20, centroBloque - altoTec / 2);
        emblema.scaleToFit(ladoEmblema, ladoEmblema);
        emblema.setAbsolutePosition(centroEmblema - ladoEmblema / 2, techo - ladoEmblema);
        t.addImage(emblema);
        float base = techo - ladoEmblema - 6.5f;
        ColumnText.showTextAligned(t, Element.ALIGN_CENTER,
                new Phrase(mensaje("organizacion"), fuente(5f, BOLD, MARINO)), centroEmblema, base, 0);
        return base;
    }

    /** Disposiciones de uso con viñetas; se reduce el cuerpo solo si el texto no cabe. */
    private void disposiciones(PdfContentByte t, float techo, float piso) throws DocumentException {
        String[] puntos = mensaje("reverso.disposiciones").split("\\|");
        for (float cuerpo = 6.2f; cuerpo >= 4.6f; cuerpo -= 0.2f) {
            com.itextpdf.text.List lista = new com.itextpdf.text.List(false, 7f);
            lista.setListSymbol(new Chunk("•", fuente(cuerpo, BOLD, AZUL)));
            for (String punto : puntos) {
                ListItem item = new ListItem(cuerpo * 1.38f, punto.trim(), fuente(cuerpo, REGULAR, TEXTO));
                item.setSpacingAfter(cuerpo * 0.55f);
                lista.add(item);
            }
            ColumnText columna = new ColumnText(t);
            columna.setSimpleColumn(MARGEN + 2, piso, ANCHO - MARGEN - 1, techo);
            columna.addElement(lista);
            if (!ColumnText.hasMoreText(columna.go(true))) {
                columna = new ColumnText(t);
                columna.setSimpleColumn(MARGEN + 2, piso, ANCHO - MARGEN - 1, techo);
                columna.addElement(lista);
                columna.go();
                return;
            }
        }
        throw new DocumentException("Las disposiciones exceden el reverso de la credencial");
    }

    // ------------------------------------------------------------------------------------------
    // Datos dinámicos de cada credencial.
    // ------------------------------------------------------------------------------------------

    private void anverso(PdfContentByte cb, CredencialJrvDTO c, String proceso, String recinto, String mesa,
            float x, float y) throws DocumentException {
        cb.addTemplate(fondoAnverso, x - SANGRADO, y - SANGRADO);
        float centro = x + ANCHO / 2;
        float techo = y + ALTO;
        // Proceso electoral (una línea, se reduce si es extenso).
        centrar(cb, proceso.isEmpty() ? mensaje("sin.dato") : proceso, centro, techo - BASE_PROCESO, 6.6f, MEDIUM,
                TEXTO, ANCHO_UTIL);
        // Apellidos y nombres: hasta dos líneas, centrados en su área.
        String nombre = (texto(c.apellidos()) + " " + texto(c.nombres())).trim().toUpperCase(Locale.ROOT);
        bloqueCentrado(cb, nombre.isEmpty() ? mensaje("sin.dato") : nombre, x + MARGEN, techo - PISO_NOMBRE,
                ANCHO_UTIL, PISO_NOMBRE - TECHO_NOMBRE, 8.6f, 5.6f, MEDIUM, AZUL);
        // Franja del cargo.
        franjaCargo(cb, texto(c.cargo()).toUpperCase(Locale.ROOT), x, techo - PISO_FRANJA, PISO_FRANJA - TECHO_FRANJA);
        // Cédula, recinto (hasta dos líneas) y mesa: etiqueta y valor sobre la misma línea base.
        float etiquetaX = x + MARGEN + 2;
        float valorX = x + MARGEN + 34;
        float anchoValor = ANCHO - MARGEN - 34 - MARGEN;
        float base = techo - BASE_DATOS;
        base = dato(cb, mensaje("cedula"), texto(c.cedula()), etiquetaX, valorX, base, anchoValor, 1);
        base = dato(cb, mensaje("recinto"), recinto, etiquetaX, valorX, base, anchoValor, 2);
        float ultima = dato(cb, mensaje("mesa"), mesa, etiquetaX, valorX, base, anchoValor, 1) + PASO_DATOS;
        // Las barras empiezan bajo la última fila de datos con al menos 8 pt de separación.
        if (ultima - 8 < y + BASE_BARRAS + ALTO_BARRAS) {
            throw new DocumentException("Los datos invaden el área del código de barras");
        }
        codigoBarras(cb, c.folio(), x, y + BASE_BARRAS);
    }

    /*
     * Distribución vertical del anverso, medida desde el borde superior (pt): logos, proceso, título,
     * nombre, franja del cargo y datos; las barras se ubican desde el borde inferior.
     */
    private static final float TECHO_LOGOS = 31f;
    private static final float BASE_PROCESO = 77f;
    private static final float BASE_OFICIAL = 87f;
    private static final float TECHO_NOMBRE = 90f;
    private static final float PISO_NOMBRE = 110f;
    private static final float TECHO_FRANJA = 113f;
    private static final float PISO_FRANJA = 129f;
    private static final float BASE_DATOS = 141f;
    private static final float PASO_DATOS = 9.6f;
    private static final float BASE_BARRAS = 52f;

    private void reverso(PdfContentByte cb, float x, float y) {
        cb.addTemplate(fondoReverso, x - SANGRADO, y - SANGRADO);
    }

    /** Franja del cargo, de margen a margen, en azul TEC sólido (sin degradado) y texto blanco. */
    private void franjaCargo(PdfContentByte cb, String cargo, float x, float base, float alto) {
        cb.saveState();
        cb.setColorFill(AZUL);
        cb.rectangle(x + MARGEN - 4, base, ANCHO - 2 * MARGEN + 8, alto);
        cb.fill();
        cb.restoreState();
        centrar(cb, cargo.isEmpty() ? mensaje("sin.dato") : cargo, x + ANCHO / 2, base + alto / 2 - 2.6f, 8.2f, BOLD,
                BaseColor.WHITE, ANCHO - 2 * MARGEN);
    }

    /** Etiqueta en negrita y valor regular; devuelve la base de la fila siguiente. */
    private float dato(PdfContentByte cb, String etiqueta, String valor, float etiquetaX, float valorX, float base,
            float anchoValor, int lineasMax) throws DocumentException {
        ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(etiqueta, fuente(6.4f, BOLD, MARINO)),
                etiquetaX, base, 0);
        String contenido = ": " + (valor == null || valor.isEmpty() ? mensaje("sin.dato") : valor);
        float leading = 7.0f;
        for (float cuerpo = 6.2f; cuerpo >= 4.6f; cuerpo -= 0.2f) {
            ColumnText columna = new ColumnText(cb);
            Phrase frase = new Phrase(contenido, fuente(cuerpo, REGULAR, TEXTO));
            // Primera línea base = techo - leading: coincide con la de la etiqueta.
            float techo = base + leading;
            columna.setSimpleColumn(frase, valorX, techo - leading * lineasMax - 2, valorX + anchoValor, techo, leading,
                    Element.ALIGN_LEFT);
            if (!ColumnText.hasMoreText(columna.go(true))) {
                columna.setText(frase);
                columna.setYLine(techo);
                columna.go();
                int lineas = Math.max(1, columna.getLinesWritten());
                return base - leading * (lineas - 1) - PASO_DATOS;
            }
        }
        throw new DocumentException("Los datos exceden el área de la credencial");
    }

    /** Code 128 con el folio, centrado, con zona silenciosa y el folio legible debajo. */
    private void codigoBarras(PdfContentByte cb, String folio, float x, float base) throws DocumentException {
        Barcode128 barras = new Barcode128();
        barras.setCode(folio);
        barras.setFont(null);
        barras.setX(1f);
        float modulos = barras.getBarcodeSize().getWidth();
        // Las barras quedan dentro de la zona segura; la zona silenciosa (10 módulos) puede ocuparla.
        float modulo = Math.min(MODULO_MAXIMO, (ANCHO - 2 * ZONA_SEGURA) / modulos);
        if (modulo < MODULO_MINIMO) {
            throw new DocumentException("El código de barras no cabe con un módulo legible");
        }
        barras.setX(modulo);
        barras.setBarHeight(ALTO_BARRAS);
        Image imagen = barras.createImageWithBarcode(cb, BaseColor.BLACK, BaseColor.BLACK);
        // Fondo blanco bajo las barras y su zona silenciosa: ninguna textura las cruza.
        float ancho = imagen.getScaledWidth() + 20 * modulo;
        cb.saveState();
        cb.setColorFill(BaseColor.WHITE);
        cb.rectangle(x + (ANCHO - ancho) / 2, base - 1, ancho, ALTO_BARRAS + 2);
        cb.fill();
        cb.restoreState();
        imagen.setAbsolutePosition(x + (ANCHO - imagen.getScaledWidth()) / 2, base);
        cb.addImage(imagen);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(folio, fuente(5f, MEDIUM, SUAVE)),
                x + ANCHO / 2, base - 7, 0);
    }

    static float moduloCodigo(String folio) {
        Barcode128 barras = new Barcode128();
        barras.setCode(folio);
        barras.setFont(null);
        barras.setX(1f);
        return Math.min(MODULO_MAXIMO, (ANCHO - 2 * ZONA_SEGURA) / barras.getBarcodeSize().getWidth());
    }

    // ------------------------------------------------------------------------------------------
    // Utilidades de dibujo y texto.
    // ------------------------------------------------------------------------------------------

    /** Texto centrado en una línea que se reduce hasta caber en el ancho indicado. */
    private static void centrar(PdfContentByte cb, String contenido, float centro, float base, float tamano,
            TipografiaPdf.Peso peso, BaseColor color, float ancho) {
        float cuerpo = tamano;
        while (cuerpo > 4.4f && new Chunk(contenido, fuente(cuerpo, peso, color)).getWidthPoint() > ancho) {
            cuerpo -= 0.2f;
        }
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(contenido, fuente(cuerpo, peso, color)),
                centro, base, 0);
    }

    /** Bloque centrado en hasta dos líneas: reduce el cuerpo hasta que el texto completo cabe. */
    private static void bloqueCentrado(PdfContentByte cb, String contenido, float x, float piso, float ancho,
            float alto, float maximo, float minimo, TipografiaPdf.Peso peso, BaseColor color) throws DocumentException {
        for (float cuerpo = maximo; cuerpo >= minimo; cuerpo -= 0.2f) {
            float leading = cuerpo * 1.18f;
            Paragraph parrafo = new Paragraph(leading, contenido, fuente(cuerpo, peso, color));
            parrafo.setAlignment(Element.ALIGN_CENTER);
            ColumnText prueba = new ColumnText(cb);
            prueba.setSimpleColumn(x, piso, x + ancho, piso + alto);
            prueba.addElement(parrafo);
            int estado = prueba.go(true);
            if (!ColumnText.hasMoreText(estado) && prueba.getLinesWritten() <= 2) {
                // Centrado vertical dentro del área reservada.
                float usado = prueba.getLinesWritten() * leading;
                float techo = piso + alto - (alto - usado) / 2 + cuerpo * 0.18f;
                ColumnText columna = new ColumnText(cb);
                columna.setSimpleColumn(x, piso - 2, x + ancho, techo);
                columna.addElement(parrafo);
                columna.go();
                return;
            }
        }
        throw new DocumentException("El nombre excede el área de la credencial");
    }

    private static void lineaFina(PdfContentByte t, float x1, float y1, float x2, float y2, BaseColor color,
            float grosor) {
        t.saveState();
        t.setColorStroke(color);
        t.setLineWidth(grosor);
        t.moveTo(x1, y1);
        t.lineTo(x2, y2);
        t.stroke();
        t.restoreState();
    }

    private static void linea(PdfContentByte t, float x1, float y, float x2, BaseColor color, float grosor) {
        lineaFina(t, x1, y, x2, y, color, grosor);
    }

    private static Font fuente(float tamano, TipografiaPdf.Peso peso, BaseColor color) {
        return TipografiaPdf.fuente(peso, tamano, color);
    }

    private static String mensaje(String clave) {
        return Constantes.getMensaje("reportesMesa.credenciales." + clave);
    }

    private static String texto(String valor) {
        return valor != null ? valor.replaceAll("\\s+", " ").trim() : "";
    }
}
