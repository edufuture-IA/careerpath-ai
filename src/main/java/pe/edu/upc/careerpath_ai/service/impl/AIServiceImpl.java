package pe.edu.upc.careerpath_ai.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import pe.edu.upc.careerpath_ai.ai.LlmClient;
import pe.edu.upc.careerpath_ai.model.Career;
import pe.edu.upc.careerpath_ai.model.TestResult;
import pe.edu.upc.careerpath_ai.model.University;
import pe.edu.upc.careerpath_ai.repository.TestResultRepository;
import pe.edu.upc.careerpath_ai.service.AIService;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIServiceImpl implements AIService {

    @Value("${search.url:https://api.tavily.com/search}")
    private String searchUrl;

    @Value("${search.api-key:}")
    private String searchApiKey;

    private final RestTemplate restTemplate;
    private final TestResultRepository testResultRepository;
    private final LlmClient llm;

    // Contexto comun para todas las consultas. No se envian nombres ni datos personales del alumno.
    private static final String SYSTEM = "Eres el orientador vocacional de CareerPath AI, una plataforma para "
            + "escolares peruanos. Responde siempre en español, claro y breve. No inventes datos: si no sabes algo, dilo.";

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\b\\d{1,2}\\b");

    @Override
    public String generateAnalysis(TestResult result) {
        if (result.getAiAnalysis() != null && !result.getAiAnalysis().trim().isEmpty()) {
            return result.getAiAnalysis();
        }
        String prompt = "Un estudiante completó el test vocacional. Su área predominante es " + result.getTopArea() +
                " con los siguientes puntajes: " + result.getAreaScores() +
                ". Las carreras recomendadas son: " + result.getRecommendedCareers() +
                ". Escribe un párrafo motivador y profesional (máximo 120 palabras) explicando por qué estas carreras encajan con su perfil.";
        
        String response = llm.generate(SYSTEM, prompt, 400);

        if (!LlmClient.isError(response)) {
            result.setAiAnalysis(response);
            testResultRepository.save(result);
        }
        return response;
    }

    @Override
    public String chatWithAI(TestResult result, String userMessage) {
        String system = SYSTEM + " Estás conversando con un estudiante cuya área principal es " + result.getTopArea()
                + " y a quien se le recomendaron estas carreras: " + result.getRecommendedCareers()
                + ". Responde solo sobre orientación vocacional, estudios y carreras; si te preguntan otra cosa, "
                + "redirige amablemente al tema. Máximo 120 palabras.";
        return llm.generate(system, userMessage, 400);
    }

    @Override
    public Double estimateDemandIndex(Career career) {
        String found = searchWeb("demanda laboral empleabilidad " + career.getName() + " Perú");
        if (found.isBlank()) {
            log.warn("Sin datos de internet para {}: no se estima la demanda", career.getName());
            return null;
        }
        String prompt = """
                Eres un analista del mercado laboral peruano. Usando SOLO la información de internet de abajo, califica la carrera "%s" (área: %s) en Perú con cuatro números enteros del 1 al 10:
                1) empleabilidad: 1 = casi no hay trabajo, 5 = hay trabajo regular, 10 = sobran ofertas.
                2) salario: 1 = sueldos muy bajos, 5 = sueldos medios, 10 = sueldos muy altos.
                3) crecimiento: 1 = el sector se reduce, 5 = estable, 10 = crece muy rápido en los próximos 5 años.
                4) poca competencia: 1 = hay demasiados profesionales para pocos puestos, 10 = faltan profesionales.
                Si la información no dice nada sobre un criterio, usa 5.
                Información de internet:
                %s
                Responde SOLO los cuatro números separados por comas, en ese orden, sin texto.
                """.formatted(career.getName(),
                career.getArea() == null ? "General" : career.getArea(), found);
        return scoresToIndex(llm.generate(SYSTEM, prompt, 50));
    }

    private String searchWeb(String query) {
        if (searchApiKey == null || searchApiKey.isBlank()) {
            log.warn("TAVILY_API_KEY no configurada: no se puede buscar en internet");
            return "";
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(searchApiKey);
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(searchUrl,
                    new HttpEntity<>(Map.of("query", query, "max_results", 5), headers), Map.class);
            Object results = response.getBody() == null ? null : response.getBody().get("results");
            if (!(results instanceof List<?> list)) return "";
            StringBuilder sb = new StringBuilder();
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    String content = String.valueOf(m.get("content"));
                    sb.append("- ").append(m.get("title")).append(": ")
                            .append(content.length() > 500 ? content.substring(0, 500) : content).append("\n");
                }
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("Falló la búsqueda web para '{}': {}", query, e.getMessage());
            return "";
        }
    }

    @Override
    public String generateDayInTheLife(Career career) {
        String prompt = "Describe un día típico en la vida de un profesional de " + career.getName() + 
                " en Perú. Menciónalo en formato de línea de tiempo (ej. 8:00 AM, 10:00 AM, etc.). " +
                "Usa un tono inspirador, realista y atractivo para un joven de 17 años. Máximo 150 palabras.";
        return llm.generate(SYSTEM, prompt, 400);
    }

    @Override
    public String explainSimply(Career career) {
        String prompt = "Explícame qué hace un profesional de " + career.getName() + 
                " como si tuviera 15 años, usando analogías divertidas y un lenguaje muy sencillo. " +
                "Evita tecnicismos. Máximo 80 palabras.";
        return llm.generate(SYSTEM, prompt, 250);
    }

    @Override
    public String generateRoadmap(TestResult result) {
        String prompt = "Un estudiante obtuvo un perfil con área predominante en " + result.getTopArea() +
                " y le recomendamos las carreras: " + result.getRecommendedCareers() + ". " +
                "Actúa como un orientador vocacional. Arma una ruta de aprendizaje de 3 pasos (Paso 1, Paso 2, Paso 3). " +
                "Dile qué debe aprender primero, qué curso tomar y qué habilidad blanda desarrollar. Sé muy práctico y usa viñetas. Máximo 180 palabras.";
        return llm.generate(SYSTEM, prompt, 500);
    }

    // 🆕 Implementación corregida para múltiples carreras
    @Override
    public String compareCareers(List<Career> careers) {
        if (careers == null || careers.size() < 2) {
            return "⚠️ Se necesitan al menos 2 carreras para comparar.";
        }

        // Construimos una lista de nombres: "Carrera A, Carrera B, Carrera C"
        StringBuilder nombres = new StringBuilder();
        for (int i = 0; i < careers.size(); i++) {
            nombres.append(careers.get(i).getName());
            if (i < careers.size() - 1) nombres.append(", ");
        }

        String prompt = "Compara las siguientes carreras en Perú: " + nombres.toString() + ".\n\n" +
                "Por favor, responde usando EXACTAMENTE este formato:\n" +
                "**1. Futuro a 5 años:**\n[Tu análisis aquí]\n\n" +
                "**2. Dificultad de estudio:**\n[Tu análisis aquí]\n\n" +
                "**3. Consejo final:**\n[Tu consejo aquí]\n\n" +
                "Sé directo, objetivo y no uses más de 150 palabras en total.";
        return llm.generate(SYSTEM, prompt, 450);
    }

    // Aporte de Luis Ttito: texto "Acerca de" de la universidad generado con IA
    @Override
    public String generateUniversityInfo(University uni) {
        String prompt = "Actúa como un orientador vocacional experto. Escribe un párrafo atractivo (máximo 100 palabras) " +
                "para convencer a un estudiante de secundaria de estudiar en la universidad " + uni.getName() +
                " ubicada en " + (uni.getCity() != null ? uni.getCity() : "Perú") + ". " +
                "Destaca sus facultades: " + (uni.getFaculties() != null ? uni.getFaculties() : "diversas áreas") + ". " +
                "Usa un tono inspirador y menciona por qué es una buena opción para su futuro profesional.";
        return llm.generate(SYSTEM, prompt, 300);
    }

    private Double scoresToIndex(String raw) {
        if (LlmClient.isError(raw)) return null;
        List<Integer> scores = new ArrayList<>();
        Matcher m = NUMBER_PATTERN.matcher(raw);
        while (m.find() && scores.size() < 4) scores.add(Integer.parseInt(m.group()));
        if (scores.size() < 4 || scores.stream().anyMatch(v -> v < 1 || v > 10)) return null;
        return Math.round(scores.stream().mapToInt(Integer::intValue).sum() / 40.0 * 100) / 100.0;
    }
}
