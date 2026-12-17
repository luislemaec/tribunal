package ec.com.antenasur.service.tec;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import ec.com.antenasur.dto.FiltroPadronDTO;
import ec.com.antenasur.enums.OperacionCronograma;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.Iglesia;
import ec.com.antenasur.model.tec.Recinto;
import ec.com.antenasur.dto.FilaPadronDTO;
import ec.com.antenasur.dto.MesaPadronDTO;
import ec.com.antenasur.dto.OpcionPadronDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.GestionPadronFacade;
import ec.com.antenasur.facade.tec.MesaFacade;
import ec.com.antenasur.itext.ReporteXLSX;
import ec.com.antenasur.model.IglesiaPersona;
import ec.com.antenasur.model.tec.Mesa;
import ec.com.antenasur.model.tec.Padron;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.util.Constantes;

/**
 * Operaciones atomicas de gestion; consultas y reportes no dependen del estado de JSF.
 *
 * <p>Roles: los mismos que acceden a Padron por menu (el filtro de paginas decide quien entra);
 * aqui se exige ademas una identidad autenticada en el EJB. Las escrituras respetan el
 * cronograma con la misma politica que Personas (EDICION_PADRON, con la excepcion de
 * Administrador y Tribunal de CronogramaService). Con el padron Definitivo no escribe nadie
 * (EstadoPadronService); al cambiarlo se dan de baja los documentos emitidos de la mesa.</p>
 */
@Stateless
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin", "SITEC-Presidente-mesa" })
@jakarta.interceptor.Interceptors(ProcesoAbiertoInterceptor.class)
public class GestionPadronService {
    @Inject private GestionPadronFacade facade;
    @Inject private ProcesoService procesoService;
    @Inject private MesaFacade mesaFacade;
    @Inject private CronogramaService cronogramaService;

    /**
     * @param incluirOtrasParroquias solo amplia el listado de disponibles a las parroquias
     *        permitidas por {@link #ubicacionPermitida}; la autorizacion la decide esa regla.
     */
    public List<ec.com.antenasur.dto.IglesiaPadronDTO> resumenIglesias(Integer mesa, Integer proceso, boolean asignadas,
            boolean incluirOtrasParroquias) {
        return resumenIglesias(mesa, proceso, asignadas, incluirOtrasParroquias, false);
    }

    /**
     * @param incluirOtrasParroquias amplía las disponibles a las otras parroquias del cantón del recinto.
     * @param incluirOtrosCantones   amplía las disponibles a los otros cantones de la provincia del recinto.
     *        Ambas son independientes y combinables; una iglesia aparece una sola vez.
     */
    public List<ec.com.antenasur.dto.IglesiaPadronDTO> resumenIglesias(Integer mesa, Integer proceso, boolean asignadas,
            boolean incluirOtrasParroquias, boolean incluirOtrosCantones) {
        return mesa == null || proceso == null ? List.of()
                : facade.resumenIglesias(mesa, proceso, asignadas, incluirOtrasParroquias, incluirOtrosCantones);
    }

    /** Las escrituras del padron estan permitidas para el usuario actual segun el cronograma y el estado del padron. */
    public boolean permiteEdicion(Integer proceso) {
        return proceso != null && !cronogramaService.enPreparacion()
                && cronogramaService.permite(OperacionCronograma.EDICION_PADRON)
                && !facade.estadoPadron(proceso).isDefinitivo();
    }

    /**
     * Regla de ubicacion de la asignacion: la iglesia esta en la parroquia del recinto o en
     * otra parroquia del mismo canton. Evita crear un recinto y una mesa solo para una iglesia
     * pequena, sin abrir la asignacion a cualquier parroquia de la provincia.
     */
    static boolean ubicacionPermitida(Iglesia iglesia, Recinto recinto) {
        return ubicacionPermitida(iglesia, recinto, false);
    }

