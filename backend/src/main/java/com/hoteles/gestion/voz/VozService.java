package com.hoteles.gestion.voz;

import com.hoteles.gestion.exception.ServicioExternoException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Voz del asistente.
 * <ul>
 *   <li>Por defecto todo ocurre en el NAVEGADOR (Web Speech API): reconocimiento es-MX del micrófono y síntesis con una
 *       voz femenina es-MX (Sabina/Dalia en Windows, Paulina en macOS, Google español en Android).</li>
 *   <li>Opcional: si se define AZURE_SPEECH_KEY, el servidor sintetiza MP3 con Azure AI Speech y la voz neuronal femenina
 *       mexicana es-MX-DaliaNeural (misma voz en cualquier navegador). La llave nunca sale del servidor.</li>
 * </ul>
 */
@Service
public class VozService {

    private static final Logger log = LoggerFactory.getLogger(VozService.class);
    public static final int MAX_CARACTERES = 1500;

    private final String llave;
    private final String region;
    private final String voz;
    private final RestClient http;

    public VozService(@Value("${app.voz.azure-key:}") String llave,
                      @Value("${app.voz.azure-region:southcentralus}") String region,
                      @Value("${app.voz.azure-voz:es-MX-DaliaNeural}") String voz) {
        this.llave = llave == null ? "" : llave.trim();
        this.region = region.trim();
        this.voz = voz.trim();
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(8_000);
        fabrica.setReadTimeout(20_000);
        this.http = RestClient.builder().requestFactory(fabrica).build();
        log.info(servidorDisponible() ? "Voz: Azure AI Speech ({}) disponible." : "Voz: se usará la síntesis del navegador (es-MX).", this.voz);
    }

    public boolean servidorDisponible() {
        return !llave.isBlank();
    }

    public Map<String, Object> config() {
        return Map.of("idioma", "es-MX", "genero", "femenino", "sintesisServidor", servidorDisponible(),
                "vozServidor", servidorDisponible() ? voz : "", "proveedor", servidorDisponible() ? "Azure AI Speech" : "Navegador (Web Speech API)");
    }

    /** Devuelve audio MP3 con la voz femenina mexicana. */
    public byte[] sintetizar(String texto) {
        if (!servidorDisponible()) {
            throw new SolicitudInvalidaException("texto", "La síntesis en el servidor no está configurada; se usa la voz del navegador.");
        }
        String t = texto == null ? "" : texto.strip();
        if (t.isEmpty()) {
            throw new SolicitudInvalidaException("texto", "No hay texto para leer.");
        }
        if (t.length() > MAX_CARACTERES) t = t.substring(0, MAX_CARACTERES);
        String ssml = "<speak version='1.0' xml:lang='es-MX'><voice xml:lang='es-MX' xml:gender='Female' name='" + voz + "'>"
                + "<prosody rate='-4%'>" + escaparXml(t) + "</prosody></voice></speak>";
        try {
            return http.post()
                    .uri("https://" + region + ".tts.speech.microsoft.com/cognitiveservices/v1")
                    .header("Ocp-Apim-Subscription-Key", llave)
                    .header("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
                    .header("User-Agent", "hotel-paraiso")
                    .contentType(MediaType.parseMediaType("application/ssml+xml"))
                    .body(ssml.getBytes(StandardCharsets.UTF_8))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        throw new ServicioExternoException("El servicio de voz respondió " + res.getStatusCode().value()
                                + ". Revise AZURE_SPEECH_KEY y AZURE_SPEECH_REGION.");
                    })
                    .body(byte[].class);
        } catch (ResourceAccessException e) {
            throw new ServicioExternoException("No se pudo conectar con el servicio de voz.", e);
        }
    }

    static String escaparXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }
}
