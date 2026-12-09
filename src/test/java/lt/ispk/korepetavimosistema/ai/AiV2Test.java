package lt.ispk.korepetavimosistema.ai;

import java.time.LocalDate;
import java.util.List;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.ProgressNote;
import lt.ispk.korepetavimosistema.model.Submission;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiV2Test {
    @Test
    void conversationOwnerAndSeparateThreads() {
        var session = new MockHttpSession();
        var a = AiConversation.of(session, 1L);
        var id = a.create();
        a.remember(id, "Algebra", "Lygties paaiškinimas");
        assertTrue(a.context(id).contains("Algebra"));
        assertEquals("", a.context(a.create()));
        assertThrows(IllegalArgumentException.class, () -> AiConversation.of(new MockHttpSession(), 1L).context(id));
        assertThrows(IllegalArgumentException.class, () -> AiConversation.of(session, 2L).context(id));
    }

    @Test
    void recognizesExplicitGradeRanges() {
        assertEquals(1, AiTutorService.levelMatch("5–8 klasės", "7 klasė"));
        assertEquals(-1, AiTutorService.levelMatch("5–8 klasės", "10 klasė"));
        assertEquals(0, AiTutorService.levelMatch("Mokyklinis lygis", "10 klasė"));
    }

    @Test
    void progressMetricsUseActualSubmissionsAndNotInventedTrend() {
        LocalDate today = LocalDate.of(2026, 12, 9);
        Assignment a = mock(Assignment.class);
        Assignment b = mock(Assignment.class);
        when(a.getId()).thenReturn(1L);
        when(b.getId()).thenReturn(2L);
        when(b.getDueDate()).thenReturn(today.minusDays(1));
        Submission submitted = mock(Submission.class);
        when(submitted.getAssignment()).thenReturn(a);
        when(submitted.getGrade()).thenReturn(8);
        when(submitted.getGradedAt()).thenReturn(today.atStartOfDay());
        ProgressNote note = mock(ProgressNote.class);
        when(note.getTopic()).thenReturn("Algebra");
        when(note.getScore()).thenReturn(6);
        var summary = AiProgressMetrics.calculate(List.of(a,b), List.of(submitted), List.of(submitted), List.of(note), today);
        assertEquals(2, summary.tasks());
        assertEquals(1, summary.submitted());
        assertEquals(1, summary.overdue());
        assertEquals(8.0, summary.average());
        assertNull(summary.change30Days());
        assertEquals(6.0, summary.topics().getFirst().average());
    }

    @Test
    void privacyMasksContactsAndRejectsZeroVector() {
        String text = AiPrivacy.redact("a@b.lt +370 61234567 12345678901");
        assertFalse(text.contains("a@b.lt"));
        assertFalse(text.contains("61234567"));
        assertFalse(text.contains("12345678901"));
        assertThrows(AiUnavailable.class, () -> AiIndex.vector(new float[]{0,0}));
    }
}
