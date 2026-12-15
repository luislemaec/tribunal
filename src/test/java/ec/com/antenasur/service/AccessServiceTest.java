package ec.com.antenasur.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Auditoría de acceso: ni el identificador de sesión ni textos del navegador sin limpiar. */
class AccessServiceTest {

    @Test
    void guardaHuellaYNoElIdentificadorDeSesion() {
        String huella = AccessService.huellaSesion("AbC-123");
        assertEquals(64, huella.length());
        assertEquals(huella, AccessService.huellaSesion("AbC-123"));
        assertNotEquals(huella, AccessService.huellaSesion("AbC-124"));
        assertNull(AccessService.huellaSesion(null));
    }

    @Test
    void limpiaYRecortaElNavegador() {
        assertEquals("Mozilla  x", AccessService.texto("Mozilla\r\nx"));
        assertEquals(255, AccessService.texto("a".repeat(900)).length());
        assertNull(AccessService.texto(null));
    }
}
