package ec.com.antenasur.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.ResultadoCategoriaPublicaDTO;
import ec.com.antenasur.dto.ResultadoMesaPublicaDTO;
import ec.com.antenasur.dto.ResultadoPublicoSnapshotDTO;
import ec.com.antenasur.service.tec.ResultadosPublicosCacheService;

/** resultados.jsf no muestra votos hasta que termine la votación. */
class ResultadoPublicoControllerTest {

    private final ResultadoPublicoSnapshotDTO snapshot = new ResultadoPublicoSnapshotDTO();

    private ResultadoPublicoController abrir(Date finSufragio) throws Exception {
        snapshot.setFinSufragio(finSufragio);
        snapshot.setResultados(List.of(new ResultadoCategoriaPublicaDTO()));
        snapshot.setMesasCerradas(List.of(new ResultadoMesaPublicaDTO()));
        snapshot.setTotalMesasProceso(4);
        snapshot.setTotalMesasCerradas(1);
        snapshot.setTotalVotosRegistrados(90);
        snapshot.setPorcentajeMesasCerradas(BigDecimal.TEN);
        snapshot.setPorcentajeMesasCerradasEntero(10);
        snapshot.setResultadosChartModel("{votos}");
        ResultadoPublicoController c = new ResultadoPublicoController();
        Field f = ResultadoPublicoController.class.getDeclaredField("resultadosPublicosCacheService");
        f.setAccessible(true);
        f.set(c, new ResultadosPublicosCacheService() {
            @Override
            public ResultadoPublicoSnapshotDTO obtenerSnapshot(Integer procesoId) {
                return snapshot;
            }

            @Override
            public List<ProcesoElectoralDTO> listarProcesosPublicos() {
                return List.of();
            }

            @Override
            public Integer procesoInicialId() {
                return null;
            }
        });
        c.init();
        return c;
    }

    @Test
    void antesDelFinDeLaVotacionNoHayVotos() throws Exception {
        for (Date fin : new Date[] { null, new Date(System.currentTimeMillis() + 3_600_000L) }) {
            ResultadoPublicoController c = abrir(fin);
            assertFalse(c.isPublicado());
            assertTrue(c.getResultados().isEmpty());
            assertTrue(c.getMesasCerradas().isEmpty());
            assertEquals(0, c.getTotalVotosRegistrados());
            assertEquals(0, c.getTotalMesasCerradas());
            assertEquals(0, c.getPorcentajeMesasCerradasEntero());
            assertEquals("{}", c.getResultadosChartModel());
        }
    }

    @Test
    void alTerminarSePublican() throws Exception {
        ResultadoPublicoController c = abrir(new Date(System.currentTimeMillis() - 1000L));
        assertTrue(c.isPublicado());
        assertEquals(90, c.getTotalVotosRegistrados());
        assertEquals(1, c.getResultados().size());
    }
}
