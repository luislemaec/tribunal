package ec.com.antenasur.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;

import ec.com.antenasur.enums.OperacionCronograma;
import ec.com.antenasur.dto.FiltroMiembrosDTO;
import ec.com.antenasur.dto.IglesiaPersonaDTO;
import ec.com.antenasur.dto.ResumenMiembrosIglesiaDTO;
import ec.com.antenasur.exception.IglesiaPersonaException;
import ec.com.antenasur.facade.IglesiaFacade;
import ec.com.antenasur.facade.IglesiaPersonaFacade;
import ec.com.antenasur.facade.PersonaFacade;
import ec.com.antenasur.facade.UsuarioFacade;
import ec.com.antenasur.service.tec.CronogramaService;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.Iglesia;
import ec.com.antenasur.model.IglesiaPersona;
import ec.com.antenasur.model.Persona;
import ec.com.antenasur.model.Usuario;
import ec.com.antenasur.util.Constantes;

@Stateless
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin" })
@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin" })
public class IglesiaPersonaService extends AbstractService<IglesiaPersona, Integer, IglesiaPersonaFacade> {

	private static final String ROL_TRIBUNAL = "SITEC-" + Constantes.getRolTribunal();
	private static final String ROL_ADMINISTRADOR = "SITEC-" + Constantes.getRolAdministrador();
	private static final String ROL_IGLESIA_ADMIN = "SITEC-" + Constantes.getRolIglesiaAdmin();
	private static final int LIMITE_BUSQUEDA_PERSONAS = 100;

	@Inject
	private IglesiaPersonaFacade iglesiaPersonaFacade;

	@Inject
	private PersonaFacade personaFacade;

	@Inject
	private IglesiaFacade iglesiaFacade;

	@Inject
	private UsuarioFacade usuarioFacade;

	@Inject
	private CronogramaService cronogramaService;

	@Resource
	private SessionContext sessionContext;

	@Override
	protected IglesiaPersonaFacade getFacade() {
		return iglesiaPersonaFacade;
	}

	public List<IglesiaPersona> getPersonasIglesiasPorParroquia(Geograp parroquia) {
		return iglesiaPersonaFacade.getPersonasIglesiasPorParroquia(parroquia);
	}

	public List<IglesiaPersona> getPersonasIglesiasPorIglesia(int iglesiaId) {
		return iglesiaPersonaFacade.getPersonasIglesiasPorIglesia(iglesiaId);
	}

	public Map<Integer, Integer> contarPersonasHabilitadasPadronPorIglesias(List<Integer> iglesiaIds) {
		return iglesiaPersonaFacade.contarPersonasHabilitadasPadronPorIglesias(iglesiaIds);
	}

	public List<IglesiaPersona> getIglesiasPersonasPorParroquias(List<Geograp> parroquias) {
		return iglesiaPersonaFacade.getIglesiasPersonasPorParroquias(parroquias);
	}

	public IglesiaPersona buscarPorCedulaPersona(String cedula) {
		return iglesiaPersonaFacade.buscarPorCedulaPersona(cedula);
	}

	/**
	 * Devuelve la {@link Iglesia} a la que pertenece la persona indicada (vínculo
	 * activo más reciente), o {@code null} si la persona no está en ninguna
	 * iglesia.
	 */
	public Iglesia obtenerIglesiaDePersona(Integer personaId) {
		IglesiaPersona ip = iglesiaPersonaFacade.getVigentePorPersonaId(personaId);
		return (ip != null) ? ip.getIglesia() : null;
	}

	/**
	 * Variante por DOCUMENTO de persona: robusta contra duplicados en
	 * {@code tb_persona}. Cuando dos filas tienen el mismo documento pero distintos
	 * ids, {@link #obtenerIglesiaDePersona(Integer)} puede fallar (porque depende
	 * del id) — esta versión joinea por documento y evita el falso "sin iglesia
	 * asignada".
	 */
	public Iglesia obtenerIglesiaDePersonaPorDocumento(String documento) {
		IglesiaPersona ip = iglesiaPersonaFacade.getVigentePorDocumentoPersona(documento);
		return (ip != null) ? ip.getIglesia() : null;
	}

	/**
	 * Persiste el binding iglesia-persona junto con la persona contenida. Si la
	 * persona ya existe (id != null) hace edit; si no, hace create. Lo mismo aplica
	 * al propio {@link IglesiaPersona}. Operación atómica por transacción EJB.
	 *
	 * @return el IglesiaPersona persistido (con su Persona ligada y sus IDs
	 *         actualizados), o null si la entrada es inválida
	 */
	public IglesiaPersona guardarConPersona(IglesiaPersona iglesiaPersona) {
		if (iglesiaPersona == null || iglesiaPersona.getPersona() == null || iglesiaPersona.getIglesia() == null) {
			return null;
		}
		IglesiaPersona vinculoActual = iglesiaPersona.getId() != null
				? iglesiaPersonaFacade.find(iglesiaPersona.getId())
				: null;
		validarAlcanceIglesiaAdmin(iglesiaPersona.getIglesia(), vinculoActual);
		validarIglesiasFueraDelPadron(iglesiaPersona.getIglesia(),
				vinculoActual != null ? vinculoActual.getIglesia() : null);
		Persona persona = iglesiaPersona.getPersona();
		String documento = normalizarDocumento(persona.getDocumento());
		validarDocumentoDisponibleParaPersona(documento, persona.getId());
		List<IglesiaPersona> activas = iglesiaPersonaFacade.listarActivasPorDocumento(documento, true);
		validarAsignacionNormal(activas, iglesiaPersona.getId(), iglesiaPersona.getIglesia().getId());
		Persona personaPersistida = (persona.getId() != null) ? personaFacade.edit(persona)
				: personaFacade.create(persona);
		iglesiaPersona.setPersona(personaPersistida);
		return (iglesiaPersona.getId() != null) ? iglesiaPersonaFacade.edit(iglesiaPersona)
				: iglesiaPersonaFacade.create(iglesiaPersona);
	}

