package ec.com.antenasur.service.tec;

import java.util.ArrayList;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.enums.EstadoProceso;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.service.AbstractService;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.exception.NegocioException;

@Stateless
public class ProcesoElectoralService extends AbstractService<ProcesoElectoral, Integer, ProcesoElectoralFacade> {

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private CategoriaVotoService categoriaVotoService;

    @Inject
    private CierreProcesoService cierreProcesoService;

    @Override
    protected ProcesoElectoralFacade getFacade() {
        return procesoElectoralFacade;
    }

    public ProcesoElectoral getActivo() {
        return procesoElectoralFacade.getActivo();
    }

    /** El proceso activo está cerrado por el Tribunal: sus datos están en solo lectura. */
    public boolean isActivoCerrado() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        return activo != null && activo.isProcesoCerrado();
    }

    /**
     * Regla única de solo lectura: con el proceso activo cerrado, nada que modifique sus datos
     * (escrutinio, actas, JRV, padrón, mesas, listas, candidatos, QR, App) puede ejecutarse.
     */
    public void exigirAbierto() {
        exigirAbierto(procesoElectoralFacade.getActivo());
    }

    /** La misma regla para un proceso concreto, sea o no el activo (cronograma). */
    public void exigirAbierto(ProcesoElectoral proceso) {
        if (proceso != null && proceso.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("proceso.cerrado.soloLectura",
                    formatearFecha(proceso.getFechaCierre())));
        }
    }

    /**
     * Con el proceso activo En preparación solo se configura: padrón, listas, candidatos, juntas y
     * escrutinio esperan a la convocatoria ({@link EstadoProcesoService}).
     */
    public void exigirConvocado() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo != null && activo.getEstadoProceso() == EstadoProceso.EN_PREPARACION) {
            throw new NegocioException(Constantes.getMensaje("proceso.error.enPreparacion"));
        }
    }

    /**
     * Listas, candidatos, recintos y mesas son propios de cada proceso: solo se modifican en el proceso activo y
     * mientras no esté cerrado. Los de procesos anteriores quedan intactos, se hayan cerrado o no.
     */
    public void exigirEditable(Integer procesoId) {
        ProcesoElectoral proceso = procesoId != null ? procesoElectoralFacade.find(procesoId) : null;
        if (proceso == null || !Boolean.TRUE.equals(proceso.getActivo())) {
            throw new NegocioException(Constantes.getMensaje("proceso.anterior.soloLectura"));
        }
        exigirAbierto(proceso);
    }

    /** Proceso cerrado por el Tribunal; false si no existe. */
    public boolean isCerrado(Integer procesoId) {
        ProcesoElectoral proceso = procesoId != null ? procesoElectoralFacade.find(procesoId) : null;
        return proceso != null && proceso.isProcesoCerrado();
    }

    private String formatearFecha(java.util.Date fecha) {
        if (fecha == null) {
            return "";
        }
        java.text.SimpleDateFormat formato = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm");
        return formato.format(fecha);
    }

    public ProcesoElectoralDTO obtenerDTOPorId(Integer id) {
        return id == null ? null : ProcesoElectoralDTO.fromEntity(procesoElectoralFacade.find(id));
    }

    public ProcesoElectoralDTO getActivoDTO() {
        return ProcesoElectoralDTO.fromEntity(procesoElectoralFacade.getActivo());
    }

    public List<ProcesoElectoralDTO> listarDTOs() {
        List<ProcesoElectoralDTO> r = new ArrayList<>();
        List<ProcesoElectoral> all = procesoElectoralFacade.findAll();
        if (all == null) return r;
        for (ProcesoElectoral p : all) {
            r.add(ProcesoElectoralDTO.fromEntity(p));
        }
        return r;
    }

    /**
     * Persiste el proceso desde DTO. Si {@code activo=true}, desmarca todos
     * los demás antes de persistir éste — solo uno puede estar activo a la vez. Si el que deja de
     * ser el activo está cerrado, antes se asegura la copia fija de sus resultados.
     *
     * <p>El proceso activo no se desactiva solo: deja de serlo al activar otro, y únicamente si está
     * cerrado o En preparación. Uno En curso se cierra primero.
     */
    public ProcesoElectoralDTO guardarDesdeDTO(ProcesoElectoralDTO dto) {
        if (dto == null) return null;
        validarCambioDeActivo(dto);
        if (Boolean.TRUE.equals(dto.getActivo())) {
            for (ProcesoElectoral p : procesoElectoralFacade.findAll()) {
                if (Boolean.TRUE.equals(p.getActivo())
                        && (dto.getId() == null || !dto.getId().equals(p.getId()))) {
                    conservarResultados(p);
                    p.setActivo(false);
                    procesoElectoralFacade.edit(p);
                }
            }
        }
        if (dto.getId() == null) {
            // Empieza sin listas, candidatos, recintos ni mesas. Los dos últimos se pueden copiar de un
            // proceso anterior (CopiaRecintosService); el padrón siempre se conforma de nuevo.
            return ProcesoElectoralDTO.fromEntity(procesoElectoralFacade.create(dto.toEntity()));
        }
        ProcesoElectoral actual = procesoElectoralFacade.find(dto.getId());
        if (actual == null) return null;
        boolean cerrado = actual.isProcesoCerrado();
        actual.setNombre(dto.getNombre());
        actual.setDescripcion(dto.getDescripcion());
        actual.setFechaInicio(dto.getFechaInicio());
        actual.setFechaFin(dto.getFechaFin());
        actual.setActivo(dto.getActivo());
        ProcesoElectoral persistido = procesoElectoralFacade.edit(actual);
        // Cerrado: las categorías de voto quedan como se escrutaron.
        if (Boolean.TRUE.equals(persistido.getActivo()) && !cerrado) {
            categoriaVotoService.sincronizarListasVigentes(persistido);
        }
        return ProcesoElectoralDTO.fromEntity(persistido);
    }

    /** Antes de cambiar nada: NegocioException no revierte la transacción. */
    private void validarCambioDeActivo(ProcesoElectoralDTO dto) {
        for (ProcesoElectoral p : procesoElectoralFacade.findAll()) {
            if (!Boolean.TRUE.equals(p.getActivo())) {
                continue;
            }
            boolean esElMismo = p.getId().equals(dto.getId());
            if (esElMismo && !Boolean.TRUE.equals(dto.getActivo())) {
                throw new NegocioException(Constantes.getMensaje("proceso.error.desactivar"));
            }
            if (!esElMismo && Boolean.TRUE.equals(dto.getActivo())
                    && p.getEstadoProceso() == EstadoProceso.EN_CURSO) {
                throw new NegocioException(Constantes.getMensaje("proceso.error.actualEnCurso", p.getNombre()));
            }
        }
    }

    private void conservarResultados(ProcesoElectoral proceso) {
        if (proceso.isProcesoCerrado()) {
            cierreProcesoService.conservarResultados(proceso);
        }
    }

    /** Solo se elimina un proceso En preparación que no sea el activo y no tenga datos electorales. */
    public ProcesoElectoralDTO eliminarPorId(Integer id) {
        if (id == null) {
            return null;
        }
        ProcesoElectoral p = procesoElectoralFacade.find(id);
        if (p == null) {
            return null;
        }
        if (p.isProcesoCerrado()) {
            throw new NegocioException(Constantes.getMensaje("proceso.cerrado.noEliminar"));
        }
        if (Boolean.TRUE.equals(p.getActivo())) {
            throw new NegocioException(Constantes.getMensaje("proceso.error.eliminar.activo"));
        }
        if (p.getEstadoProceso() != EstadoProceso.EN_PREPARACION || procesoElectoralFacade.tieneDatosElectorales(id)) {
            throw new NegocioException(Constantes.getMensaje("proceso.error.eliminar.conDatos"));
        }
        return ProcesoElectoralDTO.fromEntity(procesoElectoralFacade.delete(p));
    }
}
