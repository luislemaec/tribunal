package ec.com.antenasur.service.tec;

import static ec.com.antenasur.enums.EstadoPadron.DEFINITIVO;
import static ec.com.antenasur.enums.EstadoPadron.EN_ELABORACION;
import static ec.com.antenasur.enums.EstadoPadron.PRELIMINAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ec.com.antenasur.enums.EstadoPadron;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.enums.TipoDocumentoMesa;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.facade.tec.GestionPadronFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import jakarta.ejb.SessionContext;

/** Estados del padrón: transiciones, motivo, reapertura y lo que cada estado permite. */
class EstadoPadronTest {

    private static final String MOTIVO = "Corrección de una iglesia mal asignada";

    private final ProcesoElectoral proceso = new ProcesoElectoral();
    private final List<String> bitacora = new ArrayList<>();
    private final EstadoPadronService servicio = new EstadoPadronService();
    private final ProcesoElectoralFacade procesos = new ProcesoElectoralFacade() {
        @Override
        public ProcesoElectoral getActivo() {
            return proceso;
        }

        @Override
        public ProcesoElectoral getActivoParaActualizar() {
            return proceso;
        }

        @Override
        public ProcesoElectoral edit(ProcesoElectoral p) {
            return p;
        }
    };
    private long electores = 5;
    private boolean mesasAbiertas;
    private String rol = "SITEC-Administrador";

