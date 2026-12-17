package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.CopiaRecintosDTO;
import ec.com.antenasur.dto.MesaDTO;
import ec.com.antenasur.dto.RecintoDTO;
import ec.com.antenasur.enums.EstadoTarea;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.GeograpFacade;
import ec.com.antenasur.facade.tec.GestionPadronFacade;
import ec.com.antenasur.facade.tec.MesaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.facade.tec.RecintoFacade;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.generic.EntidadAuditable;
import ec.com.antenasur.model.tec.Mesa;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.Recinto;

/** Cada proceso tiene sus recintos y mesas; se copian de otro sin padrón, JRV ni resultados. */
class RecintosPorProcesoTest {

    private static final int ANTERIOR = 1, ACTIVO = 2;

    private final List<ProcesoElectoral> procesos = new ArrayList<>();
    private final List<Recinto> recintos = new ArrayList<>();
    private final List<Mesa> mesas = new ArrayList<>();
    private final List<String> bitacora = new ArrayList<>();
    private final CopiaRecintosService copia = new CopiaRecintosService();
    private final RecintoService recintoService = new RecintoService();
    private final MesaService mesaService = new MesaService();

    RecintosPorProcesoTest() throws Exception {
        proceso(ANTERIOR, "2024", false);
        proceso(ACTIVO, "2026", true);
        Recinto a = recinto("ESCUELA A", 10);
        Recinto b = recinto("ESCUELA B", 11);
        Mesa usada = mesa("MESA 1", a);
        usada.setResponsable("presidente");
        usada.setTotalVotos(250);
        usada.setEstadoTarea(EstadoTarea.COMPLETADO);
        usada.setObservacion("obs");
        mesa("MESA 2", a);
        mesa("MESA 1", b);

        ProcesoElectoralFacade procesoFacade = new ProcesoElectoralFacade() {
            @Override
            public ProcesoElectoral find(Integer id) {
                return procesos.stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public ProcesoElectoral getActivo() {
                return procesos.stream().filter(p -> Boolean.TRUE.equals(p.getActivo())).findFirst().orElse(null);
            }
        };
        RecintoFacade recintoFacade = new RecintoFacade() {
            @Override
            public List<Recinto> listarDelProceso(Integer proceso) {
                return recintos.stream().filter(r -> r.getEstado() && r.getProcesoId().equals(proceso)).toList();
            }

            @Override
            public <T extends EntidadAuditable> T guardarCopia(T nuevo, Date fecha) {
                if (nuevo instanceof Recinto r) {
                    r.setId(100 + recintos.size());
                    recintos.add(r);
                } else {
                    mesas.add((Mesa) nuevo);
                }
                return nuevo;
            }

            @Override
            public Recinto find(Integer id) {
                return recintos.stream().filter(r -> r.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public Recinto create(Recinto r) {
                return guardarCopia(r, null);
            }
        };
        MesaFacade mesaFacade = new MesaFacade() {
            @Override
            public List<Mesa> listarActivasConUbicacion(Integer proceso) {
                return mesas.stream().filter(m -> m.getEstado() && m.esDelProceso(proceso)).toList();
            }

            @Override
            public Mesa find(Integer id) {
                return mesas.stream().filter(m -> id.equals(m.getId())).findFirst().orElse(null);
            }

            @Override
            public Mesa create(Mesa m) {
                mesas.add(m);
                return m;
            }
        };
        ProcesoElectoralService procesoService = new ProcesoElectoralService();
        inyectar(procesoService, "procesoElectoralFacade", procesoFacade);
        inyectar(copia, "recintoFacade", recintoFacade);
        inyectar(copia, "mesaFacade", mesaFacade);
        inyectar(copia, "procesoElectoralFacade", procesoFacade);
        inyectar(copia, "procesoElectoralService", procesoService);
        inyectar(copia, "gestionPadronFacade", new GestionPadronFacade() {
            @Override
            public ProcesoElectoral bloquearProceso(Integer id) {
                return null;
            }
        });
        inyectar(copia, "procesoService", new ProcesoService() {
            @Override
            public Proceso create(Proceso p) {
                bitacora.add(p.getActividad());
                return p;
            }
        });
        GeograpFacade geograpFacade = new GeograpFacade() {
            @Override
            public Geograp find(Integer id) {
                return parroquia(id);
            }
        };
        for (Object servicio : new Object[] { recintoService, mesaService }) {
            inyectar(servicio, "recintoFacade", recintoFacade);
            inyectar(servicio, "mesaFacade", mesaFacade);
            inyectar(servicio, "geograpFacade", geograpFacade);
            inyectar(servicio, "procesoElectoralFacade", procesoFacade);
            inyectar(servicio, "procesoElectoralService", procesoService);
        }
    }

    @Test
    void copiaRecintosYMesasSinDatosDelProcesoAnterior() {
        assertTrue(recintoService.activoSinRecintos());
        CopiaRecintosDTO r = copia.copiar(ANTERIOR, "127.0.0.1");
        assertEquals(2, r.recintos());
        assertEquals(3, r.mesas());
        assertFalse(recintoService.activoSinRecintos());
        assertEquals(List.of("ESCUELA A", "ESCUELA B"), recintoService.listarDTOs().stream().map(RecintoDTO::getNombre).toList());

        List<Mesa> nuevas = mesas.stream().filter(m -> m.esDelProceso(ACTIVO)).toList();
        assertEquals(3, nuevas.size());
        for (Mesa m : nuevas) {
            assertEquals(ACTIVO, m.getRecinto().getProcesoId());
            assertNull(m.getResponsable());
            assertNull(m.getEstadoTarea());
            assertNull(m.getObservacion());
            assertEquals(0, m.getTotalVotos());
        }
        assertEquals("presidente", mesas.get(0).getResponsable());
        assertEquals(250, mesas.get(0).getTotalVotos());
        assertEquals(ANTERIOR, mesas.get(0).getProcesoId());
        assertEquals(1, bitacora.size());
        assertTrue(bitacora.get(0).contains("Recintos: 2; Mesas: 3; Desde: 2024; Hacia: 2026"));
        assertEquals("Copió recintos y mesas de otro proceso",
                ec.com.antenasur.audit.CatalogoActividades.normalizar(bitacora.get(0)).accion());
    }

    @Test
    void repetirNoDuplicaYCompletaLoQueFalta() {
        copia.copiar(ANTERIOR, null);
        CopiaRecintosDTO r = copia.copiar(ANTERIOR, null);
        assertEquals(0, r.recintos() + r.mesas());
        assertEquals(2, r.recintosExistentes());
        assertEquals(3, r.mesasExistentes());
        assertEquals(1, bitacora.size());

        mesa("MESA 3", recintos.get(0));
        r = copia.copiar(ANTERIOR, null);
        assertEquals(0, r.recintos());
        assertEquals(1, r.mesas());
    }

    @Test
    void dosRecintosConElMismoNombreSeCopianLosDos() {
        mesa("MESA 1", recinto("ESCUELA A", 10));
        CopiaRecintosDTO r = copia.copiar(ANTERIOR, null);
        assertEquals(3, r.recintos());
        assertEquals(4, r.mesas());
        assertEquals(0, copia.copiar(ANTERIOR, null).recintos());
        assertEquals(3, recintoService.listarDTOs().size());
        assertEquals(4, mesaService.listarDTOs().size());
    }

    @Test
    void noSeCopiaSobreSiMismoNiConElProcesoCerrado() {
        assertThrows(NegocioException.class, () -> copia.copiar(ACTIVO, null));
        assertThrows(NegocioException.class, () -> copia.copiar(null, null));
        procesos.get(1).setCerrado(true);
        assertThrows(NegocioException.class, () -> copia.copiar(ANTERIOR, null));
        assertTrue(copia.listarOrigenes().isEmpty());
        assertEquals(2, recintos.size());
    }

    @Test
    void losDeOtroProcesoNoSeModifican() {
        RecintoDTO anterior = RecintoDTO.fromEntity(recintos.get(0));
        anterior.setNombre("OTRO");
        assertThrows(NegocioException.class, () -> recintoService.guardarDesdeDTO(anterior));
        assertThrows(NegocioException.class, () -> recintoService.eliminarPorId(recintos.get(0).getId()));
        MesaDTO mesa = new MesaDTO();
        mesa.setNombre("MESA 9");
        mesa.setRecinto(anterior);
        assertThrows(NegocioException.class, () -> mesaService.guardarDesdeDTO(mesa));
        assertEquals("ESCUELA A", recintos.get(0).getNombre());

        RecintoDTO nuevo = new RecintoDTO();
        nuevo.setNombre("NUEVO");
        nuevo.setUbicacionId(10);
        mesa.setRecinto(recintoService.guardarDesdeDTO(nuevo));
        mesaService.guardarDesdeDTO(mesa);
        assertTrue(mesas.get(mesas.size() - 1).esDelProceso(ACTIVO));
        assertEquals(1, recintoService.listarDTOs().size());
    }

    private void proceso(int id, String nombre, boolean activo) {
        ProcesoElectoral p = new ProcesoElectoral();
        p.setId(id);
        p.setNombre(nombre);
        p.setActivo(activo);
        procesos.add(p);
    }

    private Recinto recinto(String nombre, int parroquia) {
        Recinto r = new Recinto();
        r.setId(recintos.size() + 1);
        r.setNombre(nombre);
        r.setUbicacion(parroquia(parroquia));
        r.setProcesoId(ANTERIOR);
        recintos.add(r);
        return r;
    }

    private Mesa mesa(String nombre, Recinto recinto) {
        Mesa m = new Mesa(recinto, recinto.getUbicacion());
        m.setId(mesas.size() + 1);
        m.setNombre(nombre);
        m.setProcesoId(recinto.getProcesoId());
        mesas.add(m);
        return m;
    }

    private static Geograp parroquia(int id) {
        Geograp g = new Geograp();
        g.setId(id);
        return g;
    }

    private static void inyectar(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }
}