	// ----- API basada en DTO -----

	public IglesiaPersonaDTO obtenerDTOPorId(Integer id) {
		if (id == null) {
			return null;
		}
		return IglesiaPersonaDTO.fromEntity(iglesiaPersonaFacade.find(id));
	}

	public List<IglesiaPersonaDTO> listarDTOs() {
		return mapearLista(iglesiaPersonaFacade.findAll());
	}

	public List<IglesiaPersonaDTO> listarDTOsPorParroquias(List<Geograp> parroquias) {
		return mapearLista(iglesiaPersonaFacade.getIglesiasPersonasPorParroquias(parroquias));
	}

	/** Total de miembros del filtro para la tabla paginada de Personas. */
	public long contarMiembros(FiltroMiembrosDTO filtro) {
		return iglesiaPersonaFacade.contarMiembros(aplicarAlcanceCaller(filtro));
	}

	/**
	 * Una página de miembros. Las inconsistencias se calculan solo para las filas de la
	 * página (pocas cédulas por consulta).
	 */
	public List<IglesiaPersonaDTO> listarMiembros(FiltroMiembrosDTO filtro, int primero, int maximo,
			String campoOrden, boolean descendente) {
		return mapearLista(iglesiaPersonaFacade.listarMiembros(aplicarAlcanceCaller(filtro), primero,
				Math.max(maximo, 1), campoOrden, descendente));
	}

	/**
	 * Todos los miembros del filtro (exportación). Las inconsistencias se calculan con el
	 * filtro como subconsulta, sin enviar una cédula por parámetro.
	 */
	public List<IglesiaPersonaDTO> listarMiembrosCompleto(FiltroMiembrosDTO filtro, String campoOrden,
			boolean descendente) {
		FiltroMiembrosDTO alcance = aplicarAlcanceCaller(filtro);
		return mapearLista(iglesiaPersonaFacade.listarMiembros(alcance, 0, 0, campoOrden, descendente),
				iglesiaPersonaFacade.contarIglesiasActivasPorFiltro(alcance),
				iglesiaPersonaFacade.contarPersonasActivasPorFiltro(alcance));
	}

	/**
	 * IglesiaAdmin solo consulta su iglesia, tomada del principal Elytron y no del
	 * navegador; Administrador y Tribunal conservan el filtro recibido.
	 */
	private FiltroMiembrosDTO aplicarAlcanceCaller(FiltroMiembrosDTO filtro) {
		if (filtro == null) {
			return null;
		}
		Integer iglesiaAlcance = resolverIglesiaAlcanceBusqueda();
		if (iglesiaAlcance != null) {
			filtro.setIglesiaId(iglesiaAlcance);
			filtro.setProvinciaId(null);
			filtro.setCantonId(null);
			filtro.setParroquiaId(null);
		}
		return filtro;
	}

	public List<IglesiaPersonaDTO> listarDTOsPorIglesia(int iglesiaId) {
		return mapearLista(iglesiaPersonaFacade.getPersonasIglesiasPorIglesia(iglesiaId));
	}

	/**
	 * Cambia solo la habilitación del miembro para participar en las elecciones (App
	 * móvil). Aplica las mismas reglas que {@link #guardarDesdeDTO}: el cronograma debe
	 * permitir la edición del padrón, un IglesiaAdmin solo actúa sobre su iglesia y el
	 * cambio marca al miembro como revisado. No modifica los datos de la persona.
	 */
	public IglesiaPersonaDTO cambiarHabilitacion(Integer iglesiaPersonaId, boolean habilitado) {
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		IglesiaPersona ip = iglesiaPersonaId != null ? iglesiaPersonaFacade.find(iglesiaPersonaId) : null;
		if (ip == null || !Boolean.TRUE.equals(ip.getEstado())) {
			throw new IglesiaPersonaException("form.personas.error.miembro.noDisponible");
		}
		validarAlcanceIglesiaAdmin(ip.getIglesia(), ip);
		validarIglesiasFueraDelPadron(ip.getIglesia());
		ip.setHabilitadoPadron(habilitado);
		ip.setFechaActualiza(new Date());
		return IglesiaPersonaDTO.fromEntity(iglesiaPersonaFacade.edit(ip));
	}

	/**
	 * Vínculo activo para editar los datos de la persona desde la App. Aplica el mismo
	 * alcance que {@link #cambiarHabilitacion}: el IglesiaAdmin solo accede a miembros de
	 * su iglesia, aunque conozca el id de otro vínculo.
	 */
	public IglesiaPersonaDTO obtenerMiembroParaEdicion(Integer iglesiaPersonaId) {
		IglesiaPersona ip = iglesiaPersonaId != null ? iglesiaPersonaFacade.find(iglesiaPersonaId) : null;
		if (ip == null || !Boolean.TRUE.equals(ip.getEstado()) || ip.getPersona() == null) {
			throw new IglesiaPersonaException("form.personas.error.miembro.noDisponible");
		}
		validarAlcanceIglesiaAdmin(ip.getIglesia(), ip);
		return IglesiaPersonaDTO.fromEntity(ip);
	}

