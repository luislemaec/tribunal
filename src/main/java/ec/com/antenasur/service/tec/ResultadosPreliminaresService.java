package ec.com.antenasur.service.tec;

import java.time.Instant;
import java.util.Date;

import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.FiltroPreliminaresDTO;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.util.Constantes;

/**
 * Resultados preliminares de escrutinios.xhtml: lo registrado por los presidentes de mesa en el
 * proceso activo, antes de la validación del Tribunal. Solo lectura: no modifica el escrutinio ni
 * participa en la oficialización. Exclusivo de Administrador y Tribunal; la vista solo oculta la pestaña.
 */
@Stateless
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal" })
@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
public class ResultadosPreliminaresService {

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private CronogramaFaseFacade cronogramaFaseFacade;

    @Inject
    private PreliminaresCacheService cache;

    @Inject
    private AlcanceSesionQrService alcanceQr;

    /** @param filtro se normaliza: los niveles que no pertenecen al superior elegido quedan en null */
    public ResultadosPreliminaresDTO consultar(FiltroPreliminaresDTO filtro) {
        if (alcanceQr.contexto() != null) {
            throw new NegocioException(Constantes.getMensaje("preliminares.error.noAutorizado"));
        }
        ResultadosPreliminaresDTO resultado = new ResultadosPreliminaresDTO();
        resultado.setActualizado(new Date());
        ProcesoElectoral proceso = procesoElectoralFacade.getActivo();
        if (proceso == null || proceso.getId() == null) {
            return resultado;
        }
        resultado.setProcesoNombre(proceso.getNombre());
        resultado.setProcesoCerrado(proceso.isProcesoCerrado());
        CronogramaFase sufragio = cronogramaFaseFacade.getFasePorTipo(proceso.getId(), FaseElectoral.SUFRAGIO);
        boolean vigente = sufragio != null && Boolean.TRUE.equals(sufragio.getEstado());
        resultado.setFinSufragio(vigente ? sufragio.getFechaFin() : null);
        resultado.setVotosVisibles(CalculoPreliminares.sufragioTerminado(sufragio, Instant.now()));

        PreliminaresCacheService.Lectura lectura = cache.obtener(proceso.getId(), resultado.isVotosVisibles());
        resultado.setActualizado(lectura.fecha());
        CalculoPreliminares.calcular(resultado, lectura.mesas(), lectura.votos(), filtro);
        return resultado;
    }
}
