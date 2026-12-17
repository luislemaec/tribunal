package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto;
import ec.com.antenasur.dto.ActaCierreDatosDTO.FilaMesa;
import ec.com.antenasur.dto.ListaDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.ResultadoFinalDTO;
import ec.com.antenasur.dto.ResultadoFinalDTO.ListaFinal;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.CandidatoFacade;
import ec.com.antenasur.facade.tec.ListaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.CategoriaVoto;
import ec.com.antenasur.model.tec.Lista;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.ProcesoResultadoFinal;

/** Cada proceso tiene sus listas: otro proceso no las hereda ni las modifica, y sus resultados quedan fijos. */
class ListasPorProcesoTest {

    private final List<ProcesoElectoral> procesos = new ArrayList<>();
    private final List<Lista> listas = new ArrayList<>();
    private final List<String> categorias = new ArrayList<>();
    private final List<String> conservados = new ArrayList<>();
    private final ProcesoElectoralService procesoService = new ProcesoElectoralService();
    private final ListaService listaService = new ListaService();

    ListasPorProcesoTest() throws Exception {
        ProcesoElectoralFacade procesoFacade = new ProcesoElectoralFacade() {
            @Override
            public ProcesoElectoral find(Integer id) {
                return procesos.stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public ProcesoElectoral getActivo() {
                return procesos.stream().filter(p -> Boolean.TRUE.equals(p.getActivo())).findFirst().orElse(null);
            }

            @Override
            public List<ProcesoElectoral> findAll() {
                return procesos;
            }

            @Override
            public ProcesoElectoral create(ProcesoElectoral p) {
                p.setId(procesos.size() + 1);
                procesos.add(p);
                return p;
            }

            @Override
            public ProcesoElectoral edit(ProcesoElectoral p) {
                return p;
            }
        };
        ListaFacade listaFacade = new ListaFacade() {
            @Override
            public Lista find(Integer id) {
                return listas.stream().filter(l -> l.getId().equals(id)).findFirst().orElse(null);
            }

            @Override
            public Lista buscarPorIdIncluyendoInactivas(Integer id) {
                return find(id);
            }

            @Override
            public List<Lista> listarPorProceso(Integer procesoId) {
                return listas.stream().filter(l -> l.getProcesoId().equals(procesoId)
                        && Boolean.TRUE.equals(l.getEstado())).toList();
            }

            @Override
            public List<Lista> buscarPorNombreONumeroIncluyendoInactivas(Integer procesoId, String nombre, String numero) {
                return listas.stream().filter(l -> l.getProcesoId().equals(procesoId)
                        && (l.getNombre().equals(nombre) || l.getNumero().equals(numero))).toList();
            }

            @Override
            public Lista create(Lista l) {
                l.setId(listas.size() + 1);
                listas.add(l);
                return l;
            }

            @Override
            public Lista edit(Lista l) {
                return l;
            }
        };
        CategoriaVotoService categoriaService = new CategoriaVotoService() {
            @Override
            public CategoriaVoto sincronizarLista(Lista lista, Integer procesoId) {
                assertEquals(lista.getProcesoId(), procesoId);
                categorias.add(procesoId + ":" + lista.getNumero());
                return null;
            }
        };
        CandidatoFacade candidatoFacade = new CandidatoFacade() {
            @Override
            public long contarActivosPorLista(Integer listaId) {
                return 0L;
            }
        };
        poner(categoriaService, CategoriaVotoService.class, "listaFacade", listaFacade);
        poner(procesoService, ProcesoElectoralService.class, "procesoElectoralFacade", procesoFacade);
        poner(procesoService, ProcesoElectoralService.class, "categoriaVotoService", categoriaService);
        poner(procesoService, ProcesoElectoralService.class, "cierreProcesoService", new CierreProcesoService() {
            @Override
            public void conservarResultados(ProcesoElectoral p) {
                conservados.add(p.getNombre() + ":" + p.getActivo());
            }
        });
        poner(listaService, ListaService.class, "listaFacade", listaFacade);
        poner(listaService, ListaService.class, "candidatoFacade", candidatoFacade);
        poner(listaService, ListaService.class, "categoriaVotoService", categoriaService);
        poner(listaService, ListaService.class, "procesoElectoralFacade", procesoFacade);
        poner(listaService, ListaService.class, "procesoElectoralService", procesoService);
    }

    private static void poner(Object destino, Class<?> clase, String campo, Object valor) throws Exception {
        Field f = clase.getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private Integer activarNuevo(String nombre) {
        ProcesoElectoralDTO dto = new ProcesoElectoralDTO();
        dto.setNombre(nombre);
        dto.setActivo(true);
        return procesoService.guardarDesdeDTO(dto).getId();
    }

    private ListaDTO lista(String numero) {
        ListaDTO dto = new ListaDTO();
        dto.setNombre("LISTA " + numero);
        dto.setSlogan("LEMA " + numero);
        dto.setNumero(numero);
        return dto;
    }

    private List<String> numeros(Integer procesoId) {
        return listaService.listarPorProceso(procesoId).stream().map(Lista::getNumero).toList();
    }

    @Test
    void cadaProcesoTieneSusListas() {
        Integer p1 = activarNuevo("P1");
        listaService.guardarDesdeDTO(lista("1"), p1);
        listaService.guardarDesdeDTO(lista("2"), p1);
        categorias.clear();

        Integer p2 = activarNuevo("P2");
        assertTrue(numeros(p2).isEmpty());
        assertTrue(categorias.isEmpty());
        for (String n : List.of("A", "B", "C")) {
            listaService.guardarDesdeDTO(lista(n), p2);
        }
        Integer p3 = activarNuevo("P3");
        listaService.guardarDesdeDTO(lista("U"), p3);

        assertEquals(List.of("1", "2"), numeros(p1));
        assertEquals(List.of("A", "B", "C"), numeros(p2));
        assertEquals(List.of("U"), numeros(p3));
        assertEquals(List.of("U"), listaService.listarDTOs().stream().map(ListaDTO::getNumero).toList());
    }

    @Test
    void repetirElNumeroEnOtroProcesoCreaOtraLista() {
        Integer p1 = activarNuevo("P1");
        Integer original = listaService.guardarDesdeDTO(lista("1"), p1).getId();
        listas.get(0).setEstado(false);
        Integer p2 = activarNuevo("P2");
        ListaDTO nueva = lista("1");
        nueva.setNombre("OTRA");
        assertTrue(!original.equals(listaService.guardarDesdeDTO(nueva, p2).getId()));
        assertEquals("LISTA 1", listas.get(0).getNombre());
    }

    @Test
    void lasListasDeOtroProcesoNoSeModifican() {
        Integer p1 = activarNuevo("P1");
        ListaDTO uno = listaService.guardarDesdeDTO(lista("1"), p1);
        Integer p2 = activarNuevo("P2");
        uno.setNombre("CAMBIADA");
        assertThrows(NegocioException.class, () -> listaService.guardarDesdeDTO(uno, p2));
        assertThrows(NegocioException.class, () -> listaService.guardarDesdeDTO(uno, p1));
        assertThrows(NegocioException.class, () -> listaService.eliminarPorId(uno.getId()));
        assertThrows(NegocioException.class, () -> listaService.reactivarPorId(uno.getId(), p2));
        assertEquals("LISTA 1", listas.get(0).getNombre());
    }

    @Test
    void alActivarOtroSeConservanLosResultadosDelCerrado() {
        activarNuevo("P1");
        Integer p2 = activarNuevo("P2");
        assertTrue(conservados.isEmpty());
        procesos.get(1).setCerrado(true);
        activarNuevo("P3");
        // Antes de dejar de ser el activo, una sola vez.
        assertEquals(List.of("P2:true"), conservados);

        procesos.get(2).setCerrado(true);
        ProcesoElectoralDTO dto = procesoService.obtenerDTOPorId(3);
        dto.setActivo(false);
        // El activo no se desactiva solo: el sistema quedaría sin proceso.
        assertThrows(NegocioException.class, () -> procesoService.guardarDesdeDTO(dto));
        activarNuevo("P4");
        assertEquals(List.of("P2:true", "P3:true"), conservados);
        assertEquals(Integer.valueOf(2), p2);
    }

    @Test
    void procesoCerradoNoEsEditable() {
        Integer p1 = activarNuevo("P1");
        procesoService.exigirEditable(p1);
        procesos.get(0).setCerrado(true);
        assertThrows(NegocioException.class, () -> procesoService.exigirEditable(p1));
        assertThrows(NegocioException.class, () -> procesoService.exigirEditable(null));
    }

    @Test
    void laCopiaGuardadaSeLeeIgualYDetectaCambios() {
        ResultadoFinalDTO r = new ResultadoFinalDTO();
        r.setProcesoId(7);
        r.setProcesoNombre("Elección «2026»");
        r.setFechaCierre(new Date(1_000_000L));
        r.setVotosValidos(90);
        r.setVotosBlancos(3);
        r.setVotosNulos(2);
        ListaFinal l = new ListaFinal();
        l.setListaId(5);
        l.setNumero("A");
        l.setNombre("UNIÓN");
        l.setVotos(90);
        l.setPorcentaje(new BigDecimal("100.00"));
        l.setPosicion(1);
        l.setProclamada(true);
        l.getCandidatos().add(new CandidatoElecto("Presidente", "Persona \"Prueba\"", null));
        r.getListas().add(l);
        FilaMesa m = new FilaMesa();
        m.setMesaId(1);
        m.setMesa("1");
        m.setComputada(true);
        m.setVotosValidos(90);
        r.getMesas().add(m);

        ProcesoResultadoFinal guardado = new ProcesoResultadoFinal();
        guardado.setDatos(ResultadoFinalJson.escribir(r));
        guardado.setSha256(ResultadoFinalJson.huella(guardado.getDatos()));
        ResultadoFinalDTO leido = ResultadoFinalJson.leer(guardado);
        assertEquals(guardado.getDatos(), ResultadoFinalJson.escribir(leido));
        assertEquals(95, leido.getVotosEmitidos());
        assertEquals(r.getFechaCierre(), leido.getFechaCierre());
        assertEquals("Lista A - UNIÓN", leido.getProclamada().getEtiqueta());
        assertEquals("Persona \"Prueba\"", leido.getProclamada().getCandidatos().get(0).getNombre());
        assertNull(leido.getProclamada().getCandidatos().get(0).getIglesia());

        guardado.setDatos(guardado.getDatos().replace("90", "91"));
        assertThrows(IllegalStateException.class, () -> ResultadoFinalJson.leer(guardado));
    }
}
