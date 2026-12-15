package ec.com.antenasur.security.acceso;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.security.acceso.ControlIntentosLogin.Intento;
import ec.com.antenasur.security.acceso.ControlIntentosLogin.Resultado;

/** Fuerza bruta: esperas por usuario e IP sin afectar a quienes comparten la misma IP. */
class ControlIntentosLoginTest {

    private static final String IP = "203.0.113.7";
    private Instant ahora = Instant.parse("2026-12-15T12:00:00Z");
    private final ControlIntentosLogin control = new ControlIntentosLogin(new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zona) { return this; }
        @Override public Instant instant() { return ahora; }
    });

    private Resultado fallar(String ip, String usuario) {
        Intento i = control.iniciar(ip, usuario);
        assertTrue(i.permitido(), () -> ip + " " + usuario + " espera " + i.esperaSegundos());
        return control.fallo(i);
    }

    private void fallar(String ip, String usuario, int veces) {
        for (int i = 0; i < veces; i++) {
            fallar(ip, usuario);
        }
    }

    private void ingresar(String ip, String usuario) {
        Intento i = control.iniciar(ip, usuario);
        assertTrue(i.permitido());
        control.exito(i);
    }

    private long espera(String ip, String usuario) {
        Intento i = control.iniciar(ip, usuario);
        control.anular(i);
        return i.esperaSegundos();
    }

    private void avanzar(int segundos) {
        ahora = ahora.plus(Duration.ofSeconds(segundos));
    }

    @Test
    void cincoFallosImponenEsperaCreciente() {
        for (long esperada : new long[] { 60, 300, 900, 900 }) {
            fallar(IP, "admin", 5);
            assertEquals(esperada, espera(IP, "admin"));
            avanzar((int) esperada);
            assertEquals(0, espera(IP, "admin"));
        }
    }

    @Test
    void mayusculasYEspaciosNoEvitanElLimite() {
        fallar(IP, "admin", 3);
        fallar(IP, " ADMIN ", 2);
        assertEquals(60, espera(IP, "Admin"));
    }

    @Test
    void elDuenoDeLaCuentaIngresaDesdeOtraIp() {
        fallar(IP, "0601234567", 5);
        assertTrue(espera(IP, "0601234567") > 0);
        ingresar("198.51.100.20", "0601234567");
    }

    @Test
    void ipCompartidaConMuchosIngresosCorrectosNoSeLimita() {
        for (int i = 0; i < 500; i++) {
            ingresar(IP, "usuario" + i);
        }
    }

    @Test
    void unUsuarioEnEsperaNoAfectaAOtroDeLaMismaIp() {
        fallar(IP, "0601234567", 5);
        ingresar(IP, "0607654321");
    }

    @Test
    void ingresoCorrectoOlvidaLosFallos() {
        fallar(IP, "admin", 4);
        ingresar(IP, "admin");
        fallar(IP, "admin", 4);
        assertEquals(0, espera(IP, "admin"));
    }

    @Test
    void ataqueDistribuidoContraUnaCuentaTieneTope() {
        for (int i = 0; i < ControlIntentosLogin.MAX_USUARIO; i++) {
            fallar("198.51.100." + i, "admin");
        }
        assertEquals(900, espera("192.0.2.1", "admin"));
        avanzar(900);
        assertEquals(0, espera("192.0.2.1", "admin"));
    }

    @Test
    void unaIpQuePruebaMuchosUsuariosSeInformaUnaVez() {
        for (int i = 0; i < ControlIntentosLogin.MAX_IP - 1; i++) {
            assertEquals(Resultado.CONTADO, fallar(IP, "u" + i));
        }
        assertEquals(Resultado.ABUSO_IP, fallar(IP, "ultimo"));
        assertTrue(espera(IP, "otro") > 0);
        assertEquals(Resultado.CONTADO, control.formatoInvalido(IP));
    }

    @Test
    void ipConIngresosCorrectosNuncaSeInformaAFail2ban() {
        ingresar(IP, "presidente");
        for (int i = 0; i < ControlIntentosLogin.MAX_IP - 1; i++) {
            fallar(IP, "u" + i);
        }
        assertEquals(Resultado.ESPERA_INICIADA, fallar(IP, "ultimo"));
    }

    @Test
    void pocosUsuariosEquivocadosNoSeInformanAFail2ban() {
        Resultado ultimo = null;
        for (int i = 0; i < ControlIntentosLogin.MAX_IP; i++) {
            Intento intento = control.iniciar(IP, "u" + i % 9);
            while (!intento.permitido()) {
                avanzar((int) intento.esperaSegundos());
                intento = control.iniciar(IP, "u" + i % 9);
            }
            ultimo = control.fallo(intento);
            assertFalse(ultimo == Resultado.ABUSO_IP);
        }
    }

    @Test
    void inyeccionesRepetidasSeInforman() {
        Resultado ultimo = null;
        for (int i = 0; i < ControlIntentosLogin.MAX_IP; i++) {
            ultimo = control.formatoInvalido(IP);
        }
        assertEquals(Resultado.ABUSO_IP, ultimo);
    }

    @Test
    void errorTecnicoNoCuentaComoFallo() {
        for (int i = 0; i < 50; i++) {
            control.anular(control.iniciar(IP, "admin"));
        }
        assertEquals(0, espera(IP, "admin"));
    }

    @Test
    void unIntentoSoloSeCuentaUnaVez() {
        Intento i = control.iniciar(IP, "admin");
        control.exito(i);
        assertEquals(Resultado.CONTADO, control.fallo(i));
        fallar(IP, "admin", 4);
        assertEquals(0, espera(IP, "admin"));
    }

    @Test
    void enviosParalelosNoSuperanElLimite() throws Exception {
        AtomicInteger admitidos = new AtomicInteger();
        CountDownLatch salida = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(40);
        try {
            CountDownLatch fin = new CountDownLatch(40);
            for (int i = 0; i < 40; i++) {
                hilos.submit(() -> {
                    salida.await();
                    if (control.iniciar(IP, "admin").permitido()) {
                        admitidos.incrementAndGet();
                    }
                    fin.countDown();
                    return null;
                });
            }
            salida.countDown();
            fin.await();
        } finally {
            hilos.shutdownNow();
        }
        assertEquals(ControlIntentosLogin.MAX_PAR, admitidos.get());
    }

    @Test
    void llenarLaMemoriaNoDejaSinIngresoALosDemas() {
        for (int i = 0; i < ControlIntentosLogin.MAX_CLAVES + 500; i++) {
            control.fallo(control.iniciar("10." + i / 65536 + "." + i / 256 % 256 + "." + i % 256, "falso" + i));
        }
        ingresar(IP, "0601234567");
    }

    @Test
    void ipv6SeAgrupaPorRed() {
        assertEquals(ControlIntentosLogin.red("2001:db8:1:2::1"), ControlIntentosLogin.red("2001:db8:1:2:ffff::9"));
        assertFalse(ControlIntentosLogin.red("2001:db8:1:2::1").equals(ControlIntentosLogin.red("2001:db8:1:3::1")));
        assertEquals("203.0.113.7", ControlIntentosLogin.red("::ffff:203.0.113.7"));
    }

    @Test
    void recuperacionDeClaveTieneTopePorUsuarioEIp() {
        for (int i = 0; i < ControlIntentosLogin.MAX_RECUPERACION_USUARIO; i++) {
            assertTrue(control.permitirRecuperacion("198.51.100." + i, "admin"));
        }
        assertFalse(control.permitirRecuperacion(IP, "admin"));
        for (int i = 1; i < ControlIntentosLogin.MAX_RECUPERACION_IP; i++) {
            assertTrue(control.permitirRecuperacion(IP, "u" + i));
        }
        assertFalse(control.permitirRecuperacion(IP, "otro"));
        avanzar(900);
        assertTrue(control.permitirRecuperacion(IP, "admin"));
        // La recuperación no consume intentos de ingreso.
        ingresar(IP, "admin");
    }
}
