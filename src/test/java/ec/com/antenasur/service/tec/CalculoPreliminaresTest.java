package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.FiltroPreliminaresDTO;
import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.dto.OpcionPadronDTO;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO;
import ec.com.antenasur.dto.VotoPreliminarDTO;
import ec.com.antenasur.enums.EstadoEscrutinio;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.security.qr.VentanaAccesoQr;

/** Reglas de los resultados preliminares: mesas que suman, filtros, ranking y horario de publicación. */
class CalculoPreliminaresTest {

    private final List<MesaPreliminarDTO> mesas = new ArrayList<>();
    private final List<VotoPreliminarDTO> votos = new ArrayList<>();

    CalculoPreliminaresTest() {
        // Cantón 1 (parroquia 10, recinto 100): validada, cerrada, parcial y reabierta.
        mesa(1, 1, EstadoEscrutinio.CERRADO, 1, 60, 30, 5, 3);
        mesa(2, 1, EstadoEscrutinio.CERRADO, 0, 40, 50, 2, 1);
        mesa(3, 1, EstadoEscrutinio.CONTEO_REGISTRADO, 0, 10, 80, 0, 0);
        mesa(4, 1, EstadoEscrutinio.REABIERTO, 1, 5, 6, 1, 1);
        // Cantón 2 (parroquia 20, recinto 200): sin nada que sumar, aunque haya filas de votos.
        mesa(5, 2, EstadoEscrutinio.OBSERVADO, 0, 99, 99, 9, 9);
        mesa(6, 2, EstadoEscrutinio.ANULADO, 0, 99, 99, 9, 9);
        mesa(7, 2, EstadoEscrutinio.ABIERTO, 0);
        mesa(8, 2, null, 0);
    }

    private void mesa(int id, int canton, EstadoEscrutinio estado, long validadas, long... conteo) {
        mesas.add(new MesaPreliminarDTO(id, "Mesa " + id, canton * 100, "Recinto " + canton, canton * 10,
                "Parroquia " + canton, canton, "Cantón " + canton, estado, 100L, validadas));
        if (conteo.length == 4) {
            voto(id, 1, "LISTA 1", "LISTA", "1", "Unidad", conteo[0]);
            voto(id, 2, "LISTA 2", "LISTA", "2", "Esperanza", conteo[1]);
            voto(id, 3, "VOTOS NULOS", "ESPECIAL", null, null, conteo[2]);
            voto(id, 4, "VOTOS EN BLANCO", "ESPECIAL", null, null, conteo[3]);
            voto(id, 5, "PAPELETAS NO UTILIZADAS", "ESPECIAL", null, null, 500);
        }
    }

    private void voto(int mesa, int categoria, String nombre, String tipo, String numero, String lista, long total) {
        votos.add(new VotoPreliminarDTO(mesa, categoria, nombre, categoria, tipo, numero, lista, null, total));
    }

    private ResultadosPreliminaresDTO calcular(FiltroPreliminaresDTO filtro, boolean visibles) {
        ResultadosPreliminaresDTO r = new ResultadosPreliminaresDTO();
        r.setVotosVisibles(visibles);
        CalculoPreliminares.calcular(r, mesas, votos, filtro);
        return r;
    }

    private static FiltroPreliminaresDTO filtro(Integer canton, Integer mesa, boolean parciales) {
        return new FiltroPreliminaresDTO(canton, null, null, mesa, parciales);
    }

    @Test
    void sumaSoloMesasCerradasValidadasONo() {
        ResultadosPreliminaresDTO r = calcular(filtro(null, null, false), true);
        assertEquals(8, r.getTotalMesas());
        assertEquals(2, r.getMesasReportadas());
        assertEquals(1, r.getMesasOficiales());
        assertEquals(1, r.getMesasPorValidar());
        assertEquals(2, r.getMesasParciales());
        assertEquals(1, r.getMesasAbiertas());
        assertEquals(3, r.getMesasPendientes());
        assertEquals(6, r.getMesasSinCerrar());
        assertEquals("25.00", r.getPorcentajeAvance().toPlainString());
        assertEquals(180, r.getVotosValidos());
        assertEquals(7, r.getVotosNulos());
        assertEquals(4, r.getVotosBlancos());
        assertEquals(191, r.getSufragantes());
        // Participación sobre el padrón de las mesas contadas (200), no de todo el proceso.
        assertEquals("95.50", r.getParticipacion().toPlainString());
    }

