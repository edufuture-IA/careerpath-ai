package pe.edu.upc.careerpath_ai.ai;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ClaudeClientTest {

    private static final String URL = "https://api.test/v1/messages";
    private final RestTemplate rest = mock(RestTemplate.class);

    private ClaudeClient client(String key, int dailyLimit) {
        ClaudeClient c = new ClaudeClient(rest);
        ReflectionTestUtils.setField(c, "apiKey", key);
        ReflectionTestUtils.setField(c, "model", "claude-haiku-5-5");
        ReflectionTestUtils.setField(c, "url", URL);
        ReflectionTestUtils.setField(c, "version", "2023-06-01");
        ReflectionTestUtils.setField(c, "dailyLimit", dailyLimit);
        return c;
    }

    private void claudeAnswers(Map<String, Object> body) {
        when(rest.postForEntity(eq(URL), any(), eq(Map.class))).thenReturn(ResponseEntity.ok(body));
    }

    @Test
    @SuppressWarnings("unchecked")
    void enviaClaveModeloYSinThinkingYDevuelveSoloElTexto() {
        claudeAnswers(Map.of("stop_reason", "end_turn", "content", List.of(
                Map.of("type", "thinking", "thinking", "pensando..."),
                Map.of("type", "text", "text", "Hola, soy tu orientador."))));

        String text = client("sk-test", 10).generate("sistema", "hola", 300);

        assertEquals("Hola, soy tu orientador.", text);
        ArgumentCaptor<HttpEntity> req = ArgumentCaptor.forClass(HttpEntity.class);
        verify(rest).postForEntity(eq(URL), req.capture(), eq(Map.class));
        assertEquals("sk-test", req.getValue().getHeaders().getFirst("x-api-key"));
        assertEquals("2023-06-01", req.getValue().getHeaders().getFirst("anthropic-version"));
        Map<String, Object> body = (Map<String, Object>) req.getValue().getBody();
        assertEquals("claude-haiku-5-5", body.get("model"));
        assertEquals(300, body.get("max_tokens"));
        assertEquals("sistema", body.get("system"));
        assertEquals(Map.of("type", "disabled"), body.get("thinking"));
        assertFalse(body.containsKey("temperature"));
    }

    @Test
    void sinClaveNoLlamaALaApi() {
        String text = client("", 10).generate("s", "hola", 100);

        assertTrue(LlmClient.isError(text));
        verify(rest, never()).postForEntity(anyString(), any(), eq(Map.class));
    }

    @Test
    void respetaElLimiteDiarioGlobal() {
        claudeAnswers(Map.of("content", List.of(Map.of("type", "text", "text", "ok"))));
        ClaudeClient c = client("sk-test", 2);

        assertEquals("ok", c.generate("s", "1", 50));
        assertEquals("ok", c.generate("s", "2", 50));
        assertTrue(LlmClient.isError(c.generate("s", "3", 50)));
        verify(rest, times(2)).postForEntity(eq(URL), any(), eq(Map.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void siLaApiRechazaLasOpcionesReintentaConLoMinimo() {
        when(rest.postForEntity(eq(URL), any(), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad", null, null, null))
                .thenReturn(ResponseEntity.ok(Map.of("content", List.of(Map.of("type", "text", "text", "ok")))));

        assertEquals("ok", client("sk-test", 10).generate("s", "hola", 100));

        ArgumentCaptor<HttpEntity> req = ArgumentCaptor.forClass(HttpEntity.class);
        verify(rest, times(2)).postForEntity(eq(URL), req.capture(), eq(Map.class));
        Map<String, Object> retry = (Map<String, Object>) req.getAllValues().get(1).getBody();
        assertFalse(retry.containsKey("thinking"));
        assertFalse(retry.containsKey("output_config"));
    }

    @Test
    void claveInvalidaDevuelveAvisoSinRomper() {
        when(rest.postForEntity(eq(URL), any(), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "no", null, null, null));

        String text = client("sk-mala", 10).generate("s", "hola", 100);

        assertTrue(LlmClient.isError(text));
        assertTrue(text.contains("clave"));
    }
}
