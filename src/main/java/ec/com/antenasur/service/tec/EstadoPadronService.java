package ec.com.antenasur.service.tec;

import java.util.Date;

import ec.com.antenasur.dto.EstadoPadronDTO;
import ec.com.antenasur.enums.EstadoPadron;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.GestionPadronFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.util.Constantes;
import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

/**
 * Estado del padrón del proceso activo: En elaboración, Preliminar y Definitivo ({@link EstadoPadron}).
 * Lo consultan los roles que entran a Padrón; lo cambian Administrador y Tribunal. Volver a un estado
 * anterior exige motivo, y el definitivo solo se reabre mientras ninguna mesa haya iniciado su
 * escrutinio. Cada cambio queda en la bitácora y en la auditoría del proceso.
 */
@Stateless
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
public class EstadoPadronService {

    private static final String ROL_ADMINISTRADOR = "SITEC-Administrador";
    private static final String ROL_TRIBUNAL = "SITEC-Tribunal";
    static final int MINIMO_MOTIVO = 10;
    private static final int MAXIMO_MOTIVO = 1000;
    private static final int LARGO_ACTIVIDAD = 255;

    @Resource
    private SessionContext sessionContext;

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private GestionPadronFacade gestionPadronFacade;

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Inject
    private ProcesoService procesoService;

    /** Estado del padrón del proceso activo; null si no hay proceso activo. */
    public EstadoPadronDTO consultar() {
        ProcesoElectoral proceso = procesoElectoralFacade.getActivo();
        if (proceso == null) {
            return null;
        }
        EstadoPadronDTO dto = new EstadoPadronDTO();
        dto.setProcesoId(proceso.getId());
        dto.setEstado(proceso.getEstadoPadron());
        dto.setFecha(proceso.getFechaEstadoPadron());
        dto.setUsuario(proceso.getUsuarioEstadoPadron());
        dto.setMotivo(proceso.getMotivoPadron());
        dto.setProcesoCerrado(proceso.isProcesoCerrado());
        dto.setMesasAbiertas(gestionPadronFacade.procesoConEscrutinioIniciado(proceso.getId()));
        dto.setPuedeCambiar(proceso.getEstadoProceso() == EstadoProceso.EN_CURSO && (sessionContext.isCallerInRole(ROL_ADMINISTRADOR)
                || sessionContext.isCallerInRole(ROL_TRIBUNAL)));
        return dto;
    }

    /**
     * Cambia el estado del padrón del proceso activo.
     *
     * @param procesoId proceso que el usuario vio en pantalla: si ya no es el activo, se rechaza
     * @param motivo    obligatorio al volver a un estado anterior
     */
    @RolesAllowed({ ROL_ADMINISTRADOR, ROL_TRIBUNAL })
    public void cambiar(Integer procesoId, EstadoPadron destino, String motivo, String ip) {
        // Bloquea el proceso: se serializa con las asignaciones y retiros, que toman el mismo bloqueo.
        ProcesoElectoral proceso = procesoElectoralFacade.getActivoParaActualizar();
        if (proceso == null || !proceso.getId().equals(procesoId)) {
            throw error("proceso");
        }
        procesoElectoralService.exigirAbierto(proceso);
        procesoElectoralService.exigirConvocado();
        EstadoPadron actual = proceso.getEstadoPadron();
        if (!actual.permitePasarA(destino)) {
            throw error("transicion");
        }
        String texto = limpiar(motivo);
        if (actual.exigeMotivo(destino)) {
            if (texto.length() < MINIMO_MOTIVO) {
                throw new NegocioException(Constantes.getMensaje("padron.estado.error.motivo", MINIMO_MOTIVO));
            }
            if (actual.isDefinitivo() && gestionPadronFacade.procesoConEscrutinioIniciado(proceso.getId())) {
                throw error("mesas.abiertas");
            }
        } else if (gestionPadronFacade.contarEmpadronados(proceso.getId()) == 0) {
            throw error("vacio");
        }
        proceso.setEstadoPadron(destino);
        proceso.setFechaEstadoPadron(new Date());
        proceso.setUsuarioEstadoPadron(sessionContext.getCallerPrincipal().getName());
        proceso.setMotivoPadron(texto.isEmpty() ? null : texto);
        procesoElectoralFacade.edit(proceso);
        bitacora("Proceso: " + proceso.getNombre() + "; Estado anterior: " + actual + "; Estado nuevo: " + destino
                + (texto.isEmpty() ? "" : "; Motivo: " + texto), ip);
    }

    private void bitacora(String detalle, String ip) {
        String texto = "CAMBIA_ESTADO_PADRON | MÓDULO: PADRÓN; RESULTADO: EXITOSO; DETALLE: " + limpiar(detalle);
        Proceso actividad = new Proceso(ip == null ? "" : ip);
        actividad.setActividad(texto.length() > LARGO_ACTIVIDAD ? texto.substring(0, LARGO_ACTIVIDAD) : texto);
        procesoService.create(actividad);
    }

    private static String limpiar(String texto) {
        String limpio = texto == null ? "" : texto.trim().replaceAll("[\\r\\n\\t]+", " ");
        return limpio.length() > MAXIMO_MOTIVO ? limpio.substring(0, MAXIMO_MOTIVO) : limpio;
    }

    private static NegocioException error(String clave) {
        return new NegocioException(Constantes.getMensaje("padron.estado.error." + clave));
    }
}
