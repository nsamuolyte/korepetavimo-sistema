package lt.ispk.korepetavimosistema.ai;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiV5Test {
    @Test void queryCacheIsStudentAndModelScopedAndExpires() {
        var now = new AtomicLong();
        var cache = new AiQueryCache(2, 60, now::get);
        float[] input = {1, 2};
        cache.put(1L, "model", "tema", input);
        input[0] = 9;
        assertArrayEquals(new float[]{1, 2}, cache.get(1L, "model", "tema"), 0);
        cache.get(1L, "model", "tema")[0] = 8;
        assertEquals(1f, cache.get(1L, "model", "tema")[0]);
        assertEquals(0, cache.get(2L, "model", "tema").length);
        assertEquals(0, cache.get(1L, "new", "tema").length);
        cache.put(1L, "model", "blogas", new float[]{Float.NaN});
        assertEquals(0, cache.get(1L, "model", "blogas").length);
        now.addAndGet(TimeUnit.SECONDS.toNanos(60));
        assertEquals(0, cache.get(1L, "model", "tema").length);
    }
    @Test void invalidResponsesCannotIncludeLinksOrOverlongText() {
        var hits = List.of(new AiIndex.Hit("Algebra", "Tikras šaltinio tekstas", 3L, null));
        assertTrue(AiLearningService.grounded("S1|Tikras šaltinio tekstas|https://example.invalid", hits).sources().isEmpty());
        assertTrue(AiLearningService.grounded("S1|Tikras šaltinio tekstas|" + "žodis ".repeat(201), hits).sources().isEmpty());
        assertFalse(AiLearningService.grounded("S1|Tikras šaltinio tekstas|Paaiškinimas", hits).sources().isEmpty());
    }
    @Test void lexicalAndSafetyRules() {
        assertEquals("fotosintezė OR augaluose", AiSearchTerms.lexical("Kaip, prašau, paaiškink fotosintezė augaluose"));
        assertTrue(AiAnswerPolicy.crisis("Noriu nusižudyti"));
        assertFalse(AiAnswerPolicy.crisis("Kokia yra fotosintezės reikšmė?"));
        assertTrue(AiAnswerPolicy.safetySignal(" SAUGA "));
        assertEquals("[banko sąskaita] [telefonas] [el. paštas]", AiPrivacy.redact("LT12 1234 5678 9012 3456 0 61234567 ž@p.lt"));
    }
    @Test void lithuanianPrefixQueryHandlesCasualInput() {
        assertEquals("vektor:*", AiSearchTerms.prefixQuery("nesuprantu as tos sudinos vektorių temos"));
        assertEquals("vektor:*", AiSearchTerms.prefixQuery("nesuprantu as tos sudinos vektoriu temos"));
        assertEquals("", AiSearchTerms.prefixQuery("kaip paaiškink?"));
    }
}
