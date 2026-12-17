package ec.com.antenasur.service.tec;

import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.InvocationContext;

/**
 * Solo lectura con el proceso cerrado: rechaza los métodos marcados con
 * {@link RequiereProcesoAbierto} si el proceso activo está cerrado. El resto pasa sin consultar.
 */
public class ProcesoAbiertoInterceptor {

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @AroundInvoke
    public Object verificar(InvocationContext invocation) throws Exception {
        // Cerrado: solo lectura. En preparación: solo lo que es parte de la configuración.
        RequiereProcesoAbierto regla = invocation.getMethod().getAnnotation(RequiereProcesoAbierto.class);
        if (regla != null) {
            procesoElectoralService.exigirAbierto();
            if (!regla.enPreparacion()) {
                procesoElectoralService.exigirConvocado();
            }
        }
        return invocation.proceed();
    }
}
