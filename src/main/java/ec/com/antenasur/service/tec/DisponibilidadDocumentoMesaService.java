package ec.com.antenasur.service.tec;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import ec.com.antenasur.dto.DependenciasMesaDTO;
import ec.com.antenasur.dto.EstadoDocumentoMesaDTO;
import ec.com.antenasur.dto.MesaDocumentosDTO;
import ec.com.antenasur.enums.EstadoEscrutinio;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.enums.TipoDocumentoMesa;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.*;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.RepositorioDocumentos;

/** Una politica compartida por el menu, las descargas y los comandos. */
@Stateless
public class DisponibilidadDocumentoMesaService {
    @Inject private DependenciasDocumentoMesaFacade facade;
    @Inject private MesaFacade mesaFacade;
    @Inject private MiembroJRVService miembroJRVService;
    @Inject private CronogramaFaseFacade cronogramaFacade;
    @Inject private CategoriaVotoFacade categoriaFacade;
    @Inject private AccesoDocumentoMesaService acceso;
    @Inject private ProcesoElectoralFacade procesoFacade;

    public void completar(Integer procesoId, List<MesaDocumentosDTO> filas) {
        Integer permitida = acceso.mesaPermitida(procesoId);
        if (permitida != null && filas.stream().anyMatch(f -> !permitida.equals(f.getMesaId())))
            throw new NegocioException(mensaje("reportesMesa.error.mesa.no.autorizada"));
        if (filas.isEmpty()) return;
        List<Integer> ids = filas.stream().map(MesaDocumentosDTO::getMesaId).toList();
        Map<Integer, DependenciasMesaDTO> datos = cargar(procesoId, ids);
        var fase = cronogramaFacade.getFasePorTipo(procesoId, FaseElectoral.SUFRAGIO);
        boolean fecha = fase != null && Boolean.TRUE.equals(fase.getEstado()) && fase.getFechaInicio() != null;
        var categorias = categoriaFacade.getCategoriasOrdenados(procesoId);
        boolean listas = categorias.stream().anyMatch(c -> "LISTA".equals(c.getTipo()));
        boolean revisor = acceso.esRevisor();
        var proceso = procesoId != null ? procesoFacade.find(procesoId) : null;
        boolean cerrado = proceso != null && proceso.isProcesoCerrado();
        boolean definitivo = proceso != null && proceso.getEstadoPadron().isDefinitivo();
        var tiposActivos = new HashSet<>(facade.tiposActivos());
        for (MesaDocumentosDTO fila : filas) {
            var d = datos.get(fila.getMesaId());
            fila.setPadronDocumentoId(d.getDocumentos().get(TipoDocumentoMesa.PADRON_MESA.getNombreTipo()));
            fila.setActaDocumentoId(d.getDocumentos().get(TipoDocumentoMesa.ACTA_PARCIAL.getNombreTipo()));
            fila.setCertificadosDocumentoId(d.getDocumentos().get(TipoDocumentoMesa.CERTIFICADOS_VOTACION.getNombreTipo()));
            fila.setActaFisicaDocumentoId(d.getDocumentos().get(TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO.getNombreTipo()));
            fila.setCredencialesDocumentoId(d.getDocumentos().get(TipoDocumentoMesa.CREDENCIALES_JRV.getNombreTipo()));
            fila.setRevisionActaFisica(d.getRevisionActaFisica());
            fila.setMesaCerrada(d.isCerrada());
            for (TipoDocumentoMesa tipo : TipoDocumentoMesa.values()) {
                String motivo = motivo(tipo, d, revisor, fecha, listas, cerrado);
                if (d.getEmpadronados() > 0 && requierePadronDefinitivo(tipo, definitivo, cerrado))
                    motivo = mensaje("reportesMesa.regla.padron.definitivo");
                if (motivo == null && tipo.getNombreTipo() != null && !tiposActivos.contains(tipo.getNombreTipo()))
                    motivo = mensaje("reportesMesa.error.tipo.documento");
                if (tipo == TipoDocumentoMesa.ACTA_PARCIAL && motivo == null
                        && (vacio(fila.getMesa()) || vacio(fila.getRecinto()) || vacio(fila.getCanton()) || vacio(fila.getParroquia()))) {
                    motivo = mensaje("reportesMesa.regla.datos");
                }
                boolean existe = tipo == TipoDocumentoMesa.DESIGNACION_MJRV
                        ? d.isJuntaCompleta() : d.getDocumentos().containsKey(tipo.getNombreTipo());
                boolean pendiente = tipo == TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO && d.isCerrada() && !existe;
                var estado = estado(tipo.isDocumentoGenerable(), existe, motivo, pendiente);
                fila.getEstados().put(tipo.name(), cerrado ? soloLectura(tipo, estado) : estado);
            }
        }
    }