    @BeforeEach
    void preparar() throws Exception {
        proceso.setId(7);
        proceso.setNombre("PROCESO DE PRUEBA");
        proceso.setActivo(true);
        proceso.setEstadoProceso(ec.com.antenasur.enums.EstadoProceso.EN_CURSO);
        Principal principal = () -> "usuario.prueba";
        inyectar(servicio, "sessionContext", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { SessionContext.class }, (p, metodo, args) -> switch (metodo.getName()) {
                    case "getCallerPrincipal" -> principal;
                    case "isCallerInRole" -> rol.equals(args[0]);
                    default -> throw new UnsupportedOperationException(metodo.getName());
                }));
        inyectar(servicio, "procesoElectoralFacade", procesos);
        inyectar(servicio, "gestionPadronFacade", new GestionPadronFacade() {
            @Override
            public long contarEmpadronados(Integer id) {
                return electores;
            }

            @Override
            public boolean procesoConEscrutinioIniciado(Integer id) {
                return mesasAbiertas;
            }
        });
        ProcesoElectoralService procesoService = new ProcesoElectoralService();
        inyectar(procesoService, "procesoElectoralFacade", procesos);
        inyectar(servicio, "procesoElectoralService", procesoService);
        inyectar(servicio, "procesoService", new ProcesoService() {
            @Override
            public Proceso create(Proceso p) {
                bitacora.add(p.getActividad());
                return p;
            }
        });
    }

    @Test
    void unProcesoNuevoEmpiezaEnElaboracionYAvanzaDeUnoEnUno() {
        assertEquals(EN_ELABORACION, proceso.getEstadoPadron());
        rechaza(DEFINITIVO, null);
        servicio.cambiar(7, PRELIMINAR, null, "127.0.0.1");
        servicio.cambiar(7, DEFINITIVO, null, "127.0.0.1");
        assertEquals(DEFINITIVO, proceso.getEstadoPadron());
        assertEquals("usuario.prueba", proceso.getUsuarioEstadoPadron());
        assertNotNull(proceso.getFechaEstadoPadron());
        assertEquals(2, bitacora.size());
        assertTrue(bitacora.get(0).startsWith("CAMBIA_ESTADO_PADRON |"));
        rechaza(DEFINITIVO, null);
        rechaza(EN_ELABORACION, MOTIVO);
    }

    @Test
    void volverAtrasExigeMotivo() {
        proceso.setEstadoPadron(PRELIMINAR);
        rechaza(EN_ELABORACION, null);
        rechaza(EN_ELABORACION, "corto");
        servicio.cambiar(7, EN_ELABORACION, MOTIVO, null);
        assertEquals(EN_ELABORACION, proceso.getEstadoPadron());
        assertEquals(MOTIVO, proceso.getMotivoPadron());
    }

    @Test
    void elDefinitivoSeReabreSoloAntesDeLaPrimeraMesa() {
        proceso.setEstadoPadron(DEFINITIVO);
        mesasAbiertas = true;
        assertFalse(servicio.consultar().isPuedeReabrir());
        rechaza(PRELIMINAR, MOTIVO);
        mesasAbiertas = false;
        assertTrue(servicio.consultar().isPuedeReabrir());
        servicio.cambiar(7, PRELIMINAR, MOTIVO, null);
        assertEquals(PRELIMINAR, proceso.getEstadoPadron());
    }

    @Test
    void noSePublicaUnPadronVacioNiSeCambiaOtroProcesoNiUnoCerrado() {
        electores = 0;
        rechaza(PRELIMINAR, null);
        electores = 1;
        assertThrows(NegocioException.class, () -> servicio.cambiar(8, PRELIMINAR, null, null));
        proceso.setCerrado(true);
        rechaza(PRELIMINAR, null);
        assertFalse(servicio.consultar().isPuedeCambiar());
        assertTrue(bitacora.isEmpty());
    }

    @Test
    void lasIglesiasSoloEditanMiembrosEnElaboracion() throws Exception {
        CronogramaService cronograma = new CronogramaService();
        CronogramaFase fase = new CronogramaFase();
        fase.setFase(FaseElectoral.ACTUALIZACION_MIEMBROS);
        inyectar(cronograma, "procesoElectoralFacade", procesos);
        inyectar(cronograma, "cronogramaFaseFacade", new CronogramaFaseFacade() {
            @Override
            public List<CronogramaFase> getVigentesPorProceso(Integer id) {
                return List.of(fase);
            }
        });
        for (EstadoPadron estado : EstadoPadron.values()) {
            proceso.setEstadoPadron(estado);
            assertEquals(estado == EN_ELABORACION, cronograma.permiteEdicionPadron(), estado.name());
            assertEquals(estado != EN_ELABORACION, estado.isPublicado(), estado.name());
        }
    }

    @Test
    void enPreparacionElPadronNoSePublica() {
        electores = 1;
        proceso.setEstadoProceso(ec.com.antenasur.enums.EstadoProceso.EN_PREPARACION);
        rechaza(PRELIMINAR, null);
        assertFalse(servicio.consultar().isPuedeCambiar());
    }

    @Test
    void otrosRolesSoloConsultan() {
        rol = "SITEC-IglesiaAdmin";
        assertFalse(servicio.consultar().isPuedePublicar());
        rol = "SITEC-Tribunal";
        assertTrue(servicio.consultar().isPuedePublicar());
    }

    @Test
    void losDocumentosDelPadronExigenElDefinitivo() {
        for (TipoDocumentoMesa tipo : TipoDocumentoMesa.values()) {
            boolean delPadron = tipo == TipoDocumentoMesa.PADRON_MESA || tipo == TipoDocumentoMesa.ACTA_PARCIAL
                    || tipo == TipoDocumentoMesa.CERTIFICADOS_VOTACION;
            assertEquals(delPadron, DisponibilidadDocumentoMesaService.requierePadronDefinitivo(tipo, false, false));
            assertFalse(DisponibilidadDocumentoMesaService.requierePadronDefinitivo(tipo, true, false));
            assertFalse(DisponibilidadDocumentoMesaService.requierePadronDefinitivo(tipo, false, true));
        }
    }

    @Test
    void sinPadronPublicadoLaAppRecibeUnCodigoConocido() {
        var salida = ec.com.antenasur.api.ConsultaPublicaRecurso.traducir(new ConsultaLugarVotacionService.Resultado(
                ConsultaLugarVotacionService.Estado.SIN_PUBLICAR, null));
        assertEquals(200, salida.http());
        var cuerpo = (ec.com.antenasur.api.ContratosApi.RespuestaLugarVotacion) salida.cuerpo();
        assertEquals("SIN_PROCESO", cuerpo.getEstado());
        assertNull(cuerpo.getLugar());
    }

    private void rechaza(EstadoPadron destino, String motivo) {
        EstadoPadron antes = proceso.getEstadoPadron();
        assertThrows(NegocioException.class, () -> servicio.cambiar(7, destino, motivo, null));
        assertEquals(antes, proceso.getEstadoPadron());
    }

    private static void inyectar(Object bean, String campo, Object valor) throws Exception {
        var f = bean.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(bean, valor);
    }
}
