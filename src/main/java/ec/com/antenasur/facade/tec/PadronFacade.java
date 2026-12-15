/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ec.com.antenasur.facade.tec;

import ec.com.antenasur.model.Iglesia;
import ec.com.antenasur.dto.CertificadoVotacionDTO;
import ec.com.antenasur.model.tec.Mesa;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;

import ec.com.antenasur.model.tec.Padron;
import ec.com.antenasur.model.generic.AbstractFacade;
import jakarta.persistence.Query;

/**
 *
 * @author Luis Lema <lemaedu@gmail.com>
 */
@Stateless
public class PadronFacade extends AbstractFacade<Padron, Integer> {

    private static final String HQL = " SELECT p FROM Padron p";
    private static final String ACTIVOS = " p.estado = TRUE";
    private static final String ORDENADO = " ORDER BY p.id";

    public List<CertificadoVotacionDTO> listarCertificados(
            Integer mesaId, Integer procesoId) {
        return getEntityManager().createQuery(
                "SELECT new ec.com.antenasur.dto.CertificadoVotacionDTO("
                + "pr.id, pr.nombres, pr.apellidos, pr.documento, i.nombre, i.comunidad,"
                + " parroquia.name, canton.name, provincia.name)"
                + " FROM Padron p JOIN p.iglesiaPersona ip JOIN ip.persona pr JOIN ip.iglesia i"
                + " LEFT JOIN i.ubicacion parroquia LEFT JOIN parroquia.geograp canton"
                + " LEFT JOIN canton.geograp provincia"
                + " WHERE p.mesa.id = :mesa AND p.proceso.id = :proceso AND " + ACTIVOS
                + " AND ip.estado = TRUE AND ip.habilitadoPadron = TRUE AND pr.estado = TRUE AND i.estado = TRUE"
                + " ORDER BY pr.nombres, pr.apellidos, p.id",
                CertificadoVotacionDTO.class)
                .setParameter("mesa", mesaId).setParameter("proceso", procesoId).getResultList();
    }

    public PadronFacade() {
        super(Padron.class, Integer.class);
    }

    /**
     * Sufragantes del padron por mesa en una sola consulta, para el listado de
     * escrutinios. Mismo criterio que {@code contarPadronPorMesaYProceso}, en lote.
     */
    public java.util.Map<Integer, Long> contarSufragantesPorMesas(Integer procesoId, List<Integer> mesas) {
        java.util.Map<Integer, Long> resultado = new java.util.HashMap<>();
        if (procesoId == null || mesas == null || mesas.isEmpty()) return resultado;
        for (Object[] fila : getEntityManager().createQuery(
                "SELECT p.mesa.id, COUNT(p.id) FROM Padron p"
                + " WHERE p.estado = TRUE AND p.proceso.id = :proceso AND p.mesa.id IN :mesas"
                + " GROUP BY p.mesa.id", Object[].class)
                .setParameter("proceso", procesoId).setParameter("mesas", mesas).getResultList()) {
            resultado.put((Integer) fila[0], (Long) fila[1]);
        }
        return resultado;
    }

    public java.util.Map<Integer, Long> contarIglesiasPorMesas(Integer procesoId, List<Integer> mesas) {
        java.util.Map<Integer, Long> resultado = new java.util.HashMap<>();
        if (procesoId == null || mesas == null || mesas.isEmpty()) return resultado;
        for (Object[] fila : getEntityManager().createQuery(
                "SELECT p.mesa.id, COUNT(DISTINCT p.iglesiaPersona.iglesia.id) FROM Padron p"
                + " WHERE p.estado = TRUE AND p.proceso.id = :proceso AND p.mesa.id IN :mesas"
                + " GROUP BY p.mesa.id", Object[].class)
                .setParameter("proceso", procesoId).setParameter("mesas", mesas).getResultList()) {
            resultado.put((Integer) fila[0], (Long) fila[1]);
        }
        return resultado;
    }

