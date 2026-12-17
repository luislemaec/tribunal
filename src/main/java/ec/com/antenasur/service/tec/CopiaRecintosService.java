package ec.com.antenasur.service.tec;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.annotation.security.DeclareRoles;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.CopiaRecintosDTO;
import ec.com.antenasur.dto.OrigenRecintosDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.GestionPadronFacade;
import ec.com.antenasur.facade.tec.MesaFacade;
import ec.com.antenasur.facade.tec.ProcesoElectoralFacade;
import ec.com.antenasur.facade.tec.RecintoFacade;
import ec.com.antenasur.model.tec.Mesa;
import ec.com.antenasur.model.tec.Proceso;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.Recinto;
import ec.com.antenasur.util.Constantes;

/**
 * Copia los recintos y las mesas de otro proceso al proceso activo, para no registrarlos de nuevo al
 * iniciarlo. Solo copia el lugar: nombre y parroquia del recinto, y nombre de la mesa. El padrón, la JRV,
 * el escrutinio y los documentos no se copian: una iglesia puede cambiar de recinto y de mesa en cada
 * proceso. Se puede repetir: lo que el proceso activo ya tiene no se duplica.
 */
@Stateless
@DeclareRoles({ CopiaRecintosService.ROL_ADMINISTRADOR, CopiaRecintosService.ROL_TRIBUNAL })
@RolesAllowed({ CopiaRecintosService.ROL_ADMINISTRADOR, CopiaRecintosService.ROL_TRIBUNAL })
public class CopiaRecintosService {

    static final String ROL_ADMINISTRADOR = "SITEC-Administrador";
    static final String ROL_TRIBUNAL = "SITEC-Tribunal";

    @Inject
    private RecintoFacade recintoFacade;

    @Inject
    private MesaFacade mesaFacade;

    @Inject
    private ProcesoElectoralFacade procesoElectoralFacade;

    @Inject
    private GestionPadronFacade gestionPadronFacade;

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Inject
    private ProcesoService procesoService;

    /** Procesos de los que se puede copiar; vacío si no hay proceso activo o está cerrado. */
    public List<OrigenRecintosDTO> listarOrigenes() {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        return activo == null || activo.isProcesoCerrado() ? List.of()
                : recintoFacade.listarOrigenes(activo.getId());
    }

    public CopiaRecintosDTO copiar(Integer origenId, String ip) {
        ProcesoElectoral activo = procesoElectoralFacade.getActivo();
        if (activo == null) {
            throw new NegocioException(Constantes.getMensaje("recintos.copia.sin.activo"));
        }
        // Dos copias a la vez (doble clic u otro usuario) esperan turno: la segunda ya no duplica.
        gestionPadronFacade.bloquearProceso(activo.getId());
        procesoElectoralService.exigirEditable(activo.getId());
        ProcesoElectoral origen = origenId != null ? procesoElectoralFacade.find(origenId) : null;
        if (origen == null || origen.getId().equals(activo.getId())) {
            throw new NegocioException(Constantes.getMensaje("recintos.copia.origen.requerido"));
        }

        Map<String, Deque<Recinto>> existentes = new HashMap<>();
        for (Recinto r : recintoFacade.listarDelProceso(activo.getId())) {
            existentes.computeIfAbsent(clave(r), k -> new ArrayDeque<>()).add(r);
        }
        Map<String, Deque<Mesa>> mesasExistentes = new HashMap<>();
        for (Mesa m : mesaFacade.listarActivasConUbicacion(activo.getId())) {
            mesasExistentes.computeIfAbsent(clave(m, m.getRecinto()), k -> new ArrayDeque<>()).add(m);
        }

        int recintos = 0;
        int repetidos = 0;
        Map<Integer, Recinto> destino = new HashMap<>();
        for (Recinto r : recintoFacade.listarDelProceso(origen.getId())) {
            Deque<Recinto> iguales = existentes.get(clave(r));
            Recinto igual = iguales != null ? iguales.poll() : null;
            if (igual == null) {
                Recinto nuevo = new Recinto();
                nuevo.setNombre(r.getNombre());
                nuevo.setUbicacion(r.getUbicacion());
                nuevo.setProcesoId(activo.getId());
                igual = recintoFacade.guardarCopia(nuevo, r.getFechaCrea());
                recintos++;
            } else {
                repetidos++;
            }
            destino.put(r.getId(), igual);
        }

        int mesas = 0;
        int mesasRepetidas = 0;
        for (Mesa m : mesaFacade.listarActivasConUbicacion(origen.getId())) {
            Recinto recinto = destino.get(m.getRecinto().getId());
            if (recinto == null) {
                continue; // su recinto no está vigente en el proceso de origen
            }
            Deque<Mesa> iguales = mesasExistentes.get(clave(m, recinto));
            if (iguales != null && iguales.poll() != null) {
                mesasRepetidas++;
                continue;
            }
            // Sin responsable, votos, estado ni observación: son del escrutinio del otro proceso.
            Mesa nueva = new Mesa(recinto, m.getUbicacion());
            nueva.setNombre(m.getNombre());
            nueva.setProcesoId(activo.getId());
            recintoFacade.guardarCopia(nueva, m.getFechaCrea());
            mesas++;
        }

        CopiaRecintosDTO resultado = new CopiaRecintosDTO(origen.getNombre(), recintos, mesas, repetidos,
                mesasRepetidas);
        if (recintos + mesas > 0) {
            registrarBitacora(resultado, activo.getNombre(), ip);
        }
        return resultado;
    }

    private static String clave(Recinto r) {
        return normalizar(r.getNombre()) + "|" + (r.getUbicacion() != null ? r.getUbicacion().getId() : "");
    }

    private static String clave(Mesa m, Recinto recinto) {
        return recinto.getId() + "|" + normalizar(m.getNombre());
    }

    private static String normalizar(String nombre) {
        return nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Una sola entrada por copia (CatalogoActividades: «Copió recintos y mesas de otro proceso»). */
    private void registrarBitacora(CopiaRecintosDTO r, String destino, String ip) {
        String texto = ("COPIA_RECINTOS_MESAS | MÓDULO: RECINTOS Y MESAS; RESULTADO: EXITOSO; DETALLE: Recintos: "
                + r.recintos() + "; Mesas: " + r.mesas() + "; Desde: " + r.procesoOrigen() + "; Hacia: " + destino)
                .replaceAll("[\\r\\n\\t]+", " ");
        Proceso actividad = new Proceso(ip == null ? "" : ip);
        actividad.setActividad(texto.length() > 255 ? texto.substring(0, 255) : texto);
        procesoService.create(actividad);
    }
}
