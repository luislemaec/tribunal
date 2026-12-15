package ec.com.antenasur.service.tec;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Operación que modifica datos del proceso electoral: se rechaza si el proceso activo está cerrado
 * (solo lectura). La aplica {@link ProcesoAbiertoInterceptor}, declarado con {@code @Interceptors}
 * en el servicio. Solo vale en métodos públicos invocados desde fuera del bean (no en llamadas
 * internas del propio servicio).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequiereProcesoAbierto {
}
