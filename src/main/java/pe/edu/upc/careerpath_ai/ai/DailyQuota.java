package pe.edu.upc.careerpath_ai.ai;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/** Contador diario en memoria: se reinicia al cambiar de dia. Protege los creditos de la API. */
public class DailyQuota {

    private final Clock clock;
    private final Map<String, Integer> counts = new HashMap<>();
    private LocalDate day;

    public DailyQuota() {
        this(Clock.systemDefaultZone());
    }

    public DailyQuota(Clock clock) {
        this.clock = clock;
    }

    /** Suma uno a la clave si no supero el limite. Devuelve false si ya se agoto. */
    public synchronized boolean tryConsume(String key, int limit) {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            counts.clear();
            day = today;
        }
        int used = counts.getOrDefault(key, 0);
        if (used >= limit) return false;
        counts.put(key, used + 1);
        return true;
    }
}