	/**
	 * Resumen eficiente para el dashboard de la iglesia. Mantiene el acceso a datos
	 * en el facade y evita cargar entidades solo para contar indicadores.
	 */
	public ResumenMiembrosIglesiaDTO obtenerResumenMiembrosActivosPorIglesia(Integer iglesiaId) {
		return iglesiaPersonaFacade.obtenerResumenMiembrosActivosPorIglesia(iglesiaId);
	}

	public List<IglesiaPersonaDTO> listarDTOsActivosPorDocumento(String documento) {
		return mapearLista(iglesiaPersonaFacade.listarActivasPorDocumento(documento));
	}

	/**
	 * Consulta de personas por cédula o nombres para la pantalla de Personas.
	 * Administrador y Tribunal consultan el alcance global; IglesiaAdmin queda
	 * limitado a la iglesia asociada al principal de Elytron.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin" })
	public List<IglesiaPersonaDTO> buscarPersonasParaConsulta(String criterio) {
		if (criterio == null || criterio.isBlank()) {
			return new ArrayList<>();
		}
		Integer iglesiaAlcance = resolverIglesiaAlcanceBusqueda();
		List<IglesiaPersona> relaciones = iglesiaPersonaFacade.buscarActivasPorCriterio(criterio, iglesiaAlcance,
				LIMITE_BUSQUEDA_PERSONAS);
		return mapearLista(relaciones);
	}

	/**
	 * Reporte controlado de personas con mas de una iglesia activa. La consulta es
	 * agregada por documento y las relaciones se hidratan en bloque.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
	public List<IglesiaPersonaDTO> listarInconsistenciasIglesias() {
		if (!esCallerAdministradorOTribunal()) {
			throw new IglesiaPersonaException("form.personas.inconsistencias.error.permiso");
		}
		List<String> documentos = iglesiaPersonaFacade.listarDocumentosConMultiplesIglesiasActivas();
		if (documentos.isEmpty()) {
			return new ArrayList<>();
		}
		List<IglesiaPersona> relaciones = iglesiaPersonaFacade.listarRelacionesPorDocumentos(documentos);
		Map<String, Integer> cantidades = iglesiaPersonaFacade.contarIglesiasActivasPorDocumentos(documentos);
		Map<String, String> nombresActivos = construirNombresIglesiasActivas(relaciones);
		List<IglesiaPersonaDTO> resultado = mapearLista(relaciones, cantidades);
		for (IglesiaPersonaDTO dto : resultado) {
			String documento = documentoDe(dto);
			dto.setIglesiasActivas(nombresActivos.getOrDefault(documento, ""));
		}
		return resultado;
	}

	public IglesiaPersonaDTO buscarDTOPorCedula(String cedula) {
		if (cedula == null || cedula.isEmpty()) {
			return null;
		}
		return IglesiaPersonaDTO.fromEntity(iglesiaPersonaFacade.buscarPorCedulaPersona(cedula));
	}

	/**
	 * Persiste el binding iglesia-persona a partir del DTO compuesto. Resuelve la
	 * {@link Iglesia} y {@link Persona} contra BD usando los ids del DTO; si la
	 * persona no tiene id, la crea con los datos del DTO. Operación atómica por
	 * transacción EJB.
	 */
	public IglesiaPersonaDTO guardarDesdeDTO(IglesiaPersonaDTO dto) {
		if (dto == null || dto.getIglesia() == null || dto.getPersona() == null) {
			return null;
		}
		// Validación dura por cronograma electoral: rechazamos saves si la
		// fase vigente no permite edición del padrón. UI también lo bloquea
		// pero esta capa protege contra requests fuera de flujo.
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		Iglesia iglesia = (dto.getIglesia().getId() != null) ? iglesiaFacade.find(dto.getIglesia().getId()) : null;
		if (iglesia == null) {
			return null;
		}

		String documento = normalizarDocumento(dto.getPersona().getDocumento());
		IglesiaPersona ip = dto.getId() != null ? iglesiaPersonaFacade.find(dto.getId()) : null;
		if (dto.getId() != null && ip == null) {
			return null;
		}
		validarAlcanceIglesiaAdmin(iglesia, ip);
		// Destino y, si el miembro cambia de iglesia, también el origen.
		validarIglesiasFueraDelPadron(iglesia, ip != null ? ip.getIglesia() : null);
		Persona persona = resolverPersona(dto, ip, documento);
		if (persona == null) {
			return null;
		}
		validarMiembro(iglesia, dto.getId(), persona.getId(), documento,
				dto.getPersona().getNombres(), dto.getPersona().getSexo());
		actualizarPersona(persona, dto, documento);
		persona = persona.getId() != null ? personaFacade.edit(persona) : personaFacade.create(persona);

		if (ip != null) {
			ip.setIglesia(iglesia);
			ip.setPersona(persona);
			ip.setDesde(dto.getDesde());
			ip.setHasta(dto.getHasta());
			// Conserva el valor existente si el DTO llega con null (retrocompatibilidad)
			ip.setHabilitadoPadron(dto.getHabilitadoPadron() != null ? dto.getHabilitadoPadron()
					: (ip.getHabilitadoPadron() != null ? ip.getHabilitadoPadron() : Boolean.TRUE));
			// La revisión del miembro pertenece al vínculo iglesia-persona.
			// Si se editan solo datos de Persona, Hibernate no siempre marca
			// este vínculo como modificado; por eso se persiste explícitamente.
			ip.setFechaActualiza(new Date());
			ip = iglesiaPersonaFacade.edit(ip);
		} else {
			IglesiaPersona nueva = new IglesiaPersona(iglesia, persona);
			nueva.setDesde(dto.getDesde());
			nueva.setHasta(dto.getHasta());
			// Por defecto habilitado: el admin puede desmarcarlo explícitamente
			nueva.setHabilitadoPadron(dto.getHabilitadoPadron() != null ? dto.getHabilitadoPadron() : Boolean.TRUE);
			ip = iglesiaPersonaFacade.create(nueva);
			// Marca como revisada desde su creación cuando el alta ocurre
			// desde esta pantalla administrativa.
			if (ip != null && ip.getFechaCrea() != null) {
				ip.setFechaActualiza(new Date());
				ip = iglesiaPersonaFacade.edit(ip);
			}
		}
		return IglesiaPersonaDTO.fromEntity(ip);
	}

