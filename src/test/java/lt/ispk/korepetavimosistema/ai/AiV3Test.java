package lt.ispk.korepetavimosistema.ai;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class AiV3Test {
    @Test
    void sourceChangeClearsConversationAndConcurrentTurnIsRejected() {
        var conversation = AiConversation.of(new MockHttpSession(), 1L);
        var id = conversation.create();
        assertEquals("", conversation.begin(id, 1));
        assertThrows(ResponseStatusException.class, () -> conversation.begin(id, 1));
        conversation.remember(id, "tema", "ankstesnis atsakymas");
        conversation.end(id);
        assertTrue(conversation.begin(id, 1).contains("ankstesnis atsakymas"));
        conversation.end(id);
        assertEquals("", conversation.begin(id, 2));
        conversation.end(id);
    }

    @Test
    void activeConversationIsNotEvicted() {
        var conversation = AiConversation.of(new MockHttpSession(), 1L);
        var id = conversation.create();
        conversation.begin(id, 1);
        for (int i = 0; i < 10; i++) { conversation.create(); }
        conversation.remember(id, "tema", "atsakymas");
        conversation.end(id);
        assertTrue(conversation.context(id).contains("atsakymas"));
    }

    @Test
    void separateCircuitsRecoverAndDoNotResetEachOther() {
        var now = new AtomicLong();
        var indexing = new AiCircuit(now::get);
        var chat = new AiCircuit(now::get);
        indexing.failure(); indexing.failure(); indexing.failure();
        chat.success();
        assertTrue(indexing.blocked());
        assertFalse(chat.blocked());
        now.addAndGet(TimeUnit.SECONDS.toNanos(20));
        assertFalse(indexing.blocked());
        indexing.failure();
        assertTrue(indexing.blocked());
        now.addAndGet(TimeUnit.SECONDS.toNanos(20));
        indexing.success();
        indexing.failure();
        assertFalse(indexing.blocked());
    }

    @Test
    void repeatedCitationCannotBypassLineLimitAndExtraDelimiterIsInvalid() {
        var hit = new AiIndex.Hit("Algebra", "Tikras šaltinio tekstas", 3L, null);
        String line = "S1|Tikras šaltinio tekstas|Paaiškinimas";
        assertFalse(AiLearningService.grounded(line, List.of(hit)).sources().isEmpty());
        assertTrue(AiLearningService.grounded((line + "\n").repeat(6), List.of(hit)).sources().isEmpty());
        assertTrue(AiLearningService.grounded(line + "|papildomas", List.of(hit)).sources().isEmpty());
    }
}
