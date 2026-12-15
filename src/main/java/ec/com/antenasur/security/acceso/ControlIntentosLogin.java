package ec.com.antenasur.security.acceso;

import java.net.InetAddress;
import java.time.Clock;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Protección contra fuerza bruta del ingreso web y de la App. Solo cuentan los fallos: muchas
 * personas tras una misma IP (recinto, red móvil) pueden ingresar a la vez.
 * <ul>
 * <li>Mismo usuario desde la misma IP: cada 5 fallos, espera de 1, 5 y 15 minutos. Desde otra IP
 * el usuario puede ingresar, así nadie deja sin acceso a otro con solo conocer su cédula.</li>
 * <li>Usuario, entre todas las IP: 30 fallos en 15 minutos (ataque distribuido).</li>
 * <li>IP, entre todos los usuarios: 100 fallos en 15 minutos (muchos usuarios, pocas claves).</li>
 * </ul>
 * Es igual exista o no el usuario. En memoria y por nodo; se reinicia con el servidor. La memoria
 * está acotada: al llenarse se olvida lo más antiguo, nunca se rechaza a todos.
 */
@ApplicationScoped
public class ControlIntentosLogin {

    static final int MAX_PAR = 5;
    static final int MAX_USUARIO = 30;
    static final int MAX_IP = 100;
    static final int MAX_RECUPERACION_USUARIO = 5;
    static final int MAX_RECUPERACION_IP = 30;
    private static final long MINUTO = 60_000L;
    private static final long[] ESPERAS = { MINUTO, 5 * MINUTO, 15 * MINUTO };
    static final long VENTANA = 15 * MINUTO;
    /** Sin fallos durante este tiempo, el escalón de espera vuelve al inicio. */
    private static final long OLVIDO_PAR = 60 * MINUTO;
    /** Una IP con un ingreso correcto reciente se considera compartida por usuarios reales. */
    private static final long IP_CONOCIDA = 12 * 60 * MINUTO;
    static final int MAX_CLAVES = 20_000;
    static final int MIN_USUARIOS_ABUSO = 10;
    /** Verificaciones simultáneas sin resultado aún: espera breve, no es un bloqueo. */
    private static final int ESPERA_EN_CURSO_SEGUNDOS = 5;

    public enum Resultado { CONTADO, ESPERA_INICIADA, ABUSO_IP }

    /** Intento admitido; debe terminar en {@link #exito}, {@link #fallo} o {@link #anular}. */
    public static final class Intento {
        private final String ip;
        private final String usuario;
        private final long esperaSegundos;
        private boolean cerrado;

        private Intento(String ip, String usuario, long esperaSegundos) {
            this.ip = ip;
            this.usuario = usuario;
            this.esperaSegundos = esperaSegundos;
            this.cerrado = esperaSegundos > 0;
        }

        public boolean permitido() {
            return esperaSegundos == 0;
        }

        public long esperaSegundos() {
            return esperaSegundos;
        }

        public long esperaMinutos() {
            return Math.max(1, (esperaSegundos + 59) / 60);
        }
    }

    private static final class Contador {
        int fallos;
        int enCurso;
        int nivel;
        long hasta;
        long bloqueado;
        long ultimoExito;
        boolean avisado;
        Set<String> usuarios;
    }

    private static final class Memoria extends LinkedHashMap<String, Contador> {
        private static final long serialVersionUID = 1L;

        Memoria() {
            super(256, 0.75f, true);
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Contador> antiguo) {
            return size() > MAX_CLAVES;
        }
    }

    private final Map<String, Contador> pares = new Memoria();
    private final Map<String, Contador> usuarios = new Memoria();
    private final Map<String, Contador> ips = new Memoria();
    private final Map<String, Contador> recuperaciones = new Memoria();
    private final Clock reloj;

    public ControlIntentosLogin() {
        this(Clock.systemUTC());
    }

    ControlIntentosLogin(Clock reloj) {
        this.reloj = reloj;
    }

    /**
     * Pide permiso para verificar una clave. El intento queda en curso hasta conocer su resultado: así
     * un envío masivo en paralelo no pasa antes de que se cuenten los primeros fallos.
     */
    public synchronized Intento iniciar(String ipCliente, String nombre) {
        long ahora = reloj.millis();
        String ip = red(ipCliente);
        String usuario = clave(nombre);
        Contador par = vigente(pares, ip + "|" + usuario, ahora, OLVIDO_PAR);
        Contador porUsuario = vigente(usuarios, usuario, ahora, VENTANA);
        Contador porIp = vigente(ips, ip, ahora, VENTANA);

        long espera = par.bloqueado - ahora;
        if (porUsuario.fallos >= MAX_USUARIO) {
            espera = Math.max(espera, porUsuario.hasta - ahora);
        }
        if (porIp.fallos >= MAX_IP) {
            espera = Math.max(espera, porIp.hasta - ahora);
        }
        if (espera > 0) {
            return new Intento(ip, usuario, (espera + 999) / 1000);
        }
        if (par.fallos + par.enCurso >= MAX_PAR || porUsuario.fallos + porUsuario.enCurso >= MAX_USUARIO
                || porIp.fallos + porIp.enCurso >= MAX_IP) {
            return new Intento(ip, usuario, ESPERA_EN_CURSO_SEGUNDOS);
        }
        par.enCurso++;
        porUsuario.enCurso++;
        porIp.enCurso++;
        return new Intento(ip, usuario, 0);
    }

