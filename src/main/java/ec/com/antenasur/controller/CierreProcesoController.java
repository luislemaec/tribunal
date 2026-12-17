package ec.com.antenasur.controller;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.MesaCierreDTO;
import ec.com.antenasur.dto.PasoCierreDTO;
import ec.com.antenasur.dto.PasoCierreDTO.Paso;
import ec.com.antenasur.dto.ResultadoFinalDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.model.tec.Documentos;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.service.tec.CierreProcesoService;
import ec.com.antenasur.service.tec.ResultadosPublicosCacheService;
import ec.com.antenasur.util.JsfUtil;
import ec.com.antenasur.util.RepositorioDocumentos;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * Pantalla Cierre del proceso (cierreProceso.xhtml). Las reglas y los permisos los aplica
 * {@link CierreProcesoService}; aquí solo se decide qué se dibuja.
 */
@Named
@ViewScoped
@Slf4j
public class CierreProcesoController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private CierreProcesoService cierreProcesoService;

    @Inject
    private ResultadosPublicosCacheService resultadosPublicosCacheService;

    /** Administrador o Tribunal: ve la pantalla. */
    @Getter
    private boolean autorizado;

    /** Tribunal: justifica, resuelve el empate, cierra y reabre (el servicio lo vuelve a comprobar). */
    @Getter
    private boolean tribunal;

    @Getter
    private CierreProcesoDTO estado;

    /** Recorrido del cierre; se recalcula con el estado. */
    @Getter
    private List<PasoCierreDTO> pasos = new ArrayList<>();

    /** Pestaña abierta: al entrar, la del paso actual. */
    @Getter @Setter
    private int pestana;

    @Getter
    private MesaCierreDTO mesaSeleccionada;

    @Getter @Setter
    private String motivoMesa;

    @Getter @Setter
    private String detalleMesa;

    @Getter @Setter
    private Integer listaEmpateId;

    @Getter @Setter
    private String resolucionEmpate;

    @Getter @Setter
    private String motivoCierre;

    @Getter @Setter
    private String motivoReapertura;

    /** Base reglamentaria que se imprime en las actas; al abrir el diálogo trae la del cierre anterior. */
    @Getter @Setter
    private String baseReglamentaria;

    /** Procesos cerrados anteriores: solo consulta. */
    @Getter
    private List<ProcesoElectoral> anteriores = new ArrayList<>();

    @Getter @Setter
    private Integer anteriorId;

    @Getter
    private ResultadoFinalDTO anterior;

    @PostConstruct
    public void init() {
        var externo = FacesContext.getCurrentInstance().getExternalContext();
        tribunal = externo.isUserInRole("SITEC-Tribunal");
        autorizado = tribunal || externo.isUserInRole("SITEC-Administrador");
        if (autorizado) {
            cargar();
            abrirPasoActual();
            try {
                anteriores = cierreProcesoService.listarAnteriores();
            } catch (Exception e) {
                log.error("ERROR AL LISTAR LOS PROCESOS ANTERIORES", e);
            }
        }
    }

    public void consultarAnterior() {
        anterior = null;
        if (anteriorId == null) {
            return;
        }
        try {
            anterior = cierreProcesoService.consultarAnterior(anteriorId);
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (Exception e) {
            log.error("ERROR AL CONSULTAR EL PROCESO ANTERIOR", e);
            JsfUtil.addErrorMessageFromBundle("cierre.error.anterior");
        }
    }

    private void abrirPasoActual() {
        PasoCierreDTO actual = getPasoActual();
        pestana = actual != null ? actual.getPaso().getPestana() : Paso.ACTAS.getPestana();
    }

    public void cargar() {
        try {
            estado = cierreProcesoService.consultar();
            pasos = estado == null ? new ArrayList<>() : PasoCierreDTO.de(estado);
            if (estado != null && estado.isEmpate()) {
                listaEmpateId = estado.getListaProclamadaId();
                resolucionEmpate = estado.getResolucionEmpate();
            }
        } catch (Exception e) {
            log.error("ERROR AL CONSULTAR EL CIERRE DEL PROCESO", e);
            JsfUtil.addErrorMessageFromBundle("cierre.error.consulta");
        }
    }

    public List<String> getMotivosMesa() {
        return CierreProcesoService.MOTIVOS_NO_COMPUTADA;
    }

    public boolean isDetalleMesaRequerido() {
        return CierreProcesoService.MOTIVO_OTRO.equals(motivoMesa);
    }

    /** Primer paso sin completar; null si el cierre ya terminó. */
    public PasoCierreDTO getPasoActual() {
        return pasos.stream().filter(PasoCierreDTO::isActual).findFirst().orElse(null);
    }

    /** Situación de un paso en una línea, debajo de su nombre. */
    public String detallePaso(PasoCierreDTO paso) {
        return switch (paso.getPaso()) {
            case MESAS -> estado.getTotalMesas() == 0 ? JsfUtil.getMessage("cierre.paso.MESAS.vacio")
                    : JsfUtil.getMessage("cierre.paso.MESAS.avance", estado.getMesasResueltas(), estado.getTotalMesas());
            case RESULTADOS -> {
                ListaCierreDTO lista = estado.getListaProclamada();
                yield lista != null ? lista.getEtiqueta()
                        : JsfUtil.getMessage(estado.isEmpate() ? "cierre.paso.RESULTADOS.empate" : "cierre.paso.RESULTADOS.vacio");
            }
            case FIRMANTES -> JsfUtil.getMessage(estado.isFaltanFirmantes() ? "cierre.paso.FIRMANTES.faltan"
                    : "cierre.paso.FIRMANTES.completos");
            case CIERRE -> JsfUtil.getMessage(estado.isCerrado() ? "cierre.paso.CIERRE.cerrado" : "cierre.paso.CIERRE.abierto");
            case ACTAS -> JsfUtil.getMessage("cierre.paso.ACTAS.avance", estado.getActasFirmadas());
        };
    }

    /** Qué hay que hacer ahora, en una frase. */
    public String getIndicacion() {
        PasoCierreDTO actual = getPasoActual();
        if (actual == null) {
            return JsfUtil.getMessage("cierre.siguiente.completo");
        }
        return switch (actual.getPaso()) {
            case MESAS -> estado.getTotalMesas() == 0 ? JsfUtil.getMessage("cierre.mesas.sinMesas")
                    : JsfUtil.getMessage("cierre.bloqueo.mesas", estado.getMesasPendientes());
            case RESULTADOS -> JsfUtil.getMessage(estado.isEmpate() ? "cierre.bloqueo.empate" : "cierre.bloqueo.votos");
            case FIRMANTES -> JsfUtil.getMessage("cierre.bloqueo.firmantes");
            case CIERRE -> JsfUtil.getMessage(tribunal ? "cierre.siguiente.cerrar" : "cierre.listo");
            case ACTAS -> JsfUtil.getMessage(estado.isActasDisponibles() ? "cierre.actas.firmadas.detalle"
                    : "cierre.actas.noDisponibles");
        };
    }

    public String etiquetaEstado(MesaCierreDTO mesa) {
        if (mesa == null || mesa.getEstado() == null) {
            return JsfUtil.getMessage("cierre.mesa.sinAbrir");
        }
        if (mesa.isCerradaSinValidar()) {
            return JsfUtil.getMessage("cierre.mesa.sinValidar");
        }
        return JsfUtil.getMessage("escrutinio.estado." + mesa.getEstado().name());
    }

    public void prepararJustificacion(MesaCierreDTO mesa) {
        mesaSeleccionada = mesa;
        motivoMesa = null;
        detalleMesa = null;
    }

    public void justificarMesa() {
        if (mesaSeleccionada == null) {
            return;
        }
        ejecutar(() -> cierreProcesoService.justificarMesa(mesaSeleccionada.getMesaId(), motivoMesa, detalleMesa,
                JsfUtil.getIPAddress()), "cierre.ok.justificada", "mesaJustificada", false);
    }

    public void retirarJustificacion(MesaCierreDTO mesa) {
        if (mesa == null) {
            return;
        }
        ejecutar(() -> cierreProcesoService.retirarJustificacion(mesa.getMesaId(), JsfUtil.getIPAddress()),
                "cierre.ok.retirada", null, false);
    }

    public void resolverEmpate() {
        ejecutar(() -> cierreProcesoService.resolverEmpate(listaEmpateId, resolucionEmpate, JsfUtil.getIPAddress()),
                "cierre.ok.empate", null, false);
    }

    public void prepararCierre() {
        motivoCierre = null;
        baseReglamentaria = estado != null ? estado.getBaseReglamentaria() : null;
    }

    public void cerrar() {
        ejecutar(() -> cierreProcesoService.cerrar(motivoCierre, baseReglamentaria, JsfUtil.getIPAddress()),
                "cierre.ok.cerrado", "procesoCerrado", true);
        if (estado != null && estado.isCerrado()) {
            motivoCierre = null;
            abrirPasoActual();
        }
    }

    public void reabrir() {
        ejecutar(() -> cierreProcesoService.reabrir(motivoReapertura, JsfUtil.getIPAddress()),
                "cierre.ok.reabierto", "procesoReabierto", true);
        if (estado != null && !estado.isCerrado()) {
            motivoReapertura = null;
            abrirPasoActual();
        }
    }

    public void regenerarActas() {
        ejecutar(() -> cierreProcesoService.regenerarActas(JsfUtil.getIPAddress()), "cierre.ok.actas", null, false);
    }

    public void cargarResultadosFirmada(FileUploadEvent event) {
        cargarFirmada(estado != null ? estado.getDocumentoResultadosId() : null, event);
    }

    public void cargarProclamacionFirmada(FileUploadEvent event) {
        cargarFirmada(estado != null ? estado.getDocumentoProclamacionId() : null, event);
    }

    private void cargarFirmada(Integer actaId, FileUploadEvent event) {
        ejecutar(() -> cierreProcesoService.cargarActaFirmada(actaId, event.getFile().getFileName(),
                event.getFile().getContent(), JsfUtil.getIPAddress()), "cierre.ok.firmada", null, false);
    }

    /** Descarga un acta vigente del cierre (botón no ajax con p:fileDownload). */
    public StreamedContent descargarActa(Integer documentoId) {
        return descargar(() -> cierreProcesoService.obtenerActa(documentoId));
    }

    /** Descarga un acta del proceso anterior consultado. */
    public StreamedContent descargarActaAnterior(Integer documentoId) {
        return descargar(() -> cierreProcesoService.obtenerActaAnterior(anteriorId, documentoId));
    }

    private StreamedContent descargar(java.util.function.Supplier<Documentos> consulta) {
        try {
            Documentos documento = consulta.get();
            byte[] contenido;
            try (InputStream entrada = RepositorioDocumentos.abrirLectura(documento.getPath())) {
                contenido = entrada.readAllBytes();
            }
            return DefaultStreamedContent.builder().name(documento.getNombre() + ".pdf").contentType("application/pdf")
                    .stream(() -> new ByteArrayInputStream(contenido)).build();
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (jakarta.ejb.EJBAccessException e) {
            JsfUtil.addErrorMessageFromBundle("cierre.error.noAutorizado");
        } catch (Exception e) {
            log.error("ERROR AL DESCARGAR EL ACTA DEL CIERRE", e);
            JsfUtil.addErrorMessageFromBundle("cierre.error.actaNoDisponible");
        }
        return null;
    }

    /**
     * Ejecuta la operación, recarga el estado y, si cambió el cierre, actualiza en el acto la caché de
     * resultados públicos (ya confirmada la transacción del servicio).
     */
    private void ejecutar(Runnable operacion, String claveOk, String callback, boolean refrescarPublico) {
        try {
            operacion.run();
            if (refrescarPublico) {
                try {
                    resultadosPublicosCacheService.refrescarAhora();
                } catch (Exception e) {
                    log.error("ERROR AL ACTUALIZAR LA CACHE PUBLICA TRAS EL CIERRE", e);
                }
            }
            JsfUtil.addSuccessMessageFromBundle(claveOk);
            if (callback != null) {
                org.primefaces.PrimeFaces.current().ajax().addCallbackParam(callback, true);
            }
        } catch (NegocioException e) {
            JsfUtil.addErrorMessage(e.getMessage());
        } catch (jakarta.ejb.EJBAccessException e) {
            JsfUtil.addErrorMessageFromBundle("cierre.error.noAutorizado");
        } catch (Exception e) {
            log.error("ERROR EN EL CIERRE DEL PROCESO", e);
            JsfUtil.addErrorMessageFromBundle("cierre.error.consulta");
        }
        cargar();
    }
}
