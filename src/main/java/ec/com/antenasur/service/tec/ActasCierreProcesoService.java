package ec.com.antenasur.service.tec;

import java.io.IOException;
import java.nio.file.Path;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.ActaCierreDatosDTO;
import ec.com.antenasur.dto.ActaCierreDatosDTO.FilaMesa;
import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.MesaCierreDTO;
import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.exception.NegocioException;
import ec.com.antenasur.facade.tec.CandidatoFacade;
import ec.com.antenasur.facade.tec.DocumentoFacade;
import ec.com.antenasur.facade.tec.EscrutinioCabeceraFacade;
import ec.com.antenasur.facade.tec.EscrutinioFacade;
import ec.com.antenasur.facade.tec.TipoDocumentoFacade;
import ec.com.antenasur.facade.tec.TribunalFacade;
import ec.com.antenasur.itext.ActasCierreProcesoPdf;
import ec.com.antenasur.model.Persona;
import ec.com.antenasur.model.tec.Documentos;
import ec.com.antenasur.model.tec.ProcesoElectoral;
import ec.com.antenasur.model.tec.TipoDocumento;
import ec.com.antenasur.model.tec.Tribunal;
import ec.com.antenasur.util.CodigoDocumento;
import ec.com.antenasur.util.Constantes;
import ec.com.antenasur.util.RepositorioDocumentos;

/**
 * Actas del cierre del proceso: firmantes (presidente y secretario del Tribunal del proceso, uno de
 * cada uno), generación y registro del acta de resultados finales y del acta de proclamación al
 * cerrar, y baja de ambas al reabrir. Solo la usa {@link CierreProcesoService}, dentro de su
 * transacción: si falla la generación, el cierre no se confirma.
 */
@Stateless
@RolesAllowed({ CierreProcesoService.ROL_ADMINISTRADOR, CierreProcesoService.ROL_TRIBUNAL })
public class ActasCierreProcesoService {

    private static final String SUBDIRECTORIO = "actas-cierre-proceso";

    @Inject
    private TribunalFacade tribunalFacade;

    @Inject
    private CandidatoFacade candidatoFacade;

    @Inject
    private EscrutinioCabeceraFacade escrutinioCabeceraFacade;

    @Inject
    private EscrutinioFacade escrutinioFacade;

    @Inject
    private DocumentoFacade documentoFacade;

    @Inject
    private TipoDocumentoFacade tipoDocumentoFacade;

    /**
     * Completa los firmantes. Falta alguno (o hay más de un presidente o secretario del Tribunal
     * vigente en el proceso) → {@code faltanFirmantes}, que bloquea el cierre.
     */
    public void completarFirmantes(ProcesoElectoral proceso, CierreProcesoDTO estado) {
        List<String> presidentes = new ArrayList<>();
        List<String> secretarios = new ArrayList<>();
        for (Tribunal autoridad : tribunalFacade.getRegistrosActivosPorProceso(proceso)) {
            Integer cargo = autoridad.getCargo() != null ? autoridad.getCargo().getId() : null;
            String nombre = autoridad.getIglesiaPersona() != null ? nombre(autoridad.getIglesiaPersona().getPersona()) : "";
            if (nombre.isEmpty() || cargo == null) {
                continue;
            }
            if (cargo == ActaActualizacionMiembrosService.CARGO_PRESIDENTE_TRIBUNAL) {
                presidentes.add(nombre);
            } else if (cargo == ActaActualizacionMiembrosService.CARGO_SECRETARIO_TRIBUNAL) {
                secretarios.add(nombre);
            }
        }
        estado.setPresidenteTribunal(presidentes.size() == 1 ? presidentes.get(0) : null);
        estado.setSecretarioTribunal(secretarios.size() == 1 ? secretarios.get(0) : null);
        estado.setFaltanFirmantes(presidentes.size() != 1 || secretarios.size() != 1);
    }

    /** Ids de las actas vigentes del proceso (null si no existen o el archivo ya no está). */
    public void completarDocumentos(ProcesoElectoral proceso, CierreProcesoDTO estado) {
        estado.setDocumentoResultadosId(idVigente(proceso.getId(), Constantes.TIPO_ACTA_RESULTADOS_FINALES));
        estado.setDocumentoProclamacionId(idVigente(proceso.getId(), Constantes.TIPO_ACTA_PROCLAMACION));
        estado.setDocumentoResultadosFirmadaId(idFirmada(proceso.getId(), Constantes.TIPO_ACTA_RESULTADOS_FINALES));
        estado.setDocumentoProclamacionFirmadaId(idFirmada(proceso.getId(), Constantes.TIPO_ACTA_PROCLAMACION));
    }

