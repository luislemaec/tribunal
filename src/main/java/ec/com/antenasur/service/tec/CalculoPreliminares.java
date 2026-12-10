package ec.com.antenasur.service.tec;

import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import ec.com.antenasur.dto.FiltroPreliminaresDTO;
import ec.com.antenasur.dto.ListaPreliminarDTO;
import ec.com.antenasur.dto.MesaPreliminarDTO;
import ec.com.antenasur.dto.OpcionPadronDTO;
import ec.com.antenasur.dto.ResultadoCategoriaPublicaDTO;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO.Grupo;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO.OpcionMesaPreliminarDTO;
import ec.com.antenasur.dto.VotoPreliminarDTO;
import ec.com.antenasur.enums.EstadoEscrutinio;
import ec.com.antenasur.model.tec.CronogramaFase;
import ec.com.antenasur.security.qr.VentanaAccesoQr;

/**
 * Cálculo de los resultados preliminares a partir de los datos por mesa ya leídos: filtra, agrupa las
 * mesas por avance y suma los votos. Sin base de datos ni contenedor, para poder probarse aislado.
 *
 * <p>Suman las mesas CERRADAS (validadas o no) y, solo si se pide, las parciales: conteo guardado sin
 * cerrar y reabiertas. OBSERVADO y ANULADO nunca suman.</p>
 */
public final class CalculoPreliminares {

    private CalculoPreliminares() {
    }

    /** Desde el fin de la fase SUFRAGIO activa (hora de Ecuador); sin fase o sin fecha, no. */
    static boolean sufragioTerminado(CronogramaFase sufragio, Instant ahora) {
        if (sufragio == null || !Boolean.TRUE.equals(sufragio.getEstado()) || sufragio.getFechaFin() == null) {
            return false;
        }
        return !ahora.isBefore(VentanaAccesoQr.instante(sufragio.getFechaFin()));
    }

    public static Grupo grupo(MesaPreliminarDTO mesa) {
        if (mesa.cerrada()) {
            return mesa.oficial() ? Grupo.OFICIAL : Grupo.POR_VALIDAR;
        }
        if (ReglasFlujoEscrutinio.conteoGuardado(mesa.estado())) {
            return Grupo.PARCIAL;
        }
        return mesa.estado() == EstadoEscrutinio.ABIERTO ? Grupo.ABIERTA : Grupo.PENDIENTE;
    }

    /**
     * Completa {@code resultado} y deja en null los niveles de {@code filtro} que ya no existen dentro
     * del nivel superior elegido.
     */
    public static void calcular(ResultadosPreliminaresDTO resultado, List<MesaPreliminarDTO> mesas,
            List<VotoPreliminarDTO> votos, FiltroPreliminaresDTO filtro) {
        List<MesaPreliminarDTO> alcance = mesas;

        resultado.setCantones(opciones(alcance, MesaPreliminarDTO::cantonId, MesaPreliminarDTO::canton));
        filtro.setCantonId(vigente(filtro.getCantonId(), resultado.getCantones()));
        alcance = filtrar(alcance, MesaPreliminarDTO::cantonId, filtro.getCantonId());

        resultado.setParroquias(opciones(alcance, MesaPreliminarDTO::parroquiaId, MesaPreliminarDTO::parroquia));
        filtro.setParroquiaId(vigente(filtro.getParroquiaId(), resultado.getParroquias()));
        alcance = filtrar(alcance, MesaPreliminarDTO::parroquiaId, filtro.getParroquiaId());

        resultado.setRecintos(opciones(alcance, MesaPreliminarDTO::recintoId, MesaPreliminarDTO::recinto));
        filtro.setRecintoId(vigente(filtro.getRecintoId(), resultado.getRecintos()));
        alcance = filtrar(alcance, MesaPreliminarDTO::recintoId, filtro.getRecintoId());

        resultado.setMesas(alcance.stream()
                .map(m -> new OpcionMesaPreliminarDTO(m.mesaId(), m.mesa(), m.recinto(), grupo(m))).toList());
        if (filtro.getMesaId() != null
                && alcance.stream().noneMatch(m -> Objects.equals(m.mesaId(), filtro.getMesaId()))) {
            filtro.setMesaId(null);
        }
        alcance = filtrar(alcance, MesaPreliminarDTO::mesaId, filtro.getMesaId());

        Set<Integer> contadas = contarMesas(resultado, alcance, filtro.isIncluirParciales());
        if (resultado.isVotosVisibles()) {
            sumarVotos(resultado, votos, contadas);
        }
    }

    private static Set<Integer> contarMesas(ResultadosPreliminaresDTO resultado, List<MesaPreliminarDTO> alcance,
            boolean incluirParciales) {
        Set<Integer> contadas = new HashSet<>();
        Map<Grupo, Long> porGrupo = new HashMap<>();
        for (MesaPreliminarDTO mesa : alcance) {
            Grupo grupo = grupo(mesa);
            porGrupo.merge(grupo, 1L, Long::sum);
            resultado.setEmpadronados(resultado.getEmpadronados() + mesa.totalEmpadronados());
            if (mesa.cerrada() || (incluirParciales && grupo == Grupo.PARCIAL)) {
                contadas.add(mesa.mesaId());
                resultado.setEmpadronadosContados(resultado.getEmpadronadosContados() + mesa.totalEmpadronados());
            }
        }
        resultado.setTotalMesas(alcance.size());
        resultado.setMesasContadas(contadas.size());
        resultado.setMesasOficiales(porGrupo.getOrDefault(Grupo.OFICIAL, 0L));
        resultado.setMesasPorValidar(porGrupo.getOrDefault(Grupo.POR_VALIDAR, 0L));
        resultado.setMesasParciales(porGrupo.getOrDefault(Grupo.PARCIAL, 0L));
        resultado.setMesasAbiertas(porGrupo.getOrDefault(Grupo.ABIERTA, 0L));
        resultado.setMesasPendientes(porGrupo.getOrDefault(Grupo.PENDIENTE, 0L));
        return contadas;
    }

