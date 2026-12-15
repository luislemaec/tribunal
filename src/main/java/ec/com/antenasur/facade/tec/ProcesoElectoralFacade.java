package ec.com.antenasur.facade.tec;

import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;

import ec.com.antenasur.model.generic.AbstractFacade;
import ec.com.antenasur.model.tec.ProcesoElectoral;

@Stateless
public class ProcesoElectoralFacade extends AbstractFacade<ProcesoElectoral, Integer> {

    public ProcesoElectoralFacade() {
        super(ProcesoElectoral.class, Integer.class);
    }

    /**
     * Devuelve el proceso marcado como activo. Si hay mÃƒ¡s de uno por error
     * de datos, retorna el mÃƒ¡s reciente. Null si no existe ninguno.
     */
    public ProcesoElectoral getActivo() {
        try {
            String hql = "SELECT p FROM ProcesoElectoral p WHERE p.activo = TRUE ORDER BY p.id DESC";
            TypedQuery<ProcesoElectoral> q = super.getEntityManager().createQuery(hql, ProcesoElectoral.class);
            q.setMaxResults(1);
            List<ProcesoElectoral> r = q.getResultList();
            return (r != null && !r.isEmpty()) ? r.get(0) : null;
        } catch (NoResultException e) {
            return null;
        }
    }

    /**
     * Proceso activo bloqueado para escritura (cierre y reapertura): serializa las operaciones del
     * Tribunal sobre el mismo proceso y relee su estado actual. Null si no hay proceso activo.
     */
    public ProcesoElectoral getActivoParaActualizar() {
        ProcesoElectoral activo = getActivo();
        if (activo == null) {
            return null;
        }
        getEntityManager().lock(activo, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        getEntityManager().refresh(activo);
        return activo;
    }
}
