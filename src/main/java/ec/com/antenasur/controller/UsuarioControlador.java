package ec.com.antenasur.controller;

import java.io.IOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.primefaces.PrimeFaces;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.inject.Model;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.bean.ProcesoBean;
import ec.com.antenasur.dto.IglesiaDTO;
import ec.com.antenasur.dto.FiltroUsuarioDTO;
import ec.com.antenasur.dto.RolUsuarioDTO;
import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.model.Persona;
import ec.com.antenasur.model.Rol;
import ec.com.antenasur.model.RolUsuario;
import ec.com.antenasur.service.IglesiaPersonaService;
import ec.com.antenasur.service.IglesiaService;
import ec.com.antenasur.model.Iglesia;
import ec.com.antenasur.service.PersonaService;
import ec.com.antenasur.service.RolService;
import ec.com.antenasur.service.RolUsuarioService;
import ec.com.antenasur.service.UsuarioService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import org.primefaces.model.FilterMeta;
import org.primefaces.model.LazyDataModel;
import ec.com.antenasur.util.ModeloLazy;
import org.primefaces.model.SortMeta;

@Named(value = "usuarioControlador")
@ViewScoped
@Model
public class UsuarioControlador implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private NotificadorAcceso notificadorAcceso;

    @Inject
    @Setter
    @Getter
    private ProcesoBean procesoBean;

    @Inject
    UsuarioService usuarioService;

    @Inject
    RolUsuarioService rolUsuarioService;

    @Inject
    PersonaService personaService;

    @Inject
    RolService rolService;

    @Inject
    IglesiaService iglesiaService;

    @Inject
    IglesiaPersonaService iglesiaPersonaService;

    @Setter
    @Getter
    private List<UsuarioDTO> listaUsuarios, listaUsuariosSeleccionado;

    @Setter
    @Getter
    private List<RolUsuarioDTO> listaRolUsuarios, listaRUsSeleccionado;

    @Setter
    @Getter
    private List<Rol> listaRoles, listaRolesSeleccionado;

    @Setter
    @Getter
    private List<IglesiaDTO> listaIglesias;

    @Setter
    @Getter
    private Rol rolSeleccionado;

    @Setter
    @Getter
    private UsuarioDTO usuarioSeleccionado;

    @Setter
    @Getter
    private RolUsuarioDTO rolUsuarioSeleccionado;

    @Setter
    @Getter
    private RolUsuarioDTO rolUsuarioParaReactivacion;

    @Setter
    @Getter
    private Integer iglesiaReactivacionId;

    @Setter
    @Getter
    private String enlaceManual;

    @Getter
    private String enlaceManualUsuario;

    @Setter
    @Getter
    private Boolean esUsuarioNuevo = false;

    @Getter
    private FiltroUsuarioDTO filtroUsuarios;

    @Getter
    private LazyDataModel<RolUsuarioDTO> usuariosLazy;

    @Getter
    private boolean busquedaUsuariosEjecutada;

    @Setter
    @Getter
    private int primerRegistroUsuarios;

    public UsuarioControlador() {
    }

    @PostConstruct
    private void init() {
        filtroUsuarios = new FiltroUsuarioDTO();
        inicializarModeloUsuarios();
        cargarCatalogos();
    }

    private void cargarCatalogos() {
        listaRoles = rolService.getRolesAplicativoSeleccion();
        if (listaRoles == null) {
            listaRoles = Collections.emptyList();
        }
        rolSeleccionado = new Rol();
        listaIglesias = iglesiaService.listarDTOs();
    }

    private void inicializarModeloUsuarios() {
        usuariosLazy = new ModeloLazy<>() {
            private static final long serialVersionUID = 1L;

            @Override
            public int count(Map<String, FilterMeta> filterBy) {
                return busquedaUsuariosEjecutada ? rolUsuarioService.contarUsuarios(filtroUsuarios) : 0;
            }

            @Override
            public List<RolUsuarioDTO> load(int first, int pageSize, Map<String, SortMeta> sortBy,
                    Map<String, FilterMeta> filterBy) {
                if (!busquedaUsuariosEjecutada) {
                    return Collections.emptyList();
                }
                return rolUsuarioService.buscarUsuarios(filtroUsuarios, first, pageSize);
            }
        };
    }

    /** Ejecuta una consulta paginada; no se carga ningún usuario antes de esta acción. */
    public void buscarUsuarios() {
        primerRegistroUsuarios = 0;
        busquedaUsuariosEjecutada = true;
    }

    /** Limpia los criterios y deja la tabla sin resultados hasta una nueva búsqueda. */
    public void limpiarBusquedaUsuarios() {
        filtroUsuarios = new FiltroUsuarioDTO();
        primerRegistroUsuarios = 0;
        busquedaUsuariosEjecutada = false;
    }

    /**
     * Indica si el rol actualmente seleccionado en el formulario corresponde
     * al perfil "IglesiaAdmin", para que la vista muestre/exija el dropdown
     * de iglesia. Compara contra el nombre del rol (con prefijo SITEC-).
     */
    /**
     * Listener del dropdown de rol: resuelve la entity completa a partir del
     * id seleccionado para que {@link #isRolRequiereIglesia()} pueda consultar
     * el nombre. Sin esto, value="#{...rolSeleccionado.id}" solo asignaría
     * el id y el nombre quedaría vacío.
     */
    public void cargarRolSeleccionado() {
        if (rolSeleccionado != null && rolSeleccionado.getId() != null) {
            this.rolSeleccionado = rolService.find(rolSeleccionado.getId());
        }
    }

    public boolean isRolRequiereIglesia() {
        if (rolSeleccionado == null || rolSeleccionado.getNombre() == null) {
            return false;
        }
        return rolSeleccionado.getNombre().endsWith(Constantes.getRolIglesiaAdmin());
    }

    public void eliminarUsuario(UsuarioDTO usuario) throws RuntimeException, IOException {
        if (usuario == null || usuario.getId() == null) {
            return;
        }
        try {
            UsuarioDTO eliminado = usuarioService.eliminarPorId(usuario.getId());
            if (eliminado != null) {
                cargarCatalogos();
                JsfUtil.addInfoMessage(eliminado.getUsername() + ", DESACTIVADO");
            } else {
                JsfUtil.addWarningMessage("No fue posible desactivar el usuario.");
            }
        } catch (Exception e) {
            JsfUtil.addErrorMessage("No fue posible desactivar el usuario.");
        }
    }

    /** Envía un enlace de un solo uso para definir la clave; si el correo no sale, lo muestra para entregarlo. */
    public void enviarEnlaceAcceso(UsuarioDTO usuario) {
        if (usuario == null || usuario.getId() == null) {
            JsfUtil.addWarningMessage("No fue posible determinar el usuario.");
            return;
        }
        try {
            informarEnvio(usuario, notificadorAcceso.restablecer(usuario.getId(), usuario.getUsername(),
                    usuario.getCorreo(), usuario.getPersonaNombres()));
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            JsfUtil.addErrorMessageFromBundle("form.usuarios.msg.enlace.error");
        }
    }

    private void informarEnvio(UsuarioDTO usuario, NotificadorAcceso.Resultado resultado) {
        if (resultado.enviado()) {
            JsfUtil.addSuccessMessageFromBundle("acceso.correo.enviado", usuario.getCorreo());
        } else if (resultado.enlace() == null) {
            JsfUtil.addWarningMessageFromBundle("form.usuarios.msg.correo.no.enviado");
        } else {
            enlaceManual = resultado.enlace();
            enlaceManualUsuario = usuario.getUsername();
            PrimeFaces.current().ajax().update("frmUsuarios:pnlEnlaceAcceso");
            PrimeFaces.current().executeScript("PF('dlgEnlaceAcceso').show()");
        }
        boolean sinCorreo = usuario.getCorreo() == null || usuario.getCorreo().isBlank();
        try {
            procesoBean.registraActividad(resultado.enviado()
                    ? "ENVIA CORREO REGISTRO USUARIO: " + usuario.getUsername()
                    : "NOTIFICACIÓN DE REGISTRO NO ENVIADA: " + (sinCorreo ? "usuario sin correo " : "fallo del correo ")
                            + usuario.getUsername());
        } catch (Exception ignored) { /* la bitácora no interrumpe el envío */ }
    }

    /** El enlace da acceso a la cuenta: no se conserva al cerrar el diálogo. */
    public void descartarEnlace() {
        enlaceManual = null;
        enlaceManualUsuario = null;
    }

    /** Prepara la reactivación sin habilitar la cuenta todavía. */
    public void prepararReactivacion(RolUsuarioDTO rolUsuario) {
        if (rolUsuario == null || rolUsuario.getId() == null || rolUsuario.getUsuario() == null) {
            return;
        }
        rolUsuarioParaReactivacion = rolUsuario;
        iglesiaReactivacionId = null;
    }

    public boolean isRolReactivacionRequiereIglesia() {
        return rolUsuarioParaReactivacion != null
                && rolUsuarioParaReactivacion.getRol() != null
                && rolUsuarioParaReactivacion.getRol().getNombre() != null
                && rolUsuarioParaReactivacion.getRol().getNombre()
                        .endsWith(Constantes.getRolIglesiaAdmin());
    }

    public void confirmarReactivacion() {
        if (rolUsuarioParaReactivacion == null || rolUsuarioParaReactivacion.getId() == null
                || rolUsuarioParaReactivacion.getUsuario() == null) {
            JsfUtil.addErrorMessage("No fue posible determinar el usuario a reactivar.");
            FacesContext.getCurrentInstance().validationFailed();
            return;
        }
        try {
            UsuarioDTO reactivado = usuarioService.reactivarPorId(
                    rolUsuarioParaReactivacion.getUsuario().getId(),
                    rolUsuarioParaReactivacion.getId(), iglesiaReactivacionId);
            cargarCatalogos();
            JsfUtil.addSuccessMessage(reactivado.getUsername() + ", REACTIVADO");
            rolUsuarioParaReactivacion = null;
            iglesiaReactivacionId = null;
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            FacesContext.getCurrentInstance().validationFailed();
        } catch (Exception e) {
            JsfUtil.addErrorMessage("No fue posible reactivar el usuario.");
            FacesContext.getCurrentInstance().validationFailed();
        }
    }

    public void actualizarUsuario() throws RuntimeException, IOException {
        if (usuarioSeleccionado == null || rolSeleccionado == null || rolSeleccionado.getId() == null) {
            JsfUtil.addErrorMessage("Debe seleccionar un rol para el usuario.");
            FacesContext.getCurrentInstance().validationFailed();
            return;
        }
        if (isRolRequiereIglesia()
                && usuarioSeleccionado.getIglesiaId() == null) {
            JsfUtil.addErrorMessage("Debe seleccionar una iglesia para el rol IglesiaAdmin");
            FacesContext.getCurrentInstance().validationFailed();
            return;
        }
        if (!isRolRequiereIglesia()) {
            // Otros roles no llevan iglesia: limpiamos por si quedó del cambio.
            usuarioSeleccionado.setIglesiaId(null);
        }
        try {
            if (esUsuarioNuevo) {
                UsuarioDTO creado = usuarioService.crearUsuarioDesdeDTO(usuarioSeleccionado, rolSeleccionado);
                if (creado == null) {
                    JsfUtil.addErrorMessage("No fue posible registrar el usuario.");
                    FacesContext.getCurrentInstance().validationFailed();
                    return;
                }
                this.usuarioSeleccionado = creado;
                boolean reactivado = Boolean.TRUE.equals(creado.getReactivado());
                JsfUtil.addSuccessMessage(reactivado
                        ? "Usuario reactivado correctamente."
                        : "Usuario registrado correctamente.");
                advertirSiNombreAccesoNoEsLaCedula(creado);
                enviarCorreoCreacionUser();
                cargarCatalogos();
                esUsuarioNuevo = false;
            } else {
                Rol rolPersistido = rolService.find(rolSeleccionado.getId());
                RolUsuario rolUsuarioActual = rolUsuarioSeleccionado != null && rolUsuarioSeleccionado.getId() != null
                        ? rolUsuarioService.find(rolUsuarioSeleccionado.getId()) : null;
                UsuarioDTO actualizado = usuarioService.actualizarUsuarioDesdeDTO(
                        usuarioSeleccionado, rolUsuarioActual, rolPersistido);
                this.usuarioSeleccionado = actualizado;
                cargarCatalogos();
                JsfUtil.addInfoMessage(actualizado.getUsername() + ", ACTUALIZADO");
                advertirSiNombreAccesoNoEsLaCedula(actualizado);
                if (actualizado.isCorreoEsCedula()) {
                    JsfUtil.addWarningMessageFromBundle("acceso.correo.esCedula", actualizado.getCorreo());
                }
            }
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            FacesContext.getCurrentInstance().validationFailed();
        } catch (Exception e) {
            JsfUtil.addErrorMessage("No fue posible guardar el usuario.");
            FacesContext.getCurrentInstance().validationFailed();
        }
    }

    /**
     * Alterna el estado permanente de la cuenta: exime del cambio obligatorio de
     * contraseña o vuelve a exigirlo. Es reversible, de modo que un clic por error se
     * deshace pulsando de nuevo.
     */
    public void alternarPermanente(UsuarioDTO usuario) {
        if (usuario == null || usuario.getId() == null) {
            JsfUtil.addWarningMessage("No fue posible determinar el usuario.");
            return;
        }
        boolean nuevoValor = !Boolean.TRUE.equals(usuario.getPermanente());
        try {
            UsuarioDTO actualizado = usuarioService.establecerPermanente(usuario.getId(), nuevoValor);
            JsfUtil.addSuccessMessageFromBundle(nuevoValor
                    ? "form.usuarios.msg.permanente.activado"
                    : "form.usuarios.msg.permanente.revertido", actualizado.getUsername());
            cargarCatalogos();
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            JsfUtil.addErrorMessageFromBundle("form.usuarios.msg.permanente.error");
        }
    }

    /**
     * Aviso no bloqueante: el nombre de acceso guardado no es el documento de la persona.
     * El guardado ya se realizó; solo se advierte que se ingresa con el
     * nombre de acceso y no con la cédula.
     */
    private void advertirSiNombreAccesoNoEsLaCedula(UsuarioDTO guardado) {
        if (guardado != null && Boolean.TRUE.equals(guardado.getUsuarioDistintoCedula())) {
            JsfUtil.addWarningMessageFromBundle("form.usuarios.msg.username.distinto.cedula",
                    guardado.getUsername(), guardado.getPersonaDocumento());
        }
    }

    public void crearNuevoUsuario() {
        esUsuarioNuevo = true;
        this.usuarioSeleccionado = new UsuarioDTO();
        this.rolSeleccionado = new Rol();
        this.rolUsuarioSeleccionado = null;
    }

    /**
     * Busca la cédula en la BD interna (tb_persona) e hidrata el formulario.
     * TEC no consulta ningún servicio externo: si la persona no existe en BD,
     * el usuario completa nombres/correo manualmente en el formulario.
     */
    public void blurEvent() {
        if (usuarioSeleccionado == null || usuarioSeleccionado.getPersonaDocumento() == null
                || usuarioSeleccionado.getPersonaDocumento().isEmpty()) {
            return;
        }
        String cedula = usuarioSeleccionado.getPersonaDocumento();

        Persona personaExistente = personaService.finByPersonaDocument(cedula);
        if (personaExistente == null) {
            usuarioSeleccionado.setUsername(cedula);
            usuarioSeleccionado.setPermanente(false);
            JsfUtil.addInfoMessage("Persona no encontrada. Complete los datos manualmente.");
            return;
        }

        // Hidrata el formulario con los datos de tb_persona y la iglesia a la
        // que pertenece (si la tiene en tb_iglesia_persona). El username
        // queda igual a la cédula.
        usuarioSeleccionado.setPersonaId(personaExistente.getId());
        usuarioSeleccionado.setPersonaNombres(personaExistente.getNombres());
        usuarioSeleccionado.setPersonaApellidos(personaExistente.getApellidos());
        usuarioSeleccionado.setPersonaDocumento(personaExistente.getDocumento());
        if (usuarioSeleccionado.getUsername() == null || usuarioSeleccionado.getUsername().isEmpty()) {
            usuarioSeleccionado.setUsername(personaExistente.getDocumento());
        }
        // Autogenerar correo si la persona no lo tiene. Si ya existe uno real, se conserva.
        if (usuarioSeleccionado.getCorreo() == null || usuarioSeleccionado.getCorreo().isEmpty()) {
            usuarioSeleccionado.setCorreo(personaExistente.getDocumento() + "@gmail.com");
        }
        usuarioSeleccionado.setPermanente(false);
        // Iglesia asociada vía tb_iglesia_persona (vínculo activo más reciente)
        Iglesia iglesia = iglesiaPersonaService.obtenerIglesiaDePersona(personaExistente.getId());
        if (iglesia != null) {
            usuarioSeleccionado.setIglesiaId(iglesia.getId());
            usuarioSeleccionado.setIglesiaNombre(iglesia.getNombre());
            JsfUtil.addInfoMessage("Persona encontrada — iglesia: " + iglesia.getNombre());
        } else {
            JsfUtil.addInfoMessage("Persona encontrada (sin iglesia asignada)");
        }
    }

    public void obtenerRolSeleccionado() {
        if (rolSeleccionado != null) {
            this.rolSeleccionado = rolService.find(rolSeleccionado.getId());
        }
    }

    /**
     * Prepara el formulario de edición con los datos del rolUsuario
     * seleccionado. Resuelve la entidad {@code Rol} a partir del id del DTO
     * para mantener compatibilidad con el service que requiere entity.
     */
    public void cargarParaEdicion(RolUsuarioDTO rolUs) {
        if (rolUs == null) {
            return;
        }
        this.rolUsuarioSeleccionado = rolUs;
        this.usuarioSeleccionado = usuarioService.obtenerDTOPorId(rolUs.getUsuario().getId());
        if (rolUs.getRol() != null && rolUs.getRol().getId() != null) {
            this.rolSeleccionado = rolService.find(rolUs.getRol().getId());
        }
        this.listaRoles = rolService.getRolesAplicativoSeleccion();
        this.esUsuarioNuevo = false;
    }

    public void obtenerDatosUsuarioSeleccionado() {
        if (usuarioSeleccionado != null && rolSeleccionado != null) {
            listaRUsSeleccionado = rolUsuarioService.listarDTOsPorUsername(usuarioSeleccionado.getUsername());
            if (listaRUsSeleccionado != null && !listaRUsSeleccionado.isEmpty()) {
                Integer rolId = listaRUsSeleccionado.get(0).getRol() != null
                        ? listaRUsSeleccionado.get(0).getRol().getId() : null;
                if (rolId != null) {
                    rolSeleccionado = rolService.find(rolId);
                }
                listaRoles = rolService.getRolesAplicativoSeleccion();
            }
        }
    }

    /** Nunca propaga: si el correo falla, el usuario ya quedó registrado y se muestra el enlace. */
    private void enviarCorreoCreacionUser() {
        try {
            informarEnvio(usuarioSeleccionado, notificadorAcceso.notificar(usuarioSeleccionado.getId(),
                    usuarioSeleccionado.getUsername(), usuarioSeleccionado.getCorreo(),
                    usuarioSeleccionado.getPersonaNombres(), "Creación de usuarios",
                    "<p>Su usuario del Sistema del Tribunal Electoral (TEC) est&aacute; habilitado.</p>"));
        } catch (Exception e) {
            JsfUtil.addWarningMessageFromBundle("form.usuarios.msg.correo.no.enviado");
        }
    }
}
