package ec.com.antenasur.dto;

import java.io.Serializable;

/**
 * Datos planos del padron para imprimir sin navegar relaciones JPA. {@code numero} es el número de la
 * persona en el padrón impreso de la mesa (1, 2, 3…), que se asigna al generar los certificados.
 */
public record CertificadoVotacionDTO(Integer personaId, String nombres, String apellidos,
        String documento, String iglesia, String comunidad, String parroquia,
        String canton, String provincia, Integer numero) implements Serializable {

    /** Constructor de la consulta JPQL: el número del padrón se asigna después. */
    public CertificadoVotacionDTO(Integer personaId, String nombres, String apellidos, String documento,
            String iglesia, String comunidad, String parroquia, String canton, String provincia) {
        this(personaId, nombres, apellidos, documento, iglesia, comunidad, parroquia, canton, provincia, null);
    }

    /** Copia con el número de la persona en el padrón impreso. */
    public CertificadoVotacionDTO conNumero(Integer numeroPadron) {
        return new CertificadoVotacionDTO(personaId, nombres, apellidos, documento, iglesia, comunidad, parroquia,
                canton, provincia, numeroPadron);
    }
}
