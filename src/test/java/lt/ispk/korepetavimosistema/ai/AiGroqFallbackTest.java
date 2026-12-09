package lt.ispk.korepetavimosistema.ai;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiGroqFallbackTest {
    private final ChatModel local = mock(ChatModel.class);
    private final ChatModel cloud = mock(ChatModel.class);
    private final AiGroq groq = mock(AiGroq.class);
    private final AiBudget budget = mock(AiBudget.class);
    private AiGateway gateway;

    @BeforeEach
    void setup() {
        var beans = new StaticListableBeanFactory();
        beans.addBean("local", local);
        beans.addBean("embedding", mock(EmbeddingModel.class));
        gateway = new AiGateway(beans.getBeanProvider(ChatModel.class), beans.getBeanProvider(EmbeddingModel.class), 2, budget);
        gateway.configureGroq(groq);
        ReflectionTestUtils.setField(gateway, "configuredProvider", "ollama");
        ReflectionTestUtils.setField(gateway, "cloudFallback", true);
        when(groq.available()).thenReturn(true);
        when(groq.client()).thenReturn(cloud);
        when(cloud.call(any(Message[].class))).thenReturn("cloud");
    }

    @AfterEach void close() { gateway.close(); }

    @Test void assistantCanPreferGroqWithTheFullPrompt() {
        assertEquals("cloud", gateway.answerAssistant("system", "sources + history + question", true));
        verifyNoInteractions(local);
        verify(cloud).call(any(Message[].class));
    }

    @Test void preferredCloudFailureUsesLocalOnce() {
        when(cloud.call(any(Message[].class))).thenThrow(new IllegalStateException("offline"));
        when(local.call(any(Message[].class))).thenReturn("local");
        assertEquals("local", gateway.answerAssistant("system", "full prompt", true));
        verify(cloud, times(1)).call(any(Message[].class));
        verify(local, times(1)).call(any(Message[].class));
    }

    @Test void healthyLocalDoesNotUseCloud() {
        when(local.call(any(Message[].class))).thenReturn("local");
        assertEquals("local", gateway.answer("system", "synthetic"));
        verifyNoInteractions(cloud);
    }

    @Test void providerFailureAndBlankReplyUseSameCloudModel() {
        when(local.call(any(Message[].class))).thenThrow(new IllegalStateException("offline")).thenReturn(" ");
        assertEquals("cloud", gateway.answer("system", "synthetic"));
        assertEquals("cloud", gateway.answer("system", "synthetic"));
        verify(cloud, times(2)).call(any(Message[].class));
    }

    @Test void localTimeoutReservesTimeForFallback() {
        ReflectionTestUtils.setField(gateway, "localTimeoutMs", 100L);
        when(local.call(any(Message[].class))).thenAnswer(invocation -> { Thread.sleep(1000); return "late"; });
        assertEquals("cloud", gateway.withinAssistantBudget(() -> gateway.answer("system", "synthetic")));
    }

    @Test void disabledFallbackAndQuotaNeverSendCloudPrompt() {
        when(local.call(any(Message[].class))).thenThrow(new IllegalStateException("offline"));
        ReflectionTestUtils.setField(gateway, "cloudFallback", false);
        assertThrows(AiUnavailable.class, () -> gateway.answer("system", "synthetic"));
        ReflectionTestUtils.setField(gateway, "cloudFallback", true);
        doThrow(new AiBudget.Exhausted()).when(budget).reserve(eq(AiBudget.Lane.INTERACTIVE), anyLong());
        assertThrows(AiBudget.Exhausted.class, () -> gateway.answer("system", "synthetic"));
        verifyNoInteractions(cloud);
    }

    @Test void prodUsesOnlyGroqAndCloudFailureIsControlled() {
        ReflectionTestUtils.setField(gateway, "configuredProvider", "groq");
        assertTrue(gateway.enabled());
        assertEquals("cloud", gateway.answer("system", "synthetic"));
        when(cloud.call(any(Message[].class))).thenThrow(new IllegalStateException("offline"));
        assertThrows(AiUnavailable.class, () -> gateway.answer("system", "synthetic"));
        verifyNoInteractions(local);
    }
}
