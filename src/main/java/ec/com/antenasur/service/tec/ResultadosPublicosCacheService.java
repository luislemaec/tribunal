package ec.com.antenasur.service.tec;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.ResultadoCategoriaPublicaDTO;
import ec.com.antenasur.dto.ResultadoMesaPublicaDTO;
import ec.com.antenasur.dto.ResultadoPublicoSnapshotDTO;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import jakarta.annotation.PostConstruct;
import jakarta.ejb.ConcurrencyManagement;
import jakarta.ejb.ConcurrencyManagementType;
import jakarta.ejb.DependsOn;
import jakarta.ejb.Lock;
import jakarta.ejb.LockType;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.inject.Inject;
import lombok.extern.slf4j.Slf4j;

@Singleton
@Startup
@DependsOn("FlywayMigrationRunner")
@ConcurrencyManagement(ConcurrencyManagementType.CONTAINER)
@Slf4j
public class ResultadosPublicosCacheService {


    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Inject
    private ec.com.antenasur.facade.tec.ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private EscrutinioService escrutinioService;

    @Inject
    private PadronService padronService;

    @Inject
    private CronogramaFaseFacade cronogramaFaseFacade;

    @Inject
    private ec.com.antenasur.facade.tec.ListaFacade listaFacade;

    @Inject
    private ec.com.antenasur.facade.tec.CandidatoFacade candidatoFacade;

    @Inject
    private ec.com.antenasur.facade.tec.ProcesoResultadoFinalFacade resultadoFinalFacade;

    @Inject
    private ec.com.antenasur.facade.tec.MesaNoComputadaFacade mesaNoComputadaFacade;

    @Inject
    private ec.com.antenasur.facade.tec.EscrutinioCabeceraFacade escrutinioCabeceraFacade;

    /**
     * Con el proceso cerrado los resultados ya no cambian: la caché se reconstruye solo cada
     * 10 minutos (por si se reabre el proceso o cambia el proceso activo). El cierre y la
     * reapertura llaman a {@link #refrescarAhora()} para reflejarse de inmediato.
     */
    private static final long INTERVALO_PROCESO_CERRADO_MS = 10L * 60L * 1000L;

    private ResultadoPublicoSnapshotDTO snapshot = crearSnapshotVacio();
    private long ultimaReconstruccionMs;

    /** Procesos cerrados que ya no son el activo, del más reciente al más antiguo. No cambian: se arman una vez. */
    private java.util.Map<Integer, ResultadoPublicoSnapshotDTO> anteriores = new java.util.LinkedHashMap<>();

    @PostConstruct
    public void init() {
        refrescarSeguro();
    }

    @Schedule(hour = "*", minute = "*", second = "0,30", persistent = false)
    @Lock(LockType.WRITE)
    public void refrescarProgramado() {
        // Con el proceso cerrado, la reconstrucción programada se espacia (los resultados ya no cambian).
        if (snapshot.isProcesoCerrado()
                && System.currentTimeMillis() - ultimaReconstruccionMs < INTERVALO_PROCESO_CERRADO_MS) {
            return;
        }
        refrescarSeguro();
    }

    /** Reconstruye la caché en el acto (cierre o reapertura del proceso). */
    @Lock(LockType.WRITE)
    public void refrescarAhora() {
        refrescarSeguro();
    }

    @Lock(LockType.READ)
    public ResultadoPublicoSnapshotDTO obtenerSnapshot() {
        return copiarSnapshot(snapshot);
    }

    /** Resultados publicables de un proceso: el activo o uno anterior cerrado; null si no es ninguno de ellos. */
    @Lock(LockType.READ)
    public ResultadoPublicoSnapshotDTO obtenerSnapshot(Integer procesoId) {
        if (procesoId == null || esActivo(procesoId)) {
            return copiarSnapshot(snapshot);
        }
        ResultadoPublicoSnapshotDTO anterior = anteriores.get(procesoId);
        return anterior == null ? null : copiarSnapshot(anterior);
    }

    /** Procesos que el público puede consultar: el activo primero y luego los anteriores cerrados. */
    @Lock(LockType.READ)
    public List<ProcesoElectoralDTO> listarProcesosPublicos() {
        List<ProcesoElectoralDTO> procesos = new ArrayList<>();
        if (snapshot.getProcesoActivo() != null) {
            procesos.add(ProcesoElectoralDTO.fromEntity(snapshot.getProcesoActivo()));
        }
        for (ResultadoPublicoSnapshotDTO anterior : anteriores.values()) {
            if (!esActivo(anterior.getProcesoActivo().getId())) {
                procesos.add(ProcesoElectoralDTO.fromEntity(anterior.getProcesoActivo()));
            }
        }
        return procesos;
    }

