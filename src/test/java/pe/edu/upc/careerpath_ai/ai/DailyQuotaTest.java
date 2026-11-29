package pe.edu.upc.careerpath_ai.ai;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class DailyQuotaTest {

    @Test
    void cadaClaveTieneSuPropioLimiteYSeReiniciaAlDiaSiguiente() {
        Clock lunes = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);
        DailyQuota quota = new DailyQuota(lunes);

        assertTrue(quota.tryConsume("ana", 1));
        assertFalse(quota.tryConsume("ana", 1));
        assertTrue(quota.tryConsume("beto", 1));

        DailyQuota martes = new DailyQuota(Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC));
        assertTrue(martes.tryConsume("ana", 1));
    }
}
