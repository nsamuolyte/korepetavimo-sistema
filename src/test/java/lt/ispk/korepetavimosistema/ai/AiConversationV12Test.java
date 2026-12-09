package lt.ispk.korepetavimosistema.ai;

import java.util.List;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.AssignmentRepository;
import lt.ispk.korepetavimosistema.repository.SubmissionRepository;
import lt.ispk.korepetavimosistema.service.LearningAccessService;
import lt.ispk.korepetavimosistema.service.ProgressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AiConversationV12Test {
    private final AiGateway ai = mock(AiGateway.class);
    private final AiIndex index = mock(AiIndex.class);
    private final User student = new User();
    private final AiLearningService learning = new AiLearningService(ai, index,
            mock(LearningAccessService.class), mock(ProgressService.class),
            mock(AssignmentRepository.class), mock(SubmissionRepository.class));

    @BeforeEach void setup() {
        student.setId(1L);
        student.setRole(UserRole.STUDENT);
        when(ai.chatEnabled()).thenReturn(true);
        when(ai.enabled()).thenReturn(true);
        when(ai.withinAssistantBudget(any())).thenAnswer(i -> ((java.util.function.Supplier<?>) i.getArgument(0)).get());
        when(index.search(1L, "kiek yra 2+3?")).thenReturn(List.of());
    }

    @Test void noHitsStillSendFullPromptWithMostRecentHistory() {
        String history = "SENIAUSIAS" + "x".repeat(1300) + "NAUJAUSIAS";
        when(ai.answerAssistant(anyString(), anyString(), eq(true))).thenReturn("BENDRA|2 + 3 = 5.");
        var answer = learning.ask(student, "kiek yra 2+3?", history);
        assertTrue(answer.text().contains("2 + 3 = 5"));
        assertTrue(answer.text().startsWith(AiLearningService.GENERAL_PREFIX));
        assertTrue(answer.sources().isEmpty());
        var data = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(ai).answerAssistant(contains("BENDRA"), data.capture(), eq(true));
        assertTrue(data.getValue().contains(AiHistory.latest(history)));
        assertFalse(data.getValue().contains("SENIAUSIAS"));
        assertTrue(data.getValue().contains("Tinkamų fragmentų nerasta."));
        assertTrue(data.getValue().endsWith("kiek yra 2+3?"));
    }

    @Test void subjectFilterAndHistoryAndSourcesAreSentTogether() {
        var hits = List.of(new AiIndex.Hit("Vektoriai", "Vektorius turi kryptį ir ilgį.", 4L, null));
        when(index.search(1L, "vektoriai", "vektoriai", "Matematika")).thenReturn(hits);
        when(index.stillCurrent(1L, hits)).thenReturn(true);
        when(ai.answerAssistant(anyString(), anyString(), eq(true)))
                .thenReturn("S1|Vektorius turi kryptį ir ilgį.|Vektorius turi kryptį ir ilgį.");
        assertEquals(4L, learning.ask(student, "vektoriai", "ankstesnis klausimas", "Matematika").sources().getFirst().materialId());
        verify(ai).answerAssistant(anyString(), argThat(s -> s.contains("ankstesnis klausimas")
                && s.contains("Vektorius turi kryptį ir ilgį.") && s.contains("Matematika")), eq(true));
    }

    @Test void degradedRetrievalStillAllowsGeneralButNotInventedStudentFacts() {
        when(index.search(1L, "kiek yra 2+3?")).thenThrow(new AiUnavailable());
        when(ai.answerAssistant(anyString(), anyString(), eq(true))).thenReturn("BENDRA|5", "NERASTA");
        assertTrue(learning.ask(student, "kiek yra 2+3?").text().contains("Paieška laikinai nepasiekiama"));
        assertThrows(AiUnavailable.class, () -> learning.ask(student, "kiek yra 2+3?"));
    }

    @Test void strictEvaluationAndGeneralOutputValidationRemainSeparate() {
        ReflectionTestUtils.setField(learning, "generalFallback", false);
        assertEquals(AiLearningService.NOT_FOUND, learning.ask(student, "kiek yra 2+3?").text());
        verify(ai, never()).answerAssistant(anyString(), anyString(), anyBoolean());
        assertThrows(AiUnavailable.class, () -> AiLearningService.general("BENDRA|Netikra citata [S1]", false));
        assertThrows(AiUnavailable.class, () -> AiLearningService.general("BENDRA|https://example.invalid", false));
    }

    @Test void historyIsBoundedAndIsolatedAndSurvivesSubjectUse() {
        var session = new MockHttpSession();
        var c = AiConversation.of(session, 1L);
        var id = c.create();
        c.begin(id, 1L);
        c.remember(id, "senas", "x".repeat(1100));
        c.remember(id, "naujas", "atsakymas");
        c.end(id);
        String context = c.begin(id, 1L);
        assertTrue(context.length() <= 1000);
        assertTrue(context.endsWith("atsakymas"));
        assertFalse(context.contains("senas"));
        c.end(id);
        assertEquals("", c.begin(id, 2L));
        c.end(id);
        var other = AiConversation.of(session, 2L);
        assertThrows(IllegalArgumentException.class, () -> other.context(id));
    }
}
