package pe.edu.upc.careerpath_ai.ai;

/**
 * Puerto hacia el modelo de lenguaje. El resto de la app no sabe que proveedor hay detras
 * (hoy Claude). Si la generacion falla devuelve un texto que empieza con ERROR_PREFIX.
 */
public interface LlmClient {

    String ERROR_PREFIX = "⚠️";

    String generate(String system, String prompt, int maxTokens);

    static boolean isError(String text) {
        return text == null || text.isBlank() || text.startsWith(ERROR_PREFIX);
    }
}
