package ec.com.antenasur.service.tec;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import ec.com.antenasur.dto.CierreProcesoDTO;
import ec.com.antenasur.dto.CierreProcesoDTO.Bloqueo;
import ec.com.antenasur.dto.ListaCierreDTO;
import ec.com.antenasur.dto.MesaCierreDTO;
import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.enums.EstadoEscrutinio;
import ec.com.antenasur.model.tec.MesaNoComputada;

/**
 * Reglas del cierre del proceso, sin acceso a datos (se prueban en {@code ReglasCierreProcesoTest}):
 * <ul>
 * <li>Mesa oficial: CERRADA con acta física VALIDADA. Las demás deben estar justificadas por el
 * Tribunal como no computadas; si queda alguna pendiente, no se puede cerrar.</li>
 * <li>Mesa no computada: no suma votos; sus electores cuentan en el padrón, no en la participación.</li>
 * <li>Se proclama la lista más votada. Con empate en el primer lugar, el cierre se bloquea hasta que el
 * Tribunal registre cuál de las empatadas se proclama y cómo lo resolvió.</li>
 * </ul>
 */
public final class ReglasCierreProceso {

    private ReglasCierreProceso() {
    }

    /**
     * Completa {@code resultado} (que ya trae los datos del proceso y del cierre) con la verificación
     * de mesas, el ranking oficial, el empate y lo que impide cerrar.
     */
    public static CierreProcesoDTO evaluar(CierreProcesoDTO resultado, List<MesaPreliminarDTO> mesas,
            Map<Integer, MesaNoComputada> justificadas, List<ListaCierreDTO> listas) {
        clasificarMesas(resultado, mesas, justificadas);
        ordenarListas(resultado, listas);
        detectarEmpate(resultado);
        calcularBloqueos(resultado);
        return resultado;
    }

    private static void clasificarMesas(CierreProcesoDTO r, List<MesaPreliminarDTO> mesas,
            Map<Integer, MesaNoComputada> justificadas) {
        List<MesaCierreDTO> pendientes = new ArrayList<>();
        List<MesaCierreDTO> noComputadas = new ArrayList<>();
        for (MesaPreliminarDTO mesa : mesas == null ? List.<MesaPreliminarDTO>of() : mesas) {
            long empadronados = mesa.totalEmpadronados();
            r.setTotalMesas(r.getTotalMesas() + 1);
            r.setEmpadronados(r.getEmpadronados() + empadronados);
            if (mesa.oficial()) {
                r.setMesasOficiales(r.getMesasOficiales() + 1);
                r.setEmpadronadosComputados(r.getEmpadronadosComputados() + empadronados);
                continue;
            }
            MesaCierreDTO fila = new MesaCierreDTO();
            fila.setMesaId(mesa.mesaId());
            fila.setMesa(mesa.mesa());
            fila.setRecinto(mesa.recinto());
            fila.setParroquia(mesa.parroquia());
            fila.setCanton(mesa.canton());
            fila.setEstado(mesa.estado());
            fila.setCerradaSinValidar(mesa.estado() == EstadoEscrutinio.CERRADO);
            fila.setEmpadronados(empadronados);
            MesaNoComputada justificacion = justificadas == null ? null : justificadas.get(mesa.mesaId());
            if (justificacion != null) {
                fila.setJustificada(true);
                fila.setMotivo(justificacion.getMotivo());
                fila.setDetalle(justificacion.getDetalle());
                fila.setUsuario(justificacion.getUsuarioCrea());
                fila.setFecha(justificacion.getFechaCrea());
                noComputadas.add(fila);
            } else {
                pendientes.add(fila);
            }
        }
        r.setMesasPendientes(pendientes.size());
        r.setMesasNoComputadas(noComputadas.size());
        List<MesaCierreDTO> filas = new ArrayList<>(pendientes);
        filas.addAll(noComputadas);
        r.setMesas(filas);
    }