	/**
	 * Conserva una sola relacion activa para el documento indicado. El rol se
	 * comprueba en el contexto Elytron del EJB y todas las bajas quedan dentro de
	 * la misma transaccion y registradas por Envers.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
	public IglesiaPersonaDTO regularizarDesdeDTO(IglesiaPersonaDTO dto, Integer vinculoDefinitivoId) {
		if (!esCallerAdministradorOTribunal()) {
			throw new IglesiaPersonaException("form.personas.regularizacion.error.permiso");
		}
		if (dto == null || dto.getPersona() == null) {
			return null;
		}
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		if (vinculoDefinitivoId == null) {
			throw new IglesiaPersonaException("form.personas.regularizacion.error.seleccion");
		}

		String documentoSolicitado = normalizarDocumento(dto.getPersona().getDocumento());
		IglesiaPersona seleccionada = iglesiaPersonaFacade.find(vinculoDefinitivoId);
		if (seleccionada == null || seleccionada.getPersona() == null) {
			throw new IglesiaPersonaException("form.personas.regularizacion.error.seleccion.invalida");
		}
		String documentoActual = normalizarDocumento(seleccionada.getPersona().getDocumento());
		// El identificador elegido debe pertenecer a la misma persona que se
		// mostró en el diálogo; evita regularizar un vínculo ajeno mediante un
		// parámetro JSF manipulado.
		if (!documentoActual.equals(documentoSolicitado)) {
			throw new IglesiaPersonaException("form.personas.regularizacion.error.seleccion.invalida");
		}
		List<IglesiaPersona> activas = iglesiaPersonaFacade.listarActivasPorDocumento(documentoActual, true);
		if (contarIglesiasDistintas(activas) < 2) {
			throw new IglesiaPersonaException("form.personas.regularizacion.error.no.requerida");
		}

		IglesiaPersona definitiva = null;
		for (IglesiaPersona activa : activas) {
			if (vinculoDefinitivoId.equals(activa.getId())) {
				definitiva = activa;
				break;
			}
		}
		if (definitiva == null) {
			throw new IglesiaPersonaException("form.personas.regularizacion.error.seleccion.invalida");
		}
		// La regularización da de baja vínculos y conserva uno: ninguna de las iglesias
		// involucradas puede estar en el padrón.
		validarIglesiasFueraDelPadron(activas.stream().map(IglesiaPersona::getIglesia).toArray(Iglesia[]::new));

		Date ahora = new Date();
		Map<Integer, Persona> personasDescartadas = new LinkedHashMap<>();
		Integer personaDefinitivaId = definitiva.getPersona() != null ? definitiva.getPersona().getId() : null;
		for (IglesiaPersona activa : activas) {
			if (!activa.getId().equals(definitiva.getId())) {
				activa.setEstado(Boolean.FALSE);
				activa.setHasta(new java.sql.Timestamp(ahora.getTime()));
				activa.setHabilitadoPadron(Boolean.FALSE);
				iglesiaPersonaFacade.edit(activa);
				if (activa.getPersona() != null && activa.getPersona().getId() != null
						&& !activa.getPersona().getId().equals(personaDefinitivaId)) {
					personasDescartadas.put(activa.getPersona().getId(), activa.getPersona());
				}
			}
		}
		// El trigger de unicidad debe observar primero las bajas. Mantiene la
		// auditoria Envers porque no se sustituye por un UPDATE masivo.
		iglesiaPersonaFacade.flushCambios();

		// Una persona duplicada sin vínculos activos deja de participar en
		// validaciones de cédula, pero se conserva con baja lógica y auditoría.
		Set<Integer> personasConRelacionActiva = iglesiaPersonaFacade
				.listarPersonasConRelacionesActivas(personasDescartadas.keySet());
		for (Map.Entry<Integer, Persona> descartada : personasDescartadas.entrySet()) {
			if (!personasConRelacionActiva.contains(descartada.getKey())) {
				descartada.getValue().setEstado(Boolean.FALSE);
				personaFacade.edit(descartada.getValue());
			}
		}

		Persona personaDefinitiva = definitiva.getPersona();
		actualizarPersona(personaDefinitiva, dto, documentoSolicitado);
		personaFacade.edit(personaDefinitiva);
		definitiva.setHasta(null);
		definitiva.setHabilitadoPadron(
				dto.getHabilitadoPadron() != null ? dto.getHabilitadoPadron() : definitiva.getHabilitadoPadron());
		definitiva.setFechaActualiza(ahora);
		return IglesiaPersonaDTO.fromEntity(iglesiaPersonaFacade.edit(definitiva));
	}

	/**
	 * Crea el vínculo {@link IglesiaPersona} entre la persona y la iglesia
	 * indicadas si aún no existe. Idempotente: si ya hay un vínculo activo, lo
	 * retorna sin tocar BD.
	 *
	 * @return par (vinculo, fueCreado) — {@code fueCreado=true} cuando se persistió
	 *         un nuevo vínculo, {@code false} cuando ya existía. Devuelve
	 *         {@code null} si los argumentos son inválidos o la iglesia/persona no
	 *         existen.
	 */
	public ResultadoVinculo crearVinculoSiNoExiste(Integer iglesiaId, Integer personaId) {
		if (iglesiaId == null || personaId == null) {
			return null;
		}
		Iglesia iglesia = iglesiaFacade.find(iglesiaId);
		Persona persona = personaFacade.find(personaId);
		if (iglesia == null || persona == null) {
			return null;
		}
		validarAlcanceIglesiaAdmin(iglesia, null);
		String documento = normalizarDocumento(persona.getDocumento());
		validarDocumentoDisponibleParaPersona(documento, persona.getId());
		// Criterio del trigger: una relación activa impide crear otra, aunque su
		// registro de persona esté inactivo.
		List<IglesiaPersona> activas = iglesiaPersonaFacade.listarRelacionesActivasPorDocumento(documento, true);
		if (contarIglesiasDistintas(activas) > 1) {
			throw new IglesiaPersonaException("form.personas.error.varias.iglesias");
		}
		if (!activas.isEmpty()) {
			IglesiaPersona existente = activas.get(0);
			if (existente.getIglesia() != null && iglesiaId.equals(existente.getIglesia().getId())) {
				return new ResultadoVinculo(existente, false);
			}
			throw conflictoOtraIglesia(existente);
		}
		validarIglesiasFueraDelPadron(iglesia);
		IglesiaPersona nuevo = new IglesiaPersona(iglesia, persona);
		nuevo.setDesde(new java.sql.Timestamp(System.currentTimeMillis()));
		IglesiaPersona creado = iglesiaPersonaFacade.create(nuevo);
		return new ResultadoVinculo(creado, true);
	}

