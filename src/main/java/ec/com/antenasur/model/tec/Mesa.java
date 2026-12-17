package ec.com.antenasur.model.tec;

import ec.com.antenasur.model.Geograp;
import java.io.Serializable;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import ec.com.antenasur.model.generic.EntidadAuditable;
import ec.com.antenasur.model.generic.EntidadBase;
import ec.com.antenasur.enums.EstadoTarea;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.envers.Audited;

/**
 * The persistent class for the tec_recintos database table.
 *
 */
@Entity
@Table(name = "mesas", schema = "tec")

@AttributeOverrides({
    @AttributeOverride(name = "estado", column = @Column(name = "estado")),
    @AttributeOverride(name = "fechaCrea", column = @Column(name = "f_crea")),
    @AttributeOverride(name = "fechaActualiza", column = @Column(name = "f_actualiza")),
    @AttributeOverride(name = "usuarioCrea", column = @Column(name = "u_crea")),
    @AttributeOverride(name = "usuarioActualiza", column = @Column(name = "u_actualiza"))})
@Audited
@Filter(name = EntidadBase.FILTER_ACTIVE, condition = "estado = 'TRUE'")
public class Mesa extends EntidadAuditable implements Serializable {

    private static final long serialVersionUID = 1L;

    @Setter
    @Getter
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mesa_id")
    private Integer id;

    @Setter
    @Getter
    @Column(name = "mesa_nombre")
    private String nombre;

    @Setter
    @Getter
    @ManyToOne
    @JoinColumn(name = "rec_id", foreignKey = @ForeignKey(name = "fk_mesa_recinto"))
    private Recinto recinto;

    @Setter
    @Getter
    @ManyToOne
    @JoinColumn(name = "gelo_id", foreignKey = @ForeignKey(name = "fk_mesa_ubicacion"))
    private Geograp ubicacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_tarea", length = 100)
    @Getter
    @Setter
    private EstadoTarea estadoTarea;

    @Setter
    @Getter
    @Column(name = "totalvotos")
    private Integer totalVotos = 0;
    
    @Setter
    @Getter    
    private Integer totalPapetelasUso;
    
    @Setter
    @Getter    
    private Integer totalAusentismo;
    
    @Setter
    @Getter    
    private Boolean tieneErrorConteo;
    
    @Setter
    @Getter    
    private String observacion;
         
    @Setter
    @Getter    
    @Column(name = "u_responsable", length = 100)
    private String responsable;


    @Setter
    @Getter
    @Transient
    private Boolean tieneDocumentos;

    /** Proceso electoral dueño. No cambia: cada proceso tiene sus propios recintos y mesas. */
    @Setter
    @Getter
    @Column(name = "proce_id")
    private Integer procesoId;

    /** Padrón, JRV y escrutinio de un proceso solo se registran en sus propias mesas. */
    public boolean esDelProceso(Integer proceso) {
        return proceso != null && proceso.equals(procesoId);
    }

    public Mesa() {
    }

    public Mesa(Recinto recinto, Geograp ubicacion) {
        this.recinto = recinto;
        this.ubicacion = ubicacion;
    }

}
