package pe.edu.upc.careerpath_ai.ai;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cliente de la API de Claude (Anthropic Messages API) con RestTemplate.
 * - Sin "razonamiento" (thinking) y esfuerzo bajo: se cobra como salida y no hace falta para textos cortos.
 * - Limite global de llamadas por dia para no gastar los creditos.
 */
@Component
@Slf4j
public class ClaudeClient implements LlmClient {

    private final RestTemplate restTemplate;
    private final DailyQuota quota = new DailyQuota();

    @Value("${anthropic.api-key:}")
    private String apiKey;

    @Value("${anthropic.model:claude-haiku-5-5}")
    private String model;

    @Value("${anthropic.url:https://api.anthropic.com/v1/messages}")
    private String url;

    @Value("${anthropic.version:2023-06-01}")
    private String version;

    @Value("${ai.daily-limit:300}")
    private int dailyLimit;

    public ClaudeClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    public String generate(String system, String prompt, int maxTokens) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("ANTHROPIC_API_KEY no configurada: la IA esta desactivada");
            return ERROR_PREFIX + " La IA no está configurada en este momento.";
        }
        if (!quota.tryConsume("global", dailyLimit)) {
            log.warn("Se alcanzo el limite diario de {} llamadas a la IA", dailyLimit);
            return ERROR_PREFIX + " Se alcanzó el límite diario de consultas a la IA. Intenta mañana.";
        }
        try {
            return send(body(system, prompt, maxTokens, true));
        } catch (HttpClientErrorException.BadRequest e) {
            // Si la API no acepta los parametros de esfuerzo o thinking, reintenta con lo minimo
            log.warn("Claude rechazo la peticion ({}), reintento sin opciones extra", e.getResponseBodyAsString());
            try {
                return send(body(system, prompt, maxTokens, false));
            } catch (Exception retry) {
                return handle(retry);
            }
        } catch (Exception e) {
            return handle(e);
        }
    }

    Map<String, Object> body(String system, String prompt, int maxTokens, boolean lowCost) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("max_tokens", maxTokens);
        if (system != null && !system.isBlank()) body.put("system", system);
        body.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        if (lowCost) {
            body.put("thinking", Map.of("type", "disabled"));
            body.put("output_config", Map.of("effort", "low"));
        }
        return body;
    }

    @SuppressWarnings("unchecked")
    private String send(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-api-key", apiKey);
        headers.set("anthropic-version", version);

        ResponseEntity<Map> response = restTemplate.postForEntity(url, new HttpEntity<>(body, headers), Map.class);
        Map<String, Object> res = response.getBody();
        if (res == null || !(res.get("content") instanceof List<?> blocks)) {
            return ERROR_PREFIX + " No se pudo generar una respuesta válida.";
        }
        // Solo los bloques de texto: se ignoran los de razonamiento u otros tipos
        StringBuilder text = new StringBuilder();
        for (Object block : blocks) {
            if (block instanceof Map<?, ?> b && "text".equals(b.get("type"))) {
                text.append(b.get("text"));
            }
        }
        if ("max_tokens".equals(res.get("stop_reason"))) {
            log.info("Respuesta de Claude cortada por max_tokens");
        }
        return text.isEmpty() ? ERROR_PREFIX + " No se pudo generar una respuesta válida." : text.toString().trim();
    }

    private String handle(Exception e) {
        if (e instanceof HttpClientErrorException.Unauthorized) {
            log.error("Claude: API key invalida");
            return ERROR_PREFIX + " La IA no está disponible (clave inválida).";
        }
        if (e instanceof HttpClientErrorException.TooManyRequests) {
            log.warn("Claude: limite de velocidad o creditos agotados");
            return ERROR_PREFIX + " La IA está ocupada o sin créditos. Intenta más tarde.";
        }
        if (e instanceof HttpClientErrorException http) {
            log.error("Claude respondio {}: {}", http.getStatusCode(), http.getResponseBodyAsString());
            return ERROR_PREFIX + " La IA no pudo procesar la consulta.";
        }
        if (e instanceof HttpServerErrorException) {
            log.warn("Claude con error del servidor: {}", e.getMessage());
            return ERROR_PREFIX + " La IA no está disponible ahora. Intenta en unos minutos.";
        }
        if (e instanceof ResourceAccessException) {
            log.error("No se pudo conectar con Claude: {}", e.getMessage());
            return ERROR_PREFIX + " La IA tardó demasiado en responder. Intenta de nuevo.";
        }
        log.error("Error inesperado al llamar a Claude", e);
        return ERROR_PREFIX + " Error inesperado con la IA.";
    }
}
