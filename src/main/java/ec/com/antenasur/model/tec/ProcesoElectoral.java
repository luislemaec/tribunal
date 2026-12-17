package ec.com.antenasur.model.tec;

import java.io.Serializable;
import java.util.Date;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import jakarta.persistence.UniqueConstraint;

import ec.com.antenasur.enums.EstadoPadron;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.model.generic.EntidadAuditable;
import ec.com.antenasur.model.generic.EntidadBase;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.envers.Audited;

/**
 * Cabecera del proceso electoral. Solo uno debe estar {@code activo=true}
 * a la vez. Las fases del cronograma se modelan en {@link CronogramaFase}
 * con FK a esta entidad. Tabla nueva para no chocar con
 * {@code tec.procesos} (bitácora de actividad).
 */
@Entity
@Table(name = "proceso_electoral", schema = "tec",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_proceso_electoral_nombre", columnNames = {"proce_nombre"})
        },
        indexes = {
            @Index(name = "idx_proceso_electoral_activo", columnList = "proce_activo"),
            @Index(name = "idx_proceso_electoral_fechas", columnList = "proce_fecha_inicio, proce_fecha_fin")
        })
@AttributeOverrides({
    @AttributeOverride(name = "estado", column = @Column(name = "estado")),
    @AttributeOverride(name = "fechaCrea", column = @Column(name = "f_crea")),
    @AttributeOverride(name = "fechaActualiza", column = @Column(name = "f_actualiza")),
    @AttributeOverride(name = "usuarioCrea", column = @Column(name = "u_crea")),
    @AttributeOverride(name = "usuarioActualiza", column = @Column(name = "u_actualiza"))})
@Filter(name = EntidadBase.FILTER_ACTIVE, condition = "estado = 'TRUE'")
@Audited
public class ProcesoElectoral extends EntidadAuditable implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "proce_id")
    @Setter @Getter
    private Integer id;

    @Setter @Getter
    @Column(name = "proce_nombre", length = 150, nullable = false)
    private String nombre;

    @Setter @Getter
    @Column(name = "proce_descripcion", length = 500)
    private String descripcion;

    @Setter @Getter
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "proce_fecha_inicio")
    private Date fechaInicio;

    @Setter @Getter
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "proce_fecha_fin")
    private Date fechaFin;

    /** Solo UN proceso activo a la vez (responsabilidad del service). */
    @Setter @Getter
    @Column(name = "proce_activo", nullable = false)
    private Boolean activo;

    /**
     * Cerrado por el Tribunal (pantalla Cierre del proceso): resultados finales. Sigue siendo el
     * proceso de consulta, pero todo lo que modifica sus datos queda en solo lectura.
     */
    @Setter @Getter
    @Column(name = "proce_cerrado", nullable = false)
    private Boolean cerrado = Boolean.FALSE;

    @Setter @Getter
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "proce_f_cierre")
    private Date fechaCierre;

    @Setter @Getter
    @Column(name = "proce_u_cierre", length = 255)
    private String usuarioCierre;

    @Setter @Getter
    @Column(name = "proce_motivo_cierre", length = 1000)
    private String motivoCierre;

    @Setter @Getter
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "proce_f_reapertura")
    private Date fechaReapertura;

    @Setter @Getter
    @Column(name = "proce_u_reapertura", length = 255)
    private String usuarioReapertura;

    @Setter @Getter
    @Column(name = "proce_motivo_reapertura", length = 1000)
    private String motivoReapertura;

    /** Lista proclamada al cerrar: la más votada o, con empate, la que resolvió el Tribunal. */
    @Setter @Getter
    @Column(name = "lista_id_proclamada")
    private Integer listaProclamadaId;

    /** Cómo resolvió el Tribunal el empate en el primer lugar (vacío si no hubo empate). */
    @Setter @Getter
    @Column(name = "proce_resolucion_empate", length = 1000)
    private String resolucionEmpate;

    /** Base reglamentaria escrita por el Tribunal al cerrar; se imprime en las actas del cierre. */
    @Setter @Getter
    @Column(name = "proce_base_reglamentaria", length = 2000)
    private String baseReglamentaria;

    /** EN_PREPARACION o EN_CURSO (V23); el cierre va en {@link #cerrado}. Ver {@link #getEstadoProceso()}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "proce_estado", length = 20, nullable = false)
    private EstadoProceso estadoProceso = EstadoProceso.EN_PREPARACION;

    @Setter @Getter
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "proce_f_convocatoria")
    private Date fechaConvocatoria;

    @Setter @Getter
    @Column(name = "proce_u_convocatoria", length = 255)
    private String usuarioConvocatoria;

    /** Estado del padrón de este proceso (V22); lo cambia {@code EstadoPadronService}. */
    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "proce_estado_padron", length = 20, nullable = false)
    private EstadoPadron estadoPadron = EstadoPadron.EN_ELABORACION;

    @Setter @Getter
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "proce_f_estado_padron")
    private Date fechaEstadoPadron;

    @Setter @Getter
    @Column(name = "proce_u_estado_padron", length = 255)
    private String usuarioEstadoPadron;

    /** Motivo del último cambio, obligatorio cuando el padrón volvió a un estado anterior. */
    @Setter @Getter
    @Column(name = "proce_motivo_padron", length = 1000)
    private String motivoPadron;

    public ProcesoElectoral() {
    }

    public EstadoProceso getEstadoProceso() {
        if (isProcesoCerrado()) {
            return EstadoProceso.CERRADO;
        }
        return estadoProceso == null ? EstadoProceso.EN_PREPARACION : estadoProceso;
    }

    /** Solo En preparación o En curso: «Cerrado» se deriva de {@link #cerrado}. */
    public void setEstadoProceso(EstadoProceso estado) {
        if (estado == null || estado == EstadoProceso.CERRADO) {
            throw new IllegalArgumentException("El cierre del proceso se registra con setCerrado");
        }
        this.estadoProceso = estado;
    }

    public EstadoPadron getEstadoPadron() {
        return estadoPadron == null ? EstadoPadron.EN_ELABORACION : estadoPadron;
    }

    public boolean isProcesoCerrado() {
        return Boolean.TRUE.equals(cerrado);
    }
}
