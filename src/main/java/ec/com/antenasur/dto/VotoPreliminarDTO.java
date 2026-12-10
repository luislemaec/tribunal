package ec.com.antenasur.dto;

import java.io.Serializable;

/** Votos de una categoría en una mesa (resultados preliminares), proyección JPQL de {@code EscrutinioFacade}. */
public record VotoPreliminarDTO(Integer mesaId, Integer categoriaId, String categoria, Integer orden, String tipo,
        String listaNumero, String listaNombre, String listaSlogan, Long votos) implements Serializable {
}
