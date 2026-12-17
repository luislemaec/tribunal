package ec.com.antenasur.enums;

/**
 * Estado del proceso electoral. {@code EN_PREPARACION} y {@code EN_CURSO} se guardan en
 * {@code proce_estado} (V23); {@code CERRADO} se deriva de {@code proce_cerrado} y nunca se guarda.
 */
public enum EstadoProceso {
    /** Se configuran fechas, cronograma, autoridades, recintos y mesas. Sus fases aún no habilitan nada. */
    EN_PREPARACION,
    /** Convocado: padrón, listas, juntas, votación y escrutinio según el cronograma. */
    EN_CURSO,
    /** Cerrado por el Tribunal: solo lectura. */
    CERRADO
}
