package ec.com.antenasur.api;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.Locale;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import ec.com.antenasur.api.ContratosApi.DesafioApi;
import ec.com.antenasur.api.ContratosApi.LugarVotacionApi;
import ec.com.antenasur.api.ContratosApi.RespuestaLugarVotacion;
import ec.com.antenasur.api.ContratosApi.SolicitudLugarVotacion;
import ec.com.antenasur.dto.LugarVotacionPublicoDTO;
import ec.com.antenasur.service.tec.ConsultaLugarVotacionService;
import ec.com.antenasur.service.tec.ConsultaLugarVotacionService.Resultado;
import ec.com.antenasur.service.tec.ConsultaLugarVotacionService.Verificacion;
import ec.com.antenasur.service.tec.DesafioAntiRobot;
import ec.com.antenasur.util.Constantes;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;

/**
 * Consulta pública del lugar de votación desde la App (docs/api-movil.md), sin sesión. Usa el
 * mismo servicio que la página web consultar.jsf: solo cédula exacta, proceso activo, iniciales
 * enmascaradas y sin iglesia; mismo desafío anti-robot (la App lo resuelve), mismos límites por IP
 * y global, y la misma caché. Es pública en {@code FiltroApiMovil.RUTAS_PUBLICAS}.
 *
 * <p>Disponible, igual que la página web consultar.jsf, hasta el fin de la fase SUFRAGIO activa del
 * proceso activo o hasta que el Tribunal cierre el proceso, lo primero (se relee cada 60 s). Después
 * el desafío y la consulta responden 403 {@code CONSULTA_CERRADA}, aunque el celular tenga mal la
 * fecha o sea una App antigua.</p>
 */
@Path("/publico/lugar-votacion")
@RequestScoped
@Produces(ApiMovilAplicacion.JSON)
@Slf4j
public class ConsultaPublicaRecurso {

    @Inject
    private ConsultaLugarVotacionService consulta;

    @Context
    private HttpServletRequest peticion;

    private static final ZoneId ECUADOR = ZoneId.of("America/Guayaquil");
    private static final DateTimeFormatter FORMATO_HASTA = DateTimeFormatter.ofPattern("d 'de' MMMM 'a las' HH'H'mm",
            Locale.forLanguageTag("es-EC"));

    /** Hasta cuándo la App puede consultar; la App deshabilita el botón con este dato. */
    @GET
    @Path("/disponibilidad")
    public Response disponibilidad() {
        OffsetDateTime hasta = hasta(consulta.cierreConsulta());
        CacheControl cache = new CacheControl();
        cache.setMaxAge(60);
        if (disponible(hasta, Instant.now()) && consulta.isSinPublicar()) {
            return Response.ok(new Disponibilidad(false, null,
                    Constantes.getMensaje("consultaLugar.sinPublicar.detalle"))).cacheControl(cache).build();
        }
        return Response.ok(new Disponibilidad(disponible(hasta, Instant.now()),
                hasta == null ? null : hasta.toString(), hasta == null ? null : mensajeCerrada(hasta)))
                .cacheControl(cache).build();
    }

