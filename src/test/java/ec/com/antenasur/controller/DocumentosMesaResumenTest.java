package ec.com.antenasur.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import ec.com.antenasur.dto.DocumentoDTO;
import ec.com.antenasur.dto.EstadoDocumentoMesaDTO;
import ec.com.antenasur.dto.MesaDocumentosDTO;
import ec.com.antenasur.enums.TipoDocumentoMesa;

/**
 * Contador documental de reportesMesa (generables vigentes / requeridos, sin el acta física ni la junta)
 * y nombres del ZIP de la mesa.
 */
class DocumentosMesaResumenTest {

    private static MesaDocumentosDTO mesa(Integer padron, Integer acta, Integer certificados, Integer actaFisica) {
        return new MesaDocumentosDTO(73, "12", 3, "Unidad Educativa Central", 1, "Riobamba", 2, "Lizarzaburu",
                null, padron, acta, certificados, actaFisica, 4L);
    }

    @Test
    void losRequeridosSonLosTiposGenerablesSinNumerosFijos() {
        long generables = Arrays.stream(TipoDocumentoMesa.values()).filter(TipoDocumentoMesa::isDocumentoGenerable).count();
        assertEquals(generables, mesa(null, null, null, null).getDocumentosRequeridos());
        assertEquals("0/" + generables, mesa(null, null, null, null).getResumenDocumental());
    }

    @Test
    void elActaFisicaYLaJuntaNoEntranEnElContador() {
        MesaDocumentosDTO fila = mesa(10, 11, 12, 13);
        fila.setCredencialesDocumentoId(14);
        // Estados visibles de todos los tipos (lo que antes producía «6/5»).
        for (TipoDocumentoMesa tipo : TipoDocumentoMesa.values()) {
            fila.getEstados().put(tipo.name(), new EstadoDocumentoMesaDTO(false, true, true, false, null, "VISUALIZAR"));
        }
        assertEquals("4/4", fila.getResumenDocumental());
        assertEquals("COMPLETO", fila.getEstadoDocumental());
        assertEquals(0, fila.getDocumentosPendientes());
    }

    @Test
    void elEstadoSeCalculaSobreLosRequeridos() {
        MesaDocumentosDTO fila = mesa(10, 11, 12, null);
        assertEquals("3/4", fila.getResumenDocumental());
        assertEquals("AVANZADO", fila.getEstadoDocumental());
        assertEquals(1, fila.getDocumentosPendientes());
        assertEquals("PARCIAL", mesa(10, null, null, null).getEstadoDocumental());
        assertEquals("PENDIENTE", mesa(null, null, null, 13).getEstadoDocumental());
    }

    @Test
    void elActaFisicaTieneSuPropioEstado() {
        MesaDocumentosDTO abierta = mesa(10, null, null, null);
        assertEquals("EN_ESPERA", abierta.getEstadoActaFisica());
        MesaDocumentosDTO cerrada = mesa(10, null, null, null);
        cerrada.setMesaCerrada(true);
        assertEquals("PENDIENTE", cerrada.getEstadoActaFisica());
        MesaDocumentosDTO cargada = mesa(10, null, null, 13);
        cargada.setRevisionActaFisica("PENDIENTE_REVISION");
        assertEquals("CARGADA", cargada.getEstadoActaFisica());
        cargada.setRevisionActaFisica("VALIDADA");
        assertEquals("VALIDADA", cargada.getEstadoActaFisica());
    }

    @Test
    void elZipLlevaRecintoYMesaConTresDigitos() {
        assertEquals("Unidad_Educativa_Central_Mesa_001.zip",
                ReporteMesaController.nombrePaquete("Unidad Educativa Central", "1"));
        assertEquals("Escuela_Jose_Maria_Velasco_Mesa_012.zip",
                ReporteMesaController.nombrePaquete("Escuela «José María» Velasco", "MESA 12"));
        assertEquals("Recinto_Norte_Mesa_A_bis.zip", ReporteMesaController.nombrePaquete("Recinto Norte", "A-bis"));
        assertEquals("Recinto_Mesa_SN.zip", ReporteMesaController.nombrePaquete(null, null));
    }

    @Test
    void losArchivosDelZipSonDescriptivosYConSuExtension() {
        DocumentoDTO pdf = new DocumentoDTO();
        pdf.setExtension(".PDF");
        DocumentoDTO foto = new DocumentoDTO();
        foto.setExtension("jpg");
        assertEquals("01_Padron_electoral.pdf", ReporteMesaController.nombreEnZip(TipoDocumentoMesa.PADRON_MESA, pdf));
        assertEquals("02_Acta_parcial_escrutinio.pdf",
                ReporteMesaController.nombreEnZip(TipoDocumentoMesa.ACTA_PARCIAL, pdf));
        assertEquals("04_Credenciales_JRV.pdf", ReporteMesaController.nombreEnZip(TipoDocumentoMesa.CREDENCIALES_JRV, pdf));
        assertEquals("05_Acta_fisica_escrutinio.jpg",
                ReporteMesaController.nombreEnZip(TipoDocumentoMesa.ACTA_FISICA_ESCRUTINIO, foto));
    }
}
