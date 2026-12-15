package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.CierreProcesoDTO.Bloqueo;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.enums.EstadoEscrutinio;
import ec.com.antenasur.model.tec.MesaNoComputada;

class ReglasCierreProcesoTest {

    private static MesaPreliminarDTO mesa(int id, EstadoEscrutinio estado, long empadronados, long actasValidadas) {
        return new MesaPreliminarDTO(id, "Mesa " + id, 1, "Recinto", 1, "Parroquia", 1, "Riobamba",
                estado, empadronados, actasValidadas);
    }

    private static ListaCierreDTO lista(int id, int orden, long votos) {
        return new ListaCierreDTO(id, String.valueOf(id), "Lista " + id, orden, votos);
    }

    private static MesaNoComputada justificacion(int mesaId) {
        MesaNoComputada n = new MesaNoComputada();
        n.setMesaId(mesaId);
        n.setMotivo("No se instaló la mesa");
        return n;
    }

    private static CierreProcesoDTO evaluar(List<MesaPreliminarDTO> mesas, Map<Integer, MesaNoComputada> just,
            List<ListaCierreDTO> listas) {
        return ReglasCierreProceso.evaluar(new CierreProcesoDTO(), mesas, just, listas);
    }

    @Test
    void todoValidadoSinEmpatePermiteCerrarYProclamaLaMasVotada() {
        CierreProcesoDTO r = evaluar(
                List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1), mesa(2, EstadoEscrutinio.CERRADO, 50, 1)),
                Map.of(), List.of(lista(1, 1, 40), lista(2, 2, 60)));
        assertTrue(r.isPuedeCerrar());
        assertEquals(2, r.getMesasOficiales());
        assertEquals(0, r.getMesasPendientes());
        assertEquals(150, r.getEmpadronadosComputados());
        assertEquals(100, r.getVotosValidos());
        assertEquals(2, r.getListaProclamada().getListaId());
        assertEquals(new BigDecimal("60.00"), r.getListas().get(0).getPorcentaje());
        assertEquals(100, r.getPorcentajeOficiales());
    }

    @Test
    void mesaCerradaSinActaValidadaYMesaSinAbrirQuedanPendientes() {
        CierreProcesoDTO r = evaluar(
                List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1), mesa(2, EstadoEscrutinio.CERRADO, 80, 0),
                        mesa(3, null, 70, 0)),
                Map.of(), List.of(lista(1, 1, 10)));
        assertEquals(2, r.getMesasPendientes());
        assertTrue(r.getBloqueos().contains(Bloqueo.MESAS_PENDIENTES));
        assertFalse(r.isPuedeCerrar());
        assertTrue(r.getMesasPendientesDetalle().get(0).isCerradaSinValidar());
        assertFalse(r.getMesasPendientesDetalle().get(1).isCerradaSinValidar());
    }

    @Test
    void mesaJustificadaNoComputadaNoBloqueaYSusElectoresSiguenEnElPadron() {
        Map<Integer, MesaNoComputada> just = new HashMap<>();
        just.put(2, justificacion(2));
        CierreProcesoDTO r = evaluar(
                List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1), mesa(2, null, 80, 0)),
                just, List.of(lista(1, 1, 10)));
        assertTrue(r.isPuedeCerrar());
        assertEquals(1, r.getMesasNoComputadas());
        assertEquals(180, r.getEmpadronados());
        assertEquals(100, r.getEmpadronadosComputados());
        assertEquals("No se instaló la mesa", r.getMesasNoComputadasDetalle().get(0).getMotivo());
    }

    @Test
    void justificacionDeUnaMesaYaOficialSeIgnora() {
        CierreProcesoDTO r = evaluar(List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1)),
                Map.of(1, justificacion(1)), List.of(lista(1, 1, 10)));
        assertEquals(1, r.getMesasOficiales());
        assertEquals(0, r.getMesasNoComputadas());
    }

    @Test
    void sinVotosOficialesNoSePuedeCerrar() {
        CierreProcesoDTO r = evaluar(List.of(mesa(1, null, 100, 0)), Map.of(1, justificacion(1)),
                List.of(lista(1, 1, 0)));
        assertTrue(r.getBloqueos().contains(Bloqueo.SIN_VOTOS));
        assertNull(r.getListaProclamada());
    }

    @Test
    void empateEnPrimerLugarBloqueaHastaQueElTribunalLoResuelva() {
        List<MesaPreliminarDTO> mesas = List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1));
        List<ListaCierreDTO> listas = List.of(lista(1, 1, 30), lista(2, 2, 30), lista(3, 3, 10));
        CierreProcesoDTO r = evaluar(mesas, Map.of(), listas);
        assertTrue(r.isEmpate());
        assertEquals(2, r.getListasEmpatadas().size());
        assertEquals(1, r.getListas().get(0).getPosicion());
        assertEquals(1, r.getListas().get(1).getPosicion());
        assertEquals(3, r.getListas().get(2).getPosicion());
        assertTrue(r.getBloqueos().contains(Bloqueo.EMPATE_SIN_RESOLVER));
        assertNull(r.getListaProclamada());

        CierreProcesoDTO resuelto = new CierreProcesoDTO();
        resuelto.setListaProclamadaId(2);
        resuelto.setResolucionEmpate("Resolución 05-2026: sorteo público");
        ReglasCierreProceso.evaluar(resuelto, mesas, Map.of(),
                List.of(lista(1, 1, 30), lista(2, 2, 30), lista(3, 3, 10)));
        assertTrue(resuelto.isPuedeCerrar());
        assertEquals(2, resuelto.getListaProclamada().getListaId());
    }

    @Test
    void resolucionDeEmpateConListaNoEmpatadaODesactualizadaSeDescarta() {
        List<MesaPreliminarDTO> mesas = List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1));
        CierreProcesoDTO noEmpatada = new CierreProcesoDTO();
        noEmpatada.setListaProclamadaId(3);
        noEmpatada.setResolucionEmpate("Texto de resolución");
        ReglasCierreProceso.evaluar(noEmpatada, mesas, Map.of(),
                List.of(lista(1, 1, 30), lista(2, 2, 30), lista(3, 3, 10)));
        assertNull(noEmpatada.getListaProclamadaId());
        assertTrue(noEmpatada.getBloqueos().contains(Bloqueo.EMPATE_SIN_RESOLVER));

        // Ya no hay empate (otra mesa validada desempató): se proclama la más votada.
        CierreProcesoDTO sinEmpate = new CierreProcesoDTO();
        sinEmpate.setListaProclamadaId(2);
        sinEmpate.setResolucionEmpate("Texto de resolución");
        ReglasCierreProceso.evaluar(sinEmpate, mesas, Map.of(), List.of(lista(1, 1, 31), lista(2, 2, 30)));
        assertNull(sinEmpate.getResolucionEmpate());
        assertEquals(1, sinEmpate.getListaProclamada().getListaId());
        assertTrue(sinEmpate.isPuedeCerrar());
    }

    @Test
    void procesoCerradoConservaLaProclamacionYNoSePuedeVolverACerrar() {
        CierreProcesoDTO cerrado = new CierreProcesoDTO();
        cerrado.setCerrado(true);
        cerrado.setListaProclamadaId(2);
        ReglasCierreProceso.evaluar(cerrado, List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1)), Map.of(),
                new ArrayList<>(List.of(lista(1, 1, 30), lista(2, 2, 30))));
        assertEquals(List.of(Bloqueo.PROCESO_CERRADO), cerrado.getBloqueos());
        assertFalse(cerrado.isPuedeCerrar());
        assertEquals(2, cerrado.getListaProclamada().getListaId());
    }

    @Test
    void empateEnCeroNoEsEmpate() {
        CierreProcesoDTO r = evaluar(List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1)), Map.of(),
                List.of(lista(1, 1, 0), lista(2, 2, 0)));
        assertFalse(r.isEmpate());
        assertTrue(r.getBloqueos().contains(Bloqueo.SIN_VOTOS));
    }

    @Test
    void sinPresidenteOSecretarioDelTribunalNoSePuedeCerrar() {
        CierreProcesoDTO dto = new CierreProcesoDTO();
        dto.setFaltanFirmantes(true);
        ReglasCierreProceso.evaluar(dto, List.of(mesa(1, EstadoEscrutinio.CERRADO, 100, 1)), Map.of(),
                List.of(lista(1, 1, 40), lista(2, 2, 60)));
        assertEquals(List.of(Bloqueo.FIRMANTES_INCOMPLETOS), dto.getBloqueos());
        assertFalse(dto.isPuedeCerrar());
    }

    @Test
    void nombrePersonaNoRepiteLosApellidos() {
        assertEquals("Ana Lema", ReglasCierreProceso.nombrePersona("Ana", "Lema"));
        assertEquals("ANA LEMA", ReglasCierreProceso.nombrePersona("ANA LEMA", "Lema"));
        assertEquals("Ana", ReglasCierreProceso.nombrePersona(" Ana ", null));
        assertEquals("", ReglasCierreProceso.nombrePersona(null, null));
    }
}
