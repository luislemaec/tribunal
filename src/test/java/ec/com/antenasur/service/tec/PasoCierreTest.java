package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.CierreProcesoDTO.Bloqueo;
import ec.com.antenasur.dto.PasoCierreDTO;
import ec.com.antenasur.dto.PasoCierreDTO.Paso;

/** El recorrido del cierre señala siempre el primer paso sin completar. */
class PasoCierreTest {

    private final CierreProcesoDTO estado = new CierreProcesoDTO();

    private Paso actual() {
        return PasoCierreDTO.de(estado).stream().filter(PasoCierreDTO::isActual).map(PasoCierreDTO::getPaso)
                .findFirst().orElse(null);
    }

    @Test
    void avanzaPasoAPasoHastaLasActasFirmadas() {
        estado.setBloqueos(List.of(Bloqueo.SIN_VOTOS, Bloqueo.FIRMANTES_INCOMPLETOS));
        estado.setFaltanFirmantes(true);
        // Sin mesas con electores no hay nada resuelto.
        assertEquals(Paso.MESAS, actual());
        estado.setTotalMesas(3);
        estado.setMesasOficiales(1);
        estado.setMesasPendientes(2);
        assertEquals(Paso.MESAS, actual());
        assertEquals(33, estado.getPorcentajeResueltas());

        estado.setMesasNoComputadas(2);
        estado.setMesasPendientes(0);
        assertEquals(100, estado.getPorcentajeResueltas());
        assertEquals(Paso.RESULTADOS, actual());
        estado.setBloqueos(List.of(Bloqueo.EMPATE_SIN_RESOLVER));
        assertEquals(Paso.RESULTADOS, actual());
        estado.setBloqueos(List.of(Bloqueo.FIRMANTES_INCOMPLETOS));
        assertEquals(Paso.FIRMANTES, actual());
        estado.setBloqueos(List.of());
        estado.setFaltanFirmantes(false);
        assertEquals(Paso.CIERRE, actual());

        estado.setCerrado(true);
        assertEquals(Paso.ACTAS, actual());
        estado.setDocumentoResultadosFirmadaId(1);
        assertEquals(Paso.ACTAS, actual());
        estado.setDocumentoProclamacionFirmadaId(2);
        assertEquals(null, actual());
    }

    @Test
    void cerradoNoVuelveAPedirPasosAnteriores() {
        // Cambiar después las autoridades no reabre el paso de firmantes.
        estado.setCerrado(true);
        estado.setFaltanFirmantes(true);
        estado.setBloqueos(List.of(Bloqueo.PROCESO_CERRADO));
        assertEquals(Paso.ACTAS, actual());
    }
}
