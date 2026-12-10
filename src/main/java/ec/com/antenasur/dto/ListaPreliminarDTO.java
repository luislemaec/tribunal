package ec.com.antenasur.dto;

import java.io.Serializable;
import java.math.BigDecimal;

import lombok.Getter;
import lombok.Setter;

/** Fila del ranking provisional: una lista con sus votos y su distancia al primer lugar. */
@Getter
@Setter
public class ListaPreliminarDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private int posicion;
    private String nombre;
    private String numero;
    private long votos;
    /** Porcentaje sobre los votos válidos. */
    private BigDecimal porcentaje = BigDecimal.ZERO;
    private int porcentajeEntero;
    /** Votos que le faltan para igualar al primer lugar (0 en el primero). */
    private long diferenciaPrimero;
    /** Primer lugar provisional; más de una lista lo tiene si hay empate. */
    private boolean lider;
}