    /**
     * Con {@code permitirOtrosCantones} (opción «Mostrar iglesias de otros cantones», confirmada por el
     * usuario) se admite además una iglesia de otro cantón de la <em>misma provincia</em> del recinto.
     * Nunca de otra provincia.
     */
    static boolean ubicacionPermitida(Iglesia iglesia, Recinto recinto, boolean permitirOtrosCantones) {
        Geograp parroquiaIglesia = iglesia == null ? null : iglesia.getUbicacion();
        Geograp parroquiaRecinto = recinto == null ? null : recinto.getUbicacion();
        if (parroquiaIglesia == null || parroquiaRecinto == null) {
            return false;
        }
        if (parroquiaIglesia.getId().equals(parroquiaRecinto.getId())) {
            return true;
        }
        Geograp cantonIglesia = parroquiaIglesia.getGeograp();
        Geograp cantonRecinto = parroquiaRecinto.getGeograp();
        if (cantonIglesia == null || cantonRecinto == null) {
            return false;
        }
        if (cantonIglesia.getId().equals(cantonRecinto.getId())) {
            return true;
        }
        Geograp provinciaIglesia = cantonIglesia.getGeograp();
        Geograp provinciaRecinto = cantonRecinto.getGeograp();
        return permitirOtrosCantones && provinciaIglesia != null && provinciaRecinto != null
                && provinciaIglesia.getId().equals(provinciaRecinto.getId());
    }

    /** Avance global del padron del proceso; vacio si todavia no hay proceso activo. */
    public ec.com.antenasur.dto.AvancePadronDTO avance(Integer proceso) {
        return proceso == null ? new ec.com.antenasur.dto.AvancePadronDTO() : facade.avance(proceso);
    }

    public List<OpcionPadronDTO> geografia(Integer padre) { return facade.geografia(padre); }
    public List<OpcionPadronDTO> cantonesConRecintos(Integer provincia, Integer proceso) { return facade.cantonesConRecintos(provincia, proceso); }
    public List<OpcionPadronDTO> parroquiasConRecintos(Integer canton, Integer proceso) { return facade.parroquiasConRecintos(canton, proceso); }
    public List<OpcionPadronDTO> recintos(FiltroPadronDTO f) { return facade.recintos(f); }
    public List<OpcionPadronDTO> mesas(Integer recinto) { return facade.opcionesMesas(recinto); }
    public List<OpcionPadronDTO> iglesias(Integer mesa, Integer proceso) { return facade.iglesias(mesa, proceso); }

    public List<FilaPadronDTO> listar(FiltroPadronDTO f, boolean disponibles, int primero, int cantidad,
            String orden, boolean descendente) {
        if (f.getProcesoId() == null || (disponibles && (f.getIglesiaId() == null || f.getMesaId() == null))) return List.of();
        return facade.listar(f, disponibles, primero, Math.min(cantidad, 100), orden, descendente, null);
    }
    public int contar(FiltroPadronDTO f, boolean disponibles) {
        if (f.getProcesoId() == null || (disponibles && (f.getIglesiaId() == null || f.getMesaId() == null))) return 0;
        return Math.toIntExact(facade.contar(f, disponibles));
    }
    public List<MesaPadronDTO> listarMesas(FiltroPadronDTO f, int primero, int cantidad) {
        return f.getProcesoId() == null ? List.of() : facade.listarMesas(f, primero, Math.min(cantidad, 100));
    }
    public List<MesaPadronDTO> listarMesas(FiltroPadronDTO f, int primero, int cantidad, String campo, boolean descendente) {
        return f.getProcesoId() == null ? new java.util.ArrayList<>()
                : new java.util.ArrayList<>(facade.listarMesas(f, primero, Math.min(cantidad, 100), campo, descendente));
    }
    public int contarMesas(FiltroPadronDTO f) {
        return f.getProcesoId() == null ? 0 : Math.toIntExact(facade.contarMesas(f, f.getConPadron()));
    }
    public long[] resumen(FiltroPadronDTO f) {
        if (f.getProcesoId() == null) return new long[3];
        return new long[]{facade.contar(f, false), facade.contarMesas(f, true), facade.contarMesas(f, false)};
    }

    private ProcesoElectoral validarContexto(Integer procesoId, Integer recintoId, Integer mesaId) {
        if (procesoId == null || recintoId == null || mesaId == null) error("seleccion");
        if (!cronogramaService.permite(OperacionCronograma.EDICION_PADRON)) error("cronograma");
        ProcesoElectoral proceso = facade.bloquearProceso(procesoId);
        if (proceso == null || !Boolean.TRUE.equals(proceso.getEstado()) || !Boolean.TRUE.equals(proceso.getActivo())) error("proceso.inactivo");
        if (facade.estadoPadron(procesoId).isDefinitivo()) error("definitivo");
        Mesa mesa = mesaFacade.buscarDetallePorId(mesaId);
        if (mesa == null || !Boolean.TRUE.equals(mesa.getEstado()) || mesa.getRecinto() == null
                || !Boolean.TRUE.equals(mesa.getRecinto().getEstado()) || !recintoId.equals(mesa.getRecinto().getId())
                || !mesa.esDelProceso(procesoId)) error("seleccion");
        if (facade.escrutinioIniciado(mesaId, procesoId)) error("escrutinio");
        return proceso;
    }

