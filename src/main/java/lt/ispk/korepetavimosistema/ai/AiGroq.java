package lt.ispk.korepetavimosistema.ai;

import java.time.Duration;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Dedicated cloud chat client; never used for embeddings. No secrets in code. */
@Component
class AiGroq {
    private final String key;
    private final String model;
    private final String reasoning;
    private ChatModel client;

    AiGroq(@Value("${GROQ_API_KEY:}") String key,
           @Value("${AI_GROQ_CHAT_MODEL:openai/gpt-oss-20b}") String model,
           @Value("${AI_GROQ_REASONING:low}") String reasoning) {
        this.key = key;
        this.model = model;
        this.reasoning = reasoning;
    }

    boolean available() {
        return key != null && !key.isBlank() && !"replace-me".equals(key);
    }

    String modelName() { return model; }

    synchronized ChatModel client() {
        if (!available()) { throw new AiUnavailable("Groq API raktas nesukonfigūruotas."); }
        if (client == null) {
            var options = OpenAiChatOptions.builder()
                    .baseUrl("https://api.groq.com/openai/v1")
                    .apiKey(key).model(model).temperature(0.2)
                    .maxCompletionTokens(1600).maxRetries(0)
                    .reasoningEffort(reasoning).timeout(Duration.ofSeconds(5)).build();
            client = OpenAiChatModel.builder().options(options).build();
        }
        return client;
    }
}
