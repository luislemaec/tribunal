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

    /** El proceso ya tiene padrón, listas, candidatos, juntas o escrutinio, o su padrón se publicó. */
    public boolean tieneDatosElectorales(Integer procesoId) {
        for (String condicion : List.of(
                "ProcesoElectoral x WHERE x.estadoPadron <> ec.com.antenasur.enums.EstadoPadron.EN_ELABORACION AND x.id",
                "Padron x WHERE x.estado = TRUE AND x.proceso.id",
                "Lista x WHERE x.estado = TRUE AND x.procesoId",
                "Candidato x WHERE x.estado = TRUE AND x.proceso.id",
                "MiembroJRV x WHERE x.estado = TRUE AND x.proceso.id",
                "EscrutinioCabecera x WHERE x.estado = TRUE AND x.proceso.id")) {
            if (getEntityManager().createQuery("SELECT COUNT(x.id) FROM " + condicion + " = :proceso", Long.class)
                    .setParameter("proceso", procesoId).getSingleResult() > 0) {
                return true;
            }
        }
        return false;
    }

    /** Procesos cerrados por el Tribunal que ya no son el activo, del más reciente al más antiguo. */
    public List<ProcesoElectoral> listarCerradosNoActivos() {
        return getEntityManager().createQuery("SELECT p FROM ProcesoElectoral p WHERE p.cerrado = TRUE"
                + " AND COALESCE(p.activo, FALSE) = FALSE ORDER BY p.id DESC", ProcesoElectoral.class).getResultList();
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
