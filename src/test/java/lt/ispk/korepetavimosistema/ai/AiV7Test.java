package lt.ispk.korepetavimosistema.ai;

import java.util.ArrayList;
import java.util.List;
import lt.ispk.korepetavimosistema.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiV7Test {
    @Test
    void contextBudgetKeepsCitationLabelsAligned() {
        List<AiIndex.Hit> hits = new ArrayList<>();
        for (long i=1;i<=8;i++) {
            hits.add(new AiIndex.Hit("Tema " + i, "Matematikos formulė. ".repeat(90), i, null));
        }
        var built = AiContext.build(hits);
        assertTrue(built.tokens()<=3000);
        assertFalse(built.hits().isEmpty());
        for (int i=0;i<built.hits().size();i++) {
            assertTrue(built.text().contains("[S"+(i+1)+"] "+built.hits().get(i).title()));
        }
        assertEquals(0,AiContext.build(List.of()).tokens());
    }

    @Test
    void masksKnownParticipantNamesWithoutSubstringReplacement() {
        User u=new User(); u.setFirstName("Jonas"); u.setLastName("Petraitis");
        assertEquals("[vardas] [vardas], jonasaitis; [el. paštas]", AiPrivacy.redactNames(
                "JONAS Petraitis, jonasaitis; a@b.lt", AiKnownNames.of(u)));
    }

    @Test
    void mixedProvidersRequireKeyOnlyForOpenAiOperation() {
        ChatModel chat=mock(ChatModel.class); EmbeddingModel embeddings=mock(EmbeddingModel.class);
        when(chat.call(any(Message[].class))).thenReturn("Atsakymas");
        when(embeddings.embed("tema")).thenReturn(new float[]{1,0});
        var beans=new StaticListableBeanFactory(); beans.addBean("chat",chat); beans.addBean("embedding",embeddings);
        var ai=new AiGateway(beans.getBeanProvider(ChatModel.class),beans.getBeanProvider(EmbeddingModel.class),1);
        try {
            ReflectionTestUtils.setField(ai,"configuredProvider","ollama");
            ReflectionTestUtils.setField(ai,"embeddingProvider","openai");
            ReflectionTestUtils.setField(ai,"apiKey","replace-me");
            assertFalse(ai.enabled());
            assertThrows(AiUnavailable.class,()->ai.embed("tema"));
            assertEquals("Atsakymas",ai.answer("instrukcija","tema"));
            verifyNoInteractions(embeddings);
            ReflectionTestUtils.setField(ai,"apiKey","synthetic-test-key");
            assertTrue(ai.enabled());
            assertArrayEquals(new float[]{1,0},ai.embed("tema"));
        } finally { ai.close(); }
    }
}
