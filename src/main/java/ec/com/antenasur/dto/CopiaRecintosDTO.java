package ec.com.antenasur.dto;

import java.io.Serializable;

/** Resultado de copiar recintos y mesas: lo copiado y lo que el proceso ya tenía (no se repite). */
public record CopiaRecintosDTO(String procesoOrigen, int recintos, int mesas, int recintosExistentes,
        int mesasExistentes) implements Serializable {
}
