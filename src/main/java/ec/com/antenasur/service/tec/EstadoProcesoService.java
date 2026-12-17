package ec.com.antenasur.service.tec;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import ec.com.antenasur.dto.RequisitoConvocatoriaDTO;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.facade.tec.MesaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.security.qr.VentanaAccesoQr;
import ec.com.antenasur.util.Constantes;
import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

/**
 * Convocatoria del proceso electoral activo: pasa de En preparación a En curso cuando su configuración
 * está completa. Una convocatoria por error se deshace, con motivo, solo mientras el proceso no tenga
 * datos electorales. El cierre y la reapertura son de {@link CierreProcesoService}.
 */
@Stateless
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal" })
@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
public class EstadoProcesoService {

    static final int MINIMO_MOTIVO = 10;
    private static final int LARGO_ACTIVIDAD = 255;

    @Resource
    private SessionContext sessionContext;

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private CronogramaFaseFacade cronogramaFaseFacade;

    @Inject
    private MesaFacade mesaFacade;

    @Inject
    private TribunalService tribunalService;

    @Inject
    private ProcesoService procesoService;

    /** Requisitos para convocar el proceso, cumplidos o no, en el orden en que conviene completarlos. */
    public List<RequisitoConvocatoriaDTO> requisitos(Integer procesoId) {
        ProcesoElectoral proceso = procesoId == null ? null : procesoElectoralFacade.find(procesoId);
        return proceso == null ? List.of() : evaluar(proceso);
    }

    /** En curso, sin datos electorales: la convocatoria todavía se puede deshacer. */
    public boolean puedeVolverAPreparacion(Integer procesoId) {
        ProcesoElectoral proceso = procesoId == null ? null : procesoElectoralFacade.find(procesoId);
        return proceso != null && Boolean.TRUE.equals(proceso.getActivo())
                && proceso.getEstadoProceso() == EstadoProceso.EN_CURSO
                && !procesoElectoralFacade.tieneDatosElectorales(proceso.getId());
    }

    public void convocar(Integer procesoId, String ip) {
        ProcesoElectoral proceso = activoBloqueado(procesoId, EstadoProceso.EN_PREPARACION);
        if (evaluar(proceso).stream().anyMatch(r -> !r.isCumplido())) {
            throw error("requisitos");
        }
        proceso.setEstadoProceso(EstadoProceso.EN_CURSO);
        proceso.setFechaConvocatoria(new Date());
        proceso.setUsuarioConvocatoria(sessionContext.getCallerPrincipal().getName());
        procesoElectoralFacade.edit(proceso);
        bitacora("CONVOCA_PROCESO", "Proceso: " + proceso.getNombre(), ip);
    }

    public void volverAPreparacion(Integer procesoId, String motivo, String ip) {
        ProcesoElectoral proceso = activoBloqueado(procesoId, EstadoProceso.EN_CURSO);
        String texto = motivo == null ? "" : motivo.trim();
        if (texto.length() < MINIMO_MOTIVO) {
            throw new NegocioException(Constantes.getMensaje("proceso.error.motivo", MINIMO_MOTIVO));
        }
        if (procesoElectoralFacade.tieneDatosElectorales(proceso.getId())) {
            throw error("conDatos");
        }
        proceso.setEstadoProceso(EstadoProceso.EN_PREPARACION);
        proceso.setFechaConvocatoria(null);
        proceso.setUsuarioConvocatoria(null);
        procesoElectoralFacade.edit(proceso);
        bitacora("DESHACE_CONVOCATORIA", "Proceso: " + proceso.getNombre() + "; Motivo: " + texto, ip);
    }

    private List<RequisitoConvocatoriaDTO> evaluar(ProcesoElectoral proceso) {
        Integer id = proceso.getId();
        List<RequisitoConvocatoriaDTO> r = new ArrayList<>();
        r.add(new RequisitoConvocatoriaDTO("fechas",
                proceso.getFechaInicio() != null && proceso.getFechaFin() != null));
        r.add(new RequisitoConvocatoriaDTO("miembros", programada(fase(id, FaseElectoral.ACTUALIZACION_MIEMBROS))));
        CronogramaFase sufragio = fase(id, FaseElectoral.SUFRAGIO);
        // Hora de pared de Ecuador, como el resto de reglas del sufragio.
        r.add(new RequisitoConvocatoriaDTO("sufragio", programada(sufragio)
                && Instant.now().isBefore(VentanaAccesoQr.instante(sufragio.getFechaInicio()))));
        r.add(new RequisitoConvocatoriaDTO("autoridades", tribunalService.contarCargosPendientes(id) == 0));
        r.add(new RequisitoConvocatoriaDTO("mesas", !mesaFacade.contarActivasPorRecinto(id).isEmpty()));
        return r;
    }

    private CronogramaFase fase(Integer procesoId, FaseElectoral tipo) {
        return cronogramaFaseFacade.getFasePorTipo(procesoId, tipo);
    }

    private static boolean programada(CronogramaFase fase) {
        return fase != null && Boolean.TRUE.equals(fase.getEstado()) && fase.getFechaInicio() != null
                && fase.getFechaFin() != null;
    }

    /** Proceso activo con bloqueo de escritura, si es el que se vio en pantalla y sigue en el estado esperado. */
    private ProcesoElectoral activoBloqueado(Integer procesoId, EstadoProceso esperado) {
        ProcesoElectoral proceso = procesoElectoralFacade.getActivoParaActualizar();
        if (proceso == null || !proceso.getId().equals(procesoId) || proceso.getEstadoProceso() != esperado) {
            throw error("desactualizado");
        }
        return proceso;
    }

    private void bitacora(String accion, String detalle, String ip) {
        String texto = (accion + " | MÓDULO: PROCESO ELECTORAL; RESULTADO: EXITOSO; DETALLE: " + detalle)
                .replaceAll("[\\r\\n\\t]+", " ");
        Proceso actividad = new Proceso(ip == null ? "" : ip);
        actividad.setActividad(texto.length() > LARGO_ACTIVIDAD ? texto.substring(0, LARGO_ACTIVIDAD) : texto);
        procesoService.create(actividad);
    }

    private static NegocioException error(String clave) {
        return new NegocioException(Constantes.getMensaje("proceso.error." + clave));
    }
}