    /** Proceso que se muestra al entrar; null si no hay ninguno. */
    @Lock(LockType.READ)
    public Integer procesoInicialId() {
        return procesoInicial(snapshot, anteriores.keySet(), new Date());
    }

    /**
     * El activo; pero mientras no tenga resultados ni fecha de votación programada, el último proceso
     * cerrado, para que sus resultados no desaparezcan al activar uno nuevo.
     */
    static Integer procesoInicial(ResultadoPublicoSnapshotDTO activo, java.util.Collection<Integer> anteriores, Date ahora) {
        Integer activoId = activo.getProcesoActivo() != null ? activo.getProcesoActivo().getId() : null;
        boolean sinNadaQueMostrar = activoId == null
                || (activo.getFinSufragio() == null && !activo.isPublicacionHabilitada(ahora));
        return sinNadaQueMostrar && !anteriores.isEmpty() ? anteriores.iterator().next() : activoId;
    }

    private boolean esActivo(Integer procesoId) {
        return snapshot.getProcesoActivo() != null && procesoId.equals(snapshot.getProcesoActivo().getId());
    }

    private void refrescarSeguro() {
        try {
            snapshot = construirSnapshot(procesoElectoralService.getActivo());
            ultimaReconstruccionMs = System.currentTimeMillis();
        } catch (Exception e) {
            log.error("ERROR AL REFRESCAR CACHE DE RESULTADOS PUBLICOS", e);
        }
        refrescarAnteriores();
    }

    /** Un fallo en un proceso anterior lo deja sin publicar, sin afectar al activo ni a los demás. */
    private void refrescarAnteriores() {
        try {
            java.util.Map<Integer, ResultadoPublicoSnapshotDTO> nuevos = new java.util.LinkedHashMap<>();
            for (ProcesoElectoral proceso : procesoElectoralFacade.listarCerradosNoActivos()) {
                ResultadoPublicoSnapshotDTO previo = anteriores.get(proceso.getId());
                if (previo == null) {
                    try {
                        previo = construirSnapshot(proceso);
                    } catch (Exception e) {
                        log.error("ERROR AL ARMAR LOS RESULTADOS PUBLICOS DEL PROCESO {}", proceso.getId(), e);
                        continue;
                    }
                }
                nuevos.put(proceso.getId(), previo);
            }
            anteriores = nuevos;
        } catch (Exception e) {
            log.error("ERROR AL CONSULTAR LOS PROCESOS ANTERIORES PUBLICOS", e);
        }
    }

    private ResultadoPublicoSnapshotDTO construirSnapshot(ProcesoElectoral procesoActivo) {
        ResultadoPublicoSnapshotDTO nuevo = crearSnapshotVacio();
        nuevo.setProcesoActivo(procesoActivo);
        nuevo.setUltimaActualizacion(new Date());
        if (procesoActivo == null || procesoActivo.getId() == null) {
            return nuevo;
        }
        Integer procesoId = procesoActivo.getId();
        // Cerrado por el Tribunal: resultados finales (la página deja de actualizarse sola).
        nuevo.setProcesoCerrado(procesoActivo.isProcesoCerrado());
        nuevo.setFechaCierre(procesoActivo.isProcesoCerrado() ? procesoActivo.getFechaCierre() : null);
        if (procesoActivo.isProcesoCerrado()) {
            completarResultadosFinales(nuevo, procesoActivo);
        }
        var faseSufragio = cronogramaFaseFacade.getFasePorTipo(procesoId, FaseElectoral.SUFRAGIO);
        if (faseSufragio != null && Boolean.TRUE.equals(faseSufragio.getEstado())) {
            nuevo.setInicioSufragio(faseSufragio.getFechaInicio());
            nuevo.setFinSufragio(faseSufragio.getFechaFin());
        }
        // Una sola consulta de categorías: de ella salen las listas y los blancos/nulos.
        List<ResultadoCategoriaPublicaDTO> categorias = escrutinioService.obtenerCategoriasPublicas(procesoId);
        List<ResultadoCategoriaPublicaDTO> resultados = EscrutinioService.soloListas(categorias);
        List<ResultadoMesaPublicaDTO> mesasCerradas = escrutinioService.listarMesasCerradasPublicas(procesoId);
        long totalVotosRegistrados = 0L;
        for (ResultadoCategoriaPublicaDTO resultado : resultados) {
            totalVotosRegistrados += resultado.getTotalVotos() != null ? resultado.getTotalVotos() : 0L;
        }
        long totalBlancos = 0L;
        long totalNulos = 0L;
        for (ResultadoCategoriaPublicaDTO categoria : categorias) {
            String clase = EscrutinioService.clasificarCategoriaPublica(categoria.getTipo(), categoria.getCategoria());
            long votos = categoria.getTotalVotos() != null ? categoria.getTotalVotos() : 0L;
            if (EscrutinioService.CLASE_BLANCOS.equals(clase)) {
                totalBlancos += votos;
            } else if (EscrutinioService.CLASE_NULOS.equals(clase)) {
                totalNulos += votos;
            }
        }
        nuevo.setTotalVotosBlancos(totalBlancos);
        nuevo.setTotalVotosNulos(totalNulos);
        long totalMesasProceso = padronService.contarMesasPorProceso(procesoId);
        long totalMesasCerradas = escrutinioService.contarMesasCerradasPorProceso(procesoId);
        BigDecimal porcentaje = calcularPorcentajeMesasCerradas(totalMesasProceso, totalMesasCerradas);

        nuevo.setResultados(resultados);
        nuevo.setMesasCerradas(mesasCerradas);
        nuevo.setTotalMesasProceso(totalMesasProceso);
        nuevo.setTotalMesasCerradas(totalMesasCerradas);
        nuevo.setTotalVotosRegistrados(totalVotosRegistrados);
        nuevo.setPorcentajeMesasCerradas(porcentaje);
        nuevo.setPorcentajeMesasCerradasEntero(porcentaje.setScale(0, RoundingMode.HALF_UP).intValue());
        nuevo.setResultadosChartModel(construirModeloGraficoResultados(resultados));
        return nuevo;
    }

