package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.facade.tec.GestionPadronFacadeAcceso;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.Iglesia;
import ec.com.antenasur.model.tec.Recinto;

/**
 * Pestaña «Asignar Padrón»: las dos opciones independientes (otras parroquias del cantón y otros cantones
 * de la provincia) en sus cuatro combinaciones, y la regla de ubicación al asignar.
 */
class PadronOpcionesUbicacionTest {

    private static Geograp geo(int id, Geograp padre) {
        Geograp g = new Geograp();
        g.setId(id);
        g.setName("G" + id);
        g.setGeograp(padre);
        return g;
    }

    // Provincia 6 (Chimborazo) con cantones 60 y 61; provincia 7 con cantón 70.
    private static final Geograp PROVINCIA = geo(6, null);
    private static final Geograp OTRA_PROVINCIA = geo(7, null);
    private static final Geograp CANTON = geo(60, PROVINCIA);
    private static final Geograp OTRO_CANTON = geo(61, PROVINCIA);
    private static final Geograp CANTON_OTRA_PROVINCIA = geo(70, OTRA_PROVINCIA);
    private static final Geograp PARROQUIA = geo(600, CANTON);
    private static final Geograp OTRA_PARROQUIA = geo(601, CANTON);
    private static final Geograp PARROQUIA_OTRO_CANTON = geo(610, OTRO_CANTON);
    private static final Geograp PARROQUIA_OTRA_PROVINCIA = geo(700, CANTON_OTRA_PROVINCIA);

    private static Iglesia iglesia(Geograp parroquia) {
        Iglesia i = new Iglesia();
        i.setUbicacion(parroquia);
        return i;
    }

    private static Recinto recinto() {
        Recinto r = new Recinto();
        r.setUbicacion(PARROQUIA);
        return r;
    }

    @Test
    void lasCuatroCombinacionesDelListadoSonIndependientesYSinDuplicados() {
        // Ninguna opción: solo la parroquia del recinto.
        assertEquals(" AND (pa.id = :parroquia)", GestionPadronFacadeAcceso.alcance(false, false));
        // Solo otras parroquias del cantón.
        assertEquals(" AND (pa.id = :parroquia OR ca.id = :canton)", GestionPadronFacadeAcceso.alcance(true, false));
        // Solo otros cantones de la provincia (sin las otras parroquias del mismo cantón).
        assertEquals(" AND (pa.id = :parroquia OR (ca.id <> :canton AND ca.geograp.id = :provincia))",
                GestionPadronFacadeAcceso.alcance(false, true));
        // Ambas: la unión (OR) sobre una fila por iglesia, sin duplicar registros.
        assertEquals(" AND (pa.id = :parroquia OR ca.id = :canton OR (ca.id <> :canton AND ca.geograp.id = :provincia))",
                GestionPadronFacadeAcceso.alcance(true, true));
    }

    @Test
    void sinLaOpcionSeConservaLaReglaVigente() {
        assertTrue(GestionPadronService.ubicacionPermitida(iglesia(PARROQUIA), recinto()));
        assertTrue(GestionPadronService.ubicacionPermitida(iglesia(OTRA_PARROQUIA), recinto()));
        assertFalse(GestionPadronService.ubicacionPermitida(iglesia(PARROQUIA_OTRO_CANTON), recinto()));
        assertFalse(GestionPadronService.ubicacionPermitida(iglesia(PARROQUIA_OTRO_CANTON), recinto(), false));
    }

    @Test
    void conLaOpcionSeAdmiteOtroCantonDeLaMismaProvinciaNuncaOtraProvincia() {
        assertTrue(GestionPadronService.ubicacionPermitida(iglesia(PARROQUIA_OTRO_CANTON), recinto(), true));
        assertTrue(GestionPadronService.ubicacionPermitida(iglesia(OTRA_PARROQUIA), recinto(), true));
        assertFalse(GestionPadronService.ubicacionPermitida(iglesia(PARROQUIA_OTRA_PROVINCIA), recinto(), true));
        assertFalse(GestionPadronService.ubicacionPermitida(iglesia(null), recinto(), true));
    }
}
