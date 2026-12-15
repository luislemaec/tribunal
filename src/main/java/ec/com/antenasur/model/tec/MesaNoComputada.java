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
 * Mesa del proceso sin acta física validada que el Tribunal justifica para poder cerrar el proceso
 * (no instalada, anulada, etc.). No suma votos; sus electores siguen en el padrón. Una sola
 * justificación vigente ({@code estado = TRUE}) por mesa y proceso; las retiradas quedan en FALSE.
 */
@Entity
@Table(name = "mesa_no_computada", schema = "tec")
@AttributeOverrides({
    @AttributeOverride(name = "estado", column = @Column(name = "estado")),
    @AttributeOverride(name = "fechaCrea", column = @Column(name = "f_crea")),
    @AttributeOverride(name = "fechaActualiza", column = @Column(name = "f_actualiza")),
    @AttributeOverride(name = "usuarioCrea", column = @Column(name = "u_crea")),
    @AttributeOverride(name = "usuarioActualiza", column = @Column(name = "u_actualiza"))})
@Getter
@Setter
public class MesaNoComputada extends EntidadAuditable implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mnc_id")
    private Integer id;

    @Column(name = "proce_id", nullable = false)
    private Integer procesoId;

    @Column(name = "mesa_id", nullable = false)
    private Integer mesaId;

    @Column(name = "mnc_motivo", length = 80, nullable = false)
    private String motivo;

    @Column(name = "mnc_detalle", length = 500)
    private String detalle;
}
