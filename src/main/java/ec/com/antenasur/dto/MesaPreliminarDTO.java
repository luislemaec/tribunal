package ec.com.antenasur.dto;

import java.io.Serializable;

import ec.com.antenasur.enums.EstadoEscrutinio;

/**
 * Mesa del proceso con lo necesario para los resultados preliminares: ubicación (filtros), padrón,
 * estado del escrutinio y si su acta física ya está validada (dato oficial). El constructor coincide
 * con la proyección JPQL de {@code EscrutinioCabeceraFacade.listarMesasPreliminares}.
 */
public record MesaPreliminarDTO(Integer mesaId, String mesa, Integer recintoId, String recinto,
        Integer parroquiaId, String parroquia, Integer cantonId, String canton,
        EstadoEscrutinio estado, Long empadronados, Long actasValidadas)
        implements Serializable {

    public long totalEmpadronados() {
        return empadronados != null ? empadronados : 0L;
    }

    public boolean cerrada() {
        return estado == EstadoEscrutinio.CERRADO;
    }

    /** Cerrada y con acta física validada: mismo criterio que la pestaña Oficiales. */
    public boolean oficial() {
        return cerrada() && actasValidadas != null && actasValidadas > 0L;
    }
}
