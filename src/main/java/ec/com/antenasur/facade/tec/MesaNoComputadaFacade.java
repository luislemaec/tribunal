package ec.com.antenasur.facade.tec;

import java.util.List;

import jakarta.ejb.Stateless;

import ec.com.antenasur.model.generic.AbstractFacade;
import ec.com.antenasur.model.tec.MesaNoComputada;

@Stateless
public class MesaNoComputadaFacade extends AbstractFacade<MesaNoComputada, Integer> {

    public MesaNoComputadaFacade() {
        super(MesaNoComputada.class, Integer.class);
    }

    /** Justificaciones vigentes del proceso. */
    public List<MesaNoComputada> listarVigentes(Integer procesoId) {
        return getEntityManager().createQuery(
                "SELECT n FROM MesaNoComputada n WHERE n.procesoId = :procesoId AND n.estado = TRUE ORDER BY n.mesaId",
                MesaNoComputada.class)
                .setParameter("procesoId", procesoId)
                .getResultList();
    }

    /** Justificación vigente de la mesa en el proceso, o null. */
    public MesaNoComputada buscarVigente(Integer procesoId, Integer mesaId) {
        List<MesaNoComputada> r = getEntityManager().createQuery(
                "SELECT n FROM MesaNoComputada n WHERE n.procesoId = :procesoId AND n.mesaId = :mesaId AND n.estado = TRUE",
                MesaNoComputada.class)
                .setParameter("procesoId", procesoId)
                .setParameter("mesaId", mesaId)
                .setMaxResults(1)
                .getResultList();
        return r.isEmpty() ? null : r.get(0);
    }
}