    /** Clave correcta: se olvidan los fallos de ese usuario desde esa IP. */
    public synchronized void exito(Intento intento) {
        if (!cerrar(intento)) {
            return;
        }
        pares.remove(intento.ip + "|" + intento.usuario);
        Contador ip = ips.get(intento.ip);
        if (ip != null) {
            ip.ultimoExito = reloj.millis();
        }
    }

    /** Error técnico (base de datos, realm): no es un fallo del usuario. */
    public synchronized void anular(Intento intento) {
        cerrar(intento);
    }

    public synchronized Resultado fallo(Intento intento) {
        if (!cerrar(intento)) {
            return Resultado.CONTADO;
        }
        long ahora = reloj.millis();
        Resultado resultado = Resultado.CONTADO;
        Contador par = vigente(pares, intento.ip + "|" + intento.usuario, ahora, OLVIDO_PAR);
        par.hasta = ahora + OLVIDO_PAR;
        if (++par.fallos >= MAX_PAR) {
            par.bloqueado = ahora + ESPERAS[Math.min(par.nivel, ESPERAS.length - 1)];
            par.nivel++;
            par.fallos = 0;
            resultado = Resultado.ESPERA_INICIADA;
        }
        if (++vigente(usuarios, intento.usuario, ahora, VENTANA).fallos == MAX_USUARIO) {
            resultado = Resultado.ESPERA_INICIADA;
        }
        Resultado porIp = sumarFalloIp(intento.ip, intento.usuario, ahora);
        return porIp == Resultado.CONTADO ? resultado : porIp;
    }

    /** Usuario con formato imposible: cuenta solo para la IP. */
    public synchronized Resultado formatoInvalido(String ipCliente) {
        return sumarFalloIp(red(ipCliente), null, reloj.millis());
    }

    /** Solicitudes de recuperación de clave: por usuario y por IP, en ventanas de 15 minutos. */
    public synchronized boolean permitirRecuperacion(String ipCliente, String nombre) {
        long ahora = reloj.millis();
        Contador ip = vigente(recuperaciones, "IP:" + red(ipCliente), ahora, VENTANA);
        if (++ip.fallos > MAX_RECUPERACION_IP) {
            return false;
        }
        return ++vigente(recuperaciones, "USR:" + clave(nombre), ahora, VENTANA).fallos <= MAX_RECUPERACION_USUARIO;
    }

    /**
     * ABUSO_IP es lo único que lee Fail2ban, porque cierra la IP completa en el servidor. Se informa una vez
     * por ventana y solo si la IP agotó su tope, no registra ningún ingreso correcto reciente y probó
     * muchos usuarios o usuarios con formato imposible. En otro caso la espera de TEC es suficiente.
     */
    private Resultado sumarFalloIp(String ip, String usuario, long ahora) {
        Contador c = vigente(ips, ip, ahora, VENTANA);
        c.fallos++;
        if (c.usuarios == null) {
            c.usuarios = new HashSet<>();
        }
        if (c.usuarios.size() < MIN_USUARIOS_ABUSO) {
            c.usuarios.add(usuario == null ? "#" + c.fallos : usuario);
        }
        if (c.fallos < MAX_IP || c.avisado) {
            return Resultado.CONTADO;
        }
        c.avisado = true;
        boolean conocida = c.ultimoExito > 0 && ahora - c.ultimoExito < IP_CONOCIDA;
        return !conocida && c.usuarios.size() >= MIN_USUARIOS_ABUSO ? Resultado.ABUSO_IP : Resultado.ESPERA_INICIADA;
    }

    private boolean cerrar(Intento intento) {
        if (intento == null || intento.cerrado) {
            return false;
        }
        intento.cerrado = true;
        liberar(pares.get(intento.ip + "|" + intento.usuario));
        liberar(usuarios.get(intento.usuario));
        liberar(ips.get(intento.ip));
        return true;
    }

    private void liberar(Contador c) {
        if (c != null && c.enCurso > 0) {
            c.enCurso--;
        }
    }

    /** Contador de la clave; si su ventana terminó, vuelve a cero conservando lo que sigue en curso. */
    private Contador vigente(Map<String, Contador> mapa, String clave, long ahora, long duracion) {
        Contador c = mapa.computeIfAbsent(clave, k -> new Contador());
        if (c.hasta <= ahora) {
            c.hasta = ahora + duracion;
            c.fallos = 0;
            c.nivel = 0;
            c.avisado = false;
            c.usuarios = null;
        }
        return c;
    }

    private static String clave(String usuario) {
        String valor = FormatoUsuario.normalizar(usuario).toLowerCase(Locale.ROOT);
        return valor.length() > FormatoUsuario.MAXIMO ? valor.substring(0, FormatoUsuario.MAXIMO) : valor;
    }

    /** IPv6 se agrupa por /64: un mismo cliente dispone de toda esa red. */
    static String red(String ip) {
        if (ip == null || !ip.contains(":") || !ip.matches("[0-9A-Fa-f:.]{2,45}")) {
            return ip == null ? "" : ip;
        }
        try {
            InetAddress direccion = InetAddress.getByName(ip);
            byte[] b = direccion.getAddress();
            if (b.length != 16) {
                return direccion.getHostAddress();
            }
            StringBuilder red = new StringBuilder("v6:");
            for (int i = 0; i < 8; i++) {
                red.append(String.format("%02x", b[i]));
            }
            return red.toString();
        } catch (java.net.UnknownHostException e) {
            return ip;
        }
    }
}
