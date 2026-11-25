package ec.com.antenasur.dto;

import java.io.Serializable;

/**
 * Datos de una credencial de miembro de la Junta Receptora del Voto, ya resueltos y validados por
 * {@code ReporteMesaService}: la plantilla gráfica solo los dibuja.
 *
 * @param apellidos apellidos del miembro
 * @param nombres   nombres del miembro
 * @param cedula    documento de identidad
 * @param cargo     dignidad asignada en la JRV (nombre del catálogo)
 * @param folio     identificador único impreso y codificado en el Code 128
 */
public record CredencialJrvDTO(String apellidos, String nombres, String cedula, String cargo, String folio)
        implements Serializable {
}