    /** Desafío nuevo; la App lo resuelve antes de consultar. */
    @GET
    @Path("/desafio")
    public Response desafio() {
        Response cerrada = cerrada();
        if (cerrada != null) {
            return cerrada;
        }
        DesafioAntiRobot.Desafio d = consulta.nuevoDesafio();
        return Response.ok(new DesafioApi(d.algoritmo(), d.challenge(), d.salt(), d.firma(), d.maximo())).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response consultar(SolicitudLugarVotacion solicitud) {
        Response cerrada = cerrada();
        if (cerrada != null) {
            return cerrada;
        }
        if (solicitud == null) {
            return AutenticacionRecurso.error(Response.Status.BAD_REQUEST, "SOLICITUD_INVALIDA",
                    Constantes.getMensaje("consultaLugar.mensaje.cedula.requerida"));
        }
        Resultado resultado;
        try {
            resultado = consulta.consultar(solicitud.getCedula(), ip(), new Verificacion(solicitud.getChallenge(),
                    solicitud.getSalt(), solicitud.getFirma(), solicitud.getNumero(), null));
        } catch (RuntimeException e) {
            log.error("Error en la consulta pública de lugar de votación desde la App", e);
            return AutenticacionRecurso.error(Response.Status.INTERNAL_SERVER_ERROR, "ERROR_INTERNO",
                    Constantes.getMensaje("consultaLugar.mensaje.error"));
        }
        if (resultado.estado() == ConsultaLugarVotacionService.Estado.ENCONTRADO && consulta.isPreliminar()) {
            return Response.ok(new RespuestaLugarVotacion("ENCONTRADO",
                    Constantes.getMensaje("consultaLugar.preliminar"), lugar(resultado.lugar()))).build();
        }
        return respuesta(resultado);
    }

    private static Response respuesta(Resultado resultado) {
        Salida salida = traducir(resultado);
        return Response.status(salida.http()).entity(salida.cuerpo()).build();
    }

    /** Código HTTP y cuerpo JSON de la respuesta. */
    public record Salida(int http, Object cuerpo) {
    }

    /** Traducción del resultado del servicio a HTTP; pura, para probarla sin contenedor JAX-RS. */
    public static Salida traducir(Resultado resultado) {
        return switch (resultado.estado()) {
            case ENCONTRADO -> new Salida(200, new RespuestaLugarVotacion("ENCONTRADO", null,
                    lugar(resultado.lugar())));
            case NO_ENCONTRADO -> new Salida(200, new RespuestaLugarVotacion("NO_ENCONTRADO",
                    Constantes.getMensaje("consultaLugar.mensaje.no.encontrado"), null));
            case SIN_PROCESO -> new Salida(200, new RespuestaLugarVotacion("SIN_PROCESO",
                    Constantes.getMensaje("consultaLugar.mensaje.sin.proceso"), null));
            // Mismo código que SIN_PROCESO, que la App ya conoce; el mensaje explica la diferencia.
            case SIN_PUBLICAR -> new Salida(200, new RespuestaLugarVotacion("SIN_PROCESO",
                    Constantes.getMensaje("consultaLugar.sinPublicar.detalle"), null));
            case CEDULA_INVALIDA -> error(400, "CEDULA_INVALIDA", "consultaLugar.mensaje.cedula.invalida");
            case VERIFICACION -> error(400, "VERIFICACION_FALLIDA", "consultaLugar.mensaje.verificacion");
            case LIMITE -> error(429, "DEMASIADAS_CONSULTAS", "consultaLugar.mensaje.limite");
            case CERRADA -> error(403, "CONSULTA_CERRADA", "consultaLugar.cerrada.detalle");
            case OCUPADO -> error(503, "SERVICIO_OCUPADO", "consultaLugar.mensaje.ocupado");
        };
    }

    private static Salida error(int http, String codigo, String clave) {
        return new Salida(http, new ContratosApi.ErrorApi(codigo, Constantes.getMensaje(clave)));
    }

    private static LugarVotacionApi lugar(LugarVotacionPublicoDTO l) {
        String fecha = l.getFechaSufragio() == null ? null
                : new SimpleDateFormat("yyyy-MM-dd").format(l.getFechaSufragio());
        return new LugarVotacionApi(l.getNombreEnmascarado(), l.getProceso(), fecha, l.getRecinto(), l.getMesa(),
                l.getParroquia(), l.getCanton());
    }

    /** 403 CONSULTA_CERRADA si ya pasó la hora límite; null si sigue abierta. */
    private Response cerrada() {
        OffsetDateTime hasta = hasta(consulta.cierreConsulta());
        if (disponible(hasta, Instant.now())) {
            return null;
        }
        return AutenticacionRecurso.error(Response.Status.FORBIDDEN, "CONSULTA_CERRADA", mensajeCerrada(hasta));
    }

    /** Cierre de la consulta en hora de Ecuador; null = sin límite. */
    public static OffsetDateTime hasta(Date finSufragio) {
        return finSufragio == null ? null : finSufragio.toInstant().atZone(ECUADOR).toOffsetDateTime();
    }

    /** Abierta mientras no se llegue a la hora límite (a la hora exacta ya está cerrada). */
    public static boolean disponible(OffsetDateTime hasta, Instant ahora) {
        return hasta == null || ahora.isBefore(hasta.toInstant());
    }

    static String mensajeCerrada(OffsetDateTime hasta) {
        return Constantes.getMensaje("consultaLugar.mensaje.cerrada", FORMATO_HASTA.format(hasta));
    }

    @Value
    public static class Disponibilidad implements Serializable {
        private static final long serialVersionUID = 1L;
        boolean disponible;
        /** Hora límite ISO-8601 con zona; null sin límite. */
        String hasta;
        String mensaje;
    }

    private String ip() {
        return peticion == null ? null : peticion.getRemoteAddr();
    }
}
