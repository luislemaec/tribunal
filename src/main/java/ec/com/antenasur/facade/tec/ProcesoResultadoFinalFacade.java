package ec.com.antenasur.facade.tec;

import java.util.List;

import jakarta.ejb.Stateless;

import ec.com.antenasur.model.generic.AbstractFacade;
import ec.com.antenasur.model.tec.ProcesoResultadoFinal;

@Stateless
public class ProcesoResultadoFinalFacade extends AbstractFacade<ProcesoResultadoFinal, Integer> {

    public ProcesoResultadoFinalFacade() {
        super(ProcesoResultadoFinal.class, Integer.class);
    }

    /** Copia vigente de los resultados del proceso, o null si no se ha cerrado. */
    public ProcesoResultadoFinal buscarVigente(Integer procesoId) {
        List<ProcesoResultadoFinal> r = getEntityManager().createQuery(
                "SELECT f FROM ProcesoResultadoFinal f WHERE f.procesoId = :procesoId AND f.estado = TRUE",
                ProcesoResultadoFinal.class)
                .setParameter("procesoId", procesoId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }
}
