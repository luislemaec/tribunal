package ec.com.antenasur.service.tec;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.Resource;
import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.MesaCierreDTO;
import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.dto.ResultadoFinalDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.EscrutinioCabeceraFacade;
import ec.com.antenasur.facade.tec.EscrutinioFacade;
import ec.com.antenasur.facade.tec.MesaNoComputadaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.Documentos;
import ec.com.antenasur.model.tec.MesaNoComputada;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.util.Constantes;

/**
 * Cierre del proceso electoral activo (pantalla cierreProceso.jsf). Consultan Administrador y
 * Tribunal; solo el Tribunal justifica mesas no computadas, resuelve el empate, cierra y reabre,
 * siempre con motivo y bitácora. Con el proceso cerrado, todo lo que modifica sus datos queda en
 * solo lectura ({@link ProcesoAbiertoInterceptor}). Las reglas están en {@link ReglasCierreProceso}.
 */
@Stateless
@DeclareRoles({ CierreProcesoService.ROL_ADMINISTRADOR, CierreProcesoService.ROL_TRIBUNAL })
@RolesAllowed({ CierreProcesoService.ROL_ADMINISTRADOR, CierreProcesoService.ROL_TRIBUNAL })
public class CierreProcesoService {

    static final String ROL_ADMINISTRADOR = "SITEC-Administrador";
    static final String ROL_TRIBUNAL = "SITEC-Tribunal";

    /** Motivos de mesa no computada (mismo texto en la vista). «Otro» exige detalle. */
    public static final List<String> MOTIVOS_NO_COMPUTADA = List.of(
            "No se instaló la mesa",
            "Mesa sin electores que votaron",
            "Escrutinio anulado por el Tribunal",
            "Acta extraviada o destruida",
            "Otro");
    public static final String MOTIVO_OTRO = "Otro";
    static final int MINIMO_MOTIVO = 10;

    @Resource
    private SessionContext sessionContext;

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private EscrutinioCabeceraFacade escrutinioCabeceraFacade;

    @Inject
    private EscrutinioFacade escrutinioFacade;

    @Inject
    private MesaNoComputadaFacade mesaNoComputadaFacade;

    @Inject
    private ProcesoService procesoService;

    @Inject
    private ActasCierreProcesoService actasCierreProcesoService;

    @Inject
    private ResultadoFinalService resultadoFinalService;

    @Inject
    private ec.com.antenasur.service.UsuarioService usuarioService;

    @Inject
    private ec.com.antenasur.facade.tec.MiembroJRVFacade miembroJRVFacade;

    /** Estado del cierre del proceso activo; null si no hay proceso activo. */
    public CierreProcesoDTO consultar() {
        ProcesoElectoral proceso = procesoElectoralFacade.getActivo();
        return proceso == null ? null : evaluar(proceso);
    }

    /** Procesos cerrados que ya no son el activo, del más reciente al más antiguo (solo consulta). */
    public List<ProcesoElectoral> listarAnteriores() {
        return procesoElectoralFacade.listarCerradosNoActivos();
    }

    /**
     * Resultados de un proceso anterior tal como quedaron al cerrarlo, con sus listas, candidatos y
     * actas. Sin copia guardada (cerrado antes de V20) se arman con sus datos, que son de solo lectura.
     */
    public ResultadoFinalDTO consultarAnterior(Integer procesoId) {
        ProcesoElectoral proceso = procesoCerrado(procesoId);
        ResultadoFinalDTO resultado = resultadoFinalService.buscar(proceso.getId());
        if (resultado == null) {
            resultado = resultadoFinalService.armar(proceso,
                    actasCierreProcesoService.armarDatos(proceso, evaluar(proceso)));
        }
        CierreProcesoDTO actas = new CierreProcesoDTO();
        actasCierreProcesoService.completarDocumentos(proceso, actas);
        resultado.setDocumentoResultadosId(actas.getDocumentoResultadosId());
        resultado.setDocumentoProclamacionId(actas.getDocumentoProclamacionId());
        resultado.setDocumentoResultadosFirmadaId(actas.getDocumentoResultadosFirmadaId());
        resultado.setDocumentoProclamacionFirmadaId(actas.getDocumentoProclamacionFirmadaId());
        return resultado;
    }