    /**
     * Proceso cerrado: lista proclamada, candidatos electos y mesas no computadas. Se lee con los
     * facades (el refresco programado corre sin usuario y los servicios exigen rol).
     */
    private void completarResultadosFinales(ResultadoPublicoSnapshotDTO nuevo, ProcesoElectoral proceso) {
        ec.com.antenasur.dto.ResultadoFinalDTO.ListaFinal proclamada = proclamadaGuardada(proceso.getId());
        Integer listaId = proceso.getListaProclamadaId();
        ec.com.antenasur.model.tec.Lista lista = listaId != null ? listaFacade.find(listaId) : null;
        if (proclamada != null) {
            // Con los nombres del cierre, aunque después cambien los de las personas o iglesias.
            nuevo.setListaProclamadaNumero(proclamada.getNumero());
            nuevo.setListaProclamadaNombre(proclamada.getNombre());
            nuevo.setResolucionEmpate(proceso.getResolucionEmpate());
            nuevo.setElectos(proclamada.getCandidatos());
        } else if (lista != null) {
            nuevo.setListaProclamadaNumero(lista.getNumero());
            nuevo.setListaProclamadaNombre(lista.getNombre());
            nuevo.setResolucionEmpate(proceso.getResolucionEmpate());
            nuevo.setElectos(ReglasCierreProceso.electos(candidatoFacade.listarPorListaYProceso(listaId, proceso.getId())));
        }
        java.util.Map<Integer, ec.com.antenasur.dto.MesaPreliminarDTO> mesas = new java.util.HashMap<>();
        for (ec.com.antenasur.dto.MesaPreliminarDTO mesa : escrutinioCabeceraFacade.listarMesasPreliminares(proceso.getId())) {
            mesas.put(mesa.mesaId(), mesa);
        }
        List<ResultadoPublicoSnapshotDTO.MesaNoComputadaPublica> noComputadas = new ArrayList<>();
        for (ec.com.antenasur.model.tec.MesaNoComputada justificada : mesaNoComputadaFacade.listarVigentes(proceso.getId())) {
            ec.com.antenasur.dto.MesaPreliminarDTO mesa = mesas.get(justificada.getMesaId());
            if (mesa == null || mesa.oficial()) {
                continue;
            }
            ResultadoPublicoSnapshotDTO.MesaNoComputadaPublica fila = new ResultadoPublicoSnapshotDTO.MesaNoComputadaPublica();
            fila.setCanton(mesa.canton());
            fila.setParroquia(mesa.parroquia());
            fila.setRecinto(mesa.recinto());
            fila.setMesa(mesa.mesa());
            fila.setMotivo(justificada.getMotivo());
            noComputadas.add(fila);
        }
        nuevo.setMesasNoComputadas(noComputadas);
    }

