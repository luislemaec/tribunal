package ec.com.antenasur.security.acceso;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.Principal;
import java.security.spec.AlgorithmParameterSpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.wildfly.security.auth.permission.LoginPermission;
import org.wildfly.security.auth.SupportLevel;
import org.wildfly.security.auth.server.RealmIdentity;
import org.wildfly.security.auth.server.SecurityDomain;
import org.wildfly.security.auth.server.SecurityRealm;
import org.wildfly.security.credential.Credential;
import org.wildfly.security.evidence.Evidence;
import org.wildfly.security.evidence.PasswordGuessEvidence;

import ec.com.antenasur.security.api.IdentidadTec;

/** Autenticación de IdentidadTec contra un dominio Elytron real con un realm en memoria. */
class IdentidadLoginTest {

    private final ClassLoader cargador = getClass().getClassLoader();

    @BeforeEach
    void registrarDominio() {
        SecurityDomain.builder().addRealm("prueba", new RealmPrueba()).build().setDefaultRealmName("prueba")
                .setPermissionMapper((p, r) -> permiso -> LoginPermission.getInstance().implies(permiso)).build()
                .registerWithClassLoader(cargador);
        Thread.currentThread().setContextClassLoader(cargador);
    }

    @AfterEach
    void retirarDominio() {
        SecurityDomain.unregisterClassLoader(cargador);
    }

    @Test
    void claveCorrectaIngresa() throws Exception {
        var identidad = IdentidadTec.autenticar("admin", "Prueba123".toCharArray());
        assertNotNull(identidad);
        assertEquals("admin", identidad.getPrincipal().getName());
    }

    @Test
    void claveEquivocadaUsuarioInexistenteEInyeccionSeRechazanIgual() throws Exception {
        assertNull(IdentidadTec.autenticar("admin", "otra".toCharArray()));
        assertNull(IdentidadTec.autenticar("nadie", "Prueba123".toCharArray()));
        assertNull(IdentidadTec.autenticar("' OR '1'='1", "' OR '1'='1".toCharArray()));
        assertNull(IdentidadTec.autenticar("admin", "' OR '1'='1".toCharArray()));
    }

    @Test
    void existeNoDejaIdentidadActiva() throws Exception {
        assertTrue(IdentidadTec.existe("admin"));
        assertFalse(IdentidadTec.existe("nadie"));
        assertTrue(SecurityDomain.getCurrent().getCurrentSecurityIdentity().isAnonymous());
    }

    /** Un solo usuario: admin. */
    private static final class RealmPrueba implements SecurityRealm {
        @Override
        public RealmIdentity getRealmIdentity(Principal principal) {
            boolean existe = "admin".equals(principal.getName());
            return new RealmIdentity() {
                @Override public Principal getRealmIdentityPrincipal() { return principal; }
                @Override public boolean exists() { return existe; }
                @Override public SupportLevel getCredentialAcquireSupport(Class<? extends Credential> tipo,
                        String algoritmo, AlgorithmParameterSpec parametros) { return SupportLevel.UNSUPPORTED; }
                @Override public <C extends Credential> C getCredential(Class<C> tipo) { return null; }
                @Override public SupportLevel getEvidenceVerifySupport(Class<? extends Evidence> tipo,
                        String algoritmo) { return SupportLevel.SUPPORTED; }
                @Override public boolean verifyEvidence(Evidence evidencia) {
                    return existe && evidencia instanceof PasswordGuessEvidence clave
                            && "Prueba123".equals(new String(clave.getGuess()));
                }
            };
        }

        @Override
        public SupportLevel getCredentialAcquireSupport(Class<? extends Credential> tipo, String algoritmo,
                AlgorithmParameterSpec parametros) {
            return SupportLevel.UNSUPPORTED;
        }

        @Override
        public SupportLevel getEvidenceVerifySupport(Class<? extends Evidence> tipo, String algoritmo) {
            return SupportLevel.SUPPORTED;
        }
    }
}
