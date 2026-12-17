package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.Date;

import ec.com.antenasur.enums.EstadoPadron;
import lombok.Getter;
import lombok.Setter;

/** Estado del padrón del proceso activo y lo que el usuario actual puede hacer con él. */
@Getter
@Setter
public class EstadoPadronDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer procesoId;
    private EstadoPadron estado;
    private Date fecha;
    private String usuario;
    private String motivo;
    private boolean procesoCerrado;
    /** Alguna mesa ya inició su escrutinio: un padrón definitivo no se reabre. */
    private boolean mesasAbiertas;
    private boolean puedeCambiar;

    public boolean isPuedePublicar() {
        return puedeCambiar && estado == EstadoPadron.EN_ELABORACION;
    }

    public boolean isPuedeDeclararDefinitivo() {
        return puedeCambiar && estado == EstadoPadron.PRELIMINAR;
    }

    public boolean isPuedeVolverAElaboracion() {
        return puedeCambiar && estado == EstadoPadron.PRELIMINAR;
    }

    public boolean isPuedeReabrir() {
        return puedeCambiar && estado == EstadoPadron.DEFINITIVO && !mesasAbiertas;
    }
}