    /** Tipo documental del escaneado firmado de un acta del cierre; null si no es un acta generada. */
    static String tipoFirmado(String tipoGenerado) {
        if (Constantes.TIPO_ACTA_RESULTADOS_FINALES.equalsIgnoreCase(tipoGenerado)) {
            return Constantes.TIPO_ACTA_RESULTADOS_FINALES_FIRMADA;
        }
        return Constantes.TIPO_ACTA_PROCLAMACION.equalsIgnoreCase(tipoGenerado)
                ? Constantes.TIPO_ACTA_PROCLAMACION_FIRMADA : null;
    }

    /**
     * Registra el escaneado firmado del acta generada {@code actaId}, enlazado a ella. Si ya había uno
     * queda dado de baja (reemplazo). Devuelve el tipo del acta firmada, para la bitácora.
     */
    public String registrarFirmada(ProcesoElectoral proceso, Integer actaId, String nombreArchivo, byte[] contenido,
            String usuario) {
        Documentos acta = documentoVigente(proceso.getId(), actaId);
        String tipo = acta != null ? tipoFirmado(acta.getTipoDocumento().getNombre()) : null;
        if (tipo == null) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.actaNoDisponible"));
        }
        String error = ValidadorPdfFirmado.error(nombreArchivo, contenido);
        if (error != null) {
            throw new NegocioException(Constantes.getMensaje(error));
        }
        darDeBaja(proceso.getId(), List.of(tipo), usuario);
        String sello = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        String base = Constantes.TIPO_ACTA_PROCLAMACION_FIRMADA.equals(tipo)
                ? "acta-proclamacion-firmada-proceso-" : "acta-resultados-finales-firmada-proceso-";
        registrar(proceso, tipo, UUID.randomUUID().toString(), base + proceso.getId() + "-" + sello + ".pdf",
                contenido, usuario, acta, "cierre.error.cargarFirmada");
        return tipo;
    }

    /**
     * Genera y registra las dos actas del proceso ya cerrado ({@code estado} trae el ranking, las
     * mesas no computadas, los firmantes y la base reglamentaria). Da de baja las anteriores.
     */
    public void generar(ProcesoElectoral proceso, CierreProcesoDTO estado, String usuario) {
        if (estado.isFaltanFirmantes()) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.firmantes"));
        }
        darDeBaja(proceso.getId(), usuario);
        ActaCierreDatosDTO datos = armarDatos(proceso, estado);
        String sello = new SimpleDateFormat("yyyyMMdd-HHmmss").format(datos.getFechaGeneracion());

        String codigoResultados = CodigoDocumento.generar(CodigoDocumento.PREFIJO_ACTA_RESULTADOS_FINALES);
        registrar(proceso, Constantes.TIPO_ACTA_RESULTADOS_FINALES, codigoResultados,
                "acta-resultados-finales-proceso-" + proceso.getId() + "-" + sello + ".pdf",
                ActasCierreProcesoPdf.generarResultadosFinales(datos, codigoResultados), usuario, null,
                "cierre.error.generarActas");

        String codigoProclamacion = CodigoDocumento.generar(CodigoDocumento.PREFIJO_ACTA_PROCLAMACION);
        registrar(proceso, Constantes.TIPO_ACTA_PROCLAMACION, codigoProclamacion,
                "acta-proclamacion-proceso-" + proceso.getId() + "-" + sello + ".pdf",
                ActasCierreProcesoPdf.generarProclamacion(datos, codigoProclamacion), usuario, null,
                "cierre.error.generarActas");
    }

    /**
     * Al reabrir o volver a generar: las actas y sus escaneados firmados dejan de estar vigentes (el
     * registro y el archivo se conservan).
     */
    public void darDeBaja(Integer procesoId, String usuario) {
        darDeBaja(procesoId, List.of(Constantes.TIPO_ACTA_RESULTADOS_FINALES_FIRMADA,
                Constantes.TIPO_ACTA_PROCLAMACION_FIRMADA, Constantes.TIPO_ACTA_RESULTADOS_FINALES,
                Constantes.TIPO_ACTA_PROCLAMACION), usuario);
    }

    private void darDeBaja(Integer procesoId, List<String> tipos, String usuario) {
        for (String tipoNombre : tipos) {
            TipoDocumento tipo = tipoDocumentoFacade.buscarActivoPorNombre(tipoNombre);
            if (tipo == null) {
                continue;
            }
            List<Documentos> vigentes = documentoFacade.getDocumentosPorEntidadYTipoDoc(procesoId, tipo.getId());
            for (Documentos documento : vigentes == null ? List.<Documentos>of() : vigentes) {
                documento.setEstado(false);
                documento.setUsuarioActualiza(usuario);
                documento.setFechaActualiza(new Date());
                documentoFacade.edit(documento);
            }
        }
    }

    /** Documento vigente de un acta del cierre del proceso (generada o firmada); null si no corresponde a este proceso. */
    public Documentos documentoVigente(Integer procesoId, Integer documentoId) {
        if (procesoId == null || documentoId == null) {
            return null;
        }
        Documentos documento = documentoFacade.find(documentoId);
        if (documento == null || !Boolean.TRUE.equals(documento.getEstado())
                || !procesoId.equals(documento.getEntidadId()) || documento.getTipoDocumento() == null) {
            return null;
        }
        String tipo = documento.getTipoDocumento().getNombre();
        boolean esActaCierre = tipoFirmado(tipo) != null
                || Constantes.TIPO_ACTA_RESULTADOS_FINALES_FIRMADA.equalsIgnoreCase(tipo)
                || Constantes.TIPO_ACTA_PROCLAMACION_FIRMADA.equalsIgnoreCase(tipo);
        return esActaCierre ? documento : null;
    }

    // ------------------------------------------------------------------ interno

    /** Datos de las actas y de la copia fija de resultados ({@link ResultadoFinalService}). */
    public ActaCierreDatosDTO armarDatos(ProcesoElectoral proceso, CierreProcesoDTO estado) {
        ActaCierreDatosDTO datos = new ActaCierreDatosDTO();
        datos.setEstado(estado);
        datos.setFechaGeneracion(new Date());

        // Votos oficiales por mesa: [válidos, blancos, nulos].
        Map<Integer, long[]> votos = new HashMap<>();
        for (Object[] fila : escrutinioFacade.obtenerVotosPublicosPorMesaYCategoria(proceso.getId())) {
            String clase = EscrutinioService.clasificarCategoriaPublica((String) fila[2], (String) fila[3]);
            int indice = EscrutinioService.CLASE_LISTA.equals(clase) ? 0
                    : EscrutinioService.CLASE_BLANCOS.equals(clase) ? 1
                    : EscrutinioService.CLASE_NULOS.equals(clase) ? 2 : -1;
            if (indice >= 0) {
                votos.computeIfAbsent((Integer) fila[0], k -> new long[3])[indice] += ((Number) fila[4]).longValue();
            }
        }
        Map<Integer, MesaCierreDTO> noComputadas = new HashMap<>();
        for (MesaCierreDTO mesa : estado.getMesasNoComputadasDetalle()) {
            noComputadas.put(mesa.getMesaId(), mesa);
        }
        long blancos = 0L;
        long nulos = 0L;
        List<FilaMesa> filas = new ArrayList<>();
        for (MesaPreliminarDTO mesa : escrutinioCabeceraFacade.listarMesasPreliminares(proceso.getId())) {
            FilaMesa fila = new FilaMesa();
            fila.setMesaId(mesa.mesaId());
            fila.setCanton(mesa.canton());
            fila.setParroquia(mesa.parroquia());
            fila.setRecinto(mesa.recinto());
            fila.setMesa(mesa.mesa());
            fila.setEmpadronados(mesa.totalEmpadronados());
            fila.setComputada(mesa.oficial());
            if (mesa.oficial()) {
                long[] v = votos.getOrDefault(mesa.mesaId(), new long[3]);
                fila.setVotosValidos(v[0]);
                fila.setVotosBlancos(v[1]);
                fila.setVotosNulos(v[2]);
                blancos += v[1];
                nulos += v[2];
            } else {
                MesaCierreDTO justificada = noComputadas.get(mesa.mesaId());
                fila.setMotivoNoComputada(justificada != null ? justificada.getMotivo() : "");
            }
            filas.add(fila);
        }
        Collator collator = Collator.getInstance(Locale.forLanguageTag("es-EC"));
        Comparator<String> texto = Comparator.nullsLast(collator::compare);
        filas.sort(Comparator.comparing(FilaMesa::getCanton, texto)
                .thenComparing(FilaMesa::getParroquia, texto)
                .thenComparing(FilaMesa::getRecinto, texto)
                .thenComparing(FilaMesa::getMesa, Comparator.nullsLast(this::compararMesa)));
        datos.setMesas(filas);
        datos.setVotosBlancos(blancos);
        datos.setVotosNulos(nulos);

        ListaCierreDTO proclamada = estado.getListaProclamada();
        if (proclamada != null) {
            datos.setElectos(ReglasCierreProceso.electos(
                    candidatoFacade.listarPorListaYProceso(proclamada.getListaId(), proceso.getId())));
        }
        return datos;
    }

    /** Mesas con número («1», «10», «2») en orden numérico; las demás, alfabético. */
    private int compararMesa(String a, String b) {
        String na = a.replaceAll("\\D", "");
        String nb = b.replaceAll("\\D", "");
        if (!na.isEmpty() && !nb.isEmpty() && na.length() < 10 && nb.length() < 10) {
            int comparacion = Long.compare(Long.parseLong(na), Long.parseLong(nb));
            if (comparacion != 0) {
                return comparacion;
            }
        }
        return a.compareToIgnoreCase(b);
    }

    private void registrar(ProcesoElectoral proceso, String tipoNombre, String codigo, String nombreArchivo,
            byte[] contenido, String usuario, Documentos origen, String claveError) {
        TipoDocumento tipo = tipoDocumentoFacade.buscarActivoPorNombre(tipoNombre);
        if (tipo == null) {
            throw new NegocioException(Constantes.getMensaje("cierre.error.tipoActa", tipoNombre));
        }
        Path archivo = null;
        try {
            archivo = RepositorioDocumentos.escribirAtomico(SUBDIRECTORIO, nombreArchivo, contenido);
            Documentos documento = new Documentos(nombreArchivo.replaceFirst("(?i)\\.pdf$", ""),
                    RepositorioDocumentos.rutaRelativaParaPersistir(archivo), tipo, proceso.getId(), ".pdf",
                    "application/pdf", codigo);
            documento.setProceso(proceso);
            documento.setDocumentoOrigen(origen);
            documento.setHashSha256(RepositorioDocumentos.sha256(contenido));
            documento.setUsuarioCrea(usuario);
            documento.setFechaCrea(new Date());
            Documentos persistido = documentoFacade.create(documento);
            if (persistido == null || persistido.getId() == null) {
                throw new IllegalStateException("No se pudo registrar la metadata del acta " + tipoNombre);
            }
        } catch (IOException | RuntimeException e) {
            if (archivo != null) {
                RepositorioDocumentos.eliminarSilencioso(archivo);
            }
            if (e instanceof NegocioException negocio) {
                throw negocio;
            }
            throw new NegocioException(Constantes.getMensaje(claveError));
        }
    }

    /** Id del escaneado firmado del acta generada vigente; null si no se ha cargado o no hay archivo. */
    private Integer idFirmada(Integer procesoId, String tipoGenerado) {
        return idVigente(procesoId, tipoFirmado(tipoGenerado));
    }

    private Integer idVigente(Integer procesoId, String tipoNombre) {
        TipoDocumento tipo = tipoDocumentoFacade.buscarActivoPorNombre(tipoNombre);
        if (tipo == null) {
            return null;
        }
        List<Documentos> vigentes = documentoFacade.getDocumentosPorEntidadYTipoDoc(procesoId, tipo.getId());
        if (vigentes == null || vigentes.isEmpty()) {
            return null;
        }
        Documentos documento = vigentes.get(0);
        return RepositorioDocumentos.estaDisponible(documento.getPath()) ? documento.getId() : null;
    }

    /** Nombre para el acta: nombres y, si no los repite ya, apellidos. */
    private String nombre(Persona persona) {
        if (persona == null) {
            return "";
        }
        return ReglasCierreProceso.nombrePersona(persona.getNombres(), persona.getApellidos());
    }
}
