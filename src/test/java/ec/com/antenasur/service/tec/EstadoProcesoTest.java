package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ec.com.antenasur.audit.CatalogoActividades;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.RequisitoConvocatoriaDTO;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.enums.EtapaProceso;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.facade.tec.MesaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import jakarta.ejb.SessionContext;
import jakarta.interceptor.InvocationContext;

/** En preparación solo se configura; se convoca con todo listo y un proceso con datos no se elimina ni se desactiva. */
class EstadoProcesoTest {

    private static final long DIA = 86_400_000L;

    private final EstadoProcesoService servicio = new EstadoProcesoService();
    private final ProcesoElectoralService procesoService = new ProcesoElectoralService();
    private final CronogramaService cronograma = new CronogramaService();
    private final List<ProcesoElectoral> procesos = new ArrayList<>();
    private final List<String> bitacora = new ArrayList<>();
    private final List<Integer> eliminados = new ArrayList<>();
    private ProcesoElectoral proceso;
    private CronogramaFase sufragio;
    private CronogramaFase miembros;
    private boolean conDatos;
    private long cargosPendientes;
    private boolean conMesas = true;

    @BeforeEach
    void preparar() throws Exception {
        proceso = proceso(7, "2027", true);
        sufragio = fase(FaseElectoral.SUFRAGIO, 10);
        miembros = fase(FaseElectoral.ACTUALIZACION_MIEMBROS, -1);
        ProcesoElectoralFacade facade = new ProcesoElectoralFacade() {
            @Override
            public ProcesoElectoral find(Integer id) {
                return procesos.stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public ProcesoElectoral getActivo() {
                return procesos.stream().filter(p -> Boolean.TRUE.equals(p.getActivo())).findFirst().orElse(null);
            }

            @Override
            public ProcesoElectoral getActivoParaActualizar() {
                return getActivo();
            }

            @Override
            public List<ProcesoElectoral> findAll() {
                return procesos;
            }

            @Override
            public ProcesoElectoral edit(ProcesoElectoral p) {
                return p;
            }

            @Override
            public <T extends ec.com.antenasur.model.generic.EntidadBase> T delete(T p) {
                eliminados.add(((ProcesoElectoral) p).getId());
                return p;
            }

            @Override
            public boolean tieneDatosElectorales(Integer id) {
                return conDatos;
            }
        };
        CronogramaFaseFacade fases = new CronogramaFaseFacade() {
            @Override
            public CronogramaFase getFasePorTipo(Integer id, FaseElectoral tipo) {
                return tipo == FaseElectoral.SUFRAGIO ? sufragio
                        : tipo == FaseElectoral.ACTUALIZACION_MIEMBROS ? miembros : null;
            }

            @Override
            public List<CronogramaFase> getVigentesPorProceso(Integer id) {
                return List.of(miembros);
            }

            @Override
            public CronogramaFase getVigentePorProceso(Integer id) {
                return miembros;
            }
        };
        poner(servicio, "procesoElectoralFacade", facade);
        poner(servicio, "cronogramaFaseFacade", fases);
        poner(servicio, "mesaFacade", new MesaFacade() {
            @Override
            public Map<Integer, Long> contarActivasPorRecinto(Integer id) {
                return conMesas ? Map.of(1, 2L) : Map.of();
            }
        });
        poner(servicio, "tribunalService", new TribunalService() {
            @Override
            public long contarCargosPendientes(Integer id) {
                return cargosPendientes;
            }
        });
        poner(servicio, "procesoService", new ProcesoService() {
            @Override
            public Proceso create(Proceso p) {
                bitacora.add(p.getActividad());
                return p;
            }
        });
        poner(servicio, "sessionContext", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { SessionContext.class },
                (px, metodo, args) -> "getCallerPrincipal".equals(metodo.getName()) ? (Principal) () -> "tribunal" : null));
        poner(procesoService, "procesoElectoralFacade", facade);
        poner(procesoService, "categoriaVotoService", new CategoriaVotoService() {
            @Override
            public void sincronizarListasVigentes(ProcesoElectoral p) {
                // Sin listas en esta prueba.
            }
        });
        poner(cronograma, "procesoElectoralFacade", facade);
        poner(cronograma, "cronogramaFaseFacade", fases);
    }

