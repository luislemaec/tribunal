package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.Arrays;

import ec.com.antenasur.enums.TipoDocumentoMesa;
import lombok.Data;

/**
 * Proyeccion liviana de documentos y designacion JRV por mesa.
 *
 * <p>El contador documental cuenta los documentos <em>generables</em> ({@link TipoDocumentoMesa#isDocumentoGenerable()})
 * que existen en su version vigente, sin numeros fijos y sin depender de los permisos del usuario. El acta fisica
 * (se carga, no se genera) y la designacion de la JRV (requisito, no documento) tienen su propio indicador.
 */
@Data
public class MesaDocumentosDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Integer mesaId;
    private String mesa;
    private Integer recintoId;
    private String recinto;
    private Integer cantonId;
    private String canton;
    private Integer parroquiaId;
    private String parroquia;
    private String estadoMesa;
    private Integer padronDocumentoId;
    private Integer actaDocumentoId;
    private Integer certificadosDocumentoId;
    private Integer actaFisicaDocumentoId;
    private Long miembrosJrv;
    /** Credenciales JRV vigentes (DisponibilidadDocumentoMesaService.completar). */
    private Integer credencialesDocumentoId;
    /** Estado de revision del acta fisica vigente (PENDIENTE_REVISION, VALIDADA, OBSERVADA, RECHAZADA). */
    private String revisionActaFisica;
    /** El escrutinio de la mesa esta cerrado: recien entonces corresponde cargar el acta fisica. */
    private boolean mesaCerrada;
    private final java.util.Map<String, EstadoDocumentoMesaDTO> estados = new java.util.HashMap<>();

    public MesaDocumentosDTO(Integer mesaId, String mesa, Integer recintoId, String recinto, Integer cantonId,
            String canton, Integer parroquiaId, String parroquia, String estadoMesa, Integer padronDocumentoId,
            Integer actaDocumentoId, Integer certificadosDocumentoId, Integer actaFisicaDocumentoId,
            Long miembrosJrv) {
        this.mesaId = mesaId;
        this.mesa = mesa;
        this.recintoId = recintoId;
        this.recinto = recinto;
        this.cantonId = cantonId;
        this.canton = canton;
        this.parroquiaId = parroquiaId;
        this.parroquia = parroquia;
        this.estadoMesa = estadoMesa;
        this.padronDocumentoId = padronDocumentoId;
        this.actaDocumentoId = actaDocumentoId;
        this.certificadosDocumentoId = certificadosDocumentoId;
        this.actaFisicaDocumentoId = actaFisicaDocumentoId;
        this.miembrosJrv = miembrosJrv;
    }

    public boolean isPadronGenerado() { return padronDocumentoId != null; }
    public boolean isActaGenerada() { return actaDocumentoId != null; }
    public boolean isCertificadosGenerados() { return certificadosDocumentoId != null; }
    public boolean isCredencialesGeneradas() { return credencialesDocumentoId != null; }
    public boolean isActaFisicaCargada() { return actaFisicaDocumentoId != null; }
    public boolean isMjrvRegistrado() {
        var estado = estados.get("DESIGNACION_MJRV");
        return estado != null && estado.isPuedeVisualizar();
    }

    /** Documento vigente de un tipo generable, o null si no existe. */
    public Integer documentoVigente(TipoDocumentoMesa tipo) {
        return switch (tipo) {
        case PADRON_MESA -> padronDocumentoId;
        case ACTA_PARCIAL -> actaDocumentoId;
        case CERTIFICADOS_VOTACION -> certificadosDocumentoId;
        case CREDENCIALES_JRV -> credencialesDocumentoId;
        case ACTA_FISICA_ESCRUTINIO -> actaFisicaDocumentoId;
        case DESIGNACION_MJRV -> null;
        };
    }

    /** Documentos que la mesa debe generar: todos los tipos generables. */
    public int getDocumentosRequeridos() {
        return (int) Arrays.stream(TipoDocumentoMesa.values()).filter(TipoDocumentoMesa::isDocumentoGenerable).count();
    }

    /** Documentos generables con version vigente disponible (una por tipo: no cuenta versiones anteriores). */
    public int getDocumentosGenerados() {
        return (int) Arrays.stream(TipoDocumentoMesa.values()).filter(TipoDocumentoMesa::isDocumentoGenerable)
                .filter(tipo -> documentoVigente(tipo) != null).count();
    }

    public int getDocumentosPendientes() {
        return getDocumentosRequeridos() - getDocumentosGenerados();
    }

    public String getResumenDocumental() { return getDocumentosGenerados() + "/" + getDocumentosRequeridos(); }

    /** Completo: todos los generables; avanzado: falta uno; pendiente: ninguno; parcial: el resto. */
    public String getEstadoDocumental() {
        int generados = getDocumentosGenerados();
        int requeridos = getDocumentosRequeridos();
        return generados == requeridos ? "COMPLETO"
                : generados == requeridos - 1 ? "AVANZADO"
                : generados == 0 ? "PENDIENTE" : "PARCIAL";
    }

    /** Severidad PrimeFaces derivada del estado documental, no de la vista. */
    public String getSeveridadEstadoDocumental() {
        return switch (getEstadoDocumental()) {
            case "COMPLETO" -> "success";
            case "AVANZADO" -> "info";
            default -> "warning";
        };
    }

    /**
     * Estado propio del acta fisica: EN_ESPERA (el escrutinio no ha cerrado), PENDIENTE (cerrado y sin
     * cargar), CARGADA (en revision), OBSERVADA, RECHAZADA o VALIDADA.
     */
    public String getEstadoActaFisica() {
        if (actaFisicaDocumentoId == null) {
            return mesaCerrada ? "PENDIENTE" : "EN_ESPERA";
        }
        if (revisionActaFisica == null || "PENDIENTE_REVISION".equals(revisionActaFisica)) {
            return "CARGADA";
        }
        return revisionActaFisica;
    }

    public String getSeveridadActaFisica() {
        return switch (getEstadoActaFisica()) {
            case "VALIDADA" -> "success";
            case "CARGADA" -> "info";
            case "PENDIENTE", "OBSERVADA", "RECHAZADA" -> "warning";
            default -> "secondary";
        };
    }
}