    /** Acta vigente del cierre de un proceso anterior cerrado. */
    public Documentos obtenerActaAnterior(Integer procesoId, Integer documentoId) {
        return acta(procesoCerrado(procesoId), documentoId);
    }

    /** Acta vigente del cierre del proceso activo (resultados finales o proclamación). */
    public Documentos obtenerActa(Integer documentoId) {
        return acta(procesoElectoralFacade.getActivo(), documentoId);
    }

    private ProcesoElectoral procesoCerrado(Integer procesoId) {
        ProcesoElectoral proceso = procesoId != null ? procesoElectoralFacade.find(procesoId) : null;
        if (proceso == null || !proceso.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.noCerrado"));
        }
        return proceso;
    }

    private Documentos acta(ProcesoElectoral proceso, Integer documentoId) {
        Documentos documento = proceso == null ? null : actasCierreProcesoService.documentoVigente(proceso.getId(), documentoId);
        if (documento == null) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.actaNoDisponible"));
        }
        return documento;
    }

    @RolesAllowed(ROL_TRIBUNAL)
    public void justificarMesa(Integer mesaId, String motivo, String detalle, String ip) {
        ProcesoElectoral proceso = procesoAbiertoBloqueado();
        String motivoLimpio = limpiar(motivo, 80);
        String detalleLimpio = limpiar(detalle, 500);
        if (!MOTIVOS_NO_COMPUTADA.contains(motivoLimpio)) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.motivoMesa"));
        }
        if (MOTIVO_OTRO.equals(motivoLimpio) && detalleLimpio.isEmpty()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.detalleMesa"));
        }
        MesaCierreDTO mesa = mesaNoOficial(proceso, mesaId);
        if (mesa.isJustificada()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.mesaYaJustificada", mesa.getMesa()));
        }
        MesaNoComputada justificacion = new MesaNoComputada();
        justificacion.setProcesoId(proceso.getId());
        justificacion.setMesaId(mesaId);
        justificacion.setMotivo(motivoLimpio);
        justificacion.setDetalle(detalleLimpio.isEmpty() ? null : detalleLimpio);
        justificacion.setUsuarioCrea(usuario());
        justificacion.setFechaCrea(new Date());
        mesaNoComputadaFacade.create(justificacion);
        bitacora("JUSTIFICA_MESA_NO_COMPUTADA", "Mesa: " + mesa.getMesa() + "; Recinto: " + texto(mesa.getRecinto())
                + "; Motivo: " + motivoLimpio + (detalleLimpio.isEmpty() ? "" : " - " + detalleLimpio), ip);
    }

    @RolesAllowed(ROL_TRIBUNAL)
    public void retirarJustificacion(Integer mesaId, String ip) {
        ProcesoElectoral proceso = procesoAbiertoBloqueado();
        MesaNoComputada justificacion = mesaNoComputadaFacade.buscarVigente(proceso.getId(), mesaId);
        if (justificacion == null) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.mesaNoJustificada"));
        }
        justificacion.setEstado(false);
        justificacion.setUsuarioActualiza(usuario());
        justificacion.setFechaActualiza(new Date());
        mesaNoComputadaFacade.edit(justificacion);
        bitacora("RETIRA_MESA_NO_COMPUTADA", "Mesa ID: " + mesaId + "; Motivo retirado: " + justificacion.getMotivo(), ip);
    }

    /** Con empate en el primer lugar: cuál de las listas empatadas se proclama y cómo se resolvió. */
    @RolesAllowed(ROL_TRIBUNAL)
    public void resolverEmpate(Integer listaId, String resolucion, String ip) {
        ProcesoElectoral proceso = procesoAbiertoBloqueado();
        String texto = limpiar(resolucion, 1000);
        if (texto.length() < MINIMO_MOTIVO) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.resolucionEmpate", MINIMO_MOTIVO));
        }
        CierreProcesoDTO estado = evaluar(proceso);
        if (!estado.isEmpate()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.sinEmpate"));
        }
        if (!ReglasCierreProceso.esEmpatada(estado, listaId)) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.listaNoEmpatada"));
        }
        proceso.setListaProclamadaId(listaId);
        proceso.setResolucionEmpate(texto);
        procesoElectoralFacade.edit(proceso);
        String lista = estado.getListasEmpatadas().stream().filter(l -> listaId.equals(l.getListaId()))
                .map(ListaCierreDTO::getEtiqueta).findFirst().orElse("ID " + listaId);
        bitacora("RESUELVE_EMPATE_PROCESO", "Proceso: " + proceso.getNombre() + "; Lista proclamada: " + lista
                + "; Resolución: " + texto, ip);
    }

    /**
     * Cierra el proceso activo si la verificación lo permite y genera el acta de resultados finales y
     * el acta de proclamación. Si las actas no se pueden generar, el cierre no se confirma. Devuelve el
     * estado ya cerrado.
     */
    @RolesAllowed(ROL_TRIBUNAL)
    public CierreProcesoDTO cerrar(String motivo, String baseReglamentaria, String ip) {
        ProcesoElectoral proceso = procesoAbiertoBloqueado();
        String texto = limpiar(motivo, 1000);
        if (texto.length() < MINIMO_MOTIVO) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.motivoCierre", MINIMO_MOTIVO));
        }
        String base = limpiarBase(baseReglamentaria);
        if (base.length() < MINIMO_MOTIVO) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.baseReglamentaria", MINIMO_MOTIVO));
        }
        CierreProcesoDTO estado = evaluar(proceso);
        if (!estado.isPuedeCerrar()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.noSePuedeCerrar"));
        }
        ListaCierreDTO proclamada = estado.getListaProclamada();
        proceso.setCerrado(Boolean.TRUE);
        proceso.setFechaCierre(new Date());
        proceso.setUsuarioCierre(usuario());
        proceso.setMotivoCierre(texto);
        proceso.setBaseReglamentaria(base);
        proceso.setListaProclamadaId(proclamada != null ? proclamada.getListaId() : null);
        if (!estado.isEmpate()) {
            proceso.setResolucionEmpate(null);
        }
        procesoElectoralFacade.edit(proceso);
        // Ninguna mesa se opera con el proceso cerrado: los Presidentes de Mesa pierden el acceso.
        int presidentes = usuarioService.retirarRolPresidenteMesaATodos();
        bitacora("CIERRE_PROCESO", "Proceso: " + proceso.getNombre() + "; Mesas oficiales: " + estado.getMesasOficiales()
                + "; No computadas: " + estado.getMesasNoComputadas() + "; Presidentes sin acceso: " + presidentes
                + "; Lista proclamada: "
                + (proclamada != null ? proclamada.getEtiqueta() : "") + "; Motivo: " + texto, ip);
        generarActas(proceso, ip);
        return evaluar(proceso);
    }

    /**
     * Vuelve a generar las actas del proceso cerrado (por ejemplo, si se perdió el archivo o se
     * corrigió un firmante en el módulo Tribunal). Las anteriores quedan dadas de baja.
     */
    @RolesAllowed(ROL_TRIBUNAL)
    public CierreProcesoDTO regenerarActas(String ip) {
        ProcesoElectoral proceso = procesoActivoBloqueado();
        if (!proceso.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.noCerrado"));
        }
        generarActas(proceso, ip);
        return evaluar(proceso);
    }

    /**
     * Guarda el PDF firmado de un acta vigente del cierre ({@code actaId}: la generada). Si ya había
     * uno, lo reemplaza. Como en {@link #generarActas}, un fallo revierte también la baja del anterior.
     */
    @RolesAllowed(ROL_TRIBUNAL)
    public void cargarActaFirmada(Integer actaId, String nombreArchivo, byte[] contenido, String ip) {
        ProcesoElectoral proceso = procesoActivoBloqueado();
        if (!proceso.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.noCerrado"));
        }
        try {
            String tipo = actasCierreProcesoService.registrarFirmada(proceso, actaId, nombreArchivo, contenido, usuario());
            bitacora("CARGA_ACTA_CIERRE_FIRMADA", "Proceso: " + proceso.getNombre() + "; Documento: " + tipo, ip);
        } catch (RuntimeException e) {
            sessionContext.setRollbackOnly();
            throw e;
        }
    }

    /** Reabre el proceso activo cerrado: vuelve a permitir cambios. El cierre anterior queda en la auditoría. */
    @RolesAllowed(ROL_TRIBUNAL)
    public void reabrir(String motivo, String ip) {
        ProcesoElectoral proceso = procesoActivoBloqueado();
        if (!proceso.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.noCerrado"));
        }
        String texto = limpiar(motivo, 1000);
        if (texto.length() < MINIMO_MOTIVO) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.motivoReapertura", MINIMO_MOTIVO));
        }
        proceso.setCerrado(Boolean.FALSE);
        proceso.setFechaReapertura(new Date());
        proceso.setUsuarioReapertura(usuario());
        proceso.setMotivoReapertura(texto);
        procesoElectoralFacade.edit(proceso);
        actasCierreProcesoService.darDeBaja(proceso.getId(), usuario());
        resultadoFinalService.darDeBaja(proceso.getId(), usuario());
        int presidentes = usuarioService.restituirRolPresidenteMesa(
                miembroJRVFacade.listarPresidentesDeJuntasCompletas(proceso.getId()));
        bitacora("REAPERTURA_PROCESO", "Proceso: " + proceso.getNombre() + "; Presidentes con acceso: " + presidentes
                + "; Motivo: " + texto, ip);
    }

    // ------------------------------------------------------------------ interno

    private CierreProcesoDTO evaluar(ProcesoElectoral proceso) {
        CierreProcesoDTO dto = new CierreProcesoDTO();
        dto.setProcesoId(proceso.getId());
        dto.setProcesoNombre(proceso.getNombre());
        dto.setCerrado(proceso.isProcesoCerrado());
        dto.setFechaCierre(proceso.getFechaCierre());
        dto.setUsuarioCierre(proceso.getUsuarioCierre());
        dto.setMotivoCierre(proceso.getMotivoCierre());
        dto.setFechaReapertura(proceso.getFechaReapertura());
        dto.setUsuarioReapertura(proceso.getUsuarioReapertura());
        dto.setMotivoReapertura(proceso.getMotivoReapertura());
        dto.setListaProclamadaId(proceso.getListaProclamadaId());
        dto.setResolucionEmpate(proceso.getResolucionEmpate());
        dto.setBaseReglamentaria(proceso.getBaseReglamentaria());
        actasCierreProcesoService.completarFirmantes(proceso, dto);
        actasCierreProcesoService.completarDocumentos(proceso, dto);

        List<MesaPreliminarDTO> mesas = escrutinioCabeceraFacade.listarMesasPreliminares(proceso.getId());
        Map<Integer, MesaNoComputada> justificadas = new HashMap<>();
        for (MesaNoComputada n : mesaNoComputadaFacade.listarVigentes(proceso.getId())) {
            justificadas.put(n.getMesaId(), n);
        }
        List<ListaCierreDTO> listas = new ArrayList<>();
        for (Object[] fila : escrutinioFacade.totalesOficialesPorLista(proceso.getId())) {
            listas.add(new ListaCierreDTO((Integer) fila[0], (String) fila[1], (String) fila[2],
                    fila[3] != null ? ((Number) fila[3]).intValue() : 0,
                    fila[4] != null ? ((Number) fila[4]).longValue() : 0L));
        }
        return ReglasCierreProceso.evaluar(dto, mesas, justificadas, listas);
    }

    /**
     * Genera las dos actas con el estado ya cerrado y guarda la copia fija de los resultados. NegocioException no revierte la transacción
     * (rollback=false), así que ante un fallo se marca para revertir: no queda un cierre sin actas.
     */
    private void generarActas(ProcesoElectoral proceso, String ip) {
        try {
            CierreProcesoDTO cerrado = evaluar(proceso);
            actasCierreProcesoService.generar(proceso, cerrado, usuario());
            resultadoFinalService.guardarSiFalta(proceso, actasCierreProcesoService.armarDatos(proceso, cerrado), usuario());
            ListaCierreDTO proclamada = cerrado.getListaProclamada();
            bitacora("GENERA_ACTAS_CIERRE", "Proceso: " + proceso.getNombre() + "; Actas: resultados finales y proclamación"
                    + "; Lista proclamada: " + (proclamada != null ? proclamada.getEtiqueta() : ""), ip);
        } catch (RuntimeException e) {
            sessionContext.setRollbackOnly();
            throw e;
        }
    }

    /**
     * Antes de que un proceso cerrado deje de ser el activo: guarda la copia fija de sus resultados si
     * no la tiene (cerrado antes de V20). No genera ni da de baja las actas.
     */
    public void conservarResultados(ProcesoElectoral proceso) {
        if (proceso != null && proceso.isProcesoCerrado()) {
            resultadoFinalService.guardarSiFalta(proceso,
                    actasCierreProcesoService.armarDatos(proceso, evaluar(proceso)), usuario());
        }
    }

    /** Mesa del proceso sin acta validada (la única que se puede justificar). */
    private MesaCierreDTO mesaNoOficial(ProcesoElectoral proceso, Integer mesaId) {
        if (mesaId != null) {
            for (MesaCierreDTO mesa : evaluar(proceso).getMesas()) {
                if (mesaId.equals(mesa.getMesaId())) {
                    return mesa;
                }
            }
        }
        throw new NegocioException(Constantes.getMensaje("cierre.error.mesaNoPendiente"));
    }

    /**
     * Proceso activo con bloqueo de escritura: dos miembros del Tribunal no pueden cerrar, reabrir o
     * justificar a la vez sobre datos desactualizados.
     */
    private ProcesoElectoral procesoActivoBloqueado() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivoParaActualizar();
        if (activo == null) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.sinProceso"));
        }
        return activo;
    }

    private ProcesoElectoral procesoAbiertoBloqueado() {
        ProcesoElectoral proceso = procesoActivoBloqueado();
        if (proceso.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.yaCerrado"));
        }
        if (proceso.getEstadoProceso() == ec.com.antenasur.enums.EstadoProceso.EN_PREPARACION) {
            throw new NegocioException(Constantes.getMensaje("proceso.error.enPreparacion"));
        }
        return proceso;
    }

    private void bitacora(String accion, String detalle, String ip) {
        String prefijo = accion + " | MÓDULO: PROCESO ELECTORAL; RESULTADO: EXITOSO; DETALLE: ";
        String texto = (prefijo + detalle).replaceAll("[\\r\\n\\t]+", " ");
        Proceso actividad = new Proceso(ip == null ? "" : ip);
        actividad.setActividad(texto.length() > 255 ? texto.substring(0, 255) : texto);
        procesoService.create(actividad);
    }

    private String usuario() {
        return sessionContext.getCallerPrincipal() != null ? sessionContext.getCallerPrincipal().getName() : null;
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }

    /** La base reglamentaria conserva los saltos de línea (párrafos y artículos). */
    private String limpiarBase(String texto) {
        String limpio = texto == null ? "" : texto.replace("\r\n", "\n").replace('\t', ' ').trim();
        return limpio.length() > 2000 ? limpio.substring(0, 2000) : limpio;
    }

    private String limpiar(String texto, int maximo) {
        String limpio = texto == null ? "" : texto.trim().replaceAll("[\\r\\n\\t]+", " ");
        return limpio.length() > maximo ? limpio.substring(0, maximo) : limpio;
    }
}
