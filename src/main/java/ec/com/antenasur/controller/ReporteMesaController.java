package ec.com.antenasur.controller;

import java.io.Serializable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import ec.com.antenasur.util.RepositorioDocumentos;
import org.primefaces.model.DefaultStreamedContent;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.bean.LoginBean;
import ec.com.antenasur.bean.ProcesoBean;
import ec.com.antenasur.dto.DocumentoDTO;
import ec.com.antenasur.dto.MesaDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.RecintoDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;
import ec.com.antenasur.dto.MesaDocumentosDTO;
import ec.com.antenasur.dto.EstadoDocumentoMesaDTO;
import ec.com.antenasur.dto.EscrutinioDTO;
import ec.com.antenasur.dto.OpcionPadronDTO;
import ec.com.antenasur.enums.TipoDocumentoMesa;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.bean.DocumentoBean;
import ec.com.antenasur.service.tec.DisponibilidadDocumentoMesaService;
import ec.com.antenasur.service.tec.ReporteMesaService;
import ec.com.antenasur.service.tec.ActaFisicaEscrutinioService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.primefaces.model.StreamedContent;

@Named("reporteMesaController")
@ViewScoped
@Slf4j
public class ReporteMesaController implements Serializable {

	private static final long serialVersionUID = 1L;

	@Inject
	private ReporteMesaService reporteMesaService;
	@Inject
	private LoginBean loginBean;
	@Inject
	private ProcesoBean procesoBean;
	@Inject
	private DocumentoBean documentoBean;
	@Inject
	private ActaFisicaEscrutinioService actaFisicaEscrutinioService;
	@Inject
	private ec.com.antenasur.service.tec.DisponibilidadDocumentoMesaService disponibilidadDocumental;

	@Getter
	private List<ProcesoElectoralDTO> procesos = new ArrayList<>();
	@Getter
	private List<RecintoDTO> recintos = new ArrayList<>();
	@Getter
	private List<MesaDTO> mesas = new ArrayList<>();
	@Getter
	private ReporteMesaDTO reporte;
	@Getter
	private DocumentoDTO certificados;
	@Getter
	private DocumentoDTO actaFisicaVisualizada;
	@Getter
	private List<EscrutinioDTO> resultadosActaFinal = new ArrayList<>();
	@Getter
	private ec.com.antenasur.dto.RevisionActaFinalDTO revisionActaFinal = new ec.com.antenasur.dto.RevisionActaFinalDTO();
	@Getter
	private List<ec.com.antenasur.dto.MiembroJRVDTO> juntaVisualizada = new ArrayList<>();
	@Getter
	private String motivoActaFinal;
	private byte[] contenidoActaFisica;
	private boolean puedeValidarActaFinal;
	@Getter
	private Integer mesaActaFinalId;
	@Getter
	private Integer recintoActaFinalId;

	@Getter
	@Setter
	private Integer procesoId;
	@Getter
	@Setter
	private Integer recintoId;
	@Getter
	@Setter
	private Integer mesaId;
	@Getter
	private boolean presidenteRestringido;

	/** Mesas «Sin empadronados» (no listadas) en el cantón y la parroquia elegidos, para el aviso. */
	@Getter
	private long mesasSinEmpadronados;
	@Getter
	private ProcesoElectoralDTO procesoActivo;
	@Getter
	private List<MesaDocumentosDTO> resumenesDocumentales = new ArrayList<>();
	@Getter
	private List<OpcionPadronDTO> cantonesDocumentales = new ArrayList<>();
	@Getter
	private List<OpcionPadronDTO> parroquiasDocumentales = new ArrayList<>();
	@Getter
	@Setter
	private Integer cantonDocumentalId;
	@Getter
	@Setter
	private Integer parroquiaDocumentalId;
	@Getter
	@Setter
	private String estadoDocumental;
	@Getter
	@Setter
	private String busquedaDocumental;
	@Getter
	@Setter
	private int primeraFilaDocumental;

	@PostConstruct
	public void init() {
		presidenteRestringido = tieneRol("SITEC-Presidente-mesa");
		List<ProcesoElectoralDTO> disponibles = reporteMesaService.listarProcesos();
		ProcesoElectoralDTO activo = null;
		for (ProcesoElectoralDTO proceso : disponibles) {
			if (Boolean.TRUE.equals(proceso.getActivo())) {
				activo = proceso;
				break;
			}
		}
		if (presidenteRestringido) {
			if (activo != null) {
				procesos = List.of(activo);
			}
		} else {
			procesos = disponibles;
		}
		if (activo != null) {
			procesoActivo = activo;
			procesoId = activo.getId();
			cargarResumenesDocumentales();
		} else {
			JsfUtil.addWarningMessage(Constantes.getMensaje("reportesMesa.error.proceso.activo"));
		}
	}

	public void cambiarCantonDocumental() {
		parroquiaDocumentalId = null;
		cargarResumenesDocumentales();
	}

	public void cambiarParroquiaDocumental() {
		cargarResumenesDocumentales();
	}

	public void cambiarEstadoDocumental() {
		cargarResumenesDocumentales();
	}

	public void buscarDocumentos() {
		cargarResumenesDocumentales();
	}

