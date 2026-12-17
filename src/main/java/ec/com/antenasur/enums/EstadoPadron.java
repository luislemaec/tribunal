package ec.com.antenasur.enums;

/** Estado del padrón de un proceso electoral ({@code tec.proceso_electoral.proce_estado_padron}, V22). */
public enum EstadoPadron {
    /** Se asignan iglesias a las mesas; las iglesias actualizan sus miembros según el cronograma. */
    EN_ELABORACION,
    /** Publicado para que cada elector revise su mesa. Solo corrigen Administrador y Tribunal. */
    PRELIMINAR,
    /** Bloqueado. Requisito para emitir padrones de mesa, actas y certificados, y para abrir mesas. */
    DEFINITIVO;

    /** Publicado: la consulta pública del lugar de votación está disponible. */
    public boolean isPublicado() {
        return this != EN_ELABORACION;
    }

    public boolean isDefinitivo() {
        return this == DEFINITIVO;
    }

    /** Se avanza de uno en uno; también se regresa de uno en uno ({@link #exigeMotivo}). */
    public boolean permitePasarA(EstadoPadron destino) {
        return destino != null && Math.abs(destino.ordinal() - ordinal()) == 1;
    }

    /** Volver a un estado anterior siempre exige motivo. */
    public boolean exigeMotivo(EstadoPadron destino) {
        return destino != null && destino.ordinal() < ordinal();
    }
}
