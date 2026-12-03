package ec.com.antenasur.facade.tec;

/** Acceso de pruebas a la condición de ubicación (paquete del facade). */
public final class GestionPadronFacadeAcceso {
    private GestionPadronFacadeAcceso() {
    }

    public static String alcance(boolean otrasParroquias, boolean otrosCantones) {
        return GestionPadronFacade.alcanceUbicacion(otrasParroquias, otrosCantones);
    }
}
