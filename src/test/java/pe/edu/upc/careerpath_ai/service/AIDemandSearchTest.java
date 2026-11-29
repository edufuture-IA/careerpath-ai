package pe.edu.upc.careerpath_ai.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;
import pe.edu.upc.careerpath_ai.ai.LlmClient;
import pe.edu.upc.careerpath_ai.model.Career;
import pe.edu.upc.careerpath_ai.repository.TestResultRepository;
import pe.edu.upc.careerpath_ai.service.impl.AIServiceImpl;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AIDemandSearchTest {

    private static final String SEARCH_URL = "https://search.test/web_search";
    private static final Career CAREER = Career.builder().name("Veterinaria").area("Salud").build();

    private final RestTemplate rest = mock(RestTemplate.class);
    private final LlmClient llm = mock(LlmClient.class);
    private final AIServiceImpl service = new AIServiceImpl(rest, mock(TestResultRepository.class), llm);

    private AIServiceImpl configured(String searchKey, String chatAnswer) {
        ReflectionTestUtils.setField(service, "searchUrl", SEARCH_URL);
        ReflectionTestUtils.setField(service, "searchApiKey", searchKey);
        when(llm.generate(any(), any(), anyInt())).thenReturn(chatAnswer);
        return service;
    }

    private void searchReturns(List<Map<String, String>> results) {
        when(rest.postForEntity(eq(SEARCH_URL), any(), eq(Map.class))).thenReturn(ResponseEntity.ok(Map.of("results", results)));
    }

    @Test
    void conDatosDeInternetCalculaElPromedioDeLosCriterios() {
        searchReturns(List.of(Map.of("title", "Informe laboral", "content", "faltan veterinarios")));

        Double demand = configured("clave", "8, 7, 6, 5").estimateDemandIndex(CAREER);

        assertEquals(0.65, demand);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).generate(any(), prompt.capture(), anyInt());
        assertTrue(prompt.getValue().contains("faltan veterinarios"));
    }

    @Test
    void sinClaveNoInventaUnNumero() {
        assertNull(configured("", "8,7,6,5").estimateDemandIndex(CAREER));

        verify(rest, never()).postForEntity(eq(SEARCH_URL), any(), eq(Map.class));
        verify(llm, never()).generate(any(), any(), anyInt());
    }

    @Test
    void sinResultadosDeBusquedaNoEstima() {
        searchReturns(List.of());

        assertNull(configured("clave", "8,7,6,5").estimateDemandIndex(CAREER));
        verify(llm, never()).generate(any(), any(), anyInt());
    }

    @Test
    void siLaBusquedaFallaNoEstima() {
        when(rest.postForEntity(eq(SEARCH_URL), any(), eq(Map.class))).thenThrow(new RuntimeException("sin red"));

        assertNull(configured("clave", "8,7,6,5").estimateDemandIndex(CAREER));
    }

    @Test
    void respuestasInvalidasDelModeloNoSeGuardan() {
        searchReturns(List.of(Map.of("title", "t", "content", "c")));

        assertNull(configured("clave", "no se").estimateDemandIndex(CAREER));
        assertNull(configured("clave", "11, 5, 5, 5").estimateDemandIndex(CAREER));
        assertNull(configured("clave", "8, 7").estimateDemandIndex(CAREER));
    }
}
