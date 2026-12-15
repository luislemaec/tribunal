package ec.com.antenasur.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import ec.com.antenasur.model.tec.ProcesoElectoral;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResultadoPublicoSnapshotDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private ProcesoElectoral procesoActivo;
    private List<ResultadoCategoriaPublicaDTO> resultados = new ArrayList<>();
    private List<ResultadoMesaPublicaDTO> mesasCerradas = new ArrayList<>();
    private long totalMesasProceso;
    private long totalMesasCerradas;
    /** Votos válidos: suma de los votos de las listas. */
    private long totalVotosRegistrados;
    /** Votos en blanco y nulos: informativos, no se asignan a ninguna lista. */
    private long totalVotosBlancos;
    private long totalVotosNulos;
    private BigDecimal porcentajeMesasCerradas = BigDecimal.ZERO;
    private int porcentajeMesasCerradasEntero;
    private String resultadosChartModel = "{}";
    private Date ultimaActualizacion;
    /** Fase SUFRAGIO del cronograma: los resultados se publican desde {@code finSufragio}. */
    private Date inicioSufragio;
    private Date finSufragio;
    /**
     * Proceso cerrado por el Tribunal: los resultados son finales. La página pública deja
     * de actualizarse sola y la caché ya no se reconstruye cada 30 segundos.
     */
    private boolean procesoCerrado;
    private Date fechaCierre;
    /** Con el proceso cerrado: lista proclamada, resolución del empate (si lo hubo) y candidatos electos. */
    private String listaProclamadaNumero;
    private String listaProclamadaNombre;
    private String resolucionEmpate;
    private List<ActaCierreDatosDTO.CandidatoElecto> electos = new ArrayList<>();
    /** Mesas que el Tribunal declaró no computadas (solo el motivo del catálogo, sin el detalle interno). */
    private List<MesaNoComputadaPublica> mesasNoComputadas = new ArrayList<>();

    /**
     * Los resultados son públicos solo desde el fin del sufragio. Sin fase SUFRAGIO activa
     * con fecha de fin, no se publican. Cerrado el proceso se publican siempre: ya son finales
     * y no dependen del cronograma.
     */
    public boolean isPublicacionHabilitada(Date ahora) {
        return procesoCerrado || (finSufragio != null && ahora != null && !ahora.before(finSufragio));
    }

    @Getter
    @Setter
    public static class MesaNoComputadaPublica implements Serializable {
        private static final long serialVersionUID = 1L;
        private String canton;
        private String parroquia;
        private String recinto;
        private String mesa;
        private String motivo;
    }
}
