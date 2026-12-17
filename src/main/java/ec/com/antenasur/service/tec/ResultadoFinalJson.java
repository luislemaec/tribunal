package ec.com.antenasur.service.tec;

import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Date;
import java.util.HexFormat;

import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonReader;

import ec.com.antenasur.dto.ActaCierreDatosDTO.CandidatoElecto;
import ec.com.antenasur.dto.ActaCierreDatosDTO.FilaMesa;
import ec.com.antenasur.dto.ResultadoFinalDTO;
import ec.com.antenasur.dto.ResultadoFinalDTO.ListaFinal;
import ec.com.antenasur.model.tec.ProcesoResultadoFinal;

/**
 * Formato guardado de {@link ResultadoFinalDTO}. Las claves no deben cambiar: los procesos ya cerrados
 * se leen con ellas.
 */
final class ResultadoFinalJson {

    private ResultadoFinalJson() {
    }

    static String escribir(ResultadoFinalDTO r) {
        JsonArrayBuilder listas = Json.createArrayBuilder();
        for (ListaFinal l : r.getListas()) {
            JsonArrayBuilder candidatos = Json.createArrayBuilder();
            for (CandidatoElecto c : l.getCandidatos()) {
                JsonObjectBuilder candidato = Json.createObjectBuilder();
                poner(candidato, "dignidad", c.getDignidad());
                poner(candidato, "nombre", c.getNombre());
                poner(candidato, "iglesia", c.getIglesia());
                candidatos.add(candidato);
            }
            JsonObjectBuilder lista = Json.createObjectBuilder();
            poner(lista, "id", l.getListaId());
            poner(lista, "numero", l.getNumero());
            poner(lista, "nombre", l.getNombre());
            poner(lista, "slogan", l.getSlogan());
            lista.add("votos", l.getVotos()).add("porcentaje", l.getPorcentaje()).add("posicion", l.getPosicion())
                    .add("proclamada", l.isProclamada()).add("candidatos", candidatos);
            listas.add(lista);
        }
        JsonArrayBuilder mesas = Json.createArrayBuilder();
        for (FilaMesa m : r.getMesas()) {
            JsonObjectBuilder mesa = Json.createObjectBuilder();
            poner(mesa, "id", m.getMesaId());
            poner(mesa, "canton", m.getCanton());
            poner(mesa, "parroquia", m.getParroquia());
            poner(mesa, "recinto", m.getRecinto());
            poner(mesa, "mesa", m.getMesa());
            poner(mesa, "motivo", m.getMotivoNoComputada());
            mesa.add("empadronados", m.getEmpadronados()).add("computada", m.isComputada())
                    .add("validos", m.getVotosValidos()).add("blancos", m.getVotosBlancos())
                    .add("nulos", m.getVotosNulos());
            mesas.add(mesa);
        }
        JsonObjectBuilder raiz = Json.createObjectBuilder().add("version", 1);
        poner(raiz, "procesoId", r.getProcesoId());
        poner(raiz, "proceso", r.getProcesoNombre());
        poner(raiz, "usuarioCierre", r.getUsuarioCierre());
        poner(raiz, "presidente", r.getPresidenteTribunal());
        poner(raiz, "secretario", r.getSecretarioTribunal());
        poner(raiz, "resolucionEmpate", r.getResolucionEmpate());
        if (r.getFechaCierre() != null) {
            raiz.add("fechaCierre", r.getFechaCierre().getTime());
        }
        return raiz.add("totalMesas", r.getTotalMesas()).add("mesasOficiales", r.getMesasOficiales())
                .add("mesasNoComputadas", r.getMesasNoComputadas()).add("empadronados", r.getEmpadronados())
                .add("empadronadosComputados", r.getEmpadronadosComputados())
                .add("validos", r.getVotosValidos()).add("blancos", r.getVotosBlancos())
                .add("nulos", r.getVotosNulos()).add("listas", listas).add("mesas", mesas).build().toString();
    }

