package ec.com.antenasur.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Totales transcritos de la evidencia, independientes de la suma calculada. */
@Data
public class RevisionActaFinalDTO implements Serializable {
	private static final long serialVersionUID = 1L;
	private List<EscrutinioDTO> resultados = new ArrayList<>();
	private Integer validosDeclarados;
	private Integer totalDeclarado;
	private boolean revisada;
	/**
	 * Justificación del Tribunal cuando las papeletas no cuadran con el padrón (kit con más
	 * papeletas, dañadas o mojadas, llevadas por electores…). Se exige al validar si la mesa tiene
	 * diferencia sin justificar; queda en la observación del conteo y en la bitácora.
	 */
	private String motivoCuadre;
	private String detalleCuadre;
	/** IP del revisor, para la bitácora de la justificación. */
	private String ipRevisor;

	public long getValidos() {
		return sumar("LISTA");
	}

	public long getBlancos() {
		return sumar("BLANCOS");
	}

	public long getNulos() {
		return sumar("NULOS");
	}

	public long getTotal() {
		return getValidos() + getBlancos() + getNulos();
	}

	/**
	 * Papeletas no utilizadas/restantes registradas en el conteo (categoría «PAPELETAS
	 * RESTANTES»). No forman parte del total de votos: el acta las consigna aparte.
	 */
	public long getPapeletasRestantes() {
		return sumar("PAPELETAS");
	}

	public Long getDiferenciaValidos() {
		return validosDeclarados == null ? null : validosDeclarados.longValue() - getValidos();
	}

	public Long getDiferenciaTotal() {
		return totalDeclarado == null ? null : totalDeclarado.longValue() - getTotal();
	}

	public boolean isCuadrada() {
		if (resultados == null || resultados.isEmpty() || validosDeclarados == null || totalDeclarado == null
				|| validosDeclarados < 0 || totalDeclarado < 0)
			return false;
		java.util.Set<Integer> categorias = new java.util.HashSet<>();
		boolean lista = false, blanco = false, nulo = false;
		for (var r : resultados) {
			if (r == null || r.getCategoriaId() == null || !categorias.add(r.getCategoriaId())
					|| r.getTotalVotos() == null || r.getTotalVotos() < 0 || clasificar(r) == null)
				return false;
			lista |= "LISTA".equals(clasificar(r));
			blanco |= "BLANCOS".equals(clasificar(r));
			nulo |= "NULOS".equals(clasificar(r));
		}
		return lista && blanco && nulo && getDiferenciaValidos() == 0 && getDiferenciaTotal() == 0;
	}

	private long sumar(String clase) {
		if (resultados == null)
			return 0L;
		return resultados.stream().filter(r -> r != null && clase.equals(clasificar(r)))
				.mapToLong(r -> r.getTotalVotos() == null ? 0L : r.getTotalVotos().longValue()).sum();
	}

	/**
	 * Posición de la categoría en el acta impresa (ReportePFD): listas, votos nulos, votos blancos
	 * y papeletas restantes; lo que no encaja en ninguna fila, al final. Única regla de orden para
	 * el conteo de Acta E y la revisión del acta física en Documentos por mesa.
	 */
	public static int ordenEnActa(EscrutinioDTO r) {
		String clase = r == null ? null : clasificar(r);
		if (clase == null)
			return 4;
		return switch (clase) {
		case "LISTA" -> 0;
		case "NULOS" -> 1;
		case "BLANCOS" -> 2;
		case "PAPELETAS" -> 3;
		default -> 4;
		};
	}

	/** Copia ordenada como el acta impresa (orden estable: las listas conservan su orden). */
	public static java.util.List<EscrutinioDTO> ordenarComoActa(java.util.Collection<EscrutinioDTO> resultados) {
		java.util.List<EscrutinioDTO> ordenados = resultados == null ? new java.util.ArrayList<>()
				: new java.util.ArrayList<>(resultados);
		ordenados.sort(java.util.Comparator.comparingInt(RevisionActaFinalDTO::ordenEnActa));
		return ordenados;
	}

	/** Rótulo de la fila con el texto del acta impresa (claves reportesMesa.acta.*). */
	public static String etiquetaEnActa(EscrutinioDTO r) {
		if (r == null)
			return "";
		return switch (String.valueOf(clasificar(r))) {
		case "NULOS" -> ec.com.antenasur.util.Constantes.getMensaje("reportesMesa.acta.votos.nulos");
		case "BLANCOS" -> ec.com.antenasur.util.Constantes.getMensaje("reportesMesa.acta.votos.blancos");
		case "PAPELETAS" -> ec.com.antenasur.util.Constantes.getMensaje("reportesMesa.acta.papeletas.restantes");
		default -> r.getCategoriaNombre();
		};
	}

	public static String clasificar(EscrutinioDTO r) {
		if ("LISTA".equals(r.getCategoriaTipo()))
			return "LISTA";
		String nombre = r.getCategoriaNombre() == null ? ""
				: r.getCategoriaNombre().trim().toUpperCase(java.util.Locale.ROOT);
		if ("BLANCOS".equals(nombre) || "NULOS".equals(nombre))
			return nombre;
		if ("PAPELETAS RESTANTES".equals(nombre) || "PAPELTAS RESTANTES".equals(nombre))
			return "PAPELETAS";
		if ("LEGACY".equals(r.getCategoriaTipo()) && nombre.matches("LISTA \\d+"))
			return "LISTA";
		return null;
	}
}
