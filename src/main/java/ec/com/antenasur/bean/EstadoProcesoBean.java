package ec.com.antenasur.bean;

import java.io.Serializable;
import java.util.Date;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.dto.ResultadoPublicoSnapshotDTO;
import ec.com.antenasur.service.tec.ResultadosPublicosCacheService;
import lombok.extern.slf4j.Slf4j;

/**
 * Aviso global de proceso cerrado (template.xhtml). Lee la caché de resultados públicos, que se
 * actualiza en el acto al cerrar o reabrir: no consulta la base en cada página.
 */
@Named
@RequestScoped
@Slf4j
public class EstadoProcesoBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private ResultadosPublicosCacheService resultadosPublicosCacheService;

    private ResultadoPublicoSnapshotDTO snapshot;

    private ResultadoPublicoSnapshotDTO snapshot() {
        if (snapshot == null) {
            try {
                snapshot = resultadosPublicosCacheService.obtenerSnapshot();
            } catch (Exception e) {
                log.warn("No se pudo leer el estado del proceso para el aviso global", e);
                snapshot = new ResultadoPublicoSnapshotDTO();
            }
        }
        return snapshot;
    }

    public boolean isProcesoCerrado() {
        return snapshot().isProcesoCerrado();
    }

    public Date getFechaCierre() {
        return snapshot().getFechaCierre();
    }
}
