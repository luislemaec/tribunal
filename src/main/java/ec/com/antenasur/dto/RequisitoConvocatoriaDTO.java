package ec.com.antenasur.dto;

import java.io.Serializable;

import lombok.Value;

/** Requisito para convocar un proceso ({@code clave}: sufijo de {@code proceso.requisito.*}). */
@Value
public class RequisitoConvocatoriaDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    String clave;
    boolean cumplido;
}