	/**
	 * Habilitación masiva, una persona por transacción (la invoca
	 * {@link HabilitacionMasivaService} a través del proxy del EJB). Equivale a
	 * abrir el miembro y pulsar Guardar con el switch en Habilitado: aplica
	 * {@link #validarMiembro} con los datos guardados y, si son válidos, deja el
	 * vínculo revisado y habilitado para el padrón. Si una regla falla, la
	 * excepción revierte solo esta transacción y el miembro queda pendiente.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public void habilitarPendiente(Integer iglesiaPersonaId, Integer iglesiaId) {
		if (!esCallerAdministradorOTribunal()) {
			throw new IglesiaPersonaException("form.personas.masiva.error.permiso");
		}
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		IglesiaPersona ip = iglesiaPersonaId != null ? iglesiaPersonaFacade.find(iglesiaPersonaId) : null;
		if (ip == null || !Boolean.TRUE.equals(ip.getEstado()) || ip.getPersona() == null
				|| ip.getIglesia() == null || !ip.getIglesia().getId().equals(iglesiaId)) {
			throw new IglesiaPersonaException("form.personas.error.miembro.noDisponible");
		}
		validarIglesiasFueraDelPadron(ip.getIglesia());
		// Otro usuario pudo revisarlo mientras corría la operación: no se toca.
		if (esRevisionCompleta(ip)) {
			throw new IglesiaPersonaException("form.personas.masiva.error.ya.revisado");
		}
		Persona persona = ip.getPersona();
		String documento = normalizarDocumento(persona.getDocumento());
		validarMiembro(ip.getIglesia(), ip.getId(), persona.getId(), documento, persona.getNombres(),
				persona.getSexo());
		ip.setHabilitadoPadron(Boolean.TRUE);
		ip.setFechaActualiza(new Date());
		iglesiaPersonaFacade.edit(ip);
	}

	/**
	 * Reglas de negocio de un miembro, comunes a la habilitación individual (web y
	 * App, vía {@link #guardarDesdeDTO}) y a la masiva ({@link #habilitarPendiente}):
	 * cronograma, iglesia activa, datos de la persona ({@link ValidadorPersona}),
	 * cédula no usada por otra persona y pertenencia a una sola iglesia.
	 */
	private void validarMiembro(Iglesia iglesia, Integer vinculoActualId, Integer personaId, String documento,
			String nombres, String sexo) {
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		if (iglesia == null || !Boolean.TRUE.equals(iglesia.getEstado())) {
			throw new IglesiaPersonaException("form.personas.error.iglesia.inactiva");
		}
		ValidadorPersona.validarCedula(documento);
		ValidadorPersona.validarNombres(nombres);
		ValidadorPersona.validarSexo(sexo);
		validarDocumentoDisponibleParaPersona(documento, personaId);
		// Mismo criterio que el trigger fn_validar_iglesia_activa_persona: se valida
		// aquí para no depender de la violación 23505 como control del flujo.
		List<IglesiaPersona> activas = iglesiaPersonaFacade.listarRelacionesActivasPorDocumento(documento, true);
		validarAsignacionNormal(activas, vinculoActualId, iglesia.getId());
	}

