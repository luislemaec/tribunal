/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ec.com.antenasur.facade.tec;

import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.persistence.TypedQuery;

import ec.com.antenasur.model.tec.Tribunal;
import ec.com.antenasur.model.generic.AbstractFacade;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import org.hibernate.Filter;
import org.hibernate.Session;

/**
 *
 * @author Luis Lema <lemaedu@gmail.com>
 */
@Stateless
public class TribunalFacade extends AbstractFacade<Tribunal, Integer> {

    static final String HQL = " SELECT t FROM Tribunal t";
    static final String ACTIVOS = "  t.estado =TRUE";
    static final String ORDENADO = "  ORDER BY t.id";

    public TribunalFacade() {
        super(Tribunal.class, Integer.class);
    }

    public List<Tribunal> getRegistrosActivos() {
        return getRegistrosActivosPorProceso(null);
    }

    /** Autoridades vigentes del proceso; lista vacía (nunca null) si aún no tiene, como en uno nuevo. */
    public List<Tribunal> getRegistrosActivosPorProceso(ProcesoElectoral proceso) {
        String sql = HQL + " INNER JOIN FETCH t.cargo c"
                + " INNER JOIN FETCH t.iglesiaPersona ip"
                + " LEFT JOIN FETCH ip.persona p"
                + " LEFT JOIN FETCH ip.iglesia i"
                + " WHERE " + ACTIVOS;
        if (proceso != null) {
            sql += " AND t.proceso = :proceso";
        }
        sql += " ORDER BY c.orden, t.id";
        TypedQuery<Tribunal> query = super.getEntityManager().createQuery(sql, Tribunal.class);
        if (proceso != null) {
            query.setParameter("proceso", proceso);
        }
        return query.getResultList();
    }

    /** Busca el registro lógico de un cargo, incluso si fue dado de baja. */
    public Tribunal buscarPorProcesoCargoIncluyendoInactivos(Integer procesoId, Integer cargoId) {
        if (procesoId == null || cargoId == null) {
            return null;
        }
        Session session = super.getEntityManager().unwrap(Session.class);
        Filter filtroActivo = session.getEnabledFilter("filterActive");
        if (filtroActivo != null) {
            session.disableFilter("filterActive");
        }
        try {
            TypedQuery<Tribunal> query = session.createQuery(
                    HQL + " WHERE t.proceso.id = :procesoId AND t.cargo.id = :cargoId", Tribunal.class);
            query.setParameter("procesoId", procesoId);
            query.setParameter("cargoId", cargoId);
            query.setMaxResults(1);
            List<Tribunal> resultado = query.getResultList();
            return resultado.isEmpty() ? null : resultado.get(0);
        } finally {
            if (filtroActivo != null) {
                session.enableFilter("filterActive");
            }
        }
    }

    /** Indica si la persona conserva otra designacion activa en el Tribunal. */
    public boolean existeAutoridadActivaPorPersona(Integer personaId, boolean soloProcesoActivo) {
        if (personaId == null) {
            return false;
        }
        TypedQuery<Long> query = super.getEntityManager().createQuery(
                "SELECT COUNT(t.id) FROM Tribunal t WHERE t.estado = TRUE "
                + "AND t.iglesiaPersona.persona.id = :personaId"
                + (soloProcesoActivo ? " AND t.proceso.activo = TRUE" : ""), Long.class);
        query.setParameter("personaId", personaId);
        return query.getSingleResult() > 0;
    }

    /** Autoridades de otros procesos que no tienen ningún cargo en el indicado. */
    public List<ec.com.antenasur.model.Persona> personasQueNoContinuan(Integer procesoId) {
        return super.getEntityManager().createQuery(
                "SELECT DISTINCT p FROM Tribunal t JOIN t.iglesiaPersona ip JOIN ip.persona p"
                + " WHERE t.estado = TRUE AND t.proceso.id <> :procesoId AND p.id NOT IN ("
                + "SELECT p2.id FROM Tribunal t2 JOIN t2.iglesiaPersona ip2 JOIN ip2.persona p2"
                + " WHERE t2.estado = TRUE AND t2.proceso.id = :procesoId)",
                ec.com.antenasur.model.Persona.class)
                .setParameter("procesoId", procesoId).getResultList();
    }

}
