package ec.com.antenasur.dto;

import java.io.Serializable;
import java.math.BigDecimal;

import lombok.Getter;
import lombok.Setter;

/** Lista con sus votos oficiales en la pantalla de cierre del proceso. */
@Getter
@Setter
public class ListaCierreDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer listaId;
    private String numero;
    private String nombre;
    private int orden;
    private long votos;
    /** Sobre los votos válidos (suma de las listas). */
    private BigDecimal porcentaje = BigDecimal.ZERO;
    /** Posición en el ranking; las listas empatadas comparten posición. */
    private int posicion;

    public ListaCierreDTO() {
    }

    public ListaCierreDTO(Integer listaId, String numero, String nombre, int orden, long votos) {
        this.listaId = listaId;
        this.numero = numero;
        this.nombre = nombre;
        this.orden = orden;
        this.votos = votos;
    }

    /** «Lista 3 - Nombre», o solo el nombre si no tiene número. */
    public String getEtiqueta() {
        String n = numero == null ? "" : numero.trim();
        String nom = nombre == null ? "" : nombre.trim();
        if (n.isEmpty()) {
            return nom;
        }
        return nom.isEmpty() ? "Lista " + n : "Lista " + n + " - " + nom;
    }
}
