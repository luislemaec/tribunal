package ec.com.antenasur.controller;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.annotation.PostConstruct;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import org.primefaces.PrimeFaces;

import ec.com.antenasur.bean.GeograpBean;
import ec.com.antenasur.bean.LoginBean;
import ec.com.antenasur.dto.CopiaRecintosDTO;
import ec.com.antenasur.dto.MesaDTO;
import ec.com.antenasur.dto.OrigenRecintosDTO;
import ec.com.antenasur.dto.ProcesoElectoralDTO;
import ec.com.antenasur.dto.RecintoDTO;
import ec.com.antenasur.dto.RecintoHistorialDTO;
import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.service.tec.CopiaRecintosService;
import ec.com.antenasur.service.tec.MesaService;
import ec.com.antenasur.service.tec.ProcesoElectoralService;
import ec.com.antenasur.service.tec.RecintoService;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

@Named
@ViewScoped
@Slf4j
public class RecintoController implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Integer OPCION_TODOS = 0;

    @Inject
    private LoginBean loginBean;

    @Inject
    private RecintoService recintoService;

    @Inject
    private MesaService mesaService;

    @Inject
    private CopiaRecintosService copiaRecintosService;

    @Inject
    private ProcesoElectoralService procesoElectoralService;

    @Inject
    private MesaController mesaController;

    @Inject
    private GeograpBean geograpBean;

    /**
     * Recinto en edición: modelo del diálogo de alta/modificación y objetivo de la
     * eliminación. No representa la fila resaltada de la tabla; esa vive en
     * {@code MesaController.recintoSeleccionado}, única fuente de verdad de la
     * selección, para que editar un recinto no mueva el resaltado ni al revés.
     */
    @Setter
    @Getter
    private RecintoDTO recintoSeleccionado;

    @Getter
    @Setter
    private Integer cantonEdicionId;

    @Getter
    private List<Geograp> parroquiasEdicion = new ArrayList<>();

    @Setter
    @Getter
    private List<Geograp> cantones, parroquias;

    @Setter
    @Getter
    private Geograp cantonSeleccionado, parroquiaSeleccionado;

    @Setter
    @Getter
    private List<RecintoDTO> listaRecintos, listaRecintosSeleccionados;

    private Integer indiceFilaEdicion;

    private RecintoDTO recintoFilaEdicion;

    @PostConstruct
    private void init() {
        try {
            cantonSeleccionado = new Geograp();
            parroquiaSeleccionado = new Geograp();
            this.listaRecintosSeleccionados = new ArrayList<>();
            this.cantones = geograpBean.getByFatherId(7);
            this.parroquias = new ArrayList<>();
            this.listaRecintos = new ArrayList<>();
            cargarCopia();
        } catch (Exception e) {
            log.error("ERROR AL INICIALIZAR OBJETOS", e);
        }
    }

    public void inicializaRecintoSeleccionado() {
        this.recintoSeleccionado = new RecintoDTO();
        this.parroquiaBloqueadaPorUso = false;
        if (parroquiaSeleccionado != null && parroquiaSeleccionado.getId() != null
                && !OPCION_TODOS.equals(parroquiaSeleccionado.getId())) {
            this.recintoSeleccionado.setUbicacionId(parroquiaSeleccionado.getId());
        }
    }

    public void nuevaRecinto() {
        indiceFilaEdicion = null;
        recintoFilaEdicion = null;
        inicializaRecintoSeleccionado();
        cantonEdicionId = cantonSeleccionado == null || OPCION_TODOS.equals(cantonSeleccionado.getId())
                ? null : cantonSeleccionado.getId();
        cargarParroquiasEdicion();
    }

    public void cambiarCantonEdicion() {
        recintoSeleccionado.setUbicacionId(null);
        cargarParroquiasEdicion();
    }

    private void cargarParroquiasEdicion() {
        parroquiasEdicion = cantonEdicionId == null ? new ArrayList<>()
                : new ArrayList<>(geograpBean.getByFatherId(cantonEdicionId));
    }

    public void eliminarRecinto(RecintoDTO recinto) {
        recintoSeleccionado = recinto;
        eliminarRecintoSeleccionado();
    }

    public void cambiarCanton() {
        liberarContextoRecintoMesa();
        parroquiaSeleccionado = new Geograp();
        obtieneParroquias();
    }

    public void cambiarParroquia() {
        liberarContextoRecintoMesa();
        obtieneRecintosPorParroquia();
    }

    public boolean existeRecintosSeleccionados() {
        return this.listaRecintosSeleccionados != null && !this.listaRecintosSeleccionados.isEmpty();
    }

    public String getMensajeBotonEliminar() {
        if (existeRecintosSeleccionados()) {
            int size = this.listaRecintosSeleccionados.size();
            return size > 1
                    ? JsfUtil.getMessage("recintos.boton.eliminar.seleccionados", size)
                    : JsfUtil.getMessage("recintos.boton.eliminar.uno");
        }
        return JsfUtil.getMessage("recintos.boton.eliminar");
    }

    public void eliminarRecintoSeleccionado() {
        if (recintoSeleccionado != null && recintoSeleccionado.getId() != null) {
            if (tieneMesasAsociadas(recintoSeleccionado)) {
                JsfUtil.addWarningMessageFromBundle("recintos.mensaje.eliminar.con.mesas");
                PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
                return;
            }
            Integer recintoEliminadoId = recintoSeleccionado.getId();
            try {
                recintoService.eliminarPorId(recintoEliminadoId);
            } catch (ec.com.antenasur.exception.NegocioException e) {
                // Proceso cerrado o recinto de otro proceso.
                JsfUtil.addWarningMessage(e.getMessage());
                PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
                return;
            }
            if (mesaController.getRecintoSeleccionado() != null
                    && recintoEliminadoId.equals(mesaController.getRecintoSeleccionado().getId())) {
                mesaController.liberarRecintoSeleccionado();
            }
        }
        JsfUtil.addInfoMessageFromBundle("recintos.mensaje.eliminar.exito");
        recargarListaRecintosActual();
        PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
    }

    public void obtieneParroquias() {
        if (cantonSeleccionado.getId() != null && OPCION_TODOS.equals(cantonSeleccionado.getId())) {
            parroquias = obtenerTodasParroquias();
            listaRecintos = recintoService.listarDTOs();
            if (listaRecintos != null && !listaRecintos.isEmpty()) {
                JsfUtil.addInfoMessageFromBundle("recintos.mensaje.registros.encontrados", listaRecintos.size());
            }
            return;
        }
        if (cantonSeleccionado.getId() != null) {
            cantonSeleccionado = geograpBean.getById(cantonSeleccionado.getId());
            parroquias = geograpBean.getByFatherId(cantonSeleccionado.getId());
            listaRecintos = recintoService.listarDTOsPorParroquias(parroquias);
            if (listaRecintos != null && !listaRecintos.isEmpty()) {
                JsfUtil.addInfoMessageFromBundle("recintos.mensaje.registros.encontrados", listaRecintos.size());
            }
        } else {
            if (parroquias != null) {
                parroquias.clear();
            }
            recintoSeleccionado = null;
            listaRecintos.clear();
        }
    }

    public void obtieneRecintosPorParroquia() {
        if (parroquiaSeleccionado.getId() != null && OPCION_TODOS.equals(parroquiaSeleccionado.getId())) {
            List<Geograp> parroquiasFiltro = obtenerParroquiasFiltroActual();
            listaRecintos = parroquiasFiltro.isEmpty()
                    ? recintoService.listarDTOs()
                    : recintoService.listarDTOsPorParroquias(parroquiasFiltro);
            if (listaRecintos != null && !listaRecintos.isEmpty()) {
                JsfUtil.addInfoMessageFromBundle("recintos.mensaje.registros.encontrados", listaRecintos.size());
            }
            return;
        }
        if (parroquiaSeleccionado.getId() != null) {
            parroquiaSeleccionado = geograpBean.getById(parroquiaSeleccionado.getId());
            List<Geograp> parroquiasTmp = new ArrayList<>();
            parroquiasTmp.add(parroquiaSeleccionado);
            listaRecintos = recintoService.listarDTOsPorParroquias(parroquiasTmp);
            if (listaRecintos != null && !listaRecintos.isEmpty()) {
                JsfUtil.addInfoMessageFromBundle("recintos.mensaje.registros.encontrados", listaRecintos.size());
            }
        } else {
            recintoSeleccionado = new RecintoDTO();
            listaRecintos.clear();
        }
    }

    public void guardarRecintoSeleccionado() {
        try {
            if (recintoSeleccionado == null) {
                FacesContext.getCurrentInstance().validationFailed();
                return;
            }
            boolean esEdicion = recintoSeleccionado.getId() != null;
            RecintoDTO persistido = recintoService.guardarDesdeDTO(recintoSeleccionado);
            if (persistido != null) {
                JsfUtil.addSuccessMessageFromBundle(esEdicion
                        ? "recintos.mensaje.actualizar.exito"
                        : "recintos.mensaje.guardar.exito");
                boolean recintoPermaneceSeleccionado = mesaController.getRecintoSeleccionado() != null
                        && persistido.getId().equals(mesaController.getRecintoSeleccionado().getId());
                if (esEdicion) {
                    RecintoDTO filaActualizada = actualizarObjetoFila(persistido);
                    recintoSeleccionado = filaActualizada;
                    if (recintoPermaneceSeleccionado) {
                        mesaController.setRecintoSeleccionado(filaActualizada);
                    }
                    actualizarFilaEditada();
                    if (recintoPermaneceSeleccionado) {
                        PrimeFaces.current().ajax().update("frmRecintos:tabsRecintos:infoRecintoSeleccionado");
                    }
                } else {
                    recintoSeleccionado = persistido;
                    recargarListaRecintosActual();
                    PrimeFaces.current().ajax().update(
                            "frmRecintos:tabsRecintos:tblRecintos",
                            "frmRecintos:resumenRecintos");
                }
            } else {
                JsfUtil.addErrorMessageFromBundle("recintos.mensaje.parroquia.requerida");
                FacesContext.getCurrentInstance().validationFailed();
                PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
                return;
            }
        } catch (ec.com.antenasur.exception.NegocioException e) {
            // Regla del servicio, p. ej. cambiar la parroquia de un recinto en uso.
            JsfUtil.addWarningMessage(e.getMessage());
            FacesContext.getCurrentInstance().validationFailed();
            PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
            return;
        } catch (Exception e) {
            log.error("ERROR AL GUARDAR RECINTO", e);
            JsfUtil.addErrorMessageFromBundle("recintos.mensaje.error");
            FacesContext.getCurrentInstance().validationFailed();
            PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
            return;
        }
        PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
    }

    public void eliminarRecintosSeleccionados() {
        int eliminados = 0;
        int omitidos = 0;
        if (listaRecintosSeleccionados != null) {
            for (RecintoDTO item : listaRecintosSeleccionados) {
                if (tieneMesasAsociadas(item)) {
                    omitidos++;
                    continue;
                }
                if (item.getId() != null && recintoService.eliminarPorId(item.getId()) != null) {
                    eliminados++;
                }
            }
        }
        listaRecintosSeleccionados = new ArrayList<>();
        JsfUtil.addInfoMessageFromBundle("recintos.mensaje.eliminados", eliminados);
        if (omitidos > 0) {
            JsfUtil.addWarningMessageFromBundle("recintos.mensaje.eliminar.con.mesas.multiple", omitidos);
        }
        recargarListaRecintosActual();
        PrimeFaces.current().ajax().update(JsfUtil.GROWL_MESSAGES);
    }

    public void cagraDatosRecintoSeleccionado() {
        try {
            if (recintoSeleccionado != null && recintoSeleccionado.getId() != null
                    && recintoSeleccionado.getUbicacionId() != null) {
                Geograp parroquia = geograpBean.getById(recintoSeleccionado.getUbicacionId());
                if (parroquia != null && parroquia.getGeograp() != null) {
                    this.parroquiaSeleccionado = parroquia;
                    this.cantonSeleccionado = parroquia.getGeograp();
                    this.parroquias = geograpBean.getByFatherId(cantonSeleccionado.getId());
                }
            }
        } catch (Exception e) {
        }
    }

    public void prepararEdicion(RecintoDTO recinto, Integer indiceFila) {
        this.recintoFilaEdicion = recinto;
        this.recintoSeleccionado = copiarRecinto(recinto);
        this.indiceFilaEdicion = indiceFila;
        this.cantonEdicionId = recinto == null ? null : recinto.getCantonId();
        this.parroquiaBloqueadaPorUso = recinto != null && recintoService.recintoEnUsoProcesoActivo(recinto.getId());
        cargarParroquiasEdicion();
    }

    /**
     * El recinto en edición tiene padrón, JRV o escrutinio en el proceso activo: el diálogo bloquea
     * cantón y parroquia (el servicio lo valida igualmente al guardar). Solo aplica a una edición.
     */
    @Getter
    private boolean parroquiaBloqueadaPorUso;

    private void liberarContextoRecintoMesa() {
        this.recintoSeleccionado = null;
        this.listaRecintosSeleccionados = new ArrayList<>();
        mesaController.liberarRecintoSeleccionado();
    }

    private void recargarListaRecintosActual() {
        if (parroquiaSeleccionado != null && parroquiaSeleccionado.getId() != null
                && OPCION_TODOS.equals(parroquiaSeleccionado.getId())) {
            List<Geograp> parroquiasFiltro = obtenerParroquiasFiltroActual();
            listaRecintos = parroquiasFiltro.isEmpty()
                    ? recintoService.listarDTOs()
                    : recintoService.listarDTOsPorParroquias(parroquiasFiltro);
            return;
        }
        if (parroquiaSeleccionado != null && parroquiaSeleccionado.getId() != null) {
            Geograp parroquia = geograpBean.getById(parroquiaSeleccionado.getId());
            if (parroquia != null) {
                List<Geograp> parroquiasTmp = new ArrayList<>();
                parroquiasTmp.add(parroquia);
                listaRecintos = recintoService.listarDTOsPorParroquias(parroquiasTmp);
                return;
            }
        }
        if (parroquias != null && !parroquias.isEmpty()) {
            listaRecintos = recintoService.listarDTOsPorParroquias(parroquias);
            return;
        }
        if (cantonSeleccionado != null && cantonSeleccionado.getId() != null
                && OPCION_TODOS.equals(cantonSeleccionado.getId())) {
            listaRecintos = recintoService.listarDTOs();
            return;
        }
        listaRecintos = new ArrayList<>();
    }

    private RecintoDTO actualizarObjetoFila(RecintoDTO persistido) {
        RecintoDTO destino = recintoFilaEdicion != null ? recintoFilaEdicion : persistido;
        copiarDatosRecinto(persistido, destino);
        return destino;
    }

    private void actualizarFilaEditada() {
        if (indiceFilaEdicion != null && indiceFilaEdicion >= 0) {
            String prefijoFila = "frmRecintos:tabsRecintos:tblRecintos:" + indiceFilaEdicion + ":";
            FacesContext.getCurrentInstance().getPartialViewContext().getRenderIds().add(
                    prefijoFila + "nombreRecintoFila");
            FacesContext.getCurrentInstance().getPartialViewContext().getRenderIds().add(
                    prefijoFila + "cantonRecintoFila");
            FacesContext.getCurrentInstance().getPartialViewContext().getRenderIds().add(
                    prefijoFila + "parroquiaRecintoFila");
        }
    }

    private RecintoDTO copiarRecinto(RecintoDTO origen) {
        if (origen == null) {
            return null;
        }
        RecintoDTO copia = new RecintoDTO();
        copiarDatosRecinto(origen, copia);
        return copia;
    }

    private void copiarDatosRecinto(RecintoDTO origen, RecintoDTO destino) {
        destino.setId(origen.getId());
        destino.setNombre(origen.getNombre());
        destino.setUbicacionId(origen.getUbicacionId());
        destino.setUbicacionNombre(origen.getUbicacionNombre());
        destino.setCantonId(origen.getCantonId());
        destino.setCantonNombre(origen.getCantonNombre());
        destino.setProvinciaId(origen.getProvinciaId());
        destino.setProvinciaNombre(origen.getProvinciaNombre());
        destino.setEstadoTarea(origen.getEstadoTarea());
        destino.setFechaCrea(origen.getFechaCrea());
    }

    /** Procesos de los que se pueden copiar recintos y mesas (se consulta al abrir la pantalla). */
    @Getter
    private List<OrigenRecintosDTO> origenesCopia = Collections.emptyList();

    @Getter
    @Setter
    private Integer origenCopiaId;

    /** Proceso dueño de lo que muestra la pantalla: el activo. */
    @Getter
    private ProcesoElectoralDTO procesoActivo;

    /** El proceso activo aún no tiene recintos: se ofrece la copia o el registro manual. */
    @Getter
    private boolean procesoSinRecintos;

    /** Sin proceso activo o con el activo cerrado no se ofrecen acciones; el EJB las rechaza igualmente. */
    @Getter
    private boolean soloLectura;

    /** Copiar es de Administrador y Tribunal; el EJB lo valida igualmente. */
    public boolean isPuedeCopiar() {
        return !soloLectura && isPuedeVerHistorial() && !origenesCopia.isEmpty();
    }

    public OrigenRecintosDTO getOrigenCopia() {
        return origenesCopia.stream().filter(o -> o.getProcesoId().equals(origenCopiaId)).findFirst().orElse(null);
    }

    private void cargarCopia() {
        procesoActivo = procesoElectoralService.getActivoDTO();
        soloLectura = procesoActivo == null || procesoElectoralService.isActivoCerrado();
        if (!isPuedeVerHistorial()) {
            return;
        }
        procesoSinRecintos = recintoService.activoSinRecintos();
        origenesCopia = copiaRecintosService.listarOrigenes();
        origenCopiaId = origenesCopia.isEmpty() ? null : origenesCopia.get(0).getProcesoId();
    }

    /** Copia los recintos y mesas del proceso elegido y muestra el resultado en la tabla. */
    public void copiarRecintos() {
        try {
            CopiaRecintosDTO r = copiaRecintosService.copiar(origenCopiaId, JsfUtil.getIPAddress());
            if (r.recintos() + r.mesas() == 0) {
                JsfUtil.addInfoMessageFromBundle("recintos.copia.sin.cambios", r.procesoOrigen());
            } else {
                JsfUtil.addSuccessMessageFromBundle("recintos.copia.exito", r.recintos(), r.mesas(),
                        r.procesoOrigen());
                if (r.recintosExistentes() + r.mesasExistentes() > 0) {
                    JsfUtil.addInfoMessageFromBundle("recintos.copia.existentes", r.recintosExistentes(),
                            r.mesasExistentes());
                }
            }
            liberarContextoRecintoMesa();
            cantonSeleccionado = new Geograp();
            cantonSeleccionado.setId(OPCION_TODOS);
            parroquiaSeleccionado = new Geograp();
            parroquias = obtenerTodasParroquias();
            listaRecintos = recintoService.listarDTOs();
            mesaController.actualizarTotalesPorRecinto();
            cargarCopia();
        } catch (ec.com.antenasur.exception.NegocioException e) {
            JsfUtil.addWarningMessage(e.getMessage());
            FacesContext.getCurrentInstance().validationFailed();
        } catch (Exception e) {
            log.error("ERROR AL COPIAR RECINTOS Y MESAS origen={}", origenCopiaId, e);
            JsfUtil.addErrorMessageFromBundle("recintos.copia.error");
            FacesContext.getCurrentInstance().validationFailed();
        }
    }

    /** Recinto cuyo historial se muestra en el diálogo. */
    @Getter
    private RecintoDTO recintoHistorial;

    @Getter
    private List<RecintoHistorialDTO> historialRecinto = Collections.emptyList();

    /** El historial de cambios lo consultan Administrador y Tribunal. */
    public boolean isPuedeVerHistorial() {
        return loginBean != null && loginBean.getRoles() != null
                && (loginBean.getRoles().contains("SITEC-Administrador")
                        || loginBean.getRoles().contains("SITEC-Tribunal"));
    }

    /**
     * Carga el historial de cambios del recinto (auditoría Envers existente) al abrir el diálogo.
     * El botón solo se muestra a los roles autorizados; el permiso se valida igualmente aquí y en
     * el EJB, para no depender solo de la vista.
     */
    public void verHistorialRecinto(RecintoDTO recinto) {
        historialRecinto = Collections.emptyList();
        recintoHistorial = recinto;
        if (!isPuedeVerHistorial() || recinto == null || recinto.getId() == null) {
            JsfUtil.addErrorMessageFromBundle("recintos.hist.no.permitido");
            FacesContext.getCurrentInstance().validationFailed();
            return;
        }
        try {
            historialRecinto = recintoService.obtenerHistorial(recinto.getId());
        } catch (Exception e) {
            log.error("Error al obtener historial del recinto id={}", recinto.getId(), e);
            JsfUtil.addErrorMessageFromBundle("recintos.hist.error");
            FacesContext.getCurrentInstance().validationFailed();
        }
    }

    public int getTotalRecintos() {
        return listaRecintos != null ? listaRecintos.size() : 0;
    }

    public int getTotalRecintosActivos() {
        return getTotalRecintos();
    }

    private boolean tieneMesasAsociadas(RecintoDTO recinto) {
        if (recinto == null || recinto.getId() == null) {
            return false;
        }
        List<RecintoDTO> recintos = new ArrayList<>();
        recintos.add(recinto);
        List<MesaDTO> mesas = mesaService.listarDTOsPorRecintos(toRecintoEntities(recintos));
        return mesas != null && !mesas.isEmpty();
    }

    private List<ec.com.antenasur.model.tec.Recinto> toRecintoEntities(List<RecintoDTO> dtos) {
        List<ec.com.antenasur.model.tec.Recinto> entidades = new ArrayList<>();
        if (dtos == null) {
            return entidades;
        }
        for (RecintoDTO dto : dtos) {
            ec.com.antenasur.model.tec.Recinto r = new ec.com.antenasur.model.tec.Recinto();
            r.setId(dto.getId());
            entidades.add(r);
        }
        return entidades;
    }

    private List<Geograp> obtenerParroquiasFiltroActual() {
        if (cantonSeleccionado != null && cantonSeleccionado.getId() != null
                && !OPCION_TODOS.equals(cantonSeleccionado.getId())) {
            return geograpBean.getByFatherId(cantonSeleccionado.getId());
        }
        return obtenerTodasParroquias();
    }

    private List<Geograp> obtenerTodasParroquias() {
        List<Geograp> resultado = new ArrayList<>();
        if (cantones == null) {
            return resultado;
        }
        for (Geograp canton : cantones) {
            if (canton != null && canton.getId() != null) {
                List<Geograp> parroquiasCanton = geograpBean.getByFatherId(canton.getId());
                if (parroquiasCanton != null) {
                    resultado.addAll(parroquiasCanton);
                }
            }
        }
        return resultado;
    }
}
