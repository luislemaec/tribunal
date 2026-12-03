package ec.com.antenasur.itext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.faces.context.FacesContext;
import jakarta.servlet.http.HttpServletResponse;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.FontProvider;
import com.itextpdf.text.Image;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.itextpdf.text.pdf.Barcode;
import com.itextpdf.text.pdf.Barcode128;
import com.itextpdf.text.pdf.BarcodeQRCode;
import com.itextpdf.tool.xml.XMLWorkerHelper;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import ec.com.antenasur.util.RepositorioDocumentos;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import ec.com.antenasur.dto.EscrutinioDTO;
import ec.com.antenasur.dto.CertificadoVotacionDTO;
import ec.com.antenasur.dto.MiembroJRVDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;

/**
 *
 * Genera documentos PDF
 *
 */
public class ReportePFD {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ReportePFD.class);
    private static final BaseColor COLOR_INSTITUCIONAL = TipografiaPdf.AZUL;
    private static final BaseColor COLOR_CABECERA_TABLA = TipografiaPdf.FONDO_CABECERA;
    private static final BaseColor COLOR_BORDE_TABLA = TipografiaPdf.BORDE;
    private static final BaseColor COLOR_TEXTO_SECUNDARIO = TipografiaPdf.SECUNDARIO;
    private static final BaseColor COLOR_SUBTOTAL = new BaseColor(246, 248, 250);
    private static final BaseColor COLOR_TOTAL = new BaseColor(235, 241, 247);
    private static final float[] ANCHOS_ACTA_PARCIAL = new float[]{50, 18, 32};
    private static final int MAX_LISTAS_ACTA_PARCIAL = 9;
    /** Delegados de lista que firman el acta parcial. */
    private static final int DELEGADOS_ACTA_PARCIAL = 2;
    /**
     * El QR de acceso no se imprime en el acta (decisión del Tribunal): la emisión y sus
     * validaciones siguen activas y el Presidente ingresa con su usuario. En true vuelve a imprimirse.
     */
    private static final boolean QR_VISIBLE_ACTA_PARCIAL = false;
    /** Alto (≈ 8,5 mm) reservado para firmar sobre la línea. */
    private static final float ESPACIO_FIRMA_ACTA_PARCIAL = 24f;
    /** Letra de los bloques de firma y ancho común de sus líneas de llenado. */
    private static final float TAM_FIRMA_ACTA_PARCIAL = 7f;
    private static final float ANCHO_LINEA_FIRMA_ACTA_PARCIAL = 125f;
    /** Reintentos con casillas y espacios de firma menores cuando el acta no cabe en una hoja. */
    private static final int MAX_COMPACTACION_ACTA_PARCIAL = 2;
    /** Los documentos del acta se redactan en español, con independencia del servidor. */
    private static final java.util.Locale LOCALE_ES = new java.util.Locale("es", "EC");
    /**
     * Documento PDF que está construyendo el hilo actual.
     *
     * <p>Antes estos datos eran campos estáticos, compartidos por toda la
     * aplicación: si dos usuarios exportaban a la vez, el segundo sobrescribía el
     * documento del primero y el PDF salía mezclado o vacío. Cada petición usa
     * ahora su propio estado, y se libera al descargar o guardar el archivo.
     */
    private static final class DocumentoEnCurso {
        private ByteArrayOutputStream salida;
        private Document documento;
        private PdfWriter escritor;
        private PdfPTable tabla;
        private String codigo;
    }

    private static final ThreadLocal<DocumentoEnCurso> EN_CURSO = ThreadLocal.withInitial(DocumentoEnCurso::new);

    private static DocumentoEnCurso actual() {
        return EN_CURSO.get();
    }

    /** Libera el documento del hilo para no retenerlo en el pool de peticiones. */
    private static void liberar() {
        EN_CURSO.remove();
    }

    /** Certificados institucionales a doble cara, sin modificar el padron. */
    public static byte[] generarCertificadosVotacion(ReporteMesaDTO reporte,
            List<CertificadoVotacionDTO> personas, Date fechaSufragio) throws DocumentException {
        try {
            return CertificadosVotacionPDF.generar(reporte, personas, fechaSufragio,
                    CertificadosVotacionPDF.Recursos.delProyecto());
        } catch (IOException e) {
            throw new DocumentException(e);
        }
    }

    /** Credenciales oficiales de los miembros de la JRV (CR80, anverso y reverso, A4 recortable). */
    public static byte[] generarCredencialesJrv(ReporteMesaDTO contexto,
            List<ec.com.antenasur.dto.CredencialJrvDTO> credenciales) throws DocumentException {
        return CredencialesJrvPDF.generar(contexto, credenciales);
    }

    public static void nuevoPDF(String nombreReporte) {
        try {
            liberar();
            DocumentoEnCurso enCurso = actual();
            enCurso.codigo = nombreReporte;
            enCurso.salida = new ByteArrayOutputStream();
            PdfInstitucional.Contexto contexto = PdfInstitucional.crearA4(
                    enCurso.salida, nombreReporte, nombreReporte, LocalDateTime.now());
            enCurso.documento = contexto.documento();
            enCurso.escritor = contexto.writer();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void nuevoPDFHorizontal(String nombreReporte) {
        try {
            liberar();
            DocumentoEnCurso enCurso = actual();
            enCurso.codigo = nombreReporte;
            enCurso.salida = new ByteArrayOutputStream();
            PdfInstitucional.Contexto contexto = PdfInstitucional.crearA4Horizontal(
                    enCurso.salida, nombreReporte, nombreReporte, LocalDateTime.now());
            enCurso.documento = contexto.documento();
            enCurso.escritor = contexto.writer();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void creaTablaCabecera(int numColumns, float[] columWidth, String tableTitle,
            String[] listColumNames, Font fuente) {
        try {
            actual().tabla = new PdfPTable(numColumns);
            actual().tabla.setWidthPercentage(100);
            actual().tabla.setSpacingBefore(8f);
            actual().tabla.setSpacingAfter(10f);
            addTableToDocument(numColumns, columWidth, tableTitle, listColumNames, fuente);

        } catch (Exception e) {
            LOG.error("ERROR AL CREAR CABECERA DE TABLA PDF", e);
        }
    }

    public static void addTableHeader(int numColumns, String tableTitle, Font fuente) {

        Font fuenteTituloTabla = TipografiaPdf.Estilo.ENCABEZADO_TABLA.fuente(9, BaseColor.WHITE);
        PdfPCell cell = new PdfPCell(new Paragraph(tableTitle, fuenteTituloTabla));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPaddingTop(7f);
        cell.setPaddingBottom(7f);
        cell.setPaddingLeft(6f);
        cell.setPaddingRight(6f);
        cell.setBackgroundColor(COLOR_INSTITUCIONAL);
        cell.setBorderColor(COLOR_INSTITUCIONAL);
        cell.setColspan(numColumns);
        actual().tabla.addCell(cell);
    }

    public static void setMetadataDocument(Document document, String nombreReporte) {
        try {
            PdfInstitucional.aplicarMetadata(document, nombreReporte);
        } catch (Exception e) {
            LOG.error("ERROR AL ASIGNAR METADATOS PDF", e);
        }

    }

    /**
     * Genera el formulario en blanco de acta parcial para diligenciamiento manual.
     * El acta final con resultados pertenece exclusivamente al flujo de cierre.
     */
    public static byte[] generarActaParcial(ReporteMesaDTO reporte, String codigo,
            LocalDateTime fechaGeneracion, String usuario) throws DocumentException {
        return generarFormularioActaParcial(reporte, codigo, codigo, fechaGeneracion, usuario);
    }

    /** Conserva compatibilidad con los llamados preexistentes. */
    public static byte[] generarActaParcialPreelectoral(ReporteMesaDTO reporte, String codigo,
            LocalDateTime fechaGeneracion, String usuario) throws DocumentException {
        return generarFormularioActaParcial(reporte, codigo, codigo, fechaGeneracion, usuario);
    }

    public static byte[] generarFormularioActaParcial(ReporteMesaDTO reporte, String codigo,
            LocalDateTime fechaGeneracion, String usuario) throws DocumentException {
        return generarFormularioActaParcial(reporte, codigo, codigo, fechaGeneracion, usuario);
    }

    public static byte[] generarFormularioActaParcial(ReporteMesaDTO reporte, String folio,
            String codigoBarras, LocalDateTime fechaGeneracion, String usuario) throws DocumentException {
        return generarFormularioActaParcial(reporte, folio, codigoBarras, fechaGeneracion, usuario, null);
    }

    public static byte[] generarFormularioActaParcial(ReporteMesaDTO reporte, String folio,
            String codigoBarras, LocalDateTime fechaGeneracion, String usuario, String accesoQr) throws DocumentException {
        if (!ec.com.antenasur.security.qr.TokenActaQr.urlAccesoValida(accesoQr))
            throw new DocumentException(Constantes.getMensaje("actaQr.error.pdf.obligatorio"));
        if (reporte == null || reporte.getMesa() == null || reporte.getProceso() == null) {
            throw new DocumentException("No existe informacion suficiente para generar el acta parcial.");
        }
        var firmantes = reporte.getMiembrosJrv().stream().filter(ReportePFD::esFirmanteActaParcial).toList();
        if (firmantes.size() != 2 || firmantes.stream()
                .filter(m -> m.getCargoNombre().trim().toUpperCase(java.util.Locale.ROOT).startsWith("PRESIDENTE")).count() != 1)
            throw new DocumentException(Constantes.getMensaje("actaQr.error.pdf.firmantes"));
        // Si los datos reales (p. ej. nombres muy largos) no caben, se compone de nuevo más compacta.
        for (int compactacion = 0; compactacion <= MAX_COMPACTACION_ACTA_PARCIAL; compactacion++) {
            byte[] contenido = componerFormularioActaParcial(reporte, codigoBarras, fechaGeneracion, accesoQr,
                    compactacion);
            if (paginas(contenido) == 1) {
                return contenido;
            }
        }
        throw new DocumentException(Constantes.getMensaje("actaQr.error.pdf.paginas"));
    }

    private static byte[] componerFormularioActaParcial(ReporteMesaDTO reporte, String codigoBarras,
            LocalDateTime fechaGeneracion, String accesoQr, int compactacion) throws DocumentException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        PdfInstitucional.Contexto contexto;
        try {
            contexto = PdfInstitucional.crearA4ActaParcial(salida,
                    Constantes.getMensaje("reportesMesa.acta.titulo"),
                    reporte.getProceso().getNombre(), fechaGeneracion, codigoBarras);
        } catch (Exception e) {
            throw new DocumentException(e);
        }
        Document pdf = contexto.documento();
        try {
            agregarInformacionActaParcial(pdf, reporte);
            agregarResultadosActaParcial(pdf, reporte, accesoQr != null && QR_VISIBLE_ACTA_PARCIAL, compactacion);
            agregarFirmasJrv(pdf, reporte, accesoQr, compactacion);
        } finally {
            pdf.close();
        }
        return salida.toByteArray();
    }

    private static int paginas(byte[] contenido) throws DocumentException {
        com.itextpdf.text.pdf.PdfReader comprobacion = null;
        try {
            comprobacion = new com.itextpdf.text.pdf.PdfReader(contenido);
            return comprobacion.getNumberOfPages();
        } catch (java.io.IOException e) {
            throw new DocumentException(Constantes.getMensaje("actaQr.error.pdf.obligatorio"));
        } finally {
            if (comprobacion != null) comprobacion.close();
        }
    }

    /**
     * Encabezado del acta: título centrado y los datos generales en una sola
     * línea continua, sin tabla, para que el formulario gane espacio de llenado
     * y la lectura sea inmediata.
     */
    private static void agregarInformacionActaParcial(Document pdf, ReporteMesaDTO reporte)
            throws DocumentException {
        Paragraph titulo = new Paragraph(Constantes.getMensaje("reportesMesa.acta.titulo"),
                TipografiaPdf.Estilo.TITULO_DOCUMENTO.fuente(15));
        titulo.setAlignment(Element.ALIGN_CENTER);
        titulo.setSpacingAfter(8f);
        pdf.add(titulo);

        pdf.add(construirIntroduccionActa(reporte));
    }

    /**
     * Comparecencia formal del acta: un solo párrafo justificado con los datos
     * de la mesa en negrita y un espacio subrayado para anotar la hora de inicio
     * del escrutinio.
     */
    private static Paragraph construirIntroduccionActa(ReporteMesaDTO reporte) {
        Font normal = TipografiaPdf.Estilo.TEXTO.fuente(9);
        Font destacado = TipografiaPdf.Estilo.VALOR_DESTACADO.fuente(9);
        // La fecha del acta es la del sufragio, tomada de la fase SUFRAGIO del
        // cronograma del proceso (ReporteMesaService la carga en el DTO). Si esa
        // fase no está configurada se dejan espacios para completarla a mano, en
        // lugar de imprimir una fecha que no corresponde al sufragio.
        Date fecha = reporte.getFechaSufragio();
        String[] valores = {
            reporte.getRecinto() != null ? texto(reporte.getRecinto().getProvinciaNombre()) : "",
            reporte.getRecinto() != null ? texto(reporte.getRecinto().getCantonNombre()) : "",
            reporte.getRecinto() != null ? texto(reporte.getRecinto().getUbicacionNombre()) : "",
            reporte.getRecinto() != null ? texto(reporte.getRecinto().getNombre()) : "",
            texto(reporte.getMesa().getNombre()),
            fecha != null ? new SimpleDateFormat("d", LOCALE_ES).format(fecha) : "______",
            fecha != null ? new SimpleDateFormat("MMMM", LOCALE_ES).format(fecha) : "____________",
            fecha != null ? new SimpleDateFormat("yyyy", LOCALE_ES).format(fecha) : "________"
        };

        // Con fuente propia: iText usa la del párrafo (Helvetica por defecto) para los espacios que inserta al justificar.
        Paragraph introduccion = new Paragraph("", normal);
        introduccion.setAlignment(Element.ALIGN_JUSTIFIED);
        introduccion.setLeading(13f);
        introduccion.setSpacingAfter(10f);
        agregarTextoConValores(introduccion,
                Constantes.getMensaje("reportesMesa.acta.intro.inicio"), valores, normal, destacado);
        // Espacio para anotar a mano la hora de inicio: unido a «las» con un espacio de no
        // separación, para que la línea nunca quede sola (y recortada) al inicio de un renglón.
        introduccion.add(new Chunk("\u00A0", normal));
        introduccion.add(lineaManual(normal, ANCHO_HORA_MM));
        introduccion.add(new Chunk(" " + Constantes.getMensaje("reportesMesa.acta.intro.fin"), normal));
        return introduccion;
    }

    /** Ancho de la línea para escribir a mano la hora («siendo las ___ horas»). */
    static final float ANCHO_HORA_MM = 20f;
    /** Ancho de la línea para escribir a mano el total de sufragantes. */
    static final float ANCHO_SUFRAGANTES_MM = 30f;

    /**
     * Línea subrayada de ancho fijo para llenado manual. Usa espacios de no separación: el PDF no
     * los recorta al inicio de un renglón ni los estira al justificar, así el ancho es el indicado.
     */
    static Chunk lineaManual(Font fuente, float anchoMm) {
        float espacio = fuente.getBaseFont().getWidthPoint('\u00A0', fuente.getSize());
        int cantidad = Math.max(1, Math.round(anchoMm * 72f / 25.4f / espacio));
        Chunk linea = new Chunk("\u00A0".repeat(cantidad), fuente);
        linea.setUnderline(0.6f, -2f);
        return linea;
    }

    /**
     * Añade un texto con marcadores {@code {0}}…{@code {n}} al párrafo, poniendo
     * en negrita los valores y dejando el resto en redonda. Evita depender del
     * orden de concatenación y mantiene el texto en el archivo de mensajes.
     */
    private static void agregarTextoConValores(Paragraph destino, String patron, String[] valores,
            Font normal, Font destacado) {
        java.util.regex.Matcher marcador = java.util.regex.Pattern.compile("\\{(\\d+)\\}").matcher(patron);
        int desde = 0;
        while (marcador.find()) {
            if (marcador.start() > desde) {
                destino.add(new Chunk(patron.substring(desde, marcador.start()), normal));
            }
            int indice = Integer.parseInt(marcador.group(1));
            destino.add(new Chunk(indice < valores.length ? valores[indice] : "", destacado));
            desde = marcador.end();
        }
        if (desde < patron.length()) {
            destino.add(new Chunk(patron.substring(desde), normal));
        }
    }

    private static String ubicacionGeografica(ReporteMesaDTO reporte) {
        if (reporte.getRecinto() == null) return "";
        return texto(reporte.getRecinto().getProvinciaNombre()) + " / "
                + texto(reporte.getRecinto().getCantonNombre()) + " / "
                + texto(reporte.getRecinto().getUbicacionNombre());
    }

    private static void agregarResultadosActaParcial(Document pdf, ReporteMesaDTO reporte, boolean conQr,
            int compactacion) throws DocumentException {
        // Título a la izquierda y «TOTAL DE SUFRAGANTES: ____» a la derecha, en la misma línea y con
        // la misma fuente: una tabla sin bordes alinea ambos a la misma línea base.
        Font fuenteSeccion = TipografiaPdf.Estilo.SECCION.fuente(10);
        PdfPTable encabezado = new PdfPTable(2);
        encabezado.setWidthPercentage(100);
        encabezado.setWidths(new float[] { 1f, 1f });
        encabezado.setSpacingAfter(8f);
        PdfPCell titulo = new PdfPCell(new Phrase(Constantes.getMensaje("reportesMesa.acta.resultados.titulo"),
                fuenteSeccion));
        Phrase sufragantes = new Phrase(Constantes.getMensaje("reportesMesa.acta.total.sufragantes") + "\u00A0",
                fuenteSeccion);
        sufragantes.add(lineaManual(fuenteSeccion, ANCHO_SUFRAGANTES_MM));
        PdfPCell total = new PdfPCell(sufragantes);
        total.setHorizontalAlignment(Element.ALIGN_RIGHT);
        for (PdfPCell celda : new PdfPCell[] { titulo, total }) {
            celda.setBorder(PdfPCell.NO_BORDER);
            celda.setPadding(0f);
            celda.setVerticalAlignment(Element.ALIGN_BOTTOM);
            encabezado.addCell(celda);
        }
        pdf.add(encabezado);
        int cantidadListas = (int) reporte.getEscrutinios().stream()
                .filter(ReportePFD::esListaOCandidato).count();
        if (cantidadListas > MAX_LISTAS_ACTA_PARCIAL) {
            throw new DocumentException(Constantes.getMensaje("reportesMesa.acta.error.listas.exceso"));
        }
        float alturaCasilla = alturaCasillaActaParcial(cantidadListas) - (conQr ? 4f : 0f) - 3f * compactacion;
        PdfPTable resultados = new PdfPTable(3);
        resultados.setWidthPercentage(100);
        resultados.setWidths(ANCHOS_ACTA_PARCIAL);
        resultados.setHeaderRows(1);
        resultados.setSpacingAfter(7f);
        agregarCabecera(resultados, Constantes.getMensaje("reportesMesa.acta.columna.lista"));
        agregarCabecera(resultados, Constantes.getMensaje("reportesMesa.acta.columna.numeros"));
        agregarCabecera(resultados, Constantes.getMensaje("reportesMesa.acta.columna.letras"));
        for (EscrutinioDTO item : reporte.getEscrutinios()) {
            if (esListaOCandidato(item)) {
                agregarFilaManual(resultados, item.getCategoriaNombre(), Font.NORMAL, alturaCasilla,
                        null, false);
            }
        }
        agregarFilaManual(resultados, Constantes.getMensaje("reportesMesa.acta.subtotal.validos"), Font.BOLD,
                alturaCasilla, COLOR_SUBTOTAL, false);
        agregarFilaManual(resultados, Constantes.getMensaje("reportesMesa.acta.votos.nulos"), Font.NORMAL,
                alturaCasilla, null, false);
        agregarFilaManual(resultados, Constantes.getMensaje("reportesMesa.acta.votos.blancos"), Font.NORMAL,
                alturaCasilla, null, false);
        agregarFilaManual(resultados, Constantes.getMensaje("reportesMesa.acta.total.votos"), Font.BOLD,
                alturaCasilla, COLOR_TOTAL, true);
        pdf.add(resultados);
        agregarPapeletasRestantes(pdf, alturaCasilla);
    }

    private static boolean esListaOCandidato(EscrutinioDTO item) {
        if (item == null || item.getCategoriaNombre() == null) return false;
        String tipo = texto(item.getCategoriaTipo());
        return "LISTA".equalsIgnoreCase(tipo) || "LEGACY".equalsIgnoreCase(tipo);
    }

    /**
     * Altura de las casillas de llenado manual. Al trasladar el código de barras
     * al encabezado de la plantilla, el formulario recuperó espacio vertical que
     * se destina a la escritura, manteniendo el acta en una sola hoja.
     */
    private static float alturaCasillaActaParcial(int cantidadListas) {
        if (cantidadListas <= 3) return 34f;
        if (cantidadListas <= 5) return 28f;
        if (cantidadListas <= 7) return 24f;
        if (cantidadListas <= 8) return 22f;
        return 18f;
    }

    private static void agregarPapeletasRestantes(Document pdf, float alturaCasilla) throws DocumentException {
        PdfPTable control = new PdfPTable(3);
        control.setWidthPercentage(100);
        control.setWidths(ANCHOS_ACTA_PARCIAL);
        control.setSpacingBefore(8f);
        control.setSpacingAfter(10f);
        agregarFilaManual(control, Constantes.getMensaje("reportesMesa.acta.papeletas.restantes"), Font.BOLD,
                alturaCasilla, COLOR_SUBTOTAL, false);
        pdf.add(control);
        // La hora de finalización se consigna en la fórmula de cierre, junto a
        // las firmas: no se repite aquí.
        agregarObservacionActaParcial(pdf);
    }

    /**
     * «Observaciones:» con la primera línea a continuación del texto y una
     * línea completa debajo: dos líneas en total.
     */
    private static void agregarObservacionActaParcial(Document pdf) throws DocumentException {
        String etiqueta = Constantes.getMensaje("reportesMesa.acta.observacion") + ":";
        PdfPTable primera = crearLineaConEtiqueta(etiqueta, 18f);
        primera.setSpacingAfter(0f);
        pdf.add(primera);

        PdfPTable lineas = new PdfPTable(1);
        lineas.setWidthPercentage(100);
        lineas.setSpacingAfter(8f);
        lineas.addCell(crearCeldaLinea(18f));
        pdf.add(lineas);
    }

    /**
     * Fila con una etiqueta y, justo después de los dos puntos, la línea de
     * llenado hasta el margen derecho. El ancho de la etiqueta se calcula con su
     * propia fuente, de modo que la línea arranca exactamente donde termina el
     * texto, sin tabulaciones ni espacios de relleno.
     */
    private static PdfPTable crearLineaConEtiqueta(String etiqueta, float altura) throws DocumentException {
        Font fuente = TipografiaPdf.Estilo.ETIQUETA.fuente(8.5f);
        float anchoEtiqueta = new Chunk(etiqueta, fuente).getWidthPoint() + 6f;
        PdfPTable fila = new PdfPTable(2);
        fila.setWidthPercentage(100);
        fila.setTotalWidth(new float[]{anchoEtiqueta, PlantillaA4.ANCHO_UTIL - anchoEtiqueta});
        PdfPCell celdaEtiqueta = new PdfPCell(new Phrase(etiqueta, fuente));
        celdaEtiqueta.setBorder(PdfPCell.NO_BORDER);
        celdaEtiqueta.setVerticalAlignment(Element.ALIGN_BOTTOM);
        celdaEtiqueta.setPaddingBottom(3f);
        celdaEtiqueta.setPaddingLeft(0f);
        fila.addCell(celdaEtiqueta);
        fila.addCell(crearCeldaLinea(altura));
        return fila;
    }

    /** Celda vacía con borde inferior: una línea para escribir a mano. */
    private static PdfPCell crearCeldaLinea(float altura) {
        PdfPCell linea = new PdfPCell();
        linea.setMinimumHeight(altura);
        linea.setBorder(PdfPCell.BOTTOM);
        linea.setBorderColor(COLOR_BORDE_TABLA);
        linea.setBorderWidthBottom(0.6f);
        return linea;
    }

    private static void agregarFilaManual(PdfPTable tabla, String etiqueta, int estilo, float altura,
            BaseColor fondo, boolean bordeSuperiorMarcado) {
        tabla.addCell(crearCeldaActa(etiqueta, Element.ALIGN_LEFT, estilo, altura, fondo, bordeSuperiorMarcado));
        tabla.addCell(crearCasillaManualActa(altura, fondo, bordeSuperiorMarcado));
        tabla.addCell(crearCasillaManualActa(altura, fondo, bordeSuperiorMarcado));
    }

    private static PdfPCell crearCeldaActa(String valor, int alineacion, int estilo, float altura,
            BaseColor fondo, boolean bordeSuperiorMarcado) {
        Paragraph contenido = new Paragraph(texto(valor),
                Constantes.fuentePdf(8, estilo, BaseColor.BLACK));
        contenido.setAlignment(alineacion);
        PdfPCell celda = new PdfPCell(contenido);
        celda.setMinimumHeight(altura);
        celda.setBorderColor(COLOR_BORDE_TABLA);
        if (fondo != null) celda.setBackgroundColor(fondo);
        celda.setPaddingLeft(5f);
        celda.setPaddingRight(5f);
        celda.setPaddingTop(rellenoVertical(altura));
        celda.setPaddingBottom(rellenoVertical(altura));
        celda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        celda.setHorizontalAlignment(alineacion);
        if (bordeSuperiorMarcado) celda.setBorderWidthTop(1.4f);
        return celda;
    }

    private static PdfPCell crearCasillaManualActa(float altura, BaseColor fondo,
            boolean bordeSuperiorMarcado) {
        PdfPCell celda = new PdfPCell();
        celda.setMinimumHeight(altura);
        celda.setBorderColor(COLOR_BORDE_TABLA);
        if (fondo != null) celda.setBackgroundColor(fondo);
        celda.setPaddingLeft(4f);
        celda.setPaddingRight(4f);
        celda.setPaddingTop(rellenoVertical(altura));
        celda.setPaddingBottom(rellenoVertical(altura));
        if (bordeSuperiorMarcado) celda.setBorderWidthTop(1.4f);
        return celda;
    }

    /**
     * Relleno vertical de las casillas. El texto de 8 pt más 5 pt de relleno
     * arriba y abajo fija una altura real de unos 20 pt: por debajo de ese valor
     * la altura mínima solicitada no tenía efecto. Con muchas listas se reduce el
     * relleno para que el acta siga cabiendo en una hoja sin recortar filas.
     */
    private static float rellenoVertical(float altura) {
        return altura >= 24f ? 5f : 2.5f;
    }

    private static void agregarFirmasJrv(Document pdf, ReporteMesaDTO reporte, String accesoQr, int compactacion)
            throws DocumentException {
        // Fórmula de cierre del acta, en lugar de un rótulo de sección: da fe de
        // lo actuado e incorpora la hora de suscripción que se completa a mano.
        Font normal = TipografiaPdf.Estilo.TEXTO.fuente(9);
        Paragraph cierre = new Paragraph("", normal);
        cierre.setAlignment(Element.ALIGN_JUSTIFIED);
        cierre.setLeading(13f);
        cierre.setSpacingAfter(4f);
        // Misma línea para la hora que en la introducción, unida a «las».
        cierre.add(new Chunk(Constantes.getMensaje("reportesMesa.acta.firmas.cierre.inicio") + "\u00A0", normal));
        cierre.add(lineaManual(normal, ANCHO_HORA_MM));
        cierre.add(new Chunk(" " + Constantes.getMensaje("reportesMesa.acta.firmas.cierre.fin"), normal));
        pdf.add(cierre);

        // Todos los integrantes de la mesa y los dos delegados, en tres columnas.
        PdfPTable bloques = new PdfPTable(3);
        bloques.setWidthPercentage(100);
        bloques.getDefaultCell().setBorder(PdfPCell.NO_BORDER);
        float espacioFirma = ESPACIO_FIRMA_ACTA_PARCIAL - 6f * compactacion;
        reporte.getMiembrosJrv().stream()
                .filter(miembro -> miembro != null && miembro.getCargoNombre() != null)
                .sorted(java.util.Comparator.comparingInt(ReportePFD::ordenCargoMesa))
                .forEach(miembro -> bloques.addCell(bloqueFirmaMiembro(miembro, espacioFirma)));
        for (int lista = 1; lista <= DELEGADOS_ACTA_PARCIAL; lista++) {
            bloques.addCell(bloqueFirmaDelegado(lista, espacioFirma));
        }
        bloques.completeRow();

        PdfPTable firmas = bloques;
        if (accesoQr != null && QR_VISIBLE_ACTA_PARCIAL) {
            firmas = new PdfPTable(2);
            firmas.setWidthPercentage(100);
            firmas.setWidths(new float[]{82, 18});
            PdfPCell celdaBloques = new PdfPCell(bloques);
            celdaBloques.setBorder(PdfPCell.NO_BORDER);
            celdaBloques.setPadding(0f);
            firmas.addCell(celdaBloques);
            Image qr = new BarcodeQRCode(accesoQr, 320, 320, null).getImage();
            qr.scaleAbsolute(78f, 78f);
            qr.setAlignment(Element.ALIGN_CENTER);
            PdfPCell celdaQr = new PdfPCell();
            celdaQr.setBorder(PdfPCell.NO_BORDER);
            celdaQr.setVerticalAlignment(Element.ALIGN_MIDDLE);
            celdaQr.addElement(qr);
            firmas.addCell(celdaQr);
        }
        firmas.setSpacingBefore(4f);
        pdf.add(firmas);
    }

    /** Firma de un integrante: el nombre impreso (500) sobre su cargo (400). */
    private static PdfPCell bloqueFirmaMiembro(MiembroJRVDTO miembro, float espacioFirma) {
        String nombre = "";
        if (miembro.getIglesiaPersona() != null && miembro.getIglesiaPersona().getPersona() != null) {
            nombre = texto(miembro.getIglesiaPersona().getPersona().getNombres()) + " "
                    + texto(miembro.getIglesiaPersona().getPersona().getApellidos());
        }
        Font fuente = TipografiaPdf.Estilo.TEXTO.fuente(TAM_FIRMA_ACTA_PARCIAL);
        Paragraph contenido = new Paragraph("", fuente);
        contenido.add(new Chunk(lineaLlenado("", fuente) + "\n", fuente));
        contenido.add(new Chunk(nombre.trim() + "\n", TipografiaPdf.Estilo.FIRMA.fuente(TAM_FIRMA_ACTA_PARCIAL)));
        contenido.add(new Chunk(texto(miembro.getCargoNombre()), fuente));
        return celdaFirma(contenido, 9.5f, espacioFirma);
    }

    /** Firma de un delegado de lista: nombres y cédula se completan a mano. */
    private static PdfPCell bloqueFirmaDelegado(int lista, float espacioFirma) {
        Font fuente = TipografiaPdf.Estilo.TEXTO.fuente(TAM_FIRMA_ACTA_PARCIAL);
        Paragraph contenido = new Paragraph("", fuente);
        contenido.add(new Chunk(lineaLlenado("", fuente) + "\n", fuente));
        contenido.add(new Chunk(lineaLlenado(Constantes.getMensaje("reportesMesa.acta.firmas.nombres") + ": ", fuente)
                + "\n", fuente));
        contenido.add(new Chunk(lineaLlenado(Constantes.getMensaje("reportesMesa.acta.firmas.cedula") + ": ", fuente)
                + "\n", fuente));
        contenido.add(new Chunk(Constantes.getMensaje("reportesMesa.acta.firmas.delegado", String.valueOf(lista)),
                TipografiaPdf.Estilo.FIRMA.fuente(TAM_FIRMA_ACTA_PARCIAL)));
        return celdaFirma(contenido, 11f, espacioFirma);
    }

    /** Etiqueta seguida de guiones bajos hasta un mismo ancho, para que las líneas queden alineadas. */
    private static String lineaLlenado(String etiqueta, Font fuente) {
        float anchoEtiqueta = fuente.getBaseFont().getWidthPoint(etiqueta, fuente.getSize());
        float anchoGuion = fuente.getBaseFont().getWidthPoint("_", fuente.getSize());
        return etiqueta + "_".repeat(Math.max(1, Math.round((ANCHO_LINEA_FIRMA_ACTA_PARCIAL - anchoEtiqueta) / anchoGuion)));
    }

    /** Bloque de firma: el relleno superior deja el espacio para firmar sobre la línea. */
    private static PdfPCell celdaFirma(Paragraph contenido, float interlineadoFijo, float espacioFirma) {
        PdfPCell celda = new PdfPCell(contenido);
        celda.setBorder(PdfPCell.NO_BORDER);
        celda.setHorizontalAlignment(Element.ALIGN_CENTER);
        celda.setVerticalAlignment(Element.ALIGN_BOTTOM);
        // Interlineado fijo: la separación es igual entre todas las líneas del bloque.
        celda.setLeading(interlineadoFijo, 0f);
        celda.setPaddingTop(espacioFirma);
        celda.setPaddingBottom(3f);
        celda.setPaddingLeft(3f);
        celda.setPaddingRight(3f);
        return celda;
    }

    /** Presidente, Secretario, Tesorero y Vocal; cualquier otro cargo va al final. */
    private static int ordenCargoMesa(MiembroJRVDTO miembro) {
        String cargo = miembro.getCargoNombre().trim().toUpperCase(java.util.Locale.ROOT);
        if (cargo.contains("PRESIDENTE")) return 0;
        if (cargo.contains("SECRETARIO")) return 1;
        if (cargo.contains("TESORER") || cargo.contains("TESOREO")) return 2;
        if (cargo.contains("VOCAL")) return 3;
        return 4;
    }

    private static boolean esFirmanteActaParcial(MiembroJRVDTO miembro) {
        if (miembro == null || miembro.getCargoNombre() == null) return false;
        String cargo = miembro.getCargoNombre().trim().toUpperCase(java.util.Locale.ROOT);
        return "PRESIDENTE".equals(cargo) || "PRESIDENTE DE MESA".equals(cargo)
                || "SECRETARIO".equals(cargo) || "SECRETARIO DE MESA".equals(cargo);
    }

    private static void agregarDato(PdfPTable tabla, String etiqueta, String valor) {
        agregarCelda(tabla, etiqueta, Element.ALIGN_LEFT, Font.BOLD);
        agregarCelda(tabla, texto(valor), Element.ALIGN_LEFT, Font.NORMAL);
    }

    private static void agregarDatoActa(PdfPTable tabla, String etiqueta, String valor, boolean mesa) {
        Font etiquetaFont = TipografiaPdf.Estilo.ETIQUETA.fuente(8);
        Font valorFont = mesa ? TipografiaPdf.Estilo.VALOR_DESTACADO.fuente(12) : TipografiaPdf.Estilo.VALOR.fuente(8);
        PdfPCell etiquetaCelda = new PdfPCell(new Phrase(texto(etiqueta).toUpperCase() + ":", etiquetaFont));
        etiquetaCelda.setBorder(PdfPCell.NO_BORDER);
        etiquetaCelda.setBackgroundColor(COLOR_CABECERA_TABLA);
        etiquetaCelda.setPadding(5f);
        etiquetaCelda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        tabla.addCell(etiquetaCelda);
        PdfPCell valorCelda = new PdfPCell(new Phrase(texto(valor), valorFont));
        valorCelda.setBorder(PdfPCell.NO_BORDER);
        valorCelda.setBackgroundColor(COLOR_CABECERA_TABLA);
        valorCelda.setPadding(5f);
        valorCelda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (texto(valor).isBlank()) {
            valorCelda.setBorder(PdfPCell.BOTTOM);
            valorCelda.setBorderColor(COLOR_INSTITUCIONAL);
            valorCelda.setBorderWidthBottom(0.7f);
        }
        tabla.addCell(valorCelda);
    }

    private static void agregarDatoActaConExtension(PdfPTable tabla, String etiqueta, String valor,
            int columnasValor, boolean destacado) {
        agregarDatoActaConExtension(tabla, etiqueta, valor, columnasValor, destacado, 0f);
    }

    private static void agregarDatoActaConExtension(PdfPTable tabla, String etiqueta, String valor,
            int columnasValor, boolean destacado, float alturaMinima) {
        Font etiquetaFont = TipografiaPdf.Estilo.ETIQUETA.fuente(8);
        Font valorFont = destacado ? TipografiaPdf.Estilo.VALOR_DESTACADO.fuente(10) : TipografiaPdf.Estilo.VALOR.fuente(8);
        PdfPCell etiquetaCelda = new PdfPCell(new Phrase(texto(etiqueta).toUpperCase() + ":", etiquetaFont));
        etiquetaCelda.setBorder(PdfPCell.NO_BORDER);
        etiquetaCelda.setBackgroundColor(COLOR_CABECERA_TABLA);
        etiquetaCelda.setPadding(5f);
        etiquetaCelda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (alturaMinima > 0) etiquetaCelda.setMinimumHeight(alturaMinima);
        tabla.addCell(etiquetaCelda);
        PdfPCell valorCelda = new PdfPCell(new Phrase(texto(valor), valorFont));
        valorCelda.setColspan(columnasValor);
        valorCelda.setBorder(PdfPCell.NO_BORDER);
        valorCelda.setBackgroundColor(COLOR_CABECERA_TABLA);
        valorCelda.setPadding(5f);
        valorCelda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (texto(valor).isBlank()) {
            valorCelda.setBorder(PdfPCell.BOTTOM);
            valorCelda.setBorderColor(COLOR_INSTITUCIONAL);
            valorCelda.setBorderWidthBottom(0.7f);
        }
        if (alturaMinima > 0) valorCelda.setMinimumHeight(alturaMinima);
        tabla.addCell(valorCelda);
    }

    private static void agregarCeldaInformacionVacia(PdfPTable tabla, int columnas) {
        PdfPCell celda = new PdfPCell();
        celda.setColspan(columnas);
        celda.setBorder(PdfPCell.NO_BORDER);
        celda.setBackgroundColor(COLOR_CABECERA_TABLA);
        tabla.addCell(celda);
    }

    private static void agregarCabecera(PdfPTable tabla, String valor) {
        PdfPCell celda = new PdfPCell(new Paragraph(valor,
                TipografiaPdf.Estilo.ENCABEZADO_TABLA.fuente(8)));
        celda.setBackgroundColor(COLOR_CABECERA_TABLA);
        celda.setBorderColor(COLOR_BORDE_TABLA);
        celda.setPadding(6f);
        celda.setHorizontalAlignment(Element.ALIGN_CENTER);
        tabla.addCell(celda);
    }

    private static void agregarFilaTotal(PdfPTable tabla, String etiqueta, Integer valor) {
        agregarCelda(tabla, etiqueta, Element.ALIGN_RIGHT, Font.BOLD);
        agregarCelda(tabla, String.valueOf(valor(valor)), Element.ALIGN_RIGHT, Font.BOLD);
    }

    private static void agregarCelda(PdfPTable tabla, String valor, int alineacion, int estilo) {
        PdfPCell celda = new PdfPCell(new Paragraph(texto(valor),
                Constantes.fuentePdf(8, estilo, BaseColor.BLACK)));
        celda.setBorderColor(COLOR_BORDE_TABLA);
        celda.setPadding(5f);
        celda.setHorizontalAlignment(alineacion);
        tabla.addCell(celda);
    }

    private static int valor(Integer numero) {
        return numero != null ? numero : 0;
    }

    private static String texto(String valor) {
        return valor != null ? valor : "";
    }

    public static void addTableToDocument(int numColumns, float[] columWidth, String tableTitle,
            String[] listColumNames, Font fuente) {
        try {
            actual().tabla.setTotalWidth(columWidth);
            addTableHeader(numColumns, tableTitle, fuente);

            Font fuenteEncabezado = TipografiaPdf.Estilo.ENCABEZADO_TABLA.fuente(8);
            for (String columName : listColumNames) {
                PdfPCell header = new PdfPCell(new Paragraph(columName, fuenteEncabezado));
                header.setBackgroundColor(COLOR_CABECERA_TABLA);
                header.setBorderColor(COLOR_BORDE_TABLA);
                header.setPaddingTop(6f);
                header.setPaddingBottom(6f);
                header.setPaddingLeft(5f);
                header.setPaddingRight(5f);
                header.setHorizontalAlignment(Element.ALIGN_CENTER);
                header.setVerticalAlignment(Element.ALIGN_MIDDLE);
                actual().tabla.addCell(header);
            }
            actual().tabla.setHeaderRows(2);
        } catch (DocumentException ex) {
            Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public static void creaContenidoTabla(String[][] listaDatos, String[] listColumnNames, Font fuente) {
        try {
            for (String[] medio : listaDatos) {
                for (int i = 0; i < medio.length; i++) {
                    PdfPCell celda = new PdfPCell(new Paragraph(medio[i], fuente));
                    celda.setPadding(5f);
                    celda.setBorderColor(COLOR_BORDE_TABLA);
                    celda.setVerticalAlignment(Element.ALIGN_MIDDLE);
                    celda.setHorizontalAlignment(esNumero(medio[i]) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                    actual().tabla.addCell(celda);
                }
            }
            actual().documento.add(actual().tabla);
        } catch (Exception e) {
            LOG.error("ERROR AL CREAR CONTENIDO DE TABLA" + e);
        }
    }

    private static boolean esNumero(String valor) {
        return valor != null && valor.trim().matches("-?\\d+(\\.\\d+)?");
    }

    public static void addParagraph(String string) {
        try {
            Paragraph paragraph = new Paragraph(string, TipografiaPdf.Estilo.TEXTO.fuente(9));
            paragraph.setSpacingAfter(6f);
            paragraph.setAlignment(Element.ALIGN_JUSTIFIED);
            actual().documento.add(paragraph);
        } catch (DocumentException ex) {
            Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, ex);
        }

    }

    public static void agregaTituloSeccion(String titulo) {
        try {
            Paragraph paragraph = new Paragraph(titulo,
                    TipografiaPdf.Estilo.SECCION.fuente(11));
            paragraph.setSpacingBefore(10f);
            paragraph.setSpacingAfter(6f);
            actual().documento.add(paragraph);
        } catch (DocumentException ex) {
            Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

    public static String getCodigoDocumentoActual() {
        return actual().codigo != null ? actual().codigo : "";
    }

    public static void descargarPDF(ByteArrayOutputStream baos, String nombreReporte) {
        try {
            HttpServletResponse response = (HttpServletResponse) FacesContext.getCurrentInstance().getExternalContext().getResponse();
            OutputStream out = response.getOutputStream();
            response.setContentType("application/octet-stream");
            response.setHeader("Content-Disposition", "attachment;filename=\"" + nombreReporte + ".pdf\"");
            response.setDateHeader("Expires", 0);

            try {
                baos.writeTo(out);
                out.flush();
            } catch (IOException ex) {
                ex.getStackTrace();
                Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, ex);
            }
            out.flush();
            FacesContext.getCurrentInstance().responseComplete();
        } catch (Exception e) {
            e.getStackTrace();
            Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, e);
        }
    }

    public static void descargarPDF(String nombreReporte) {
        try {
            HttpServletResponse response = JsfUtil.getHttpServletResponse();
            OutputStream out = response.getOutputStream();
            response.setContentType("application/octet-stream");
            response.setHeader("Content-Disposition", "attachment;filename=\"" + nombreReporte + ".pdf\"");
            response.setDateHeader("Expires", 0);

            try {
                actual().salida.writeTo(out);
                out.flush();
            } catch (IOException ex) {
                ex.getStackTrace();
                Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, ex);
            }
            out.flush();
            FacesContext.getCurrentInstance().responseComplete();
        } catch (Exception e) {
            e.getStackTrace();
            Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, e);
        } finally {
            liberar();
        }
    }

    public static void guardarDocumentosActasE(String nombreDocumento) {
        try {
            guardarDocumentosActasEObligatorio(nombreDocumento);
        } catch (IOException e) {
            LOG.error("ERROR AL GUARDAR ARCHIVOS" + nombreDocumento, e);
        }

    }

    public static String guardarDocumentosActasEObligatorio(String nombreDocumento) throws IOException {
        DocumentoEnCurso enCurso = actual();
        if (enCurso.salida == null || enCurso.salida.size() == 0) {
            throw new IOException("No existe contenido PDF generado para guardar.");
        }
        try {
            Path path = RepositorioDocumentos.escribirAtomico(
                    "actas-escrutinio", nombreDocumento + ".pdf", enCurso.salida.toByteArray());
            return path.toString();
        } finally {
            // Último paso del flujo del acta: el contenido ya está en disco.
            liberar();
        }
    }

    public static String calcularHashSha256Actual() throws IOException {
        DocumentoEnCurso enCurso = actual();
        if (enCurso.salida == null || enCurso.salida.size() == 0) {
            throw new IOException("No existe contenido PDF generado para calcular hash.");
        }
        return calcularSha256(enCurso.salida.toByteArray());
    }

    public static String calcularSha256(byte[] contenido) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(contenido);
            StringBuilder resultado = new StringBuilder();
            for (byte b : hash) {
                resultado.append(String.format("%02x", b));
            }
            return resultado.toString();
        } catch (Exception e) {
            throw new IOException("No se pudo calcular el hash SHA-256 del documento.", e);
        }
    }

    public static String calcularSha256(Path path) throws IOException {
        return calcularSha256(Files.readAllBytes(path));
    }

    public static void agregaCodigoVerificacion(String codigoActa, String contenidoQr) {
        try {
            PdfPTable tabla = new PdfPTable(2);
            tabla.setWidthPercentage(100);
            tabla.setWidths(new float[]{75, 25});

            Paragraph texto = new Paragraph("Codigo de verificacion: " + codigoActa + "\n"
                    + "Este documento puede verificarse con el codigo institucional impreso en el acta.",
                    TipografiaPdf.Estilo.METADATO.fuente(8, BaseColor.BLACK));
            PdfPCell celdaTexto = new PdfPCell(texto);
            celdaTexto.setBorder(PdfPCell.NO_BORDER);
            celdaTexto.setVerticalAlignment(Element.ALIGN_MIDDLE);
            tabla.addCell(celdaTexto);

            BarcodeQRCode qr = new BarcodeQRCode(contenidoQr, 90, 90, null);
            Image qrImage = qr.getImage();
            qrImage.scaleToFit(70, 70);
            PdfPCell celdaQr = new PdfPCell(qrImage, false);
            celdaQr.setBorder(PdfPCell.NO_BORDER);
            celdaQr.setHorizontalAlignment(Element.ALIGN_RIGHT);
            tabla.addCell(celdaQr);

            actual().documento.add(tabla);
        } catch (Exception e) {
            LOG.error("ERROR AL AGREGAR CODIGO QR AL PDF", e);
        }
    }

    public static void getFinalParagraph(String nombreUsuario) {
        try {
            String date = new SimpleDateFormat("dd-MM-yyyy HH:mm:ss").format(new Date());
            String finalParagraph = "\t Documento generado por: " + nombreUsuario + " Fecha: " + date.substring(0, 10)
                    + " Hora: " + date.substring(11, 19);

            Paragraph parrafo = new Paragraph(finalParagraph,
                    TipografiaPdf.Estilo.METADATO.fuente(8, BaseColor.BLACK));
            parrafo.setAlignment(Element.ALIGN_RIGHT);
            actual().documento.add(parrafo);
            actual().documento.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Cierra el documento en curso y devuelve su contenido, liberando el hilo.
     * Permite obtener el PDF sin pasar por la descarga HTTP (verificaciones de
     * maquetación, pruebas y generación en segundo plano).
     */
    public static byte[] cerrarYObtener() {
        try {
            DocumentoEnCurso enCurso = actual();
            cerrarDocumento();
            return enCurso.salida == null ? new byte[0] : enCurso.salida.toByteArray();
        } finally {
            liberar();
        }
    }

    public static void cerrarDocumento() {
        try {
            if (actual().documento != null && actual().documento.isOpen()) {
                actual().documento.close();
            }
        } catch (Exception e) {
            LOG.error("ERROR AL CERRAR DOCUMENTO PDF", e);
        }
    }

    public static void agregaParrafoEnBlanco() {
        try {
            Paragraph parrafo = new Paragraph("\n", TipografiaPdf.Estilo.TEXTO.fuente(8));
            parrafo.setAlignment(Element.ALIGN_RIGHT);
            actual().documento.add(parrafo);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void agregaParrafoObservacion(String observacion) {
        try {
            Paragraph parrafo = new Paragraph("\n" + observacion, TipografiaPdf.Estilo.NOTA.fuente(8));
            parrafo.setAlignment(Element.ALIGN_LEFT);
            actual().documento.add(parrafo);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void agregaHTML(String texto, String css, FontProvider fontProvider) {
        try {
            InputStream inputStreamCss = new ByteArrayInputStream(css.getBytes(("UTF-8")));
            InputStream entrada = new ByteArrayInputStream(texto.getBytes(("UTF-8")));
            XMLWorkerHelper.getInstance().parseXHtml(actual().escritor, actual().documento, entrada,
                    inputStreamCss, Charset.forName("UTF-8"), fontProvider);
        } catch (IOException ex) {
            Logger.getLogger(ReportePFD.class.getName()).log(Level.SEVERE, null, ex);
        }
    }

}