	public void limpiarFiltrosDocumentales() {
		cantonDocumentalId = null;
		parroquiaDocumentalId = null;
		estadoDocumental = null;
		busquedaDocumental = null;
		cargarResumenesDocumentales();
	}

	public void generarDocumentoMesa(Integer mesa, Integer recinto, String tipo, boolean regenerar) {
		try {
			TipoDocumentoMesa tipoDocumento = TipoDocumentoMesa.valueOf(tipo);
			DocumentoDTO documento = reporteMesaService.generarDocumentoMesa(tipoDocumento, regenerar, procesoId,
					recinto, mesa, personaId(), presidenteRestringido);
			procesoBean.okActivityRegister((regenerar ? "REGENERA " : "GENERA ") + tipoDocumento.name(),
					datosBitacora(tipoDocumento, documento));
			actualizarResumenDocumental(mesa);
			JsfUtil.addSuccessMessage(Constantes
					.getMensaje(regenerar ? "reportesMesa.documento.regenerado" : "reportesMesa.documento.generado"));
		} catch (IllegalArgumentException e) {
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.error.documento.no.generable"));
		} catch (NegocioException e) {
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (ec.com.antenasur.security.qr.AccesoQrException e) {
			// Rechazo de la emisión del QR del acta parcial: se informa su causa, no un error de almacenamiento.
			log.warn("ACTA PARCIAL SIN QR EMITIBLE (mesa {}): {}", mesa, e.getMessage());
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (Exception e) {
			log.error("ERROR GENERAR DOCUMENTO DE MESA", e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.error.almacenar"));
		}
	}

	// ---------------------------------------------------------------------------------------
	// Generación de los documentos faltantes de una mesa, uno por uno y con progreso real.
	// ---------------------------------------------------------------------------------------

	/** Resultado de un documento dentro del lote: GENERADO, EXISTENTE, BLOQUEADO o ERROR. */
	@lombok.Getter
	@lombok.AllArgsConstructor
	public static class ResultadoGeneracion implements java.io.Serializable {
		private static final long serialVersionUID = 1L;
		private final String documento;
		private final String estado;
		private final String detalle;
	}

	/**
	 * Lote de generación de una mesa. Solo se generan los tipos generables sin versión vigente que la
	 * disponibilidad permite; los existentes no se regeneran y el acta física (se carga, no se genera)
	 * queda fuera. Cada documento se genera en su propia petición y transacción.
	 */
	@lombok.Getter
	public static class LoteGeneracion implements java.io.Serializable {
		private static final long serialVersionUID = 1L;
		private final Integer mesaId;
		private final Integer recintoId;
		private final String mesa;
		private final String recinto;
		private final List<TipoDocumentoMesa> pendientes = new ArrayList<>();
		private final List<String> nombresPendientes = new ArrayList<>();
		private final List<ResultadoGeneracion> resultados = new ArrayList<>();
		private int procesados;
		private boolean terminado;

		LoteGeneracion(Integer mesaId, Integer recintoId, String mesa, String recinto) {
			this.mesaId = mesaId;
			this.recintoId = recintoId;
			this.mesa = mesa;
			this.recinto = recinto;
		}

		public int getTotal() { return pendientes.size(); }

		/** Porcentaje real: documentos procesados sobre los pendientes del lote. */
		public int getPorcentaje() {
			return pendientes.isEmpty() ? 100 : Math.round(procesados * 100f / pendientes.size());
		}

		/** Documento que se está generando, o null si el lote terminó. */
		public String getEnProceso() {
			return terminado || procesados >= pendientes.size() ? null : nombresPendientes.get(procesados);
		}

		public long contar(String estado) {
			return resultados.stream().filter(r -> estado.equals(r.getEstado())).count();
		}
		public long getGenerados() { return contar("GENERADO"); }
		public long getExistentes() { return contar("EXISTENTE"); }
		public long getBloqueados() { return contar("BLOQUEADO"); }
		public long getErrores() { return contar("ERROR"); }
	}

	@lombok.Getter
	private LoteGeneracion loteGeneracion;

	/**
	 * Inicia el lote de la mesa: clasifica sus documentos generables en existentes (versión vigente),
	 * bloqueados (con el motivo de la disponibilidad) y pendientes. No permite dos lotes a la vez.
	 * Devuelve {@code iniciado=true} si hay documentos por generar; la vista pide luego cada uno.
	 */
	public void iniciarGeneracionMesa(Integer mesa, Integer recinto) {
		var primefaces = org.primefaces.PrimeFaces.current().ajax();
		if (loteGeneracion != null && !loteGeneracion.isTerminado()) {
			JsfUtil.addWarningMessage(Constantes.getMensaje("reportesMesa.generacion.en.curso"));
			primefaces.addCallbackParam("iniciado", false);
			return;
		}
		MesaDocumentosDTO fila = filaDocumental(mesa);
		if (fila == null) {
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.error.seleccion"));
			primefaces.addCallbackParam("iniciado", false);
			return;
		}
		LoteGeneracion lote = new LoteGeneracion(mesa, recinto, fila.getMesa(), fila.getRecinto());
		for (TipoDocumentoMesa tipo : TipoDocumentoMesa.values()) {
			if (!tipo.isDocumentoGenerable()) {
				continue;
			}
			String nombre = nombreCorto(tipo);
			EstadoDocumentoMesaDTO estado = fila.getEstados().get(tipo.name());
			// Certificados bloqueados solo porque falta el padrón: si el padrón se genera en este mismo lote
			// (va antes), quedan pendientes; al generarlos se vuelve a validar la disponibilidad.
			boolean esperaPadron = tipo == TipoDocumentoMesa.CERTIFICADOS_VOTACION && estado != null
					&& !estado.isPuedeGenerar() && fila.documentoVigente(tipo) == null
					&& Constantes.getMensaje(DisponibilidadDocumentoMesaService.REQUIERE_PADRON).equals(estado.getMotivoBloqueo())
					&& lote.getPendientes().contains(TipoDocumentoMesa.PADRON_MESA);
			if (fila.documentoVigente(tipo) != null) {
				lote.getResultados().add(new ResultadoGeneracion(nombre, "EXISTENTE",
						Constantes.getMensaje("reportesMesa.generacion.existente")));
			} else if (esperaPadron) {
				lote.getPendientes().add(tipo);
				lote.getNombresPendientes().add(nombre);
			} else if (estado == null || !estado.isPuedeGenerar()) {
				String motivo = estado != null && estado.getMotivoBloqueo() != null ? estado.getMotivoBloqueo()
						: Constantes.getMensaje("reportesMesa.error.documento.no.disponible");
				lote.getResultados().add(new ResultadoGeneracion(nombre, "BLOQUEADO", motivo));
			} else {
				lote.getPendientes().add(tipo);
				lote.getNombresPendientes().add(nombre);
			}
		}
		loteGeneracion = lote;
		if (lote.getPendientes().isEmpty()) {
			lote.terminado = true;
			informarLote(lote);
			primefaces.addCallbackParam("iniciado", false);
			return;
		}
		primefaces.addCallbackParam("iniciado", true);
	}

	/**
	 * Genera el siguiente documento pendiente del lote con la misma operación del servicio que la
	 * acción individual (revalida disponibilidad y permisos). Un error no detiene a los demás.
	 */
	public void generarSiguienteDocumento() {
		var primefaces = org.primefaces.PrimeFaces.current().ajax();
		LoteGeneracion lote = loteGeneracion;
		if (lote == null || lote.isTerminado()) {
			primefaces.addCallbackParam("terminado", true);
			return;
		}
		TipoDocumentoMesa tipo = lote.getPendientes().get(lote.getProcesados());
		String nombre = lote.getNombresPendientes().get(lote.getProcesados());
		try {
			DocumentoDTO documento = reporteMesaService.generarDocumentoMesa(tipo, false, procesoId, lote.getRecintoId(),
					lote.getMesaId(), personaId(), presidenteRestringido);
			procesoBean.okActivityRegister("GENERA " + tipo.name(), datosBitacora(tipo, documento));
			lote.getResultados().add(new ResultadoGeneracion(nombre, "GENERADO",
					Constantes.getMensaje("reportesMesa.generacion.generado")));
		} catch (NegocioException | ec.com.antenasur.security.qr.AccesoQrException e) {
			lote.getResultados().add(new ResultadoGeneracion(nombre, "ERROR", e.getMessage()));
		} catch (Exception e) {
			log.error("ERROR GENERAR {} DE LA MESA {}", tipo, lote.getMesaId(), e);
			lote.getResultados().add(new ResultadoGeneracion(nombre, "ERROR",
					Constantes.getMensaje("reportesMesa.error.almacenar")));
		}
		lote.procesados++;
		if (lote.getProcesados() >= lote.getTotal()) {
			lote.terminado = true;
		}
		primefaces.addCallbackParam("terminado", lote.isTerminado());
	}

	/** Al terminar: actualiza contador, estados y acciones de la mesa e informa el resumen. */
	public void finalizarGeneracionMesa() {
		LoteGeneracion lote = loteGeneracion;
		if (lote == null || !lote.isTerminado()) {
			return;
		}
		actualizarResumenDocumental(lote.getMesaId());
		informarLote(lote);
	}

	public void cerrarGeneracionMesa() {
		if (loteGeneracion != null && loteGeneracion.isTerminado()) {
			loteGeneracion = null;
		}
	}

	/**
	 * La vista perdió la respuesta de un paso (red o sesión): se libera el lote, se conservan los
	 * documentos ya generados (cada uno se guardó en su transacción) y se actualiza la fila.
	 */
	public void cancelarGeneracionMesa() {
		LoteGeneracion lote = loteGeneracion;
		loteGeneracion = null;
		if (lote == null) {
			return;
		}
		actualizarResumenDocumental(lote.getMesaId());
		JsfUtil.addWarningMessage(Constantes.getMensaje("reportesMesa.generacion.interrumpida",
				lote.getGenerados(), lote.getTotal()));
	}

	private void informarLote(LoteGeneracion lote) {
		List<String> generados = new ArrayList<>();
		List<String> existentes = new ArrayList<>();
		List<String> omitidos = new ArrayList<>();
		for (ResultadoGeneracion r : lote.getResultados()) {
			switch (r.getEstado()) {
			case "GENERADO" -> generados.add(r.getDocumento());
			case "EXISTENTE" -> existentes.add(r.getDocumento());
			default -> omitidos.add(motivoOmision(r.getDocumento(), r.getDetalle()));
			}
		}
		informarGeneracionConjunta(generados, existentes, omitidos);
	}

	private MesaDocumentosDTO filaDocumental(Integer mesa) {
		for (MesaDocumentosDTO fila : resumenesDocumentales) {
			if (fila.getMesaId() != null && fila.getMesaId().equals(mesa)) {
				return fila;
			}
		}
		return null;
	}

	/**
	 * Datos de la bitácora tras una generación exitosa. El padrón identifica además el formato y
	 * el archivo (PDF con columna FIRMA); los demás documentos conservan solo su código.
	 */
	public static String datosBitacora(TipoDocumentoMesa tipo, DocumentoDTO documento) {
		if (tipo != TipoDocumentoMesa.PADRON_MESA) {
			return documento.getCodigo();
		}
		String extension = documento.getExtension() == null ? "" : documento.getExtension().trim();
		String nombre = documento.getNombre() == null ? "" : documento.getNombre();
		String archivo = !extension.isEmpty() && !nombre.toLowerCase().endsWith(extension.toLowerCase())
				? nombre + extension : nombre;
		String formato = extension.replace(".", "").toUpperCase(java.util.Locale.ROOT);
		return documento.getCodigo() + "; Formato: " + (formato.isEmpty() ? "N/D" : formato) + "; Archivo: " + archivo;
	}

	/** Estado ya calculado por el servicio de disponibilidad para esa mesa y tipo. */
	private EstadoDocumentoMesaDTO estadoDocumental(Integer mesa, TipoDocumentoMesa tipo) {
		for (MesaDocumentosDTO fila : resumenesDocumentales) {
			if (fila.getMesaId() != null && fila.getMesaId().equals(mesa)) {
				return fila.getEstados().get(tipo.name());
			}
		}
		return null;
	}

	private String nombreCorto(TipoDocumentoMesa tipo) {
		return switch (tipo) {
		case PADRON_MESA -> Constantes.getMensaje("reportesMesa.documento.padron.corto");
		case ACTA_PARCIAL -> Constantes.getMensaje("reportesMesa.documento.acta.corto");
		case CERTIFICADOS_VOTACION -> Constantes.getMensaje("reportesMesa.documento.certificados.corto");
		case CREDENCIALES_JRV -> Constantes.getMensaje("reportesMesa.documento.credenciales.corto");
		case ACTA_FISICA_ESCRUTINIO -> Constantes.getMensaje("reportesMesa.documento.actaFisica.corto");
		case DESIGNACION_MJRV -> Constantes.getMensaje("reportesMesa.documento.mjrv.corto");
		};
	}

	private String motivoOmision(String nombre, String motivo) {
		return motivo == null || motivo.isBlank() ? nombre : nombre + ": " + motivo;
	}

	private void informarGeneracionConjunta(List<String> generados, List<String> existentes, List<String> omitidos) {
		if (!generados.isEmpty()) {
			JsfUtil.addSuccessMessage(Constantes.getMensaje("reportesMesa.generar.todos.generados",
					String.join(", ", generados)));
		}
		if (!existentes.isEmpty()) {
			JsfUtil.addInfoMessage(Constantes.getMensaje("reportesMesa.generar.todos.existentes",
					String.join(", ", existentes)));
		}
		if (!omitidos.isEmpty()) {
			JsfUtil.addWarningMessage(Constantes.getMensaje("reportesMesa.generar.todos.omitidos",
					String.join(" | ", omitidos)));
		}
		if (generados.isEmpty() && existentes.isEmpty() && omitidos.isEmpty()) {
			JsfUtil.addInfoMessage(Constantes.getMensaje("reportesMesa.generar.todos.sin.documentos"));
		}
	}

	/**
	 * Descarga en un ZIP los documentos vigentes de la mesa.
	 *
	 * <p>Cada archivo se resuelve con el mismo {@code obtenerDocumentoActivo} de la
	 * descarga individual, que valida dependencias, acceso y disponibilidad. Un
	 * documento bloqueado o inexistente simplemente no se incluye: no se fuerza
	 * ninguna regla ni se generan documentos.
	 */
	public StreamedContent descargarDocumentosMesa(Integer mesa, Integer recinto, String nombreMesa,
			String nombreRecinto) {
		List<String> incluidos = new ArrayList<>();
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8)) {
			for (TipoDocumentoMesa tipo : TipoDocumentoMesa.values()) {
				if (!tipo.isDocumentoConsultable()) {
					continue;
				}
				try {
					DocumentoDTO documento = reporteMesaService.obtenerDocumentoActivo(tipo, procesoId, recinto, mesa,
							personaId(), presidenteRestringido);
					byte[] contenido;
					try (InputStream entrada = RepositorioDocumentos.abrirLectura(documento.getPath())) {
						contenido = entrada.readAllBytes();
					}
					zip.putNextEntry(new ZipEntry(nombreEnZip(tipo, documento)));
					zip.write(contenido);
					zip.closeEntry();
					incluidos.add(nombreCorto(tipo));
				} catch (NegocioException e) {
					log.debug("Documento {} no disponible para la mesa {}: {}", tipo, mesa, e.getMessage());
				}
			}
		} catch (Exception e) {
			log.error("ERROR AL EMPAQUETAR DOCUMENTOS DE LA MESA {}", mesa, e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.descargar.todos.error"));
			return null;
		}
		if (incluidos.isEmpty()) {
			JsfUtil.addWarningMessage(Constantes.getMensaje("reportesMesa.descargar.todos.sin.documentos"));
			return null;
		}
		procesoBean.okActivityRegister("DESCARGA DOCUMENTOS DE MESA " + (nombreMesa == null ? mesa : nombreMesa),
				String.join(", ", incluidos));
		byte[] paquete = salida.toByteArray();
		return DefaultStreamedContent.builder().contentType("application/zip")
				.name(nombrePaquete(nombreRecinto, nombreMesa)).contentLength((long) paquete.length)
				.stream(() -> new ByteArrayInputStream(paquete)).build();
	}

	/** Nombre legible dentro del ZIP, conservando la extensión real del archivo. */
	static String nombreEnZip(TipoDocumentoMesa tipo, DocumentoDTO documento) {
		String extension = documento.getExtension() == null ? "" : documento.getExtension().trim();
		if (!extension.isEmpty() && !extension.startsWith(".")) {
			extension = "." + extension;
		}
		if (extension.isEmpty() && documento.getNombre() != null && documento.getNombre().contains(".")) {
			extension = documento.getNombre().substring(documento.getNombre().lastIndexOf('.'));
		}
		return nombreDescriptivo(tipo) + extension.toLowerCase(java.util.Locale.ROOT);
	}

	/** 01_Padron_electoral, 02_Acta_parcial_escrutinio, 03_Certificados_votacion, 04_Credenciales_JRV, 05_Acta_fisica_escrutinio. */
	static String nombreDescriptivo(TipoDocumentoMesa tipo) {
		return switch (tipo) {
		case PADRON_MESA -> "01_Padron_electoral";
		case ACTA_PARCIAL -> "02_Acta_parcial_escrutinio";
		case CERTIFICADOS_VOTACION -> "03_Certificados_votacion";
		case CREDENCIALES_JRV -> "04_Credenciales_JRV";
		case ACTA_FISICA_ESCRUTINIO -> "05_Acta_fisica_escrutinio";
		case DESIGNACION_MJRV -> "06_Designacion_JRV";
		};
	}

	/**
	 * Nombre del ZIP: recinto y mesa, sin tildes ni símbolos, p. ej. Unidad_Educativa_Central_Mesa_001.zip.
	 * Un número de mesa (o «MESA 12») se completa a tres dígitos; otro nombre se usa tal cual.
	 */
	static String nombrePaquete(String recinto, String nombreMesa) {
		String mesa = nombreMesa == null ? "" : nombreMesa.trim();
		java.util.regex.Matcher numero = java.util.regex.Pattern.compile("(?i)^(?:mesa\\s*)?(\\d+)$").matcher(mesa);
		if (numero.matches()) {
			mesa = String.format(java.util.Locale.ROOT, "%03d", Long.parseLong(numero.group(1)));
		}
		String nombre = segmentoArchivo(recinto);
		String segmentoMesa = segmentoArchivo(mesa);
		return (nombre.isEmpty() ? "Recinto" : nombre) + "_Mesa_" + (segmentoMesa.isEmpty() ? "SN" : segmentoMesa)
				+ ".zip";
	}

	/** Texto apto para nombre de archivo: sin tildes, solo letras, números y guiones bajos. */
	private static String segmentoArchivo(String texto) {
		if (texto == null) {
			return "";
		}
		String limpio = java.text.Normalizer.normalize(texto.trim(), java.text.Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
		return limpio.length() > 80 ? limpio.substring(0, 80).replaceAll("_+$", "") : limpio;
	}

	public StreamedContent descargarDocumentoMesa(Integer mesa, Integer recinto, String tipo) {
		try {
			DocumentoDTO documento = reporteMesaService.obtenerDocumentoActivo(TipoDocumentoMesa.valueOf(tipo),
					procesoId, recinto, mesa, personaId(), presidenteRestringido);
			return documentoBean.obtenerArchivo(documento);
		} catch (Exception e) {
			log.warn("No fue posible descargar documento de mesa {}", mesa);
			JsfUtil.addErrorMessage(e instanceof NegocioException ? e.getMessage()
					: Constantes.getMensaje("reportesMesa.error.documento.no.disponible"));
			return null;
		}
	}

	public void visualizarActaFisica(Integer mesa, Integer recinto) {
		actaFisicaVisualizada = null;
		contenidoActaFisica = null;
		mesaActaFinalId = null;
		recintoActaFinalId = null;
		puedeValidarActaFinal = false;
		motivoActaFinal = null;
		revisionActaFinal = new ec.com.antenasur.dto.RevisionActaFinalDTO();
		resultadosActaFinal = new ArrayList<>();
		try {
			actaFisicaVisualizada = reporteMesaService.obtenerDocumentoActivo(TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO,
					procesoId, recinto, mesa, personaId(), presidenteRestringido);
			ReporteMesaDTO datos = reporteMesaService.consultar(procesoId, recinto, mesa, personaId(),
					presidenteRestringido);
			// Sufragantes y observación del conteo: diferencia de papeletas que el Tribunal justifica al validar.
			sufragantesActaFinal = datos != null && datos.getCabecera() != null
					&& datos.getCabecera().getTotalSufragantes() != null ? datos.getCabecera().getTotalSufragantes() : 0;
			observacionConteoActaFinal = datos != null && datos.getCabecera() != null
					? datos.getCabecera().getObservacionConteo() : null;
			// Mismo orden que el acta impresa (listas, nulos, blancos, papeletas), como el conteo de Acta E.
			resultadosActaFinal = datos != null && datos.getEscrutinios() != null
					? ec.com.antenasur.dto.RevisionActaFinalDTO.ordenarComoActa(datos.getEscrutinios())
					: new ArrayList<>();
			mesaActaFinalId = mesa;
			recintoActaFinalId = recinto;
			revisionActaFinal.setResultados(resultadosActaFinal);
			var imagen = documentoBean.obtenerArchivo(actaFisicaVisualizada);
			if (imagen == null)
				throw new NegocioException(Constantes.getMensaje("reportesMesa.actaFisica.error.visualizar"));
			try (var contenido = imagen.getStream().get()) {
				contenidoActaFisica = contenido.readAllBytes();
			}
			try {
				disponibilidadDocumental.validarFinal(procesoId, mesa);
				// Validar el acta como dato oficial es solo del Tribunal (ActaFisicaEscrutinioService).
				boolean validada = ActaFisicaEscrutinioService.VALIDADA.equals(actaFisicaVisualizada.getEstadoRevision());
				puedeValidarActaFinal = tieneRol("SITEC-Tribunal") && !validada;
				if (!validada && !tieneRol("SITEC-Tribunal")) {
					motivoActaFinal = Constantes.getMensaje("reportesMesa.actaFisica.soloTribunal");
				}
			} catch (NegocioException e) {
				motivoActaFinal = e.getMessage();
			}
			org.primefaces.PrimeFaces.current().ajax().addCallbackParam("documentoDisponible", true);
		} catch (NegocioException e) {
			actaFisicaVisualizada = null;
			resultadosActaFinal = new ArrayList<>();
			JsfUtil.addWarningMessage(e.getMessage());
		} catch (Exception e) {
			actaFisicaVisualizada = null;
			log.warn("No fue posible visualizar el acta fisica de la mesa {}", mesa, e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.actaFisica.error.visualizar"));
		}
	}

	public void visualizarJunta(Integer mesa, Integer recinto) {
		juntaVisualizada = new ArrayList<>();
		try {
			juntaVisualizada = reporteMesaService.visualizarJunta(procesoId, recinto, mesa);
			org.primefaces.PrimeFaces.current().ajax().addCallbackParam("documentoDisponible", true);
		} catch (NegocioException e) {
			JsfUtil.addWarningMessage(e.getMessage());
		}
	}

	/**
	 * Renderiza la instantanea autorizada sin retener entidades ni consultar JPA
	 * desde un getter.
	 */
	public StreamedContent getImagenActaFisica() {
		if (contenidoActaFisica == null)
			return null;
		return org.primefaces.model.DefaultStreamedContent.builder().contentType("image/jpeg")
				.stream(() -> new java.io.ByteArrayInputStream(contenidoActaFisica)).build();
	}

	public boolean isPuedeValidarActaFinal() {
		return puedeValidarActaFinal;
	}

	public long getSubtotalValidosActaFinal() {
		return revisionActaFinal.getValidos();
	}

	public long getVotosBlancosActaFinal() {
		return revisionActaFinal.getBlancos();
	}

	public long getVotosNulosActaFinal() {
		return revisionActaFinal.getNulos();
	}

	public long getTotalVotosActaFinal() {
		return revisionActaFinal.getTotal();
	}

	public boolean isResultadosActaFinalCuadrados() {
		return revisionActaFinal.isCuadrada();
	}

	/** Sufragantes del padrón y observación del conteo de la mesa del acta en revisión. */
	private int sufragantesActaFinal;
	@Getter
	private String observacionConteoActaFinal;

	/** Sufragantes − votos emitidos − papeletas restantes de lo que se va a validar. */
	public int getDiferenciaPapeletasActaFinal() {
		return ec.com.antenasur.service.tec.EscrutinioService.calcularCuadrePapeletas(sufragantesActaFinal,
				Math.toIntExact(revisionActaFinal.getTotal()), Math.toIntExact(revisionActaFinal.getPapeletasRestantes()));
	}

	/** Papeletas que no cuadran con el padrón y aún sin justificación: el Tribunal la registra al validar. */
	public boolean isCuadreActaFinalPorJustificar() {
		int diferencia = getDiferenciaPapeletasActaFinal();
		return diferencia != 0 && !ec.com.antenasur.service.tec.EscrutinioService.cuadreJustificado(observacionConteoActaFinal, diferencia);
	}

	public java.util.List<String> getMotivosCuadre() {
		return ec.com.antenasur.service.tec.EscrutinioService.motivosCuadre();
	}

	public void guardarActaFinal() {
		try {
			if (!isPuedeValidarActaFinal() || actaFisicaVisualizada == null || mesaActaFinalId == null) {
				throw new NegocioException(Constantes.getMensaje("reportesMesa.actaFisica.error.validar"));
			}
			revisionActaFinal.setIpRevisor(JsfUtil.getIPAddress());
			actaFisicaEscrutinioService.validarActaFinal(actaFisicaVisualizada.getId(), mesaActaFinalId, procesoId,
					revisionActaFinal);
			actaFisicaVisualizada.setEstadoRevision(ActaFisicaEscrutinioService.VALIDADA);
			puedeValidarActaFinal = false;
			actualizarResumenDocumental(mesaActaFinalId);
			JsfUtil.addSuccessMessage(Constantes.getMensaje("reportesMesa.actaFisica.validada"));
		} catch (NegocioException e) {
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (Exception e) {
			log.error("ERROR AL VALIDAR ACTA FINAL DE MESA {}", mesaActaFinalId, e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.actaFisica.error.validar"));
		}
	}

	public void cambiarResultadosActaFinal() {
		revisionActaFinal.setRevisada(false);
	}

	public void actualizarDisponibilidadDocumental() {
		int primera = primeraFilaDocumental;
		cargarResumenesDocumentales();
		if (primera < resumenesDocumentales.size())
			primeraFilaDocumental = primera;
	}

	private void cargarResumenesDocumentales() {
		primeraFilaDocumental = 0;
		mesasSinEmpadronados = 0;
		if (procesoId == null) {
			resumenesDocumentales = new ArrayList<>();
			alcanceDocumental = new ArrayList<>();
			return;
		}
		try {
			resumenesDocumentales = new ArrayList<>(reporteMesaService.listarResumenDocumentos(procesoId, null, null,
					personaId(), presidenteRestringido));
			cargarOpcionesDocumentales();
			resumenesDocumentales
					.removeIf(fila -> (cantonDocumentalId != null && !cantonDocumentalId.equals(fila.getCantonId()))
							|| (parroquiaDocumentalId != null && !parroquiaDocumentalId.equals(fila.getParroquiaId())));
			if (busquedaDocumental != null && !busquedaDocumental.isBlank()) {
				String texto = busquedaDocumental.trim().toLowerCase(java.util.Locale.ROOT);
				resumenesDocumentales.removeIf(
						fila -> !(texto(fila.getRecinto()).contains(texto) || texto(fila.getMesa()).contains(texto)));
			}
			mesasSinEmpadronados = reporteMesaService.contarMesasSinEmpadronados(procesoId, cantonDocumentalId,
					parroquiaDocumentalId);
			// Alcance de la barra de progreso: los mismos filtros, salvo el de estado.
			alcanceDocumental = new ArrayList<>(resumenesDocumentales);
			if (estadoDocumental != null) {
				resumenesDocumentales.removeIf(fila -> !estadoDocumental.equals(fila.getEstadoDocumental()));
			}
		} catch (NegocioException e) {
			resumenesDocumentales = new ArrayList<>();
			alcanceDocumental = new ArrayList<>();
			JsfUtil.addWarningMessage(e.getMessage());
		}
	}

	/** Mesas filtradas por cantón, parroquia y búsqueda (sin el filtro de estado): base de la barra de progreso. */
	private List<MesaDocumentosDTO> alcanceDocumental = new ArrayList<>();

	/**
	 * Avance documental del alcance: mesas con todos los documentos generables vigentes (COMPLETO) sobre el
	 * total, con el desglose por estado. El acta física tiene su propio estado y no entra en el cálculo.
	 */
	public record ProgresoDocumental(int total, int completas, int avanzadas, int parciales, int pendientes) {
		public int getPorcentaje() {
			return total == 0 ? 0 : (int) Math.floor(completas * 100.0 / total);
		}

		public int getTotal() { return total; }
		public int getCompletas() { return completas; }
		public int getAvanzadas() { return avanzadas; }
		public int getParciales() { return parciales; }
		public int getPendientes() { return pendientes; }
	}

	/** Rótulo de la categoría con el texto del acta impresa (revisión del acta física). */
	public String etiquetaCategoriaActa(EscrutinioDTO resultado) {
		return ec.com.antenasur.dto.RevisionActaFinalDTO.etiquetaEnActa(resultado);
	}

	public ProgresoDocumental getProgresoDocumental() {
		int completas = 0, avanzadas = 0, parciales = 0, pendientes = 0;
		for (MesaDocumentosDTO fila : alcanceDocumental) {
			switch (fila.getEstadoDocumental()) {
			case "COMPLETO" -> completas++;
			case "AVANZADO" -> avanzadas++;
			case "PENDIENTE" -> pendientes++;
			default -> parciales++;
			}
		}
		return new ProgresoDocumental(alcanceDocumental.size(), completas, avanzadas, parciales, pendientes);
	}

	private void actualizarResumenDocumental(Integer mesaId) {
		MesaDocumentosDTO actualizado = reporteMesaService.consultarResumenDocumento(procesoId, mesaId, personaId(),
				presidenteRestringido);
		if (actualizado == null)
			return;
		for (int i = 0; i < alcanceDocumental.size(); i++) {
			if (mesaId.equals(alcanceDocumental.get(i).getMesaId())) {
				alcanceDocumental.set(i, actualizado);
				break;
			}
		}
		for (int i = 0; i < resumenesDocumentales.size(); i++) {
			if (mesaId.equals(resumenesDocumentales.get(i).getMesaId())) {
				if (estadoDocumental != null && !estadoDocumental.equals(actualizado.getEstadoDocumental()))
					resumenesDocumentales.remove(i);
				else
					resumenesDocumentales.set(i, actualizado);
				if (primeraFilaDocumental >= resumenesDocumentales.size())
					primeraFilaDocumental = 0;
				return;
			}
		}
	}

	private void cargarOpcionesDocumentales() {
		java.util.Map<Integer, String> cantones = new java.util.TreeMap<>();
		java.util.Map<Integer, String> parroquias = new java.util.TreeMap<>();
		for (MesaDocumentosDTO fila : resumenesDocumentales) {
			if (fila.getCantonId() != null)
				cantones.put(fila.getCantonId(), fila.getCanton());
			if (fila.getParroquiaId() != null
					&& (cantonDocumentalId == null || cantonDocumentalId.equals(fila.getCantonId())))
				parroquias.put(fila.getParroquiaId(), fila.getParroquia());
		}
		cantonesDocumentales = cantones.entrySet().stream().map(e -> new OpcionPadronDTO(e.getKey(), e.getValue()))
				.toList();
		parroquiasDocumentales = parroquias.entrySet().stream().map(e -> new OpcionPadronDTO(e.getKey(), e.getValue()))
				.toList();
	}

	private String texto(String valor) {
		return valor == null ? "" : valor.toLowerCase(java.util.Locale.ROOT);
	}

	public void cargarRecintos() {
		recintoId = null;
		mesaId = null;
		reporte = null;
		recintos = new ArrayList<>(reporteMesaService.listarRecintos(procesoId, personaId(), presidenteRestringido));
		mesas = new ArrayList<>();
		if (presidenteRestringido && recintos.size() == 1) {
			recintoId = recintos.get(0).getId();
			cargarMesas();
		}
	}

	public void cargarMesas() {
		mesaId = null;
		reporte = null;
		mesas = new ArrayList<>(
				reporteMesaService.listarMesas(procesoId, recintoId, personaId(), presidenteRestringido));
		if (presidenteRestringido && mesas.size() == 1) {
			mesaId = mesas.get(0).getId();
			consultar();
		}
	}

	public void consultar() {
		certificados = null;
		reporte = null;
		if (procesoId == null || recintoId == null || mesaId == null) {
			JsfUtil.addWarningMessage(Constantes.getMensaje("reportesMesa.error.seleccion"));
			return;
		}
		try {
			reporte = reporteMesaService.consultar(procesoId, recintoId, mesaId, personaId(), presidenteRestringido);
		} catch (NegocioException e) {
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (Exception e) {
			log.error("ERROR CONSULTAR REPORTE DE MESA", e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.error.consulta"));
		}
	}

	public void generarActaParcial() {
		try {
			DocumentoDTO documento = reporteMesaService.generarActaParcial(procesoId, recintoId, mesaId, personaId(),
					presidenteRestringido);
			consultar();
			procesoBean.okActivityRegister("GENERA ACTA PARCIAL DE ESCRUTINIO", documento.getCodigo());
			JsfUtil.addSuccessMessage(Constantes.getMensaje("reportesMesa.exito.acta", documento.getNombre()));
		} catch (NegocioException e) {
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (ec.com.antenasur.security.qr.AccesoQrException e) {
			log.warn("ACTA PARCIAL SIN QR EMITIBLE (mesa {}): {}", mesaId, e.getMessage());
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (Exception e) {
			log.error("ERROR GENERAR ACTA PARCIAL", e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.error.generar.acta"));
		}
	}

	public void generarPadron() {
		try {
			DocumentoDTO documento = reporteMesaService.generarPadron(procesoId, recintoId, mesaId, personaId(),
					presidenteRestringido);
			consultar();
			procesoBean.okActivityRegister("GENERA PADRON ELECTORAL DE MESA",
					datosBitacora(TipoDocumentoMesa.PADRON_MESA, documento));
			JsfUtil.addSuccessMessage(Constantes.getMensaje("reportesMesa.exito.padron", documento.getNombre()));
		} catch (NegocioException e) {
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (Exception e) {
			log.error("ERROR GENERAR PADRON DE MESA", e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.error.generar.padron"));
		}
	}

	public void generarCertificados() {
		certificados = null;
		try {
			certificados = reporteMesaService.generarCertificados(procesoId, recintoId, mesaId, personaId(),
					presidenteRestringido);
			reporte.getDocumentos().removeIf(d -> certificados.getTipoDocumentoId().equals(d.getTipoDocumentoId()));
			reporte.getDocumentos().add(0, certificados);
			procesoBean.okActivityRegister("GENERA CERTIFICADOS DE VOTACION", certificados.getCodigo());
			JsfUtil.addSuccessMessage(Constantes.getMensaje("reportesMesa.certificados.exito"));
		} catch (NegocioException e) {
			JsfUtil.addErrorMessage(e.getMessage());
		} catch (Exception e) {
			log.error("ERROR GENERAR CERTIFICADOS DE VOTACION", e);
			JsfUtil.addErrorMessage(Constantes.getMensaje("reportesMesa.certificados.error"));
		}
	}

	private Integer personaId() {
		return loginBean != null && loginBean.getUsuario() != null ? loginBean.getUsuario().getPersonaId() : null;
	}

	private boolean tieneRol(String rol) {
		return loginBean != null && loginBean.getRoles() != null && loginBean.getRoles().contains(rol);
	}
}
