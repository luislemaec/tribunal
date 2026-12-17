package ec.com.antenasur.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto;
import ec.com.antenasur.dto.ActaCierreDatosDTO.FilaMesa;
import lombok.Getter;
import lombok.Setter;

/**
 * Resultados finales de un proceso cerrado tal como quedaron al cerrarlo. Se guarda en
 * {@code tec.proceso_resultado_final} (ver {@code ResultadoFinalJson}): no depende de que después
 * cambien los nombres de personas o iglesias, que son comunes a todos los procesos.
 */
@Getter
@Setter
public class ResultadoFinalDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer procesoId;
    private String procesoNombre;
    private Date fechaCierre;
    private String usuarioCierre;
    private String presidenteTribunal;
    private String secretarioTribunal;
    private String resolucionEmpate;
    private long totalMesas;
    private long mesasOficiales;
    private long mesasNoComputadas;
    private long empadronados;
    private long empadronadosComputados;
    private long votosValidos;
    private long votosBlancos;
    private long votosNulos;
    /** Todas las listas del proceso con sus candidatos, por votos. */
    private List<ListaFinal> listas = new ArrayList<>();
    private List<FilaMesa> mesas = new ArrayList<>();

    /** Actas vigentes del cierre; no forman parte de la copia. */
    private Integer documentoResultadosId;
    private Integer documentoProclamacionId;
    private Integer documentoResultadosFirmadaId;
    private Integer documentoProclamacionFirmadaId;

    public long getVotosEmitidos() {
        return votosValidos + votosBlancos + votosNulos;
    }

    /** Lista proclamada, o null. */
    public ListaFinal getProclamada() {
        return listas.stream().filter(ListaFinal::isProclamada).findFirst().orElse(null);
    }

    @Getter
    @Setter
    public static class ListaFinal implements Serializable {
        private static final long serialVersionUID = 1L;
        private Integer listaId;
        private String numero;
        private String nombre;
        private String slogan;
        private long votos;
        private BigDecimal porcentaje = BigDecimal.ZERO;
        private int posicion;
        private boolean proclamada;
        private List<CandidatoElecto> candidatos = new ArrayList<>();

        public String getEtiqueta() {
            return new ListaCierreDTO(listaId, numero, nombre, 0, votos).getEtiqueta();
        }
    }
}
