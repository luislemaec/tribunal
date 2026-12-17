package ec.com.antenasur.controller;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.dto.CronogramaFaseDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.enums.SeveridadCronograma;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.service.tec.CronogramaService;
import ec.com.antenasur.service.tec.ProcesoElectoralService;
import ec.com.antenasur.service.tec.RecintoService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * Pantalla de gestión del cronograma electoral. Permite al Admin/Tribunal:
 * <ul>
 *   <li>Crear / editar / activar procesos electorales.</li>
 *   <li>Definir las fases del cronograma del proceso seleccionado con
 *       fechas, mensaje banner y permisos.</li>
 * </ul>
 */
@Named
@ViewScoped
@Slf4j
public class CronogramaController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Inject
    private RecintoService recintoService;

    @Inject
    private ec.com.antenasur.service.tec.TribunalService tribunalService;

    /** Cargos del Tribunal sin autoridad en el proceso activo y abierto: hay que registrarlas. */
    @Getter
    private long cargosTribunalPendientes;

    /** Proceso activo recién iniciado: falta registrar o copiar sus recintos y mesas. */
    @Getter
    private boolean sinRecintos;

    @Inject
    private ec.com.antenasur.service.tec.EstadoProcesoService estadoProcesoService;

    @Inject
    private ec.com.antenasur.service.tec.ResultadosPublicosCacheService resultadosPublicosCacheService;

    @Inject
    private ec.com.antenasur.bean.EstadoProcesoBean estadoProcesoBean;

    /** El proceso en pantalla está guardado como activo: solo deja de serlo al activar otro. */
    @Getter
    private boolean activoGuardado;

    /** Requisitos para convocar el proceso activo En preparación; vacía en los demás casos. */
    @Getter
    private List<ec.com.antenasur.dto.RequisitoConvocatoriaDTO> requisitos = new ArrayList<>();

    /** Convocado y todavía sin datos electorales: la convocatoria se puede deshacer. */
    @Getter
    private boolean puedeVolverAPreparacion;

    @Setter @Getter
    private String motivoPreparacion;

    @Inject
    private CronogramaService cronogramaService;

    @Setter @Getter
    private List<ProcesoElectoralDTO> procesos;

    /**
     * Id elegido en el selector. Va aparte del DTO en edición: si el selector escribiera en el id del
     * DTO, «Guardar proceso» grabaría los datos del proceso anterior sobre el elegido.
     */
    @Setter @Getter
    private Integer procesoElegidoId;

    @Setter @Getter
    private ProcesoElectoralDTO procesoSeleccionado;

    @Setter @Getter
    private List<CronogramaFaseDTO> fases;

    @Setter @Getter
    private CronogramaFaseDTO faseSeleccionada;

    @Getter
    private FaseElectoral[] fasesDisponibles = FaseElectoral.values();

    @Getter
    private SeveridadCronograma[] severidadesDisponibles = SeveridadCronograma.values();

    /** El proceso elegido está cerrado: sus fases se consultan, no se modifican (lo exige el servicio). */
    @Getter
    private boolean soloLectura;

    /** Tamaño del catálogo de fases (EL no permite array.length). */
    public int getTotalFasesCatalogo() {
        return fasesDisponibles == null ? 0 : fasesDisponibles.length;
    }

    @PostConstruct
    private void init() {
        try {
            procesos = procesoElectoralService.listarDTOs();
            mostrarProceso(procesoElectoralService.getActivoDTO());
        } catch (Exception e) {
            log.error("ERROR AL INICIALIZAR CRONOGRAMA", e);
        }
    }

    /** Cambio en el selector: carga de la base los datos y las fases del proceso elegido. */
    public void seleccionarProceso() {
        mostrarProceso(procesoElectoralService.obtenerDTOPorId(procesoElegidoId));
    }

    /** Deja en pantalla un proceso completo: datos, fases y selector siempre del mismo. Null = nuevo. */
    private void mostrarProceso(ProcesoElectoralDTO proceso) {
        procesoSeleccionado = proceso != null ? proceso : new ProcesoElectoralDTO();
        procesoElegidoId = procesoSeleccionado.getId();
        activoGuardado = procesoElegidoId != null && Boolean.TRUE.equals(procesoSeleccionado.getActivo());
        cargarFasesDelProceso();
        faseSeleccionada = nuevaFase();
    }

    /** Estado de un proceso en el selector; uno cerrado que ya no es el activo es histórico. */
    public String etiquetaEstado(ProcesoElectoralDTO proceso) {
        if (proceso == null || proceso.getEstado() == null) {
            return "";
        }
        boolean historico = proceso.getEstado() == EstadoProceso.CERRADO && !Boolean.TRUE.equals(proceso.getActivo());
        return Constantes.getMensaje("proceso.estado." + (historico ? "HISTORICO" : proceso.getEstado()));
    }

    /** Todos los requisitos se cumplen. */
    public boolean isPuedeConvocar() {
        return !requisitos.isEmpty() && requisitos.stream().allMatch(r -> r.isCumplido());
    }

    private void cargarConvocatoria() {
        EstadoProceso estado = activoGuardado ? procesoSeleccionado.getEstado() : null;
        requisitos = estado == EstadoProceso.EN_PREPARACION
                ? estadoProcesoService.requisitos(procesoSeleccionado.getId()) : new ArrayList<>();
        puedeVolverAPreparacion = estado == EstadoProceso.EN_CURSO
                && estadoProcesoService.puedeVolverAPreparacion(procesoSeleccionado.getId());
    }

    public void convocar() {
        cambiarEstado(() -> estadoProcesoService.convocar(procesoSeleccionado.getId(), JsfUtil.getIPAddress()),
                "proceso.ok.convocado");
    }

    public void volverAPreparacion() {
        cambiarEstado(() -> estadoProcesoService.volverAPreparacion(procesoSeleccionado.getId(), motivoPreparacion,
                JsfUtil.getIPAddress()), "proceso.ok.preparacion");
    }

    private void cambiarEstado(Runnable cambio, String mensajeOk) {
        try {
            cambio.run();
            motivoPreparacion = null;
            mostrarProceso(procesoElectoralService.obtenerDTOPorId(procesoSeleccionado.getId()));
            procesos = procesoElectoralService.listarDTOs();
            actualizarEstadoGlobal();
            org.primefaces.PrimeFaces.current().ajax().addCallbackParam("estadoCambiado", true);
            JsfUtil.addSuccessMessageFromBundle(mensajeOk);
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("ERROR AL CAMBIAR EL ESTADO DEL PROCESO", e);
            JsfUtil.addErrorMessageFromBundle("proceso.error.operacion");
        }
    }

    /** La etiqueta de todas las páginas y los resultados públicos se leen de la caché: se rehace ya. */
    private void actualizarEstadoGlobal() {
        resultadosPublicosCacheService.refrescarAhora();
        estadoProcesoBean.recargar();
        org.primefaces.PrimeFaces.current().ajax().update("tecEstadoProceso", "tecAvisoPreparacion");
    }

    public void cargarFasesDelProceso() {
        if (procesoSeleccionado != null && procesoSeleccionado.getId() != null) {
            fases = cronogramaService.listarDTOsPorProceso(procesoSeleccionado.getId());
            soloLectura = procesoElectoralService.isCerrado(procesoSeleccionado.getId());
            sinRecintos = Boolean.TRUE.equals(procesoSeleccionado.getActivo()) && !soloLectura
                    && recintoService.activoSinRecintos();
            cargosTribunalPendientes = Boolean.TRUE.equals(procesoSeleccionado.getActivo()) && !soloLectura
                    ? tribunalService.contarCargosPendientes(procesoSeleccionado.getId()) : 0L;
        } else {
            sinRecintos = false;
            cargosTribunalPendientes = 0L;
            fases = new ArrayList<>();
            soloLectura = false;
        }
        cargarConvocatoria();
    }

    public void nuevoProceso() {
        mostrarProceso(null);
    }

    /** Nombre del proceso En preparación que dejaría de ser el activo; se muestra al pedir la confirmación. */
    @Getter
    private String procesoAbiertoActual;

    /**
     * Guarda el proceso. Si con ello se activa y el activo actual sigue En preparación, no guarda nada
     * hasta que se confirme. Si el actual está En curso, el servicio lo rechaza: primero se cierra.
     */
    public void guardarProceso() {
        try {
            if (requiereConfirmarActivacion()) {
                org.primefaces.PrimeFaces.current().ajax().update("frmConfirmarActivacion");
                org.primefaces.PrimeFaces.current().executeScript("PF('dlgConfirmarActivacion').show()");
                return;
            }
        } catch (Exception e) {
            log.error("ERROR AL COMPROBAR EL PROCESO ACTIVO", e);
            JsfUtil.addErrorMessage("No se pudo guardar el proceso");
            return;
        }
        confirmarGuardarProceso();
    }

    boolean requiereConfirmarActivacion() {
        procesoAbiertoActual = null;
        if (procesoSeleccionado == null || !Boolean.TRUE.equals(procesoSeleccionado.getActivo())) {
            return false;
        }
        ProcesoElectoralDTO activo = procesoElectoralService.getActivoDTO();
        if (activo == null || activo.getId().equals(procesoSeleccionado.getId())
                || activo.getEstado() != EstadoProceso.EN_PREPARACION) {
            return false;
        }
        procesoAbiertoActual = activo.getNombre();
        return true;
    }

    public void confirmarGuardarProceso() {
        try {
            ProcesoElectoralDTO p = procesoElectoralService.guardarDesdeDTO(procesoSeleccionado);
            if (p != null) {
                mostrarProceso(p);
                procesos = procesoElectoralService.listarDTOs();
                actualizarEstadoGlobal();
                JsfUtil.addSuccessMessage("Proceso guardado");
            }
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("ERROR AL GUARDAR PROCESO", e);
            JsfUtil.addErrorMessage("No se pudo guardar el proceso");
        }
    }

    public CronogramaFaseDTO nuevaFase() {
        CronogramaFaseDTO f = new CronogramaFaseDTO();
        f.setSeveridad(SeveridadCronograma.INFO);
        f.setPermiteEdicion(false);
        if (procesoSeleccionado != null && procesoSeleccionado.getId() != null) {
            f.setProcesoId(procesoSeleccionado.getId());
        }
        return f;
    }

    public void crearFase() {
        faseSeleccionada = nuevaFase();
    }

    /**
     * Recarga la fase desde BD (en lugar de reusar la referencia del
     * datatable). Evita problemas de PrimeFaces donde el tabView dentro
     * del diálogo no re-renderiza correctamente cuando reusa la misma
     * instancia DTO ya enlazada a otros componentes.
     */
    public void editarFase(CronogramaFaseDTO f) {
        if (f == null || f.getId() == null) {
            this.faseSeleccionada = nuevaFase();
            return;
        }
        CronogramaFaseDTO fresco = cronogramaService.obtenerDTOPorId(f.getId());
        this.faseSeleccionada = (fresco != null) ? fresco : f;
    }

    public void guardarFase() {
        try {
            if (faseSeleccionada == null) {
                JsfUtil.addErrorMessage("No hay fase para guardar");
                return;
            }
            // Solo seteamos procesoId desde el controller en CREACIÓN. En
            // EDICIÓN respetamos el procesoId original del DTO recargado para
            // no mover una fase entre procesos por error.
            if (faseSeleccionada.getId() == null) {
                if (procesoSeleccionado == null || procesoSeleccionado.getId() == null) {
                    JsfUtil.addErrorMessage("Seleccione un proceso electoral antes de crear una fase");
                    return;
                }
                faseSeleccionada.setProcesoId(procesoSeleccionado.getId());
            }
            // Validación delegada al service: errores fatales bloquean,
            // advertencias se muestran como warning sin impedir el guardado.
            CronogramaService.ValidacionFase val = cronogramaService.validar(faseSeleccionada);
            if (!val.esValida()) {
                for (String e : val.getErrores()) {
                    JsfUtil.addErrorMessage(e);
                }
                // Flag para que el oncomplete del botón mantenga el diálogo
                // abierto (los errores de negocio NO disparan args.validationFailed).
                org.primefaces.PrimeFaces.current().ajax().addCallbackParam("faseError", true);
                return;
            }
            for (String w : val.getAdvertencias()) {
                JsfUtil.addWarningMessage(w);
            }

            boolean esEdicion = faseSeleccionada.getId() != null;
            CronogramaFaseDTO p = cronogramaService.guardarDesdeDTO(faseSeleccionada);
            if (p != null) {
                JsfUtil.addSuccessMessage(esEdicion ? "Fase actualizada" : "Fase registrada");
                cargarFasesDelProceso();
                faseSeleccionada = nuevaFase();
            } else {
                JsfUtil.addErrorMessage("No se pudo guardar la fase. Verifique que el proceso exista.");
            }
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
            org.primefaces.PrimeFaces.current().ajax().addCallbackParam("faseError", true);
        } catch (Exception e) {
            log.error("ERROR AL GUARDAR FASE", e);
            JsfUtil.addErrorMessage("Error inesperado al guardar la fase: " + e.getMessage());
        }
    }

    public void eliminarFase(CronogramaFaseDTO f) {
        try {
            if (f == null || f.getId() == null) {
                JsfUtil.addWarningMessage("No se pudo identificar la fase a eliminar");
                return;
            }
            CronogramaFaseDTO eliminada = cronogramaService.eliminarPorId(f.getId());
            cargarFasesDelProceso();
            if (eliminada != null) {
                JsfUtil.addSuccessMessage("Fase eliminada");
            } else {
                JsfUtil.addWarningMessage("La fase ya no existe en el sistema");
            }
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("ERROR AL ELIMINAR FASE", e);
            JsfUtil.addErrorMessage("No se pudo eliminar la fase");
        }
    }
}
