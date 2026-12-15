package ec.com.antenasur.itext;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.itextpdf.text.Document;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;

import ec.com.antenasur.dto.ActaCierreDatosDTO;
import ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto;
import ec.com.antenasur.dto.ActaCierreDatosDTO.FilaMesa;
import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.MesaCierreDTO;
import ec.com.antenasur.util.Constantes;

/**
 * Actas del cierre del proceso electoral: <b>resultados finales</b> (totales oficiales, mesas no
 * computadas y detalle por cantón y por mesa) y <b>proclamación</b> (lista electa con sus candidatos
 * y, si lo hubo, el empate y su resolución). Mismo diseño que las demás actas institucionales:
 * plantilla A4 con código de barras único en la cabecera y título en el cuerpo. Firman el presidente
 * y el secretario del Tribunal; la base reglamentaria es la que escribió el Tribunal al cerrar.
 */
public final class ActasCierreProcesoPdf {

    private static final Locale ES = Locale.forLanguageTag("es-EC");

    private ActasCierreProcesoPdf() {
    }

    public static byte[] generarResultadosFinales(ActaCierreDatosDTO datos, String codigoBarras) {
        String titulo = Constantes.getMensaje("actaCierre.resultados.titulo");
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            PdfInstitucional.Contexto contexto = PdfInstitucional.crearA4ConCodigoBarras(salida, titulo,
                    aLocal(datos.getFechaGeneracion()), codigoBarras);
            Document documento = contexto.documento();
            try {
                Fuentes f = new Fuentes();
                CierreProcesoDTO estado = datos.getEstado();
                agregarTitulo(documento, titulo, estado.getProcesoNombre(), f);
                parrafo(documento, Constantes.getMensaje("actaCierre.resultados.intro",
                        fecha(estado.getFechaCierre()), texto(estado.getProcesoNombre())), f.texto, 8f);
                agregarBaseReglamentaria(documento, estado.getBaseReglamentaria(), f);
                agregarResumen(documento, datos, f);
                agregarListas(documento, estado, f);
                agregarNoComputadas(documento, estado, f);
                agregarPorCanton(documento, datos.getMesas(), f);
                agregarPorMesa(documento, datos.getMesas(), f);
                agregarFirmas(documento, estado, Constantes.getMensaje("actaCierre.resultados.constancia"), f);
            } finally {
                documento.close();
            }
            return salida.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo construir el acta de resultados finales.", e);
        }
    }

    public static byte[] generarProclamacion(ActaCierreDatosDTO datos, String codigoBarras) {
        String titulo = Constantes.getMensaje("actaCierre.proclamacion.titulo");
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            PdfInstitucional.Contexto contexto = PdfInstitucional.crearA4ConCodigoBarras(salida, titulo,
                    aLocal(datos.getFechaGeneracion()), codigoBarras);
            Document documento = contexto.documento();
            try {
                Fuentes f = new Fuentes();
                CierreProcesoDTO estado = datos.getEstado();
                ListaCierreDTO lista = estado.getListaProclamada();
                agregarTitulo(documento, titulo, estado.getProcesoNombre(), f);
                parrafo(documento, Constantes.getMensaje("actaCierre.proclamacion.intro",
                        texto(estado.getProcesoNombre()), fecha(estado.getFechaCierre())), f.texto, 8f);
                agregarBaseReglamentaria(documento, estado.getBaseReglamentaria(), f);

                Paragraph proclama = new Paragraph(Constantes.getMensaje("actaCierre.proclamacion.proclama"), f.seccion);
                proclama.setAlignment(Element.ALIGN_CENTER);
                proclama.setSpacingBefore(10f);
                documento.add(proclama);
                Paragraph electa = new Paragraph(lista != null ? lista.getEtiqueta() : "", f.destacado);
                electa.setAlignment(Element.ALIGN_CENTER);
                documento.add(electa);
                if (lista != null) {
                    Paragraph votos = new Paragraph(Constantes.getMensaje("actaCierre.proclamacion.votos",
                            numero(lista.getVotos()), porcentaje(lista.getPorcentaje()),
                            numero(estado.getVotosValidos())), f.texto);
                    votos.setAlignment(Element.ALIGN_CENTER);
                    votos.setSpacingAfter(8f);
                    documento.add(votos);
                }
                agregarEmpate(documento, estado, f);
                agregarElectos(documento, datos.getElectos(), f);
                agregarFirmas(documento, estado, Constantes.getMensaje("actaCierre.proclamacion.constancia"), f);
            } finally {
                documento.close();
            }
            return salida.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo construir el acta de proclamación.", e);
        }
    }

    // ------------------------------------------------------------------ secciones

    private static void agregarTitulo(Document documento, String titulo, String proceso, Fuentes f) throws Exception {
        Paragraph institucion = new Paragraph(Constantes.INSTITUCION, f.titulo);
        institucion.setAlignment(Element.ALIGN_CENTER);
        documento.add(institucion);
        Paragraph encabezado = new Paragraph(titulo, f.seccion);
        encabezado.setAlignment(Element.ALIGN_CENTER);
        documento.add(encabezado);
        Paragraph subtitulo = new Paragraph(texto(proceso), f.subtitulo);
        subtitulo.setAlignment(Element.ALIGN_CENTER);
        subtitulo.setSpacingAfter(12f);
        documento.add(subtitulo);
    }

    private static void agregarBaseReglamentaria(Document documento, String base, Fuentes f) throws Exception {
        if (texto(base).isEmpty()) {
            return;
        }
        seccion(documento, Constantes.getMensaje("actaCierre.base"), f);
        parrafo(documento, texto(base), f.texto, 4f);
    }

    private static void agregarResumen(Document documento, ActaCierreDatosDTO datos, Fuentes f) throws Exception {
        CierreProcesoDTO e = datos.getEstado();
        seccion(documento, Constantes.getMensaje("actaCierre.resumen"), f);
        PdfPTable tabla = new PdfPTable(new float[] { 3f, 1.2f, 3f, 1.2f });
        tabla.setWidthPercentage(100);
        dato(tabla, "actaCierre.resumen.mesas", numero(e.getTotalMesas()), f);
        dato(tabla, "actaCierre.resumen.empadronados", numero(e.getEmpadronados()), f);
        dato(tabla, "actaCierre.resumen.mesasComputadas", numero(e.getMesasOficiales()), f);
        dato(tabla, "actaCierre.resumen.empadronadosComputados", numero(e.getEmpadronadosComputados()), f);
        dato(tabla, "actaCierre.resumen.mesasNoComputadas", numero(e.getMesasNoComputadas()), f);
        dato(tabla, "actaCierre.resumen.validos", numero(e.getVotosValidos()), f);
        dato(tabla, "actaCierre.resumen.blancos", numero(datos.getVotosBlancos()), f);
        dato(tabla, "actaCierre.resumen.nulos", numero(datos.getVotosNulos()), f);
        dato(tabla, "actaCierre.resumen.emitidos", numero(datos.getVotosEmitidos()), f);
        dato(tabla, "actaCierre.resumen.participacion",
                String.format(ES, "%.2f %%", datos.getParticipacion()), f);
        documento.add(tabla);
        parrafo(documento, Constantes.getMensaje("actaCierre.resumen.nota"), f.metadato, 0f);
    }

    private static void agregarListas(Document documento, CierreProcesoDTO estado, Fuentes f) throws Exception {
        PdfPTable tabla = tablaConTitulo(new float[] { 0.8f, 4.2f, 1.3f, 1.3f }, "actaCierre.listas", f);
        cabeceras(tabla, f, "actaCierre.col.posicion", "actaCierre.col.lista", "actaCierre.col.votos",
                "actaCierre.col.porcentaje");
        Integer proclamada = estado.getListaProclamada() != null ? estado.getListaProclamada().getListaId() : null;
        for (ListaCierreDTO lista : estado.getListas()) {
            Font fuente = lista.getListaId() != null && lista.getListaId().equals(proclamada) ? f.celdaDestacada : f.celda;
            celda(tabla, String.valueOf(lista.getPosicion()), fuente, Element.ALIGN_CENTER);
            celda(tabla, lista.getEtiqueta(), fuente, Element.ALIGN_LEFT);
            celda(tabla, numero(lista.getVotos()), fuente, Element.ALIGN_RIGHT);
            celda(tabla, porcentaje(lista.getPorcentaje()), fuente, Element.ALIGN_RIGHT);
        }
        celda(tabla, "", f.celdaDestacada, Element.ALIGN_CENTER);
        celda(tabla, Constantes.getMensaje("actaCierre.listas.total"), f.celdaDestacada, Element.ALIGN_LEFT);
        celda(tabla, numero(estado.getVotosValidos()), f.celdaDestacada, Element.ALIGN_RIGHT);
        celda(tabla, estado.getVotosValidos() > 0 ? "100,00 %" : "0,00 %", f.celdaDestacada, Element.ALIGN_RIGHT);
        documento.add(tabla);
    }

    private static void agregarNoComputadas(Document documento, CierreProcesoDTO estado, Fuentes f) throws Exception {
        List<MesaCierreDTO> mesas = estado.getMesasNoComputadasDetalle();
        if (mesas.isEmpty()) {
            seccion(documento, Constantes.getMensaje("actaCierre.noComputadas"), f);
            parrafo(documento, Constantes.getMensaje("actaCierre.noComputadas.ninguna"), f.texto, 0f);
            return;
        }
        PdfPTable tabla = tablaConTitulo(new float[] { 1f, 2.4f, 1.4f, 1.2f, 3f }, "actaCierre.noComputadas", f);
        cabeceras(tabla, f, "actaCierre.col.mesa", "actaCierre.col.recinto", "actaCierre.col.canton",
                "actaCierre.col.empadronados", "actaCierre.col.motivo");
        for (MesaCierreDTO mesa : mesas) {
            celda(tabla, mesa.getMesa(), f.celda, Element.ALIGN_CENTER);
            celda(tabla, mesa.getRecinto(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, mesa.getCanton(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, numero(mesa.getEmpadronados()), f.celda, Element.ALIGN_RIGHT);
            celda(tabla, motivo(mesa.getMotivo(), mesa.getDetalle()), f.celda, Element.ALIGN_LEFT);
        }
        documento.add(tabla);
    }

    private static void agregarPorCanton(Document documento, List<FilaMesa> mesas, Fuentes f) throws Exception {
                Map<String, long[]> cantones = new LinkedHashMap<>();
        for (FilaMesa mesa : mesas) {
            // [mesas, computadas, empadronados computados, válidos, blancos, nulos]
            long[] t = cantones.computeIfAbsent(texto(mesa.getCanton()), k -> new long[6]);
            t[0]++;
            if (mesa.isComputada()) {
                t[1]++;
                t[2] += mesa.getEmpadronados();
                t[3] += mesa.getVotosValidos();
                t[4] += mesa.getVotosBlancos();
                t[5] += mesa.getVotosNulos();
            }
        }
        PdfPTable tabla = tablaConTitulo(new float[] { 2.2f, 1.3f, 1.2f, 1f, 1f, 1f, 1.1f, 1.2f }, "actaCierre.cantones", f);
        cabeceras(tabla, f, "actaCierre.col.canton", "actaCierre.col.mesasComputadas", "actaCierre.col.empadronados",
                "actaCierre.col.validos", "actaCierre.col.blancos", "actaCierre.col.nulos", "actaCierre.col.emitidos",
                "actaCierre.col.participacion");
        for (Map.Entry<String, long[]> canton : cantones.entrySet()) {
            long[] t = canton.getValue();
            long emitidos = t[3] + t[4] + t[5];
            celda(tabla, canton.getKey(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, t[1] + " / " + t[0], f.celda, Element.ALIGN_CENTER);
            celda(tabla, numero(t[2]), f.celda, Element.ALIGN_RIGHT);
            celda(tabla, numero(t[3]), f.celda, Element.ALIGN_RIGHT);
            celda(tabla, numero(t[4]), f.celda, Element.ALIGN_RIGHT);
            celda(tabla, numero(t[5]), f.celda, Element.ALIGN_RIGHT);
            celda(tabla, numero(emitidos), f.celda, Element.ALIGN_RIGHT);
            celda(tabla, t[2] <= 0 ? "-" : String.format(ES, "%.2f %%", emitidos * 100d / t[2]), f.celda,
                    Element.ALIGN_RIGHT);
        }
        documento.add(tabla);
    }

    private static void agregarPorMesa(Document documento, List<FilaMesa> mesas, Fuentes f) throws Exception {
        PdfPTable tabla = tablaConTitulo(new float[] { 1.5f, 1.6f, 2.2f, 0.8f, 1f, 0.9f, 0.9f, 0.9f, 1.6f }, "actaCierre.mesas", f);
        cabeceras(tabla, f, "actaCierre.col.canton", "actaCierre.col.parroquia", "actaCierre.col.recinto",
                "actaCierre.col.mesa", "actaCierre.col.empadronados", "actaCierre.col.validos",
                "actaCierre.col.blancos", "actaCierre.col.nulos", "actaCierre.col.condicion");
        String computada = Constantes.getMensaje("actaCierre.mesa.computada");
        for (FilaMesa mesa : mesas) {
            celda(tabla, mesa.getCanton(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, mesa.getParroquia(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, mesa.getRecinto(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, mesa.getMesa(), f.celda, Element.ALIGN_CENTER);
            celda(tabla, numero(mesa.getEmpadronados()), f.celda, Element.ALIGN_RIGHT);
            if (mesa.isComputada()) {
                celda(tabla, numero(mesa.getVotosValidos()), f.celda, Element.ALIGN_RIGHT);
                celda(tabla, numero(mesa.getVotosBlancos()), f.celda, Element.ALIGN_RIGHT);
                celda(tabla, numero(mesa.getVotosNulos()), f.celda, Element.ALIGN_RIGHT);
                celda(tabla, computada, f.celda, Element.ALIGN_LEFT);
            } else {
                celda(tabla, "-", f.celda, Element.ALIGN_CENTER);
                celda(tabla, "-", f.celda, Element.ALIGN_CENTER);
                celda(tabla, "-", f.celda, Element.ALIGN_CENTER);
                celda(tabla, Constantes.getMensaje("actaCierre.mesa.noComputada", texto(mesa.getMotivoNoComputada())),
                        f.celda, Element.ALIGN_LEFT);
            }
        }
        documento.add(tabla);
    }

    private static void agregarEmpate(Document documento, CierreProcesoDTO estado, Fuentes f) throws Exception {
        if (!estado.isEmpate()) {
            return;
        }
        seccion(documento, Constantes.getMensaje("actaCierre.empate"), f);
        String empatadas = estado.getListasEmpatadas().stream().map(ListaCierreDTO::getEtiqueta)
                .collect(Collectors.joining(", "));
        long votos = estado.getListasEmpatadas().isEmpty() ? 0L : estado.getListasEmpatadas().get(0).getVotos();
        parrafo(documento, Constantes.getMensaje("actaCierre.empate.detalle", empatadas, numero(votos)), f.texto, 2f);
        parrafo(documento, Constantes.getMensaje("actaCierre.empate.resolucion", texto(estado.getResolucionEmpate())),
                f.texto, 4f);
    }

    private static void agregarElectos(Document documento, List<CandidatoElecto> electos, Fuentes f) throws Exception {
        if (electos == null || electos.isEmpty()) {
            seccion(documento, Constantes.getMensaje("actaCierre.electos"), f);
            parrafo(documento, Constantes.getMensaje("actaCierre.electos.ninguno"), f.texto, 0f);
            return;
        }
        PdfPTable tabla = tablaConTitulo(new float[] { 2.2f, 3.4f, 2.6f }, "actaCierre.electos", f);
        cabeceras(tabla, f, "actaCierre.col.dignidad", "actaCierre.col.nombre", "actaCierre.col.iglesia");
        for (CandidatoElecto electo : electos) {
            celda(tabla, electo.getDignidad(), f.celdaDestacada, Element.ALIGN_LEFT);
            celda(tabla, electo.getNombre(), f.celda, Element.ALIGN_LEFT);
            celda(tabla, electo.getIglesia(), f.celda, Element.ALIGN_LEFT);
        }
        documento.add(tabla);
    }

    /** Constancia y firmas, en un bloque que no se parte entre páginas. */
    private static void agregarFirmas(Document documento, CierreProcesoDTO estado, String constancia, Fuentes f)
            throws Exception {
        PdfPTable bloque = new PdfPTable(1);
        bloque.setWidthPercentage(100);
        bloque.setSpacingBefore(16f);
        bloque.setKeepTogether(true);
        PdfPCell texto = new PdfPCell(new Phrase(constancia, f.texto));
        texto.setBorder(PdfPCell.NO_BORDER);
        texto.setPaddingBottom(6f);
        bloque.addCell(texto);

        PdfPTable firmas = new PdfPTable(2);
        firmas.setWidthPercentage(100);
        firmas.addCell(celdaFirma(estado.getPresidenteTribunal(),
                Constantes.getMensaje("actaCierre.firma.presidente"), f));
        firmas.addCell(celdaFirma(estado.getSecretarioTribunal(),
                Constantes.getMensaje("actaCierre.firma.secretario"), f));
        PdfPCell contenedor = new PdfPCell(firmas);
        contenedor.setBorder(PdfPCell.NO_BORDER);
        contenedor.setPadding(0f);
        bloque.addCell(contenedor);
        documento.add(bloque);
    }

    // ------------------------------------------------------------------ utilidades

    private static PdfPCell celdaFirma(String nombre, String cargo, Fuentes f) {
        Phrase frase = new Phrase("\n\n\n_______________________________\n", f.texto);
        frase.add(new Phrase(texto(nombre) + "\n", f.firma));
        frase.add(new Phrase(texto(cargo), f.texto));
        PdfPCell celda = new PdfPCell(frase);
        celda.setBorder(PdfPCell.NO_BORDER);
        celda.setHorizontalAlignment(Element.ALIGN_CENTER);
        celda.setVerticalAlignment(Element.ALIGN_BOTTOM);
        celda.setMinimumHeight(84f);
        celda.setPadding(5f);
        return celda;
    }

    /**
     * Tabla con su título como primera fila de cabecera: el título no queda solo al pie de una página
     * y se repite, con los encabezados, en cada página que ocupe la tabla.
     */
    private static PdfPTable tablaConTitulo(float[] anchos, String claveTitulo, Fuentes f) {
        PdfPTable tabla = new PdfPTable(anchos);
        tabla.setWidthPercentage(100);
        tabla.setSpacingBefore(10f);
        tabla.setHeaderRows(2);
        PdfPCell titulo = new PdfPCell(new Phrase(Constantes.getMensaje(claveTitulo), f.seccion));
        titulo.setColspan(anchos.length);
        titulo.setBorder(PdfPCell.NO_BORDER);
        titulo.setPaddingLeft(0f);
        titulo.setPaddingBottom(6f);
        tabla.addCell(titulo);
        return tabla;
    }

    private static void seccion(Document documento, String titulo, Fuentes f) throws Exception {
        Paragraph seccion = new Paragraph(titulo, f.seccion);
        seccion.setSpacingBefore(10f);
        seccion.setSpacingAfter(5f);
        seccion.setKeepTogether(true);
        documento.add(seccion);
    }

    private static void parrafo(Document documento, String texto, Font fuente, float espacioDespues) throws Exception {
        Paragraph parrafo = new Paragraph(texto, fuente);
        parrafo.setAlignment(Element.ALIGN_JUSTIFIED);
        parrafo.setSpacingAfter(espacioDespues);
        documento.add(parrafo);
    }

    private static void dato(PdfPTable tabla, String clave, String valor, Fuentes f) {
        celda(tabla, Constantes.getMensaje(clave), f.etiqueta, Element.ALIGN_LEFT);
        celda(tabla, valor, f.celdaDestacada, Element.ALIGN_RIGHT);
    }

    private static void cabeceras(PdfPTable tabla, Fuentes f, String... claves) {
        for (String clave : claves) {
            PdfPCell celda = new PdfPCell(new Phrase(Constantes.getMensaje(clave), f.cabecera));
            celda.setBackgroundColor(TipografiaPdf.FONDO_CABECERA);
            celda.setBorderColor(TipografiaPdf.BORDE);
            celda.setHorizontalAlignment(Element.ALIGN_CENTER);
            celda.setVerticalAlignment(Element.ALIGN_MIDDLE);
            celda.setPadding(4f);
            tabla.addCell(celda);
        }
    }

    private static void celda(PdfPTable tabla, String valor, Font fuente, int alineacion) {
        PdfPCell celda = new PdfPCell(new Phrase(texto(valor), fuente));
        celda.setBorderColor(TipografiaPdf.BORDE);
        celda.setHorizontalAlignment(alineacion);
        celda.setVerticalAlignment(Element.ALIGN_MIDDLE);
        celda.setPadding(4f);
        tabla.addCell(celda);
    }

    private static String motivo(String motivo, String detalle) {
        return texto(detalle).isEmpty() ? texto(motivo) : texto(motivo) + ": " + texto(detalle);
    }

    private static String numero(long valor) {
        return String.format(ES, "%,d", valor);
    }

    private static String porcentaje(BigDecimal valor) {
        return String.format(ES, "%.2f %%", valor == null ? 0d : valor.doubleValue());
    }

    private static String fecha(Date fecha) {
        return fecha == null ? "" : new SimpleDateFormat("dd/MM/yyyy HH:mm", ES).format(fecha);
    }

    private static LocalDateTime aLocal(Date fecha) {
        return fecha == null ? LocalDateTime.now() : LocalDateTime.ofInstant(fecha.toInstant(), ZoneId.systemDefault());
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }

    /** Fuentes de las actas, de la escala tipográfica institucional. */
    private static final class Fuentes {
        final Font titulo = TipografiaPdf.Estilo.TITULO_DOCUMENTO.fuente(14);
        final Font seccion = TipografiaPdf.Estilo.SECCION.fuente(10);
        final Font subtitulo = TipografiaPdf.Estilo.SUBTITULO.fuente(9);
        final Font destacado = TipografiaPdf.Estilo.TITULO_DOCUMENTO.fuente(13);
        final Font texto = TipografiaPdf.Estilo.TEXTO.fuente(9);
        final Font etiqueta = TipografiaPdf.Estilo.ETIQUETA.fuente(8);
        final Font cabecera = TipografiaPdf.Estilo.ENCABEZADO_TABLA.fuente(7.5f);
        final Font celda = TipografiaPdf.Estilo.CELDA.fuente(7.5f);
        final Font celdaDestacada = TipografiaPdf.Estilo.VALOR_DESTACADO.fuente(7.5f);
        final Font metadato = TipografiaPdf.Estilo.METADATO.fuente(7.5f);
        final Font firma = TipografiaPdf.Estilo.FIRMA.fuente(9);
    }
}
