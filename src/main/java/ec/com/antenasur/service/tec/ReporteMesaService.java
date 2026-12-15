package ec.com.antenasur.service.tec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.annotation.Resource;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;

import ec.com.antenasur.dto.CategoriaVotoDTO;
import ec.com.antenasur.dto.CertificadoVotacionDTO;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.dto.DocumentoDTO;
import ec.com.antenasur.dto.EscrutinioDTO;
import ec.com.antenasur.dto.MesaDTO;
import ec.com.antenasur.dto.MiembroJRVDTO;
import ec.com.antenasur.dto.PadronDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.RecintoDTO;
import ec.com.antenasur.dto.ReporteMesaDTO;
import ec.com.antenasur.dto.MesaDocumentosDTO;
import ec.com.antenasur.enums.TipoDocumentoMesa;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.DocumentoFacade;
import ec.com.antenasur.facade.tec.MesaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.facade.tec.TipoDocumentoFacade;
import ec.com.antenasur.itext.PadronMesaPdf;
import ec.com.antenasur.itext.ReportePFD;
import ec.com.antenasur.itext.ReporteXLSX;
import ec.com.antenasur.model.tec.Documentos;
import ec.com.antenasur.model.tec.Mesa;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.TipoDocumento;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.RepositorioDocumentos;