    /** Lee la copia guardada; si su huella no coincide, alguien la alteró fuera del sistema. */
    static ResultadoFinalDTO leer(ProcesoResultadoFinal guardado) {
        if (!huella(guardado.getDatos()).equals(guardado.getSha256())) {
            throw new IllegalStateException("La copia de resultados finales del proceso " + guardado.getProcesoId()
                    + " no coincide con su huella");
        }
        return leer(guardado.getDatos());
    }

    static ResultadoFinalDTO leer(String json) {
        JsonObject o;
        try (JsonReader lector = Json.createReader(new StringReader(json))) {
            o = lector.readObject();
        }
        ResultadoFinalDTO r = new ResultadoFinalDTO();
        r.setProcesoId(entero(o, "procesoId"));
        r.setProcesoNombre(o.getString("proceso", null));
        r.setUsuarioCierre(o.getString("usuarioCierre", null));
        r.setPresidenteTribunal(o.getString("presidente", null));
        r.setSecretarioTribunal(o.getString("secretario", null));
        r.setResolucionEmpate(o.getString("resolucionEmpate", null));
        r.setFechaCierre(o.containsKey("fechaCierre") ? new Date(largo(o, "fechaCierre")) : null);
        r.setTotalMesas(largo(o, "totalMesas"));
        r.setMesasOficiales(largo(o, "mesasOficiales"));
        r.setMesasNoComputadas(largo(o, "mesasNoComputadas"));
        r.setEmpadronados(largo(o, "empadronados"));
        r.setEmpadronadosComputados(largo(o, "empadronadosComputados"));
        r.setVotosValidos(largo(o, "validos"));
        r.setVotosBlancos(largo(o, "blancos"));
        r.setVotosNulos(largo(o, "nulos"));
        for (JsonObject l : o.getJsonArray("listas").getValuesAs(JsonObject.class)) {
            ListaFinal lista = new ListaFinal();
            lista.setListaId(entero(l, "id"));
            lista.setNumero(l.getString("numero", null));
            lista.setNombre(l.getString("nombre", null));
            lista.setSlogan(l.getString("slogan", null));
            lista.setVotos(largo(l, "votos"));
            JsonNumber porcentaje = l.getJsonNumber("porcentaje");
            lista.setPorcentaje(porcentaje != null ? porcentaje.bigDecimalValue() : BigDecimal.ZERO);
            lista.setPosicion(l.getInt("posicion", 0));
            lista.setProclamada(l.getBoolean("proclamada", false));
            for (JsonObject c : l.getJsonArray("candidatos").getValuesAs(JsonObject.class)) {
                lista.getCandidatos().add(new CandidatoElecto(c.getString("dignidad", null),
                        c.getString("nombre", null), c.getString("iglesia", null)));
            }
            r.getListas().add(lista);
        }
        for (JsonObject m : o.getJsonArray("mesas").getValuesAs(JsonObject.class)) {
            FilaMesa mesa = new FilaMesa();
            mesa.setMesaId(entero(m, "id"));
            mesa.setCanton(m.getString("canton", null));
            mesa.setParroquia(m.getString("parroquia", null));
            mesa.setRecinto(m.getString("recinto", null));
            mesa.setMesa(m.getString("mesa", null));
            mesa.setMotivoNoComputada(m.getString("motivo", null));
            mesa.setEmpadronados(largo(m, "empadronados"));
            mesa.setComputada(m.getBoolean("computada", false));
            mesa.setVotosValidos(largo(m, "validos"));
            mesa.setVotosBlancos(largo(m, "blancos"));
            mesa.setVotosNulos(largo(m, "nulos"));
            r.getMesas().add(mesa);
        }
        return r;
    }

    static String huella(String datos) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void poner(JsonObjectBuilder destino, String clave, String valor) {
        if (valor != null) {
            destino.add(clave, valor);
        }
    }

    private static void poner(JsonObjectBuilder destino, String clave, Integer valor) {
        if (valor != null) {
            destino.add(clave, valor);
        }
    }

    private static Integer entero(JsonObject o, String clave) {
        return o.containsKey(clave) ? o.getInt(clave) : null;
    }

    private static long largo(JsonObject o, String clave) {
        return o.containsKey(clave) ? o.getJsonNumber(clave).longValue() : 0L;
    }
}
