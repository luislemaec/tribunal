package ec.com.antenasur.controller;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import org.primefaces.PrimeFaces;

import ec.com.antenasur.enums.OperacionCronograma;
import ec.com.antenasur.bean.DocumentoBean;
import ec.com.antenasur.bean.LoginBean;
import ec.com.antenasur.itext.ReporteXLSX;
import ec.com.antenasur.dto.CronogramaFaseDTO;
import ec.com.antenasur.dto.DiagnosticoAsignacionAdministradorDTO;
import ec.com.antenasur.dto.IglesiaDTO;
import ec.com.antenasur.dto.IglesiaPersonaDTO;
import ec.com.antenasur.dto.ResultadoProvisionUsuarioDTO;
import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.tec.Documentos;
import ec.com.antenasur.service.GeograpService;
import ec.com.antenasur.service.AsignacionAdministradorIglesiaService;
import ec.com.antenasur.service.IglesiaService;
import ec.com.antenasur.service.IglesiaPersonaService;
import ec.com.antenasur.service.UsuarioService;
import ec.com.antenasur.service.tec.CronogramaService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Named
@ViewScoped
@Slf4j
public class IglesiaController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private NotificadorAcceso notificadorAcceso;

    @Inject
    private LoginBean loginBean;

    @Inject
    private DocumentoBean documentoBean;

    @Inject
    private IglesiaService iglesiaService;

    @Inject
    private ec.com.antenasur.service.IglesiaBajaService iglesiaBajaService;

    @Inject
    private UsuarioService usuarioService;

    @Inject
    private AsignacionAdministradorIglesiaService asignacionAdministradorIglesiaService;

    @Inject
    private IglesiaPersonaService iglesiaPersonaService;

    @Inject
    private GeograpService geograpService;

    @Inject
    private CronogramaService cronogramaService;

    @Setter
    @Getter
    private String prefijoRoles;

    @Setter
    @Getter
    private IglesiaDTO iglesiaSeleccionado;

    /** Revisiones de auditoría de la iglesia mostrada en el diálogo de historial. */
    @Getter
    private List<ec.com.antenasur.dto.IglesiaHistorialDTO> historialIglesia = Collections.emptyList();

    /** Iglesias eliminadas; se llena solo al abrir el panel y se libera al cerrarlo. */
    @Getter
    private List<ec.com.antenasur.dto.IglesiaEliminadaDTO> iglesiasEliminadas = Collections.emptyList();

    @Setter
    @Getter
    private ec.com.antenasur.dto.IglesiaEliminadaDTO iglesiaEliminadaSeleccionada;

    // â”€â”€ Provincias (cargadas al inicio, compartidas entre filtro y diálogo) â”€â”€
    @Setter
    @Getter
    private List<Geograp> provincias;

    // â”€â”€ Estado exclusivo del filtro geográfico (toolbar) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    @Setter
    @Getter
    private Integer provinciaFiltroId;

    /**
     * Provincia operativa del módulo (Chimborazo), el mismo identificador geográfico que
     * usan ActaEController, MesaController y RecintoController. Iglesias no ofrece filtro
     * de provincia: el listado, los cantones y los totales se limitan a ella.
     */
    static final int PROVINCIA_OPERATIVA_ID = 7;

    @Setter
    @Getter
    private List<Geograp> cantonesFiltro;

    @Setter
    @Getter
    private List<Geograp> parroquias;

    @Setter
    @Getter
    private Geograp parroquiaSeleccionado, cantonSeleccionado;

    @Setter
    @Getter
    private List<String> comunidadesFiltro;

    @Setter
    @Getter
    private String comunidadFiltro;

    private List<IglesiaDTO> listaIglesiasFiltroGeografico;

    @Setter
    @Getter
    private String estadoAdministradorFiltro = "TODAS";

    @Setter
    @Getter
    private IglesiaDTO iglesiaAdministradorSeleccionada;

    @Setter
    @Getter
    private List<IglesiaPersonaDTO> candidatosAdministrador = Collections.emptyList();

    @Setter
    @Getter
    private IglesiaPersonaDTO candidatoAdministrador;

    @Setter
    @Getter
    private DiagnosticoAsignacionAdministradorDTO diagnosticoAdministrador;

    @Setter
    @Getter
    private String correoAdministrador;

    @Setter
    @Getter
    private UsuarioDTO administradorActual;

    // â”€â”€ Estado exclusivo del diálogo Nueva / Editar â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    @Setter
    @Getter
    private Integer provinciaDialogoId;

    @Setter
    @Getter
    private List<Geograp> cantonesDialogo;

    /**
     * ID del cantón seleccionado dentro del diálogo. Se usa Integer puro (no
     * Geograp) para evitar ambigüedades del IntegerConverter de JSF al
     * renderizar el hidden select de p:selectOneMenu con filter="true".
     */
    @Setter
    @Getter
    private Integer cantonDialogoId;

    /** Parroquias cargadas dentro del diálogo — independientes de las del filtro. */
    @Setter
    @Getter
    private List<Geograp> parroquiasDialogo;

    @Setter
    @Getter
    private List<IglesiaDTO> listaIglesias, listaIglesiasSeleccionadas, listaIglesiasFiltrada;

    @Setter
    @Getter
    private Boolean esNuevoRegistro;

    @Setter
    @Getter
    private List<Documentos> documentos;

    @Getter
    private CronogramaFaseDTO faseVigente;

    /** Bloquea los botones Nueva / Editar cuando la fase activa no es INSCRIPCION_IGLESIAS. */
    @Getter
    private boolean puedeRegistrarIglesia;

    /** Habilita la asignaci\u00f3n de administradores solo en la fase correspondiente. */
    @Getter
    private boolean puedeAsignarAdministradores;

    /** Administrador o Tribunal registran iglesias aunque la fase vigente no lo habilite. */
    @Getter
    private boolean registroFueraDeFase;

    /** Administrador o Tribunal asignan administradores aunque la fase vigente no lo habilite. */
    @Getter
    private boolean asignacionFueraDeFase;

    /** [total, procesadas, porcentaje] para la barra de progreso de la fase activa. */
    @Getter
    private int[] progresoRegistro = {0, 0, 0};

    /** Controla si la iglesia en edición tiene RUC propio. Default true. */
    @Setter
    @Getter
    private boolean tieneRuc = true;

    /**
     * La iglesia en edición ya está en el padrón del proceso activo: el diálogo bloquea cantón y
     * parroquia (el servicio lo valida igualmente al guardar).
     */
    @Getter
    private boolean parroquiaBloqueadaPorPadron;

    @Getter
    private boolean restringidoAIglesia;

    @Getter
    private boolean tieneIglesiaAsignada;

    /**
     * Los botones "Sí, tiene RUC" / "No tiene RUC" solo se habilitan cuando
     * el campo igl_documento aún está vacío: iglesia nueva o iglesia existente
     * que todavía no tiene documento asignado.
     * Una vez asignado (RUC real o código genérico) el tipo queda bloqueado.
     */
    public boolean isRucToggleHabilitado() {
        if (iglesiaSeleccionado == null) return false;
        if (isPuedeEditarRucSiempre()) return true;
        String doc = iglesiaSeleccionado.getDocumento();
        return doc == null || doc.trim().isEmpty();
    }

    /** Tras guardar, el RUC queda bloqueado salvo para Superadministrador, Administrador y Tribunal. */
    public boolean isRucEditable() {
        return iglesiaSeleccionado != null
                && (iglesiaSeleccionado.getId() == null || isPuedeEditarRucSiempre());
    }

    public boolean isPuedeEditarRucSiempre() {
        return tieneAlgunRol("SITEC-Superadministrador", "SITEC-SuperAdministrador",
                "SITEC-Administrador", "SITEC-Tribunal");
    }

    @PostConstruct
    private void init() {
        try {
            parroquiaSeleccionado = new Geograp();
            cantonSeleccionado = new Geograp();
            cantonDialogoId = null;
            provinciaDialogoId = null;

            // Carga provincias dinámicamente usando el nodo 7 (provincia conocida)
            // como referencia para encontrar el padre (zona/país) de todas las provincias.
            Geograp provRef = geograpService.find(7);
            if (provRef != null && provRef.getGeograp() != null) {
                provincias = geograpService.findByFatherId(provRef.getGeograp().getId());
            }
            if (provincias == null) {
                provincias = Collections.emptyList();
            }

            restringidoAIglesia = esUsuarioIglesiaAdmin();
            if (restringidoAIglesia) {
                cargarIglesiaAsignada();
            } else {
                fijarProvinciaOperativa();
                aplicarResultadoFiltroGeografico(consultarSeleccionGeografica());
            }
            esNuevoRegistro = false;
            faseVigente = cronogramaService.getFaseVigenteDelProcesoActivo();
            // Política central: la fase vigente o la excepción de Administrador/Tribunal.
            puedeRegistrarIglesia = cronogramaService.permite(OperacionCronograma.REGISTRO_IGLESIAS);
            puedeAsignarAdministradores = cronogramaService.permite(OperacionCronograma.ASIGNACION_ADMINISTRADORES);
            registroFueraDeFase = puedeRegistrarIglesia && !cronogramaService.permiteRegistroIglesias();
            asignacionFueraDeFase = puedeAsignarAdministradores && !cronogramaService.permiteAsignacionUsuarios();
            if (!restringidoAIglesia && faseVigente != null) {
                progresoRegistro = iglesiaService.calcularProgresoRegistro(
                        faseVigente.getFechaInicio(), faseVigente.getFechaFin());
            } else {
                progresoRegistro = new int[]{0, 0, 0};
            }
        } catch (Exception e) {
            log.error("Error al inicializar IglesiaController", e);
        }
    }

    // â”€â”€ Filtro geográfico â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    /**
     * Filtro: cuando cambia la provincia carga los cantones correspondientes,
     * limpia cantón/parroquia y filtra la tabla por la provincia seleccionada.
     */
    public void obtieneCantonesFiltro() {
        if (restringidoAIglesia) {
            cargarIglesiaAsignada();
            return;
        }
        cantonesFiltro = null;
        cantonSeleccionado = new Geograp();
        parroquias = null;
        parroquiaSeleccionado = new Geograp();
        comunidadFiltro = null;

        if (provinciaFiltroId != null) {
            cantonesFiltro = geograpService.findByFatherId(provinciaFiltroId);
        }
        aplicarResultadoFiltroGeografico(consultarSeleccionGeografica());
    }

    /** Filtro: cuando cambia el cantón carga parroquias y filtra la tabla. */
    public void obtieneParroquias() {
        if (restringidoAIglesia) {
            cargarIglesiaAsignada();
            return;
        }
        parroquiaSeleccionado = new Geograp();
        comunidadFiltro = null;
        if (cantonSeleccionado != null && cantonSeleccionado.getId() != null) {
            cantonSeleccionado = geograpService.find(cantonSeleccionado.getId());
            parroquias = geograpService.findByFatherId(cantonSeleccionado.getId());
            aplicarResultadoFiltroGeografico(consultarSeleccionGeografica());
        } else {
            parroquias = null;
            obtieneCantonesFiltro();
        }
    }

    /**
     * Iglesias de la selección geográfica vigente (parroquia, cantón, provincia o
     * todas). Se usa al filtrar y al recargar tras guardar, eliminar, restaurar o
     * asignar administrador, para no perder el filtro que eligió el usuario.
     */
    private List<IglesiaDTO> consultarSeleccionGeografica() {
        if (parroquiaSeleccionado != null && parroquiaSeleccionado.getId() != null) {
            return iglesiaService.listarDTOsPorParroquia(parroquiaSeleccionado);
        }
        if (cantonSeleccionado != null && cantonSeleccionado.getId() != null) {
            return iglesiaService.listarDTOsPorParroquias(parroquias);
        }
        if (provinciaFiltroId != null) {
            return iglesiaService.listarDTOsPorParroquias(
                    geograpService.obtenerParroquiasDeCantones(cantonesFiltro));
        }
        return iglesiaService.listarDTOs();
    }

    public void obtieneIglesiasPorParroquia() {
        if (restringidoAIglesia) {
            cargarIglesiaAsignada();
            return;
        }
        comunidadFiltro = null;
        if (parroquiaSeleccionado != null && parroquiaSeleccionado.getId() != null) {
            parroquiaSeleccionado = geograpService.find(parroquiaSeleccionado.getId());
            aplicarResultadoFiltroGeografico(consultarSeleccionGeografica());
        } else {
            obtieneParroquias();
        }
    }

    public void obtieneIglesiasPorComunidad() {
        if (restringidoAIglesia) {
            cargarIglesiaAsignada();
            return;
        }
        aplicarFiltrosLocales();
    }

    public void cambiarFiltroEstadoAdministrador() {
        if (!restringidoAIglesia) {
            aplicarFiltrosLocales();
        }
    }

    /**
     * Comprueba si el usuario autenticado tiene alguno de los roles indicados, con los
     * roles que la sesión cargó de Elytron. Punto único para los indicadores de
     * visibilidad de esta pantalla.
     */
    private boolean tieneAlgunRol(String... roles) {
        if (loginBean == null || loginBean.getRoles() == null) {
            return false;
        }
        for (String rol : roles) {
            if (loginBean.getRoles().contains(rol)) {
                return true;
            }
        }
        return false;
    }

    public boolean isPuedeGestionarAdministradores() {
        return tieneAlgunRol("SITEC-Administrador", "SITEC-Tribunal");
    }

    /**
     * El número de miembros y el administrador de cada iglesia son información de
     * gestión: solo la ven Administrador, Tribunal y Técnico. Controla tanto las
     * columnas del listado como la columna de miembros del Excel exportado, para que
     * el dato no se obtenga por otra vía. El rol SITEC-Tecnico es el registrado en
     * tb_rol.
     */
    public boolean isPuedeVerMiembrosYAdministrador() {
        return tieneAlgunRol("SITEC-Administrador", "SITEC-Tribunal", "SITEC-Tecnico");
    }

    /**
     * La trazabilidad del registro (fechas de creación/actualización e historial
     * de auditoría) es información de control interno: solo la ve el
     * administrador del sistema.
     */
    public boolean isPuedeVerAuditoria() {
        return tieneAlgunRol("SITEC-Administrador");
    }

    /**
     * Las iglesias eliminadas y su restauración son competencia del Tribunal y
     * del administrador. La vista usa este indicador para mostrar la opción; la
     * autorización real la aplica {@link IglesiaBajaService}.
     */
    public boolean isPuedeGestionarEliminadas() {
        return tieneAlgunRol("SITEC-Administrador", "SITEC-Tribunal");
    }

    // ── Iglesias eliminadas: se consultan solo al abrir el panel ─────────────

    /**
     * Carga las iglesias eliminadas. Se invoca desde el botón «Ver eliminadas»:
     * ni esta lista ni sus miembros se consultan durante la carga inicial de la
     * pantalla.
     */
    public void abrirEliminadas() {
        iglesiasEliminadas = Collections.emptyList();
        if (!isPuedeGestionarEliminadas()) {
            JsfUtil.addErrorMessage("No tiene permisos para consultar iglesias eliminadas.");
            return;
        }
        try {
            iglesiasEliminadas = iglesiaBajaService.listarEliminadas();
        } catch (Exception e) {
            log.error("Error al listar iglesias eliminadas", e);
            JsfUtil.addErrorMessage("No se pudo cargar la lista de iglesias eliminadas.");
        }
    }

    /** Libera la lista al cerrar el panel para no retenerla en la sesión. */
    public void cerrarEliminadas() {
        iglesiasEliminadas = Collections.emptyList();
        iglesiaEliminadaSeleccionada = null;
    }

    /** Restaura la iglesia seleccionada junto con lo que su eliminación desactivó. */
    public void restaurarIglesia() {
        if (iglesiaEliminadaSeleccionada == null || iglesiaEliminadaSeleccionada.getId() == null) {
            return;
        }
        if (!isPuedeGestionarEliminadas()) {
            JsfUtil.addErrorMessage("No tiene permisos para restaurar iglesias.");
            return;
        }
        try {
            ec.com.antenasur.service.IglesiaBajaService.Resultado resultado = iglesiaBajaService
                    .restaurar(iglesiaEliminadaSeleccionada.getId());
            JsfUtil.addInfoMessage("Iglesia restaurada: " + resultado.iglesia() + ". Se reactivaron "
                    + resultado.membresias() + " miembro(s), " + resultado.personas() + " persona(s) y "
                    + resultado.usuarios() + " usuario(s).");
            if (resultado.tieneOmitidos()) {
                // Cada persona solo puede pertenecer a una iglesia activa: estos
                // miembros se dejaron como estaban, sin tocar su iglesia actual.
                JsfUtil.addWarningMessage(describirOmitidos(resultado.omitidos()));
            }
            iglesiaEliminadaSeleccionada = null;
            abrirEliminadas();
            refrescarLista();
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error al restaurar iglesia id={}", iglesiaEliminadaSeleccionada.getId(), e);
            JsfUtil.addErrorMessage("No se pudo restaurar la iglesia; no se realizó ningún cambio.");
        }
    }

    /**
     * Mensaje de los miembros que no se pudieron reactivar. Se detallan los
     * primeros casos y se resume el resto para no saturar la pantalla; el
     * detalle completo queda en el log del servidor.
     */
    private String describirOmitidos(List<String> omitidos) {
        StringBuilder mensaje = new StringBuilder();
        mensaje.append(omitidos.size()).append(" miembro(s) no se restauraron porque cada persona solo puede")
                .append(" pertenecer a una iglesia activa: ");
        int detallados = Math.min(omitidos.size(), 3);
        for (int i = 0; i < detallados; i++) {
            if (i > 0) {
                mensaje.append("; ");
            }
            mensaje.append(omitidos.get(i));
        }
        if (omitidos.size() > detallados) {
            mensaje.append(" y ").append(omitidos.size() - detallados).append(" más");
        }
        mensaje.append(". Revise esos registros en Personas; la iglesia actual de cada uno no fue modificada.");
        return mensaje.toString();
    }

    /**
     * Sincroniza una iglesia eliminada cuyos miembros quedaron activos (bajas
     * anteriores a la eliminación en cascada lógica).
     */
    public void regularizarIglesiaEliminada() {
        if (iglesiaEliminadaSeleccionada == null || iglesiaEliminadaSeleccionada.getId() == null) {
            return;
        }
        if (!isPuedeGestionarEliminadas()) {
            JsfUtil.addErrorMessage("No tiene permisos para regularizar iglesias eliminadas.");
            return;
        }
        try {
            ec.com.antenasur.service.IglesiaBajaService.Resultado resultado = iglesiaBajaService
                    .regularizar(iglesiaEliminadaSeleccionada.getId());
            JsfUtil.addInfoMessage("Iglesia regularizada: " + resultado.iglesia() + ". Quedaron inactivos "
                    + resultado.membresias() + " miembro(s), " + resultado.personas() + " persona(s) sin otra iglesia y "
                    + resultado.usuarios() + " usuario(s).");
            iglesiaEliminadaSeleccionada = null;
            abrirEliminadas();
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error al regularizar iglesia id={}", iglesiaEliminadaSeleccionada.getId(), e);
            JsfUtil.addErrorMessage("No se pudo regularizar la iglesia; no se realizó ningún cambio.");
        }
    }

    public void prepararAsignacionAdministrador() {
        administradorActual = null;
        if (!isPuedeGestionarAdministradores() || iglesiaAdministradorSeleccionada == null
                || iglesiaAdministradorSeleccionada.getId() == null) {
            rechazarConMensaje(JsfUtil.getMessage("iglesias.admin.error.no.autorizado"));
            return;
        }
        if (!puedeAsignarAdministradores) {
            rechazarConMensaje(JsfUtil.getMessage("iglesias.admin.error.fase.no.permite"));
            return;
        }
        candidatosAdministrador = iglesiaPersonaService.listarDTOsPorIglesia(iglesiaAdministradorSeleccionada.getId());
        administradorActual = usuarioService.obtenerAdminDeIglesia(iglesiaAdministradorSeleccionada.getId());
        candidatoAdministrador = null;
        diagnosticoAdministrador = null;
        correoAdministrador = null;
        PrimeFaces.current().ajax().addCallbackParam("dialogReady", true);
    }

    public void seleccionarCandidatoAdministrador() {
        correoAdministrador = null;
        diagnosticoAdministrador = null;
        if (candidatoAdministrador != null && candidatoAdministrador.getPersona() != null
                && candidatoAdministrador.getPersona().getId() != null) {
            try {
                Integer iglesiaId = iglesiaAdministradorSeleccionada != null
                        ? iglesiaAdministradorSeleccionada.getId() : null;
                log.info("Candidato IglesiaAdmin seleccionado. iglesiaId={}, iglesiaPersonaId={}, personaId={}",
                        iglesiaId, candidatoAdministrador.getId(), candidatoAdministrador.getPersona().getId());
                diagnosticoAdministrador = asignacionAdministradorIglesiaService.previsualizarAsignacion(
                        iglesiaId, candidatoAdministrador.getId());
                var usuario = usuarioService.obtenerUsuarioPorPersonaIncluyendoInactivos(
                        candidatoAdministrador.getPersona().getId());
                correoAdministrador = usuario != null ? usuario.getCorreo() : null;
            } catch (NegocioException e) {
                rechazarConMensaje(JsfUtil.getMessage(e.getMessage()));
                candidatoAdministrador = null;
            } catch (Exception e) {
                log.error("No fue posible revisar el candidato a administrador de iglesia", e);
                rechazarConMensaje(JsfUtil.getMessage("iglesias.admin.mensaje.error"));
                candidatoAdministrador = null;
            }
        }
    }

    public void asignarAdministrador() {
        try {
            if (!isPuedeGestionarAdministradores() || iglesiaAdministradorSeleccionada == null
                    || iglesiaAdministradorSeleccionada.getId() == null) {
                rechazarConMensaje(JsfUtil.getMessage("iglesias.admin.error.no.autorizado"));
                return;
            }
            if (candidatoAdministrador == null || candidatoAdministrador.getId() == null
                    || candidatoAdministrador.getPersona() == null
                    || candidatoAdministrador.getPersona().getId() == null) {
                rechazarConMensaje(JsfUtil.getMessage("iglesias.admin.error.persona.requerida"));
                return;
            }
            Integer iglesiaId = iglesiaAdministradorSeleccionada.getId();
            Integer personaId = candidatoAdministrador.getPersona() != null
                    ? candidatoAdministrador.getPersona().getId() : null;
            log.info("Controller asignar IglesiaAdmin. iglesiaId={}, iglesiaPersonaId={}, personaId={}",
                    iglesiaId, candidatoAdministrador.getId(), personaId);
            ResultadoProvisionUsuarioDTO resultado = asignacionAdministradorIglesiaService.asignar(
                    iglesiaId, candidatoAdministrador.getId(), correoAdministrador);
            log.info("Controller asignacion IglesiaAdmin exitosa. iglesiaId={}, personaId={}, usuarioId={}",
                    iglesiaId, personaId, resultado.getUsuario().getId());
            refrescarLista();
            administradorActual = usuarioService.obtenerAdminDeIglesia(iglesiaId);
            JsfUtil.addSuccessMessageFromBundle("iglesias.admin.mensaje.exito");
            boolean enviado = false;
            try {
                enviado = notificadorAcceso.notificar(resultado.getUsuario().getId(),
                        resultado.getUsuario().getUsername(), resultado.getUsuario().getCorreo(),
                        candidatoAdministrador.getPersona().getNombres(),
                        "Asignación como administrador de iglesia",
                        "<p>Se le ha asignado como administrador de la iglesia <strong>"
                                + NotificadorAcceso.html(iglesiaAdministradorSeleccionada.getNombre())
                                + "</strong> en el Sistema Electoral.</p>").enviado();
            } catch (Exception e) {
                log.warn("No se pudo enviar el acceso al administrador de la iglesia {}", iglesiaId, e);
            }
            if (enviado) {
                JsfUtil.addInfoMessageFromBundle("acceso.correo.enviado", resultado.getUsuario().getCorreo());
            } else {
                JsfUtil.addWarningMessageFromBundle("acceso.correo.fallido", resultado.getUsuario().getCorreo());
            }
            PrimeFaces.current().ajax().addCallbackParam("assignmentSuccess", true);
        } catch (NegocioException e) {
            rechazarConMensaje(JsfUtil.getMessage(e.getMessage()));
        } catch (Exception e) {
            log.error("Error al asignar administrador de iglesia", e);
            rechazarConMensaje(JsfUtil.getMessage("iglesias.admin.mensaje.error"));
        }
    }

    // â”€â”€ Diálogo Nueva / Editar â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    /**
     * Diálogo: cuando cambia la provincia carga los cantones del diálogo,
     * limpia la selección de cantón y parroquia sin tocar el estado del filtro.
     */
    public void obtieneCantonesDialogo() {
        cantonDialogoId = null;
        cantonesDialogo = null;
        parroquiasDialogo = null;
        if (iglesiaSeleccionado != null) {
            iglesiaSeleccionado.setUbicacionId(null);
        }
        if (provinciaDialogoId != null) {
            cantonesDialogo = geograpService.findByFatherId(provinciaDialogoId);
        }
    }

    /**
     * Diálogo: cuando cambia el cantón carga las parroquias del diálogo.
     * No toca el estado del filtro geográfico ni listaIglesias.
     */
    public void obtieneParroquiasEnDialogo() {
        if (cantonDialogoId != null) {
            parroquiasDialogo = geograpService.findByFatherId(cantonDialogoId);
            if (iglesiaSeleccionado != null) {
                iglesiaSeleccionado.setUbicacionId(null);
            }
        } else {
            parroquiasDialogo = null;
        }
    }

    /**
     * Carga provincia, cantón y parroquias del diálogo a partir de la parroquia
     * de la iglesia. Sin tocar el estado del filtro.
     *
     * Estrategia 1 — datos del DTO (más confiable, viene del JOIN FETCH eager).
     * Estrategia 2 — SQL nativo sobre gelo_parent_id (robusto ante @Filter).
     * Estrategia 3 — navegación por entidad (fallback final).
     */
    private void cargarParroquiasParaDialogo(Integer parroquiaId) {
        cantonDialogoId = null;
        provinciaDialogoId = null;
        cantonesDialogo = null;
        parroquiasDialogo = null;

        if (parroquiaId == null) return;

        // Estrategia 1: cantonId y provinciaId del DTO
        if (iglesiaSeleccionado != null && iglesiaSeleccionado.getCantonId() != null) {
            cantonDialogoId = iglesiaSeleccionado.getCantonId();
            parroquiasDialogo = geograpService.findByFatherId(cantonDialogoId);
            if (iglesiaSeleccionado.getProvinciaId() != null) {
                provinciaDialogoId = iglesiaSeleccionado.getProvinciaId();
                cantonesDialogo = geograpService.findByFatherId(provinciaDialogoId);
            }
            return;
        }

        // Estrategia 2: gelo_parent_id por SQL nativo
        Geograp canton = geograpService.findParentOf(parroquiaId);
        if (canton != null && canton.getId() != null) {
            cantonDialogoId = canton.getId();
            parroquiasDialogo = geograpService.findByFatherId(cantonDialogoId);
            Geograp provincia = geograpService.findParentOf(cantonDialogoId);
            if (provincia != null) {
                provinciaDialogoId = provincia.getId();
                cantonesDialogo = geograpService.findByFatherId(provinciaDialogoId);
            }
            return;
        }

        // Estrategia 3: navegación directa por entidad
        Geograp parroquia = geograpService.find(parroquiaId);
        if (parroquia != null && parroquia.getGeograp() != null) {
            cantonDialogoId = parroquia.getGeograp().getId();
            parroquiasDialogo = geograpService.findByFatherId(cantonDialogoId);
            if (parroquia.getGeograp().getGeograp() != null) {
                provinciaDialogoId = parroquia.getGeograp().getGeograp().getId();
                cantonesDialogo = geograpService.findByFatherId(provinciaDialogoId);
            }
        }
    }

    // â”€â”€ Acciones de la tabla â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    public void nuevaIglesia() {
        if (restringidoAIglesia) {
            rechazarConMensaje("El usuario IglesiaAdmin solo puede gestionar la iglesia asignada.");
            return;
        }
        iglesiaSeleccionado = new IglesiaDTO();
        parroquiaBloqueadaPorPadron = false;
        // El diálogo no ofrece provincia: toda iglesia nueva se registra en la provincia operativa.
        provinciaDialogoId = PROVINCIA_OPERATIVA_ID;
        cantonesDialogo = geograpService.findByFatherId(PROVINCIA_OPERATIVA_ID);
        cantonDialogoId = null;
        parroquiasDialogo = null;
        esNuevoRegistro = true;
        tieneRuc = true;
    }

    /**
     * Edición desde la columna Acciones.
     * Importante: este método se invoca vía atributo {@code action} (no
     * {@code actionListener}) para que se ejecute DESPUÉS del
     * {@code <f:setPropertyActionListener>} hijo, garantizando que
     * {@code iglesiaSeleccionado} ya esté asignado antes de leer sus campos.
     */
    public void editarIglesiaFila() {
        if (iglesiaSeleccionado == null) {
            rechazarAccesoIglesia();
            log.warn("editarIglesiaFila: iglesiaSeleccionado es null — verifique que el botón use 'action' y no 'actionListener'");
            return;
        }
        if (!esIglesiaPermitida(iglesiaSeleccionado.getId())) {
            rechazarAccesoIglesia();
            return;
        }
        // Se edita una copia leída por id (versión vigente): los cambios del diálogo
        // no tocan la fila de la tabla hasta guardar, y Cancelar no necesita recargar.
        IglesiaDTO vigente = iglesiaService.obtenerDTOPorId(iglesiaSeleccionado.getId());
        if (vigente == null) {
            rechazarConMensaje(JsfUtil.getMessage("form.iglesias.mensaje.no.disponible"));
            iglesiaSeleccionado = null;
            return;
        }
        iglesiaSeleccionado = vigente;
        esNuevoRegistro = false;
        parroquiaBloqueadaPorPadron = iglesiaService.iglesiaEnPadronActivo(iglesiaSeleccionado.getId());
        tieneRuc = !esDocumentoGenerico(iglesiaSeleccionado.getDocumento());
        cargarParroquiasParaDialogo(iglesiaSeleccionado.getUbicacionId());
    }

    public void verDetalleIglesiaFila() {
        if (iglesiaSeleccionado == null || !esIglesiaPermitida(iglesiaSeleccionado.getId())) {
            rechazarAccesoIglesia();
        }
    }

    /** Botón "Sí, tiene RUC" — habilita el campo y limpia el código genérico si existía. */
    public void seleccionarConRuc() {
        tieneRuc = true;
        if (iglesiaSeleccionado != null && esDocumentoGenerico(iglesiaSeleccionado.getDocumento())) {
            iglesiaSeleccionado.setDocumento(null);
        }
    }

    /** Boton "No tiene RUC": asigna el codigo generico una sola vez al DTO en edicion. */
    public void seleccionarSinRuc() {
        tieneRuc = false;
        if (iglesiaSeleccionado == null) {
            return;
        }
        String documentoActual = iglesiaSeleccionado.getDocumento();
        // Un RUC real solo se reemplaza por genérico cuando el rol puede editar el RUC.
        boolean reemplazarRucReal = !esDocumentoGenerico(documentoActual) && isRucEditable();
        if (documentoActual == null || documentoActual.trim().isEmpty() || reemplazarRucReal) {
            String documentoGenerico = iglesiaService.generarDocumentoGenerico();
            iglesiaSeleccionado.setDocumento(documentoGenerico);
            log.info("Documento generico asignado a iglesia en edicion: {}", documentoGenerico);
        }
    }

    /**
     * Identifica códigos genéricos. Real Ecuadorian RUCs jamás empiezan con "00"
     * (códigos de provincia 01-24), por lo que el prefijo de 2 ceros es un
     * discriminador estable independiente del valor de la secuencia.
     */
    private boolean esDocumentoGenerico(String documento) {
        return documento != null && documento.startsWith("00");
    }

    /** Eliminación desde la columna Acciones — iglesiaSeleccionado ya viene seteado via f:setPropertyActionListener. */
    public void eliminarIglesiaFila() {
        if (iglesiaSeleccionado == null) return;
        if (restringidoAIglesia) {
            JsfUtil.addErrorMessage("El usuario IglesiaAdmin no puede eliminar iglesias.");
            iglesiaSeleccionado = null;
            return;
        }
        if (!cronogramaService.permite(OperacionCronograma.REGISTRO_IGLESIAS)) {
            JsfUtil.addErrorMessage("El registro de iglesias no está habilitado en la fase electoral vigente.");
            iglesiaSeleccionado = null;
            return;
        }
        try {
            ec.com.antenasur.service.IglesiaBajaService.Resultado resultado = iglesiaBajaService.eliminar(iglesiaSeleccionado.getId());
            JsfUtil.addInfoMessage(describirBaja(resultado));
            iglesiaSeleccionado = null;
            refrescarLista();
            PrimeFaces.current().ajax().update("frmIglesias", "frmProgreso", "frmStats", "msgs");
        } catch (NegocioException e) {
            // Regla de negocio (compromisos electorales, estado inconsistente):
            // el mensaje explica al usuario qué revisar.
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error al eliminar iglesia id={}", iglesiaSeleccionado.getId(), e);
            JsfUtil.addErrorMessage("No se pudo eliminar la iglesia; no se realizó ningún cambio.");
        }
    }

    /** Resumen de lo que la baja o la restauración dejó en cada estado. */
    private String describirBaja(ec.com.antenasur.service.IglesiaBajaService.Resultado resultado) {
        return "Iglesia eliminada: " + resultado.iglesia() + ". Quedaron inactivos "
                + resultado.membresias() + " miembro(s), " + resultado.personas() + " persona(s) sin otra iglesia y "
                + resultado.usuarios() + " usuario(s).";
    }

    public boolean existeIglesiasSeleccionadas() {
        return this.listaIglesiasSeleccionadas != null && !this.listaIglesiasSeleccionadas.isEmpty();
    }

    public String getMensajeBotonEliminar() {
        if (existeIglesiasSeleccionadas()) {
            int size = this.listaIglesiasSeleccionadas.size();
            return size > 1 ? size + " Iglesias seleccionadas" : "1 iglesia seleccionada";
        }
        return "Eliminar";
    }

    public void eliminarIglesiaSeleccionadas() {
        if (restringidoAIglesia) {
            JsfUtil.addErrorMessage("El usuario IglesiaAdmin no puede eliminar iglesias.");
            return;
        }
        if (!cronogramaService.permite(OperacionCronograma.REGISTRO_IGLESIAS)) {
            JsfUtil.addErrorMessage("El registro de iglesias no está habilitado en la fase electoral vigente.");
            return;
        }
        if (listaIglesiasSeleccionadas != null) {
            // Cada iglesia se elimina en su propia transacción atómica: si una no
            // puede eliminarse (por ejemplo, tiene miembros en el proceso
            // electoral) se revierte solo esa y se informa el motivo, sin dejar
            // ninguna a medio eliminar.
            int eliminadas = 0;
            List<String> rechazos = new ArrayList<>();
            for (IglesiaDTO item : listaIglesiasSeleccionadas) {
                try {
                    iglesiaBajaService.eliminar(item.getId());
                    eliminadas++;
                } catch (NegocioException e) {
                    rechazos.add(item.getNombre() + ": " + e.getMessage());
                } catch (Exception e) {
                    log.error("Error al eliminar iglesia id={} en eliminación masiva", item.getId(), e);
                    rechazos.add(item.getNombre() + ": error inesperado; no se realizó ningún cambio.");
                }
            }
            if (eliminadas > 0) {
                JsfUtil.addInfoMessage(eliminadas + " iglesia(s) eliminada(s) con sus miembros.");
            }
            for (String rechazo : rechazos) {
                JsfUtil.addErrorMessage(rechazo);
            }
            listaIglesiasSeleccionadas = null;
        }
        refrescarLista();
        PrimeFaces.current().ajax().update("frmIglesias", "frmStats", "frmProgreso", "msgs");
    }

    public void buscaIglesiaPorDocumento() {
        if (iglesiaSeleccionado == null
                || iglesiaSeleccionado.getDocumento() == null
                || iglesiaSeleccionado.getDocumento().trim().isEmpty()) {
            return;
        }
        IglesiaDTO encontrada = iglesiaService.buscarDTOPorDocumento(iglesiaSeleccionado.getDocumento());
        if (restringidoAIglesia) {
            // IglesiaAdmin solo edita su propia iglesia: cambiar el RUC es válido
            // mientras no coincida con el de otra iglesia ya registrada.
            if (encontrada != null && !esIglesiaPermitida(encontrada.getId())) {
                rechazarConMensaje(JsfUtil.getMessage("form.iglesias.mensaje.acceso.denegado"));
            }
            return;
        }
        if (encontrada != null) {
            if (!esIglesiaPermitida(encontrada.getId())) {
                rechazarAccesoIglesia();
                return;
            }
            if (iglesiaSeleccionado.getId() != null) {
                // En edición no se cambia a otra iglesia: se avisa y se deja corregir.
                if (!iglesiaSeleccionado.getId().equals(encontrada.getId())) {
                    rechazarConMensaje("El RUC " + encontrada.getDocumento()
                            + " ya está registrado en la iglesia \"" + encontrada.getNombre() + "\".");
                }
                return;
            }
            iglesiaSeleccionado = encontrada;
            cargarParroquiasParaDialogo(encontrada.getUbicacionId());
            esNuevoRegistro = false;
            tieneRuc = !esDocumentoGenerico(encontrada.getDocumento());
            JsfUtil.addInfoMessage("Iglesia con RUC ya está registrada. Datos cargados para actualización.");
        }
    }

    public void actualizarIglesia() {
        try {
            if (!cronogramaService.permite(OperacionCronograma.REGISTRO_IGLESIAS)) {
                rechazarConMensaje("El registro de iglesias no está habilitado en la fase electoral vigente.");
                return;
            }
            if (iglesiaSeleccionado == null) {
                rechazarConMensaje("Complete los datos requeridos.");
                return;
            }
            if (!esIglesiaPermitida(iglesiaSeleccionado.getId())) {
                rechazarAccesoIglesia();
                return;
            }
            if (iglesiaSeleccionado.getNombre() == null || iglesiaSeleccionado.getNombre().trim().isEmpty()) {
                rechazarConMensaje("El nombre de la iglesia es obligatorio.");
                return;
            }
            if (provinciaDialogoId == null) {
                rechazarConMensaje("Seleccione la provincia.");
                return;
            }
            if (cantonDialogoId == null) {
                rechazarConMensaje("Seleccione el cantón.");
                return;
            }
            if (iglesiaSeleccionado.getUbicacionId() == null) {
                rechazarConMensaje("Seleccione la parroquia.");
                return;
            }
            if (tieneRuc && (iglesiaSeleccionado.getDocumento() == null
                    || iglesiaSeleccionado.getDocumento().trim().isEmpty())) {
                rechazarConMensaje("El RUC es obligatorio cuando la iglesia tiene RUC.");
                return;
            }
            if (!tieneRuc && (iglesiaSeleccionado.getDocumento() == null
                    || iglesiaSeleccionado.getDocumento().trim().isEmpty())) {
                rechazarConMensaje("Genere el RUC interno con el boton No tiene RUC antes de guardar.");
                return;
            }
            if (iglesiaService.existeDuplicado(
                    iglesiaSeleccionado.getNombre(),
                    iglesiaSeleccionado.getUbicacionId(),
                    iglesiaSeleccionado.getComunidad(),
                    iglesiaSeleccionado.getId())) {
                rechazarConMensaje("Ya existe una iglesia con el mismo nombre, parroquia y comunidad/barrio.");
                return;
            }
            boolean esEdicion = iglesiaSeleccionado.getId() != null;
            IglesiaDTO persistida = iglesiaService.guardarDesdeDTO(iglesiaSeleccionado, isPuedeEditarRucSiempre());
            if (persistida != null) {
                JsfUtil.addSuccessMessage(esEdicion ? "Iglesia actualizada correctamente." : "Iglesia registrada correctamente.");
                iglesiaSeleccionado = persistida;
                refrescarLista();
                PrimeFaces.current().ajax().update("frmIglesias", "frmStats", "frmProgreso", "msgs");
            } else {
                rechazarConMensaje("No se pudo guardar la iglesia. Verifique que la parroquia seleccionada sea válida.");
            }
        } catch (NegocioException e) {
            rechazarConMensaje(e.getMessage());
        } catch (Exception e) {
            log.error("Error al guardar iglesia", e);
            rechazarConMensaje("Ocurrió un error inesperado al guardar. Intente nuevamente.");
        }
    }

    /**
     * Agrega el mensaje de error Y le indica a PrimeFaces que la acción falló
     * (args.validationFailed = true en el oncomplete del botón Guardar),
     * evitando que el diálogo se cierre cuando hay errores de negocio.
     */
    private void rechazarConMensaje(String mensaje) {
        JsfUtil.addErrorMessage(mensaje);
        PrimeFaces.current().ajax().addCallbackParam("validationFailed", true);
    }

    private void rechazarAccesoIglesia() {
        iglesiaSeleccionado = null;
        documentos = Collections.emptyList();
        rechazarConMensaje(JsfUtil.getMessage("form.iglesias.mensaje.acceso.denegado"));
    }

    /**
     * Cierra el diálogo Nueva / Editar (botón Cancelar, X o Escape): descarta lo no
     * guardado sin tocar los filtros, la página ni el orden de la tabla.
     */
    public void cerrarFormulario() {
        iglesiaSeleccionado = null;
        esNuevoRegistro = false;
        tieneRuc = true;
        provinciaDialogoId = null;
        cantonesDialogo = null;
        cantonDialogoId = null;
        parroquiasDialogo = null;
    }

    /** Botones «Limpiar filtros» y «Recargar»: vuelve al listado completo de la provincia operativa. */
    public void limpiarFiltros() {
        iglesiaSeleccionado = null;
        fijarProvinciaOperativa();
        cantonSeleccionado = new Geograp();
        parroquias = null;
        parroquiaSeleccionado = new Geograp();
        comunidadFiltro = null;
        estadoAdministradorFiltro = "TODAS";
        comunidadesFiltro = null;
        listaIglesiasFiltroGeografico = null;
        provinciaDialogoId = null;
        cantonesDialogo = null;
        cantonDialogoId = null;
        parroquiasDialogo = null;
        refrescarLista();
        if (restringidoAIglesia) {
            PrimeFaces.current().ajax().update("frmIglesias", "msgs");
        } else {
            PrimeFaces.current().ajax().update("frmIglesias", "frmFiltros", "msgs");
        }
    }

    private void refrescarLista() {
        if (restringidoAIglesia) {
            cargarIglesiaAsignada();
        } else {
            aplicarResultadoFiltroGeografico(consultarSeleccionGeografica());
        }
        faseVigente = cronogramaService.getFaseVigenteDelProcesoActivo();
        puedeRegistrarIglesia = cronogramaService.permite(OperacionCronograma.REGISTRO_IGLESIAS);
        registroFueraDeFase = puedeRegistrarIglesia && !cronogramaService.permiteRegistroIglesias();
        if (!restringidoAIglesia && faseVigente != null) {
            progresoRegistro = iglesiaService.calcularProgresoRegistro(
                    faseVigente.getFechaInicio(), faseVigente.getFechaFin());
        } else {
            progresoRegistro = new int[]{0, 0, 0};
        }
    }

    public int getTotalIglesiasIndicador() {
        return restringidoAIglesia || listaIglesias == null ? 0 : listaIglesias.size();
    }

    /** Cantones de la provincia operativa (antes se contaban las provincias del país). */
    public int getTotalCantonesIndicador() {
        return restringidoAIglesia || cantonesFiltro == null ? 0 : cantonesFiltro.size();
    }

    /** Filtro activo: cantón, parroquia o comunidad (la provincia es fija). */
    public boolean isFiltroGeograficoActivo() {
        return (cantonSeleccionado != null && cantonSeleccionado.getId() != null)
                || (parroquiaSeleccionado != null && parroquiaSeleccionado.getId() != null)
                || comunidadFiltro != null;
    }

    private void fijarProvinciaOperativa() {
        provinciaFiltroId = PROVINCIA_OPERATIVA_ID;
        cantonesFiltro = geograpService.findByFatherId(PROVINCIA_OPERATIVA_ID);
    }

    /**
     * Historial de cambios desde la columna Acciones. Reutiliza la auditoría
     * Envers existente; se carga solo al abrir el diálogo (una consulta) y con la
     * misma validación de pertenencia que el resto de acciones por fila.
     */
    public void verHistorialIglesiaFila() {
        historialIglesia = Collections.emptyList();
        if (!isPuedeVerAuditoria()) {
            // El botón no se renderiza para otros roles; se valida igualmente en
            // el servidor para no depender solo de la vista.
            rechazarAccesoIglesia();
            return;
        }
        if (iglesiaSeleccionado == null || iglesiaSeleccionado.getId() == null
                || !esIglesiaPermitida(iglesiaSeleccionado.getId())) {
            rechazarAccesoIglesia();
            return;
        }
        try {
            historialIglesia = iglesiaService.obtenerHistorial(iglesiaSeleccionado.getId());
        } catch (Exception e) {
            log.error("Error al obtener historial de iglesia id={}", iglesiaSeleccionado.getId(), e);
            JsfUtil.addErrorMessage("No se pudo cargar el historial de cambios.");
        }
    }

    public void cargaArchivosListaMiembros() {
        documentos = Collections.emptyList();
        try {
            if (iglesiaSeleccionado != null && iglesiaSeleccionado.getId() != null) {
                if (!esIglesiaPermitida(iglesiaSeleccionado.getId())) {
                    rechazarAccesoIglesia();
                    return;
                }
                documentos = documentoBean.getDocumentosPorEntidadYTipoDoc(iglesiaSeleccionado.getId(), Constantes.LISTA_MIEMBROS);
            } else {
                rechazarConMensaje(JsfUtil.getMessage("form.iglesias.mensaje.acceso.denegado"));
            }
        } catch (Exception e) {
            log.error("Error al obtener documentos de iglesia id={}", iglesiaSeleccionado != null ? iglesiaSeleccionado.getId() : null, e);
            JsfUtil.addErrorMessage("No se pudieron cargar los documentos.");
        }
    }

    /**
     * Filtros vigentes del listado en texto legible para la bitácora (spec 001): la iglesia
     * asignada (IglesiaAdmin) o cantón, parroquia y comunidad elegidos; «Todos» si no hay ninguno.
     * Los combos guardan solo el id: el nombre se toma de sus opciones.
     */
    private String describirFiltrosIglesias() {
        if (restringidoAIglesia) {
            return "Iglesia asignada";
        }
        List<String> partes = new ArrayList<>();
        nombreZona(cantonesFiltro, cantonSeleccionado).ifPresent(n -> partes.add("Cantón: " + n));
        nombreZona(parroquias, parroquiaSeleccionado).ifPresent(n -> partes.add("Parroquia: " + n));
        if (comunidadFiltro != null && !comunidadFiltro.isBlank()) {
            partes.add("Comunidad: " + comunidadFiltro.trim());
        }
        return partes.isEmpty() ? "Todos" : String.join("; ", partes);
    }

    private static java.util.Optional<String> nombreZona(List<Geograp> opciones, Geograp elegida) {
        if (elegida == null || elegida.getId() == null || opciones == null) {
            return java.util.Optional.empty();
        }
        return opciones.stream().filter(o -> elegida.getId().equals(o.getId())).map(Geograp::getName)
                .filter(n -> n != null && !n.isBlank()).findFirst();
    }

    public void exportarExcel() {
        try {
            if (restringidoAIglesia) {
                cargarIglesiaAsignada();
                if (!tieneIglesiaAsignada) {
                    return;
                }
            }
            List<IglesiaDTO> lista = listaIglesias != null ? listaIglesias : Collections.emptyList();
            String fecha = new SimpleDateFormat("dd/MM/yyyy").format(new Date());
            String hora = new SimpleDateFormat("HH:mm:ss").format(new Date());

            ReporteXLSX.nuevoExcel("Listado de Iglesias");
            ReporteXLSX.creaEspacioInformativo(fecha, hora, ReporteXLSX.getNombreUsuarioAutenticado());

            // La columna de miembros sigue el mismo permiso que en el listado: sin él,
            // ocultarla en pantalla no serviría porque el Excel la seguiría entregando.
            boolean incluirMiembros = isPuedeVerMiembrosYAdministrador();
            String[] columnas = incluirMiembros
                    ? new String[] { "N°", "RUC / CÓDIGO", "NOMBRE", "COMUNIDAD / BARRIO",
                        "PROVINCIA", "CANTÓN", "PARROQUIA", "TOTAL MIEMBROS" }
                    : new String[] { "N°", "RUC / CÓDIGO", "NOMBRE", "COMUNIDAD / BARRIO",
                        "PROVINCIA", "CANTÓN", "PARROQUIA" };
            int[] anchos = incluirMiembros
                    ? new int[] { 2000, 5000, 9000, 7000, 5500, 5500, 5500, 4500 }
                    : new int[] { 2000, 5000, 9000, 7000, 5500, 5500, 5500 };
            ReporteXLSX.creaCabeceraTabla(columnas, anchos);

            String[][] datos = new String[lista.size()][columnas.length];
            for (int i = 0; i < lista.size(); i++) {
                IglesiaDTO ig = lista.get(i);
                datos[i][0] = String.valueOf(i + 1);
                datos[i][1] = ig.getDocumento() != null ? ig.getDocumento() : "";
                datos[i][2] = ig.getNombre() != null ? ig.getNombre() : "";
                datos[i][3] = ig.getComunidad() != null ? ig.getComunidad() : "";
                datos[i][4] = ig.getProvinciaNombre() != null ? ig.getProvinciaNombre() : "";
                datos[i][5] = ig.getCantonNombre() != null ? ig.getCantonNombre() : "";
                datos[i][6] = ig.getUbicacionNombre() != null ? ig.getUbicacionNombre() : "";
                if (incluirMiembros) {
                    datos[i][7] = ig.getTotalMiembros() != null ? String.valueOf(ig.getTotalMiembros()) : "";
                }
            }

            ReporteXLSX.creaContenidoTabla(datos, columnas);
            ReporteXLSX.setFinalParagraph(lista.size());
            ReporteXLSX.descargarExcel("iglesias");
            // Solo tras la descarga completada y con datos (spec 001, FR-004/FR-006).
            if (!lista.isEmpty()) {
                ExportacionExcelRegistros.registrar("PERSONAS E IGLESIAS",
                        "Iglesias – Listado; Filtro: " + describirFiltrosIglesias(), lista.size(), "iglesias.xlsx");
            }
        } catch (Exception e) {
            log.error("Error al exportar Excel de iglesias", e);
            JsfUtil.addErrorMessage("No se pudo generar el archivo Excel.");
        }
    }

    private boolean esUsuarioIglesiaAdmin() {
        if (loginBean == null || loginBean.getRoles() == null) {
            return false;
        }
        String prefijo = (String) JsfUtil.getProperty("roles.sitec", true);
        String rolIglesia = (prefijo == null ? "" : prefijo) + Constantes.getRolIglesiaAdmin();
        for (String rol : loginBean.getRoles()) {
            if (rolIglesia.equals(rol)) {
                return true;
            }
        }
        return false;
    }

    private void cargarIglesiaAsignada() {
        listaIglesiasSeleccionadas = null;
        listaIglesiasFiltrada = null;
        listaIglesias = new ArrayList<>();
        tieneIglesiaAsignada = false;
        Integer iglesiaId = obtenerIglesiaAsignadaIdActual();
        if (iglesiaId == null) {
            JsfUtil.addWarningMessageFromBundle("form.iglesias.mensaje.sin.asignacion");
            return;
        }
        IglesiaDTO iglesia = iglesiaService.obtenerDTOConFlagDocumentos(iglesiaId, Constantes.LISTA_MIEMBROS);
        if (iglesia != null) {
            listaIglesias.add(iglesia);
            iglesiaService.marcarConAdministrador(listaIglesias);
            tieneIglesiaAsignada = true;
        } else {
            JsfUtil.addWarningMessageFromBundle("form.iglesias.mensaje.asignacion.no.disponible");
        }
    }

    private boolean esIglesiaPermitida(Integer iglesiaId) {
        if (!restringidoAIglesia) {
            return true;
        }
        Integer iglesiaAsignadaId = obtenerIglesiaAsignadaIdActual();
        return iglesiaAsignadaId != null && iglesiaAsignadaId.equals(iglesiaId);
    }

    private Integer obtenerIglesiaAsignadaIdActual() {
        if (loginBean == null || loginBean.getUsuario() == null) {
            return null;
        }
        var usuarioActual = usuarioService.obtenerContextoIglesiaUsuarioAutenticado();
        return usuarioActual != null ? usuarioActual.getIglesiaId() : null;
    }

    public String getNombreIglesiaAsignada() {
        return listaIglesias != null && !listaIglesias.isEmpty() ? listaIglesias.get(0).getNombre() : "";
    }

    private void aplicarResultadoFiltroGeografico(List<IglesiaDTO> iglesias) {
        listaIglesiasFiltroGeografico = iglesias != null ? new ArrayList<>(iglesias) : new ArrayList<>();
        // El indicador de documentos se marca para cualquier filtro, no solo para el listado completo.
        iglesiaService.marcarDTOsConTieneDocumentos(listaIglesiasFiltroGeografico, Constantes.LISTA_MIEMBROS);
        enriquecerYAplicarFiltros();
    }

    private void enriquecerYAplicarFiltros() {
        iglesiaService.marcarConAdministrador(listaIglesiasFiltroGeografico);
        actualizarComunidadesFiltro();
        aplicarFiltrosLocales();
    }

    private void aplicarFiltrosLocales() {
        List<IglesiaDTO> origen = listaIglesiasFiltroGeografico == null
                ? Collections.emptyList() : listaIglesiasFiltroGeografico;
        String comunidadNormalizada = normalizarTexto(comunidadFiltro);
        listaIglesias = origen.stream()
                .filter(iglesia -> comunidadNormalizada.isEmpty()
                        || comunidadNormalizada.equals(normalizarTexto(iglesia.getComunidad())))
                .filter(iglesia -> "TODAS".equals(estadoAdministradorFiltro)
                        || ("CON_ADMIN".equals(estadoAdministradorFiltro)
                        && Boolean.TRUE.equals(iglesia.getTieneAdministrador()))
                        || ("SIN_ADMIN".equals(estadoAdministradorFiltro)
                        && !Boolean.TRUE.equals(iglesia.getTieneAdministrador())))
                .collect(Collectors.toList());
    }

    private void actualizarComunidadesFiltro() {
        Set<String> comunidades = new LinkedHashSet<>();
        List<IglesiaDTO> origen = listaIglesiasFiltroGeografico != null
                ? listaIglesiasFiltroGeografico
                : listaIglesias;
        if (origen != null) {
            for (IglesiaDTO iglesia : origen) {
                String comunidad = iglesia != null ? iglesia.getComunidad() : null;
                if (comunidad != null && !comunidad.trim().isEmpty()) {
                    comunidades.add(comunidad.trim());
                }
            }
        }
        comunidadesFiltro = new ArrayList<>(comunidades);
        Collections.sort(comunidadesFiltro);
    }

    private String normalizarTexto(String valor) {
        return valor == null ? "" : valor.trim().toUpperCase();
    }
}
