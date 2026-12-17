package ec.com.antenasur.facade.tec;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import jakarta.ejb.Stateless;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import org.hibernate.Session;
import ec.com.antenasur.dto.FiltroPadronDTO;
import ec.com.antenasur.dto.FilaPadronDTO;
import ec.com.antenasur.dto.MesaPadronDTO;
import ec.com.antenasur.dto.OpcionPadronDTO;
import ec.com.antenasur.enums.EstadoPadron;
import ec.com.antenasur.enums.TipoDocumentoMesa;
import ec.com.antenasur.model.IglesiaPersona;
import ec.com.antenasur.model.generic.AbstractFacade;
import ec.com.antenasur.model.generic.EntidadBase;
import ec.com.antenasur.model.tec.Documentos;
import ec.com.antenasur.model.tec.Padron;
import ec.com.antenasur.model.tec.ProcesoElectoral;

/** Proyecciones paginadas y operaciones en bloque; nunca convierte grafos JPA a DTOs. */
@Stateless
public class GestionPadronFacade extends AbstractFacade<Padron, Integer> {
    public GestionPadronFacade() { super(Padron.class, Integer.class); }

    private static final String GEO = " LEFT JOIN r.ubicacion pa LEFT JOIN pa.geograp ca LEFT JOIN ca.geograp pv";
    private static final String PADRON = " FROM Padron p JOIN p.iglesiaPersona ip JOIN ip.persona pr"
            + " JOIN ip.iglesia i JOIN p.proceso pro JOIN p.mesa m JOIN m.recinto r" + GEO;
    private static final String DISPONIBLES = " FROM IglesiaPersona ip JOIN ip.persona pr JOIN ip.iglesia i";
    private static final String CAMPOS = "p.id, ip.id, pr.id, pr.documento, pr.nombres, pr.apellidos, i.nombre, i.id,"
            + " pro.nombre, pv.name, ca.name, pa.name, r.nombre, r.id, m.nombre, m.id, p.estado";

    private static class Consulta {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        Map<String, Object> parametros = new LinkedHashMap<>();
        void filtro(String expresion, String nombre, Object valor) {
            if (valor != null) { where.append(" AND ").append(expresion).append(" = :").append(nombre); parametros.put(nombre, valor); }
        }
        <T> TypedQuery<T> aplicar(TypedQuery<T> q) { parametros.forEach(q::setParameter); return q; }
    }

    private Consulta geografia(FiltroPadronDTO f) {
        Consulta c = new Consulta();
        c.filtro("pv.id", "provincia", f.getProvinciaId());
        c.filtro("ca.id", "canton", f.getCantonId());
        c.filtro("pa.id", "parroquia", f.getParroquiaId());
        c.filtro("r.id", "recinto", f.getRecintoId());
        return c;
    }

