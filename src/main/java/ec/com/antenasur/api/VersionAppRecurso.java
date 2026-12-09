package ec.com.antenasur.api;

import java.io.Serializable;

import jakarta.enterprise.context.RequestScoped;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Response;

import ec.com.antenasur.util.Constantes;
import lombok.Value;

/**
 * Versión mínima de la App (docs/api-movil.md). Pública en {@code FiltroApiMovil.RUTAS_PUBLICAS}
 * porque la App la consulta antes de iniciar sesión; no expone datos personales ni del proceso,
 * solo el {@code versionCode} mínimo configurado. Si la App instalada es anterior, obliga la
 * actualización de Google Play dentro de la App (Play In-App Updates, modo inmediato); si no,
 * la ofrece en segundo plano cuando Google Play tiene una versión nueva.
 *
 * <p>Se configura con la propiedad del sistema {@code tec.app.android.version-minima}
 * (entero, {@code versionCode}; 0 o sin valor = ninguna obligatoria), por ejemplo desde la CLI
 * de WildFly: {@code /system-property=tec.app.android.version-minima:add(value=3)}. Se lee en
 * cada petición: cambiarla no requiere redesplegar.</p>
 */
@Path("/publico/app/version")
@RequestScoped
@Produces(ApiMovilAplicacion.JSON)
public class VersionAppRecurso {

    static final String PROPIEDAD_VERSION_MINIMA = "tec.app.android.version-minima";

    @GET
    public Response version() {
        CacheControl cache = new CacheControl();
        cache.setMaxAge(300);
        return Response.ok(new VersionApp(versionMinima(System.getProperty(PROPIEDAD_VERSION_MINIMA)),
                Constantes.getMensaje("app.version.actualizar"))).cacheControl(cache).build();
    }

    /** Valor de la propiedad como versionCode; vacío, inválido o negativo = 0 (sin mínimo). */
    static int versionMinima(String valor) {
        if (valor == null || valor.isBlank())
            return 0;
        try {
            return Math.max(0, Integer.parseInt(valor.trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Value
    public static class VersionApp implements Serializable {
        private static final long serialVersionUID = 1L;
        /** versionCode mínimo de Android; la App anterior debe actualizarse. */
        int versionMinimaAndroid;
        String mensaje;
    }
}
