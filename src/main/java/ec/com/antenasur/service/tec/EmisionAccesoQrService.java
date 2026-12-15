package ec.com.antenasur.service.tec;

import java.net.URI;
import java.time.Instant;
import jakarta.annotation.Resource;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.SessionContext;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import ec.com.antenasur.enums.FaseElectoral;
import ec.com.antenasur.facade.tec.AccesoQrActaFacade;
import ec.com.antenasur.facade.tec.CronogramaFaseFacade;
import ec.com.antenasur.facade.tec.DocumentoFacade;
import ec.com.antenasur.model.tec.AccesoQrActa;
import ec.com.antenasur.security.qr.*;

/**
 * Debe participar en la misma transaccion que el nuevo documento y su archivo.
 */
@Stateless
@RolesAllowed({ "SITEC-Administrador", "SITEC-Tribunal" })
@TransactionAttribute(TransactionAttributeType.MANDATORY)
@jakarta.interceptor.Interceptors(ProcesoAbiertoInterceptor.class)
public class EmisionAccesoQrService {
    private static final java.util.logging.Logger LOG =
            java.util.logging.Logger.getLogger(EmisionAccesoQrService.class.getName());
    @Inject
    private AccesoQrActaFacade facade;
    @Inject
    private DocumentoFacade documentos;
    @Inject
    private CronogramaFaseFacade cronograma;
    @Inject
    private ValidacionAccesoQrService validacion;
    @Resource
    private SessionContext contexto;

    @RequiereProcesoAbierto
    public EmisionAccesoQr registrarParaDocumento(Integer documentoId) {
        return registrarParaDocumento(documentoId, TokenActaQr.generar());
    }

    @RequiereProcesoAbierto
    public EmisionAccesoQr registrarParaDocumento(Integer documentoId, String token) {
        if (!ConfiguracionQr.habilitado() || !TokenActaQr.formatoValido(token))
            throw new AccesoQrException();
        URI origen;
        try {
            origen = URI.create(System.getProperty("tec.qr.public.base-url", ""));
            TokenActaQr.url(origen, TokenActaQr.generar());
        } catch (IllegalArgumentException e) {
            throw new AccesoQrException();
        }
        var documento = facade.documento(documentoId);
        if (documento == null)
            throw new AccesoQrException();
        documentos.bloquearMesaParaVersion(documento.getMesa().getId());
        documentos.refrescar(documento);
        Integer mesaId = documento.getMesa().getId();
        Integer procesoId = documento.getProceso().getId();
        var presidentes = facade.presidentes(mesaId, procesoId);
        if (presidentes.isEmpty())
            throw rechazo("SIN_PRESIDENTE", procesoId, mesaId, "actaQr.error.emision.sin.presidente");
        if (presidentes.size() > 1)
            throw rechazo("VARIOS_PRESIDENTES", procesoId, mesaId, "actaQr.error.emision.varios.presidentes");
        var presidente = presidentes.get(0);
        var usuarios = facade.usuariosPresidente(presidente.getIglesiaPersona().getPersona().getId());
        if (usuarios.isEmpty())
            throw rechazo("PRESIDENTE_SIN_USUARIO; miem_id=" + presidente.getId(), procesoId, mesaId,
                    "actaQr.error.emision.presidente.sin.usuario");
        if (usuarios.size() > 1)
            throw rechazo("PRESIDENTE_VARIOS_USUARIOS; miem_id=" + presidente.getId(), procesoId, mesaId,
                    "actaQr.error.emision.presidente.varios.usuarios");
        var fase = cronograma.getFasePorTipo(procesoId, FaseElectoral.SUFRAGIO);
        if (fase == null || fase.getFechaInicio() == null || fase.getFechaFin() == null)
            throw rechazo("SUFRAGIO_NO_CONFIGURADO", procesoId, mesaId, "actaQr.error.emision.sin.sufragio");
        Instant ahora = Instant.now();
        // El acta se canjea DESPUÉS del cierre: la ventana abre al fin del
        // SUFRAGIO y dura VentanaAccesoQr.VIGENCIA_POSTERIOR. El PDF puede
        // generarse antes; el token no se canjea antes del cierre.
        Instant vigenteDesde = VentanaAccesoQr.desde(fase.getFechaFin());
        Instant vigenteHasta = VentanaAccesoQr.hasta(fase.getFechaFin());
        AccesoQrActa qr = new AccesoQrActa();
        qr.setTokenHash(TokenActaQr.hash(token));
        qr.setDocumentoId(documento.getId());
        qr.setDocumentoVersion(documento.getVersion());
        qr.setProcesoId(documento.getProceso().getId());
        qr.setRecintoId(documento.getRecinto().getId());
        qr.setMesaId(documento.getMesa().getId());
        qr.setTipoDocumentoId(documento.getTipoDocumento().getId());
        qr.setPresidenteId(presidente.getId());
        qr.setUsuarioId(usuarios.get(0).getId());
        qr.setVigenteDesde(vigenteDesde);
        qr.setVigenteHasta(vigenteHasta);
        qr.setEmitidoEn(ahora);
        qr.setEmitidoPor(contexto.getCallerPrincipal().getName());
        qr.setEstado(EstadoAccesoQr.EMITIDO);
        // Se permite imprimir antes del cierre, pero nunca canjear antes de él:
        // la comprobación previa se hace en el instante de apertura de la ventana.
        Instant comprobacion = ahora.isBefore(qr.getVigenteDesde()) ? qr.getVigenteDesde() : ahora;
        // diagnosticar ya deja «QR causa=...» en el log con el detalle de cada condición.
        CausaRechazoQr causa = validacion.diagnosticar(qr, false, comprobacion);
        if (causa != CausaRechazoQr.VALIDO)
            throw new AccesoQrException(ec.com.antenasur.util.Constantes.getMensaje(causa.claveMensajeEmision()));
        facade.revocarContexto(qr.getProcesoId(), qr.getMesaId(), qr.getTipoDocumentoId(), ahora,
                "NUEVA_VERSION_DOCUMENTAL");
        facade.registrar(qr);
        facade.auditar(qr, null, null, "EMITIDO");
        return new EmisionAccesoQr(qr.getId(), TokenActaQr.url(origen, token));
    }

    /** Registra la causa técnica (sin datos personales ni token) y arma el rechazo. */
    private AccesoQrException rechazo(String causa, Integer procesoId, Integer mesaId, String clave) {
        LOG.warning("QR emision causa=" + causa + "; proceso=" + procesoId + "; mesa=" + mesaId);
        return new AccesoQrException(ec.com.antenasur.util.Constantes.getMensaje(clave));
    }
}