	/**
	 * Reglas de pertenencia antes de persistir. {@code activas} debe traer las
	 * relaciones activas del documento con el criterio del trigger (ver
	 * IglesiaPersonaFacade#listarRelacionesActivasPorDocumento), de modo que
	 * cualquier caso que el trigger rechazaría se detecta aquí con un mensaje claro:
	 * <ul>
	 * <li>Alta con una relación activa en la misma iglesia: no se inserta otra; se
	 * mantiene la existente y se indica editarla.</li>
	 * <li>Relación activa ligada a un registro de persona inactivo: se informa y no
	 * se guarda; la corrección la hace manualmente Administrador o Tribunal
	 * (decisión funcional del 2026-09-29).</li>
	 * <li>Relación activa en otra iglesia, o edición que cambia de iglesia: se
	 * rechaza. El cambio de iglesia permanece bloqueado a propósito, porque afecta
	 * padrón y JRV; si se habilita, será un flujo aparte (decisión del 2026-09-29).</li>
	 * </ul>
	 */
	private void validarAsignacionNormal(List<IglesiaPersona> activas, Integer vinculoActualId,
			Integer iglesiaDestinoId) {
		if (contarIglesiasDistintas(activas) > 1) {
			throw new IglesiaPersonaException("form.personas.error.varias.iglesias");
		}
		for (IglesiaPersona activa : activas) {
			boolean esLaEditada = vinculoActualId != null && vinculoActualId.equals(activa.getId());
			boolean mismaIglesia = activa.getIglesia() != null && iglesiaDestinoId.equals(activa.getIglesia().getId());
			if (esLaEditada) {
				if (!mismaIglesia) {
					throw conflictoOtraIglesia(activa);
				}
				continue;
			}
			String iglesia = activa.getIglesia() != null ? activa.getIglesia().getNombre() : "";
			if (activa.getPersona() == null || !Boolean.TRUE.equals(activa.getPersona().getEstado())) {
				throw new IglesiaPersonaException("form.personas.error.relacion.persona.inactiva", iglesia);
			}
			if (mismaIglesia) {
				throw new IglesiaPersonaException("form.personas.error.ya.miembro", iglesia);
			}
			throw conflictoOtraIglesia(activa);
		}
	}

	private IglesiaPersonaException conflictoOtraIglesia(IglesiaPersona activa) {
		String iglesia = activa != null && activa.getIglesia() != null ? activa.getIglesia().getNombre() : "";
		return new IglesiaPersonaException("form.personas.error.otra.iglesia", iglesia);
	}

	private Persona resolverPersona(IglesiaPersonaDTO dto, IglesiaPersona ip, String documento) {
		if (ip != null && ip.getPersona() != null) {
			return ip.getPersona();
		}
		if (dto.getPersona().getId() != null) {
			return personaFacade.find(dto.getPersona().getId());
		}
		Persona existente = personaFacade.finByPersonaDocument(documento);
		return existente != null ? existente : dto.getPersona().toEntity();
	}

	private void actualizarPersona(Persona persona, IglesiaPersonaDTO dto, String documento) {
		persona.setNombres(dto.getPersona().getNombres());
		persona.setApellidos(dto.getPersona().getApellidos());
		persona.setDocumento(documento);
		persona.setTratamiento(dto.getPersona().getTratamiento());
		persona.setSexo(dto.getPersona().getSexo());
	}

	private String normalizarDocumento(String documento) {
		if (documento == null || documento.trim().isEmpty()) {
			throw new IglesiaPersonaException("form.personas.error.documento.requerido");
		}
		return documento.trim();
	}

	private void validarDocumentoDisponibleParaPersona(String documento, Integer personaId) {
		if (esDocumentoHistoricoEspecial(documento)) {
			return;
		}
		if (personaFacade.existeOtraPersonaActivaConDocumento(documento, personaId)) {
			throw new IglesiaPersonaException("form.personas.error.documento.duplicado");
		}
	}

	private boolean esDocumentoHistoricoEspecial(String documento) {
		if (documento == null) {
			return false;
		}
		String normalizado = documento.trim().toUpperCase(java.util.Locale.ROOT);
		return "S/N".equals(normalizado) || normalizado.matches("SN-\\d+");
	}

	private boolean esCallerTribunal() {
		return sessionContext != null && sessionContext.isCallerInRole(ROL_TRIBUNAL);
	}

	private Integer resolverIglesiaAlcanceBusqueda() {
		if (sessionContext == null) {
			throw new IglesiaPersonaException("form.personas.inconsistencias.error.permiso");
		}
		if (sessionContext.isCallerInRole(ROL_IGLESIA_ADMIN)) {
			if (sessionContext.getCallerPrincipal() == null || sessionContext.getCallerPrincipal().getName() == null) {
				throw new IglesiaPersonaException("form.personas.error.iglesia.no.autorizada");
			}
			Usuario usuario = usuarioFacade.findByUsuarioName(sessionContext.getCallerPrincipal().getName());
			Integer iglesiaId = usuario != null && usuario.getIglesia() != null ? usuario.getIglesia().getId() : null;
			if (iglesiaId == null) {
				throw new IglesiaPersonaException("form.personas.error.iglesia.no.autorizada");
			}
			return iglesiaId;
		}
		if (esCallerAdministradorOTribunal()) {
			return null;
		}
		throw new IglesiaPersonaException("form.personas.inconsistencias.error.permiso");
	}

	/**
	 * Para IglesiaAdmin el alcance procede exclusivamente del principal Elytron y
	 * de su asignación persistida. El DTO nunca decide la iglesia que puede
	 * administrar el usuario.
	 */
	private void validarAlcanceIglesiaAdmin(Iglesia iglesiaDestino, IglesiaPersona vinculoActual) {
		if (sessionContext == null || !sessionContext.isCallerInRole(ROL_IGLESIA_ADMIN)) {
			return;
		}
		if (sessionContext.getCallerPrincipal() == null || sessionContext.getCallerPrincipal().getName() == null) {
			throw new IglesiaPersonaException("form.personas.error.iglesia.no.autorizada");
		}
		Usuario usuarioActual = usuarioFacade.findByUsuarioName(sessionContext.getCallerPrincipal().getName());
		Integer iglesiaAsignadaId = usuarioActual != null && usuarioActual.getIglesia() != null
				? usuarioActual.getIglesia().getId()
				: null;
		Integer iglesiaDestinoId = iglesiaDestino != null ? iglesiaDestino.getId() : null;
		Integer iglesiaActualId = vinculoActual != null && vinculoActual.getIglesia() != null
				? vinculoActual.getIglesia().getId()
				: null;
		if (iglesiaAsignadaId == null || !iglesiaAsignadaId.equals(iglesiaDestinoId)
				|| (vinculoActual != null && !iglesiaAsignadaId.equals(iglesiaActualId))) {
			throw new IglesiaPersonaException("form.personas.error.iglesia.no.autorizada");
		}
	}

