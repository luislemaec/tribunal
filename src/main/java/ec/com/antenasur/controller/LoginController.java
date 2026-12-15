package ec.com.antenasur.controller;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.RequestScoped;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.primefaces.model.menu.DefaultMenuItem;
import org.primefaces.model.menu.DefaultMenuModel;
import org.primefaces.model.menu.DefaultSubMenu;
import org.primefaces.model.menu.MenuElement;
import org.primefaces.model.menu.MenuGroup;
import org.primefaces.model.menu.MenuModel;

import ec.com.antenasur.bean.LoginBean;
import ec.com.antenasur.bean.ProcesoBean;
import ec.com.antenasur.dto.AuthDataDTO;
import ec.com.antenasur.dto.RolUsuarioDTO;
import ec.com.antenasur.dto.UsuarioDTO;
import ec.com.antenasur.model.AccessAuditory;
import ec.com.antenasur.security.acceso.ClaveSenuelo;
import ec.com.antenasur.security.acceso.ControlIntentosLogin;
import ec.com.antenasur.security.acceso.FormatoUsuario;
import ec.com.antenasur.security.acceso.RegistroSeguridad;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Canal;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Causa;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Evento;
import ec.com.antenasur.security.acceso.RegistroSeguridad.Resultado;
import ec.com.antenasur.security.api.IdentidadTec;
import ec.com.antenasur.service.AccessService;
import ec.com.antenasur.service.MenuService;
import ec.com.antenasur.service.UsuarioService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.JsfUtil;
import ec.com.antenasur.util.MenuVO;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Named
@RequestScoped
@Slf4j
public class LoginController implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private LoginBean loginBean;

    @Inject
    private UsuarioService userService;

    @Inject
    private MenuService menuService;

    @Inject
    private ec.com.antenasur.security.menu.AutorizacionMenuService autorizacionMenu;

    @Inject
    private ec.com.antenasur.security.sesion.SesionesWebEnLinea sesionesWebEnLinea;

    @Inject
    private AccessService accessService;

    @Inject
    ProcesoBean procesoBean;

    @Inject
    private ControlIntentosLogin controlIntentos;

    private transient ControlIntentosLogin.Intento intento;

    @Setter
    @Getter
    private List<RolUsuarioDTO> listaRolesUsuario = new ArrayList<>();

    @Setter
    @Getter
    private List<String> listRolesUserString = new ArrayList<>();

    @Setter
    @Getter
    private List<String> listRolesTem = new ArrayList<>();

    @Setter
    @Getter
    private UsuarioDTO user = new UsuarioDTO();

    /** Entidad de auditoría — uso interno persistente, no se expone a la vista. */
    @Setter
    private AccessAuditory accessAuditory = new AccessAuditory();

    private MenuModel menuModel;

    @Setter
    @Getter
    private String email;

    @Setter
    @Getter
    private String typeElement = "password";

    @Setter
    @Getter
    private String prefijoRoles;

    /** Segundos que un segundo envío del login espera a que termine el primero. */
    private static final long ESPERA_TURNO_LOGIN_SEGUNDOS = 30;

    /**
     * Roles con perfil en la aplicación web: los que admite
     * UsuarioService#cargarContextoUsuarioAutenticado. Un usuario sin ninguno se
     * autentica en Elytron pero no puede cargar su contexto.
     */
    private static final List<String> ROLES_PERFIL_WEB = List.of("SITEC-Administrador", "SITEC-Tribunal",
            "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa");

    @PostConstruct
    private void init() {
        try {
            String paramLoginBean = JsfUtil.getRequestParameter("loginBean");
            if (paramLoginBean != null && !paramLoginBean.isEmpty()
                    && !Boolean.parseBoolean(paramLoginBean)) {
                HttpServletRequest request = JsfUtil.getRequest();
                if (request.getUserPrincipal() != null) {
                    request.logout();
                }
            } else if (!FacesContext.getCurrentInstance().isPostback()
                    && loginBean != null && loginBean.getUserName() != null && loginBean.isLoggedIn()
                    && loginBean.getUsuario() != null) {
                if (Boolean.TRUE.equals(loginBean.getUsuario().getPermanente())) {
                    JsfUtil.redirect("/dashboard.jsf");
                } else {
                    JsfUtil.redirect("/cambioClave.jsf");
                }
                return;
            }
            // La sesión ya fue invalidada por LoginBean.cerrarSessionExpirada()
            // antes de esta redirección; aquí solo se informa al usuario en la
            // misma carga del formulario de login, sin depender de flash scope
            // (que vive en la sesión que acabamos de destruir).
            if (!FacesContext.getCurrentInstance().isPostback()
                    && "1".equals(JsfUtil.getRequestParameter("expirado"))) {
                JsfUtil.addWarningMessageFromBundle("msg.session.expired");
            }
            // El formulario estuvo abierto más que la sesión: LoginFilter descartó el POST.
            if (!FacesContext.getCurrentInstance().isPostback()
                    && "1".equals(JsfUtil.getRequestParameter("vencida"))) {
                JsfUtil.addWarningMessageFromBundle("msg.login.formulario.vencido");
            }
        } catch (Exception e) {
            log.error("Error en init() de LoginController", e);
        }
    }

    /** f:viewAction de login.xhtml: solo fuerza la creación del bean, init() hace el trabajo. */
    public void cargarVista() {
        // Sin acción: ver init().
    }

    public void login() {
        loginBean.setUserName(FormatoUsuario.normalizar(loginBean.getUserName()));
        if (loginBean.getUserName().startsWith(ec.com.antenasur.security.qr.ConfiguracionQr.PREFIJO)) {
            loginBean.setPassword(null);
            contarFormatoInvalido(Causa.PREFIJO_QR);
            JsfUtil.addErrorMessageFromBundle("actaQr.error.acceso");
            return;
        }
        HttpServletRequest request = JsfUtil.getRequest();
        if (!tomarTurnoLogin()) {
            return;
        }

        try {
            // Segundo envío del formulario: el primero ya autenticó esta sesión. Se lleva al
            // usuario a su destino; antes se ignoraba y volvía a mostrarse el login.
            if (loginBean.isLoggedIn() && request.getUserPrincipal() != null) {
                redirigirSesionYaAutenticada();
                return;
            }
            // Formato imposible: no llega a Elytron. Mismo mensaje que una clave equivocada.
            if (!FormatoUsuario.valido(loginBean.getUserName())
                    || !FormatoUsuario.claveValida(loginBean.getPassword())) {
                inicializarAuditoriaAcceso();
                contarFormatoInvalido(Causa.FORMATO);
                registrarErrorLogin();
                guardarAuditoriaAcceso();
                return;
            }
            intento = controlIntentos.iniciar(JsfUtil.getIPAddress(), loginBean.getUserName());
            if (!intento.permitido()) {
                rechazarPorIntentos();
                return;
            }
            inicializarAuditoriaAcceso();
            try {
                autenticarEnContenedor(request);
            } catch (Exception e) {
                if (esErrorTecnico(e)) {
                    controlIntentos.anular(intento);
                    evento(Resultado.ERROR, Causa.TECNICA);
                    log.error("No se pudieron verificar las credenciales en el realm de TEC", e);
                    descartarCredenciales();
                    JsfUtil.addErrorMessageFromBundle("msg.login.no.disponible");
                    return;
                }
                // Solo request.login() puede convertir el error en credenciales inválidas.
                contarFallo(Causa.CREDENCIALES);
                registrarErrorLogin();
                guardarAuditoriaAcceso();
                return;
            }

            if (!tienePerfilWeb(request)) {
                evento(Resultado.RECHAZADO, Causa.SIN_PERFIL);
                cerrarAutenticacionIncompleta(request);
                registrarSinPerfilWeb();
                return;
            }

            try {
                AuthDataDTO authData = cargarContextoUsuarioAutenticado();
                if (!authData.isResolved()) {
                    contarFallo(Causa.SIN_CONTEXTO);
                    cerrarAutenticacionIncompleta(request);
                    registrarLoginRechazado();
                    return;
                }
                prepararSesionAutenticada(request);
                controlIntentos.exito(intento);
                evento(Resultado.EXITOSO, Causa.NINGUNA);
                guardarAuditoriaAcceso();
            } catch (Throwable e) {
                registrarErrorPosteriorAutenticacion(request, e);
                return;
            }

            try {
                redireccionarDespuesDeLogin();
            } catch (Throwable e) {
                registrarErrorRedireccion(request, e);
            }
        } finally {
            // Sin efecto si el intento ya se contó: cubre los rechazos que no son una clave equivocada.
            controlIntentos.anular(intento);
            loginBean.liberarTurnoLogin();
            log.info("=== LOGIN END ===");
        }
    }

    /** Demasiados fallos: no se consulta a Elytron. Se informa igual exista o no el usuario. */
    private void rechazarPorIntentos() {
        evento(Resultado.LIMITADO, Causa.INTENTOS);
        descartarCredenciales();
        JsfUtil.addErrorMessage(Constantes.getMensaje("msg.login.intentos", intento.esperaMinutos()));
    }

    private void contarFallo(Causa causa) {
        evento(Resultado.RECHAZADO, causa);
        avisarAbuso(controlIntentos.fallo(intento));
    }

    private void contarFormatoInvalido(Causa causa) {
        evento(Resultado.RECHAZADO, causa);
        avisarAbuso(controlIntentos.formatoInvalido(JsfUtil.getIPAddress()));
    }

    private void avisarAbuso(ControlIntentosLogin.Resultado resultado) {
        if (resultado == ControlIntentosLogin.Resultado.ABUSO_IP) {
            RegistroSeguridad.registrar(Evento.ABUSO_IP, Resultado.LIMITADO, Causa.INTENTOS, Canal.WEB,
                    JsfUtil.getIPAddress(), null);
        }
    }

    private void evento(Resultado resultado, Causa causa) {
        RegistroSeguridad.registrar(Evento.LOGIN, resultado, causa, Canal.WEB, JsfUtil.getIPAddress(),
                loginBean.getUserName());
    }

    private void descartarCredenciales() {
        loginBean.setUserName("");
        loginBean.setPassword(null);
    }

    /** Usuario para el log: enmascarado y sin caracteres de control. */
    private String usuarioLog() {
        return RegistroSeguridad.enmascarar(loginBean.getUserName());
    }

    /**
     * Distingue la caída del realm de una clave equivocada, para no hacer esperar a nadie por una falla del
     * servidor. Si el usuario no existe iguala el tiempo de respuesta (ClaveSenuelo).
     */
    private boolean esErrorTecnico(Exception e) {
        if (e.getCause() != null) {
            return true;
        }
        try {
            if (!IdentidadTec.existe(loginBean.getUserName())) {
                ClaveSenuelo.verificar();
            }
            return false;
        } catch (Exception realm) {
            return true;
        }
    }

    /**
     * Un solo login a la vez por sesión: si llega un segundo envío mientras el primero
     * sigue en curso, espera a que termine para decidir con su resultado.
     */
    private boolean tomarTurnoLogin() {
        try {
            if (loginBean.esperarTurnoLogin(ESPERA_TURNO_LOGIN_SEGUNDOS)) {
                return true;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.warn("Login de '{}' sin turno tras {} s: otro envío de la misma sesión sigue en curso",
                usuarioLog(), ESPERA_TURNO_LOGIN_SEGUNDOS);
        loginBean.setPassword(null);
        JsfUtil.addWarningMessageFromBundle("msg.login.en.proceso");
        return false;
    }

    private void redirigirSesionYaAutenticada() {
        loginBean.setPassword(null);
        user = loginBean.getUsuario();
        prefijoRoles = (String) JsfUtil.getProperty("roles.sitec", true);
        String destino = Boolean.TRUE.equals(user.getPermanente()) ? resolverDestinoUsuarioPermanente()
                : "/cambioClave.jsf";
        log.info("Segundo envío de login para '{}': la sesión ya está autenticada; se redirige a {}",
                usuarioLog(), destino);
        try {
            JsfUtil.redirect(destino);
        } catch (Exception e) {
            log.error("No se pudo redirigir la sesión ya autenticada de '{}'", usuarioLog(), e);
            JsfUtil.addErrorMessageFromBundle("msg.login.postauth.error");
        }
    }

    private boolean tienePerfilWeb(HttpServletRequest request) {
        for (String rol : ROLES_PERFIL_WEB) {
            if (request.isUserInRole(rol)) {
                return true;
            }
        }
        return false;
    }

    /** Autenticado en Elytron, pero sin un rol con perfil web (p. ej., solo Técnico o Analista). */
    private void registrarSinPerfilWeb() {
        log.warn("Login rechazado para '{}': autenticado, pero sin un rol con perfil web ({})",
                usuarioLog(), ROLES_PERFIL_WEB);
        JsfUtil.addErrorMessageFromBundle("msg.login.sin.perfil");
        loginBean.descartarIngresoIncompleto();
        accessAuditory.setStatus(false);
        guardarAuditoriaAcceso();
    }


    private AuthDataDTO cargarContextoUsuarioAutenticado() {
        prefijoRoles = (String) JsfUtil.getProperty("roles.sitec", true);
        log.info("prefijoRoles resuelto: '{}'", prefijoRoles);

        AuthDataDTO authData = userService.cargarContextoUsuarioAutenticado(loginBean.getUserName(), prefijoRoles);
        listaRolesUsuario = authData.getRolesUsuario();
        listRolesUserString = authData.getNombresRoles();
        this.user = authData.getUsuario();

        log.info("Resultado cargarContextoUsuarioAutenticado -> usuario={}, roles={}, isResolved={}",
                usuarioLog(),
                listRolesUserString,
                authData.isResolved());
        return authData;
    }

    private void inicializarAuditoriaAcceso() {
        String usuario = FormatoUsuario.valido(loginBean.getUserName()) ? loginBean.getUserName()
                : "<formato-invalido>";
        accessAuditory = new AccessAuditory(usuario, JsfUtil.getTimestamp(), JsfUtil.getIPAddress());
    }

    private void registrarLoginRechazado() {
        String motivo = obtenerMotivoRechazo();
        log.warn("Login rechazado por isResolved()=false. Motivo: {}", motivo);
        JsfUtil.addErrorMessageFromBundle("msg.invalid.credentials");
        procesoBean.registraLoginFallido(loginBean.getUserName());
        accessAuditory.setStatus(false);
        guardarAuditoriaAcceso();
    }

    private String obtenerMotivoRechazo() {
        if (user == null) {
            return "Usuario no existe o está inactivo";
        }
        if (listaRolesUsuario == null || listaRolesUsuario.isEmpty()) {
            return "El usuario no tiene roles asignados con prefijo '" + prefijoRoles + "' (ni es Superadmin)";
        }
        return "Datos de autenticación incompletos";
    }

    private void autenticarEnContenedor(HttpServletRequest request) throws Exception {
        if (request.getUserPrincipal() != null) {
            request.logout();
        }
        try {
            request.login(loginBean.getUserName(), loginBean.getPassword());
        } finally {
            loginBean.setPassword(null);
        }
    }

    private void cerrarAutenticacionIncompleta(HttpServletRequest request) {
        try {
            request.logout();
        } catch (Exception e) {
            log.error("Error cerrando autenticación incompleta para usuario '{}'", usuarioLog(), e);
        }
    }

    private void prepararSesionAutenticada(HttpServletRequest request) {
        HttpSession httpSession = request.getSession();
        loginBean.setRoles(listRolesUserString);
        loginBean.setLoggedIn(true);
        loginBean.setTiempoSession(httpSession.getMaxInactiveInterval());
        loginBean.setUsuario(user);

        accessAuditory.setBrowser(request.getHeader("User-Agent"));
        accessAuditory.setStatus(true);
        accessAuditory.setSession(httpSession.getId());
        accessAuditory.setActive(true);
        httpSession.setAttribute("loginBean", loginBean);
        registrarSesionEnLinea(httpSession);
    }

    /** Usuarios en línea (Rep. Registros). Un fallo aquí nunca debe impedir el ingreso. */
    private void registrarSesionEnLinea(HttpSession httpSession) {
        try {
            sesionesWebEnLinea.registrar(httpSession, user != null ? user.getUsername() : null);
        } catch (RuntimeException e) {
            log.warn("No se pudo registrar la sesion en linea de '{}'", usuarioLog(), e);
        }
    }

    private void redireccionarDespuesDeLogin() throws Throwable {
        registrarActividadInicioSesionSinInterrumpir();
        if (Boolean.TRUE.equals(user.getPermanente())) {
            fillMenuModel();
            // fillMenuModel puede cerrar la sesión y redirigir cuando no hay
            // menú disponible. No se debe emitir una segunda redirección.
            if (FacesContext.getCurrentInstance().getResponseComplete()) {
                return;
            }
            String destino = resolverDestinoUsuarioPermanente();
            log.info("Redireccionando a {}", destino);
            JsfUtil.redirect(destino);
            return;
        }

        cargarPaginasCambioClave();
        log.info("Redireccionando a /cambioClave.jsf");
        JsfUtil.redirect("/cambioClave.jsf");
    }

    private String resolverDestinoUsuarioPermanente() {
        boolean tienePassTemp = Boolean.TRUE.equals(user.getTienePasswordTemporal());
        boolean estadoOk = Boolean.TRUE.equals(user.getEstado());
        if (tienePassTemp || !estadoOk) {
            return "/dashboard.jsf";
        }
        if (loginBean.getRoles().contains(prefijoRoles + Constantes.getRolTecnico())
                || loginBean.getRoles().contains(prefijoRoles + Constantes.getRolPresidenteMesa())) {
            return "/actaE.jsf";
        }
        return "/dashboard.jsf";
    }

    private void registrarErrorLogin() {
        JsfUtil.addErrorMessageFromBundle("msg.invalid.credentials");
        procesoBean.registraLoginFallido(loginBean.getUserName());
        loginBean.setUserName("");
        loginBean.setPassword("");
        accessAuditory.setStatus(false);
    }

    private void registrarErrorPosteriorAutenticacion(HttpServletRequest request, Throwable e) {
        log.error("Autenticación correcta, pero falló una operación posterior para usuario '{}'",
                usuarioLog(), e);
        cerrarIngresoIncompleto(request);
        JsfUtil.addErrorMessageFromBundle("msg.login.postauth.error");
    }

    private void registrarErrorRedireccion(HttpServletRequest request, Throwable e) {
        log.error("La autenticación fue correcta, pero no se pudo completar la redirección para usuario '{}'",
                usuarioLog(), e);
        // Si la redirección ya salió, el usuario está en su destino: no se cierra nada.
        if (!FacesContext.getCurrentInstance().getResponseComplete()) {
            cerrarIngresoIncompleto(request);
            JsfUtil.addErrorMessageFromBundle("msg.login.postauth.error");
        }
    }

    /**
     * Retira la autenticación de un ingreso que falló después de request.login(): sin esto
     * la sesión quedaba autenticada en Elytron pero sin contexto de la aplicación, y
     * LoginFilter devolvía al login en cada página. La sesión HTTP sigue viva para que el
     * mensaje se muestre en la misma respuesta.
     */
    private void cerrarIngresoIncompleto(HttpServletRequest request) {
        cerrarAutenticacionIncompleta(request);
        try {
            loginBean.descartarIngresoIncompleto();
            HttpSession sesion = request.getSession(false);
            if (sesion != null) {
                sesionesWebEnLinea.quitar(sesion);
                sesion.removeAttribute("loginBean");
                sesion.removeAttribute("listaPermisos");
            }
        } catch (RuntimeException limpieza) {
            log.error("No se pudo limpiar el ingreso incompleto de '{}'", usuarioLog(), limpieza);
        }
    }

    private void registrarActividadInicioSesionSinInterrumpir() {
        try {
            procesoBean.registraActividad("LOGIN | MÓDULO: ACCESO; RESULTADO: EXITOSO; DETALLE: Inicio de sesión");
        } catch (Exception e) {
            log.error("No se pudo registrar la auditoría posterior a request.login() OK", e);
        }
    }

    private void guardarAuditoriaAcceso() {
        try {
            accessService.create(accessAuditory);
        } catch (Exception e) {
            log.error("Error guardando AccessAuditory", e);
        }
    }

    public void fillMenuModel() throws Throwable {
        String mnemonic = (String) JsfUtil.getProperty("roles.mnemonic", true);
        List<MenuVO> menus = autorizacionMenu.menusActuales();
        // Sin menú no hay páginas permitidas: el ingreso no se completa. LoginController lo
        // cierra y lo informa en el login (antes se cerraba la sesión y el mensaje se perdía
        // en la redirección).
        if (menus == null) {
            throw new IllegalStateException("Sin menú autorizado para los roles del usuario");
        }

        JsfUtil.cargarObjetoSession("listaPermisos", menuService.extraerPaginasPermitidas(menus));

        menuModel = new DefaultMenuModel();
        ec.com.antenasur.model.Menu parentMenu = menuService.findByMenuName(mnemonic);

        for (MenuVO menu : menus) {
            if (menu.getIdMenuParent() != null && menu.getIdMenuParent().equals(parentMenu.getId())) {
                if (!menu.getEndNode()) {
                    DefaultSubMenu subMenu = new DefaultSubMenu();
                    subMenu.setId(idEstable(menu));
                    subMenu.setLabel(menu.getLabelMenu());
                    subMenu.setIcon(menu.getIcon());
                    fillItems(menu, menus, subMenu, null);
                    menuModel.getElements().add(subMenu);
                } else {
                    DefaultMenuItem menuItem_ = new DefaultMenuItem();
                    menuItem_.setId(idEstable(menu));
                    menuItem_.setValue(menu.getLabelMenu());
                    menuItem_.setIcon(menu.getIcon());
                    menuItem_.setOutcome(menu.getActionMenu());
                    menuItem_.setUrl(("S/N").equals(menu.getUrlMenu()) ? null : menu.getUrlMenu());
                    menuItem_.setCommand(menu.getActionMenu() == null || menu.getActionMenu().isEmpty() ? null
                            : menu.getActionMenu());
                    menuModel.getElements().add(menuItem_);
                }
            }
        }
        completarIdsEstables(menuModel.getElements(), null);
        loginBean.inicializarMenuAutorizado(menuModel);
    }

    /** Prefijo de los ids de menú derivados del id de la opción en BD. */
    private static final String PREFIJO_ID_MENU = "tec";

    /**
     * Id de la opción de menú: el componente configurado en BD o, si no tiene, uno
     * derivado del id de la opción. Sin id, PrimeFaces genera uno con un UUID aleatorio
     * cada vez que se arma el menú (en cada inicio de sesión); el menú lateral guarda en
     * cookie los ids de los ítems abiertos y, tras otro login, apuntaba a ítems que ya no
     * existían ("elem.position() is undefined" en layout.js).
     */
    private static String idEstable(MenuVO menu) {
        String componente = menu.getComponenteId();
        if (componente != null && !componente.isBlank()) {
            return componente;
        }
        return menu.getIdMenu() != null ? PREFIJO_ID_MENU + menu.getIdMenu() : null;
    }

    /**
     * Completa los ids derivados con las coordenadas del elemento, en el mismo formato
     * que BaseMenuModel.generateUniqueIds de PrimeFaces ("[_]id|coordenadas"; el "_"
     * solo en el primer nivel): PrimeFaces localiza el ítem por la parte anterior a "|"
     * o por sus coordenadas, así que se comporta igual que con sus ids, pero el valor no
     * cambia entre sesiones. Los ids configurados en BD (componente) se conservan tal cual
     * y los elementos sin id los sigue generando PrimeFaces.
     */
    private static void completarIdsEstables(List<MenuElement> elementos, String coordenadasPadre) {
        for (int i = 0; i < elementos.size(); i++) {
            MenuElement elemento = elementos.get(i);
            String coordenadas = coordenadasPadre == null ? String.valueOf(i) : coordenadasPadre + "_" + i;
            String id = elemento.getId();
            if (id != null && id.startsWith(PREFIJO_ID_MENU) && !id.contains("|")) {
                elemento.setId((coordenadasPadre == null ? "_" : "") + id + "|" + coordenadas);
            }
            if (elemento instanceof MenuGroup grupo) {
                completarIdsEstables(grupo.getElements(), coordenadas);
            }
        }
    }

    private void cargarPaginasCambioClave() {
        List<String> listaPaginas = new ArrayList<>();
        listaPaginas.add("cambioClave.jsf");
        JsfUtil.cargarObjetoSession("listaPermisos", listaPaginas);
    }

    private DefaultMenuItem fillItems(MenuVO menu_, List<MenuVO> menus, DefaultSubMenu menuParent,
            DefaultMenuItem menuItem) {
        for (MenuVO menu : menus) {
            if (menu_.getIdMenu().equals(menu.getIdMenuParent())) {
                if (menu.getEndNode()) {
                    DefaultMenuItem menuItem_ = new DefaultMenuItem();
                    menuItem_.setId(idEstable(menu));
                    menuItem_.setValue(menu.getLabelMenu());
                    menuItem_.setUrl(("S/N").equals(menu.getUrlMenu()) ? null : menu.getUrlMenu());
                    menuItem_.setCommand(menu.getActionMenu() == null || menu.getActionMenu().isEmpty() ? null
                            : menu.getActionMenu());
                    menuItem_.setIcon(menu.getIcon());
                    menuParent.getElements().add(menuItem_);
                } else {
                    addChildElement(menuParent, menu, menus, menuItem);
                }
            }
        }
        return menuItem;
    }

    private void addChildElement(DefaultSubMenu menuParent, MenuVO menu_, List<MenuVO> menus,
            DefaultMenuItem menuItem) {
        DefaultSubMenu submenuChild = new DefaultSubMenu();
        submenuChild.setId(idEstable(menu_));
        submenuChild.setLabel(menu_.getLabelMenu());
        menuParent.getElements().add(submenuChild);
        submenuChild.setIcon(menu_.getIcon());
        DefaultMenuItem menus_ = fillItems(menu_, menus, submenuChild, menuItem);
        if (menus_ != null) {
            submenuChild.getElements().add(menus_);
        }
    }
}
