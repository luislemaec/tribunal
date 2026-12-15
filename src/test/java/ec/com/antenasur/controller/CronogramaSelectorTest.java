package ec.com.antenasur.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.CronogramaFaseDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.service.tec.CronogramaService;
import ec.com.antenasur.service.tec.ProcesoElectoralService;

/** El selector de Cronograma cambia el proceso completo, no solo el id del que se estaba editando. */
class CronogramaSelectorTest {

    private final CronogramaController controller = new CronogramaController();
    private ProcesoElectoralDTO guardado;

    private static ProcesoElectoralDTO proceso(int id, String nombre, boolean activo) {
        ProcesoElectoralDTO p = new ProcesoElectoralDTO();
        p.setId(id);
        p.setNombre(nombre);
        p.setActivo(activo);
        return p;
    }

    @BeforeEach
    void preparar() throws Exception {
        inyectar("procesoElectoralService", new ProcesoElectoralService() {
            @Override
            public ProcesoElectoralDTO getActivoDTO() {
                return proceso(1, "Actual", true);
            }

            @Override
            public List<ProcesoElectoralDTO> listarDTOs() {
                return List.of(proceso(1, "Actual", true), proceso(2, "Anterior", false));
            }

            @Override
            public ProcesoElectoralDTO obtenerDTOPorId(Integer id) {
                return id == null ? null : listarDTOs().get(id - 1);
            }

            @Override
            public boolean isCerrado(Integer id) {
                return id == 1;
            }

            @Override
            public ProcesoElectoralDTO guardarDesdeDTO(ProcesoElectoralDTO dto) {
                guardado = dto;
                return null; // Sin mensaje JSF: no hay FacesContext en la prueba.
            }
        });
        inyectar("cronogramaService", new CronogramaService() {
            @Override
            public List<CronogramaFaseDTO> listarDTOsPorProceso(Integer procesoId) {
                return new ArrayList<>();
            }
        });
        Method init = CronogramaController.class.getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(controller);
    }

    private void inyectar(String campo, Object valor) throws Exception {
        Field f = CronogramaController.class.getDeclaredField(campo);
        f.setAccessible(true);
        f.set(controller, valor);
    }

    @Test
    void guardarDespuesDeCambiarElSelectorGuardaLosDatosDelElegido() {
        assertEquals(1, controller.getProcesoElegidoId());
        assertTrue(controller.isSoloLectura());

        controller.setProcesoElegidoId(2);
        controller.seleccionarProceso();
        controller.guardarProceso();

        assertEquals(2, guardado.getId());
        assertEquals("Anterior", guardado.getNombre());
        assertEquals(false, guardado.getActivo());
        assertEquals(false, controller.isSoloLectura());
        assertEquals(2, controller.getFaseSeleccionada().getProcesoId());
    }

    @Test
    void sinElegirOConNuevoProcesoQuedaVacio() {
        controller.setProcesoElegidoId(null);
        controller.seleccionarProceso();
        assertNull(controller.getProcesoSeleccionado().getId());
        assertNull(controller.getProcesoSeleccionado().getNombre());

        controller.setProcesoElegidoId(1);
        controller.seleccionarProceso();
        controller.nuevoProceso();
        assertNull(controller.getProcesoElegidoId());
        assertNull(controller.getProcesoSeleccionado().getNombre());
    }
}
