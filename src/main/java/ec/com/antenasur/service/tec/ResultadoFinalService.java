package ec.com.antenasur.service.tec;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.ActaCierreDatosDTO;
import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.ResultadoFinalDTO;
import ec.com.antenasur.dto.ResultadoFinalDTO.ListaFinal;
import ec.com.antenasur.facade.tec.CandidatoFacade;
import ec.com.antenasur.facade.tec.ListaFacade;
import ec.com.antenasur.facade.tec.ProcesoResultadoFinalFacade;
import ec.com.antenasur.model.tec.Lista;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.ProcesoResultadoFinal;

/**
 * Copia fija de los resultados de cada proceso. La guarda {@link CierreProcesoService} al cerrar, en
 * su misma transacción, y deja de ser vigente al reabrir.
 */
@Stateless
@RolesAllowed({ CierreProcesoService.ROL_ADMINISTRADOR, CierreProcesoService.ROL_TRIBUNAL })
public class ResultadoFinalService {

    @Inject
    private ProcesoResultadoFinalFacade resultadoFinalFacade;

    @Inject
    private ListaFacade listaFacade;

    @Inject
    private CandidatoFacade candidatoFacade;

    /** Guarda la copia si el proceso aún no tiene una vigente: volver a generar las actas no la cambia. */
    public void guardarSiFalta(ProcesoElectoral proceso, ActaCierreDatosDTO datos, String usuario) {
        if (resultadoFinalFacade.buscarVigente(proceso.getId()) != null) {
            return;
        }
        ProcesoResultadoFinal copia = new ProcesoResultadoFinal();
        copia.setProcesoId(proceso.getId());
        copia.setDatos(ResultadoFinalJson.escribir(armar(proceso, datos)));
        copia.setSha256(ResultadoFinalJson.huella(copia.getDatos()));
        copia.setUsuarioCrea(usuario);
        copia.setFechaCrea(new Date());
        resultadoFinalFacade.create(copia);
    }

    /** Al reabrir: la copia se conserva, pero deja de ser la vigente. */
    public void darDeBaja(Integer procesoId, String usuario) {
        ProcesoResultadoFinal copia = resultadoFinalFacade.buscarVigente(procesoId);
        if (copia != null) {
            copia.setEstado(false);
            copia.setUsuarioActualiza(usuario);
            copia.setFechaActualiza(new Date());
            resultadoFinalFacade.edit(copia);
        }
    }

    /** Copia vigente del proceso; null si no tiene (cerrado antes de que existiera esta función). */
    public ResultadoFinalDTO buscar(Integer procesoId) {
        ProcesoResultadoFinal copia = resultadoFinalFacade.buscarVigente(procesoId);
        return copia == null ? null : ResultadoFinalJson.leer(copia);
    }

    /** Resultados a partir de los datos actuales del proceso. */
    public ResultadoFinalDTO armar(ProcesoElectoral proceso, ActaCierreDatosDTO datos) {
        CierreProcesoDTO estado = datos.getEstado();
        ResultadoFinalDTO r = new ResultadoFinalDTO();
        r.setProcesoId(proceso.getId());
        r.setProcesoNombre(proceso.getNombre());
        r.setFechaCierre(proceso.getFechaCierre());
        r.setUsuarioCierre(proceso.getUsuarioCierre());
        r.setPresidenteTribunal(estado.getPresidenteTribunal());
        r.setSecretarioTribunal(estado.getSecretarioTribunal());
        r.setResolucionEmpate(estado.getResolucionEmpate());
        r.setTotalMesas(estado.getTotalMesas());
        r.setMesasOficiales(estado.getMesasOficiales());
        r.setMesasNoComputadas(estado.getMesasNoComputadas());
        r.setEmpadronados(estado.getEmpadronados());
        r.setEmpadronadosComputados(estado.getEmpadronadosComputados());
        r.setVotosValidos(estado.getVotosValidos());
        r.setVotosBlancos(datos.getVotosBlancos());
        r.setVotosNulos(datos.getVotosNulos());
        r.setMesas(datos.getMesas());
        Integer proclamadaId = estado.getListaProclamada() != null ? estado.getListaProclamada().getListaId() : null;
        Set<Integer> incluidas = new HashSet<>();
        for (ListaCierreDTO fila : estado.getListas()) {
            Lista lista = listaFacade.buscarPorIdIncluyendoInactivas(fila.getListaId());
            ListaFinal item = lista(proceso, fila.getListaId(), fila.getNumero(), fila.getNombre(),
                    lista != null ? lista.getSlogan() : null);
            item.setVotos(fila.getVotos());
            item.setPorcentaje(fila.getPorcentaje());
            item.setPosicion(fila.getPosicion());
            item.setProclamada(fila.getListaId().equals(proclamadaId));
            incluidas.add(fila.getListaId());
            r.getListas().add(item);
        }
        // Listas inscritas que no tienen ninguna fila en las actas validadas.
        for (Lista lista : listaFacade.listarPorProceso(proceso.getId())) {
            if (incluidas.add(lista.getId())) {
                r.getListas().add(lista(proceso, lista.getId(), lista.getNumero(), lista.getNombre(), lista.getSlogan()));
            }
        }
        return r;
    }

    private ListaFinal lista(ProcesoElectoral proceso, Integer id, String numero, String nombre, String slogan) {
        ListaFinal item = new ListaFinal();
        item.setListaId(id);
        item.setNumero(numero);
        item.setNombre(nombre);
        item.setSlogan(slogan);
        item.setCandidatos(ReglasCierreProceso.electos(candidatoFacade.listarPorListaYProceso(id, proceso.getId())));
        return item;
    }
}