    private Consulta filas(FiltroPadronDTO f, boolean disponibles) {
        Consulta c = disponibles ? new Consulta() : geografia(f);
        c.filtro("i.id", "iglesia", f.getIglesiaId());
        if (disponibles) {
            c.where.append(" AND ip.estado = TRUE AND pr.estado = TRUE AND i.estado = TRUE"
                    + " AND ip.habilitadoPadron = TRUE"
                    + " AND NOT EXISTS (SELECT p2.id FROM Padron p2 WHERE p2.iglesiaPersona.persona.id = pr.id"
                    + " AND p2.proceso.id = :proceso AND p2.estado = TRUE)");
            c.parametros.put("proceso", f.getProcesoId());
        } else {
            c.where.append(" AND p.estado = TRUE");
            c.filtro("pro.id", "proceso", f.getProcesoId());
            c.filtro("m.id", "mesa", f.getMesaId());
            if (f.getIglesiaNombre() != null && !f.getIglesiaNombre().isBlank()) {
                c.where.append(" AND LOWER(i.nombre) LIKE :nombreIglesia ESCAPE '!'");
                c.parametros.put("nombreIglesia", "%" + f.getIglesiaNombre().trim().toLowerCase(java.util.Locale.ROOT)
                        .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
            }
        }
        if (f.getBusqueda() != null && !f.getBusqueda().isBlank()) {
            c.where.append(" AND (LOWER(COALESCE(pr.documento,'')) LIKE :texto ESCAPE '!'"
                    + " OR LOWER(CONCAT(CONCAT(COALESCE(pr.nombres,''),' '),COALESCE(pr.apellidos,''))) LIKE :texto ESCAPE '!')");
            c.parametros.put("texto", "%" + f.getBusqueda().trim().toLowerCase(java.util.Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        return c;
    }

    public List<FilaPadronDTO> listar(FiltroPadronDTO f, boolean disponibles, int primero, int cantidad,
            String orden, boolean descendente, Integer despuesId) {
        Consulta c = filas(f, disponibles);
        if (despuesId != null) { c.where.append(" AND p.id > :ultimo"); c.parametros.put("ultimo", despuesId); }
        String campos = disponibles ? "ip.id, ip.id, pr.id, pr.documento, pr.nombres, pr.apellidos, i.nombre, i.id,"
                + " null, null, null, null, null, null, null, null, TRUE" : CAMPOS;
        String campoOrden = switch (orden == null ? "" : orden) {
            case "documento" -> "pr.documento";
            case "nombres" -> "pr.nombres";
            case "iglesia" -> "i.nombre";
            default -> disponibles ? "ip.id" : "p.id";
        };
        String id = disponibles ? "ip.id" : "p.id";
        return c.aplicar(getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.FilaPadronDTO("
                + campos + ")" + (disponibles ? DISPONIBLES : PADRON) + c.where
                + " ORDER BY " + campoOrden + (descendente ? " DESC" : " ASC") + ", " + id, FilaPadronDTO.class))
                .setFirstResult(primero).setMaxResults(cantidad).getResultList();
    }

    public long contar(FiltroPadronDTO f, boolean disponibles) {
        Consulta c = filas(f, disponibles);
        return c.aplicar(getEntityManager().createQuery("SELECT COUNT(" + (disponibles ? "ip.id)" : "p.id)")
                + (disponibles ? DISPONIBLES : PADRON) + c.where, Long.class)).getSingleResult();
    }

    private Consulta mesas(FiltroPadronDTO f, Boolean conPadron) {
        Consulta c = geografia(f);
        c.where.append(" AND m.estado = TRUE AND r.estado = TRUE");
        c.filtro("m.procesoId", "proceso", f.getProcesoId());
        c.filtro("m.id", "mesa", f.getMesaId());
        if (conPadron != null) {
            c.where.append(conPadron ? " AND EXISTS" : " AND NOT EXISTS").append(
                    " (SELECT p.id FROM Padron p WHERE p.mesa.id = m.id AND p.proceso.id = :proceso AND p.estado = TRUE)");
            c.parametros.put("proceso", f.getProcesoId());
        }
        return c;
    }

    public long contarMesas(FiltroPadronDTO f, Boolean conPadron) {
        Consulta c = mesas(f, conPadron);
        return c.aplicar(getEntityManager().createQuery("SELECT COUNT(m.id) FROM Mesa m JOIN m.recinto r"
                + GEO + c.where, Long.class)).getSingleResult();
    }

    public List<MesaPadronDTO> listarMesas(FiltroPadronDTO f, int primero, int cantidad) {
        return listarMesas(f, primero, cantidad, null, false);
    }

    public List<MesaPadronDTO> listarMesas(FiltroPadronDTO f, int primero, int cantidad, String campo, boolean descendente) {
        Consulta c = mesas(f, f.getConPadron());
        c.parametros.put("proceso", f.getProcesoId());
        String orden = switch (campo == null ? "" : campo) {
            case "nombre" -> "m.nombre";
            case "canton" -> "ca.name";
            case "total" -> "COUNT(p.id)";
            case "totalIglesias" -> "COUNT(DISTINCT ip.iglesia.id)";
            case "estado" -> "CASE WHEN COUNT(p.id) > 0 THEN 1 ELSE 0 END";
            default -> "r.nombre";
        };
        return c.aplicar(getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.MesaPadronDTO("
                + "m.id, m.nombre, r.id, r.nombre, COUNT(p.id), ca.name, pa.name, COUNT(DISTINCT ip.iglesia.id))"
                + " FROM Mesa m JOIN m.recinto r" + GEO
                + " LEFT JOIN Padron p ON p.mesa.id = m.id AND p.proceso.id = :proceso AND p.estado = TRUE"
                + " LEFT JOIN p.iglesiaPersona ip"
                + c.where + " GROUP BY m.id, m.nombre, r.id, r.nombre, ca.name, pa.name ORDER BY "
                + orden + (descendente ? " DESC" : " ASC") + ", m.nombre, m.id", MesaPadronDTO.class))
                .setFirstResult(primero).setMaxResults(cantidad).getResultList();
    }

    public List<OpcionPadronDTO> geografia(Integer padre) {
        String where = padre == null ? "g.geograp IS NOT NULL AND g.geograp.geograp IS NULL" : "g.geograp.id = :padre";
        var q = getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.OpcionPadronDTO(g.id,g.name)"
                + " FROM Geograp g WHERE g.status = TRUE AND " + where + " ORDER BY g.name", OpcionPadronDTO.class);
        if (padre != null) q.setParameter("padre", padre);
        return q.getResultList();
    }

    /** Cantones de la provincia con al menos un recinto activo del proceso (mismo criterio que {@link #recintos}). */
    public List<OpcionPadronDTO> cantonesConRecintos(Integer provincia, Integer proceso) {
        return getEntityManager().createQuery("SELECT DISTINCT new ec.com.antenasur.dto.OpcionPadronDTO(ca.id,ca.name)"
                + " FROM Recinto r JOIN r.ubicacion pa JOIN pa.geograp ca"
                + " WHERE r.estado = TRUE AND r.procesoId = :proceso AND ca.status = TRUE AND ca.geograp.id = :provincia ORDER BY ca.name", OpcionPadronDTO.class)
                .setParameter("provincia", provincia).setParameter("proceso", proceso).getResultList();
    }

    /** Parroquias del cantón con al menos un recinto activo del proceso. */
    public List<OpcionPadronDTO> parroquiasConRecintos(Integer canton, Integer proceso) {
        return getEntityManager().createQuery("SELECT DISTINCT new ec.com.antenasur.dto.OpcionPadronDTO(pa.id,pa.name)"
                + " FROM Recinto r JOIN r.ubicacion pa"
                + " WHERE r.estado = TRUE AND r.procesoId = :proceso AND pa.status = TRUE AND pa.geograp.id = :canton ORDER BY pa.name", OpcionPadronDTO.class)
                .setParameter("canton", canton).setParameter("proceso", proceso).getResultList();
    }

    /** Recintos activos del proceso del filtro; sin proceso no hay ninguno. */
    public List<OpcionPadronDTO> recintos(FiltroPadronDTO f) {
        if (f.getProcesoId() == null) return List.of();
        Consulta c = geografia(f);
        c.filtro("r.procesoId", "proceso", f.getProcesoId());
        return c.aplicar(getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.OpcionPadronDTO(r.id,r.nombre)"
                + " FROM Recinto r" + GEO + c.where + " AND r.estado = TRUE ORDER BY r.nombre", OpcionPadronDTO.class)).getResultList();
    }

    public List<OpcionPadronDTO> opcionesMesas(Integer recinto) {
        return getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.OpcionPadronDTO(m.id,m.nombre)"
                + " FROM Mesa m WHERE m.recinto.id = :recinto AND m.estado = TRUE ORDER BY m.nombre,m.id", OpcionPadronDTO.class)
                .setParameter("recinto", recinto).getResultList();
    }

    public List<OpcionPadronDTO> iglesias(Integer mesa, Integer proceso) {
        return getEntityManager().createQuery("SELECT new ec.com.antenasur.dto.OpcionPadronDTO(i.id,i.nombre) FROM Iglesia i"
                + " WHERE i.estado = TRUE AND i.ubicacion.id = (SELECT m.recinto.ubicacion.id FROM Mesa m WHERE m.id = :mesa)"
                + " AND NOT EXISTS (SELECT p.id FROM Padron p WHERE p.iglesiaPersona.iglesia.id = i.id"
                + " AND p.proceso.id = :proceso AND p.mesa.id <> :mesa AND p.estado = TRUE) ORDER BY i.nombre", OpcionPadronDTO.class)
                .setParameter("mesa", mesa).setParameter("proceso", proceso).getResultList();
    }

    /**
     * Iglesias de la mesa: las asignadas, o las disponibles con miembros habilitados pendientes.
     * Disponibles: por defecto solo las de la parroquia del recinto; con {@code incluirOtrasParroquias}
     * también las de otras parroquias del mismo cantón (la regla que valida
     * GestionPadronService.ubicacionPermitida). Cantón, parroquia y procedencia salen de la misma
     * consulta agregada, sin una consulta por iglesia; las de la parroquia del recinto van primero.
     */
    public List<ec.com.antenasur.dto.IglesiaPadronDTO> resumenIglesias(Integer mesa, Integer proceso, boolean asignadas,
            boolean incluirOtrasParroquias) {
        return resumenIglesias(mesa, proceso, asignadas, incluirOtrasParroquias, false);
    }

    /**
     * Disponibles: la parroquia del recinto siempre; con {@code incluirOtrasParroquias} también las demás
     * parroquias de su cantón; con {@code incluirOtrosCantones} también los demás cantones de su provincia.
     * Las condiciones se unen con OR en una sola consulta agrupada por iglesia: ninguna aparece dos veces.
     * Orden: misma parroquia, mismo cantón, otros cantones; luego cantón e iglesia.
     */
    public List<ec.com.antenasur.dto.IglesiaPadronDTO> resumenIglesias(Integer mesa, Integer proceso, boolean asignadas,
            boolean incluirOtrasParroquias, boolean incluirOtrosCantones) {
        Object[] ubicacion = ubicacionRecinto(mesa);
        if (ubicacion == null || ubicacion[0] == null) {
            return List.of();
        }
        Integer parroquia = (Integer) ubicacion[0];
        Integer canton = (Integer) ubicacion[1];
        Integer provincia = (Integer) ubicacion[2];
        boolean otrasParroquias = !asignadas && incluirOtrasParroquias && canton != null;
        boolean otrosCantones = !asignadas && incluirOtrosCantones && canton != null && provincia != null;
        String alcance = alcanceUbicacion(otrasParroquias, otrosCantones);
        String campos = "SELECT new ec.com.antenasur.dto.IglesiaPadronDTO(i.id, i.nombre, i.comunidad, ca.name, pa.name,"
                + " CASE WHEN pa.id = :parroquia THEN TRUE ELSE FALSE END,"
                + " CASE WHEN ca.id = :canton THEN TRUE ELSE FALSE END, COUNT(";
        String geografia = " LEFT JOIN i.ubicacion pa LEFT JOIN pa.geograp ca";
        String jpql = asignadas
                ? campos + "p.id)) FROM Padron p JOIN p.iglesiaPersona ip JOIN ip.iglesia i" + geografia
                    + " WHERE p.estado = TRUE AND p.mesa.id = :mesa AND p.proceso.id = :proceso"
                : campos + "ip.id)) FROM IglesiaPersona ip JOIN ip.iglesia i" + geografia
                    + " WHERE ip.estado = TRUE AND ip.habilitadoPadron = TRUE AND ip.persona.estado = TRUE AND i.estado = TRUE"
                    + alcance
                    + " AND NOT EXISTS (SELECT p.id FROM Padron p WHERE p.estado = TRUE AND p.proceso.id = :proceso"
                    + " AND p.iglesiaPersona.iglesia.id = i.id AND p.mesa.id <> :mesa)"
                    + " AND NOT EXISTS (SELECT p.id FROM Padron p WHERE p.estado = TRUE AND p.proceso.id = :proceso"
                    + " AND p.iglesiaPersona.persona.id = ip.persona.id AND p.mesa.id = :mesa)";
        var consulta = getEntityManager().createQuery(jpql
                + " GROUP BY i.id, i.nombre, i.comunidad, ca.name, pa.name, pa.id, ca.id"
                + " ORDER BY CASE WHEN pa.id = :parroquia THEN 0 WHEN ca.id = :canton THEN 1 ELSE 2 END, ca.name, i.nombre",
                ec.com.antenasur.dto.IglesiaPadronDTO.class)
                .setParameter("mesa", mesa).setParameter("proceso", proceso).setParameter("parroquia", parroquia)
                // Un id imposible si el recinto no tiene cantón: la marca «mismo cantón» queda en falso sin error.
                .setParameter("canton", canton != null ? canton : -1);
        if (otrosCantones) {
            consulta.setParameter("provincia", provincia);
        }
        return consulta.getResultList();
    }

    /**
     * Condición de ubicación de las iglesias disponibles para las cuatro combinaciones de las dos opciones:
     * siempre la parroquia del recinto, más (OR) las otras parroquias del cantón y/o los otros cantones de la
     * provincia. Con OR sobre una misma fila por iglesia no hay duplicados.
     */
    static String alcanceUbicacion(boolean otrasParroquias, boolean otrosCantones) {
        StringBuilder alcance = new StringBuilder(" AND (pa.id = :parroquia");
        if (otrasParroquias) {
            alcance.append(" OR ca.id = :canton");
        }
        if (otrosCantones) {
            alcance.append(" OR (ca.id <> :canton AND ca.geograp.id = :provincia)");
        }
        return alcance.append(")").toString();
    }

    /** [parroquia, cantón, provincia] del recinto de la mesa; null si la mesa no existe. */
    private Object[] ubicacionRecinto(Integer mesa) {
        List<Object[]> filas = getEntityManager().createQuery("SELECT pa.id, ca.id, pr.id FROM Mesa m JOIN m.recinto r"
                + " JOIN r.ubicacion pa LEFT JOIN pa.geograp ca LEFT JOIN ca.geograp pr WHERE m.id = :mesa", Object[].class)
                .setParameter("mesa", mesa).getResultList();
        return filas.isEmpty() ? null : filas.get(0);
    }

    /**
     * Avance global del padron del proceso con dos consultas agregadas y ningun recorrido
     * por iglesia: la primera cuenta las iglesias habilitables, la segunda resuelve en una
     * sola pasada las iglesias ya empadronadas y el total de personas.
     */
    public ec.com.antenasur.dto.AvancePadronDTO avance(Integer proceso) {
        long totalIglesias = getEntityManager().createQuery("SELECT COUNT(DISTINCT ip.iglesia.id)"
                + " FROM IglesiaPersona ip WHERE ip.estado = TRUE AND ip.habilitadoPadron = TRUE"
                + " AND ip.persona.estado = TRUE AND ip.iglesia.estado = TRUE", Long.class)
                .getSingleResult();
        Object[] empadronado = getEntityManager().createQuery("SELECT COUNT(DISTINCT p.iglesiaPersona.iglesia.id),"
                + " COUNT(p.id) FROM Padron p WHERE p.estado = TRUE AND p.proceso.id = :proceso", Object[].class)
                .setParameter("proceso", proceso).getSingleResult();
        long iglesiasAsignadas = empadronado[0] == null ? 0L : ((Number) empadronado[0]).longValue();
        long personas = empadronado[1] == null ? 0L : ((Number) empadronado[1]).longValue();
        return new ec.com.antenasur.dto.AvancePadronDTO(totalIglesias, iglesiasAsignadas, personas);
    }

    public List<Integer> habilitadosPendientes(Integer iglesia, Integer mesa, Integer proceso) {
        return getEntityManager().createQuery("SELECT ip.id FROM IglesiaPersona ip"
                + " WHERE ip.estado = TRUE AND ip.habilitadoPadron = TRUE AND ip.persona.estado = TRUE"
                + " AND ip.iglesia.id = :iglesia AND ip.iglesia.estado = TRUE"
                + " AND NOT EXISTS (SELECT p.id FROM Padron p WHERE p.estado = TRUE"
                + " AND p.proceso.id = :proceso AND p.mesa.id = :mesa AND p.iglesiaPersona.persona.id = ip.persona.id)"
                + " ORDER BY ip.id", Integer.class)
                .setParameter("iglesia", iglesia).setParameter("mesa", mesa).setParameter("proceso", proceso).getResultList();
    }

    public List<Integer> empadronadosIglesia(Integer iglesia, Integer mesa, Integer proceso) {
        return getEntityManager().createQuery("SELECT p.id FROM Padron p WHERE p.estado = TRUE"
                + " AND p.iglesiaPersona.iglesia.id = :iglesia AND p.mesa.id = :mesa"
                + " AND p.proceso.id = :proceso ORDER BY p.id", Integer.class)
                .setParameter("iglesia", iglesia).setParameter("mesa", mesa).setParameter("proceso", proceso).getResultList();
    }

    public ProcesoElectoral bloquearProceso(Integer id) {
        return getEntityManager().find(ProcesoElectoral.class, id, LockModeType.PESSIMISTIC_WRITE);
    }

    /** Estado del padrón leído de la base (no del contexto): válido tras {@link #bloquearProceso}. */
    public EstadoPadron estadoPadron(Integer proceso) {
        return getEntityManager().createQuery("SELECT p.estadoPadron FROM ProcesoElectoral p WHERE p.id = :proceso",
                EstadoPadron.class).setParameter("proceso", proceso).getSingleResult();
    }

    public long contarEmpadronados(Integer proceso) {
        return getEntityManager().createQuery("SELECT COUNT(p.id) FROM Padron p WHERE p.estado = TRUE"
                + " AND p.proceso.id = :proceso", Long.class).setParameter("proceso", proceso).getSingleResult();
    }

    /** Alguna mesa del proceso ya salió de PENDIENTE. */
    public boolean procesoConEscrutinioIniciado(Integer proceso) {
        return getEntityManager().createQuery("SELECT COUNT(e.id) FROM EscrutinioCabecera e WHERE e.estado = TRUE"
                + " AND e.proceso.id = :proceso AND e.estadoEscrutinio <> :pendiente", Long.class)
                .setParameter("proceso", proceso)
                .setParameter("pendiente", ec.com.antenasur.enums.EstadoEscrutinio.PENDIENTE).getSingleResult() > 0;
    }

    /**
     * Da de baja los documentos de la mesa que se emitieron con un padrón que acaba de cambiar (padrón de
     * mesa, acta parcial y certificados): deben generarse de nuevo. El QR de un acta dada de baja deja de
     * ser válido. Los archivos se conservan.
     */
    public int darDeBajaDocumentosDelPadron(Integer proceso, Integer mesa) {
        List<Documentos> documentos = getEntityManager().createQuery("SELECT d FROM Documentos d"
                + " WHERE d.estado = TRUE AND d.proceso.id = :proceso AND d.mesa.id = :mesa"
                + " AND d.tipoDocumento.nombre IN :tipos", Documentos.class)
                .setParameter("proceso", proceso).setParameter("mesa", mesa)
                .setParameter("tipos", List.of(TipoDocumentoMesa.PADRON_MESA.getNombreTipo(),
                        TipoDocumentoMesa.ACTA_PARCIAL.getNombreTipo(),
                        TipoDocumentoMesa.CERTIFICADOS_VOTACION.getNombreTipo())).getResultList();
        documentos.forEach(d -> d.setEstado(false));
        return documentos.size();
    }

    public List<IglesiaPersona> miembros(List<Integer> ids) {
        return getEntityManager().createQuery("SELECT ip FROM IglesiaPersona ip JOIN FETCH ip.persona JOIN FETCH ip.iglesia i"
                + " LEFT JOIN FETCH i.ubicacion WHERE ip.id IN :ids ORDER BY ip.id", IglesiaPersona.class)
                .setParameter("ids", ids).getResultList();
    }

    public List<Padron> existentes(Integer proceso, List<Integer> personas) {
        var em = getEntityManager();
        Session session = em.unwrap(Session.class);
        session.disableFilter(EntidadBase.FILTER_ACTIVE);
        try {
            return em.createQuery("SELECT p FROM Padron p JOIN FETCH p.iglesiaPersona ip JOIN FETCH ip.persona"
                    + " JOIN FETCH p.mesa WHERE p.proceso.id = :proceso AND ip.persona.id IN :personas", Padron.class)
                    .setParameter("proceso", proceso).setParameter("personas", personas).getResultList();
        } finally { session.enableFilter(EntidadBase.FILTER_ACTIVE); }
    }

    public boolean iglesiaEnOtraMesa(Integer iglesia, Integer mesa, Integer proceso) {
        return getEntityManager().createQuery("SELECT COUNT(p.id) FROM Padron p WHERE p.estado = TRUE"
                + " AND p.proceso.id = :proceso AND p.mesa.id <> :mesa AND p.iglesiaPersona.iglesia.id = :iglesia", Long.class)
                .setParameter("proceso", proceso).setParameter("mesa", mesa).setParameter("iglesia", iglesia).getSingleResult() > 0;
    }

    public List<Padron> seleccion(List<Integer> ids, Integer mesa, Integer proceso) {
        return getEntityManager().createQuery("SELECT p FROM Padron p JOIN FETCH p.iglesiaPersona"
                + " WHERE p.id IN :ids AND p.mesa.id = :mesa AND p.proceso.id = :proceso AND p.estado = TRUE", Padron.class)
                .setParameter("ids", ids).setParameter("mesa", mesa).setParameter("proceso", proceso).getResultList();
    }

    public boolean tieneJrv(List<Integer> miembros, Integer proceso) {
        return getEntityManager().createQuery("SELECT COUNT(j.id) FROM MiembroJRV j WHERE j.estado = TRUE"
                + " AND j.proceso.id = :proceso AND j.iglesiaPersona.id IN :ids", Long.class)
                .setParameter("proceso", proceso).setParameter("ids", miembros).getSingleResult() > 0;
    }

    public boolean escrutinioIniciado(Integer mesa, Integer proceso) {
        return getEntityManager().createQuery("SELECT COUNT(e.id) FROM EscrutinioCabecera e WHERE e.estado = TRUE"
                + " AND e.mesa.id = :mesa AND e.proceso.id = :proceso AND e.estadoEscrutinio <> :pendiente", Long.class)
                .setParameter("mesa", mesa).setParameter("proceso", proceso)
                .setParameter("pendiente", ec.com.antenasur.enums.EstadoEscrutinio.PENDIENTE).getSingleResult() > 0;
    }

    public void guardar(List<Padron> registros) {
        var em = getEntityManager();
        for (Padron p : registros) if (p.getId() == null) em.persist(p);
        em.flush();
    }
}