	private boolean esCallerAdministradorOTribunal() {
		return sessionContext != null
				&& (sessionContext.isCallerInRole(ROL_ADMINISTRADOR) || sessionContext.isCallerInRole(ROL_TRIBUNAL));
	}

	/** Resultado de {@link #crearVinculoSiNoExiste(Integer, Integer)}. */
	public static class ResultadoVinculo {
		private final IglesiaPersona vinculo;
		private final boolean creado;

		public ResultadoVinculo(IglesiaPersona vinculo, boolean creado) {
			this.vinculo = vinculo;
			this.creado = creado;
		}

		public IglesiaPersona getVinculo() {
			return vinculo;
		}

		public boolean fueCreado() {
			return creado;
		}
	}

	/**
	 * Calcula el progreso de actualización de los miembros de una iglesia. El array
	 * devuelto es: [total, actualizados, porcentaje].
	 */
	public int[] calcularProgresoActualizacion(Integer iglesiaId) {
		int[] resultado = { 0, 0, 0 };
		if (iglesiaId == null) {
			return resultado;
		}
		List<IglesiaPersona> miembros = iglesiaPersonaFacade.getPersonasIglesiasPorIglesia(iglesiaId);
		if (miembros == null || miembros.isEmpty()) {
			return resultado;
		}
		int total = miembros.size();
		int actualizados = 0;
		for (IglesiaPersona ip : miembros) {
			if (esRevisionCompleta(ip)) {
				actualizados++;
			}
		}
		resultado[0] = total;
		resultado[1] = actualizados;
		resultado[2] = (int) Math.round((actualizados * 100.0) / total);
		return resultado;
	}

	private boolean esRevisionCompleta(IglesiaPersona ip) {
		if (ip == null || ip.getFechaActualiza() == null) {
			return false;
		}
		return ip.getFechaCrea() == null || !ip.getFechaActualiza().before(ip.getFechaCrea());
	}

	/**
	 * Devuelve los DTOs de miembros de una iglesia que ya fueron marcados como
	 * actualizados (para incluir en el acta de actualización).
	 */
	public List<IglesiaPersonaDTO> listarDTOsActualizadosPorIglesia(Integer iglesiaId) {
		List<IglesiaPersonaDTO> todos = listarDTOsPorIglesia(iglesiaId);
		List<IglesiaPersonaDTO> resultado = new ArrayList<>();
		for (IglesiaPersonaDTO dto : todos) {
			if (Boolean.TRUE.equals(dto.getActualizada())) {
				resultado.add(dto);
			}
		}
		return resultado;
	}

	/**
	 * Iglesias (de las indicadas) que ya están en el padrón del proceso electoral activo y abierto: sus
	 * miembros no se pueden modificar. Con el proceso cerrado el padrón ya cumplió su función y los
	 * miembros se pueden corregir (bajas, cambios de iglesia) hasta el proceso siguiente. La pantalla lo usa para avisar y deshabilitar acciones.
	 */
	public Set<Integer> iglesiasEnPadronActivo(Collection<Integer> iglesiaIds) {
		return iglesiaPersonaFacade.iglesiasEnPadronActivo(iglesiaIds);
	}

	public boolean iglesiaEnPadronActivo(Integer iglesiaId) {
		return iglesiaId != null && !iglesiaPersonaFacade.iglesiasEnPadronActivo(java.util.List.of(iglesiaId)).isEmpty();
	}

	/**
	 * Regla única: si una iglesia ya fue agregada al padrón del proceso activo y abierto, sus miembros no
	 * se pueden agregar, editar, habilitar, deshabilitar, revisar, regularizar ni dar de baja,
	 * para ningún rol (incluidos Administrador y Tribunal), desde la web o la App. Para
	 * corregirlos hay que retirar primero la iglesia del padrón.
	 */
	private void validarIglesiasFueraDelPadron(Iglesia... iglesias) {
		Map<Integer, Iglesia> porId = new LinkedHashMap<>();
		for (Iglesia iglesia : iglesias) {
			if (iglesia != null && iglesia.getId() != null) {
				porId.putIfAbsent(iglesia.getId(), iglesia);
			}
		}
		Set<Integer> enPadron = iglesiaPersonaFacade.iglesiasEnPadronActivo(porId.keySet());
		for (Map.Entry<Integer, Iglesia> entrada : porId.entrySet()) {
			if (enPadron.contains(entrada.getKey())) {
				throw new IglesiaPersonaException("form.personas.error.iglesia.en.padron", entrada.getValue().getNombre());
			}
		}
	}