    @RequiereProcesoAbierto
    public int asignarIglesia(Integer proceso, Integer recinto, Integer mesa, Integer iglesia) {
        return asignarIglesia(proceso, recinto, mesa, iglesia, false);
    }

    /**
     * @param permitirOtrosCantones la opción «Mostrar iglesias de otros cantones» está activa: admite una
     *        iglesia de otro cantón de la misma provincia (ubicacionPermitida); la bitácora lo registra.
     */
    @RequiereProcesoAbierto
    public int asignarIglesia(Integer proceso, Integer recinto, Integer mesa, Integer iglesia,
            boolean permitirOtrosCantones) {
        validarContexto(proceso, recinto, mesa);
        if (iglesia == null) error("seleccion");
        if (facade.iglesiaEnOtraMesa(iglesia, mesa, proceso)) error("iglesia.otra.mesa");
        List<Integer> ids = facade.habilitadosPendientes(iglesia, mesa, proceso);
        if (ids.isEmpty()) error("iglesia.sin.pendientes");
        List<Padron> registros = asignarRegistros(proceso, recinto, mesa, iglesia, ids, permitirOtrosCantones);
        registrarBitacora("ASIGNA_IGLESIA_PADRON", registros, registros.size(), notaOtroCanton(registros));
        return registros.size();
    }

    /** «; Cantón de la iglesia: X (otro cantón)» si la iglesia asignada no es del cantón del recinto. */
    private static String notaOtroCanton(List<Padron> registros) {
        if (registros == null || registros.isEmpty()) {
            return "";
        }
        Padron p = registros.get(0);
        Geograp parroquiaIglesia = p.getIglesiaPersona() != null && p.getIglesiaPersona().getIglesia() != null
                ? p.getIglesiaPersona().getIglesia().getUbicacion() : null;
        Geograp parroquiaRecinto = p.getMesa() != null && p.getMesa().getRecinto() != null
                ? p.getMesa().getRecinto().getUbicacion() : null;
        Geograp cantonIglesia = parroquiaIglesia != null ? parroquiaIglesia.getGeograp() : null;
        Geograp cantonRecinto = parroquiaRecinto != null ? parroquiaRecinto.getGeograp() : null;
        if (cantonIglesia == null || cantonRecinto == null || cantonIglesia.getId().equals(cantonRecinto.getId())) {
            return "";
        }
        return "; Cantón de la iglesia: " + texto(cantonIglesia.getName()) + " (otro cantón)";
    }

    @RequiereProcesoAbierto
    public int retirarIglesia(Integer proceso, Integer recinto, Integer mesa, Integer iglesia) {
        validarContexto(proceso, recinto, mesa);
        if (iglesia == null) error("seleccion");
        // Incluye todos los empadronados, aunque posteriormente hayan dejado de estar habilitados.
        List<Integer> ids = facade.empadronadosIglesia(iglesia, mesa, proceso);
        if (ids.isEmpty()) error("iglesia.sin.padron");
        List<Padron> retirados = retirarRegistros(proceso, recinto, mesa, ids);
        registrarBitacora("RETIRA_IGLESIA_PADRON", retirados, retirados.size());
        return retirados.size();
    }

    /** Asigna una selección de miembros a la mesa y deja una entrada de bitácora con el resumen. */
    @RequiereProcesoAbierto
    public List<Padron> asignar(Integer procesoId, Integer recintoId, Integer mesaId, Integer iglesiaId, List<Integer> ids) {
        List<Padron> registros = asignarRegistros(procesoId, recintoId, mesaId, iglesiaId, ids);
        registrarBitacora("ASIGNA_PADRON", registros, registros.size());
        return registros;
    }

    /**
     * Bitácora funcional del padrón (tec.procesos): una entrada por operación con iglesia, recinto,
     * mesa y cantidad de electores, no una por elector. El padrón se guarda fuera de
     * AbstractFacade (en bloque), por eso no se registraba; el detalle por registro sigue en
     * Envers (padron_aud). Solo tras completar la operación; si falla, la transacción se revierte.
     */
    private void registrarBitacora(String accion, List<Padron> registros, int cantidad) {
        registrarBitacora(accion, registros, cantidad, "");
    }