    private ProcesoElectoral proceso(int id, String nombre, boolean activo) {
        ProcesoElectoral p = new ProcesoElectoral();
        p.setId(id);
        p.setNombre(nombre);
        p.setActivo(activo);
        p.setFechaInicio(new Date());
        p.setFechaFin(new Date(System.currentTimeMillis() + 30 * DIA));
        procesos.add(p);
        return p;
    }

    private static CronogramaFase fase(FaseElectoral tipo, int dias) {
        CronogramaFase f = new CronogramaFase();
        f.setFase(tipo);
        f.setEstado(true);
        f.setFechaInicio(new Date(System.currentTimeMillis() + dias * DIA));
        f.setFechaFin(new Date(System.currentTimeMillis() + (dias + 3) * DIA));
        return f;
    }

    private static void poner(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private List<String> pendientes() {
        return servicio.requisitos(7).stream().filter(r -> !r.isCumplido()).map(RequisitoConvocatoriaDTO::getClave).toList();
    }

    @Test
    void naceEnPreparacionYElCierreMandaSobreElEstado() {
        assertEquals(EstadoProceso.EN_PREPARACION, proceso.getEstadoProceso());
        proceso.setEstadoProceso(EstadoProceso.EN_CURSO);
        proceso.setCerrado(true);
        assertEquals(EstadoProceso.CERRADO, proceso.getEstadoProceso());
        // Al reabrirlo sigue en curso.
        proceso.setCerrado(false);
        assertEquals(EstadoProceso.EN_CURSO, proceso.getEstadoProceso());
        assertThrows(IllegalArgumentException.class, () -> proceso.setEstadoProceso(EstadoProceso.CERRADO));
    }

    @Test
    void seConvocaSoloConTodosLosRequisitos() {
        proceso.setFechaFin(null);
        miembros.setEstado(false);
        sufragio = fase(FaseElectoral.SUFRAGIO, -1);
        cargosPendientes = 1;
        conMesas = false;
        assertEquals(List.of("fechas", "miembros", "sufragio", "autoridades", "mesas"), pendientes());
        assertThrows(NegocioException.class, () -> servicio.convocar(7, null));
        assertEquals(EstadoProceso.EN_PREPARACION, proceso.getEstadoProceso());

        proceso.setFechaFin(new Date());
        miembros.setEstado(true);
        sufragio = fase(FaseElectoral.SUFRAGIO, 10);
        cargosPendientes = 0;
        conMesas = true;
        assertTrue(pendientes().isEmpty());
        assertThrows(NegocioException.class, () -> servicio.convocar(8, null));
        servicio.convocar(7, "127.0.0.1");
        assertEquals(EstadoProceso.EN_CURSO, proceso.getEstadoProceso());
        assertEquals("tribunal", proceso.getUsuarioConvocatoria());
        assertNotNull(proceso.getFechaConvocatoria());
        assertEquals("Convocó el proceso electoral", CatalogoActividades.normalizar(bitacora.get(0)).accion());
        assertThrows(NegocioException.class, () -> servicio.convocar(7, null));
    }

    @Test
    void laConvocatoriaSeDeshaceConMotivoYSinDatos() {
        servicio.convocar(7, null);
        assertTrue(servicio.puedeVolverAPreparacion(7));
        assertThrows(NegocioException.class, () -> servicio.volverAPreparacion(7, "corto", null));
        conDatos = true;
        assertFalse(servicio.puedeVolverAPreparacion(7));
        assertThrows(NegocioException.class, () -> servicio.volverAPreparacion(7, "Se convocó por error", null));
        assertEquals(EstadoProceso.EN_CURSO, proceso.getEstadoProceso());
        conDatos = false;
        servicio.volverAPreparacion(7, "Se convocó por error", null);
        assertEquals(EstadoProceso.EN_PREPARACION, proceso.getEstadoProceso());
        assertNull(proceso.getFechaConvocatoria());
        assertEquals("Devolvió el proceso electoral a preparación",
                CatalogoActividades.normalizar(bitacora.get(1)).accion());
    }

    @Test
    void lasFasesNoRigenHastaConvocar() {
        assertNull(cronograma.getFaseVigenteDelProcesoActivo());
        assertFalse(cronograma.permiteEdicionPadron());
        assertTrue(cronograma.enPreparacion());
        servicio.convocar(7, null);
        assertNotNull(cronograma.getFaseVigenteDelProcesoActivo());
        assertTrue(cronograma.permiteEdicionPadron());
        assertFalse(cronograma.enPreparacion());
    }

    /** Operaciones de ejemplo para el interceptor. */
    static class Operaciones {
        @RequiereProcesoAbierto
        public void electoral() { }

        @RequiereProcesoAbierto(enPreparacion = true)
        public void configuracion() { }
    }

    private void invocar(String nombre) throws Exception {
        Method metodo = Operaciones.class.getMethod(nombre);
        ProcesoAbiertoInterceptor interceptor = new ProcesoAbiertoInterceptor();
        poner(interceptor, "procesoElectoralService", procesoService);
        interceptor.verificar((InvocationContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { InvocationContext.class },
                (px, m, args) -> "getMethod".equals(m.getName()) ? metodo : null));
    }

    @Test
    void enPreparacionSoloPasaLaConfiguracion() {
        assertThrows(NegocioException.class, () -> invocar("electoral"));
        assertDoesNotThrow(() -> invocar("configuracion"));
        servicio.convocar(7, null);
        assertDoesNotThrow(() -> invocar("electoral"));
        proceso.setCerrado(true);
        assertThrows(NegocioException.class, () -> invocar("electoral"));
        assertThrows(NegocioException.class, () -> invocar("configuracion"));
    }

    @Test
    void elProcesoEnCursoNoDejaDeSerElActivo() {
        ProcesoElectoralDTO actual = ProcesoElectoralDTO.fromEntity(proceso);
        actual.setActivo(false);
        assertThrows(NegocioException.class, () -> procesoService.guardarDesdeDTO(actual));

        ProcesoElectoral otro = proceso(8, "2028", false);
        ProcesoElectoralDTO siguiente = ProcesoElectoralDTO.fromEntity(otro);
        siguiente.setActivo(true);
        servicio.convocar(7, null);
        assertThrows(NegocioException.class, () -> procesoService.guardarDesdeDTO(siguiente));
        assertTrue(proceso.getActivo());
        assertFalse(otro.getActivo());

        servicio.volverAPreparacion(7, "Se convocó por error", null);
        procesoService.guardarDesdeDTO(siguiente);
        assertFalse(proceso.getActivo());
        assertTrue(otro.getActivo());
    }

    @Test
    void soloSeEliminaEnPreparacionSinDatosYNoActivo() {
        assertThrows(NegocioException.class, () -> procesoService.eliminarPorId(7));
        ProcesoElectoral otro = proceso(8, "2028", false);
        otro.setEstadoProceso(EstadoProceso.EN_CURSO);
        assertThrows(NegocioException.class, () -> procesoService.eliminarPorId(8));
        otro.setEstadoProceso(EstadoProceso.EN_PREPARACION);
        conDatos = true;
        assertThrows(NegocioException.class, () -> procesoService.eliminarPorId(8));
        assertTrue(eliminados.isEmpty());
        conDatos = false;
        procesoService.eliminarPorId(8);
        assertEquals(List.of(8), eliminados);
    }

    @Test
    void laEtapaSeCalculaConElSufragioYLasMesas() {
        Instant inicio = Instant.parse("2027-03-01T13:00:00Z");
        Instant fin = Instant.parse("2027-03-01T22:00:00Z");
        assertEquals(EtapaProceso.ORGANIZACION, EtapaProceso.calcular(null, null, 0, 0, inicio));
        assertEquals(EtapaProceso.ORGANIZACION, EtapaProceso.calcular(inicio, fin, 5, 0, inicio.minusSeconds(1)));
        assertEquals(EtapaProceso.VOTACION, EtapaProceso.calcular(inicio, fin, 5, 0, inicio));
        assertEquals(EtapaProceso.ESCRUTINIO, EtapaProceso.calcular(inicio, fin, 5, 4, fin));
        assertEquals(EtapaProceso.ESCRUTINIO, EtapaProceso.calcular(inicio, fin, 0, 0, fin));
        assertEquals(EtapaProceso.RESULTADOS, EtapaProceso.calcular(inicio, fin, 5, 5, fin));
    }
}
