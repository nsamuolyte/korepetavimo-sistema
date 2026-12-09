package lt.ispk.korepetavimosistema.ai;

import java.util.List;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.AssignmentRepository;
import lt.ispk.korepetavimosistema.repository.SubmissionRepository;
import lt.ispk.korepetavimosistema.service.LearningAccessService;
import lt.ispk.korepetavimosistema.service.ProgressService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AiUnitTest {
    private final ChatModel chat = mock(ChatModel.class);
    private final EmbeddingModel embedding = mock(EmbeddingModel.class);
    private final AiIndex index = mock(AiIndex.class);
    private final LearningAccessService access = mock(LearningAccessService.class);
    private final ProgressService progress = mock(ProgressService.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);

    private AiGateway gateway(ChatModel model, EmbeddingModel embeddings) {
        var beans = new StaticListableBeanFactory();
        if (model != null) { beans.addBean("chat", model); }
        if (embeddings != null) { beans.addBean("embedding", embeddings); }
        return new AiGateway(beans.getBeanProvider(ChatModel.class), beans.getBeanProvider(EmbeddingModel.class), 1);
    }

    private User student(long id) {
        User user = new User();
        user.setId(id);
        user.setRole(UserRole.STUDENT);
        return user;
    }

    @Test
    void backgroundEmbeddingCanOutlastInteractiveTimeout() {
        List<String> texts = List.of("synthetic");
        when(embedding.embed(texts)).thenAnswer(invocation -> {
            Thread.sleep(1200);
            return List.of(new float[]{1, 0});
        });
        when(embedding.embed("synthetic")).thenAnswer(invocation -> {
            Thread.sleep(1200);
            return new float[]{1, 0};
        });
        try (var handle = new GatewayHandle(gateway(chat, embedding))) {
            assertEquals(1, handle.gateway.embedBatch(texts).size());
            assertThrows(AiUnavailable.class, () -> handle.gateway.embed("synthetic"));
        }
    }

    @Test
    void t09AnswerHasRealCitationAndUnknownTopicIsRejected() {
        try (var ignored = new GatewayHandle(gateway(chat, embedding))) {
            var service = new AiLearningService(ignored.gateway, index, access, progress, assignments, mock(SubmissionRepository.class));
            org.springframework.test.util.ReflectionTestUtils.setField(service, "generalFallback", false);
            when(index.search(1L, "lygtis")).thenReturn(List.of(new AiIndex.Hit("Algebra", "Lygties sprendimas", 12L, null)));
            when(index.stillCurrent(eq(1L), anyList())).thenReturn(true);
            when(chat.call(any(Message[].class))).thenReturn("S1|Lygties sprendimas|Pirmiausia izoliuok nežinomąjį.");
            var answer = service.ask(student(1), "lygtis");
            assertEquals(12L, answer.sources().getFirst().materialId());
            when(index.search(1L, "nežinoma")).thenReturn(List.of());
            assertEquals(AiLearningService.NOT_FOUND, service.ask(student(1), "nežinoma").text());
            assertTrue(AiLearningService.grounded("S2|neegzistuojantis tekstas|Netikra citata", List.of(new AiIndex.Hit("a", "b", 1L, null))).sources().isEmpty());
            assertTrue(AiLearningService.grounded("S1|neegzistuojantis tekstas|Netikras įrodymas", List.of(new AiIndex.Hit("a", "Tikras tekstas", 1L, null))).sources().isEmpty());
        }
    }

    @Test
    void incompleteSourcesAndChangedRevisionAreNotReportedAsMissing() {
        try (var handle = new GatewayHandle(gateway(chat, embedding))) {
            var service = new AiLearningService(handle.gateway, index, access, progress, assignments, mock(SubmissionRepository.class));
            org.springframework.test.util.ReflectionTestUtils.setField(service, "generalFallback", false);
            when(index.search(1L, "tema")).thenReturn(List.of());
            when(index.incomplete(1L)).thenReturn(true);
            assertThrows(AiUnavailable.class, () -> service.ask(student(1), "tema"));
            when(index.incomplete(1L)).thenReturn(false);
            when(index.revision(1L)).thenReturn(1L, 2L);
            assertThrows(AiUnavailable.class, () -> service.ask(student(1), "tema"));
        }
    }

    @Test
    void t10OnlyOwnStudentIdReachesIndexAndForeignProgressIsDenied() {
        try (var handle = new GatewayHandle(gateway(chat, embedding))) {
            var service = new AiLearningService(handle.gateway, index, access, progress, assignments, mock(SubmissionRepository.class));
            org.springframework.test.util.ReflectionTestUtils.setField(service, "generalFallback", false);
            when(index.search(1L, "tema")).thenReturn(List.of());
            service.ask(student(1), "tema");
            verify(index, never()).refresh(anyLong(), anyLong(), any());
            verify(index).search(1L, "tema");
            verify(index, never()).search(eq(2L), anyString());
            assertThrows(ResponseStatusException.class, () -> service.insights(student(1), 2L));
            verifyNoInteractions(progress);
        }
    }

    @Test
    void t11TwoModelImplementationsUseIdenticalBusinessGateway() {
        ChatModel second = mock(ChatModel.class);
        EmbeddingModel secondEmbeddings = mock(EmbeddingModel.class);
        when(chat.call(any(Message[].class))).thenReturn("A");
        when(second.call(any(Message[].class))).thenReturn("B");
        when(embedding.embed("x")).thenReturn(new float[]{1, 0});
        when(secondEmbeddings.embed("x")).thenReturn(new float[]{1, 0, 0});
        try (var a = new GatewayHandle(gateway(chat, embedding)); var b = new GatewayHandle(gateway(second, secondEmbeddings))) {
            assertEquals("A", a.gateway.answer("s", "u"));
            assertEquals("B", b.gateway.answer("s", "u"));
            assertEquals(2, a.gateway.embed("x").length);
            assertEquals(3, b.gateway.embed("x").length);
        }
    }

    @Test
    void t12ProviderFailureReturnsControlledError() {
        when(chat.call(any(Message[].class))).thenThrow(new IllegalStateException("offline"));
        try (var handle = new GatewayHandle(gateway(chat, embedding)); var disabled = new GatewayHandle(gateway(null, null))) {
            assertThrows(AiUnavailable.class, () -> handle.gateway.answer("s", "u"));
            assertFalse(disabled.gateway.enabled());
            assertThrows(AiUnavailable.class, () -> disabled.gateway.answer("s", "u"));
        }
    }

    @Test
    void budgetRejectionDoesNotCallProviderOrOpenCircuit() {
        var beans = new StaticListableBeanFactory();
        beans.addBean("chat", chat);
        beans.addBean("embedding", embedding);
        var budget = mock(AiBudget.class);
        doThrow(new AiBudget.Exhausted()).doThrow(new AiBudget.Exhausted()).doThrow(new AiBudget.Exhausted())
                .doNothing().when(budget).reserve(eq(AiBudget.Lane.INTERACTIVE), anyLong());
        when(chat.call(any(Message[].class))).thenReturn("OK");
        try (var handle = new GatewayHandle(new AiGateway(beans.getBeanProvider(ChatModel.class),
                beans.getBeanProvider(EmbeddingModel.class), 1, budget))) {
            for (int i = 0; i < 3; i++) {
                assertThrows(AiBudget.Exhausted.class, () -> handle.gateway.answer("s", "u"));
            }
            verifyNoInteractions(chat);
            assertEquals("OK", handle.gateway.answer("s", "u"));
        }
    }

    @Test
    void recommendedIdsCannotBeInventedOrDuplicated() {
        var result = AiTutorRanking.parse("999|Netinkamas neegzistuojantis kandidatas šiam mokiniui.|Aiškinu nuo pagrindų.\n"
                + "3|Mokiniui gali tikti aiškinimas nuo pagrindų.|Aiškinu nuo pagrindų.\n"
                + "3|Mokiniui gali tikti aiškinimas nuo pagrindų.|Aiškinu nuo pagrindų.",
                java.util.Map.of(3L, "Aiškinu nuo pagrindų."));
        assertEquals(1, result.size());
        assertEquals(3L, result.getFirst().id());
    }

    @Test
    void tokenChunksAndFiniteVector() {
        String input = "žodis ".repeat(900);
        var chunks = AiText.chunks(input);
        assertTrue(chunks.size() > 1);
        assertTrue(chunks.stream().allMatch(c -> AiContext.tokens(c) <= 500));
        assertEquals("[1.0,0.0]", AiIndex.vector(new float[]{1, 0}));
        assertThrows(AiUnavailable.class, () -> AiIndex.vector(new float[]{Float.NaN}));
    }

    private static class GatewayHandle implements AutoCloseable {
        private final AiGateway gateway;
        GatewayHandle(AiGateway gateway) { this.gateway = gateway; }
        @Override public void close() { gateway.close(); }
    }
}
