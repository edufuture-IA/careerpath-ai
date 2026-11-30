package pe.edu.upc.careerpath_ai.controller.api;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import pe.edu.upc.careerpath_ai.ai.DailyQuota;
import pe.edu.upc.careerpath_ai.dto.AIChatRequest;
import pe.edu.upc.careerpath_ai.model.TestResult;
import pe.edu.upc.careerpath_ai.service.AIService;
import pe.edu.upc.careerpath_ai.service.TestService;
import pe.edu.upc.careerpath_ai.service.UserService;
import pe.edu.upc.careerpath_ai.util.TeacherScope;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AIController {

    static final int MAX_PROMPT_LENGTH = 500;

    private final AIService aiService;
    private final TestService testService;
    private final UserService userService;
    private final DailyQuota chatQuota = new DailyQuota();

    @Value("${ai.chat-limit-per-user:20}")
    private int chatLimitPerUser;

    // El analisis lo ve el dueño del resultado, o un docente/admin
    @PostMapping("/analyze")
    public ResponseEntity<?> analyzeResult(@RequestBody AIChatRequest request, Authentication auth) {
        TestResult result = testService.findById(request.getTestResultId());
        if (!isOwner(result, auth) && !isTeacherOf(result, auth) && !hasRole(auth, "ROLE_ADMIN")) {
            return forbidden();
        }
        String analysis = aiService.generateAnalysis(result);
        return ResponseEntity.ok(Map.of("analysis", analysis));
    }

    // El chat solo lo usa el dueño del resultado, con un limite diario de mensajes
    @PostMapping("/chat")
    public ResponseEntity<?> chat(@RequestBody AIChatRequest request, Authentication auth) {
        String prompt = request.getPrompt();
        if (prompt == null || prompt.isBlank() || prompt.length() > MAX_PROMPT_LENGTH) {
            return ResponseEntity.badRequest().body(Map.of("error",
                    "El mensaje debe tener entre 1 y " + MAX_PROMPT_LENGTH + " caracteres"));
        }
        TestResult result = testService.findById(request.getTestResultId());
        if (!isOwner(result, auth)) {
            return forbidden();
        }
        if (!chatQuota.tryConsume(auth.getName(), chatLimitPerUser)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error",
                    "Llegaste al límite de " + chatLimitPerUser + " mensajes de hoy. Vuelve mañana."));
        }
        String response = aiService.chatWithAI(result, prompt.trim());
        return ResponseEntity.ok(Map.of("response", response));
    }

    private boolean isOwner(TestResult result, Authentication auth) {
        return result.getStudent() != null && auth != null
                && result.getStudent().getUsername().equals(auth.getName());
    }

    // Un docente solo ve el analisis de alumnos de su institución
    private boolean isTeacherOf(TestResult result, Authentication auth) {
        if (!hasRole(auth, "ROLE_DOCENTE")) return false;
        return userService.findByUsername(auth.getName())
                .map(t -> TeacherScope.canSee(t, result.getStudent()))
                .orElse(false);
    }

    private boolean hasRole(Authentication auth, String role) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }

    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", "No tienes acceso a este resultado"));
    }
}