    private static void sumarVotos(ResultadosPreliminaresDTO resultado, List<VotoPreliminarDTO> votos,
            Set<Integer> contadas) {
        // Suma por categoría y reutiliza la clasificación y los porcentajes de los resultados oficiales.
        Map<Integer, ResultadoCategoriaPublicaDTO> categorias = new LinkedHashMap<>();
        for (VotoPreliminarDTO voto : votos) {
            if (!contadas.contains(voto.mesaId())) {
                continue;
            }
            ResultadoCategoriaPublicaDTO categoria = categorias.computeIfAbsent(voto.categoriaId(),
                    id -> new ResultadoCategoriaPublicaDTO(id, voto.categoria(), 0L, voto.orden(), voto.tipo(),
                            voto.listaNumero(), voto.listaNombre(), voto.listaSlogan()));
            categoria.setTotalVotos(categoria.getTotalVotos() + (voto.votos() != null ? voto.votos() : 0L));
        }
        for (ResultadoCategoriaPublicaDTO categoria : categorias.values()) {
            String clase = EscrutinioService.clasificarCategoriaPublica(categoria.getTipo(), categoria.getCategoria());
            if (EscrutinioService.CLASE_LISTA.equals(clase)) {
                resultado.setVotosValidos(resultado.getVotosValidos() + categoria.getTotalVotos());
            } else if (EscrutinioService.CLASE_BLANCOS.equals(clase)) {
                resultado.setVotosBlancos(resultado.getVotosBlancos() + categoria.getTotalVotos());
            } else if (EscrutinioService.CLASE_NULOS.equals(clase)) {
                resultado.setVotosNulos(resultado.getVotosNulos() + categoria.getTotalVotos());
            }
        }
        resultado.setListas(ranking(EscrutinioService.soloListas(new ArrayList<>(categorias.values()))));
    }

    /** Descendente por votos; las listas empatadas comparten posición y, entre ellas, sigue el orden de la papeleta. */
    private static List<ListaPreliminarDTO> ranking(List<ResultadoCategoriaPublicaDTO> listas) {
        listas.sort(Comparator.comparing(ResultadoCategoriaPublicaDTO::getTotalVotos, Comparator.reverseOrder())
                .thenComparing(ResultadoCategoriaPublicaDTO::getOrden, Comparator.nullsLast(Comparator.naturalOrder())));
        List<ListaPreliminarDTO> filas = new ArrayList<>();
        long primero = listas.isEmpty() ? 0L : listas.get(0).getTotalVotos();
        for (int i = 0; i < listas.size(); i++) {
            ResultadoCategoriaPublicaDTO lista = listas.get(i);
            ListaPreliminarDTO fila = new ListaPreliminarDTO();
            boolean igualAnterior = i > 0 && filas.get(i - 1).getVotos() == lista.getTotalVotos();
            fila.setPosicion(igualAnterior ? filas.get(i - 1).getPosicion() : i + 1);
            fila.setNombre(lista.getListaNombre() == null || lista.getListaNombre().isBlank()
                    ? lista.getCategoria() : lista.getListaNombre());
            fila.setNumero(lista.getListaNumero());
            fila.setVotos(lista.getTotalVotos());
            fila.setPorcentaje(lista.getPorcentaje());
            fila.setPorcentajeEntero(lista.getPorcentaje().setScale(0, RoundingMode.HALF_UP).intValue());
            fila.setDiferenciaPrimero(primero - lista.getTotalVotos());
            fila.setLider(primero > 0L && lista.getTotalVotos() == primero);
            filas.add(fila);
        }
        return filas;
    }

    private static List<OpcionPadronDTO> opciones(List<MesaPreliminarDTO> mesas,
            Function<MesaPreliminarDTO, Integer> id, Function<MesaPreliminarDTO, String> nombre) {
        Map<Integer, String> distintas = new HashMap<>();
        for (MesaPreliminarDTO mesa : mesas) {
            if (id.apply(mesa) != null) {
                distintas.put(id.apply(mesa), nombre.apply(mesa) != null ? nombre.apply(mesa) : "");
            }
        }
        return distintas.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER))
                .map(e -> new OpcionPadronDTO(e.getKey(), e.getValue())).toList();
    }

    private static Integer vigente(Integer id, List<OpcionPadronDTO> opciones) {
        return opciones.stream().anyMatch(o -> o.getId().equals(id)) ? id : null;
    }

    private static List<MesaPreliminarDTO> filtrar(List<MesaPreliminarDTO> mesas,
            Function<MesaPreliminarDTO, Integer> campo, Integer valor) {
        return valor == null ? mesas : mesas.stream().filter(m -> valor.equals(campo.apply(m))).toList();
    }
}