    /**
     * Padrón de mesa, acta parcial y certificados salen del padrón: solo se emiten y descargan con el padrón
     * Definitivo. Un proceso cerrado conserva sus reglas ({@link #soloLectura}).
     */
    static boolean requierePadronDefinitivo(TipoDocumentoMesa tipo, boolean definitivo, boolean cerrado) {
        return !definitivo && !cerrado && (tipo == TipoDocumentoMesa.PADRON_MESA
                || tipo == TipoDocumentoMesa.ACTA_PARCIAL || tipo == TipoDocumentoMesa.CERTIFICADOS_VOTACION);
    }

    public MesaDocumentosDTO validar(TipoDocumentoMesa tipo, Integer proceso, Integer recinto, Integer mesa,
            boolean generar) {
        acceso.validar(mesa, proceso);
        List<MesaDocumentosDTO> filas = mesaFacade.listarResumenDocumentos(proceso, null, null, mesa);
        if (filas.isEmpty() || recinto == null || !recinto.equals(filas.get(0).getRecintoId())) {
            throw new NegocioException(mensaje("reportesMesa.error.seleccion"));
        }
        completar(proceso, filas);
        var fila = filas.get(0);
        var estado = fila.getEstados().get(tipo.name());
        boolean permitido = generar ? estado.isPuedeGenerar() || estado.isPuedeRegenerar() : estado.isPuedeVisualizar();
        if (!permitido) throw new NegocioException(estado.getMotivoBloqueo() != null ? estado.getMotivoBloqueo()
                : mensaje("reportesMesa.error.documento.no.disponible"));
        return fila;
    }

    public void validarFinal(Integer proceso, Integer mesa) {
        acceso.exigirRevisor(mesa, proceso);
        var entidad = mesaFacade.buscarDetallePorId(mesa);
        if (entidad == null || entidad.getRecinto() == null) throw new NegocioException(mensaje("reportesMesa.error.seleccion"));
        validar(TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO, proceso, entidad.getRecinto().getId(), mesa, false);
        var d = cargar(proceso, List.of(mesa)).get(mesa);
        if (!d.isJuntaCompleta()) throw new NegocioException(motivoJunta(d, true));
        if (d.getEmpadronados() == 0) throw new NegocioException(mensaje("reportesMesa.error.sin.padron"));
    }

    /**
     * Motivo por el que la mesa no puede iniciar el escrutinio (paso 1: Apertura), o null si
     * está habilitada. Condiciones: la mesa existe y está vigente, el proceso es el activo,
     * la junta está completa (las mismas reglas de mjrv), la mesa tiene electores en el
     * padrón del proceso y ese padrón es Definitivo. No se consulta {@code Mesa.estadoTarea}: no pertenece al proceso.
     */
    public String motivoBloqueoApertura(Integer proceso, Integer mesa) {
        var entidad = mesa != null ? mesaFacade.find(mesa) : null;
        if (entidad == null || !Boolean.TRUE.equals(entidad.getEstado())) return mensaje("actaE.apertura.bloqueo.mesa");
        var activo = procesoFacade.getActivo();
        if (proceso == null || activo == null || !proceso.equals(activo.getId()))
            return mensaje("actaE.apertura.bloqueo.proceso");
        var junta = miembroJRVService.consultarEstadoJunta(mesa, proceso);
        if (!junta.isCompleta()) {
            var faltantes = junta.getCargosFaltantes();
            return mensaje("actaE.apertura.bloqueo.junta") + (faltantes == null || faltantes.isEmpty() ? ""
                    : " " + Constantes.getMensaje("reportesMesa.regla.cargos", String.join(", ", faltantes)));
        }
        long empadronados = 0;
        for (Object[] r : facade.padrones(proceso, List.of(mesa))) empadronados += ((Number) r[1]).longValue();
        if (empadronados == 0) return mensaje("actaE.apertura.bloqueo.padron");
        if (!activo.getEstadoPadron().isDefinitivo()) return mensaje("actaE.apertura.bloqueo.padron.definitivo");
        // Al final, después de lo que el usuario puede corregir (junta y padrón): la hora del cronograma.
        return motivoHorarioApertura(cronogramaFacade.getFasePorTipo(proceso, FaseElectoral.SUFRAGIO),
                java.time.Instant.now());
    }

    /**
     * La apertura solo puede registrarse desde el inicio de la fase SUFRAGIO del cronograma (fecha y
     * hora), sin límite posterior y para todos los roles. Sin fase SUFRAGIO vigente se bloquea. La hora
     * del cronograma es hora de pared de Ecuador ({@code VentanaAccesoQr.instante}), independiente de
     * la zona del servidor. Devuelve el motivo del bloqueo o null si ya puede abrirse.
     */
    static String motivoHorarioApertura(ec.com.antenasur.model.tec.CronogramaFase sufragio, java.time.Instant ahora) {
        return motivoHorario(sufragio, ahora, "actaE.apertura.bloqueo.sufragio");
    }

