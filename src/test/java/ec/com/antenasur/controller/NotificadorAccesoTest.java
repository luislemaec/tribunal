package ec.com.antenasur.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.facade.UsuarioFacade;
import ec.com.antenasur.model.Usuario;
import ec.com.antenasur.service.PasswordService;
import ec.com.antenasur.service.UsuarioService;

/** El acceso inicial va por enlace de un solo uso: la cédula ya no sirve de clave ni viaja en el correo. */
class NotificadorAccesoTest {

    private static final String CEDULA = "0000000000";
    private final PasswordService claves = new PasswordService();
    private final UsuarioService servicio = new UsuarioService();
    private final Usuario usuario = new Usuario();

    private void poner(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    @BeforeEach
    void preparar() throws Exception {
        usuario.setId(1);
        usuario.setEstado(true);
        usuario.setPermanente(false);
        usuario.setUsername(CEDULA);
        usuario.setContrasenia(claves.hashBcrypt(CEDULA));
        poner(servicio, "passwordService", claves);
        poner(servicio, "usuarioFacade", new UsuarioFacade() {
            @Override
            public Usuario find(Integer id) {
                return usuario;
            }

            @Override
            public Usuario edit(Usuario u) {
                return u;
            }
        });
    }

    @Test
    void elEnlaceInicialAnulaLaCedulaComoClaveYVenceEn72Horas() {
        var solicitud = servicio.emitirEnlaceInicial(1);
        assertFalse(claves.verifyBcrypt(CEDULA, usuario.getContrasenia()));
        assertFalse(usuario.getLink().contains(solicitud.token()));
        Duration vigencia = Duration.between(Instant.now(), usuario.getUsuarioFechaExpira().toInstant());
        assertTrue(vigencia.toHours() >= 71 && vigencia.toHours() <= 72);
    }

    @Test
    void quienYaTieneClavePropiaLaConserva() {
        usuario.setPermanente(true);
        String antes = usuario.getContrasenia();
        assertNull(servicio.emitirEnlaceInicial(1));
        assertNotNull(servicio.emitirEnlaceRestablecimiento(1));
        assertEquals(antes, usuario.getContrasenia());
    }

    @Test
    void sinCorreoDevuelveElEnlaceParaEntregarlo() throws Exception {
        NotificadorAcceso notificador = new NotificadorAcceso();
        poner(notificador, "usuarioService", servicio);
        System.setProperty("tec.public.base-url", "https://ejemplo.test");
        try {
            var r = notificador.notificar(1, CEDULA, "", "Persona", "Asunto", "");
            assertFalse(r.enviado());
            assertTrue(r.enlace().startsWith("https://ejemplo.test/restablecerClave.jsf?token="));
        } finally {
            System.clearProperty("tec.public.base-url");
        }
    }

    @Test
    void reconoceElCorreoQueEsLaCedula() {
        assertTrue(UsuarioDTO.correoEsCedula(" 0000000000@gmail.com", CEDULA));
        assertFalse(UsuarioDTO.correoEsCedula("ana0000000000@gmail.com", CEDULA));
        assertFalse(UsuarioDTO.correoEsCedula("ana@gmail.com", "ana"));
        assertFalse(UsuarioDTO.correoEsCedula(null, CEDULA));
    }

    @Test
    void elCorreoEscapaLosDatosYNoLlevaClave() {
        String con = NotificadorAcceso.cuerpo("<b>Ana</b>", "", "ana", "https://ejemplo.test/x");
        assertTrue(con.contains("&lt;b&gt;Ana"));
        assertTrue(con.contains("https://ejemplo.test/x"));
        assertTrue(NotificadorAcceso.cuerpo("Ana", "", "ana", null).contains("la que usa actualmente"));
    }
}
