package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * Datos de las actas del cierre del proceso (resultados finales y proclamación). Los arma
 * {@code ActasCierreProcesoService} a partir del estado del cierre y de los votos oficiales; los
 * imprime {@code ActasCierreProcesoPdf}.
 */
@Getter
@Setter
public class ActaCierreDatosDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Estado del proceso ya cerrado: ranking, mesas no computadas, totales y datos del cierre. */
    private CierreProcesoDTO estado;
    private long votosBlancos;
    private long votosNulos;
    /** Todas las mesas del proceso, computadas y no computadas, por cantón, parroquia, recinto y mesa. */
    private List<FilaMesa> mesas = new ArrayList<>();
    /** Candidatos de la lista proclamada, en el orden de las dignidades. */
    private List<CandidatoElecto> electos = new ArrayList<>();
    private Date fechaGeneracion;

    public long getVotosEmitidos() {
        return (estado != null ? estado.getVotosValidos() : 0L) + votosBlancos + votosNulos;
    }

    /** Participación sobre los empadronados de las mesas computadas, con dos decimales. */
    public double getParticipacion() {
        long base = estado != null ? estado.getEmpadronadosComputados() : 0L;
        return base <= 0 ? 0d : Math.round(getVotosEmitidos() * 10000d / base) / 100d;
    }

    /** Una mesa del proceso. Las no computadas no suman votos y traen el motivo. */
    @Getter
    @Setter
    public static class FilaMesa implements Serializable {
        private static final long serialVersionUID = 1L;
        private Integer mesaId;
        private String canton;
        private String parroquia;
        private String recinto;
        private String mesa;
        private long empadronados;
        private boolean computada;
        private long votosValidos;
        private long votosBlancos;
        private long votosNulos;
        private String motivoNoComputada;

        public long getVotosEmitidos() {
            return votosValidos + votosBlancos + votosNulos;
        }
    }

    /** Candidato de la lista proclamada con su dignidad. */
    @Getter
    @Setter
    public static class CandidatoElecto implements Serializable {
        private static final long serialVersionUID = 1L;
        private String dignidad;
        private String nombre;
        private String iglesia;

        public CandidatoElecto() {
        }

        public CandidatoElecto(String dignidad, String nombre, String iglesia) {
            this.dignidad = dignidad;
            this.nombre = nombre;
            this.iglesia = iglesia;
        }
    }
}