    /** {@code nota}: dato adicional al final del detalle (p. ej. iglesia de otro cantón); nunca desplaza la cantidad. */
    private void registrarBitacora(String accion, List<Padron> registros, int cantidad, String nota) {
        if (registros == null || registros.isEmpty()) {
            return;
        }
        Padron primero = registros.get(0);
        java.util.Set<String> iglesias = new java.util.LinkedHashSet<>();
        for (Padron p : registros) {
            if (p.getIglesiaPersona() != null && p.getIglesiaPersona().getIglesia() != null) {
                iglesias.add(texto(p.getIglesiaPersona().getIglesia().getNombre()));
            }
        }
        String iglesia = iglesias.isEmpty() ? "—" : iglesias.size() == 1 ? iglesias.iterator().next()
                : iglesias.size() + " iglesias";
        String mesa = primero.getMesa() != null ? texto(primero.getMesa().getNombre()) : "—";
        String recinto = primero.getMesa() != null && primero.getMesa().getRecinto() != null
                ? texto(primero.getMesa().getRecinto().getNombre()) : "—";
        String prefijo = accion + " | MÓDULO: PADRÓN; RESULTADO: EXITOSO; DETALLE: Iglesia: ";
        String extra = nota == null ? "" : nota;
        String sufijo = "; Recinto: " + recinto + "; Mesa: " + mesa + "; Electores: " + cantidad + extra;
        int disponible = Math.max(0, LARGO_ACTIVIDAD - prefijo.length() - sufijo.length());
        if (disponible < 10) {
            // Recinto muy largo: se acorta el recinto y nunca la cantidad.
            sufijo = "; Mesa: " + mesa + "; Electores: " + cantidad + extra;
            disponible = Math.max(0, LARGO_ACTIVIDAD - prefijo.length() - sufijo.length());
        }
        Proceso actividad = new Proceso(ipActual());
        actividad.setActividad(prefijo + iglesia.substring(0, Math.min(iglesia.length(), disponible)) + sufijo);
        procesoService.create(actividad);
    }

    private static final int LARGO_ACTIVIDAD = 255;

    private static String texto(String valor) {
        return valor == null ? "" : valor.replaceAll("[\\r\\n\\t]", " ").trim();
    }

