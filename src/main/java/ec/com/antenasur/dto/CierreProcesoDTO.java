package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/** Estado del cierre del proceso activo: verificación, ranking oficial, empate y datos del cierre. */
@Getter
@Setter
public class CierreProcesoDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Lo que impide cerrar; vacío si se puede cerrar. */
    public enum Bloqueo {
        PROCESO_CERRADO, MESAS_PENDIENTES, SIN_VOTOS, EMPATE_SIN_RESOLVER, FIRMANTES_INCOMPLETOS
    }

    private Integer procesoId;
    private String procesoNombre;
    private boolean cerrado;
    private Date fechaCierre;
    private String usuarioCierre;
    private String motivoCierre;
    private Date fechaReapertura;
    private String usuarioReapertura;
    private String motivoReapertura;
    private Integer listaProclamadaId;
    private String resolucionEmpate;

    private long totalMesas;
    private long mesasOficiales;
    private long mesasNoComputadas;
    private long mesasPendientes;
    private long empadronados;
    private long empadronadosComputados;
    private long votosValidos;

    /** Mesas no oficiales: primero las pendientes, luego las justificadas. */
    private List<MesaCierreDTO> mesas = new ArrayList<>();
    /** Listas por votos oficiales (desc.); empatadas en la misma posición. */
    private List<ListaCierreDTO> listas = new ArrayList<>();
    /** Listas empatadas en el primer lugar (con votos); vacío si no hay empate. */
    private List<ListaCierreDTO> listasEmpatadas = new ArrayList<>();
    private List<Bloqueo> bloqueos = new ArrayList<>();

    /** Firmantes de las actas del cierre: presidente y secretario del Tribunal del proceso. */
    private String presidenteTribunal;
    private String secretarioTribunal;
    /** Falta el presidente o el secretario del Tribunal, o hay más de uno: bloquea el cierre. */
    private boolean faltanFirmantes;
    /** Base reglamentaria escrita al cerrar; se imprime en las actas. */
    private String baseReglamentaria;
    /** Actas vigentes del cierre (null si no se han generado o se dieron de baja al reabrir). */
    private Integer documentoResultadosId;
    private Integer documentoProclamacionId;
    /** Escaneados firmados de esas mismas actas; null mientras no se carguen. */
    private Integer documentoResultadosFirmadaId;
    private Integer documentoProclamacionFirmadaId;

    public boolean isEmpate() {
        return !listasEmpatadas.isEmpty();
    }

    public boolean isActasDisponibles() {
        return documentoResultadosId != null && documentoProclamacionId != null;
    }

    public boolean isPuedeCerrar() {
        return bloqueos.isEmpty();
    }

    /** Lista que se proclamaría (o se proclamó): la resuelta por el Tribunal o la más votada sin empate. */
    public ListaCierreDTO getListaProclamada() {
        if (listaProclamadaId != null) {
            for (ListaCierreDTO lista : listas) {
                if (listaProclamadaId.equals(lista.getListaId())) {
                    return lista;
                }
            }
        }
        if (!isEmpate() && !listas.isEmpty() && listas.get(0).getVotos() > 0) {
            return listas.get(0);
        }
        return null;
    }

    public List<MesaCierreDTO> getMesasPendientesDetalle() {
        return mesas.stream().filter(m -> !m.isJustificada()).toList();
    }

    public List<MesaCierreDTO> getMesasNoComputadasDetalle() {
        return mesas.stream().filter(MesaCierreDTO::isJustificada).toList();
    }

    /** Con acta validada o justificadas: ya no impiden cerrar. */
    public long getMesasResueltas() {
        return mesasOficiales + mesasNoComputadas;
    }

    public int getPorcentajeResueltas() {
        return totalMesas <= 0 ? 0 : (int) (getMesasResueltas() * 100 / totalMesas);
    }

    /** Escaneados firmados ya cargados, de las dos actas del cierre. */
    public int getActasFirmadas() {
        return (documentoResultadosFirmadaId != null ? 1 : 0) + (documentoProclamacionFirmadaId != null ? 1 : 0);
    }

    public int getPorcentajeOficiales() {
        return totalMesas <= 0 ? 0 : (int) Math.round(mesasOficiales * 100.0 / totalMesas);
    }
}
