package ec.com.antenasur.controller;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.ResultadoCategoriaPublicaDTO;
import ec.com.antenasur.dto.ResultadoMesaPublicaDTO;
import ec.com.antenasur.dto.ResultadoPublicoSnapshotDTO;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.service.tec.ResultadosPublicosCacheService;
import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Named
@ViewScoped
@Slf4j
public class ResultadoPublicoController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private ResultadosPublicosCacheService resultadosPublicosCacheService;

    /** Proceso que se está consultando: el activo o uno anterior cerrado. */
    @Getter
    private ProcesoElectoral procesoActivo;

    @Getter
    private List<ProcesoElectoralDTO> procesos = new ArrayList<>();

    @Getter
    @Setter
    private Integer procesoElegidoId;

    @Getter
    private List<ResultadoCategoriaPublicaDTO> resultados = new ArrayList<>();

    @Getter
    private List<ResultadoMesaPublicaDTO> mesasCerradas = new ArrayList<>();

    @Getter
    @Setter
    private String cantonFiltro;

    @Getter
    @Setter
    private String parroquiaFiltro;

    @Getter
    @Setter
    private String recintoFiltro;

    @Getter
    private BigDecimal porcentajeMesasCerradas = BigDecimal.ZERO;

    @Getter
    private int porcentajeMesasCerradasEntero;

    @Getter
    private long totalMesasProceso;

    @Getter
    private long totalMesasCerradas;

    @Getter
    private long totalVotosRegistrados;

    @Getter
    private String resultadosChartModel = "{}";

    @Getter
    private Date ultimaActualizacion;

    /** Proceso cerrado: resultados finales, la pantalla deja de actualizarse sola. */
    @Getter
    private boolean procesoCerrado;

    @Getter
    private Date fechaCierre;

    /** Terminó la votación (o el proceso está cerrado): se pueden mostrar los votos. */
    @Getter
    private boolean publicado;

    @Getter
    private Date finSufragio;

    @PostConstruct
    public void init() {
        procesoElegidoId = resultadosPublicosCacheService.procesoInicialId();
        actualizar();
    }

    /** Cambio de proceso en el selector: los filtros de zona son del anterior. */
    public void seleccionarProceso() {
        limpiarFiltrosMesas();
        actualizar();
    }

    public void actualizar() {
        try {
            procesos = resultadosPublicosCacheService.listarProcesosPublicos();
            ResultadoPublicoSnapshotDTO snapshot = resultadosPublicosCacheService.obtenerSnapshot(procesoElegidoId);
            if (snapshot == null) {
                // El elegido ya no se publica: se vuelve al activo.
                snapshot = resultadosPublicosCacheService.obtenerSnapshot();
            }
            procesoActivo = snapshot.getProcesoActivo();
            procesoElegidoId = procesoActivo != null ? procesoActivo.getId() : null;
            porcentajeMesasCerradas = snapshot.getPorcentajeMesasCerradas() != null
                    ? snapshot.getPorcentajeMesasCerradas() : BigDecimal.ZERO;
            porcentajeMesasCerradasEntero = snapshot.getPorcentajeMesasCerradasEntero();
            resultados = snapshot.getResultados();
            mesasCerradas = snapshot.getMesasCerradas();
            totalMesasProceso = snapshot.getTotalMesasProceso();
            totalMesasCerradas = snapshot.getTotalMesasCerradas();
            totalVotosRegistrados = snapshot.getTotalVotosRegistrados();
            resultadosChartModel = snapshot.getResultadosChartModel();
            ultimaActualizacion = snapshot.getUltimaActualizacion();
            procesoCerrado = snapshot.isProcesoCerrado();
            fechaCierre = snapshot.getFechaCierre();
            finSufragio = snapshot.getFinSufragio();
            // La misma regla del portal (resultados.json): sin votos ni mesas hasta que termine la votación.
            publicado = snapshot.isPublicacionHabilitada(new Date());
            if (!publicado) {
                resultados = new ArrayList<>();
                mesasCerradas = new ArrayList<>();
                totalMesasCerradas = 0L;
                totalVotosRegistrados = 0L;
                resultadosChartModel = "{}";
                porcentajeMesasCerradas = BigDecimal.ZERO;
                porcentajeMesasCerradasEntero = 0;
            }
        } catch (Exception e) {
            log.error("ERROR AL ACTUALIZAR RESULTADOS PUBLICOS", e);
        }
    }

    public boolean isHayProcesoActivo() {
        return procesoActivo != null && procesoActivo.getId() != null;
    }

    public long getTotalMesasPendientes() {
        long pendientes = totalMesasProceso - totalMesasCerradas;
        return Math.max(pendientes, 0L);
    }

    public void limpiarFiltrosMesas() {
        cantonFiltro = null;
        parroquiaFiltro = null;
        recintoFiltro = null;
    }

    public void onCantonFiltroChange() {
        parroquiaFiltro = null;
        recintoFiltro = null;
    }

    public void onParroquiaFiltroChange() {
        recintoFiltro = null;
    }

    public List<String> getCantonesFiltro() {
        Set<String> valores = new LinkedHashSet<>();
        for (ResultadoMesaPublicaDTO mesa : mesasCerradas) {
            agregarValorFiltro(valores, mesa.getCanton());
        }
        return new ArrayList<>(valores);
    }

    public List<String> getParroquiasFiltro() {
        Set<String> valores = new LinkedHashSet<>();
        for (ResultadoMesaPublicaDTO mesa : mesasCerradas) {
            if (coincideFiltro(cantonFiltro, mesa.getCanton())) {
                agregarValorFiltro(valores, mesa.getParroquia());
            }
        }
        return new ArrayList<>(valores);
    }

    public List<String> getRecintosFiltro() {
        Set<String> valores = new LinkedHashSet<>();
        for (ResultadoMesaPublicaDTO mesa : mesasCerradas) {
            if (coincideFiltro(cantonFiltro, mesa.getCanton())
                    && coincideFiltro(parroquiaFiltro, mesa.getParroquia())) {
                agregarValorFiltro(valores, mesa.getRecinto());
            }
        }
        return new ArrayList<>(valores);
    }

    public List<ResultadoMesaPublicaDTO> getMesasCerradasFiltradas() {
        List<ResultadoMesaPublicaDTO> filtradas = new ArrayList<>();
        for (ResultadoMesaPublicaDTO mesa : mesasCerradas) {
            if (coincideFiltro(cantonFiltro, mesa.getCanton())
                    && coincideFiltro(parroquiaFiltro, mesa.getParroquia())
                    && coincideFiltro(recintoFiltro, mesa.getRecinto())) {
                filtradas.add(mesa);
            }
        }
        return filtradas;
    }

    private void agregarValorFiltro(Set<String> valores, String valor) {
        if (valor != null && !valor.isBlank()) {
            valores.add(valor);
        }
    }

    private boolean coincideFiltro(String filtro, String valor) {
        return filtro == null || filtro.isBlank() || filtro.equals(valor);
    }

}
