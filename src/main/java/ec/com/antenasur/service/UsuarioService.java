package ec.com.antenasur.service;

import java.util.ArrayList;
import java.util.List;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import jakarta.ejb.Stateless;
import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.AuthDataDTO;
import ec.com.antenasur.dto.RolUsuarioDTO;
import ec.com.antenasur.dto.ResultadoProvisionUsuarioDTO;
import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.facade.IglesiaFacade;
import ec.com.antenasur.facade.IglesiaPersonaFacade;
import ec.com.antenasur.facade.PersonaFacade;
import ec.com.antenasur.facade.RolUsuarioFacade;
import ec.com.antenasur.facade.RolFacade;
import ec.com.antenasur.facade.UsuarioFacade;
import ec.com.antenasur.facade.tec.SesionMovilFacade;
import ec.com.antenasur.model.Iglesia;
import ec.com.antenasur.model.IglesiaPersona;
import ec.com.antenasur.model.Persona;
import ec.com.antenasur.model.Rol;
import ec.com.antenasur.model.RolUsuario;
import ec.com.antenasur.model.Usuario;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.security.acceso.FormatoUsuario;
import ec.com.antenasur.security.qr.ConfiguracionQr;
import ec.com.antenasur.service.tec.SesionMovilService;
import ec.com.antenasur.util.Constantes;

