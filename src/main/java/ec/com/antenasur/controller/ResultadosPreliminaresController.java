package ec.com.antenasur.controller;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import jakarta.annotation.PostConstruct;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.dto.FiltroPreliminaresDTO;
import ec.com.antenasur.dto.ListaPreliminarDTO;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO;
import ec.com.antenasur.dto.ResultadosPreliminaresDTO.OpcionMesaPreliminarDTO;
import ec.com.antenasur.report.GraficoBarrasJson;
import ec.com.antenasur.security.qr.VentanaAccesoQr;
import ec.com.antenasur.service.tec.ResultadosPreliminaresService;
import ec.com.antenasur.util.JsfUtil;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * Pestaña Preliminares de escrutinios.xhtml: filtros encadenados y refresco periódico. El cálculo, el
 * permiso y el horario de publicación los decide {@link ResultadosPreliminaresService}; la pestaña
 * Oficiales sigue en {@link TotalVotosController}, sin relación con este controlador.
 */
@Named
@ViewScoped
@Slf4j
public class ResultadosPreliminaresController implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Tramo de la barra de avance: un grupo de mesas. */
    @Getter
    public static class Tramo implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String estilo;
        private final String etiqueta;
        private final long cantidad;
        private final String ancho;

        Tramo(String estilo, String clave, long cantidad, long total) {
            this.estilo = estilo;
            this.etiqueta = JsfUtil.getMessage(clave);
            this.cantidad = cantidad;
            this.ancho = String.format(Locale.ROOT, "%.3f%%", total > 0L ? cantidad * 100d / total : 0d);
        }
    }

    @Inject
    private ResultadosPreliminaresService preliminaresService;

    /** Solo decide si se dibuja la pestaña; el servicio vuelve a comprobar el rol en cada consulta. */
    @Getter
    private boolean autorizado;

    @Getter
    private final FiltroPreliminaresDTO filtro = new FiltroPreliminaresDTO();

    @Getter
    private ResultadosPreliminaresDTO resultado = new ResultadosPreliminaresDTO();

    @Getter
    private List<Tramo> tramos = new ArrayList<>();

    @Getter
    private String graficoListas = GraficoBarrasJson.VACIO;

    @Getter
    private String graficoComposicion = GraficoBarrasJson.VACIO;

    /** La última consulta falló: se conservan los datos anteriores y se avisa. */
    @Getter
    private boolean desactualizado;

    @PostConstruct
    private void init() {
        var externo = FacesContext.getCurrentInstance().getExternalContext();
        autorizado = externo.isUserInRole("SITEC-Administrador") || externo.isUserInRole("SITEC-Tribunal");
        if (autorizado) {
            refrescar();
        }
    }

    public void cambiarCanton() {
        filtro.setParroquiaId(null);
        cambiarParroquia();
    }

    public void cambiarParroquia() {
        filtro.setRecintoId(null);
        cambiarRecinto();
    }

    public void cambiarRecinto() {
        filtro.setMesaId(null);
        refrescar();
    }

    /** Sondeo periódico, botón Actualizar, mesa e interruptor de parciales. */
    public void refrescar() {
        try {
            resultado = preliminaresService.consultar(filtro);
            prepararVista();
            desactualizado = false;
        } catch (Exception e) {
            desactualizado = true;
            log.error("ERROR AL CONSULTAR LOS RESULTADOS PRELIMINARES", e);
        }
    }

    private void prepararVista() {
        long total = resultado.getTotalMesas();
        tramos = List.of(
                new Tramo("oficial", "preliminares.grupo.OFICIAL", resultado.getMesasOficiales(), total),
                new Tramo("validar", "preliminares.grupo.POR_VALIDAR", resultado.getMesasPorValidar(), total),
                new Tramo("parcial", "preliminares.grupo.PARCIAL", resultado.getMesasParciales(), total),
                new Tramo("abierta", "preliminares.grupo.ABIERTA", resultado.getMesasAbiertas(), total),
                new Tramo("pendiente", "preliminares.grupo.PENDIENTE", resultado.getMesasPendientes(), total));
        graficoListas = GraficoBarrasJson.barras(resultado.getListas(), this::etiquetaLista,
                GraficoBarrasJson.serie("preliminares.tabla.votos", resultado.getListas(), ListaPreliminarDTO::getVotos));
        List<String> clases = List.of("preliminares.kpi.validos", "preliminares.kpi.nulos", "preliminares.kpi.blancos");
        graficoComposicion = GraficoBarrasJson.barras(clases, clave -> JsfUtil.getMessage(clave),
                GraficoBarrasJson.serieValores("preliminares.tabla.votos", resultado.getVotosValidos(),
                        resultado.getVotosNulos(), resultado.getVotosBlancos()));
    }

    /** Etiqueta corta para el gráfico: «Lista N»; sin número, el nombre. */
    private String etiquetaLista(ListaPreliminarDTO lista) {
        return lista.getNumero() == null || lista.getNumero().isBlank() ? lista.getNombre()
                : JsfUtil.getMessage("escrutinios.tabla.listaNumero") + " " + lista.getNumero();
    }

    /** Mesa con su avance; el recinto se agrega cuando no hay uno elegido (los nombres de mesa se repiten). */
    public String etiquetaMesa(OpcionMesaPreliminarDTO mesa) {
        String nombre = filtro.getRecintoId() != null ? mesa.mesa() : mesa.mesa() + " · " + mesa.recinto();
        return nombre + " (" + JsfUtil.getMessage("preliminares.mesa." + mesa.grupo().name()) + ")";
    }

    public String getAltoGraficoListas() {
        return GraficoBarrasJson.alto(resultado.getListas().size());
    }

    public String getNombresLideres() {
        return String.join(" · ", resultado.getLideres().stream().map(ListaPreliminarDTO::getNombre).toList());
    }

    public String getActualizado() {
        return resultado.getActualizado() == null ? "—"
                : formato(resultado.getActualizado(), TimeZone.getTimeZone(VentanaAccesoQr.ZONA), "dd/MM/yyyy HH:mm:ss");
    }

    /** Hora de pared del cronograma (columna sin zona): se lee en la zona de la JVM, como la construye el driver. */
    public String getFinSufragio() {
        return resultado.getFinSufragio() == null ? ""
                : formato(resultado.getFinSufragio(), TimeZone.getDefault(), "dd/MM/yyyy HH:mm");
    }

    private static String formato(Date fecha, TimeZone zona, String patron) {
        SimpleDateFormat formato = new SimpleDateFormat(patron);
        formato.setTimeZone(zona);
        return formato.format(fecha);
    }
}