	public IglesiaPersonaDTO eliminarPorId(Integer id) {
		if (id == null) {
			return null;
		}
		// Antes la web solo lo aplicaba en la pantalla (disabled); la App ya lo validaba.
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		IglesiaPersona ip = iglesiaPersonaFacade.find(id);
		if (ip == null) {
			return null;
		}
		validarAlcanceIglesiaAdmin(ip.getIglesia(), ip);
		validarIglesiasFueraDelPadron(ip.getIglesia());
		String documento = ip.getPersona() != null ? ip.getPersona().getDocumento() : null;
		if (documento != null
				&& contarIglesiasDistintas(iglesiaPersonaFacade.listarActivasPorDocumento(documento, true)) > 1) {
			throw new IglesiaPersonaException("form.personas.error.varias.iglesias");
		}
		Persona persona = ip.getPersona();
		IglesiaPersona eliminada = iglesiaPersonaFacade.delete(ip);
		if (persona != null && persona.getId() != null) {
			Set<Integer> personasConRelacionActiva = iglesiaPersonaFacade
					.listarPersonasConRelacionesActivas(java.util.Collections.singleton(persona.getId()));
			if (!personasConRelacionActiva.contains(persona.getId())) {
				persona.setEstado(Boolean.FALSE);
				personaFacade.edit(persona);
			}
		}
		return IglesiaPersonaDTO.fromEntity(eliminada);
	}

	/** Soft-delete batch por lista de ids. */
	public int eliminarPorIds(List<Integer> ids) {
		if (ids == null || ids.isEmpty()) {
			return 0;
		}
		if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) {
			throw new IglesiaPersonaException("form.personas.error.cronograma");
		}
		// Se valida toda la selección antes de dar de baja a nadie.
		validarIglesiasFueraDelPadron(ids.stream().filter(java.util.Objects::nonNull).map(iglesiaPersonaFacade::find)
				.filter(java.util.Objects::nonNull).map(IglesiaPersona::getIglesia).toArray(Iglesia[]::new));
		int count = 0;
		for (Integer id : ids) {
			if (eliminarPorId(id) != null) {
				count++;
			}
		}
		return count;
	}

	private List<IglesiaPersonaDTO> mapearLista(List<IglesiaPersona> entidades) {
		Set<String> documentos = new LinkedHashSet<>();
		if (entidades != null) {
			for (IglesiaPersona entidad : entidades) {
				if (entidad.getPersona() != null && entidad.getPersona().getDocumento() != null) {
					documentos.add(entidad.getPersona().getDocumento().trim());
				}
			}
		}
		return mapearLista(entidades, iglesiaPersonaFacade.contarIglesiasActivasPorDocumentos(documentos));
	}

	private List<IglesiaPersonaDTO> mapearLista(List<IglesiaPersona> entidades, Map<String, Integer> cantidades) {
		Set<String> documentos = new LinkedHashSet<>();
		if (entidades != null) {
			for (IglesiaPersona entidad : entidades) {
				if (entidad.getPersona() != null
						&& !esDocumentoHistoricoEspecial(entidad.getPersona().getDocumento())) {
					String documento = entidad.getPersona().getDocumento();
					if (documento != null && !documento.trim().isEmpty()) {
						documentos.add(documento.trim());
					}
				}
			}
		}
		return mapearLista(entidades, cantidades, personaFacade.contarPersonasActivasPorDocumentos(documentos));
	}

	/**
	 * Mapea con conteos ya calculados. Los documentos históricos especiales nunca
	 * cuentan como cédula repetida, aunque el mapa los incluya.
	 */
	private List<IglesiaPersonaDTO> mapearLista(List<IglesiaPersona> entidades, Map<String, Integer> cantidades,
			Map<String, Integer> cantidadesCedula) {
		List<IglesiaPersonaDTO> resultado = new ArrayList<>();
		if (entidades == null) {
			return resultado;
		}
		for (IglesiaPersona entidad : entidades) {
			IglesiaPersonaDTO dto = IglesiaPersonaDTO.fromEntity(entidad);
			String documento = documentoDe(dto);
			int cantidad = cantidades.getOrDefault(documento, 0);
			dto.setCantidadIglesiasActivas(cantidad);
			dto.setInconsistenciaIglesias(cantidad > 1);
			int cantidadCedula = esDocumentoHistoricoEspecial(documento) ? 0
					: cantidadesCedula.getOrDefault(documento, 0);
			dto.setCantidadCedulaDuplicada(cantidadCedula);
			dto.setInconsistenciaCedula(cantidadCedula > 1);
			resultado.add(dto);
		}
		return resultado;
	}

	private Map<String, String> construirNombresIglesiasActivas(List<IglesiaPersona> relaciones) {
		Map<String, Set<String>> nombres = new LinkedHashMap<>();
		for (IglesiaPersona relacion : relaciones) {
			if (!Boolean.TRUE.equals(relacion.getEstado()) || relacion.getPersona() == null
					|| relacion.getIglesia() == null) {
				continue;
			}
			String documento = relacion.getPersona().getDocumento() != null
					? relacion.getPersona().getDocumento().trim()
					: "";
			nombres.computeIfAbsent(documento, key -> new LinkedHashSet<>()).add(relacion.getIglesia().getNombre());
		}
		return nombres.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
				entry -> String.join(", ", entry.getValue()), (primero, segundo) -> primero, LinkedHashMap::new));
	}

	private int contarIglesiasDistintas(Collection<IglesiaPersona> relaciones) {
		if (relaciones == null) {
			return 0;
		}
		return (int) relaciones.stream()
				.filter(relacion -> relacion.getIglesia() != null && relacion.getIglesia().getId() != null)
				.map(relacion -> relacion.getIglesia().getId()).distinct().count();
	}

	private String documentoDe(IglesiaPersonaDTO dto) {
		return dto != null && dto.getPersona() != null && dto.getPersona().getDocumento() != null
				? dto.getPersona().getDocumento().trim()
				: "";
	}
}
