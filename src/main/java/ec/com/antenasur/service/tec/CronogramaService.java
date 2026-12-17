package ec.com.antenasur.service.tec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.PermitAll;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.CronogramaFaseDTO;
import ec.com.antenasur.enums.EstadoPadron;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.enums.OperacionCronograma;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.service.AbstractService;

/**
 * Lógica del cronograma electoral. Centraliza:
 * <ul>
 *   <li>Cálculo de la fase vigente del proceso activo.</li>
 *   <li>Permisos de edición por fase (gobierna el padrón, listas, etc.).</li>
 *   <li>CRUD de fases para la pantalla de gestión.</li>
 * </ul>
 *
 * <p>Sin proceso activo o sin fase vigente, el sistema cae en
 * <b>solo lectura por defecto</b> — los servicios que dependen de fase
 * deben rechazar escrituras.
 */
@Stateless
// WildFly niega por defecto los métodos sin anotación de un EJB con seguridad
// (default-missing-method-permissions-deny-access): @PermitAll mantiene abiertas las lecturas del cronograma,
// usadas también por páginas públicas y por la App. @DeclareRoles solo habilita isCallerInRole.
@PermitAll
@DeclareRoles({ "SITEC-Administrador", "SITEC-Tribunal", "SITEC-IglesiaAdmin" })
public class CronogramaService extends AbstractService<CronogramaFase, Integer, CronogramaFaseFacade> {

    @Inject
    private CronogramaFaseFacade cronogramaFaseFacade;

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Resource
    private SessionContext sessionContext;

    @Override
    protected CronogramaFaseFacade getFacade() {
        return cronogramaFaseFacade;
    }

