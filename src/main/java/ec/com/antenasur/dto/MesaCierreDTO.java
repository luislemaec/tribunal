package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.Date;

import ec.com.antenasur.enums.EstadoEscrutinio;
import lombok.Getter;
import lombok.Setter;

/**
 * Mesa del proceso que todavía no es oficial (sin acta física validada) en la pantalla de cierre:
 * pendiente, o justificada por el Tribunal como no computada.
 */
@Getter
@Setter
public class MesaCierreDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer mesaId;
    private String mesa;
    private String recinto;
    private String parroquia;
    private String canton;
    /** Estado del escrutinio; null si la mesa nunca se abrió. */
    private EstadoEscrutinio estado;
    /** Cerrada pero con el acta física todavía sin validar. */
    private boolean cerradaSinValidar;
    private long empadronados;
    private boolean justificada;
    private String motivo;
    private String detalle;
    private String usuario;
    private Date fecha;
}
