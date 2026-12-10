package ec.com.antenasur.service.tec;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import jakarta.ejb.ConcurrencyManagement;
import jakarta.ejb.ConcurrencyManagementType;
import jakarta.ejb.Lock;
import jakarta.ejb.LockType;
import jakarta.ejb.Singleton;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.dto.VotoPreliminarDTO;
import ec.com.antenasur.facade.tec.EscrutinioCabeceraFacade;
import ec.com.antenasur.facade.tec.EscrutinioFacade;

/**
 * Lectura compartida de los resultados preliminares: dos consultas agregadas por proceso, como máximo
 * cada {@link #VIGENCIA}, sin importar cuántas personas miren la pantalla ni cuántos filtros cambien.
 * Solo se consulta cuando alguien la pide. No decide permisos ni horario: lo hace
 * {@link ResultadosPreliminaresService}, su único consumidor.
 */
@Singleton
@ConcurrencyManagement(ConcurrencyManagementType.CONTAINER)
public class PreliminaresCacheService {

    static final Duration VIGENCIA = Duration.ofSeconds(20);

    /** Datos por mesa leídos en un mismo momento. */
    public record Lectura(Integer procesoId, boolean conVotos, Instant momento, List<MesaPreliminarDTO> mesas,
            List<VotoPreliminarDTO> votos) {

        public Date fecha() {
            return Date.from(momento);
        }

        boolean sirve(Integer proceso, boolean votosPedidos, Instant ahora) {
            return procesoId.equals(proceso) && conVotos == votosPedidos
                    && momento.plus(VIGENCIA).isAfter(ahora);
        }
    }

    @Inject
    private EscrutinioCabeceraFacade escrutinioCabeceraFacade;

    @Inject
    private EscrutinioFacade escrutinioFacade;

    private Lectura lectura;

    /**
     * WRITE: si la lectura venció, una sola petición consulta y las demás esperan su resultado.
     *
     * @param conVotos false antes del fin del sufragio: los votos ni siquiera se leen
     */
    @Lock(LockType.WRITE)
    public Lectura obtener(Integer procesoId, boolean conVotos) {
        Instant ahora = Instant.now();
        if (lectura == null || !lectura.sirve(procesoId, conVotos, ahora)) {
            lectura = new Lectura(procesoId, conVotos, ahora,
                    List.copyOf(escrutinioCabeceraFacade.listarMesasPreliminares(procesoId)),
                    conVotos ? List.copyOf(escrutinioFacade.listarVotosPreliminares(procesoId)) : List.of());
        }
        return lectura;
    }
}
