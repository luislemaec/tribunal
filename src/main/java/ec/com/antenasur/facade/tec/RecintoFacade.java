/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ec.com.antenasur.facade.tec;

import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.persistence.TypedQuery;

import ec.com.antenasur.dto.OrigenRecintosDTO;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.tec.Recinto;
import ec.com.antenasur.model.generic.AbstractFacade;
import ec.com.antenasur.model.generic.EntidadAuditable;

/**
 *
 * @author Luis Lema <lemaedu@gmail.com>
 */
@Stateless
public class RecintoFacade extends AbstractFacade<Recinto, Integer> {

    private static final String HQL = " SELECT r FROM Recinto r";    
    private static final String ORDENADO = " ORDER BY r.id";

    public RecintoFacade() {
        super(Recinto.class, Integer.class);
    }


    /** Recintos vigentes del proceso, tengan o no mesas con padrón. */
    public List<Recinto> listarDelProceso(Integer procesoId) {
        if (procesoId == null) {
            return java.util.Collections.emptyList();
        }
        return getEntityManager().createQuery(HQL
                + " LEFT JOIN FETCH r.ubicacion parroquia"
                + " LEFT JOIN FETCH parroquia.geograp canton"
                + " LEFT JOIN FETCH canton.geograp provincia"
                + " WHERE r.procesoId = :procesoId AND r.estado = TRUE" + ORDENADO, Recinto.class)
                .setParameter("procesoId", procesoId).getResultList();
    }

    /** Procesos, salvo el indicado, con recintos que copiar: del más reciente al más antiguo. */
    public List<OrigenRecintosDTO> listarOrigenes(Integer procesoDestinoId) {
        return getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.OrigenRecintosDTO(p.id, p.nombre,"
                + " (SELECT COUNT(r.id) FROM Recinto r WHERE r.procesoId = p.id AND r.estado = TRUE),"
                + " (SELECT COUNT(m.id) FROM Mesa m WHERE m.recinto.procesoId = p.id AND m.estado = TRUE"
                + " AND m.recinto.estado = TRUE)) FROM ProcesoElectoral p"
                + " WHERE p.id <> :destino AND p.estado = TRUE AND EXISTS"
                + " (SELECT r.id FROM Recinto r WHERE r.procesoId = p.id AND r.estado = TRUE)"
                + " ORDER BY p.id DESC", OrigenRecintosDTO.class)
                .setParameter("destino", procesoDestinoId).getResultList();
    }

    /**
     * Guarda la copia de un recinto o de una mesa sin una entrada de bitácora por registro: la copia
     * completa deja una sola (CopiaRecintosService); el detalle sigue en Envers.
     */
    public <T extends EntidadAuditable> T guardarCopia(T nuevo, java.util.Date fechaOriginal) {
        getEntityManager().persist(nuevo);
        // Conserva la fecha del registro original: una copia no es un recinto «Nuevo».
        nuevo.setFechaCrea(fechaOriginal != null ? fechaOriginal : nuevo.getFechaCrea());
        return nuevo;
    }

    /** Recintos vigentes del proceso en esas parroquias. */
    public List<Recinto> getRecintosPorParroquias(List<Geograp> parroquias, Integer procesoId) {
        if (parroquias == null || parroquias.isEmpty() || procesoId == null) {
            return java.util.Collections.emptyList();
        }
        try {
            String sql = HQL + " LEFT JOIN FETCH r.ubicacion ub"
                    + " WHERE ub IN :parroquias AND r.procesoId = :procesoId" + ORDENADO;
            TypedQuery<Recinto> query = super.getEntityManager().createQuery(sql, Recinto.class);
            query.setParameter("parroquias", parroquias);
            query.setParameter("procesoId", procesoId);
            List<Recinto> result = query.getResultList();
            if (result.size() > 0) {
                return result;
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
        return null;
    }

    /**
     * Recintos con al menos una mesa con empadronados en el proceso (Documentos por mesa): una mesa
     * «Sin empadronados» no tiene documentos que generar ni consultar.
     */
    public List<Recinto> listarPorProceso(Integer procesoId) {
        if (procesoId == null) {
            return java.util.Collections.emptyList();
        }
        String hql = "SELECT DISTINCT r FROM Mesa m"
                + " JOIN m.recinto r"
                + " LEFT JOIN FETCH r.ubicacion parroquia"
                + " LEFT JOIN FETCH parroquia.geograp canton"
                + " LEFT JOIN FETCH canton.geograp provincia"
                + " WHERE m.estado = TRUE AND r.estado = TRUE AND ("
                + " EXISTS (SELECT p.id FROM Padron p WHERE p.mesa.id = m.id"
                + " AND p.proceso.id = :procesoId AND p.estado = TRUE))"
                + " ORDER BY r.nombre";
        TypedQuery<Recinto> query = getEntityManager().createQuery(hql, Recinto.class);
        query.setParameter("procesoId", procesoId);
        return query.getResultList();
    }

    /**
     * Revisiones Envers de un recinto ({@code tec.recintos_aud} unida a {@code tec.tec_auditoria})
     * en orden cronológico, en una sola consulta nativa para incluir bajas sin depender del filtro
     * de estado. Columnas: rev, revtype, fecha, nombre, parroquia, estado, usuario, cantón y
     * provincia. Igual que en Iglesias, la fecha y el usuario salen de la revisión (Envers no
     * escribe f_crea/u_crea en la tabla _AUD) y cantón/provincia se derivan de la parroquia.
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> listarRevisionesAuditoria(Integer recintoId) {
        if (recintoId == null) {
            return java.util.Collections.emptyList();
        }
        String sql = "SELECT a.rev, a.revtype, COALESCE(r.audit_date, r.create_date),"
                + " a.rec_nombre, g.gelo_name, a.estado, COALESCE(r.update_user, r.create_user),"
                + " gc.gelo_name, gp.gelo_name"
                + " FROM tec.recintos_aud a"
                + " LEFT JOIN tec.tec_auditoria r ON r.aud_id = a.rev"
                + " LEFT JOIN public.tb_geograp g ON g.gelo_id = a.gelo_id"
                + " LEFT JOIN public.tb_geograp gc ON gc.gelo_id = g.gelo_parent_id"
                + " LEFT JOIN public.tb_geograp gp ON gp.gelo_id = gc.gelo_parent_id"
                + " WHERE a.rec_id = :id ORDER BY a.rev";
        return getEntityManager().createNativeQuery(sql).setParameter("id", recintoId).getResultList();
    }

}
