package pe.edu.upc.careerpath_ai.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import pe.edu.upc.careerpath_ai.controller.api.AIController;
import pe.edu.upc.careerpath_ai.dto.AIChatRequest;
import pe.edu.upc.careerpath_ai.model.TestResult;
import pe.edu.upc.careerpath_ai.model.User;
import pe.edu.upc.careerpath_ai.service.AIService;
import pe.edu.upc.careerpath_ai.service.TestService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// La IA cuesta creditos: solo el dueño del resultado (o docente/admin en el analisis) puede usarla
class AIControllerTest {

    private final AIService ai = mock(AIService.class);
    private final TestService tests = mock(TestService.class);
    private final AIController controller = new AIController(ai, tests);

    private Authentication as(String user, String role) {
        return new UsernamePasswordAuthenticationToken(user, "x", List.of(new SimpleGrantedAuthority(role)));
    }

    private AIChatRequest request(String prompt) {
        AIChatRequest r = new AIChatRequest();
        r.setTestResultId(1L);
        r.setPrompt(prompt);
        return r;
    }

    private void resultOf(String owner) {
        TestResult r = new TestResult();
        r.setStudent(User.builder().username(owner).build());
        when(tests.findById(1L)).thenReturn(r);
    }

    @Test
    void otroEstudianteNoPuedeChatearSobreUnResultadoAjeno() {
        resultOf("ana@upc.edu.pe");
        ReflectionTestUtils.setField(controller, "chatLimitPerUser", 20);

        ResponseEntity<?> res = controller.chat(request("hola"), as("beto@upc.edu.pe", "ROLE_ESTUDIANTE"));

        assertEquals(403, res.getStatusCode().value());
        verify(ai, never()).chatWithAI(any(), any());
    }

    @Test
    void elDuenoChateaHastaElLimiteDiario() {
        resultOf("ana@upc.edu.pe");
        ReflectionTestUtils.setField(controller, "chatLimitPerUser", 2);
        when(ai.chatWithAI(any(), any())).thenReturn("respuesta");
        Authentication ana = as("ana@upc.edu.pe", "ROLE_ESTUDIANTE");

        assertEquals(200, controller.chat(request("uno"), ana).getStatusCode().value());
        assertEquals(200, controller.chat(request("dos"), ana).getStatusCode().value());
        assertEquals(429, controller.chat(request("tres"), ana).getStatusCode().value());
        verify(ai, times(2)).chatWithAI(any(), any());
    }

    @Test
    void mensajeVacioOMuyLargoSeRechazaSinGastar() {
        ReflectionTestUtils.setField(controller, "chatLimitPerUser", 20);
        Authentication ana = as("ana@upc.edu.pe", "ROLE_ESTUDIANTE");

        assertEquals(400, controller.chat(request(" "), ana).getStatusCode().value());
        assertEquals(400, controller.chat(request("a".repeat(501)), ana).getStatusCode().value());
        verify(ai, never()).chatWithAI(any(), any());
    }

    @Test
    void elDocentePuedeVerElAnalisisPeroOtroAlumnoNo() {
        resultOf("ana@upc.edu.pe");
        when(ai.generateAnalysis(any())).thenReturn("analisis");

        assertEquals(200, controller.analyzeResult(request(null), as("profe@upc.edu.pe", "ROLE_DOCENTE")).getStatusCode().value());
        assertEquals(403, controller.analyzeResult(request(null), as("beto@upc.edu.pe", "ROLE_ESTUDIANTE")).getStatusCode().value());
    }
}