    private static void ordenarListas(CierreProcesoDTO r, List<ListaCierreDTO> listas) {
        List<ListaCierreDTO> ranking = new ArrayList<>(listas == null ? List.of() : listas);
        ranking.sort(Comparator.comparingLong(ListaCierreDTO::getVotos).reversed()
                .thenComparingInt(ListaCierreDTO::getOrden));
        long validos = ranking.stream().mapToLong(ListaCierreDTO::getVotos).sum();
        int posicion = 0;
        Long votosAnteriores = null;
        for (int i = 0; i < ranking.size(); i++) {
            ListaCierreDTO lista = ranking.get(i);
            if (votosAnteriores == null || lista.getVotos() != votosAnteriores) {
                posicion = i + 1;
                votosAnteriores = lista.getVotos();
            }
            lista.setPosicion(posicion);
            lista.setPorcentaje(validos <= 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(lista.getVotos()).multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(validos), 2, RoundingMode.HALF_UP));
        }
        r.setVotosValidos(validos);
        r.setListas(ranking);
    }

    private static void detectarEmpate(CierreProcesoDTO r) {
        List<ListaCierreDTO> ranking = r.getListas();
        List<ListaCierreDTO> empatadas = new ArrayList<>();
        if (ranking.size() > 1 && ranking.get(0).getVotos() > 0
                && ranking.get(1).getVotos() == ranking.get(0).getVotos()) {
            long maximo = ranking.get(0).getVotos();
            for (ListaCierreDTO lista : ranking) {
                if (lista.getVotos() == maximo) {
                    empatadas.add(lista);
                }
            }
        }
        r.setListasEmpatadas(empatadas);
        if (r.isCerrado()) {
            return;
        }
        // Abierto: una resolución guardada solo vale si sigue habiendo empate y elige una de las empatadas.
        if (empatadas.isEmpty() || !esEmpatada(r, r.getListaProclamadaId())) {
            r.setListaProclamadaId(null);
            r.setResolucionEmpate(null);
        }
    }

    /** Candidatos de la lista proclamada como electos (dignidad, nombre, iglesia), en el orden recibido. */
    public static List<ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto> electos(
            List<ec.com.antenasur.model.tec.Candidato> candidatos) {
        List<ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto> electos = new ArrayList<>();
        for (ec.com.antenasur.model.tec.Candidato c : candidatos == null
                ? List.<ec.com.antenasur.model.tec.Candidato>of() : candidatos) {
            var ip = c.getIglesiaPersona();
            electos.add(new ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto(
                    c.getCargo() != null ? c.getCargo().getNombre() : "",
                    ip != null && ip.getPersona() != null
                            ? nombrePersona(ip.getPersona().getNombres(), ip.getPersona().getApellidos()) : "",
                    ip != null && ip.getIglesia() != null ? ip.getIglesia().getNombre() : ""));
        }
        return electos;
    }

    /** Nombre para actas y página pública: nombres y, si no los repite ya, apellidos. */
    public static String nombrePersona(String nombres, String apellidos) {
        String n = nombres == null ? "" : nombres.trim();
        String a = apellidos == null ? "" : apellidos.trim();
        if (a.isEmpty() || n.toUpperCase(java.util.Locale.ROOT).contains(a.toUpperCase(java.util.Locale.ROOT))) {
            return n;
        }
        return (n + " " + a).trim();
    }

    /** La lista pertenece a las empatadas en el primer lugar. */
    public static boolean esEmpatada(CierreProcesoDTO r, Integer listaId) {
        return listaId != null && r.getListasEmpatadas().stream().anyMatch(l -> listaId.equals(l.getListaId()));
    }

    private static void calcularBloqueos(CierreProcesoDTO r) {
        List<Bloqueo> bloqueos = new ArrayList<>();
        if (r.isCerrado()) {
            bloqueos.add(Bloqueo.PROCESO_CERRADO);
        } else {
            if (r.getMesasPendientes() > 0) {
                bloqueos.add(Bloqueo.MESAS_PENDIENTES);
            }
            if (r.getVotosValidos() <= 0) {
                bloqueos.add(Bloqueo.SIN_VOTOS);
            }
            if (r.isEmpate() && (r.getListaProclamadaId() == null || r.getResolucionEmpate() == null
                    || r.getResolucionEmpate().isBlank())) {
                bloqueos.add(Bloqueo.EMPATE_SIN_RESOLVER);
            }
            if (r.isFaltanFirmantes()) {
                bloqueos.add(Bloqueo.FIRMANTES_INCOMPLETOS);
            }
        }
        r.setBloqueos(bloqueos);
    }
}
