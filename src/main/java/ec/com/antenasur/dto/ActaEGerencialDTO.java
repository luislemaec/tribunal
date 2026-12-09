package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.Date;

import ec.com.antenasur.enums.EstadoEscrutinio;
import ec.com.antenasur.model.tec.Documentos;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActaEGerencialDTO implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final java.util.regex.Pattern CANTIDAD_PAPELETAS = java.util.regex.Pattern.compile("^(\\d+) PAPELETAS");

    private Integer mesaId;
    private String provincia;
    private String canton;
    private String parroquia;
    /** Ids geográficos, para filtrar el listado en memoria sin volver a consultar. */
    private Integer cantonId;
    private Integer parroquiaId;
    private String recinto;
    private String mesa;
    private String presidenteMesa;
    private EstadoEscrutinio estadoEscrutinio;
    private Integer sufragantesAsignados;
    private Integer votosRegistrados;
    private Integer votosValidos;
    private Integer votosBlancos;
    private Integer votosNulos;
    private Date fechaApertura;
    private Date fechaCierre;
    private Boolean actaPdfGenerada;
    private Documentos documentoActa;
    /** Estado de revisión del acta física vigente; null si la mesa no tiene acta física. */
    private String actaFisicaEstado;
    /** Observación del cuadre de papeletas (EscrutinioService): automática o con su justificación. */
    private String observacionConteo;

    public ProgresoEscrutinioDTO getProgreso() {
        return ProgresoEscrutinioDTO.determinar(estadoEscrutinio, fechaApertura != null, actaFisicaEstado);
    }


    /**
     * Etiqueta corta del cuadre para el listado: «−2 papeletas» si faltan, «+3 papeletas» si
     * sobran; null si cuadra. Se lee de la observación que guarda EscrutinioService.
     */
    public String getEtiquetaPapeletas() {
        int cantidad = cantidadPapeletas();
        if (cantidad == 0)
            return null;
        return (esSobrante() ? "+" : "−") + cantidad + (cantidad == 1 ? " papeleta" : " papeletas");
    }

    /**
     * Justificada o autorizada: info; más votos que sufragantes del padrón sin autorizar: danger;
     * diferencia de papeletas restantes sin motivo: warning.
     */
    public String getPapeletasSeverity() {
        if (isPapeletasJustificadas())
            return "info";
        int votos = votosRegistrados != null ? votosRegistrados : 0;
        int sufragantes = sufragantesAsignados != null ? sufragantesAsignados : 0;
        return votos > sufragantes ? "danger" : "warning";
    }

    public boolean isPapeletasJustificadas() {
        return observacionConteo != null && (observacionConteo.contains("FALTANTES JUSTIFICADAS")
                || observacionConteo.contains("EXCEDENTES JUSTIFICADAS")
                || observacionConteo.contains("EXCEDENTES AUTORIZADAS"));
    }

    private boolean esSobrante() {
        return observacionConteo != null && observacionConteo.contains("EXCEDENTES");
    }

    private int cantidadPapeletas() {
        if (observacionConteo == null)
            return 0;
        var m = CANTIDAD_PAPELETAS.matcher(observacionConteo.trim());
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    public boolean isTieneActaFisica() {
        return actaFisicaEstado != null;
    }

    public String getEstadoSeverity() {
        if (estadoEscrutinio == null) {
            return "secondary";
        }
        return switch (estadoEscrutinio) {
            case CERRADO -> "success";
            case OBSERVADO, ANULADO -> "danger";
            case ABIERTO, EN_CONTEO, CONTEO_REGISTRADO, REABIERTO -> "warning";
            default -> "secondary";
        };
    }

    /** Icono del estado, para distinguirlo de un vistazo junto a la etiqueta. */
    public String getEstadoIcono() {
        if (estadoEscrutinio == null) {
            return "pi pi-clock";
        }
        return switch (estadoEscrutinio) {
            case CERRADO -> "pi pi-check-circle";
            case OBSERVADO, ANULADO -> "pi pi-exclamation-triangle";
            case ABIERTO, EN_CONTEO, CONTEO_REGISTRADO, REABIERTO -> "pi pi-spin pi-sync";
            default -> "pi pi-clock";
        };
    }

    /**
     * Clave del rótulo de la acción principal de la fila, según el estado: el DTO decide
     * la clave y la vista la resuelve contra el bundle. No altera ninguna regla del
     * escrutinio; solo nombra la acción que ya permite el estado.
     */
    public String getAccionClave() {
        if (estadoEscrutinio == null) {
            return "actaE.accion.iniciar";
        }
        return switch (estadoEscrutinio) {
            case PENDIENTE -> "actaE.accion.iniciar";
            case CERRADO, ANULADO -> "actaE.accion.ver";
            default -> "actaE.accion.continuar";
        };
    }

    public String getAccionIcono() {
        if (estadoEscrutinio == null) {
            return "pi pi-play";
        }
        return switch (estadoEscrutinio) {
            case PENDIENTE -> "pi pi-play";
            case CERRADO, ANULADO -> "pi pi-eye";
            default -> "pi pi-pencil";
        };
    }
}