    @Test
    void rankingDescendenteConPorcentajeYDiferencia() {
        ResultadosPreliminaresDTO r = calcular(filtro(null, null, false), true);
        assertEquals("Unidad", r.getListas().get(0).getNombre());
        assertEquals(100, r.getListas().get(0).getVotos());
        assertEquals("55.56", r.getListas().get(0).getPorcentaje().toPlainString());
        assertEquals(0, r.getListas().get(0).getDiferenciaPrimero());
        assertEquals(80, r.getListas().get(1).getVotos());
        assertEquals(20, r.getListas().get(1).getDiferenciaPrimero());
        assertEquals("Unidad", r.getLider().getNombre());
        assertEquals("11.11", r.getVentajaPuntos().toPlainString());
        assertFalse(r.isEmpate());
    }

    @Test
    void losParcialesSumanSoloSiSePidenYNoCambianElAvance() {
        ResultadosPreliminaresDTO r = calcular(filtro(null, null, true), true);
        assertEquals(4, r.getMesasContadas());
        assertEquals(2, r.getMesasReportadas());
        assertEquals("25.00", r.getPorcentajeAvance().toPlainString());
        // 60+40+10+5 y 30+50+80+6: con parciales cambia el primer lugar.
        assertEquals("Esperanza", r.getLider().getNombre());
        assertEquals(166, r.getLider().getVotos());
        assertEquals(51, r.getSegundo().getDiferenciaPrimero());
    }

    @Test
    void elEmpateNoTieneUnSoloLider() {
        votos.clear();
        voto(1, 1, "LISTA 1", "LISTA", "1", "Unidad", 50);
        voto(1, 2, "LISTA 2", "LISTA", "2", "Esperanza", 50);
        voto(1, 6, "LISTA 3", "LISTA", "3", "Fe", 10);
        ResultadosPreliminaresDTO r = calcular(filtro(null, null, false), true);
        assertTrue(r.isEmpate());
        assertNull(r.getLider());
        assertEquals(2, r.getLideres().size());
        assertEquals(List.of(1, 1, 3), r.getListas().stream().map(l -> l.getPosicion()).toList());
    }

    @Test
    void sinVotosNadieLidera() {
        votos.clear();
        voto(1, 1, "LISTA 1", "LISTA", "1", "Unidad", 0);
        ResultadosPreliminaresDTO r = calcular(filtro(null, null, false), true);
        assertTrue(r.getLideres().isEmpty());
        assertEquals("0", r.getParticipacion().toPlainString().substring(0, 1));
    }

    @Test
    void filtrosEncadenados() {
        ResultadosPreliminaresDTO r = calcular(filtro(2, null, true), true);
        assertEquals(4, r.getTotalMesas());
        assertEquals(0, r.getSufragantes());
        assertEquals(List.of("Parroquia 2"), r.getParroquias().stream().map(OpcionPadronDTO::getNombre).toList());
        assertEquals(2, r.getCantones().size());
        assertEquals(4, r.getMesas().size());

        FiltroPreliminaresDTO unaMesa = filtro(1, 1, false);
        ResultadosPreliminaresDTO m = calcular(unaMesa, true);
        assertEquals(1, m.getTotalMesas());
        assertEquals(98, m.getSufragantes());
        assertEquals(4, m.getMesas().size(), "el selector conserva las demás mesas del recinto");
    }

    @Test
    void unNivelQueNoPerteneceAlSuperiorSeDescarta() {
        FiltroPreliminaresDTO f = new FiltroPreliminaresDTO(2, 10, 100, 1, false);
        ResultadosPreliminaresDTO r = calcular(f, true);
        assertNull(f.getParroquiaId());
        assertNull(f.getRecintoId());
        assertNull(f.getMesaId());
        assertEquals(2, f.getCantonId());
        assertEquals(4, r.getTotalMesas());
    }

    @Test
    void antesDelFinDelSufragioSoloSeEntregaElAvance() {
        ResultadosPreliminaresDTO r = calcular(filtro(null, null, true), false);
        assertEquals(2, r.getMesasReportadas());
        assertEquals(0, r.getSufragantes());
        assertTrue(r.getListas().isEmpty());
    }

    @Test
    void elHorarioUsaElFinDeLaFaseActivaEnHoraDeEcuador() {
        CronogramaFase fase = new CronogramaFase();
        fase.setEstado(true);
        fase.setFechaFin(Date.from(LocalDateTime.of(2026, 12, 13, 16, 0).atZone(ZoneId.systemDefault()).toInstant()));
        Instant fin = LocalDateTime.of(2026, 12, 13, 16, 0).atZone(VentanaAccesoQr.ZONA).toInstant();
        assertNotNull(fin);
        assertFalse(CalculoPreliminares.sufragioTerminado(fase, fin.minusSeconds(1)));
        assertTrue(CalculoPreliminares.sufragioTerminado(fase, fin));
        fase.setEstado(false);
        assertFalse(CalculoPreliminares.sufragioTerminado(fase, fin.plusSeconds(60)));
        assertFalse(CalculoPreliminares.sufragioTerminado(null, fin));
    }
}
