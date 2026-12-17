package ec.com.antenasur.bean;

import java.io.Serializable;
import java.time.Instant;
import java.util.Date;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.dto.ResultadoPublicoSnapshotDTO;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.enums.EtapaProceso;
import ec.com.antenasur.security.qr.VentanaAccesoQr;
import ec.com.antenasur.service.tec.ResultadosPublicosCacheService;
import ec.com.antenasur.util.Constantes;
import lombok.extern.slf4j.Slf4j;

/**
 * Estado y etapa del proceso activo para todas las páginas (template.xhtml). Lee la caché de resultados públicos, que se
 * actualiza en el acto al cerrar, reabrir, convocar o cambiar de proceso: no consulta la base en cada página.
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

    /** Tras cambiar el estado en esta misma petición: descarta lo leído antes del cambio. */
    public void recargar() {
        snapshot = null;
    }

    public boolean isHayProceso() {
        return snapshot().getProcesoActivo() != null;
    }

    public EstadoProceso getEstado() {
        return isHayProceso() ? snapshot().getProcesoActivo().getEstadoProceso() : null;
    }

    public boolean isEnPreparacion() {
        return getEstado() == EstadoProceso.EN_PREPARACION;
    }

    /** Solo En curso; null en los demás estados. */
    public EtapaProceso getEtapa() {
        if (getEstado() != EstadoProceso.EN_CURSO) {
            return null;
        }
        return EtapaProceso.calcular(instante(snapshot().getInicioSufragio()), instante(snapshot().getFinSufragio()),
                snapshot().getTotalMesasProceso(), snapshot().getTotalMesasCerradas(), Instant.now());
    }

    /** «En curso · Votación», «En preparación» o «Cerrado». */
    public String getEtiqueta() {
        if (!isHayProceso()) {
            return "";
        }
        String estado = Constantes.getMensaje("proceso.estado." + getEstado());
        EtapaProceso etapa = getEtapa();
        return etapa == null ? estado : estado + " · " + Constantes.getMensaje("proceso.etapa." + etapa);
    }

    private static Instant instante(Date fecha) {
        return fecha == null ? null : VentanaAccesoQr.instante(fecha);
    }

    public boolean isProcesoCerrado() {
        return snapshot().isProcesoCerrado();
    }

    public Date getFechaCierre() {
        return snapshot().getFechaCierre();
    }
}
