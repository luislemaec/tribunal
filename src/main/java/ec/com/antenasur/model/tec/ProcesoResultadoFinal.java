package ec.com.antenasur.model.tec;

import java.io.Serializable;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import ec.com.antenasur.model.generic.EntidadAuditable;
import lombok.Getter;
import lombok.Setter;

/**
 * Copia fija de los resultados de un proceso al cerrarlo (listas, candidatos, votos y mesas con los
 * nombres de ese momento), en JSON. La base rechaza editarla o borrarla; una sola vigente por proceso:
 * al reabrir queda en {@code estado = FALSE} y el nuevo cierre crea otra.
 */
@Entity
@Table(name = "proceso_resultado_final", schema = "tec")
@AttributeOverrides({
    @AttributeOverride(name = "estado", column = @Column(name = "estado")),
    @AttributeOverride(name = "fechaCrea", column = @Column(name = "f_crea")),
    @AttributeOverride(name = "fechaActualiza", column = @Column(name = "f_actualiza")),
    @AttributeOverride(name = "usuarioCrea", column = @Column(name = "u_crea")),
    @AttributeOverride(name = "usuarioActualiza", column = @Column(name = "u_actualiza"))})
@Getter
@Setter
public class ProcesoResultadoFinal extends EntidadAuditable implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "prf_id")
    private Integer id;

    @Column(name = "proce_id", nullable = false, updatable = false)
    private Integer procesoId;

    @Column(name = "prf_datos", nullable = false, updatable = false, columnDefinition = "text")
    private String datos;

    @Column(name = "prf_sha256", length = 64, nullable = false, updatable = false)
    private String sha256;
}