    public List<Padron> getAllOrderbyId() {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH m.recinto r"
                    + " LEFT JOIN FETCH m.ubicacion u"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH ip.persona prsn"
                    + " LEFT JOIN FETCH p.periodo prd"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE " + ACTIVOS + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            List<Padron> result = query.getResultList();
            if (result.size() > 0) {
                return result;
            }
        } catch (NoResultException e) {
            return null;
        }
        return null;
    }

    /**
     *
     * @param nombreMesa
     * @return
     */
    public Padron buscaPadronPorMesa(String nombreMesa) {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH m.recinto r"
                    + " LEFT JOIN FETCH m.ubicacion u"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH ip.persona prsn"
                    + " LEFT JOIN FETCH p.periodo prd"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE m.nombre=:nombreMesa AND " + ACTIVOS;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("nombreMesa", nombreMesa);
            Padron result = query.getSingleResult();
            if (result != null) {
                return result;
            }
        } catch (NoResultException e) {
            return null;
        }
        return null;
    }

    /**
     *
     * @param nombreRecinto
     * @return
     */
    public Padron buscaPadronPorRecinto(String nombreRecinto) {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH m.recinto r"
                    + " LEFT JOIN FETCH m.ubicacion u"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH ip.persona prsn"
                    + " LEFT JOIN FETCH p.periodo prd"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE r.nombre=:nombreRecinto AND " + ACTIVOS;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("nombreRecinto", nombreRecinto);
            Padron result = query.getSingleResult();
            if (result != null) {
                return result;
            }
        } catch (NoResultException e) {
            return null;
        }
        return null;
    }

    public List<Padron> getPadronsEnParroquias(List<Integer> listaIdParroquias) {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH m.recinto r"
                    + " LEFT JOIN FETCH m.ubicacion u"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH ip.persona prsn"
                    + " LEFT JOIN FETCH p.periodo prd"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE r.id IN :ids AND " + ACTIVOS + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("ids", listaIdParroquias);
            List<Padron> result = query.getResultList();
            if (result.size() > 0) {
                return result;
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
        return null;
    }

    public Padron buscaPorPesonaPeriodoIglesia(Integer idIglesiaPersona, Integer idPeriodo) {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH p.periodo prd"
                    + " WHERE ip.id IN :idIglesiaPersona AND prd.id IN : idPeriodo AND " + ACTIVOS + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("idIglesiaPersona", idIglesiaPersona);
            query.setParameter("idPeriodo", idPeriodo);
            List<Padron> result = query.getResultList();
            if (result.size() > 0) {
                return result.get(0);
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    /**
     * Registros del padrón del proceso para una cédula, con persona habilitada (los mismos filtros
     * que las personas disponibles de mjrv.xhtml): mesa, recinto, iglesia y persona cargados.
     */
    public List<Padron> buscarHabilitadoPorCedulaProceso(String cedula, Integer procesoId) {
        if (cedula == null || cedula.isBlank() || procesoId == null) {
            return java.util.Collections.emptyList();
        }
        String sql = HQL
                + " JOIN FETCH p.mesa m"
                + " LEFT JOIN FETCH m.recinto r"
                + " JOIN FETCH p.iglesiaPersona ip"
                + " LEFT JOIN FETCH ip.iglesia i"
                + " JOIN FETCH ip.persona prsn"
                + " JOIN FETCH p.proceso pro"
                + " WHERE prsn.documento = :cedula AND pro.id = :procesoId AND " + ACTIVOS
                + " AND ip.estado = TRUE AND ip.habilitadoPadron = TRUE AND prsn.estado = TRUE"
                + ORDENADO;
        return super.getEntityManager().createQuery(sql, Padron.class)
                .setParameter("cedula", cedula)
                .setParameter("procesoId", procesoId)
                .setMaxResults(2)
                .getResultList();
    }

    public Padron buscaPorPersonaProcesoIglesia(Integer idIglesiaPersona, Integer idProceso) {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE ip.id = :idIglesiaPersona AND pro.id = :idProceso AND " + ACTIVOS + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("idIglesiaPersona", idIglesiaPersona);
            query.setParameter("idProceso", idProceso);
            List<Padron> result = query.getResultList();
            if (result.size() > 0) {
                return result.get(0);
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    public List<Integer> obtieneIglesiasEnPadronCompletasPorUbicacion(List<Integer> idParroquias) {
        if (idParroquias == null || idParroquias.isEmpty()) {
            return null;
        }
        try {
            Query query = super.getEntityManager().createNativeQuery(
                    "SELECT v1.igl_id FROM tec.vw_total_miembros_por_iglesias v1 "
                    + "LEFT JOIN tec.vw_total_miembos_iglesias_padron v2 on v1.igl_id=v2.igl_id "
                    + "WHERE v1.total = v2.total AND v1.gelo_id IN (:parroquias)");
            query.setParameter("parroquias", idParroquias);
            List<Integer> result = query.getResultList();
            if (result != null && !result.isEmpty()) {
                return result;
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
        return null;
    }

    public List<Integer> obtieneIglesiasEnPadronPorUbicacionYProceso(List<Integer> idParroquias, Integer procesoId) {
        if (idParroquias == null || idParroquias.isEmpty() || procesoId == null) {
            return java.util.Collections.emptyList();
        }
        try {
            String sql = "SELECT DISTINCT i.id FROM Padron p"
                    + " JOIN p.iglesiaPersona ip"
                    + " JOIN ip.iglesia i"
                    + " JOIN i.ubicacion ub"
                    + " JOIN p.proceso pro"
                    + " WHERE ub.id IN :idParroquias"
                    + " AND pro.id = :procesoId"
                    + " AND " + ACTIVOS
                    + " ORDER BY i.id";
            TypedQuery<Integer> query = super.getEntityManager().createQuery(sql, Integer.class);
            query.setParameter("idParroquias", idParroquias);
            query.setParameter("procesoId", procesoId);
            return query.getResultList();
        } catch (Exception e) {
            e.printStackTrace();
            return java.util.Collections.emptyList();
        }
    }

    public boolean existeIglesiaEnPadronProceso(Integer iglesiaId, Integer procesoId) {
        if (iglesiaId == null || procesoId == null) {
            return false;
        }
        try {
            String sql = "SELECT COUNT(p.id) FROM Padron p"
                    + " JOIN p.iglesiaPersona ip"
                    + " JOIN ip.iglesia i"
                    + " JOIN p.proceso pro"
                    + " WHERE i.id = :iglesiaId"
                    + " AND pro.id = :procesoId"
                    + " AND " + ACTIVOS;
            TypedQuery<Long> query = super.getEntityManager().createQuery(sql, Long.class);
            query.setParameter("iglesiaId", iglesiaId);
            query.setParameter("procesoId", procesoId);
            Long total = query.getSingleResult();
            return total != null && total > 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public List<Padron> getPadronPorMesas(List<Mesa> listaMesas) {
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " WHERE m IN :listaMesas AND " + ACTIVOS ;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("listaMesas", listaMesas);
            List<Padron> result = query.getResultList();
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
     * Variante de {@link #getPadronPorMesas(List)} que recibe ids de mesa
     * directamente, evitando el N+1 de resolver cada {@code Mesa} antes de
     * la query principal. Devuelve lista vacÃƒÂ­a (no null) cuando no hay
     * resultados Ã¢â‚¬” mÃƒ¡s predecible para el caller.
     */
    public List<Padron> getPadronPorMesaIds(List<Integer> mesaIds) {
        if (mesaIds == null || mesaIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " WHERE m.id IN :mesaIds AND " + ACTIVOS;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("mesaIds", mesaIds);
            return query.getResultList();
        } catch (Exception e) {
            e.printStackTrace();
            return java.util.Collections.emptyList();
        }
    }

    public List<Padron> getPadronPorMesaIdsYProceso(List<Integer> mesaIds, Integer procesoId) {
        if (mesaIds == null || mesaIds.isEmpty() || procesoId == null) {
            return java.util.Collections.emptyList();
        }
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH ip.persona prsn"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE m.id IN :mesaIds"
                    + " AND pro.id = :procesoId"
                    + " AND " + ACTIVOS
                    + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("mesaIds", mesaIds);
            query.setParameter("procesoId", procesoId);
            return query.getResultList();
        } catch (Exception e) {
            e.printStackTrace();
            return java.util.Collections.emptyList();
        }
    }

    public long contarPadronPorMesaYProceso(Integer mesaId, Integer procesoId) {
        if (mesaId == null || procesoId == null) {
            return 0L;
        }
        try {
            String sql = "SELECT COUNT(p.id) FROM Padron p"
                    + " JOIN p.mesa m"
                    + " JOIN p.proceso pro"
                    + " WHERE m.id = :mesaId"
                    + " AND pro.id = :procesoId"
                    + " AND " + ACTIVOS;
            TypedQuery<Long> query = super.getEntityManager().createQuery(sql, Long.class);
            query.setParameter("mesaId", mesaId);
            query.setParameter("procesoId", procesoId);
            Long total = query.getSingleResult();
            return total != null ? total : 0L;
        } catch (Exception e) {
            e.printStackTrace();
            return 0L;
        }
    }

    /**
     * Electores del padrón del proceso agrupados por cantón, en una sola
     * consulta agregada. El total general es la suma de sus valores, de modo que
     * el panel gerencial no necesita un COUNT aparte.
     *
     * @return mapa cantón → electores, ordenado de mayor a menor.
     */
    public java.util.LinkedHashMap<String, Long> contarElectoresPorCanton(Integer procesoId) {
        java.util.LinkedHashMap<String, Long> resultado = new java.util.LinkedHashMap<>();
        if (procesoId == null) {
            return resultado;
        }
        try {
            String sql = "SELECT canton.name, COUNT(p.id) FROM Padron p"
                    + " JOIN p.mesa m JOIN m.recinto r"
                    + " JOIN r.ubicacion parroquia JOIN parroquia.geograp canton"
                    + " JOIN p.proceso pro"
                    + " WHERE pro.id = :procesoId AND " + ACTIVOS
                    + " GROUP BY canton.name ORDER BY COUNT(p.id) DESC";
            List<Object[]> filas = super.getEntityManager().createQuery(sql, Object[].class)
                    .setParameter("procesoId", procesoId).getResultList();
            for (Object[] fila : filas) {
                resultado.put(fila[0] == null ? "" : fila[0].toString(), ((Number) fila[1]).longValue());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return resultado;
    }

    public long contarMesasPorProceso(Integer procesoId) {
        if (procesoId == null) {
            return 0L;
        }
        try {
            String sql = "SELECT COUNT(DISTINCT m.id) FROM Padron p"
                    + " JOIN p.mesa m"
                    + " JOIN p.proceso pro"
                    + " WHERE pro.id = :procesoId"
                    + " AND " + ACTIVOS;
            TypedQuery<Long> query = super.getEntityManager().createQuery(sql, Long.class);
            query.setParameter("procesoId", procesoId);
            Long total = query.getSingleResult();
            return total != null ? total : 0L;
        } catch (Exception e) {
            e.printStackTrace();
            return 0L;
        }
    }

    public List<Padron> getPadronesPorIglesiaMesaProceso(Integer iglesiaId, Integer mesaId, Integer procesoId) {
        if (iglesiaId == null || mesaId == null || procesoId == null) {
            return java.util.Collections.emptyList();
        }
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE i.id = :iglesiaId"
                    + " AND m.id = :mesaId"
                    + " AND pro.id = :procesoId"
                    + " AND " + ACTIVOS
                    + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("iglesiaId", iglesiaId);
            query.setParameter("mesaId", mesaId);
            query.setParameter("procesoId", procesoId);
            return query.getResultList();
        } catch (Exception e) {
            e.printStackTrace();
            return java.util.Collections.emptyList();
        }
    }

    public List<Padron> getPadronesPorIglesiaYProceso(Integer iglesiaId, Integer procesoId) {
        if (iglesiaId == null || procesoId == null) {
            return java.util.Collections.emptyList();
        }
        try {
            String sql = HQL
                    + " LEFT JOIN FETCH p.mesa m"
                    + " LEFT JOIN FETCH m.recinto r"
                    + " LEFT JOIN FETCH r.ubicacion ru"
                    + " LEFT JOIN FETCH m.ubicacion mu"
                    + " LEFT JOIN FETCH p.iglesiaPersona ip"
                    + " LEFT JOIN FETCH ip.iglesia i"
                    + " LEFT JOIN FETCH p.proceso pro"
                    + " WHERE i.id = :iglesiaId"
                    + " AND pro.id = :procesoId"
                    + " AND " + ACTIVOS
                    + ORDENADO;
            TypedQuery<Padron> query = super.getEntityManager().createQuery(sql, Padron.class);
            query.setParameter("iglesiaId", iglesiaId);
            query.setParameter("procesoId", procesoId);
            return query.getResultList();
        } catch (Exception e) {
            e.printStackTrace();
            return java.util.Collections.emptyList();
        }
    }

}
