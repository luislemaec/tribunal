package ec.com.antenasur.service.tec;

import java.util.ArrayList;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.ProcesoElectoralDTO;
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
     * los demás antes de persistir éste — solo uno puede estar activo a la vez.
     */
    public ProcesoElectoralDTO guardarDesdeDTO(ProcesoElectoralDTO dto) {
        if (dto == null) return null;
        if (Boolean.TRUE.equals(dto.getActivo())) {
            for (ProcesoElectoral p : procesoElectoralFacade.findAll()) {
                if (Boolean.TRUE.equals(p.getActivo())
                        && (dto.getId() == null || !dto.getId().equals(p.getId()))) {
                    p.setActivo(false);
                    procesoElectoralFacade.edit(p);
                }
            }
        }
        if (dto.getId() == null) {
            ProcesoElectoral persistido = procesoElectoralFacade.create(dto.toEntity());
            if (Boolean.TRUE.equals(persistido.getActivo())) {
                categoriaVotoService.sincronizarListasVigentes(persistido);
            }
            return ProcesoElectoralDTO.fromEntity(persistido);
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
        return ProcesoElectoralDTO.fromEntity(procesoElectoralFacade.delete(p));
    }
}