@Stateless
@jakarta.interceptor.Interceptors(ec.com.antenasur.security.menu.AccesoPaginaInterceptor.class)
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
public class UsuarioService extends AbstractService<Usuario, Integer, UsuarioFacade> {

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario create(Usuario entity) {
		return getFacade().create(entity);
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario edit(Usuario entity) {
		return getFacade().edit(entity);
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario delete(Usuario entity) {
		return getFacade().delete(entity);
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public void remove(Usuario entity) {
		getFacade().remove(entity);
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario find(Integer id) {
		return getFacade().find(id);
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public List<Usuario> findAll() {
		return getFacade().findAll();
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public List<Usuario> findRange(int[] range) {
		return getFacade().findRange(range);
	}

	@Override
	@jakarta.annotation.security.RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin",
			"SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public int count() {
		return getFacade().count();
	}

	private static final SecureRandom RECUPERACION_RANDOM = new SecureRandom();
	private static final Duration VIGENCIA_RECUPERACION = Duration.ofMinutes(30);
	/** Enlace que envía un administrador: la persona puede tardar en abrir su correo. */
	private static final Duration VIGENCIA_ACCESO = Duration.ofHours(72);

	@Inject
	private UsuarioFacade usuarioFacade;

	@Inject
	private RolUsuarioFacade rolUsuarioFacade;

	@Inject
	private RolFacade rolFacade;

	@Inject
	private PersonaFacade personaFacade;

	@Inject
	private IglesiaFacade iglesiaFacade;

	@Inject
	private IglesiaPersonaFacade iglesiaPersonaFacade;

	@Inject
	private PasswordService passwordService;

	@Inject
	private SesionMovilFacade sesionMovilFacade;

	@Resource
	private SessionContext sessionContext;

	@Override
	protected UsuarioFacade getFacade() {
		return usuarioFacade;
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario getUsuarioByRuc(String docuId) {
		return usuarioFacade.getUsuarioByRuc(docuId);
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario findByUsuarioName(String username, String contrasenia) {
		return usuarioFacade.findByUsuarioName(username, contrasenia);
	}

	/**
	 * Consulta administrativa por nombre de usuario. Los flujos de un IglesiaAdmin
	 * deben usar {@link #obtenerUsuarioIglesiaAdminAutenticado()} para no aceptar
	 * un nombre suministrado por el cliente.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario findByUsuarioName(String username) {
		return usuarioFacade.findByUsuarioName(username);
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario findUsuarioByRucOrMail(String username, String correo) {
		return usuarioFacade.findUsuarioByRucOrMail(username, correo);
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario findUsuarioByPeople(int persona_id) {
		return usuarioFacade.findUsuarioByPeople(persona_id);
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"autoridades", "usuarios"})
	public Usuario findUsuarioPorPersonaIncluyendoInactivos(Integer personaId) {
		return usuarioFacade.findByPersonaIdIncluyendoInactivos(personaId);
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public Usuario findUsuariobyUsuarioName(String username) {
		return usuarioFacade.findUsuariobyUsuarioName(username);
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public List<Usuario> findAllActiveUsuario() {
		return usuarioFacade.findAllActiveUsuario();
	}

	/**
	 * Crea un usuario nuevo con su persona asociada y el rol indicado, todo en una
	 * transacción atómica EJB. Si cualquier paso falla, la transacción se revierte
	 * completamente — no queda persona huérfana sin usuario, ni usuario sin rol.
	 *
	 * @param usuario datos del usuario (sin id; su {@code personsa} se reemplaza
	 *                por la persona persistida)
	 * @param persona persona a crear y vincular al usuario
	 * @param rol     rol a asignar al usuario nuevo
	 * @return el {@link RolUsuario} creado, con usuario y persona persistidos; null
	 *         si la entrada es inválida
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public RolUsuario crearUsuarioConRol(Usuario usuario, Persona persona, Rol rol) {
		if (usuario == null || persona == null || rol == null) {
			return null;
		}
		// Si la persona ya está persistida (tiene id) la reusamos: el caso
		// típico es cuando el formulario hidrató los datos a partir de una
		// cédula existente en BD. Solo creamos cuando es realmente nueva.
		Persona personaPersistida = (persona.getId() != null) ? persona : personaFacade.create(persona);
		if (personaPersistida == null) {
			return null;
		}
		usuario.setPersonsa(personaPersistida);
		usuario.setEstado(true);
		if (usuario.getContrasenia() == null || usuario.getContrasenia().isEmpty()) {
			usuario.setContrasenia(claveInutilizable());
		}
		Usuario usuarioPersistido = usuarioFacade.create(usuario);
		if (usuarioPersistido == null) {
			return null;
		}
		RolUsuario rolUsuario = new RolUsuario();
		rolUsuario.setUsuario(usuarioPersistido);
		rolUsuario.setRol(rol);
		return rolUsuarioFacade.create(rolUsuario);
	}

	/**
	 * Actualiza el correo de un usuario y/o su rol asignado, solo si alguno cambió
	 * respecto al estado persistido. Si correo y rol son iguales a los actuales, no
	 * toca la BD y devuelve {@code false}.
	 *
	 * @param usuarioActualizado usuario con los nuevos valores (debe tener id)
	 * @param rolUsuarioActual   relación rol-usuario vigente
	 * @param nuevoRol           rol seleccionado en el formulario
	 * @return {@code true} si hubo persistencia, {@code false} si no hubo cambios o
	 *         la entrada es inválida
	 */
	/**
	 * Crea usuario+persona+rolUsuario a partir de un DTO. La persona se construye
	 * con id (si lo trae) o se crea nueva. Devuelve el DTO del usuario persistido.
	 *
	 * @param dto datos del usuario nuevo (campos username, correo,
	 *            personaDocumento, personaNombres)
	 * @param rol rol a asignar
	 * @return UsuarioDTO persistido, o null si hubo error
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios", "asignacionUsuarios" })
	public UsuarioDTO crearUsuarioDesdeDTO(UsuarioDTO dto, Rol rol) {
		validarDatosCreacion(dto, rol);
		dto.setUsername(dto.getUsername().trim());
		dto.setPersonaDocumento(dto.getPersonaDocumento().trim());

		Persona persona = resolverPersona(dto);
		boolean personaEsNueva = persona.getId() == null;
		Iglesia iglesia = resolverIglesiaParaRol(dto.getIglesiaId(), rol, null);

		// usu_nombre tiene una restricción única que incluye los registros
		// inactivos. Por eso una cuenta dada de baja se restaura en vez de
		// insertar una segunda fila con la misma identidad de acceso.
		Usuario existente = usuarioFacade.findByUsuarioNameIncluyendoInactivos(dto.getUsername());
		if (existente != null) {
			if (Boolean.TRUE.equals(existente.getEstado())) {
				throw new NegocioException("Ya existe un usuario activo con el nombre " + dto.getUsername() + ".");
			}
			validarPersonaDeCuentaExistente(existente, dto.getPersonaDocumento());
			if (existente.getPersonsa() == null) {
				existente.setPersonsa(persistirPersonaSiNecesario(persona));
			}
			existente.setCorreo(dto.getCorreo());
			existente.setIglesia(iglesia);
			existente.setEstado(true);
			usuarioFacade.edit(existente);
			activarSoloRolSeleccionado(existente, rol);

			UsuarioDTO reactivado = UsuarioDTO.fromEntity(existente);
			reactivado.setReactivado(true);
			return reactivado;
		}

		if (persona.getId() != null) {
			Usuario cuentaDeLaPersona = usuarioFacade.findByPersonaIdIncluyendoInactivos(persona.getId());
			if (cuentaDeLaPersona != null) {
				String estado = Boolean.TRUE.equals(cuentaDeLaPersona.getEstado()) ? "activo" : "eliminado";
				throw new NegocioException(
						"La persona ya tiene un usuario " + estado + " (" + cuentaDeLaPersona.getUsername() + ").");
			}
		}

		Persona personaPersistida = persistirPersonaSiNecesario(persona);
		Usuario nuevo = dto.toEntity();
		nuevo.setPersonsa(personaPersistida);
		nuevo.setIglesia(iglesia);
		nuevo.setEstado(true);
		nuevo.setPermanente(false);
		// Nadie conoce esta clave: la persona define la suya con el enlace de un solo uso.
		nuevo.setContrasenia(claveInutilizable());
		Usuario usuarioPersistido = usuarioFacade.create(nuevo);

		RolUsuario relacion = new RolUsuario();
		relacion.setUsuario(usuarioPersistido);
		relacion.setRol(rol);
		rolUsuarioFacade.create(relacion);

		if (personaEsNueva && iglesia != null) {
			IglesiaPersona vinculo = new IglesiaPersona();
			vinculo.setPersona(personaPersistida);
			vinculo.setIglesia(iglesia);
			vinculo.setDesde(new java.sql.Timestamp(System.currentTimeMillis()));
			iglesiaPersonaFacade.create(vinculo);
		}
		UsuarioDTO creado = UsuarioDTO.fromEntity(usuarioPersistido);
		creado.setUsuarioDistintoCedula(nombreAccesoDistintoDelDocumento(usuarioPersistido));
		return creado;
	}

	/** Resultado de {@link #retirarRolPresidenteMesa}: qué acceso se retiró a la cuenta. */
	public enum AccesoRetirado { NINGUNO, ROL, USUARIO }

	/**
	 * Un Presidente retirado de su junta no debe conservar acceso: se quita el rol
	 * SITEC-Presidente-mesa a su cuenta y, si no le queda otro rol activo, se desactiva el
	 * usuario. Si tiene otro rol (p. ej. IglesiaAdmin) la cuenta sigue activa con ese rol.
	 * Bajas lógicas con su entrada DESACTIVA en la bitácora.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
	@ec.com.antenasur.security.menu.AccesoPagina({"mjrv"})
	public AccesoRetirado retirarRolPresidenteMesa(Persona persona, Rol rol) {
		if (persona == null || persona.getDocumento() == null || rol == null || rol.getId() == null) {
			return AccesoRetirado.NINGUNO;
		}
		Usuario usuario = usuarioFacade.findByUsuarioNameIncluyendoInactivos(persona.getDocumento());
		if (usuario == null) {
			return AccesoRetirado.NINGUNO;
		}
		return retirarRol(usuario, buscarRelacionPorRol(usuario.getId(), rol.getId()), rol);
	}

	/**
	 * Al cerrar el proceso electoral ninguna mesa se opera: todas las cuentas pierden el rol
	 * SITEC-Presidente-mesa y las que no tienen otro rol activo quedan desactivadas. Devuelve cuántas
	 * cuentas tenían el rol.
	 */
	@RolesAllowed("SITEC-Tribunal")
	public int retirarRolPresidenteMesaATodos() {
		Rol rol = rolFacade.buscaPorNombre(ConfiguracionQr.ROL);
		if (rol == null || rol.getId() == null) {
			return 0;
		}
		int cuentas = 0;
		for (RolUsuario relacion : rolUsuarioFacade.listarActivasPorRol(rol.getId())) {
			if (relacion.getUsuario() != null) {
				retirarRol(relacion.getUsuario(), relacion, rol);
				cuentas++;
			}
		}
		return cuentas;
	}

	/**
	 * Al reabrir el proceso, los Presidentes de sus juntas completadas recuperan el rol (y la cuenta, si
	 * se desactivó al cerrar) para corregir sus actas. Conservan su contraseña. Devuelve cuántos.
	 */
	@RolesAllowed("SITEC-Tribunal")
	public int restituirRolPresidenteMesa(List<Persona> presidentes) {
		Rol rol = rolFacade.buscaPorNombre(ConfiguracionQr.ROL);
		if (rol == null || presidentes == null) {
			return 0;
		}
		int cuentas = 0;
		for (Persona persona : presidentes) {
			if (persona != null && persona.getDocumento() != null && !persona.getDocumento().isBlank()) {
				asegurarPresidente(persona, rol, null);
				cuentas++;
			}
		}
		return cuentas;
	}

	private AccesoRetirado retirarRol(Usuario usuario, RolUsuario relacion, Rol rol) {
		boolean teniaRol = relacion != null && Boolean.TRUE.equals(relacion.getEstado());
		if (teniaRol) {
			rolUsuarioFacade.delete(relacion);
		}
		boolean otrosRoles = rolUsuarioFacade.findByUsuarioIdIncluyendoInactivos(usuario.getId()).stream()
				.anyMatch(r -> Boolean.TRUE.equals(r.getEstado()) && r.getRol() != null && !rol.getId().equals(r.getRol().getId()));
		if (!otrosRoles && Boolean.TRUE.equals(usuario.getEstado())) {
			usuarioFacade.delete(usuario);
			return AccesoRetirado.USUARIO;
		}
		return teniaRol ? AccesoRetirado.ROL : AccesoRetirado.NINGUNO;
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"mjrv"})
	public Usuario asegurarUsuarioConRol(Persona persona, Rol rol) {
		return asegurarPresidente(persona, rol, null).getUsuario();
	}

	/**
	 * Cuenta del Presidente de Mesa con su correo (obligatorio): lo valida, comprueba que no
	 * pertenezca a otra cuenta y lo guarda. Indica si la cuenta se creó ahora (sin clave
	 * utilizable hasta que use su enlace de acceso) o si se reutilizó una existente.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"mjrv"})
	public ResultadoProvisionUsuarioDTO asegurarUsuarioConRol(Persona persona, Rol rol, String correo) {
		return asegurarPresidente(persona, rol, normalizarCorreoObligatorio(correo));
	}

	/** Correo registrado en la cuenta de la persona (activa o no), o null si no tiene. */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"mjrv"})
	public String obtenerCorreoDePersona(Persona persona) {
		if (persona == null || persona.getDocumento() == null) {
			return null;
		}
		Usuario usuario = persona.getId() != null ? usuarioFacade.findByPersonaIdIncluyendoInactivos(persona.getId())
				: null;
		if (usuario == null) {
			usuario = usuarioFacade.findByUsuarioNameIncluyendoInactivos(persona.getDocumento());
		}
		return usuario != null ? usuario.getCorreo() : null;
	}

	private ResultadoProvisionUsuarioDTO asegurarPresidente(Persona persona, Rol rol, String correo) {
		rol = resolverRolDerivado(rol, "SITEC-Presidente-mesa");
		if (persona == null || persona.getDocumento() == null || persona.getDocumento().isBlank() || rol == null) {
			throw new NegocioException("No se pudo crear el usuario porque faltan datos de la persona o del rol.");
		}
		Usuario usuario = usuarioFacade.findByUsuarioNameIncluyendoInactivos(persona.getDocumento());
		if (correo != null) {
			Usuario porCorreo = usuarioFacade.findByCorreoIncluyendoInactivos(correo);
			if (porCorreo != null && (usuario == null || !porCorreo.getId().equals(usuario.getId()))) {
				throw new NegocioException("usuarios.mensaje.correo.registrado");
			}
		}
		boolean reutilizado = usuario != null;
		boolean reactivado = false;
		if (usuario == null) {
			usuario = new Usuario();
			usuario.setUsername(persona.getDocumento());
			usuario.setPersonsa(persona);
			usuario.setCorreo(correo);
			usuario.setEstado(true);
			usuario.setPermanente(false);
			usuario.setContrasenia(claveInutilizable());
			usuario = usuarioFacade.create(usuario);
		} else {
			reactivado = !Boolean.TRUE.equals(usuario.getEstado());
			usuario.setEstado(true);
			if (usuario.getPersonsa() == null) {
				usuario.setPersonsa(persona);
			}
			if (correo != null) {
				usuario.setCorreo(correo);
			}
			usuario = usuarioFacade.edit(usuario);
			if (reactivado) {
				desactivarRoles(usuario);
			}
		}
		asegurarRolActivo(usuario, rol);
		return new ResultadoProvisionUsuarioDTO(usuario, reutilizado, reactivado);
	}

	/**
	 * Asegura una cuenta para una persona ya registrada y habilita el rol
	 * solicitado. Conserva los demas roles legitimos de la cuenta y solo reactiva
	 * la relacion requerida cuando estaba dada de baja.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"autoridades", "iglesias", "asignacionUsuarios"})
	public ResultadoProvisionUsuarioDTO provisionarUsuarioExistenteConRol(Persona persona, String correo, Rol rol) {
		return provisionarUsuarioExistenteConRol(persona, correo, rol, null);
	}

	/**
	 * Variante para roles que requieren una iglesia concreta, como
	 * SITEC-IglesiaAdmin. La validacion de disponibilidad se mantiene en este
	 * servicio para que no dependa de la vista.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"autoridades", "iglesias", "asignacionUsuarios"})
	public ResultadoProvisionUsuarioDTO provisionarUsuarioExistenteConRol(Persona persona, String correo, Rol rol,
			Integer iglesiaId) {
		rol = resolverRolDerivado(rol, iglesiaId == null ? "SITEC-Tribunal" : "SITEC-IglesiaAdmin");
		return provisionarUsuarioExistenteConRol(persona, correo, rol, iglesiaId, false);
	}

	/**
	 * Operación acotada para la pantalla de iglesias. Tras validar y regularizar
	 * los vínculos de la persona, permite mover su única asignación IglesiaAdmin a
	 * la iglesia destino. No habilita la reasignación en los flujos genéricos de
	 * administración de usuarios.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"iglesias", "asignacionUsuarios"})
	public ResultadoProvisionUsuarioDTO provisionarAdministradorIglesiaExclusivo(Persona persona, String correo,
			Rol rol, Integer iglesiaId) {
		rol = resolverRolDerivado(rol, "SITEC-IglesiaAdmin");
		return provisionarUsuarioExistenteConRol(persona, correo, rol, iglesiaId, true);
	}

	private Rol resolverRolDerivado(Rol solicitado, String nombreEsperado) {
		Rol persistido = solicitado == null || solicitado.getId() == null ? null : rolFacade.find(solicitado.getId());
		if (persistido == null || !Boolean.TRUE.equals(persistido.getEstado())
				|| !nombreEsperado.equals(persistido.getNombre())) {
			throw new NegocioException(Constantes.getMensaje("usuarios.seguridad.rol.no.permitido"));
		}
		return persistido;
	}

	private ResultadoProvisionUsuarioDTO provisionarUsuarioExistenteConRol(Persona persona, String correo, Rol rol,
			Integer iglesiaId, boolean permitirReasignacionIglesia) {
		if (persona == null || persona.getId() == null || persona.getDocumento() == null
				|| persona.getDocumento().isBlank() || rol == null || rol.getId() == null) {
			throw new NegocioException("usuarios.mensaje.datos.incompletos");
		}
		String correoNormalizado = normalizarCorreoObligatorio(correo);
		Usuario porDocumento = usuarioFacade.findByUsuarioNameIncluyendoInactivos(persona.getDocumento());
		Usuario porPersona = usuarioFacade.findByPersonaIdIncluyendoInactivos(persona.getId());
		if (porDocumento != null && porPersona != null && !porDocumento.getId().equals(porPersona.getId())) {
			throw new NegocioException("usuarios.mensaje.identidad.conflicto");
		}
		Usuario usuario = porPersona != null ? porPersona : porDocumento;
		Usuario porCorreo = usuarioFacade.findByCorreoIncluyendoInactivos(correoNormalizado);
		if (porCorreo != null && (usuario == null || !porCorreo.getId().equals(usuario.getId()))) {
			throw new NegocioException("usuarios.mensaje.correo.registrado");
		}

		boolean reutilizado = usuario != null;
		boolean reactivado = reutilizado && !Boolean.TRUE.equals(usuario.getEstado());
		if (!reutilizado) {
			usuario = new Usuario();
			usuario.setUsername(persona.getDocumento().trim());
			usuario.setPersonsa(persona);
			usuario.setCorreo(correoNormalizado);
			usuario.setEstado(true);
			usuario.setPermanente(false);
			usuario.setContrasenia(claveInutilizable());
			usuario = usuarioFacade.create(usuario);
		} else {
			validarPersonaDeCuentaExistente(usuario, persona.getDocumento().trim());
			if (usuario.getPersonsa() == null) {
				usuario.setPersonsa(persona);
			}
			usuario.setCorreo(correoNormalizado);
			usuario.setEstado(true);
			usuario = usuarioFacade.edit(usuario);
		}
		asegurarRolActivo(usuario, rol);
		Iglesia iglesia = resolverIglesiaParaRol(iglesiaId, rol, usuario.getId());
		if (iglesia != null) {
			Integer iglesiaActualId = usuario.getIglesia() != null ? usuario.getIglesia().getId() : null;
			if (iglesiaActualId != null && !iglesiaActualId.equals(iglesia.getId())) {
				if (!permitirReasignacionIglesia) {
					throw new NegocioException("iglesias.admin.error.usuario.otra.iglesia");
				}
			}
			usuario.setIglesia(iglesia);
			usuario = usuarioFacade.edit(usuario);
		}
		return new ResultadoProvisionUsuarioDTO(usuario, reutilizado, reactivado);
	}

	/**
	 * Retira exclusivamente el rol indicado. La cuenta solo se da de baja si ya no
	 * conserva ningun otro rol activo. Devuelve si la persona tenia el rol.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"autoridades"})
	public boolean retirarRolDePersonaSiNoTieneOtrosRoles(Persona persona, Rol rol) {
		rol = resolverRolDerivado(rol, "SITEC-Tribunal");
		if (persona == null || persona.getId() == null || rol == null || rol.getId() == null) {
			return false;
		}
		Usuario usuario = usuarioFacade.findByPersonaIdIncluyendoInactivos(persona.getId());
		if (usuario == null) {
			return false;
		}
		RolUsuario relacion = buscarRelacionPorRol(usuario.getId(), rol.getId());
		boolean teniaRol = relacion != null && Boolean.TRUE.equals(relacion.getEstado());
		if (teniaRol) {
			rolUsuarioFacade.delete(relacion);
		}
		boolean tieneOtroRolActivo = rolUsuarioFacade.findByUsuarioIdIncluyendoInactivos(usuario.getId()).stream()
				.anyMatch(item -> Boolean.TRUE.equals(item.getEstado()) && item.getRol() != null
						&& Boolean.TRUE.equals(item.getRol().getEstado()));
		if (!tieneOtroRolActivo && Boolean.TRUE.equals(usuario.getEstado())) {
			usuario.setEstado(false);
			usuarioFacade.edit(usuario);
		}
		return teniaRol;
	}

	/**
	 * Actualiza correo y/o rol del usuario identificado por {@code dto.getId()}.
	 * Reusa {@link #actualizarUsuarioConRol(Usuario, RolUsuario, Rol)} pero recibe
	 * un DTO. Si los datos no cambiaron, retorna el DTO actual sin tocar BD.
	 *
	 * @return UsuarioDTO con los datos posteriores a la operación, o null si el id
	 *         es inválido
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public UsuarioDTO actualizarUsuarioDesdeDTO(UsuarioDTO dto, RolUsuario rolUsuarioActual, Rol nuevoRol) {
		if (dto == null || dto.getId() == null || rolUsuarioActual == null || nuevoRol == null) {
			throw new NegocioException("No se pudo determinar el usuario y rol a actualizar.");
		}
		Usuario actual = usuarioFacade.find(dto.getId());
		if (actual == null) {
			throw new NegocioException("El usuario ya no está activo o no existe.");
		}
		RolUsuario relacionActual = rolUsuarioFacade.find(rolUsuarioActual.getId());
		if (relacionActual == null || relacionActual.getUsuario() == null
				|| !actual.getId().equals(relacionActual.getUsuario().getId())) {
			throw new NegocioException("La relación de rol del usuario no es válida.");
		}

		Iglesia iglesia = resolverIglesiaParaRol(dto.getIglesiaId(), nuevoRol, actual.getId());
		boolean rolCambio = !relacionActual.getRol().getId().equals(nuevoRol.getId());
		RolUsuario relacionDestino = rolCambio ? buscarRelacionPorRol(actual.getId(), nuevoRol.getId()) : null;
		if (relacionDestino != null && !relacionDestino.getId().equals(relacionActual.getId())
				&& Boolean.TRUE.equals(relacionDestino.getEstado())) {
			throw new NegocioException("El usuario ya tiene asignado el rol seleccionado.");
		}
		String nombreAcceso = dto.getUsername() == null ? null : dto.getUsername().trim();
		boolean usernameCambio = nombreAcceso != null && !nombreAcceso.isBlank()
				&& !nombreAcceso.equals(actual.getUsername());
		if (usernameCambio) {
			if (!FormatoUsuario.valido(nombreAcceso)) {
				throw new NegocioException(Constantes.getMensaje("form.usuarios.msg.username.formato"));
			}
			// usu_nombre es la identidad de acceso y tiene restriccion unica que
			// incluye las cuentas dadas de baja: se comprueba antes de escribir para
			// devolver un mensaje claro en lugar de un fallo de integridad.
			Usuario ocupado = usuarioFacade.findByUsuarioNameIncluyendoInactivos(nombreAcceso);
			if (ocupado != null && !ocupado.getId().equals(actual.getId())) {
				throw new NegocioException(
						"El nombre de usuario " + nombreAcceso + " ya está asignado a otra cuenta.");
			}
		}
		boolean correoCambio = !java.util.Objects.equals(actual.getCorreo(), dto.getCorreo());
		boolean iglesiaCambio = !java.util.Objects.equals(
				actual.getIglesia() != null ? actual.getIglesia().getId() : null,
				iglesia != null ? iglesia.getId() : null);
		if (usernameCambio) {
			actual.setUsername(nombreAcceso);
		}
		actual.setCorreo(dto.getCorreo());
		actual.setIglesia(iglesia);
		if (usernameCambio || correoCambio || iglesiaCambio) {
			usuarioFacade.edit(actual);
		}

		if (rolCambio) {
			if (relacionDestino != null && !relacionDestino.getId().equals(relacionActual.getId())) {
				rolUsuarioFacade.delete(relacionActual);
				relacionDestino.setEstado(true);
				rolUsuarioFacade.edit(relacionDestino);
			} else {
				relacionActual.setRol(nuevoRol);
				rolUsuarioFacade.edit(relacionActual);
			}
		}
		UsuarioDTO resultado = UsuarioDTO.fromEntity(actual);
		resultado.setUsuarioDistintoCedula(nombreAccesoDistintoDelDocumento(actual));
		return resultado;
	}

	/**
	 * Marca o desmarca la cuenta como permanente, es decir exenta del cambio obligatorio
	 * de contraseña en el siguiente ingreso.
	 *
	 * <p>No toca la contraseña ni sus marcas derivadas: solo cambia
	 * {@code usu_permanente}, que es lo que consulta el login para decidir si redirige a
	 * la pantalla de cambio. Al volver a exigir el cambio se conserva la clave vigente,
	 * de modo que el usuario entra con ella y el sistema le pide cambiarla.</p>
	 *
	 * @param permanente true exime del cambio obligatorio; false vuelve a exigirlo
	 */
	// Mismas dos capas que el resto de la administración de usuarios (actualizar,
	// dar de baja, reactivar, restablecer contraseña): @RolesAllowed para la capa
	// EJB y @AccesoPagina("usuarios") para el mínimo privilegio real, que limita la
	// operación a quien tiene autorizada esta página en su menú. Sin anotación, el
	// subsistema EJB (default-missing-method-permissions-deny-access=true) denegaba
	// la invocación con WFLYEJB0364.
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public UsuarioDTO establecerPermanente(Integer usuarioId, boolean permanente) {
		if (usuarioId == null) {
			throw new NegocioException("No fue posible determinar el usuario.");
		}
		Usuario usuario = usuarioFacade.find(usuarioId);
		if (usuario == null || !Boolean.TRUE.equals(usuario.getEstado())) {
			throw new NegocioException("El usuario ya no está activo o no existe.");
		}
		if (Boolean.valueOf(permanente).equals(usuario.getPermanente())) {
			return UsuarioDTO.fromEntity(usuario);
		}
		usuario.setPermanente(permanente);
		return UsuarioDTO.fromEntity(usuarioFacade.edit(usuario));
	}

	/**
	 * Señal informativa para la interfaz: el nombre de acceso no coincide con el documento
	 * de la persona. No impide guardar; solo permite advertir que, en ese caso, el
	 * restablecimiento dejará como contraseña el nombre de acceso y no la cédula.
	 */
	private boolean nombreAccesoDistintoDelDocumento(Usuario usuario) {
		if (usuario == null || usuario.getUsername() == null || usuario.getPersonsa() == null
				|| usuario.getPersonsa().getDocumento() == null) {
			return false;
		}
		return !usuario.getUsername().trim().equals(usuario.getPersonsa().getDocumento().trim());
	}

	/**
	 * Devuelve el {@link UsuarioDTO} del IglesiaAdmin asignado a la iglesia
	 * indicada, o {@code null} si la iglesia aún no tiene admin.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"iglesias", "asignacionUsuarios"})
	public UsuarioDTO obtenerAdminDeIglesia(Integer iglesiaId) {
		if (iglesiaId == null) {
			return null;
		}
		Usuario admin = usuarioFacade.findAdminByIglesiaId(iglesiaId);
		return UsuarioDTO.fromEntity(admin);
	}

	/**
	 * Quita el rol IglesiaAdmin al usuario que actualmente administra la iglesia
	 * indicada: limpia el vínculo {@code u.iglesia} y soft-deletea la(s)
	 * relación(es) {@link RolUsuario} con rol IglesiaAdmin. El usuario permanece
	 * activo para poder ser reasignado a otra iglesia o desempeñar otros roles.
	 *
	 * @return DTO del admin previo (en su nuevo estado, sin iglesia), o
	 *         {@code null} si la iglesia no tenía admin.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"iglesias", "asignacionUsuarios"})
	public UsuarioDTO removerAdminDeIglesia(Integer iglesiaId) {
		if (iglesiaId == null) {
			return null;
		}
		Usuario admin = usuarioFacade.findAdminByIglesiaId(iglesiaId);
		if (admin == null) {
			return null;
		}
		admin.setIglesia(null);
		usuarioFacade.edit(admin);
		// Soft-delete de los RolUsuario IglesiaAdmin del usuario. Otros roles
		// (Superadmin, Iglesia, etc.) se conservan: la persona puede seguir
		// operando en el sistema con las atribuciones que le queden.
		List<RolUsuario> rus = rolUsuarioFacade.findByUserNameAndRoleName2(admin.getUsername(), "%IglesiaAdmin");
		if (rus != null) {
			for (RolUsuario ru : rus) {
				if (ru.getRol() != null && ru.getRol().getNombre() != null
						&& ru.getRol().getNombre().endsWith("IglesiaAdmin")) {
					rolUsuarioFacade.delete(ru);
				}
			}
		}
		return UsuarioDTO.fromEntity(admin);
	}

	/** Devuelve el DTO de un usuario por id, o null si no existe. */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public UsuarioDTO obtenerDTOPorId(Integer id) {
		if (id == null) {
			return null;
		}
		// El contexto de sesi\u00f3n necesita la iglesia asignada. La b\u00fasqueda
		// gen\u00e9rica
		// no inicializa esta relaci\u00f3n de forma expl\u00edcita y pod\u00eda hacer
		// que un
		// SITEC-IglesiaAdmin pareciera no tener iglesia aunque tb_usuario.igl_id
		// exista.
		return UsuarioDTO.fromEntity(usuarioFacade.findByIdIncluyendoInactivos(id));
	}

	/**
	 * Recupera solamente el contexto propio de un administrador de iglesia. El
	 * usuario se deriva del principal Elytron, por lo que el cliente no puede
	 * sustituir un identificador para consultar otra asignaci\u00f3n.
	 */
	@RolesAllowed("SITEC-IglesiaAdmin")
	public UsuarioDTO obtenerContextoIglesiaUsuarioAutenticado() {
		return UsuarioDTO.fromEntity(obtenerUsuarioIglesiaAdminAutenticado());
	}

	/**
	 * Devuelve la cuenta activa del IglesiaAdmin que invoca el EJB. No recibe
	 * username ni id, por lo que no permite consultar cuentas ajenas.
	 */
	@RolesAllowed("SITEC-IglesiaAdmin")
	public Usuario obtenerUsuarioIglesiaAdminAutenticado() {
		if (sessionContext == null || sessionContext.getCallerPrincipal() == null) {
			return null;
		}
		String username = sessionContext.getCallerPrincipal().getName();
		if (username == null || username.isBlank()) {
			return null;
		}
		return usuarioFacade.findByUsuarioName(username);
	}

	/**
	 * Consulta puntual usada al preparar asignaciones; incluye cuentas dadas de
	 * baja.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({"iglesias", "asignacionUsuarios"})
	public UsuarioDTO obtenerUsuarioPorPersonaIncluyendoInactivos(Integer personaId) {
		if (personaId == null) {
			return null;
		}
		return UsuarioDTO.fromEntity(usuarioFacade.findByPersonaIdIncluyendoInactivos(personaId));
	}

	/**
	 * Borra (soft-delete) un usuario por id. Devuelve el DTO en su estado
	 * post-borrado, o null si no existía.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public UsuarioDTO eliminarPorId(Integer id) {
		if (id == null) {
			return null;
		}
		Usuario u = usuarioFacade.find(id);
		if (u == null) {
			return null;
		}
		// La eliminación es lógica. Se libera la iglesia en esta misma
		// transacción y se inactivan los roles para no conservar permisos ni
		// bloquear una futura asignación de otro IglesiaAdmin.
		u.setIglesia(null);
		desactivarRoles(u);
		return UsuarioDTO.fromEntity(usuarioFacade.delete(u));
	}

	/**
	 * Reactiva una cuenta eliminada lógicamente y el rol elegido por el
	 * administrador. No se inserta ningún registro ni se restauran roles distintos
	 * al seleccionado.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public UsuarioDTO reactivarPorId(Integer usuarioId, Integer rolUsuarioId, Integer iglesiaId) {
		if (usuarioId == null || rolUsuarioId == null) {
			throw new NegocioException("No se pudo determinar el usuario y rol a reactivar.");
		}
		Usuario usuario = usuarioFacade.findByIdIncluyendoInactivos(usuarioId);
		if (usuario == null || Boolean.TRUE.equals(usuario.getEstado())) {
			throw new NegocioException("El usuario no está dado de baja o ya fue reactivado.");
		}

		RolUsuario relacionSeleccionada = null;
		for (RolUsuario relacion : rolUsuarioFacade.findByUsuarioIdIncluyendoInactivos(usuarioId)) {
			if (rolUsuarioId.equals(relacion.getId())) {
				relacionSeleccionada = relacion;
				break;
			}
		}
		if (relacionSeleccionada == null || relacionSeleccionada.getRol() == null
				|| !Boolean.TRUE.equals(relacionSeleccionada.getRol().getEstado())) {
			throw new NegocioException("El rol seleccionado ya no está disponible para reactivar el usuario.");
		}

		// Un IglesiaAdmin dado de baja no conserva iglesia. Al reactivarlo debe
		// tomar una iglesia disponible, validada antes de habilitar cuenta/rol.
		Iglesia iglesia = resolverIglesiaParaRol(iglesiaId, relacionSeleccionada.getRol(), usuarioId);
		usuario.setIglesia(iglesia);
		usuario.setEstado(true);
		usuarioFacade.edit(usuario);
		relacionSeleccionada.setEstado(true);
		rolUsuarioFacade.edit(relacionSeleccionada);

		UsuarioDTO reactivado = UsuarioDTO.fromEntity(usuario);
		reactivado.setReactivado(true);
		return reactivado;
	}

	/**
	 * Lista usuarios distintos vinculados a cualquiera de los roles dados, mapeados
	 * a DTO. Se apoya en {@code RolUsuarioService} pero retorna directamente DTOs
	 * para que el controller no toque entidades.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public List<UsuarioDTO> listarDTOPorRoles(List<Rol> roles) {
		List<UsuarioDTO> resultado = new ArrayList<>();
		if (roles == null || roles.isEmpty()) {
			return resultado;
		}
		List<RolUsuario> rolesUsuarios = rolUsuarioFacade.getRolesUsuariosActivos(roles);
		if (rolesUsuarios == null) {
			return resultado;
		}
		for (RolUsuario ru : rolesUsuarios) {
			Usuario u = ru.getUsuario();
			if (u != null) {
				UsuarioDTO dto = UsuarioDTO.fromEntity(u);
				if (!resultado.contains(dto)) {
					resultado.add(dto);
				}
			}
		}
		return resultado;
	}

	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public boolean actualizarUsuarioConRol(Usuario usuarioActualizado, RolUsuario rolUsuarioActual, Rol nuevoRol) {
		if (usuarioActualizado == null || usuarioActualizado.getId() == null || rolUsuarioActual == null
				|| nuevoRol == null) {
			return false;
		}
		Usuario actual = usuarioFacade.find(usuarioActualizado.getId());
		boolean correoCambio = actual != null
				&& !java.util.Objects.equals(actual.getCorreo(), usuarioActualizado.getCorreo());
		boolean rolCambio = rolUsuarioActual.getRol() == null
				|| !rolUsuarioActual.getRol().getId().equals(nuevoRol.getId());
		boolean iglesiaCambio = actual != null
				&& !java.util.Objects.equals(actual.getIglesia() != null ? actual.getIglesia().getId() : null,
						usuarioActualizado.getIglesia() != null ? usuarioActualizado.getIglesia().getId() : null);
		if (!correoCambio && !rolCambio && !iglesiaCambio) {
			return false;
		}
		UsuarioDTO dto = UsuarioDTO.fromEntity(usuarioActualizado);
		actualizarUsuarioDesdeDTO(dto, rolUsuarioActual, nuevoRol);
		return true;
	}

	private void validarDatosCreacion(UsuarioDTO dto, Rol rol) {
		if (dto == null || rol == null || rol.getId() == null) {
			throw new NegocioException("Debe seleccionar un rol para el usuario.");
		}
		if (dto.getUsername() == null || dto.getUsername().isBlank() || dto.getPersonaDocumento() == null
				|| dto.getPersonaDocumento().isBlank() || dto.getPersonaNombres() == null
				|| dto.getPersonaNombres().isBlank()) {
			throw new NegocioException("Cédula, nombres y usuario son obligatorios.");
		}
		// La misma regla del ingreso: una cuenta fuera de ella no podría iniciar sesión.
		if (!FormatoUsuario.valido(dto.getUsername().trim())) {
			throw new NegocioException(Constantes.getMensaje("form.usuarios.msg.username.formato"));
		}
	}

	private Persona resolverPersona(UsuarioDTO dto) {
		Persona persona = dto.getPersonaId() != null ? personaFacade.find(dto.getPersonaId()) : null;
		if (persona != null && !dto.getPersonaDocumento().equals(persona.getDocumento())) {
			throw new NegocioException("La cédula no coincide con la persona seleccionada.");
		}
		if (persona == null) {
			persona = personaFacade.finByPersonaDocument(dto.getPersonaDocumento());
		}
		if (persona == null) {
			persona = new Persona();
			persona.setDocumento(dto.getPersonaDocumento());
			persona.setNombres(dto.getPersonaNombres());
			persona.setApellidos(dto.getPersonaApellidos());
			persona.setEstado(true);
		}
		return persona;
	}

	private Persona persistirPersonaSiNecesario(Persona persona) {
		return persona.getId() == null ? personaFacade.create(persona) : persona;
	}

	/**
	 * Enlace de un solo uso para que la persona defina su primera clave. Devuelve null si la cuenta
	 * ya tiene una clave propia: en ese caso no se toca.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios", "asignacionUsuarios", "iglesias", "autoridades", "mjrv" })
	public SolicitudRecuperacionClave emitirEnlaceInicial(Integer usuarioId) {
		Usuario usuario = usuarioActivo(usuarioId);
		return Boolean.TRUE.equals(usuario.getPermanente()) ? null : emitirEnlaceAcceso(usuario);
	}

	/**
	 * Restablecimiento administrativo: emite un enlace nuevo, que anula el anterior. Quien ya tiene clave
	 * propia la conserva hasta definir otra; si aún no la cambió (clave inicial), deja de servir ahora.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	@ec.com.antenasur.security.menu.AccesoPagina({ "usuarios" })
	public SolicitudRecuperacionClave emitirEnlaceRestablecimiento(Integer usuarioId) {
		return emitirEnlaceAcceso(usuarioActivo(usuarioId));
	}

	private Usuario usuarioActivo(Integer usuarioId) {
		Usuario usuario = usuarioId != null ? usuarioFacade.find(usuarioId) : null;
		if (usuario == null || !Boolean.TRUE.equals(usuario.getEstado())) {
			throw new NegocioException(Constantes.getMensaje("form.usuarios.msg.no.disponible"));
		}
		return usuario;
	}

	private SolicitudRecuperacionClave emitirEnlaceAcceso(Usuario usuario) {
		String token = generarTokenRecuperacion();
		usuario.setLink(hashTokenRecuperacion(token));
		usuario.setUsuarioFechaExpira(Timestamp.from(Instant.now().plus(VIGENCIA_ACCESO)));
		usuario.setContraseniaTemp(null);
		if (!Boolean.TRUE.equals(usuario.getPermanente())) {
			usuario.setContrasenia(claveInutilizable());
		}
		return new SolicitudRecuperacionClave(usuarioFacade.edit(usuario), token);
	}

	/** Hash de un valor aleatorio que no se guarda ni se muestra: con él no se puede ingresar. */
	private String claveInutilizable() {
		return passwordService.hashBcrypt(generarTokenRecuperacion());
	}

	private String normalizarCorreoObligatorio(String correo) {
		if (correo == null || correo.isBlank()) {
			throw new NegocioException("usuarios.mensaje.correo.requerido");
		}
		String normalizado = correo.trim().toLowerCase(java.util.Locale.ROOT);
		if (!normalizado.matches("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$")) {
			throw new NegocioException("usuarios.mensaje.correo.invalido");
		}
		return normalizado;
	}

	private Iglesia resolverIglesiaParaRol(Integer iglesiaId, Rol rol, Integer usuarioId) {
		boolean requiereIglesia = rol != null && rol.getNombre() != null
				&& rol.getNombre().endsWith(Constantes.getRolIglesiaAdmin());
		if (!requiereIglesia) {
			return null;
		}
		if (iglesiaId == null) {
			throw new NegocioException("Debe seleccionar una iglesia para el rol IglesiaAdmin.");
		}
		// El bloqueo de la iglesia serializa la comprobación y la asignación
		// frente a otras altas, cambios de rol o reactivaciones concurrentes.
		Iglesia iglesia = iglesiaFacade.findForAdminAssignment(iglesiaId);
		if (iglesia == null) {
			throw new NegocioException("La iglesia seleccionada no está disponible.");
		}
		Usuario adminActual = usuarioFacade.findAdminByIglesiaId(iglesiaId);
		if (adminActual != null && (usuarioId == null || !adminActual.getId().equals(usuarioId))) {
			throw new NegocioException("La iglesia seleccionada ya tiene un usuario administrador activo.");
		}
		return iglesia;
	}

	private void validarPersonaDeCuentaExistente(Usuario existente, String documento) {
		if (existente.getPersonsa() != null && existente.getPersonsa().getDocumento() != null
				&& !existente.getPersonsa().getDocumento().equals(documento)) {
			throw new NegocioException("El usuario eliminado pertenece a otra persona y no puede reutilizarse.");
		}
	}

	private void desactivarRoles(Usuario usuario) {
		for (RolUsuario relacion : rolUsuarioFacade.findByUsuarioIdIncluyendoInactivos(usuario.getId())) {
			if (Boolean.TRUE.equals(relacion.getEstado())) {
				rolUsuarioFacade.delete(relacion);
			}
		}
	}

	private void activarSoloRolSeleccionado(Usuario usuario, Rol rol) {
		desactivarRoles(usuario);
		asegurarRolActivo(usuario, rol);
	}

	private void asegurarRolActivo(Usuario usuario, Rol rol) {
		RolUsuario relacion = buscarRelacionPorRol(usuario.getId(), rol.getId());
		if (relacion == null) {
			relacion = new RolUsuario();
			relacion.setUsuario(usuario);
			relacion.setRol(rol);
			relacion.setEstado(true);
			rolUsuarioFacade.create(relacion);
		} else if (!Boolean.TRUE.equals(relacion.getEstado())) {
			relacion.setEstado(true);
			rolUsuarioFacade.edit(relacion);
		}
	}

	private RolUsuario buscarRelacionPorRol(Integer usuarioId, Integer rolId) {
		for (RolUsuario relacion : rolUsuarioFacade.findByUsuarioIdIncluyendoInactivos(usuarioId)) {
			if (relacion.getRol() != null && rolId.equals(relacion.getRol().getId())) {
				return relacion;
			}
		}
		return null;
	}

	/**
	 * Resuelve un usuario por nombre + prefijo de roles, cargando además su persona
	 * asociada y los nombres de rol. No autentica contra credenciales — solo
	 * construye el contexto de identidad. La autenticación contra credenciales
	 * sigue siendo responsabilidad del contenedor (request.login).
	 *
	 * @param userName     nombre de usuario
	 * @param prefijoRoles prefijo para filtrar roles del aplicativo (ej. "SITEC_");
	 *                     si es null, devuelve un AuthDataDTO sin roles
	 * @return AuthDataDTO con usuario y roles; nunca null
	 */
	/**
	 * Inicia una recuperación con token opaco; la contraseña vigente no se
	 * modifica.
	 */
	@jakarta.annotation.security.PermitAll
	public SolicitudRecuperacionClave iniciarRecuperacionClave(String username, String correo) {
		if (username == null || username.isBlank() || correo == null || correo.isBlank())
			return null;
		Usuario usuario = usuarioFacade.findUsuarioByRucOrMail(username.trim(), correo.trim());
		if (usuario == null)
			return null;

		String token = generarTokenRecuperacion();
		usuario.setLink(hashTokenRecuperacion(token));
		usuario.setUsuarioFechaExpira(Timestamp.from(Instant.now().plus(VIGENCIA_RECUPERACION)));
		usuario.setContraseniaTemp(null);
		usuarioFacade.edit(usuario);
		return new SolicitudRecuperacionClave(usuario, token);
	}

	/**
	 * Consume un enlace de recuperación válido y registra la nueva clave BCrypt.
	 */
	@jakarta.annotation.security.PermitAll
	public boolean restablecerConToken(String token, String claveNueva) {
		if (token == null || token.isBlank() || claveNueva == null || claveNueva.isBlank())
			return false;
		Usuario usuario = usuarioFacade.findUsuarioPorHashRecuperacion(hashTokenRecuperacion(token));
		if (usuario == null)
			return false;
		// Misma regla que en el cambio autenticado: no se admite volver a fijar la
		// clave que ya esta vigente.
		if (passwordService.verifyBcrypt(claveNueva, usuario.getContrasenia()))
			throw new NegocioException(Constantes.getMensaje("form.cambioClave.msg.reutilizada"));
		boolean restablecida = usuarioFacade.consumirTokenRecuperacion(usuario.getId(), hashTokenRecuperacion(token),
				passwordService.hashBcrypt(claveNueva));
		if (restablecida)
			revocarSesionesMoviles(usuario.getId());
		return restablecida;
	}

	/**
	 * Verifica la clave vigente antes de permitir un cambio dentro de una sesión
	 * autenticada.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	public UsuarioDTO cambiarContraseniaAutenticada(Integer usuarioId, String username, String claveActual,
			String claveNueva) {
		if (sessionContext == null || sessionContext.getCallerPrincipal() == null
				|| sessionContext.isCallerInRole(ConfiguracionQr.MARCADOR)
				|| sessionContext.getCallerPrincipal().getName().startsWith(ConfiguracionQr.PREFIJO)
				|| !sessionContext.getCallerPrincipal().getName().equals(username))
			return null;
		if (usuarioId == null || username == null || username.isBlank() || claveActual == null || claveNueva == null)
			return null;
		Usuario usuario = usuarioFacade.find(usuarioId);
		if (usuario == null || !Boolean.TRUE.equals(usuario.getEstado()) || !username.equals(usuario.getUsername())
				|| !passwordService.verifyBcrypt(claveActual, usuario.getContrasenia()))
			return null;
		// La nueva clave no puede ser la que ya está vigente: si no, el cambio
		// obligatorio se resolveria repitiendo la misma credencial.
		if (passwordService.verifyBcrypt(claveNueva, usuario.getContrasenia()))
			throw new NegocioException(Constantes.getMensaje("form.cambioClave.msg.reutilizada"));
		usuario.setContrasenia(passwordService.hashBcrypt(claveNueva));
		usuario.setContraseniaTemp(null);
		usuario.setPermanente(true);
		UsuarioDTO actualizado = UsuarioDTO.fromEntity(usuarioFacade.edit(usuario));
		revocarSesionesMoviles(usuario.getId());
		return actualizado;
	}

	/**
	 * Una clave nueva invalida las sesiones de la App móvil abiertas con la anterior
	 * (docs/api-movil.md). El endpoint de la App entrega luego su propia sesión nueva.
	 */
	private void revocarSesionesMoviles(Integer usuarioId) {
		sesionMovilFacade.revocarPorUsuario(usuarioId, Instant.now(), SesionMovilService.MOTIVO_CAMBIO_CLAVE);
	}

	private String generarTokenRecuperacion() {
		byte[] bytes = new byte[32];
		RECUPERACION_RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private String hashTokenRecuperacion(String token) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256")
					.digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 no disponible", e);
		}
	}

	public record SolicitudRecuperacionClave(Usuario usuario, String token) {
	}

	/**
	 * Construye el contexto de la identidad que Elytron acaba de autenticar. Es una
	 * lectura necesaria para todos los perfiles TEC, pero no admite consultar el
	 * contexto de otro usuario mediante un parámetro manipulado.
	 */
	@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
	public AuthDataDTO cargarContextoUsuarioAutenticado(String userName, String prefijoRoles) {
		AuthDataDTO data = new AuthDataDTO();
		if (userName == null || userName.isEmpty()) {
			return data;
		}
		if (sessionContext == null || sessionContext.getCallerPrincipal() == null) {
			return data;
		}
		String principal = sessionContext.getCallerPrincipal().getName();
		boolean identidadNormal = userName.equals(principal);
		// El canje QR usa una identidad efímera TECQR:<usuario>. Solo se
		// acepta para su propio usuario y con ambos roles que acreditan el
		// alcance de mesa; no abre la lectura de contexto a otros principales.
		boolean identidadQrValida = (ConfiguracionQr.PREFIJO + userName).equals(principal)
				&& sessionContext.isCallerInRole(ConfiguracionQr.MARCADOR)
				&& sessionContext.isCallerInRole(ConfiguracionQr.ROL);
		if (!identidadNormal && !identidadQrValida) {
			return data;
		}

		if (prefijoRoles != null) {
			List<RolUsuario> roles = rolUsuarioFacade.findByUserNameAndRoleName2(userName, prefijoRoles + "%");
			if (roles != null) {
				List<RolUsuarioDTO> rolesDTO = new ArrayList<>();
				List<String> nombres = new ArrayList<>();
				for (RolUsuario ru : roles) {
					rolesDTO.add(RolUsuarioDTO.fromEntity(ru));
					if (ru.getRol() != null) {
						nombres.add(ru.getRol().getNombre());
					}
				}
				data.setRolesUsuario(rolesDTO);
				data.setNombresRoles(nombres);
			}
		}

		// findByUsuarioName ahora trae u.personsa via JOIN FETCH, así que la
		// persona se mapea en una sola query (antes se hacían 2 round-trips).
		Usuario usuario = usuarioFacade.findByUsuarioName(userName);
		data.setUsuario(UsuarioDTO.fromEntity(usuario));
		return data;
	}
}
