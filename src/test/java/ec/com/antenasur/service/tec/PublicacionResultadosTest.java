package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.ResultadoPublicoSnapshotDTO;

/** Publicación de resultados y solo lectura del acta de inscripción con el proceso cerrado. */
class PublicacionResultadosTest {

    private static final Date AHORA = new Date(10_000L);

    @Test
    void abiertoSePublicaSoloDesdeElFinDelSufragio() {
        ResultadoPublicoSnapshotDTO s = new ResultadoPublicoSnapshotDTO();
        assertFalse(s.isPublicacionHabilitada(AHORA), "sin fase SUFRAGIO");
        s.setFinSufragio(new Date(20_000L));
        assertFalse(s.isPublicacionHabilitada(AHORA));
        s.setFinSufragio(AHORA);
        assertTrue(s.isPublicacionHabilitada(AHORA));
    }

    @Test
    void cerradoSePublicaSinDependerDelCronograma() {
        ResultadoPublicoSnapshotDTO s = new ResultadoPublicoSnapshotDTO();
        s.setProcesoCerrado(true);
        assertTrue(s.isPublicacionHabilitada(AHORA), "sin fase SUFRAGIO");
        s.setFinSufragio(new Date(20_000L));
        assertTrue(s.isPublicacionHabilitada(AHORA), "fase movida al futuro");
    }

    @Test
    void alEntrarSeMuestraElUltimoCerradoMientrasElActivoNoTengaFecha() {
        ResultadoPublicoSnapshotDTO s = new ResultadoPublicoSnapshotDTO();
        java.util.List<Integer> cerrados = java.util.List.of(5, 1);
        assertEquals(Integer.valueOf(5), ResultadosPublicosCacheService.procesoInicial(s, cerrados, AHORA), "sin activo");
        assertNull(ResultadosPublicosCacheService.procesoInicial(s, java.util.List.of(), AHORA));
        ec.com.antenasur.model.tec.ProcesoElectoral activo = new ec.com.antenasur.model.tec.ProcesoElectoral();
        activo.setId(9);
        s.setProcesoActivo(activo);
        assertEquals(Integer.valueOf(5), ResultadosPublicosCacheService.procesoInicial(s, cerrados, AHORA), "sin fecha");
        assertEquals(Integer.valueOf(9), ResultadosPublicosCacheService.procesoInicial(s, java.util.List.of(), AHORA));
        s.setFinSufragio(new Date(20_000L));
        assertEquals(Integer.valueOf(9), ResultadosPublicosCacheService.procesoInicial(s, cerrados, AHORA), "programado");
    }

    @Test
    void actaDeInscripcionExigeProcesoAbierto() throws Exception {
        Class<?> servicio = ActaInscripcionService.class;
        assertNotNull(servicio.getMethod("generar", Integer.class, Integer.class)
                .getAnnotation(RequiereProcesoAbierto.class));
        assertNotNull(servicio.getMethod("cargarFirmada", Integer.class, Integer.class, String.class, byte[].class)
                .getAnnotation(RequiereProcesoAbierto.class));
        assertNotNull(servicio.getAnnotation(jakarta.interceptor.Interceptors.class));
    }
}
