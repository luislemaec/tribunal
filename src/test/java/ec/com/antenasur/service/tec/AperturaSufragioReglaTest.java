package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.security.qr.VentanaAccesoQr;

/**
 * Regla de horario de la apertura de mesa: solo desde el inicio de la fase SUFRAGIO (hora de
 * Ecuador), sin límite posterior; sin fase vigente se bloquea.
 */
class AperturaSufragioReglaTest {

    /** Fase SUFRAGIO que inicia el 13/12/2026 a las 16:00, guardada como hora de pared (TIMESTAMP sin zona). */
    private static CronogramaFase sufragio(boolean activa) {
        CronogramaFase fase = new CronogramaFase();
        fase.setEstado(activa);
        fase.setFechaInicio(Date.from(LocalDateTime.of(2026, 12, 13, 16, 0).atZone(ZoneId.systemDefault()).toInstant()));
        fase.setFechaFin(Date.from(LocalDateTime.of(2026, 12, 13, 23, 0).atZone(ZoneId.systemDefault()).toInstant()));
        return fase;
    }

    private static Instant enEcuador(int dia, int hora, int minuto) {
        return LocalDateTime.of(2026, 12, dia, hora, minuto).atZone(VentanaAccesoQr.ZONA).toInstant();
    }

    @Test
    void antesDelDiaDeEleccionesSeBloqueaIndicandoFechaYHora() {
        String motivo = DisponibilidadDocumentoMesaService.motivoHorarioApertura(sufragio(true), enEcuador(12, 18, 0));
        assertNotNull(motivo);
        assertTrue(motivo.contains("13/12/2026"), motivo);
        assertTrue(motivo.contains("16:00"), motivo);
    }

    @Test
    void elMismoDiaAntesDeLaHoraSeBloquea() {
        assertNotNull(DisponibilidadDocumentoMesaService.motivoHorarioApertura(sufragio(true), enEcuador(13, 15, 59)));
    }

    @Test
    void desdeLaHoraDeInicioSePermiteSinLimitePosterior() {
        assertNull(DisponibilidadDocumentoMesaService.motivoHorarioApertura(sufragio(true), enEcuador(13, 16, 0)));
        assertNull(DisponibilidadDocumentoMesaService.motivoHorarioApertura(sufragio(true), enEcuador(13, 23, 30)));
        assertNull(DisponibilidadDocumentoMesaService.motivoHorarioApertura(sufragio(true), enEcuador(14, 9, 0)));
    }

    @Test
    void conteoActaYCierreEsperanElInicioDelSufragio() {
        String motivo = DisponibilidadDocumentoMesaService.motivoHorario(sufragio(true), enEcuador(13, 10, 0),
                "escrutinio.horario.bloqueo");
        assertNotNull(motivo);
        assertTrue(motivo.contains("13/12/2026") && motivo.contains("16:00"), motivo);
        assertNull(DisponibilidadDocumentoMesaService.motivoHorario(sufragio(true), enEcuador(13, 16, 5),
                "escrutinio.horario.bloqueo"));
    }

    @Test
    void aperturaAnteriorAlInicioEsAnticipada() {
        assertTrue(DisponibilidadDocumentoMesaService.esAnterior(sufragio(true), enEcuador(20, 10, 15).minusSeconds(
                java.time.Duration.ofDays(30).toSeconds())));
        assertTrue(DisponibilidadDocumentoMesaService.esAnterior(sufragio(true), enEcuador(13, 15, 59)));
        assertFalse(DisponibilidadDocumentoMesaService.esAnterior(sufragio(true), enEcuador(13, 16, 0)));
        // Sin fase vigente no se califica de anticipada (no se ofrece anularla).
        assertFalse(DisponibilidadDocumentoMesaService.esAnterior(null, enEcuador(13, 10, 0)));
        assertFalse(DisponibilidadDocumentoMesaService.esAnterior(sufragio(false), enEcuador(13, 10, 0)));
    }

    @Test
    void sinFaseSufragioVigenteSeBloquea() {
        assertNotNull(DisponibilidadDocumentoMesaService.motivoHorarioApertura(null, enEcuador(13, 17, 0)));
        assertNotNull(DisponibilidadDocumentoMesaService.motivoHorarioApertura(sufragio(false), enEcuador(13, 17, 0)));
    }
}
