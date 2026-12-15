package ec.com.antenasur.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * Resultados preliminares de un filtro: avance por mesas y, desde el fin del sufragio, votos.
 * Informativo: no sustituye a los resultados oficiales ({@link ResumenEscrutinioDTO}).
 */
@Getter
@Setter
public class ResultadosPreliminaresDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String procesoNombre;
    /** Proceso cerrado por el Tribunal: los datos ya no cambian y la pestaña deja de actualizarse sola. */
    private boolean procesoCerrado;
    /** Momento en que se leyeron los datos de la base (no el de la petición). */
    private Date actualizado;
    /** Los votos solo se entregan desde el fin de la fase SUFRAGIO. */
    private boolean votosVisibles;
    /** Fin del sufragio según el cronograma; null si la fase no está configurada o activa. */
    private Date finSufragio;

    // Mesas: oficiales + porValidar = cerradas; cerradas + parciales + abiertas + pendientes = total.
    private long totalMesas;
    private long mesasOficiales;
    private long mesasPorValidar;
    private long mesasParciales;
    /** Abiertas y sin conteo guardado. */
    private long mesasAbiertas;
    /** Sin apertura, observadas o anuladas: nada que sumar. */
    private long mesasPendientes;

    private long empadronados;
    /** Empadronados de las mesas cuyos votos se suman: base de la participación. */
    private long empadronadosContados;
    private long mesasContadas;

    private long votosValidos;
    private long votosBlancos;
    private long votosNulos;
    /** Ranking descendente por votos. */
    private List<ListaPreliminarDTO> listas = new ArrayList<>();

    private List<OpcionPadronDTO> cantones = new ArrayList<>();
    private List<OpcionPadronDTO> parroquias = new ArrayList<>();
    private List<OpcionPadronDTO> recintos = new ArrayList<>();
    private List<OpcionMesaPreliminarDTO> mesas = new ArrayList<>();

    /** Mesa del filtro con el grupo de avance al que pertenece. */
    public record OpcionMesaPreliminarDTO(Integer id, String mesa, String recinto, Grupo grupo) implements Serializable {
        public Integer getId() {
            return id;
        }
    }

    /** Grupos excluyentes de avance de una mesa. */
    public enum Grupo {
        OFICIAL, POR_VALIDAR, PARCIAL, ABIERTA, PENDIENTE
    }

    public boolean isProcesoActivo() {
        return procesoNombre != null;
    }

    /** Reportadas: escrutinio cerrado por el presidente, validado o no. */
    public long getMesasReportadas() {
        return mesasOficiales + mesasPorValidar;
    }

    /** Todas las que aún no tienen el escrutinio cerrado. */
    public long getMesasSinCerrar() {
        return totalMesas - getMesasReportadas();
    }

    public BigDecimal getPorcentajeAvance() {
        return porcentaje(getMesasReportadas(), totalMesas);
    }

    /** Entero para la barra, por defecto: 100 solo con todas las mesas reportadas. */
    public int getPorcentajeAvanceEntero() {
        return getPorcentajeAvance().setScale(0, RoundingMode.DOWN).intValue();
    }

    public long getSufragantes() {
        return votosValidos + votosBlancos + votosNulos;
    }

    public BigDecimal getParticipacion() {
        return porcentaje(getSufragantes(), empadronadosContados);
    }

    public BigDecimal getPorcentajeValidos() {
        return porcentaje(votosValidos, getSufragantes());
    }

    public BigDecimal getPorcentajeBlancos() {
        return porcentaje(votosBlancos, getSufragantes());
    }

    public BigDecimal getPorcentajeNulos() {
        return porcentaje(votosNulos, getSufragantes());
    }

    public List<ListaPreliminarDTO> getLideres() {
        return listas.stream().filter(ListaPreliminarDTO::isLider).toList();
    }

    public boolean isEmpate() {
        return getLideres().size() > 1;
    }

    /** Lista que encabeza el ranking; null sin votos o con empate. */
    public ListaPreliminarDTO getLider() {
        List<ListaPreliminarDTO> lideres = getLideres();
        return lideres.size() == 1 ? lideres.get(0) : null;
    }

    /** Segundo lugar, para expresar la ventaja del primero; null si no hay. */
    public ListaPreliminarDTO getSegundo() {
        return getLider() != null && listas.size() > 1 ? listas.get(1) : null;
    }

    /** Ventaja del primero en puntos porcentuales de los votos válidos. */
    public BigDecimal getVentajaPuntos() {
        ListaPreliminarDTO segundo = getSegundo();
        return segundo == null ? BigDecimal.ZERO : porcentaje(segundo.getDiferenciaPrimero(), votosValidos);
    }

    public static BigDecimal porcentaje(long parte, long total) {
        return total <= 0L ? BigDecimal.ZERO
                : BigDecimal.valueOf(parte).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}