    /**
     * Conteo, acta física y cierre tampoco avanzan antes del inicio de la fase SUFRAGIO: cubre las
     * mesas que se abrieron antes de existir el control de horario de la apertura. Lanza el motivo.
     */
    public void validarHorarioEscrutinio(Integer proceso) {
        String motivo = motivoHorario(proceso == null ? null : cronogramaFacade.getFasePorTipo(proceso, FaseElectoral.SUFRAGIO),
                java.time.Instant.now(), "escrutinio.horario.bloqueo");
        if (motivo != null) throw new NegocioException(motivo);
    }

    /**
     * La apertura se registró antes del inicio de la fase SUFRAGIO (instante de Ecuador): es una
     * apertura anticipada, anulable por Administrador o Tribunal. False si no hay fase vigente.
     */
    public boolean aperturaAnticipada(Integer proceso, java.util.Date fechaApertura) {
        if (proceso == null || fechaApertura == null) return false;
        return esAnterior(cronogramaFacade.getFasePorTipo(proceso, FaseElectoral.SUFRAGIO), fechaApertura.toInstant());
    }

    static boolean esAnterior(ec.com.antenasur.model.tec.CronogramaFase sufragio, java.time.Instant momento) {
        if (sufragio == null || !Boolean.TRUE.equals(sufragio.getEstado()) || sufragio.getFechaInicio() == null) {
            return false;
        }
        return momento.isBefore(ec.com.antenasur.security.qr.VentanaAccesoQr.instante(sufragio.getFechaInicio()));
    }

