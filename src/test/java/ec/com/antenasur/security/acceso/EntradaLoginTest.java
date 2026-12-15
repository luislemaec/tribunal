package ec.com.antenasur.security.acceso;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import at.favre.lib.crypto.bcrypt.BCrypt;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Canal;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Causa;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Evento;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Resultado;

/** Formato del usuario, líneas del log de seguridad y tiempo de respuesta uniforme. */
class EntradaLoginTest {

    @ParameterizedTest
    @ValueSource(strings = { "0601234567", "0601234567001", "admin", "AB123456", "juan.perez", "juan_perez-2",
            "persona+tec@iglesia.org", "Muñoz", "josé" })
    void usuariosLegitimos(String usuario) {
        assertTrue(FormatoUsuario.valido(usuario));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", " ", "' OR '1'='1", "admin'--", "admin;DROP TABLE tb_usuario", "admin\" OR 1=1",
            "admin/*", "admin\n", "admin\r\n2026-12-15 WARN evento=ABUSO_IP", "a b", "TECQR:0601234567", "${jndi:ldap}",
            "<script>", "admin\u0000", "admin\u202e", "admin\u2028" })
    void entradasQueNuncaSonUnUsuario(String usuario) {
        assertFalse(FormatoUsuario.valido(usuario));
    }

    @Test
    void largosMaximos() {
        assertTrue(FormatoUsuario.valido("a".repeat(100)));
        assertFalse(FormatoUsuario.valido("a".repeat(101)));
        assertFalse(FormatoUsuario.valido(null));
        assertTrue(FormatoUsuario.claveValida("' OR 1=1 -- ñ"));
        assertTrue(FormatoUsuario.claveValida("x".repeat(256)));
        assertFalse(FormatoUsuario.claveValida("x".repeat(257)));
        assertFalse(FormatoUsuario.claveValida(null));
    }

    private static String linea(String ip, String usuario) {
        return RegistroSeguridad.linea(Evento.LOGIN, Resultado.RECHAZADO, Causa.CREDENCIALES, Canal.WEB, ip, usuario);
    }

    @Test
    void elUsuarioSeEnmascara() {
        assertEquals("evento=LOGIN resultado=RECHAZADO causa=CREDENCIALES canal=WEB ip=203.0.113.7 usuario=06******67",
                linea("203.0.113.7", "0601234567"));
        assertTrue(linea("203.0.113.7", "admin").endsWith("usuario=a***"));
    }

    @Test
    void nadaDelClienteAgregaLineasNiCampos() {
        String ataque = "x ip=8.8.8.8\r\n2026-12-15 10:00:00,000 WARN evento=ABUSO_IP ip=8.8.8.8";
        String linea = linea("1.1.1.1\n" + ataque, ataque);
        assertEquals("evento=LOGIN resultado=RECHAZADO causa=CREDENCIALES canal=WEB ip=- usuario=<formato-invalido>",
                linea);
    }

    /** El filtro entregado reconoce solo ABUSO_IP: una clave equivocada jamás bloquea una IP. */
    @Test
    void filtroFail2banSoloReconoceAbuso() throws Exception {
        String filtro = Files.readString(Path.of("docs/deployment/fail2ban/filter.d/tec-seguridad.conf"),
                StandardCharsets.UTF_8);
        String expresion = filtro.lines().filter(l -> l.startsWith("failregex")).findFirst().orElseThrow()
                .replaceFirst("failregex\\s*=\\s*", "").replace("<ADDR>", "(?<ip>[0-9A-Fa-f:.]+)");
        Pattern patron = Pattern.compile(expresion);
        // Fail2ban retira la fecha antes de aplicar la expresión.
        String abuso = " WARN " + RegistroSeguridad.linea(Evento.ABUSO_IP, Resultado.LIMITADO, Causa.INTENTOS,
                Canal.WEB, "203.0.113.7", null);
        var coincidencia = patron.matcher(abuso);
        assertTrue(coincidencia.find());
        assertEquals("203.0.113.7", coincidencia.group("ip"));
        assertTrue(patron.matcher(abuso.replace("203.0.113.7", "2001:db8::1").replace("WEB", "API")).find());
        for (Causa causa : Causa.values()) {
            for (Resultado resultado : Resultado.values()) {
                assertFalse(patron.matcher(" WARN " + RegistroSeguridad.linea(Evento.LOGIN, resultado, causa,
                        Canal.WEB, "203.0.113.7", "evento=ABUSO_IP")).find());
            }
        }
    }

    @Test
    void usuarioInexistenteTardaComoUnoReal() {
        byte[] hash = BCrypt.withDefaults().hash(12, "Clave123".getBytes(StandardCharsets.US_ASCII));
        ClaveSenuelo.verificar();
        BCrypt.verifyer().verify("otra".getBytes(StandardCharsets.US_ASCII), hash);
        long real = medir(() -> BCrypt.verifyer().verify("otra".getBytes(StandardCharsets.US_ASCII), hash));
        long senuelo = medir(ClaveSenuelo::verificar);
        assertTrue(senuelo > real / 2 && senuelo < real * 2, "real=" + real + " señuelo=" + senuelo);
    }

    private static long medir(Runnable accion) {
        long menor = Long.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            long inicio = System.nanoTime();
            accion.run();
            menor = Math.min(menor, System.nanoTime() - inicio);
        }
        return menor;
    }
}
