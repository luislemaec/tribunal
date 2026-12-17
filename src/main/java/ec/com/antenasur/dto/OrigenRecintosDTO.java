package ec.com.antenasur.dto;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Proceso electoral del que se pueden copiar recintos y mesas, con cuántos tiene vigentes. */
@Getter
@AllArgsConstructor
public class OrigenRecintosDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Integer procesoId;
    private final String nombre;
    private final long recintos;
    private final long mesas;
}