    /**
     * Devuelve la fase vigente del proceso electoral activo, o {@code null}
     * si no hay proceso activo o si todas las fases están fuera de rango.
     */
    public CronogramaFaseDTO getFaseVigenteDelProcesoActivo() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo == null || activo.getEstadoProceso() == EstadoProceso.EN_PREPARACION) return null;
        return CronogramaFaseDTO.fromEntity(
                cronogramaFaseFacade.getVigentePorProceso(activo.getId()));
    }

    /**
     * Devuelve TODAS las fases vigentes (rango actual) del proceso electoral
     * activo. Devuelve lista vacía si no hay proceso activo o si ninguna
     * fase está dentro de rango. Helper interno usado por los métodos
     * {@code permiteX()} para chequear capabilities por fase.
     *
     * <p>Se mantiene como helper privado para no exponer entidades JPA fuera
     * del service (los callers son métodos del propio service).
     */
    private List<CronogramaFase> getFasesVigentesInternas() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        // Las fases de un proceso En preparación no habilitan nada hasta convocarlo.
        if (activo == null || activo.getEstadoProceso() == EstadoProceso.EN_PREPARACION) {
            return Collections.emptyList();
        }
        List<CronogramaFase> vigentes = cronogramaFaseFacade.getVigentesPorProceso(activo.getId());
        return vigentes == null ? Collections.<CronogramaFase>emptyList() : vigentes;
    }

    /**
     * Devuelve la fase {@link FaseElectoral#ACTUALIZACION_MIEMBROS} configurada
     * en el proceso electoral activo, sin filtro de fecha (puede no estar
     * vigente). Es la "fase de referencia" del módulo Personas para mostrar
     * fechas y limitar ediciones por orden temporal.
     *
     * @return DTO de la fase, o {@code null} si no hay proceso activo o no
     *         existe esa fase configurada.
     */
    public CronogramaFaseDTO getFaseActualizacionMiembros() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo == null) {
            return null;
        }
        CronogramaFase f = cronogramaFaseFacade.getFasePorTipo(
                activo.getId(), FaseElectoral.ACTUALIZACION_MIEMBROS);
        return CronogramaFaseDTO.fromEntity(f);
    }

    /**
     * Devuelve la fase inmediatamente anterior por {@code orden} a la fase
     * {@link FaseElectoral#ACTUALIZACION_MIEMBROS} dentro del proceso activo.
     * Útil para mostrar el contexto temporal en la pantalla de Personas.
     *
     * @return DTO de la fase anterior, o {@code null} si no hay proceso
     *         activo, no existe ACTUALIZACION_MIEMBROS, o no hay fase previa.
     */
    /**
     * La fase {@link FaseElectoral#ACTUALIZACION_MIEMBROS} del proceso activo ya terminó
     * (hoy es posterior a su fecha de fin). Sin proceso activo o sin esa fase configurada
     * devuelve {@code false}. Lo usan Dashboard y Personas para dejar de mostrar el aviso
     * de miembros pendientes cuando ya no es posible actualizarlos.
     */
    public boolean actualizacionMiembrosFinalizada() {
        CronogramaFaseDTO fase = getFaseActualizacionMiembros();
        return fase != null && Boolean.TRUE.equals(fase.getPasada());
    }

    public CronogramaFaseDTO getFaseAnteriorAActualizacion() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo == null) {
            return null;
        }
        CronogramaFase ref = cronogramaFaseFacade.getFasePorTipo(
                activo.getId(), FaseElectoral.ACTUALIZACION_MIEMBROS);
        if (ref == null || ref.getOrden() == null) {
            return null;
        }
        CronogramaFase anterior = cronogramaFaseFacade.getFaseAnterior(
                activo.getId(), ref.getOrden());
        return CronogramaFaseDTO.fromEntity(anterior);
    }

    /**
     * Devuelve la fase inmediatamente siguiente por {@code orden} a la fase
     * {@link FaseElectoral#ACTUALIZACION_MIEMBROS} dentro del proceso activo.
     * Útil para mostrar el contexto temporal en la pantalla de Personas.
     *
     * @return DTO de la fase siguiente, o {@code null} si no hay proceso
     *         activo, no existe ACTUALIZACION_MIEMBROS, o no hay fase posterior.
     */
    public CronogramaFaseDTO getFaseSiguienteAActualizacion() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo == null) {
            return null;
        }
        CronogramaFase ref = cronogramaFaseFacade.getFasePorTipo(
                activo.getId(), FaseElectoral.ACTUALIZACION_MIEMBROS);
        if (ref == null || ref.getOrden() == null) {
            return null;
        }
        CronogramaFase siguiente = cronogramaFaseFacade.getFaseSiguiente(
                activo.getId(), ref.getOrden());
        return CronogramaFaseDTO.fromEntity(siguiente);
    }

    /**
     * Indica si la fase vigente permite edición del padrón. Combina la
     * columna {@code cref_permite_edicion} (override del admin) con el
     * default semántico del enum {@link FaseElectoral}.
     *
     * <p>Sin proceso activo o sin fase vigente devuelve {@code false}
     * (modo seguro: nada se edita fuera del cronograma).
     *
     * <p>Con el padrón Preliminar o Definitivo la fase ya no habilita la edición: las iglesias dejan
     * de cambiar miembros y solo corrigen Administrador y Tribunal ({@link #exentoDeCronograma()}).
     */
    public boolean permiteEdicionPadron() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo == null || activo.getEstadoPadron() != EstadoPadron.EN_ELABORACION) {
            return false;
        }
        for (CronogramaFase f : getFasesVigentesInternas()) {
            if (Boolean.TRUE.equals(f.getPermiteEdicion())) {
                return true;
            }
            if (f.getPermiteEdicion() == null
                    && f.getFase() != null
                    && f.getFase().defaultPermiteEdicionPadron()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Indica si el registro/edición de iglesias está habilitado.
     * Se permite únicamente cuando la fase vigente es {@link FaseElectoral#INSCRIPCION_IGLESIAS}.
     *
     * <p>No usa {@code cref_permite_edicion} porque ese campo es exclusivo del
     * control del padrón de miembros ({@link #permiteEdicionPadron()}).
     */
    public boolean permiteRegistroIglesias() {
        for (CronogramaFase f : getFasesVigentesInternas()) {
            if (FaseElectoral.INSCRIPCION_IGLESIAS == f.getFase()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Indica si la asignación/reasignación de usuarios IglesiaAdmin a iglesias
     * está habilitada. Se permite únicamente cuando la fase vigente es
     * {@link FaseElectoral#ASIGNACION_USUARIOS}.
     */
    public boolean permiteAsignacionUsuarios() {
        for (CronogramaFase f : getFasesVigentesInternas()) {
            if (FaseElectoral.ASIGNACION_USUARIOS == f.getFase()) {
                return true;
            }
        }
        return false;
    }

    /** El proceso activo todavía no se convoca. */
    public boolean enPreparacion() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        return activo != null && activo.getEstadoProceso() == EstadoProceso.EN_PREPARACION;
    }

    // ── Política de escritura según cronograma y rol ──────────────────────────

    /**
     * Única política para las escrituras sujetas al cronograma: la operación está permitida
     * si la fase vigente la habilita (regla de siempre) o si el usuario está exento
     * ({@link #exentoDeCronograma()}). Solo excusa la restricción temporal: el servicio que
     * la consulta sigue aplicando todas sus demás validaciones.
     *
     * <p>Las consultas informativas (banner de fase, indicadores de la App) siguen usando
     * {@link #permiteRegistroIglesias()}, {@link #permiteAsignacionUsuarios()} y
     * {@link #permiteEdicionPadron()}, que describen la fase, no el permiso del usuario.</p>
     */
    public boolean permite(OperacionCronograma operacion) {
        if (operacion == null) {
            return false;
        }
        boolean fasePermite = switch (operacion) {
            case REGISTRO_IGLESIAS -> permiteRegistroIglesias();
            case ASIGNACION_ADMINISTRADORES -> permiteAsignacionUsuarios();
            case EDICION_PADRON -> permiteEdicionPadron();
        };
        return fasePermite || exentoDeCronograma();
    }

    /**
     * SITEC-Administrador y SITEC-Tribunal operan fuera de las fases del cronograma, siempre
     * que haya un proceso electoral activo. Un usuario que además tiene SITEC-IglesiaAdmin
     * se trata como IglesiaAdmin y sigue sujeto al cronograma. Se decide con el principal
     * EJB, no con datos de la vista.
     */
    public boolean exentoDeCronograma() {
        if (sessionContext == null || sessionContext.isCallerInRole(ROL_IGLESIA_ADMIN)) {
            return false;
        }
        if (!sessionContext.isCallerInRole(ROL_ADMINISTRADOR) && !sessionContext.isCallerInRole(ROL_TRIBUNAL)) {
            return false;
        }
        return procesoElectoralFacade.getActivo() != null;
    }

    private static final String ROL_ADMINISTRADOR = "SITEC-Administrador";
    private static final String ROL_TRIBUNAL = "SITEC-Tribunal";
    private static final String ROL_IGLESIA_ADMIN = "SITEC-IglesiaAdmin";

    public CronogramaFaseDTO obtenerDTOPorId(Integer id) {
        if (id == null) return null;
        return CronogramaFaseDTO.fromEntity(cronogramaFaseFacade.find(id));
    }

    /**
     * Resultado de la validación de una fase antes de guardar. Contiene
     * errores fatales (bloquean) y advertencias (informan al usuario pero
     * no impiden guardar).
     */
    public static class ValidacionFase {
        private final List<String> errores = new ArrayList<>();
        private final List<String> advertencias = new ArrayList<>();
        public boolean esValida() { return errores.isEmpty(); }
        public List<String> getErrores() { return errores; }
        public List<String> getAdvertencias() { return advertencias; }
        public void error(String m) { errores.add(m); }
        public void advertencia(String m) { advertencias.add(m); }
    }

    /**
     * Valida una fase candidata a guardar. Verifica:
     * <ul>
     *   <li>Campos obligatorios (fase, fechas, título).</li>
     *   <li>Que fechaInicio sea anterior a fechaFin.</li>
     *   <li>Que el rango de la fase caiga dentro del rango del proceso.</li>
     *   <li>Que no haya OTRA fase con el mismo enum FaseElectoral en el
     *       mismo proceso (advertencia: dos veces ACTUALIZACION_PADRON
     *       suele ser un error humano).</li>
     *   <li>Que no haya OTRA fase del mismo proceso con rango solapado
     *       (advertencia: superposición temporal puede ser intencional).</li>
     * </ul>
     */
    public ValidacionFase validar(CronogramaFaseDTO dto) {
        ValidacionFase v = new ValidacionFase();
        if (dto == null) {
            v.error("No hay datos para validar");
            return v;
        }
        // 1. Campos obligatorios
        if (dto.getFase() == null) {
            v.error("Debe seleccionar la fase del catálogo");
        }
        if (dto.getTitulo() == null || dto.getTitulo().trim().isEmpty()) {
            v.error("El título es obligatorio");
        }
        if (dto.getFechaInicio() == null) {
            v.error("La fecha de inicio es obligatoria");
        }
        if (dto.getFechaFin() == null) {
            v.error("La fecha de fin es obligatoria");
        }
        if (dto.getProcesoId() == null) {
            v.error("Debe asociar la fase a un proceso electoral");
        }
        if (!v.esValida()) {
            return v; // sin fechas o ids no tiene sentido seguir
        }

        // 2. Coherencia de rango
        if (!dto.getFechaInicio().before(dto.getFechaFin())) {
            v.error("La fecha de inicio debe ser anterior a la fecha de fin");
            return v;
        }
        long durMs = dto.getFechaFin().getTime() - dto.getFechaInicio().getTime();
        if (durMs < 60000L) { // < 1 minuto
            v.error("La duración de la fase debe ser mayor a un minuto");
            return v;
        }

        // 3. Rango contra el proceso electoral
        ProcesoElectoral proceso = procesoElectoralFacade.find(dto.getProcesoId());
        if (proceso == null) {
            v.error("El proceso electoral no existe");
            return v;
        }
        if (proceso.getFechaInicio() != null
                && dto.getFechaInicio().before(proceso.getFechaInicio())) {
            v.error("La fase inicia antes que el proceso electoral ("
                    + formatear(proceso.getFechaInicio()) + ")");
        }
        if (proceso.getFechaFin() != null
                && dto.getFechaFin().after(proceso.getFechaFin())) {
            v.error("La fase termina después que el proceso electoral ("
                    + formatear(proceso.getFechaFin()) + ")");
        }

        // 4. Duplicados y superposiciones (consultando otras fases del proceso)
        List<CronogramaFase> otras = cronogramaFaseFacade.listarPorProceso(dto.getProcesoId());
        if (otras != null) {
            for (CronogramaFase f : otras) {
                // ignoramos la propia fase si es edición
                if (dto.getId() != null && dto.getId().equals(f.getId())) continue;

                // 4a. Misma fase enum repetida en el proceso
                if (f.getFase() != null && f.getFase().equals(dto.getFase())) {
                    v.advertencia("Ya existe otra fase '" + dto.getFase()
                            + "' en este proceso (id #" + f.getId() + ")");
                }
                // 4b. Solapamiento de rangos
                if (rangosSolapan(dto.getFechaInicio(), dto.getFechaFin(),
                        f.getFechaInicio(), f.getFechaFin())) {
                    v.advertencia("Rango solapado con la fase '"
                            + (f.getFase() == null ? "?" : f.getFase().name())
                            + "' (" + formatear(f.getFechaInicio())
                            + " — " + formatear(f.getFechaFin()) + ")");
                }
            }
        }
        return v;
    }

    private static boolean rangosSolapan(java.util.Date aIni, java.util.Date aFin,
                                         java.util.Date bIni, java.util.Date bFin) {
        if (aIni == null || aFin == null || bIni == null || bFin == null) return false;
        return aIni.before(bFin) && bIni.before(aFin);
    }

    private static String formatear(java.util.Date d) {
        if (d == null) return "—";
        return new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(d);
    }

    public List<CronogramaFaseDTO> listarDTOsPorProceso(Integer procesoId) {
        List<CronogramaFaseDTO> r = new ArrayList<>();
        if (procesoId == null) return r;
        for (CronogramaFase f : cronogramaFaseFacade.listarPorProceso(procesoId)) {
            r.add(CronogramaFaseDTO.fromEntity(f));
        }
        return r;
    }

    /**
     * Crea o edita una fase. El cronograma de un proceso cerrado es de solo lectura: de la fase
     * SUFRAGIO dependen la consulta pública, el acceso QR y los resultados.
     */
    public CronogramaFaseDTO guardarDesdeDTO(CronogramaFaseDTO dto) {
        if (dto == null || dto.getProcesoId() == null
                || dto.getFase() == null
                || dto.getFechaInicio() == null || dto.getFechaFin() == null) {
            return null;
        }
        ProcesoElectoral proceso = procesoElectoralFacade.find(dto.getProcesoId());
        if (proceso == null) return null;
        procesoElectoralService.exigirAbierto(proceso);

        CronogramaFase f;
        if (dto.getId() == null) {
            f = dto.toEntity();
            f.setProceso(proceso);
            return CronogramaFaseDTO.fromEntity(cronogramaFaseFacade.create(f));
        }
        f = cronogramaFaseFacade.find(dto.getId());
        if (f == null) return null;
        procesoElectoralService.exigirAbierto(f.getProceso());
        f.setProceso(proceso);
        f.setFase(dto.getFase());
        f.setTitulo(dto.getTitulo());
        f.setMensaje(dto.getMensaje());
        f.setSeveridad(dto.getSeveridad());
        f.setFechaInicio(dto.getFechaInicio());
        f.setFechaFin(dto.getFechaFin());
        f.setPermiteEdicion(dto.getPermiteEdicion());
        f.setOrden(dto.getOrden());
        return CronogramaFaseDTO.fromEntity(cronogramaFaseFacade.edit(f));
    }

    public CronogramaFaseDTO eliminarPorId(Integer id) {
        if (id == null) return null;
        CronogramaFase f = cronogramaFaseFacade.find(id);
        if (f == null) return null;
        procesoElectoralService.exigirAbierto(f.getProceso());
        return CronogramaFaseDTO.fromEntity(cronogramaFaseFacade.delete(f));
    }
}
