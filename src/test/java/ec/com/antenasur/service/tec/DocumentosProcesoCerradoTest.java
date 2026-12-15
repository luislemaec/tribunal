package ec.com.antenasur.service.tec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.DependenciasMesaDTO;
import ec.com.antenasur.dto.EstadoDocumentoMesaDTO;
import ec.com.antenasur.enums.TipoDocumentoMesa;

/** Documentos por mesa con el proceso cerrado: solo los certificados de votación se siguen emitiendo. */
class DocumentosProcesoCerradoTest {

    private static EstadoDocumentoMesaDTO cerrado(TipoDocumentoMesa tipo, boolean existe, String motivo) {
        return DisponibilidadDocumentoMesaService.soloLectura(tipo,
                DisponibilidadDocumentoMesaService.estado(tipo.isDocumentoGenerable(), existe, motivo, false));
    }

    @Test
    void padronCredencialesYActaParcialSoloSeDescargan() {
        for (TipoDocumentoMesa tipo : List.of(TipoDocumentoMesa.PADRON_MESA, TipoDocumentoMesa.CREDENCIALES_JRV,
                TipoDocumentoMesa.ACTA_PARCIAL)) {
            EstadoDocumentoMesaDTO emitido = cerrado(tipo, true, null);
            assertFalse(emitido.isPuedeGenerar() || emitido.isPuedeRegenerar(), tipo.name());
            assertTrue(emitido.isPuedeVisualizar(), tipo.name());
            assertNotNull(emitido.getMotivoBloqueo());

            EstadoDocumentoMesaDTO faltante = cerrado(tipo, false, null);
            assertFalse(faltante.isPuedeGenerar() || faltante.isPuedeRegenerar(), tipo.name());
            assertTrue(faltante.isBloqueado(), tipo.name());
        }
        assertEquals("sin permiso", cerrado(TipoDocumentoMesa.CREDENCIALES_JRV, true, "sin permiso").getMotivoBloqueo());
    }

    @Test
    void certificadosSeEmitenAunqueFalteElPadronImpreso() {
        assertTrue(cerrado(TipoDocumentoMesa.CERTIFICADOS_VOTACION, false, null).isPuedeGenerar());
        assertTrue(cerrado(TipoDocumentoMesa.CERTIFICADOS_VOTACION, true, null).isPuedeRegenerar());

        DependenciasMesaDTO mesa = new DependenciasMesaDTO();
        mesa.setEmpadronados(5);
        mesa.setHabilitados(5);
        mesa.setPersonasCertificado(5);
        TipoDocumentoMesa tipo = TipoDocumentoMesa.CERTIFICADOS_VOTACION;
        assertNull(DisponibilidadDocumentoMesaService.motivo(tipo, mesa, true, true, true, true));
        assertNotNull(DisponibilidadDocumentoMesaService.motivo(tipo, mesa, true, true, true, false), "abierto exige padrón");
        assertNotNull(DisponibilidadDocumentoMesaService.motivo(tipo, mesa, false, true, true, true), "exige revisor");
    }
}