/** Reglas de consulta y generación documental por proceso, recinto y mesa. */
@Stateless
public class ReporteMesaService {
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ReporteMesaService.class);

	@Inject
	private EmisionAccesoQrService emisionQr;

	@Inject
	private ProcesoElectoralService procesoService;
	@Inject
	private ProcesoElectoralFacade procesoFacade;
	@Inject
	private RecintoService recintoService;
	@Inject
	private MesaService mesaService;
	@Inject
	private MesaFacade mesaFacade;
	@Inject
	private EscrutinioService escrutinioService;
	@Inject
	private CategoriaVotoService categoriaVotoService;
	@Inject
	private PadronService padronService;
	@Inject
	private MiembroJRVService miembroJrvService;
	@Inject
	private DocumentoService documentoService;
	@Inject
	private DocumentoFacade documentoFacade;
	@Inject
	private TipoDocumentoFacade tipoDocumentoFacade;
	@Inject
	private CronogramaFaseFacade cronogramaFacade;
	@Inject
	private AccesoDocumentoMesaService accesoDocumental;
	@Inject
	private DisponibilidadDocumentoMesaService disponibilidad;
	@Inject
	private ec.com.antenasur.facade.tec.GestionPadronFacade gestionPadronFacade;

	public static final String TIPO_CERTIFICADOS = "CERTIFICADOS DE VOTACION DE MESA";

	@Resource
	private TransactionSynchronizationRegistry transacciones;

	@Resource
	private SessionContext sessionContext;

	public List<ProcesoElectoralDTO> listarProcesos() {
		return procesoService.listarDTOs();
	}

	public List<MesaDocumentosDTO> listarResumenDocumentos(Integer procesoId, Integer cantonId, Integer parroquiaId,
			Integer personaId, boolean presidenteRestringido) {
		ProcesoElectoral activo = procesoService.getActivo();
		if (activo == null || !activo.getId().equals(procesoId)) {
			throw new NegocioException(mensaje("reportesMesa.error.proceso.activo"));
		}
		Integer mesaPermitida = accesoDocumental.mesaPermitida(procesoId);
		var filas = mesaFacade.listarResumenDocumentos(procesoId, cantonId, parroquiaId, mesaPermitida);
		disponibilidad.completar(procesoId, filas);
		return filas;
	}

	/**
	 * Mesas activas «Sin empadronados» del proceso activo en el cantón/parroquia indicados (los
	 * mismos que cuenta Padrón): no se listan en Documentos por mesa y se informan en un aviso.
	 * Cero para el Presidente de Mesa, que solo ve su mesa.
	 */
	public long contarMesasSinEmpadronados(Integer procesoId, Integer cantonId, Integer parroquiaId) {
		ProcesoElectoral activo = procesoService.getActivo();
		if (activo == null || !activo.getId().equals(procesoId) || accesoDocumental.mesaPermitida(procesoId) != null) {
			return 0;
		}
		ec.com.antenasur.dto.FiltroPadronDTO filtro = new ec.com.antenasur.dto.FiltroPadronDTO();
		filtro.setProcesoId(procesoId);
		filtro.setCantonId(cantonId);
		filtro.setParroquiaId(parroquiaId);
		return gestionPadronFacade.contarMesas(filtro, false);
	}

	public MesaDocumentosDTO consultarResumenDocumento(Integer procesoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido) {
		ProcesoElectoral activo = procesoService.getActivo();
		if (activo == null || !activo.getId().equals(procesoId) || mesaId == null) {
			throw new NegocioException(mensaje("reportesMesa.error.proceso.activo"));
		}
		accesoDocumental.validar(mesaId, procesoId);
		List<MesaDocumentosDTO> filas = mesaFacade.listarResumenDocumentos(procesoId, null, null, mesaId);
		disponibilidad.completar(procesoId, filas);
		return filas.isEmpty() ? null : filas.get(0);
	}

	public DocumentoDTO generarDocumentoMesa(TipoDocumentoMesa tipo, boolean regenerar, Integer procesoId,
			Integer recintoId, Integer mesaId, Integer personaId, boolean presidenteRestringido) {
		if (tipo == null || !tipo.isDocumentoGenerable()) {
			throw new NegocioException(mensaje("reportesMesa.error.documento.no.generable"));
		}
		return switch (tipo) {
		case PADRON_MESA -> generarPadron(procesoId, recintoId, mesaId, personaId, presidenteRestringido, regenerar);
		case ACTA_PARCIAL -> generarActaParcial(procesoId, recintoId, mesaId, personaId, presidenteRestringido,
				regenerar);
		case CERTIFICADOS_VOTACION -> generarCertificados(procesoId, recintoId, mesaId, personaId,
				presidenteRestringido, regenerar);
		case CREDENCIALES_JRV -> generarCredencialesJrv(procesoId, recintoId, mesaId, personaId,
				presidenteRestringido, regenerar);
		case ACTA_FISICA_ESCRUTINIO, DESIGNACION_MJRV -> throw new NegocioException(
				mensaje("reportesMesa.error.documento.no.generable"));
		};
	}

	public DocumentoDTO obtenerDocumentoActivo(TipoDocumentoMesa tipo, Integer procesoId, Integer recintoId,
			Integer mesaId, Integer personaId, boolean presidenteRestringido) {
		if (tipo == null || !tipo.isDocumentoConsultable()) {
			throw new NegocioException(mensaje("reportesMesa.error.documento.no.generable"));
		}
		disponibilidad.validar(tipo, procesoId, recintoId, mesaId, false);
		ProcesoElectoral proceso = procesoId != null ? procesoFacade.find(procesoId) : null;
		Mesa mesa = mesaId != null ? mesaFacade.buscarDetallePorId(mesaId) : null;
		validarSeleccion(proceso, recintoId, mesa);
		validarAcceso(mesaId, procesoId, personaId, presidenteRestringido);
		Documentos documento = documentoService.buscarActivoPorMesaProcesoTipo(mesaId, procesoId,
				obtenerTipo(tipo.getNombreTipo()).getId());
		if (documento == null || !RepositorioDocumentos.estaDisponible(documento.getPath())) {
			throw new NegocioException(mensaje("reportesMesa.error.documento.no.disponible"));
		}
		documentoService.validarContextoMesa(documento, mesaId, procesoId, recintoId);
		return toDocumentoDisponible(documento);
	}

	public List<MiembroJRVDTO> visualizarJunta(Integer procesoId, Integer recintoId, Integer mesaId) {
		disponibilidad.validar(TipoDocumentoMesa.DESIGNACION_MJRV, procesoId, recintoId, mesaId, false);
		return miembroJrvService.listarDTOsPorMesaProceso(mesaId, procesoId);
	}

	public List<RecintoDTO> listarRecintos(Integer procesoId, Integer personaId, boolean presidenteRestringido) {
		if (procesoId == null) {
			return Collections.emptyList();
		}
		Integer permitida = accesoDocumental.mesaPermitida(procesoId);
		if (permitida != null) {
			return List.of(RecintoDTO.fromEntity(mesaFacade.buscarDetallePorId(permitida).getRecinto()));
		}
		return recintoService.listarDTOsPorProceso(procesoId);
	}

	public List<MesaDTO> listarMesas(Integer procesoId, Integer recintoId, Integer personaId,
			boolean presidenteRestringido) {
		if (procesoId == null || recintoId == null) {
			return Collections.emptyList();
		}
		Integer permitida = accesoDocumental.mesaPermitida(procesoId);
		if (permitida != null) {
			Mesa mesa = mesaFacade.buscarDetallePorId(permitida);
			if (mesa == null || mesa.getRecinto() == null || !recintoId.equals(mesa.getRecinto().getId())) {
				return Collections.emptyList();
			}
			return List.of(MesaDTO.fromEntity(mesa));
		}
		return mesaService.listarDTOsPorRecintoYProceso(recintoId, procesoId);
	}

	public ReporteMesaDTO consultar(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido) {
		ProcesoElectoral proceso = procesoId != null ? procesoFacade.find(procesoId) : null;
		Mesa mesa = mesaId != null ? mesaFacade.buscarDetallePorId(mesaId) : null;
		validarSeleccion(proceso, recintoId, mesa);
		validarAcceso(mesaId, procesoId, personaId, presidenteRestringido);

		ReporteMesaDTO reporte = new ReporteMesaDTO();
		reporte.setProceso(ProcesoElectoralDTO.fromEntity(proceso));
		ec.com.antenasur.model.tec.CronogramaFase faseSufragio = cronogramaFacade.getFasePorTipo(procesoId,
				FaseElectoral.SUFRAGIO);
		// Solo se toma la fecha de una fase vigente, con el mismo criterio que la
		// emisión de certificados: una fase desactivada no fija la fecha del acta.
		reporte.setFechaSufragio(faseSufragio != null && Boolean.TRUE.equals(faseSufragio.getEstado())
				? faseSufragio.getFechaInicio() : null);
		MesaDTO mesaDto = MesaDTO.fromEntity(mesa);
		reporte.setMesa(mesaDto);
		reporte.setRecinto(RecintoDTO.fromEntity(mesa.getRecinto()));
		reporte.setCabecera(escrutinioService.buscarCabeceraDTO(mesaId, procesoId));
		reporte.setEscrutinios(listarResultadosCompletos(mesaId, procesoId, mesaDto));
		reporte.setPadron(padronService.listarDTOsPorMesaIdsYProceso(List.of(mesaId), procesoId));
		reporte.setMiembrosJrv(miembroJrvService.listarDTOsPorMesaProceso(mesaId, procesoId));
		reporte.setDocumentos(documentosDisponibles(mesaId, procesoId));
		return reporte;
	}

	public DocumentoDTO generarActaParcial(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido) {
		return generarActaParcial(procesoId, recintoId, mesaId, personaId, presidenteRestringido, false);
	}

	private DocumentoDTO generarActaParcial(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido, boolean regenerar) {
		disponibilidad.validar(TipoDocumentoMesa.ACTA_PARCIAL, procesoId, recintoId, mesaId, true);
		ReporteMesaDTO reporte = consultar(procesoId, recintoId, mesaId, personaId, presidenteRestringido);
		if (!ec.com.antenasur.security.qr.ConfiguracionQr.habilitado())
			throw new NegocioException(mensaje("actaQr.error.emision.deshabilitada"));
		java.net.URI origenQr;
		try {
			origenQr = ec.com.antenasur.security.qr.ConfiguracionQr.origen();
		} catch (IllegalArgumentException e) {
			throw new NegocioException(mensaje("actaQr.error.emision.origen"));
		}
		validarVentanaQrActaParcial(procesoId);
		String contexto = hash(hashContextoActa(reporte) + "|QR2-OBLIGATORIO");
		TipoDocumento tipo = obtenerTipo(Constantes.TIPO_ACTA_PARCIAL_ESCRUTINIO);
		documentoFacade.bloquearMesaParaVersion(mesaId);
		Documentos documentoActivo = documentoService.buscarActivoPorMesaProcesoTipo(mesaId, procesoId, tipo.getId());
		Documentos existente = buscarDocumentoVigente(mesaId, procesoId, tipo.getId(), contexto);
		if (!regenerar && existente != null) {
			return toDocumentoDisponible(existente);
		}

		int version = documentoFacade.siguienteVersionMesaProcesoTipo(mesaId, procesoId, tipo.getId());
		LocalDateTime ahora = LocalDateTime.now();
		String codigo = "ACTA-PARCIAL-" + procesoId + "-R" + recintoId + "-M" + mesaId + "-"
				+ ahora.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + "-" + sufijo();
		String folio = String.format("AP-PE%02d-R%03d-M%03d-V%02d", procesoId, recintoId, mesaId, version);
		byte[] contenido;
		String tokenQr = ec.com.antenasur.security.qr.TokenActaQr.generar();
		try {
			// El código de barras lleva el folio: corto y sin símbolos que los lectores alteran.
			contenido = ReportePFD.generarFormularioActaParcial(reporte, folio, folio, ahora, usuarioActual(),
					ec.com.antenasur.security.qr.TokenActaQr.url(origenQr, tokenQr).toASCIIString());
		} catch (Exception e) {
			throw new NegocioException(mensaje("reportesMesa.error.generar.acta"));
		}
		DocumentoDTO guardado = almacenar(reporte, tipo, codigo, ".pdf", "application/pdf", contenido,
				"actas-escrutinio/parciales", contexto, regenerar || documentoActivo != null, version, folio);
		emisionQr.registrarParaDocumento(guardado.getId(), tokenQr);
		return guardado;
	}

	/**
	 * El acceso QR del acta parcial solo puede emitirse mientras su ventana de canje no haya
	 * vencido (fin del SUFRAGIO + {@code VentanaAccesoQr.VIGENCIA_POSTERIOR}); la emisión lo exige
	 * en {@code EmisionAccesoQrService}. Se comprueba antes de componer el PDF, con la misma regla
	 * y zona horaria, para informar la causa y la fecha en lugar de un error genérico.
	 */
	private void validarVentanaQrActaParcial(Integer procesoId) {
		var fase = cronogramaFacade.getFasePorTipo(procesoId, FaseElectoral.SUFRAGIO);
		if (fase == null || fase.getFechaInicio() == null || fase.getFechaFin() == null) {
			throw new NegocioException(mensaje("actaQr.error.emision.sin.sufragio"));
		}
		java.time.Instant hasta = ec.com.antenasur.security.qr.VentanaAccesoQr.hasta(fase.getFechaFin());
		if (!java.time.Instant.now().isBefore(hasta)) {
			throw new NegocioException(Constantes.getMensaje("actaQr.error.emision.vencida",
					hasta.atZone(ec.com.antenasur.security.qr.VentanaAccesoQr.ZONA)
							.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))));
		}
	}

	public DocumentoDTO generarPadron(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido) {
		return generarPadron(procesoId, recintoId, mesaId, personaId, presidenteRestringido, false);
	}

	private DocumentoDTO generarPadron(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido, boolean regenerar) {
		disponibilidad.validar(TipoDocumentoMesa.PADRON_MESA, procesoId, recintoId, mesaId, true);
		ReporteMesaDTO reporte = consultar(procesoId, recintoId, mesaId, personaId, presidenteRestringido);
		if (!Boolean.TRUE.equals(reporte.getProceso().getActivo())) {
			throw new NegocioException(mensaje("reportesMesa.error.padron.proceso.inactivo"));
		}
		if (reporte.getPadron().isEmpty()) {
			throw new NegocioException(mensaje("reportesMesa.error.sin.padron"));
		}
		String contexto = hashContextoPadron(reporte);
		TipoDocumento tipo = obtenerTipo(Constantes.TIPO_PADRON_ELECTORAL_MESA);
		documentoFacade.bloquearMesaParaVersion(mesaId);
		Documentos existente = buscarDocumentoVigente(mesaId, procesoId, tipo.getId(), contexto);
		if (!regenerar && existente != null) {
			return toDocumentoDisponible(existente);
		}

		int version = documentoFacade.siguienteVersionMesaProcesoTipo(mesaId, procesoId, tipo.getId());
		LocalDateTime ahora = LocalDateTime.now();
		String codigo = "PADRON-" + procesoId + "-M" + mesaId + "-"
				+ ahora.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + "-" + sufijo();
		byte[] contenido = generarPdfPadron(reporte, codigo, ahora);
		return almacenar(reporte, tipo, codigo, ".pdf", "application/pdf", contenido, "padrones-mesa", contexto,
				regenerar, version, null, nombrePadron(reporte, version));
	}

	/** Nombre de descarga: Padron_Mesa_<mesa>_V<n> (el código único queda como código de validación). */
	static String nombrePadron(ReporteMesaDTO reporte, int version) {
		String mesa = reporte.getMesa() != null && reporte.getMesa().getNombre() != null
				? reporte.getMesa().getNombre() : String.valueOf(reporte.getMesa() != null ? reporte.getMesa().getId() : "");
		mesa = java.text.Normalizer.normalize(mesa.trim(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
				.replaceAll("\\s+", "-").replaceAll("[^A-Za-z0-9_-]", "").replaceAll("-+", "-");
		return "Padron_Mesa_" + (mesa.isEmpty() ? "SN" : mesa) + "_V" + version;
	}

	public DocumentoDTO generarCertificados(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido) {
		return generarCertificados(procesoId, recintoId, mesaId, personaId, presidenteRestringido, true);
	}

	private DocumentoDTO generarCertificados(Integer procesoId, Integer recintoId, Integer mesaId, Integer personaId,
			boolean presidenteRestringido, boolean regenerar) {
		disponibilidad.validar(TipoDocumentoMesa.CERTIFICADOS_VOTACION, procesoId, recintoId, mesaId, true);
		ProcesoElectoral proceso = procesoId != null ? procesoFacade.find(procesoId) : null;
		Mesa mesa = mesaId != null ? mesaFacade.buscarDetallePorId(mesaId) : null;
		validarSeleccion(proceso, recintoId, mesa);
		validarAcceso(mesaId, procesoId, personaId, presidenteRestringido);
		var personas = padronService.listarCertificados(mesaId, procesoId);
		if (personas.isEmpty()) {
			throw new NegocioException(mensaje("reportesMesa.certificados.vacio"));
		}
		if (personas.stream().map(CertificadoVotacionDTO::personaId).distinct().count() != personas.size()) {
			throw new NegocioException(mensaje("reportesMesa.certificados.duplicados"));
		}
		var fase = cronogramaFacade.getFasePorTipo(procesoId, FaseElectoral.SUFRAGIO);
		if (fase == null || !Boolean.TRUE.equals(fase.getEstado()) || fase.getFechaInicio() == null) {
			throw new NegocioException(mensaje("reportesMesa.certificados.sin.fecha"));
		}
		ReporteMesaDTO contexto = new ReporteMesaDTO();
		contexto.setProceso(ProcesoElectoralDTO.fromEntity(proceso));
		contexto.setMesa(MesaDTO.fromEntity(mesa));
		contexto.setRecinto(RecintoDTO.fromEntity(mesa.getRecinto()));
		personas = numerarSegunPadron(contexto, personas, proceso.isProcesoCerrado());
		TipoDocumento tipo = obtenerTipo(TIPO_CERTIFICADOS);
		documentoFacade.bloquearMesaParaVersion(mesaId);
		String huella = hash(contextoBase(contexto).append('|').append(fase.getFechaInicio().getTime()).append('|')
				.append(personas).toString());
		Documentos vigente = buscarDocumentoVigente(mesaId, procesoId, tipo.getId(), huella);
		if (!regenerar && vigente != null)
			return toDocumentoDisponible(vigente);
		String codigo = "certificados_votacion_" + procesoId + "_mesa_" + mesaId + "_"
				+ LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + "_" + sufijo();
		byte[] contenido;
		try {
			contenido = ReportePFD.generarCertificadosVotacion(contexto, personas, fase.getFechaInicio());
		} catch (Exception e) {
			throw new NegocioException(mensaje("reportesMesa.certificados.error"));
		}
		return almacenar(contexto, tipo, codigo, ".pdf", "application/pdf", contenido, "certificados-votacion", huella,
				regenerar);
	}

	/**
	 * Asigna a cada certificado el número de la persona en el padrón impreso de la mesa y los ordena por
	 * ese número. Exige primero el PDF del padrón vigente: su huella debe coincidir con el padrón actual
	 * (si el padrón cambió, hay que regenerarlo antes). El número se calcula con el mismo orden con el que
	 * se imprime el padrón ({@link #generarPdfPadron}), sin guardar nada en la base de datos.
	 *
	 * <p>Con el proceso cerrado el padrón ya no se regenera: si falta o no coincide con los datos actuales
	 * (por ejemplo, se corrigió un nombre), los certificados salen sin número en vez de con uno equivocado.
	 */
	private List<CertificadoVotacionDTO> numerarSegunPadron(ReporteMesaDTO contexto,
			List<CertificadoVotacionDTO> personas, boolean cerrado) {
		Integer mesaId = contexto.getMesa().getId();
		Integer procesoId = contexto.getProceso().getId();
		contexto.setPadron(padronService.listarDTOsPorMesaIdsYProceso(List.of(mesaId), procesoId));
		TipoDocumento tipoPadron = obtenerTipo(Constantes.TIPO_PADRON_ELECTORAL_MESA);
		if (contexto.getPadron().isEmpty()
				|| buscarDocumentoVigente(mesaId, procesoId, tipoPadron.getId(), hashContextoPadron(contexto)) == null) {
			if (cerrado) {
				return personas;
			}
			throw new NegocioException(mensaje("reportesMesa.certificados.sin.padron"));
		}
		java.util.Map<Integer, Integer> numeros = new java.util.HashMap<>();
		for (int i = 0; i < contexto.getPadron().size(); i++) {
			PadronDTO fila = contexto.getPadron().get(i);
			if (fila.getIglesiaPersona() != null && fila.getIglesiaPersona().getPersona() != null) {
				numeros.putIfAbsent(fila.getIglesiaPersona().getPersona().getId(), i + 1);
			}
		}
		List<CertificadoVotacionDTO> numeradas = new ArrayList<>(personas.size());
		for (CertificadoVotacionDTO persona : personas) {
			Integer numero = numeros.get(persona.personaId());
			if (numero == null) {
				throw new NegocioException(mensaje("reportesMesa.certificados.sin.padron"));
			}
			numeradas.add(persona.conNumero(numero));
		}
		numeradas.sort(java.util.Comparator.comparingInt(CertificadoVotacionDTO::numero));
		return numeradas;
	}

	/** Tipo documental de las credenciales de la JRV (migración V15). */
	public static final String TIPO_CREDENCIALES_JRV = "CREDENCIALES JRV DE MESA";

	/**
	 * Credenciales oficiales de los miembros de la JRV de la mesa en el proceso: un PDF por mesa,
	 * con versiones. Exige la junta completa (las 4 dignidades) y el permiso de revisor, validados
	 * por {@link DisponibilidadDocumentoMesaService}. Si los datos no cambiaron y no se pide
	 * regenerar, devuelve el documento vigente (sin duplicar).
	 */
	private DocumentoDTO generarCredencialesJrv(Integer procesoId, Integer recintoId, Integer mesaId,
			Integer personaId, boolean presidenteRestringido, boolean regenerar) {
		disponibilidad.validar(TipoDocumentoMesa.CREDENCIALES_JRV, procesoId, recintoId, mesaId, true);
		ProcesoElectoral proceso = procesoId != null ? procesoFacade.find(procesoId) : null;
		Mesa mesa = mesaId != null ? mesaFacade.buscarDetallePorId(mesaId) : null;
		validarSeleccion(proceso, recintoId, mesa);
		validarAcceso(mesaId, procesoId, personaId, presidenteRestringido);
		List<MiembroJRVDTO> miembros = new ArrayList<>(miembroJrvService.listarDTOsPorMesaProceso(mesaId, procesoId));
		if (!miembroJrvService.consultarEstadoJunta(mesaId, procesoId).isCompleta() || miembros.isEmpty()) {
			throw new NegocioException(mensaje("reportesMesa.regla.jrv"));
		}
		// Orden de la junta: Presidente, Secretario, Tesorero, Vocal.
		miembros.sort(java.util.Comparator.comparingInt(m -> ordenDignidad(m.getCargoNombre())));
		ReporteMesaDTO contexto = new ReporteMesaDTO();
		contexto.setProceso(ProcesoElectoralDTO.fromEntity(proceso));
		contexto.setMesa(MesaDTO.fromEntity(mesa));
		contexto.setRecinto(RecintoDTO.fromEntity(mesa.getRecinto()));
		StringBuilder fuente = contextoBase(contexto);
		for (MiembroJRVDTO m : miembros) {
			var persona = m.getIglesiaPersona() != null ? m.getIglesiaPersona().getPersona() : null;
			fuente.append('|').append(m.getId()).append(':').append(m.getCargoNombre()).append(':')
					.append(persona != null ? persona.getDocumento() + ':' + persona.getApellidos() + ':' + persona.getNombres()
							: "");
		}
		String huella = hash(fuente.toString());
		TipoDocumento tipo = obtenerTipo(TIPO_CREDENCIALES_JRV);
		documentoFacade.bloquearMesaParaVersion(mesaId);
		Documentos vigente = buscarDocumentoVigente(mesaId, procesoId, tipo.getId(), huella);
		if (!regenerar && vigente != null) {
			return toDocumentoDisponible(vigente);
		}
		int version = documentoFacade.siguienteVersionMesaProcesoTipo(mesaId, procesoId, tipo.getId());
		List<ec.com.antenasur.dto.CredencialJrvDTO> credenciales = new ArrayList<>();
		java.util.Set<String> personas = new java.util.HashSet<>();
		for (MiembroJRVDTO m : miembros) {
			var persona = m.getIglesiaPersona() != null ? m.getIglesiaPersona().getPersona() : null;
			if (persona == null || !personas.add(String.valueOf(persona.getDocumento()))) {
				throw new NegocioException(mensaje("reportesMesa.credenciales.duplicados"));
			}
			credenciales.add(new ec.com.antenasur.dto.CredencialJrvDTO(persona.getApellidos(), persona.getNombres(),
					persona.getDocumento(), m.getCargoNombre(),
					folioCredencial(procesoId, mesaId, m.getCargoNombre(), version)));
		}
		String codigo = "CREDENCIALES-JRV-" + procesoId + "-M" + mesaId + "-"
				+ LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + "-" + sufijo();
		byte[] contenido;
		try {
			contenido = ReportePFD.generarCredencialesJrv(contexto, credenciales);
		} catch (Exception e) {
			throw new NegocioException(mensaje("reportesMesa.credenciales.error"));
		}
		return almacenar(contexto, tipo, codigo, ".pdf", "application/pdf", contenido, "credenciales-jrv", huella,
				regenerar, version, null, nombreCredenciales(contexto, version));
	}

	/**
	 * Folio de la credencial, impreso y codificado en el Code 128: proceso, mesa, dignidad y versión
	 * del documento, p. ej. {@code CJ-PE05-M012-PRE-V01}. Es único (una dignidad por mesa y proceso) y
	 * no contiene datos personales. La mesa identifica de forma única su recinto.
	 */
	static String folioCredencial(Integer procesoId, Integer mesaId, String cargo, int version) {
		String dignidad = MiembroJRVService.normalizarCargo(cargo);
		String abreviatura = dignidad.length() >= 3 ? dignidad.substring(0, 3) : dignidad;
		return String.format(java.util.Locale.ROOT, "CJ-PE%02d-M%03d-%s-V%02d", procesoId, mesaId, abreviatura, version);
	}

	private static int ordenDignidad(String cargo) {
		int indice = MiembroJRVService.DIGNIDADES_OBLIGATORIAS.indexOf(MiembroJRVService.normalizarCargo(cargo));
		return indice < 0 ? Integer.MAX_VALUE : indice;
	}

	/** Nombre de descarga: Credenciales_JRV_Mesa_<mesa>_V<n>. */
	static String nombreCredenciales(ReporteMesaDTO reporte, int version) {
		return nombrePadron(reporte, version).replaceFirst("^Padron_Mesa_", "Credenciales_JRV_Mesa_");
	}

	private List<EscrutinioDTO> listarResultadosCompletos(Integer mesaId, Integer procesoId, MesaDTO mesa) {
		List<EscrutinioDTO> existentes = escrutinioService.listarDTOsPorMesaYProceso(mesaId, procesoId);
		Map<Integer, EscrutinioDTO> porCategoria = new HashMap<>();
		for (EscrutinioDTO item : existentes) {
			porCategoria.put(item.getCategoriaId(), item);
		}
		List<EscrutinioDTO> resultado = new ArrayList<>();
		for (CategoriaVotoDTO categoria : categoriaVotoService.listarDTOsOrdenados(procesoId)) {
			EscrutinioDTO item = porCategoria.get(categoria.getId());
			if (item == null) {
				item = new EscrutinioDTO();
				item.setMesa(mesa);
				item.setProcesoId(procesoId);
				item.setCategoriaId(categoria.getId());
				item.setCategoriaNombre(categoria.getNombre());
				item.setCategoriaTipo(categoria.getTipo());
				item.setTotalVotos(0);
			}
			resultado.add(item);
			porCategoria.remove(categoria.getId());
		}
		// Conserva categorías legacy que ya forman parte de un escrutinio histórico.
		for (EscrutinioDTO item : existentes) {
			if (porCategoria.containsKey(item.getCategoriaId())) {
				resultado.add(item);
			}
		}
		return resultado;
	}

	private List<DocumentoDTO> documentosDisponibles(Integer mesaId, Integer procesoId) {
		List<DocumentoDTO> documentos = documentoService.listarDTOsPorMesaProceso(mesaId, procesoId);
		for (DocumentoDTO documento : documentos) {
			documento.setDisponible(RepositorioDocumentos.estaDisponible(documento.getPath()));
		}
		return documentos;
	}

	/**
	 * Padrón de la mesa en PDF (A4 horizontal) con los mismos datos, orden y encabezado que tenía
	 * el Excel; la última columna ESTADO se sustituye por FIRMA, siempre en blanco.
	 */
	private byte[] generarPdfPadron(ReporteMesaDTO reporte, String codigo, LocalDateTime ahora) {
		try {
			String[] columnas = { mensaje("reportesMesa.padron.numero"), mensaje("reportesMesa.padron.cedula"),
					mensaje("reportesMesa.padron.nombres"), mensaje("reportesMesa.padron.iglesia.comunidad"),
					mensaje("reportesMesa.padron.firma") };
			List<String[]> filas = new ArrayList<>(reporte.getPadron().size());
			for (int i = 0; i < reporte.getPadron().size(); i++) {
				String[] fila = new String[PadronMesaPdf.COLUMNAS_DATOS];
				completarFilaPadron(fila, reporte.getPadron().get(i), i + 1);
				filas.add(fila);
			}
			String[] fechaHora = PadronMesaPdf.fechaHora(ahora);
			PadronMesaPdf.Textos textos = new PadronMesaPdf.Textos(mensaje("reportesMesa.padron.titulo"), columnas,
					ReporteXLSX.datosElectorales(reporte.getProceso().getNombre(),
							reporte.getRecinto().getProvinciaNombre(), reporte.getRecinto().getCantonNombre(),
							reporte.getRecinto().getUbicacionNombre(), reporte.getRecinto().getNombre(),
							reporte.getMesa().getNombre()),
					Constantes.getMensaje("reportesMesa.padron.pdf.contexto", texto(reporte.getRecinto().getNombre()),
							texto(reporte.getMesa().getNombre())),
					Constantes.getMensaje("reportesMesa.padron.pdf.pie", usuarioActual(), fechaHora[0], fechaHora[1]));
			return PadronMesaPdf.generar(filas, textos, codigo, ahora);
		} catch (Exception e) {
			LOG.error("ERROR AL GENERAR EL PDF DEL PADRON DE LA MESA {}", reporte.getMesa().getId(), e);
			throw new NegocioException(mensaje("reportesMesa.error.generar.padron"));
		}
	}

	/** Columnas del padrón (Nro., identificación, nombres, iglesia, comunidad), sin el estado de sufragio. */
	private void completarFilaPadron(String[] fila, PadronDTO padron, int numero) {
		fila[0] = String.valueOf(numero);
		if (padron.getIglesiaPersona() != null) {
			if (padron.getIglesiaPersona().getPersona() != null) {
				fila[1] = texto(padron.getIglesiaPersona().getPersona().getDocumento());
				fila[2] = (texto(padron.getIglesiaPersona().getPersona().getNombres()) + " "
						+ texto(padron.getIglesiaPersona().getPersona().getApellidos())).trim();
			}
			if (padron.getIglesiaPersona().getIglesia() != null) {
				fila[3] = texto(padron.getIglesiaPersona().getIglesia().getNombre());
				fila[4] = texto(padron.getIglesiaPersona().getIglesia().getComunidad());
			}
		}
		for (int i = 0; i < fila.length; i++) {
			if (fila[i] == null) {
				fila[i] = "";
			}
		}
	}

	private DocumentoDTO almacenar(ReporteMesaDTO reporte, TipoDocumento tipo, String codigo, String extension,
			String mime, byte[] contenido, String subdirectorio, String contexto) {
		return almacenar(reporte, tipo, codigo, extension, mime, contenido, subdirectorio, contexto, false);
	}

	private DocumentoDTO almacenar(ReporteMesaDTO reporte, TipoDocumento tipo, String codigo, String extension,
			String mime, byte[] contenido, String subdirectorio, String contexto, boolean nuevaVersion) {
		return almacenar(reporte, tipo, codigo, extension, mime, contenido, subdirectorio, contexto, nuevaVersion, null,
				null);
	}

	private DocumentoDTO almacenar(ReporteMesaDTO reporte, TipoDocumento tipo, String codigo, String extension,
			String mime, byte[] contenido, String subdirectorio, String contexto, boolean nuevaVersion, Integer version,
			String folio) {
		return almacenar(reporte, tipo, codigo, extension, mime, contenido, subdirectorio, contexto, nuevaVersion,
				version, folio, codigo);
	}

	/** {@code nombre}: nombre de descarga; el archivo en disco conserva el código único. */
	private DocumentoDTO almacenar(ReporteMesaDTO reporte, TipoDocumento tipo, String codigo, String extension,
			String mime, byte[] contenido, String subdirectorio, String contexto, boolean nuevaVersion, Integer version,
			String folio, String nombre) {
		Path archivo = null;
		try {
			archivo = RepositorioDocumentos.escribirAtomico(subdirectorio, codigo + extension, contenido);
			final Path creado = archivo;
			transacciones.registerInterposedSynchronization(new Synchronization() {
				@Override
				public void beforeCompletion() {
				}

				@Override
				public void afterCompletion(int estado) {
					if (estado == Status.STATUS_ROLLEDBACK) {
						RepositorioDocumentos.eliminarSilencioso(creado);
					}
				}
			});
			Documentos documento = new Documentos(nombre, RepositorioDocumentos.rutaRelativaParaPersistir(archivo),
					tipo, reporte.getMesa().getId(), extension, mime, codigo);
			documento.setProceso(procesoFacade.find(reporte.getProceso().getId()));
			documento.setRecinto(mesaFacade.buscarDetallePorId(reporte.getMesa().getId()).getRecinto());
			documento.setMesa(mesaFacade.find(reporte.getMesa().getId()));
			documento.setContextoHash(contexto);
			documento.setHashSha256(RepositorioDocumentos.sha256(contenido));
			documento.setVersion(version);
			documento.setFolio(folio);
			Documentos persistido = documentoService.registrarVersionMesa(documento, reporte.getMesa().getId(),
					reporte.getProceso().getId(), reporte.getRecinto().getId());
			if (persistido == null || persistido.getId() == null) {
				throw new IOException("No se registro la metadata del documento.");
			}
			return toDocumentoDisponible(persistido);
		} catch (Exception e) {
			sessionContext.setRollbackOnly();
			RepositorioDocumentos.eliminarSilencioso(archivo);
			throw new NegocioException(mensaje("reportesMesa.error.almacenar"));
		}
	}

	private Documentos buscarDocumentoVigente(Integer mesaId, Integer procesoId, Integer tipoId, String contexto) {
		Documentos existente = documentoService.buscarActivoPorMesaProcesoTipo(mesaId, procesoId, tipoId);
		if (existente != null && !contexto.equals(existente.getContextoHash()))
			return null;
		if (existente == null) {
			return null;
		}
		documentoService.validarContextoMesa(existente, mesaId, procesoId, existente.getMesa().getRecinto().getId());
		if (RepositorioDocumentos.estaDisponible(existente.getPath())) {
			return existente;
		}
		return null;
	}

	private DocumentoDTO toDocumentoDisponible(Documentos documento) {
		DocumentoDTO dto = DocumentoDTO.fromEntity(documento);
		dto.setDisponible(RepositorioDocumentos.estaDisponible(documento.getPath()));
		return dto;
	}

	private MiembroJRVDTO obtenerDesignacionPresidente(Integer personaId, Integer procesoId) {
		return miembroJrvService.obtenerDesignacionPresidentePorPersonaProceso(personaId, procesoId);
	}

	private void validarAcceso(Integer mesaId, Integer procesoId, Integer personaId, boolean presidenteRestringido) {
		accesoDocumental.validar(mesaId, procesoId);
	}

	private void validarSeleccion(ProcesoElectoral proceso, Integer recintoId, Mesa mesa) {
		if (proceso == null || recintoId == null || mesa == null || mesa.getRecinto() == null
				|| !Boolean.TRUE.equals(proceso.getEstado()) || !Boolean.TRUE.equals(mesa.getEstado())
				|| !Boolean.TRUE.equals(mesa.getRecinto().getEstado())
				|| !recintoId.equals(mesa.getRecinto().getId())) {
			throw new NegocioException(mensaje("reportesMesa.error.seleccion"));
		}
		ProcesoElectoral activo = procesoService.getActivo();
		if (activo == null || !activo.getId().equals(proceso.getId())) {
			throw new NegocioException(mensaje("reportesMesa.error.proceso.activo"));
		}
	}

	private TipoDocumento obtenerTipo(String nombre) {
		TipoDocumento tipo = tipoDocumentoFacade.buscarActivoPorNombre(nombre);
		if (tipo == null) {
			throw new NegocioException(mensaje("reportesMesa.error.tipo.documento"));
		}
		return tipo;
	}

	private String hashContextoActa(ReporteMesaDTO reporte) {
		StringBuilder fuente = contextoBase(reporte);
		fuente.append("|ACTA-PARCIAL-FORMULARIO-V1");
		fuente.append('|').append(reporte.getFechaSufragio());
		for (MiembroJRVDTO miembro : reporte.getMiembrosJrv()) {
			fuente.append("|J:").append(miembro.getId()).append(':').append(miembro.getCargoId());
			fuente.append(':').append(miembro.getCargoNombre());
			if (miembro.getIglesiaPersona() != null && miembro.getIglesiaPersona().getPersona() != null) {
				fuente.append(':').append(miembro.getIglesiaPersona().getPersona().getNombres()).append(':')
						.append(miembro.getIglesiaPersona().getPersona().getApellidos());
			}
		}
		for (EscrutinioDTO item : reporte.getEscrutinios())
			fuente.append("|C:").append(item.getCategoriaId()).append(':').append(item.getCategoriaNombre()).append(':')
					.append(item.getCategoriaTipo());
		return hash(fuente.toString());
	}

	private String hashContextoPadron(ReporteMesaDTO reporte) {
		StringBuilder fuente = contextoBase(reporte);
		// Formato PDF con FIRMA: un Excel anterior nunca se reutiliza como vigente, y el estado de
		// sufragio no forma parte del documento, así que no lo marca como desactualizado.
		fuente.append("|PDF-FIRMA");
		for (PadronDTO padron : reporte.getPadron()) {
			fuente.append("|P:").append(padron.getId());
			fuente.append(':').append(padron.getIglesiaPersona());
		}
		return hash(fuente.toString());
	}

	private StringBuilder contextoBase(ReporteMesaDTO reporte) {
		return new StringBuilder().append(reporte.getProceso().getId()).append('|').append(reporte.getRecinto().getId())
				.append('|').append(reporte.getMesa().getId()).append('|').append(reporte.getProceso().getNombre())
				.append('|').append(reporte.getMesa().getNombre()).append('|').append(reporte.getRecinto().getNombre())
				.append('|').append(reporte.getRecinto().getProvinciaNombre()).append('|')
				.append(reporte.getRecinto().getCantonNombre()).append('|')
				.append(reporte.getRecinto().getUbicacionNombre());
	}

	private String hash(String fuente) {
		try {
			return RepositorioDocumentos.sha256(fuente.getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new NegocioException(mensaje("reportesMesa.error.almacenar"));
		}
	}

	private String usuarioActual() {
		try {
			String usuario = sessionContext.getCallerPrincipal().getName();
			return usuario != null && !usuario.isBlank() ? usuario : "<desconocido>";
		} catch (Exception e) {
			return "<desconocido>";
		}
	}

	private String sufijo() {
		return UUID.randomUUID().toString().substring(0, 8);
	}

	private String mensaje(String clave) {
		return Constantes.getMensaje(clave);
	}

	private String texto(String valor) {
		return valor != null ? valor : "";
	}
}
