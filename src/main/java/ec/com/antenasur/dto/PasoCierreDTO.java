package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import ec.com.antenasur.dto.CierreProcesoDTO.Bloqueo;
import lombok.Value;

/**
 * Paso del recorrido de cierre del proceso. Solo orienta al usuario: lo que permite o impide cerrar lo
 * decide {@code ReglasCierreProceso}.
 */
@Value
public class PasoCierreDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** En el orden en que se completan. */
    public enum Paso {
        MESAS(0), RESULTADOS(1), FIRMANTES(2), CIERRE(2), ACTAS(2);

        private final int pestana;

        Paso(int pestana) {
            this.pestana = pestana;
        }

        /** Pestaña de la pantalla con el detalle del paso: 0 mesas, 1 resultados, 2 actas. */
        public int getPestana() {
            return pestana;
        }
    }

    public enum Situacion {
        LISTO, ACTUAL, PENDIENTE
    }

    Paso paso;
    Situacion situacion;

    public boolean isListo() {
        return situacion == Situacion.LISTO;
    }

    public boolean isActual() {
        return situacion == Situacion.ACTUAL;
    }

    /** Los cinco pasos; el primero sin completar es el actual. */
    public static List<PasoCierreDTO> de(CierreProcesoDTO estado) {
        List<PasoCierreDTO> pasos = new ArrayList<>();
        boolean hayActual = false;
        for (Paso paso : Paso.values()) {
            boolean listo = completo(paso, estado);
            pasos.add(new PasoCierreDTO(paso, listo ? Situacion.LISTO
                    : hayActual ? Situacion.PENDIENTE : Situacion.ACTUAL));
            hayActual |= !listo;
        }
        return pasos;
    }

    private static boolean completo(Paso paso, CierreProcesoDTO e) {
        return switch (paso) {
            case MESAS -> e.isCerrado() || (e.getTotalMesas() > 0 && e.getMesasPendientes() == 0);
            case RESULTADOS -> e.isCerrado() || (!e.getBloqueos().contains(Bloqueo.SIN_VOTOS)
                    && !e.getBloqueos().contains(Bloqueo.EMPATE_SIN_RESOLVER));
            case FIRMANTES -> e.isCerrado() || !e.isFaltanFirmantes();
            case CIERRE -> e.isCerrado();
            case ACTAS -> e.isCerrado() && e.getActasFirmadas() == 2;
        };
    }
}
