package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.IglesiaPersonaDTO;
import ec.com.antenasur.dto.ResultadoProvisionUsuarioDTO;
import ec.com.antenasur.dto.TribunalDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.IglesiaPersonaFacade;
import ec.com.antenasur.facade.RolFacade;
import ec.com.antenasur.facade.tec.CatalogoGeneralFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.facade.tec.TribunalFacade;
import ec.com.antenasur.model.IglesiaPersona;
import ec.com.antenasur.model.Persona;
import ec.com.antenasur.model.Rol;
import ec.com.antenasur.model.Usuario;
import ec.com.antenasur.model.tec.CatalogoGeneral;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.Tribunal;
import ec.com.antenasur.service.UsuarioService;
import jakarta.ejb.SessionContext;

/** Cada proceso tiene sus autoridades: las de otro no se modifican y las del nuevo se piden. */
class TribunalPorProcesoTest {

    private final TribunalService servicio = new TribunalService();
    private final ProcesoElectoral anterior = proceso(1, false);
    private final ProcesoElectoral activo = proceso(2, true);
    private final List<Tribunal> registros = new ArrayList<>();
    private final List<Integer> eliminados = new ArrayList<>();
    private final List<Integer> retirados = new ArrayList<>();

    private static Persona persona(int id) {
        Persona p = new Persona();
        p.setId(id);
        return p;
    }

    private int designar(int cargoId) {
        IglesiaPersonaDTO persona = new IglesiaPersonaDTO();
        persona.setId(cargoId);
        TribunalDTO dto = new TribunalDTO();
        dto.setProcesoId(2);
        dto.setCargoId(cargoId);
        dto.setIglesiaPersona(persona);
        return servicio.guardarDesdeDTO(dto).getRolesRetirados();
    }

    private static ProcesoElectoral proceso(int id, boolean activo) {
        ProcesoElectoral p = new ProcesoElectoral();
        p.setId(id);
        p.setActivo(activo);
        return p;
    }

    private static CatalogoGeneral cargo(int id) {
        CatalogoGeneral padre = new CatalogoGeneral();
        padre.setId(2);
        CatalogoGeneral c = new CatalogoGeneral();
        c.setId(id);
        c.setPadre(padre);
        return c;
    }

    private void poner(String campo, Object valor) throws Exception {
        Field f = TribunalService.class.getDeclaredField(campo);
        f.setAccessible(true);
        f.set(servicio, valor);
    }

    private void registrar(int id, ProcesoElectoral proceso, int cargoId) {
        Tribunal t = new Tribunal();
        t.setId(id);
        t.setProceso(proceso);
        t.setCargo(cargo(cargoId));
        registros.add(t);
    }

    @BeforeEach
    void preparar() throws Exception {
        registrar(10, anterior, 3);
        registrar(11, anterior, 5);
        poner("sessionContext", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { SessionContext.class }, (p, m, a) -> null));
        poner("procesoElectoralFacade", new ProcesoElectoralFacade() {
            @Override
            public ProcesoElectoral find(Integer id) {
                return id == 1 ? anterior : activo;
            }
        });
        poner("catalogoFacade", new CatalogoGeneralFacade() {
            @Override
            public CatalogoGeneral find(Integer id) {
                return cargo(id);
            }

            @Override
            public List<CatalogoGeneral> listaCatalogoHijo(Integer padreId) {
                return List.of(cargo(3), cargo(4), cargo(5));
            }
        });
        poner("iglesiaPersonaFacade", new IglesiaPersonaFacade() {
            @Override
            public IglesiaPersona find(Integer id) {
                IglesiaPersona ip = new IglesiaPersona();
                ip.setPersona(persona(id));
                return ip;
            }
        });
        poner("rolFacade", new RolFacade() {
            @Override
            public Rol buscaPorNombre(String nombre) {
                Rol rol = new Rol();
                rol.setEstado(true);
                return rol;
            }
        });
        poner("usuarioService", new UsuarioService() {
            @Override
            public ResultadoProvisionUsuarioDTO provisionarUsuarioExistenteConRol(Persona persona, String correo,
                    Rol rol) {
                Usuario usuario = new Usuario();
                usuario.setId(50);
                return new ResultadoProvisionUsuarioDTO(usuario, false, false);
            }

            @Override
            public boolean retirarRolDePersonaSiNoTieneOtrosRoles(Persona persona, Rol rol) {
                retirados.add(persona.getId());
                return true;
            }
        });
        poner("tribunalFacade", new TribunalFacade() {
            @Override
            public Tribunal buscarPorProcesoCargoIncluyendoInactivos(Integer procesoId, Integer cargoId) {
                return null;
            }

            @Override
            public Tribunal create(Tribunal t) {
                registros.add(t);
                return t;
            }

            @Override
            public List<Persona> personasQueNoContinuan(Integer procesoId) {
                return List.of(persona(77));
            }

            @Override
            public Tribunal find(Integer id) {
                return registros.stream().filter(t -> t.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public List<Tribunal> getRegistrosActivosPorProceso(ProcesoElectoral proceso) {
                return registros.stream().filter(t -> t.getProceso() == proceso).toList();
            }

            @Override
            public <T extends ec.com.antenasur.model.generic.EntidadBase> T delete(T t) {
                eliminados.add(((Tribunal) (Object) t).getId());
                return t;
            }
        });
    }

    @Test
    void elProcesoNuevoPideTodosLosCargos() {
        assertEquals(1, servicio.contarCargosPendientes(1));
        assertEquals(3, servicio.contarCargosPendientes(2));
        registrar(12, activo, 3);
        assertEquals(2, servicio.contarCargosPendientes(2));
        assertEquals(0, servicio.contarCargosPendientes(null));
    }

    @Test
    void lasAutoridadesDeOtroProcesoNoSeModifican() {
        IglesiaPersonaDTO persona = new IglesiaPersonaDTO();
        persona.setId(1);
        TribunalDTO dto = new TribunalDTO();
        dto.setId(10);
        dto.setProcesoId(1);
        dto.setCargoId(3);
        dto.setIglesiaPersona(persona);
        NegocioException e = assertThrows(NegocioException.class, () -> servicio.guardarDesdeDTO(dto));
        assertEquals("autoridades.mensaje.proceso.anterior", e.getMessage());
        assertThrows(NegocioException.class, () -> servicio.eliminarPorId(10));
        assertTrue(eliminados.isEmpty());
    }

    @Test
    void elRolAnteriorSeRetiraSoloAlCompletarLosCargos() {
        assertEquals(0, designar(3));
        assertEquals(0, designar(4));
        assertTrue(retirados.isEmpty());
        assertEquals(1, designar(5));
        assertEquals(List.of(77), retirados);
    }
}
