/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ec.com.antenasur.bean;

import java.io.IOException;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;

import jakarta.enterprise.context.SessionScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import jakarta.validation.constraints.Email;
import org.primefaces.model.menu.MenuModel;

import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.model.AccessAuditory;
import ec.com.antenasur.service.AccessService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author Luis Lema <lemaedu@gmail.com>
 */
@Named(value = "loginBean")
@SessionScoped
@Slf4j
public class LoginBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Setter
    @Getter
    private String userName, password, passwordTemp;

    @Setter
    @Getter
    @Email
    private String email;

    @Setter
    private UsuarioDTO usuario;

    private Map<String, Object> content;

    @Setter
    @Getter
    private boolean loggedIn;

    /**
     * Acceso a la App en el topbar (toopbar.xhtml), sin ventanas emergentes: se muestra a usuarios
     * con correo Gmail, que pueden instalarla desde Google Play.
     */
    public boolean isPromocionAppDisponible() {
        if (!loggedIn || usuario == null || usuario.getCorreo() == null) {
            return false;
        }
        String correo = usuario.getCorreo().trim().toLowerCase(java.util.Locale.ROOT);
        return correo.endsWith("@gmail.com") || correo.endsWith("@googlemail.com");
    }

    /**
     * Turno de login de la sesión: un segundo envío del formulario (doble clic, Enter +
     * clic) espera a que termine el primero en vez de procesarse en paralelo, y luego
     * LoginController lo redirige según el resultado. Se toma y se libera en el mismo hilo.
     */
    private final java.util.concurrent.locks.ReentrantLock turnoLogin = new java.util.concurrent.locks.ReentrantLock();

    @Setter
    @Getter
    private boolean internalUsuario;

    @Setter
    @Getter
    private MenuModel menuModel;

    @Getter
    @Setter
    private List<String> roles;

    @Getter
    @Setter
    private int tiempoSession;

    @Inject
    private AccessService accessService;

    @Setter
    private AccessAuditory accessAuditory;

    @Inject
    ProcesoBean procesoBean;

    @Getter
    @Setter
    String servidor, sistema;

    public LoginBean() {

    }

    @PostConstruct
    private void init() {
        try {
            sistema = Constantes.getMensaje("sistema");
            // Etiqueta del ambiente. Se lee de la system property -Dapp.environment;
            // si no está definida, asume DESARROLLO. Antes este bloque hacía dos
            // reverse-DNS lookups via InetAddress.getLocalHost() cuyo resultado se
            // descartaba inmediatamente — eso bloqueaba la primera carga del login
            // hasta 30s en redes con DNS lento. Para definir el ambiente real,
            // arranque WildFly con -Dapp.environment="P R O D U C C I Ó N" (etc.).
            servidor = System.getProperty("app.environment", "D E S A R R O L L O");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public UsuarioDTO getUsuario() {
        if (usuario == null) {
            usuario = new UsuarioDTO();
        }
        return usuario;
    }

    private void registerAdditory(String session) {
        try {
            accessAuditory = accessService.findBySession(session);
            if (accessAuditory != null) {
                accessAuditory.setLogout(JsfUtil.getTimestamp());
                accessAuditory.setActive(false);
                accessService.edit(accessAuditory);
            }
        } catch (Exception e) {
            log.error("No se pudo registrar el cierre en la auditoría de acceso", e);
        }
    }

    /**
     * Registra el cierre antes de retirar la identidad Elytron. La bitácora no
     * debe impedir que la sesión se cierre aunque su almacenamiento falle.
     */
    private void registrarCierreSesion(HttpServletRequest request, String actividad) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            registerAdditory(session.getId());
        }
        try {
            procesoBean.registraActividad(actividad);
        } catch (Exception e) {
            log.error("No se pudo registrar la actividad de cierre de sesión", e);
        }
    }

    /**
     * Invalida la sesión si sigue viva. Igual que en {@code LoginFilter} y
     * {@code ControlHttpSesionQr}: una petición concurrente (doble clic en
     * cerrar sesión, o el idle-monitor disparando justo cuando otra acción ya
     * invalidó la sesión) puede adelantarse entre el chequeo y la invalidación;
     * IllegalStateException en ese caso se ignora porque el resultado deseado
     * (sesión inválida) ya se cumplió.
     */
    private void invalidarSesion(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignorada) {
                /* Ya invalidada por otra petición concurrente. */
            }
        }
    }

    /** Elimina el contexto de aplicación antes de destruir la sesión HTTP. */
    private void limpiarEstadoAutenticacion() {
        userName = null;
        password = null;
        passwordTemp = null;
        email = null;
        usuario = null;
        roles = null;
        loggedIn = false;
        internalUsuario = false;
        tiempoSession = 0;
        menuModel = null;
        content = null;
        accessAuditory = null;
    }

    private void cerrarAutenticacion(HttpServletRequest request) {
        try {
            request.logout();
        } catch (ServletException e) {
            log.error("No se pudo cerrar la autenticación HTTP", e);
        } finally {
            limpiarEstadoAutenticacion();
            invalidarSesion(request);
        }
    }

    /**
     * Método para cerrar sesión
     *
     * @return
     * @throws IOException
     * @throws RuntimeException
     * @throws ServletException
     */
    public void logout() throws RuntimeException, IOException, ServletException {
        HttpServletRequest request = JsfUtil.getRequest();
        registrarCierreSesion(request,
                "LOGOUT | MÓDULO: ACCESO; RESULTADO: EXITOSO; DETALLE: Cierre de sesión");
        cerrarAutenticacion(request);
        JsfUtil.redirect("/");
    }

    /**
     * Cancela el cambio obligatorio de clave. La cuenta conserva su estado de
     * cambio pendiente; únicamente se retira la autenticación temporal y se
     * vuelve al inicio de sesión con una sesión nueva.
     */
    public void cancelarCambioClaveObligatorio() throws IOException {
        HttpServletRequest request = JsfUtil.getRequest();
        registrarCierreSesion(request,
                "LOGOUT | MÓDULO: ACCESO; RESULTADO: CANCELADO; DETALLE: Cambio obligatorio de clave cancelado");
        cerrarAutenticacion(request);
        JsfUtil.redirect("/login.jsf");
    }

    public void updateUsuario() throws RuntimeException, IOException, ServletException {
        JsfUtil.redirect("/paginas/administracion/actualizar.jsf");
    }

    public Map<String, Object> getContent() {
        if (content != null) {
            for (Map.Entry<String, Object> entry : content.entrySet()) {
                System.out.println("Key : " + entry.getKey() + "Value : " + entry.getValue());
            }
        }
        return content;
    }

    public void cerrarSessionExpirada() throws RuntimeException, IOException {
        log.info("Sesion causa=IDLE_MONITOR; timeoutSegundos={}", tiempoSession);
        HttpServletRequest request = JsfUtil.getRequest();
        registrarCierreSesion(request,
                "LOGOUT | MÓDULO: ACCESO; RESULTADO: EXPIRADO; DETALLE: Sesión expirada");
        cerrarAutenticacion(request);
        // Redirige directo al login (no a /errors/viewExpired.jsf) para que
        // LoginController muestre "Su sesión ha expirado por inactividad" en el
        // propio formulario, sin paso intermedio.
        JsfUtil.redirect("/login.jsf?expirado=1");
    }

    public void cerrarSessionRedireccionar(String url) throws RuntimeException, IOException {
        HttpServletRequest request = JsfUtil.getRequest();
        cerrarAutenticacion(request);
        JsfUtil.redirect(url);
    }

    public void setContent(Map<String, Object> content) {
        this.content = content;
    }

    /** Espera el turno de login hasta {@code segundos}; false si otro envío lo sigue ocupando. */
    public boolean esperarTurnoLogin(long segundos) throws InterruptedException {
        return turnoLogin.tryLock(segundos, java.util.concurrent.TimeUnit.SECONDS);
    }

    public void liberarTurnoLogin() {
        if (turnoLogin.isHeldByCurrentThread()) {
            turnoLogin.unlock();
        }
    }

    /**
     * Descarta el contexto de un ingreso que no se completó (falló después de
     * request.login()). La sesión HTTP sigue viva para mostrar el mensaje en el login.
     */
    public void descartarIngresoIncompleto() {
        limpiarEstadoAutenticacion();
    }

    public void inicializarMenuAutorizado(MenuModel menuAutorizado) {
        this.menuModel = menuAutorizado;
    }

    /**
     * Metodo cierra sesion, redirije a pagina de notificacion de cambio
     * correcto
     *
     * @throws RuntimeException
     * @throws IOException
     * @throws ServletException
     */
    public void passwordChangued() throws RuntimeException, IOException, ServletException {
        HttpServletRequest request = JsfUtil.getRequest();
        registrarCierreSesion(request,
                "LOGOUT | MÓDULO: ACCESO; RESULTADO: EXITOSO; DETALLE: Cierre tras cambio de clave");
        cerrarAutenticacion(request);
    }

}
