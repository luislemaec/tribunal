package ec.com.antenasur.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.inject.Inject;

import ec.com.antenasur.dto.AccessAuditoryDTO;
import ec.com.antenasur.facade.AccessFacade;
import ec.com.antenasur.model.AccessAuditory;

/**
 * {@link AccessAuditory} no hereda de {@code EntidadBase} (no se aplica el
 * filtro de soft-delete), por lo que este service no extiende
 * {@link AbstractService}. Expone explícitamente las operaciones que los
 * consumidores usan.
 */
@Stateless
public class AccessService {

	private static final int LARGO_COLUMNA = 255;

	@Inject
	private AccessFacade accessFacade;

	/**
	 * Guarda la huella de la sesión, nunca su identificador (permitiría suplantarla), y limpia y recorta lo
	 * que envía el navegador: un valor mayor que la columna hacía perder el registro.
	 */
	public AccessAuditory create(AccessAuditory entity) {
		entity.setSession(huellaSesion(entity.getSession()));
		entity.setBrowser(texto(entity.getBrowser()));
		entity.setUser(texto(entity.getUser()));
		return accessFacade.create(entity);
	}

	static String huellaSesion(String sesion) {
		if (sesion == null) {
			return null;
		}
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(sesion.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	static String texto(String valor) {
		if (valor == null) {
			return null;
		}
		String limpio = valor.replaceAll("\\p{Cntrl}", " ");
		return limpio.length() > LARGO_COLUMNA ? limpio.substring(0, LARGO_COLUMNA) : limpio;
	}

	public AccessAuditory edit(AccessAuditory entity) {
		return accessFacade.edit(entity);
	}

	public AccessAuditory find(Integer id) {
		return accessFacade.find(id);
	}

	public List<AccessAuditory> findAll() {
		return accessFacade.findAll();
	}

	public int count() {
		return accessFacade.count();
	}

	public AccessAuditory findBySession(String session) {
		return accessFacade.findBySession(huellaSesion(session));
	}

	public List<AccessAuditory> findAllOrderByIdDesc() {
		return accessFacade.findAllOrderByIdDesc();
	}

	public AccessAuditoryDTO obtenerDTOPorId(Integer id) {
		if (id == null)
			return null;
		return AccessAuditoryDTO.fromEntity(accessFacade.find(id));
	}

	public AccessAuditoryDTO buscarDTOPorSesion(String session) {
		return AccessAuditoryDTO.fromEntity(findBySession(session));
	}

	public List<AccessAuditoryDTO> listarDTOsOrdenadoDesc() {
		List<AccessAuditoryDTO> resultado = new ArrayList<>();
		List<AccessAuditory> entidades = accessFacade.findAllOrderByIdDesc();
		if (entidades == null)
			return resultado;
		for (AccessAuditory a : entidades)
			resultado.add(AccessAuditoryDTO.fromEntity(a));
		return resultado;
	}
}
