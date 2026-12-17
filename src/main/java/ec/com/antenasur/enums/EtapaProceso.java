package ec.com.antenasur.enums;

import java.time.Instant;

/** Etapa de un proceso en curso. Se calcula con la fase SUFRAGIO y las mesas; nunca se guarda. */
public enum EtapaProceso {
    ORGANIZACION,
    VOTACION,
    ESCRUTINIO,
    RESULTADOS;

    /**
     * @param inicio       inicio del sufragio, o null si no está programado
     * @param fin          fin del sufragio
     * @param mesas        mesas del proceso con electores
     * @param mesasCerradas mesas con su escrutinio cerrado
     */
    public static EtapaProceso calcular(Instant inicio, Instant fin, long mesas, long mesasCerradas, Instant ahora) {
        if (inicio == null || ahora.isBefore(inicio)) {
            return ORGANIZACION;
        }
        if (fin != null && ahora.isBefore(fin)) {
            return VOTACION;
        }
        return mesas > 0 && mesasCerradas >= mesas ? RESULTADOS : ESCRUTINIO;
    }
}