    private ec.com.antenasur.dto.ResultadoFinalDTO.ListaFinal proclamadaGuardada(Integer procesoId) {
        var copia = resultadoFinalFacade.buscarVigente(procesoId);
        return copia == null ? null : ResultadoFinalJson.leer(copia).getProclamada();
    }

    private ResultadoPublicoSnapshotDTO crearSnapshotVacio() {
        ResultadoPublicoSnapshotDTO dto = new ResultadoPublicoSnapshotDTO();
        dto.setUltimaActualizacion(new Date());
        return dto;
    }

    private ResultadoPublicoSnapshotDTO copiarSnapshot(ResultadoPublicoSnapshotDTO origen) {
        ResultadoPublicoSnapshotDTO copia = new ResultadoPublicoSnapshotDTO();
        if (origen == null) {
            return copia;
        }
        copia.setProcesoActivo(origen.getProcesoActivo());
        copia.setResultados(new ArrayList<>(origen.getResultados()));
        copia.setMesasCerradas(new ArrayList<>(origen.getMesasCerradas()));
        copia.setTotalMesasProceso(origen.getTotalMesasProceso());
        copia.setTotalMesasCerradas(origen.getTotalMesasCerradas());
        copia.setTotalVotosRegistrados(origen.getTotalVotosRegistrados());
        copia.setTotalVotosBlancos(origen.getTotalVotosBlancos());
        copia.setTotalVotosNulos(origen.getTotalVotosNulos());
        copia.setPorcentajeMesasCerradas(origen.getPorcentajeMesasCerradas());
        copia.setPorcentajeMesasCerradasEntero(origen.getPorcentajeMesasCerradasEntero());
        copia.setResultadosChartModel(origen.getResultadosChartModel());
        copia.setUltimaActualizacion(origen.getUltimaActualizacion());
        copia.setInicioSufragio(origen.getInicioSufragio());
        copia.setFinSufragio(origen.getFinSufragio());
        copia.setProcesoCerrado(origen.isProcesoCerrado());
        copia.setFechaCierre(origen.getFechaCierre());
        copia.setListaProclamadaNumero(origen.getListaProclamadaNumero());
        copia.setListaProclamadaNombre(origen.getListaProclamadaNombre());
        copia.setResolucionEmpate(origen.getResolucionEmpate());
        copia.setElectos(new ArrayList<>(origen.getElectos()));
        copia.setMesasNoComputadas(new ArrayList<>(origen.getMesasNoComputadas()));
        return copia;
    }

    private BigDecimal calcularPorcentajeMesasCerradas(long totalMesasProceso, long totalMesasCerradas) {
        if (totalMesasProceso <= 0L) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(totalMesasCerradas)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(totalMesasProceso), 2, RoundingMode.HALF_UP);
    }

    /**
     * Configuración Chart.js del gráfico de votos por lista. No incluye colores: los aplica
     * en el navegador el extender {@code tecGraficoTema} (graficos-tema.js) con las variables
     * del tema activo, de modo que el gráfico sigue al tema elegido por el usuario.
     */
    private String construirModeloGraficoResultados(List<ResultadoCategoriaPublicaDTO> resultados) {
        StringBuilder labels = new StringBuilder();
        StringBuilder data = new StringBuilder();
        for (int i = 0; i < resultados.size(); i++) {
            ResultadoCategoriaPublicaDTO item = resultados.get(i);
            if (i > 0) {
                labels.append(',');
                data.append(',');
            }
            labels.append('"').append(escaparJson(item.getCategoria())).append('"');
            data.append(item.getTotalVotos() != null ? item.getTotalVotos() : 0L);
        }
        return "{"
                + "\"type\":\"bar\","
                + "\"data\":{"
                + "\"labels\":[" + labels + "],"
                + "\"datasets\":[{"
                + "\"label\":\"Votos por lista\","
                + "\"data\":[" + data + "],"
                + "\"borderWidth\":1,"
                + "\"borderRadius\":6"
                + "}]"
                + "},"
                + "\"options\":{"
                + "\"responsive\":true,"
                + "\"maintainAspectRatio\":false,"
                + "\"plugins\":{"
                + "\"legend\":{\"display\":false},"
                + "\"tooltip\":{\"enabled\":true}"
                + "},"
                + "\"scales\":{"
                + "\"x\":{\"grid\":{\"display\":false},\"ticks\":{\"font\":{\"weight\":\"bold\"}}},"
                + "\"y\":{\"beginAtZero\":true,\"ticks\":{\"precision\":0}}"
                + "}"
                + "}"
                + "}";
    }

    private String escaparJson(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
    }
}