    /** IP del cliente si la operación viene de la web; la bitácora la muestra junto al usuario. */
    private static String ipActual() {
        try {
            return jakarta.faces.context.FacesContext.getCurrentInstance() != null
                    ? ec.com.antenasur.util.JsfUtil.getIPAddress() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private List<Padron> asignarRegistros(Integer procesoId, Integer recintoId, Integer mesaId, Integer iglesiaId,
            List<Integer> ids) {
        return asignarRegistros(procesoId, recintoId, mesaId, iglesiaId, ids, false);
    }

    private List<Padron> asignarRegistros(Integer procesoId, Integer recintoId, Integer mesaId, Integer iglesiaId,
            List<Integer> ids, boolean permitirOtrosCantones) {
        ProcesoElectoral proceso = validarContexto(procesoId, recintoId, mesaId);
        validarIds(ids);
        if (iglesiaId == null) error("seleccion");
        Mesa mesa = mesaFacade.buscarDetallePorId(mesaId);
        List<IglesiaPersona> miembros = facade.miembros(ids);
        if (miembros.size() != ids.size()) error("miembro.invalido");
        for (IglesiaPersona ip : miembros) {
            if (!Boolean.TRUE.equals(ip.getEstado()) || !Boolean.TRUE.equals(ip.getHabilitadoPadron())
                    || ip.getPersona() == null || !Boolean.TRUE.equals(ip.getPersona().getEstado())
                    || ip.getIglesia() == null || !Boolean.TRUE.equals(ip.getIglesia().getEstado())
                    || !iglesiaId.equals(ip.getIglesia().getId())
                    || !ubicacionPermitida(ip.getIglesia(), mesa.getRecinto(), permitirOtrosCantones))
                error("miembro.invalido");
        }
        List<Integer> personas = miembros.stream().map(ip -> ip.getPersona().getId()).distinct().toList();
        if (personas.size() != miembros.size()) error("duplicado");
        if (facade.iglesiaEnOtraMesa(iglesiaId, mesaId, procesoId)) error("iglesia.otra.mesa");
        List<Padron> existentes = facade.existentes(procesoId, personas);
        if (existentes.stream().anyMatch(p -> Boolean.TRUE.equals(p.getEstado()))) error("duplicado");
        Map<Integer, Padron> porVinculo = existentes.stream().collect(Collectors.toMap(
                p -> p.getIglesiaPersona().getId(), Function.identity(), (a, b) -> a));
        // Validar todo antes de cambiar entidades: NegocioException no solicita rollback por defecto.
        if (existentes.stream().anyMatch(p -> Boolean.TRUE.equals(p.getSufrago()))) error("sufrago");
        List<Padron> registros = new ArrayList<>();
        for (IglesiaPersona ip : miembros) {
            Padron p = porVinculo.get(ip.getId());
            if (p == null) p = new Padron(mesa, proceso, ip);
            else { p.setMesa(mesa); p.setEstado(true); }
            registros.add(p);
        }
        facade.guardar(registros);
        facade.darDeBajaDocumentosDelPadron(procesoId, mesaId);
        return registros;
    }

    /** Retira una selección de empadronados y deja una entrada de bitácora con el resumen. */
    @RequiereProcesoAbierto
    public int retirar(Integer proceso, Integer recinto, Integer mesa, List<Integer> ids) {
        List<Padron> retirados = retirarRegistros(proceso, recinto, mesa, ids);
        registrarBitacora("RETIRA_PADRON", retirados, retirados.size());
        return retirados.size();
    }

    private List<Padron> retirarRegistros(Integer proceso, Integer recinto, Integer mesa, List<Integer> ids) {
        validarContexto(proceso, recinto, mesa);
        validarIds(ids);
        List<Padron> padrones = facade.seleccion(ids, mesa, proceso);
        if (padrones.size() != ids.size()) error("seleccion.obsoleta");
        if (padrones.stream().anyMatch(p -> Boolean.TRUE.equals(p.getSufrago()))) error("sufrago");
        if (facade.tieneJrv(padrones.stream().map(p -> p.getIglesiaPersona().getId()).toList(), proceso)) error("jrv");
        for (Padron p : padrones) p.setEstado(false);
        facade.guardar(padrones);
        facade.darDeBajaDocumentosDelPadron(proceso, mesa);
        return padrones;
    }

    private void validarIds(List<Integer> ids) {
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(java.util.Objects::isNull)
                || ids.stream().distinct().count() != ids.size()) error("seleccion.personas");
    }

    public byte[] reporte(FiltroPadronDTO filtro) {
        return reporte(filtro, java.util.Map.of());
    }

    /**
     * @param ambito datos que el filtro deja fijos para todo el padron exportado; van a
     *               la cabecera del archivo en lugar de repetirse en cada fila.
     */
    public byte[] reporte(FiltroPadronDTO filtro, java.util.Map<String, String> ambito) {
        return reporteConConteo(filtro, ambito).contenido();
    }

    /** Excel del padron y cantidad de filas que contiene, para la bitacora de la exportacion. */
    public record ResultadoReporte(byte[] contenido, long registros) {
    }

    /**
     * Igual que {@link #reporte(FiltroPadronDTO, java.util.Map)}, pero devuelve tambien la cantidad de
     * filas escritas, contadas mientras se genera el archivo (sin consultas adicionales).
     */
    public ResultadoReporte reporteConConteo(FiltroPadronDTO filtro, java.util.Map<String, String> ambito) {
        if (filtro == null || filtro.getProcesoId() == null) {
            error("proceso.sin.activo");
        }
        ProcesoElectoral activo = facade.bloquearProceso(filtro.getProcesoId());
        if (activo == null || !Boolean.TRUE.equals(activo.getEstado()) || !Boolean.TRUE.equals(activo.getActivo())) {
            error("proceso.sin.activo");
        }
        if (facade.contar(filtro, false) == 0) error("reporte.vacio");
        try {
            long[] escritas = {0};
            byte[] contenido = ReporteXLSX.generarPadronGeneral(consumir -> {
                int ultimo = 0;
                List<FilaPadronDTO> lote;
                do {
                    lote = facade.listar(filtro, false, 0, 500, null, false, ultimo);
                    for (FilaPadronDTO fila : lote) { consumir.accept(fila); ultimo = fila.getId(); escritas[0]++; }
                } while (lote.size() == 500);
            }, ambito);
            return new ResultadoReporte(contenido, escritas[0]);
        } catch (java.io.IOException e) {
            throw new NegocioException(Constantes.getMensaje("gestionPadron.error.reporte"));
        }
    }

    private static void error(String clave) { throw new NegocioException(Constantes.getMensaje("gestionPadron.error." + clave)); }
}
