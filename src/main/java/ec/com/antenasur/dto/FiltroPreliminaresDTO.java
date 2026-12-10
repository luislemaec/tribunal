package ec.com.antenasur.dto;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Filtro geográfico encadenado de los resultados preliminares; null = todos. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FiltroPreliminaresDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer cantonId;
    private Integer parroquiaId;
    private Integer recintoId;
    private Integer mesaId;
    /** Suma también las mesas con conteo guardado sin cerrar y las reabiertas. */
    private boolean incluirParciales;
}
