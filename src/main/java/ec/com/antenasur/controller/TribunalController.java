package ec.com.antenasur.controller;

import java.io.Serializable;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import org.primefaces.PrimeFaces;

import ec.com.antenasur.bean.LoginBean;
import ec.com.antenasur.dto.CatalogoGeneralDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.TribunalDTO;
import ec.com.antenasur.service.tec.CatalogoGeneralService;
import ec.com.antenasur.service.tec.ProcesoElectoralService;
import ec.com.antenasur.service.tec.TribunalService;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Named
@ViewScoped
@Slf4j
public class TribunalController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Integer ID_CARGO_PADRE = 2;
    private static final String FORMULARIO = "frmPeriodos";
    private static final String TABLA_AUTORIDADES = FORMULARIO + ":tbtribunal";
    private static final String AVISO_PENDIENTES = FORMULARIO + ":avisoAutoridades";
    private static final String PANEL_BUSQUEDA = FORMULARIO + ":outPnlAsignaAutoridadBusca";
    private static final String PANEL_AUTORIDAD = FORMULARIO + ":outPnlAsignaAutoridad";
    private static final String PANEL_FOOTER = FORMULARIO + ":outPnlFooter";
    private static final String GROWL_GLOBAL = "frmGlobal:growlGlobal";

    @Inject
    private NotificadorAcceso notificadorAcceso;

    @Inject
    private LoginBean loginBean;

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Inject
    private TribunalService tribunalService;

    @Inject
    private CatalogoGeneralService catalogoService;

    @Setter
    @Getter
    private ProcesoElectoralDTO periodoSeleccionado;

    @Setter
    @Getter
    private TribunalDTO tribunalSeleccionado;

    @Setter
    @Getter
    private List<ProcesoElectoralDTO> listaPeriodos, listaPeriodosSeleccionados;

    @Setter
    @Getter
    private List<CatalogoGeneralDTO> listaCargos;

    @Setter
    @Getter
    private List<TribunalDTO> listaAutoridadesTribunal;

    @Setter
    @Getter
    private String cedulaBuscar;

    @Setter
    @Getter
    private Integer procesoElegidoId;

    /** Cargos del proceso activo que aún no tienen autoridad. */
    @Getter
    private long cargosPendientes;

    @PostConstruct
    private void init() {
        try {
            listaPeriodos = procesoElectoralService.listarDTOs();
            // Cada proceso tiene sus autoridades: se abre el activo; los demás son de solo consulta.
            periodoSeleccionado = procesoElectoralService.getActivoDTO();
            procesoElegidoId = periodoSeleccionado != null ? periodoSeleccionado.getId() : null;
            listaCargos = catalogoService.listarDTOsHijosDe(ID_CARGO_PADRE);
            cargarAutoridadesTribunal();
        } catch (Exception e) {
            log.error("ERROR AL INICIALIZAR OBJETOS", e);
        }
    }

    private void cargarAutoridadesTribunal() {
        Integer periodoId = (periodoSeleccionado != null) ? periodoSeleccionado.getId() : null;
        listaAutoridadesTribunal = periodoId == null ? new java.util.ArrayList<>()
                : tribunalService.listarAutoridadesConPlaceholders(periodoId, ID_CARGO_PADRE);
        cargosPendientes = isProcesoEditable()
                ? listaAutoridadesTribunal.stream().filter(a -> a.getId() == null).count() : 0L;
    }

    public void seleccionarProceso() {
        periodoSeleccionado = procesoElectoralService.obtenerDTOPorId(procesoElegidoId);
        tribunalSeleccionado = null;
        cargarAutoridadesTribunal();
    }

    /** Solo se registran autoridades en el proceso activo; el EJB lo valida igualmente. */
    public boolean isProcesoEditable() {
        return periodoSeleccionado != null && Boolean.TRUE.equals(periodoSeleccionado.getActivo());
    }

    public void inicializaPersonaSeleccionado() {
        periodoSeleccionado = new ProcesoElectoralDTO();
    }

    public void nuevo() {
        inicializaPersonaSeleccionado();
    }

    public boolean existePeriodosSeleccionadas() {
        return this.listaPeriodosSeleccionados != null && !this.listaPeriodosSeleccionados.isEmpty();
    }

    public boolean isPuedeGestionarAutoridades() {
        if (!isProcesoEditable()) {
            return false;
        }
        Object paginas = JsfUtil.devolverObjetoSession("listaPermisos");
        return paginas instanceof java.util.List<?> lista
                && lista.stream().anyMatch(p -> p instanceof String pagina
                && "autoridades.jsf".equals(ec.com.antenasur.security.menu.PaginasMenu.normalizar(pagina)));
    }

    public String getMensajeBotonEliminar() {
        if (existePeriodosSeleccionadas()) {
            int size = this.listaPeriodosSeleccionados.size();
            return size > 1 ? size + " periodos seleccionadas" : "1 periodo seleccionada";
        }
        return "Eliminar";
    }

    public void eliminarPeriodoSeleccionados() {
        int eliminados = 0;
        if (listaPeriodosSeleccionados != null) {
            for (ProcesoElectoralDTO item : listaPeriodosSeleccionados) {
                try {
                    if (item.getId() != null && procesoElectoralService.eliminarPorId(item.getId()) != null) {
                        eliminados++;
                    }
                } catch (ec.com.antenasur.exception.NegocioException e) {
                    JsfUtil.addErrorMessage(e.getMessage());
                }
            }
        }
        JsfUtil.addInfoMessage(eliminados + " Periodos eliminados");
        PrimeFaces.current().ajax().update("frmPeriodos:pnListaPeriodos", "msgs");
        this.listaPeriodosSeleccionados = null;
    }

    public void eliminarAutoridadSeleccionada() {
        try {
            if (tribunalSeleccionado == null || tribunalSeleccionado.getId() == null) {
                JsfUtil.addWarningMessageFromBundle("autoridades.mensaje.no.seleccionada");
                PrimeFaces.current().ajax().update(GROWL_GLOBAL);
                return;
            }
            TribunalDTO eliminada = tribunalService.eliminarPorId(tribunalSeleccionado.getId());
            if (eliminada == null) {
                JsfUtil.addWarningMessageFromBundle("autoridades.mensaje.no.eliminada");
            } else {
                JsfUtil.addSuccessMessageFromBundle("autoridades.mensaje.eliminada");
            }
            tribunalSeleccionado = null;
            cargarAutoridadesTribunal();
            PrimeFaces.current().ajax().update(TABLA_AUTORIDADES, AVISO_PENDIENTES, GROWL_GLOBAL);
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessageFromBundle(e.getMessage());
            PrimeFaces.current().ajax().update(GROWL_GLOBAL);
        } catch (Exception e) {
            log.error("ERROR AL ELIMINAR AUTORIDAD", e);
            JsfUtil.addErrorMessageFromBundle("autoridades.mensaje.error.eliminar");
            PrimeFaces.current().ajax().update(GROWL_GLOBAL);
        }
    }

    /** Prepara una copia de la fila para asignar o reasignar sin alterar la tabla. */
    public void prepararAsignacionAutoridad(TribunalDTO autoridad) {
        if (autoridad == null || autoridad.getCargoId() == null || autoridad.getProcesoId() == null) {
            JsfUtil.addWarningMessageFromBundle("autoridades.mensaje.cargo.no.determinado");
            return;
        }
        TribunalDTO seleccion = new TribunalDTO();
        seleccion.setId(autoridad.getId());
        seleccion.setProcesoId(autoridad.getProcesoId());
        seleccion.setProcesoNombre(autoridad.getProcesoNombre());
        seleccion.setPeriodoId(autoridad.getPeriodoId());
        seleccion.setPeriodoNombre(autoridad.getPeriodoNombre());
        seleccion.setCargoId(autoridad.getCargoId());
        seleccion.setCargoNombre(autoridad.getCargoNombre());
        seleccion.setIglesiaPersona(autoridad.getIglesiaPersona());
        seleccion.setCorreoAutoridad(autoridad.getIglesiaPersona() != null
                && autoridad.getIglesiaPersona().getPersona() != null
                ? tribunalService.obtenerCorreoUsuarioPorPersonaId(
                        autoridad.getIglesiaPersona().getPersona().getId()) : null);
        tribunalSeleccionado = seleccion;
        cedulaBuscar = null;
    }

    public void guardarAutoridad() {
        try {
            if (tribunalSeleccionado == null) {
                JsfUtil.addWarningMessageFromBundle("autoridades.mensaje.no.seleccionada.guardar");
                FacesContext.getCurrentInstance().validationFailed();
                return;
            }
            boolean esEdicion = tribunalSeleccionado.getId() != null;
            TribunalDTO persistido = tribunalService.guardarDesdeDTO(tribunalSeleccionado);
            if (persistido != null) {
                tribunalSeleccionado = persistido;
                cargarAutoridadesTribunal();
                if (Boolean.TRUE.equals(persistido.getUsuarioReutilizado())) {
                    JsfUtil.addSuccessMessageFromBundle("autoridades.mensaje.usuario.reutilizado");
                } else {
                    JsfUtil.addSuccessMessageFromBundle(esEdicion
                            ? "autoridades.mensaje.actualizada"
                            : "autoridades.mensaje.asignada.usuario");
                }
                if (persistido.getRolesRetirados() > 0) {
                    JsfUtil.addInfoMessageFromBundle("autoridades.mensaje.roles.retirados",
                            persistido.getRolesRetirados());
                }
                notificarAutoridad(persistido);
                PrimeFaces.current().ajax().update(TABLA_AUTORIDADES, AVISO_PENDIENTES, GROWL_GLOBAL);
            }
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessageFromBundle(e.getMessage());
            FacesContext.getCurrentInstance().validationFailed();
            PrimeFaces.current().ajax().update(GROWL_GLOBAL);
        } catch (Exception e) {
            log.error("ERROR AL GUARDAR AUTORIDADES", e);
            JsfUtil.addErrorMessageFromBundle("autoridades.mensaje.error.guardar");
            FacesContext.getCurrentInstance().validationFailed();
            PrimeFaces.current().ajax().update(GROWL_GLOBAL);
        }
    }

    private void notificarAutoridad(TribunalDTO autoridad) {
        boolean enviado = false;
        try {
            var persona = autoridad.getIglesiaPersona() != null ? autoridad.getIglesiaPersona().getPersona() : null;
            enviado = notificadorAcceso.notificar(autoridad.getUsuarioId(), autoridad.getUsuarioNombre(),
                    autoridad.getCorreoAutoridad(), persona != null ? persona.getNombres() : "",
                    "Designación como autoridad del Tribunal",
                    "<p>Ha sido registrado/a como <strong>" + NotificadorAcceso.html(autoridad.getCargoNombre())
                            + "</strong> del Tribunal para el proceso electoral <strong>"
                            + NotificadorAcceso.html(autoridad.getProcesoNombre()) + "</strong>.</p>").enviado();
        } catch (Exception e) {
            log.warn("No se pudo enviar el acceso a la autoridad {}", autoridad.getUsuarioNombre(), e);
        }
        if (enviado) {
            JsfUtil.addInfoMessageFromBundle("acceso.correo.enviado", autoridad.getCorreoAutoridad());
        } else {
            JsfUtil.addWarningMessageFromBundle("acceso.correo.fallido", autoridad.getCorreoAutoridad());
        }
    }

    public void buscaPersona() {
        try {
            TribunalDTO actualizado = tribunalService.asignarPersonaPorCedula(tribunalSeleccionado, cedulaBuscar);
            if (actualizado != null) {
                tribunalSeleccionado = actualizado;
                JsfUtil.addInfoMessageFromBundle("autoridades.mensaje.persona.seleccionada");
            } else {
                JsfUtil.addWarningMessageFromBundle("autoridades.mensaje.persona.no.encontrada");
            }
            PrimeFaces.current().ajax().update(PANEL_BUSQUEDA, PANEL_AUTORIDAD, PANEL_FOOTER, GROWL_GLOBAL);
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addErrorMessageFromBundle(e.getMessage());
            FacesContext.getCurrentInstance().validationFailed();
            PrimeFaces.current().ajax().update(PANEL_BUSQUEDA, PANEL_AUTORIDAD, PANEL_FOOTER, GROWL_GLOBAL);
        } catch (Exception e) {
            log.error("ERROR AL BUSCAR PERSONA PARA AUTORIDAD", e);
            JsfUtil.addErrorMessageFromBundle("autoridades.mensaje.error.buscar");
            FacesContext.getCurrentInstance().validationFailed();
        }
    }
}