    /** Motivo del bloqueo por horario (con la fecha y hora de inicio del SUFRAGIO), o null si ya se puede. */
    static String motivoHorario(ec.com.antenasur.model.tec.CronogramaFase sufragio, java.time.Instant ahora,
            String clave) {
        if (sufragio == null || !Boolean.TRUE.equals(sufragio.getEstado()) || sufragio.getFechaInicio() == null) {
            return mensaje("actaE.apertura.bloqueo.sufragio.sin.fase");
        }
        java.time.Instant inicio = ec.com.antenasur.security.qr.VentanaAccesoQr.instante(sufragio.getFechaInicio());
        if (ahora.isBefore(inicio)) {
            var local = inicio.atZone(ec.com.antenasur.security.qr.VentanaAccesoQr.ZONA);
            return Constantes.getMensaje(clave,
                    local.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                    local.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
        }
        return null;
    }

    /** Exige {@link #motivoBloqueoApertura}: lanza el motivo si la mesa no está habilitada. */
    public void validarApertura(Integer proceso, Integer mesa) {
        String motivo = motivoBloqueoApertura(proceso, mesa);
        if (motivo != null) throw new NegocioException(motivo);
    }

    private Map<Integer, DependenciasMesaDTO> cargar(Integer proceso, List<Integer> mesas) {
        Map<Integer, DependenciasMesaDTO> datos = new HashMap<>();
        mesas.forEach(id -> datos.put(id, new DependenciasMesaDTO()));
        for (Object[] r : facade.padrones(proceso, mesas)) {
            var d = datos.get((Integer) r[0]);
            d.setEmpadronados(((Number) r[1]).longValue());
            d.setHabilitados(((Number) r[2]).longValue());
            d.setPersonasCertificado(((Number) r[3]).longValue());
        }
        var juntas = miembroJRVService.consultarEstadosJuntas(proceso, mesas);
        for (Integer mesa : mesas) {
            var d = datos.get(mesa);
            d.getCargosFaltantes().addAll(juntas.get(mesa).getCargosFaltantes());
            d.setJuntaCompleta(juntas.get(mesa).isCompleta());
        }
        for (Object[] r : facade.cabeceras(proceso, mesas)) datos.get((Integer) r[0]).setCerrada(EstadoEscrutinio.CERRADO.equals(r[1]));
        for (Object[] r : facade.documentos(proceso, mesas)) {
            boolean actaFisica = TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO.getNombreTipo().equals(r[1]);
            if (RepositorioDocumentos.estaDisponible((String) r[3])
                    && (!actaFisica || "image/jpeg".equalsIgnoreCase((String) r[4]))) {
                datos.get((Integer) r[0]).getDocumentos().put((String) r[1], (Integer) r[2]);
                if (actaFisica) datos.get((Integer) r[0]).setRevisionActaFisica((String) r[5]);
            }
        }
        return datos;
    }

    public static EstadoDocumentoMesaDTO estado(boolean generable, boolean existe, String motivo, boolean pendiente) {
        boolean permitido = motivo == null;
        return new EstadoDocumentoMesaDTO(permitido && generable && !existe, permitido && generable && existe,
                permitido && existe, !permitido && !pendiente, motivo,
                pendiente ? "PENDIENTE" : !permitido ? "BLOQUEADO" : existe ? "VISUALIZAR" : "GENERAR");
    }

    /**
     * Proceso cerrado: el padrón de mesa, las credenciales de la JRV y el acta parcial quedan como se
     * emitieron; solo se descargan. Los certificados de votación sí pueden emitirse después del cierre.
     */
    static EstadoDocumentoMesaDTO soloLectura(TipoDocumentoMesa tipo, EstadoDocumentoMesaDTO e) {
        if (!tipo.isDocumentoGenerable() || tipo == TipoDocumentoMesa.CERTIFICADOS_VOTACION) return e;
        return new EstadoDocumentoMesaDTO(false, false, e.isPuedeVisualizar(), !e.isPuedeVisualizar(),
                e.getMotivoBloqueo() != null ? e.getMotivoBloqueo() : mensaje("reportesMesa.proceso.cerrado"),
                e.isPuedeVisualizar() ? "VISUALIZAR" : "BLOQUEADO");
    }

    /** Clave del aviso «primero genere el padrón» de los certificados de votación. */
    public static final String REQUIERE_PADRON = "reportesMesa.certificados.requiere.padron";

    public static String motivo(TipoDocumentoMesa tipo, DependenciasMesaDTO d, boolean revisor, boolean fecha, boolean listas) {
        return motivo(tipo, d, revisor, fecha, listas, false);
    }

    /** {@code cerrado}: los certificados no exigen el padrón impreso, que ya no puede generarse. */
    static String motivo(TipoDocumentoMesa tipo, DependenciasMesaDTO d, boolean revisor, boolean fecha, boolean listas,
            boolean cerrado) {
        if (tipo == TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO) {
            if (!d.isCerrada()) return mensaje("reportesMesa.regla.actaFisica.cierre");
            return d.getDocumentos().containsKey(tipo.getNombreTipo()) ? null : mensaje("reportesMesa.regla.actaFisica.pendiente");
        }
        // Credenciales de la JRV: misma regla de junta que «Ver miembros» y el mismo permiso de
        // revisor (Administrador o Tribunal) que los certificados de votación.
        if (tipo == TipoDocumentoMesa.CREDENCIALES_JRV) {
            if (!d.isJuntaCompleta()) return motivoJunta(d, false);
            return revisor ? null : mensaje("reportesMesa.credenciales.no.autorizado");
        }
        if (tipo == TipoDocumentoMesa.DESIGNACION_MJRV || tipo == TipoDocumentoMesa.ACTA_PARCIAL) {
            if (!d.isJuntaCompleta()) return motivoJunta(d, tipo == TipoDocumentoMesa.ACTA_PARCIAL);
        }
        if (tipo != TipoDocumentoMesa.DESIGNACION_MJRV && d.getEmpadronados() == 0) return mensaje("reportesMesa.error.sin.padron");
        if (tipo == TipoDocumentoMesa.CERTIFICADOS_VOTACION) {
            if (!revisor) return mensaje("reportesMesa.certificados.no.autorizado");
            if (d.getHabilitados() == 0) return mensaje("reportesMesa.certificados.vacio");
            if (d.getHabilitados() != d.getPersonasCertificado()) return mensaje("reportesMesa.certificados.duplicados");
            // Cada certificado lleva el número de la persona en el padrón impreso: primero el padrón. Que el
            // padrón siga vigente (misma huella) se comprueba al generar los certificados.
            if (!cerrado && !d.getDocumentos().containsKey(TipoDocumentoMesa.PADRON_MESA.getNombreTipo()))
                return mensaje(REQUIERE_PADRON);
        }
        if ((tipo == TipoDocumentoMesa.ACTA_PARCIAL || tipo == TipoDocumentoMesa.CERTIFICADOS_VOTACION) && !fecha)
            return mensaje("reportesMesa.certificados.sin.fecha");
        if (tipo == TipoDocumentoMesa.ACTA_PARCIAL && !listas) return mensaje("reportesMesa.regla.categorias");
        return null;
    }

    private static String motivoJunta(DependenciasMesaDTO d, boolean acta) {
        return mensaje(acta ? "reportesMesa.regla.acta.jrv" : "reportesMesa.regla.jrv")
                + (d.getCargosFaltantes().isEmpty() ? "" : " " + Constantes.getMensaje("reportesMesa.regla.cargos", String.join(", ", d.getCargosFaltantes())));
    }
    private static String mensaje(String clave) { return Constantes.getMensaje(clave); }
    private static boolean vacio(String valor) { return valor == null || valor.isBlank(); }
}
