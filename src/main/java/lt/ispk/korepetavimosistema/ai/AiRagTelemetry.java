package lt.ispk.korepetavimosistema.ai;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Technical metadata only. No question, answer, user identity or document text. */
@Component
public class AiRagTelemetry {
    private static final Logger LOG = LoggerFactory.getLogger(AiRagTelemetry.class);
    private static final ThreadLocal<Trace> CURRENT = new ThreadLocal<>();
    private final JdbcTemplate db;
    @Value("${app.ai.rag-log-enabled:false}") private boolean enabled;
    @Value("${app.ai.eval-trace:false}") private boolean eval;
    @Value("${spring.ai.model.chat:none}") private String provider;
    @Value("${spring.ai.openai.chat.model:unknown}") private String openAiChat;
    @Value("${spring.ai.ollama.chat.model:unknown}") private String ollamaChat;
    @Value("${AI_GROQ_CHAT_MODEL:openai/gpt-oss-20b}") private String groqChat;
    @Value("${spring.ai.model.embedding:none}") private String embeddingProvider;
    @Value("${spring.ai.openai.embedding.model:unknown}") private String openAiEmbedding;
    @Value("${spring.ai.ollama.embedding.model:unknown}") private String ollamaEmbedding;

    public AiRagTelemetry(JdbcTemplate db) { this.db = db; }

    static final class Trace {
        final UUID id = UUID.randomUUID();
        final long started = System.nanoTime();
        long retrievalMs;
        long embeddingMs;
        boolean cacheHit;
        int inputTokensEstimate;
        int outputTokensEstimate;
        long generationMs;
        int retrieved;
        int tokens;
        int citations;
        String status = "ERROR";
        String actualProvider;
        String actualModel;
        boolean fallback;
        boolean lexicalFallback;
        List<String> keys = List.of();
    }

    Trace begin() {
        Trace trace = new Trace();
        CURRENT.set(trace);
        return trace;
    }

    static void retrieval(long started, List<AiIndex.Hit> hits) {
        Trace t = CURRENT.get();
        if (t == null) { return; }
        t.retrievalMs = millis(started);
        t.retrieved = hits.size();
        t.keys = hits.stream().map(h -> h.materialId() != null ? "M" + h.materialId() : "N" + h.noteId())
                .distinct().toList();
    }

    static void context(int tokens) {
        Trace t = CURRENT.get();
        if (t != null) { t.tokens = tokens; }
    }

    static void embedding(long started, boolean cached) {
        Trace t = CURRENT.get();
        if (t != null) { t.embeddingMs = millis(started); t.cacheHit = cached; }
    }

    static void modelTokens(String instruction, String input, String output) {
        Trace t = CURRENT.get();
        if (t != null) {
            try {
                t.inputTokensEstimate = AiContext.tokens(instruction) + AiContext.tokens(input);
                t.outputTokensEstimate = output == null ? 0 : AiContext.tokens(output);
            } catch (RuntimeException e) {
                LOG.warn("RAG žetonų įverčio klaida: {}", e.getClass().getSimpleName());
            }
        }
    }

    static void lexicalFallback() {
        Trace t = CURRENT.get();
        if (t != null) { t.lexicalFallback = true; }
    }

    static void actualChat(String provider, String model, boolean fallback) {
        Trace t = CURRENT.get();
        if (t != null) { t.actualProvider = provider; t.actualModel = model; t.fallback = fallback; }
    }

    private String actualProvider(Trace t) { return t.actualProvider == null ? provider : t.actualProvider; }
    private String actualModel(Trace t) {
        if (t.actualModel != null) { return t.actualModel; }
        return switch (actualProvider(t)) {
            case "ollama" -> ollamaChat;
            case "groq" -> groqChat;
            default -> openAiChat;
        };
    }

    static void generation(long started) {
        Trace t = CURRENT.get();
        if (t != null) { t.generationMs = millis(started); }
    }

    private static long millis(long start) { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start); }

    void evalHeaders(Trace t, jakarta.servlet.http.HttpServletResponse response) {
        if (eval) {
            response.setHeader("X-RAG-Eval-Sources", String.join(",", t.keys));
            response.setHeader("X-RAG-Eval-Provider", actualProvider(t));
            response.setHeader("X-RAG-Eval-Fallback", Boolean.toString(t.fallback));
            response.setHeader("X-RAG-Eval-Lexical-Fallback", Boolean.toString(t.lexicalFallback));
        }
    }

    void finish(Trace t) {
        CURRENT.remove();
        if (!enabled) { return; }
        try {
            db.update("""
                    INSERT INTO rag_query_log(id,chat_provider,chat_model,embedding_model,latency_ms,
                        retrieval_ms,embedding_ms,cache_hit,generation_ms,retrieved_chunks,context_tokens,
                        input_tokens_estimate,output_tokens_estimate,citation_count,status,retrieved_source_keys,fallback_used,lexical_fallback)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, t.id, actualProvider(t), actualModel(t),
                    "ollama".equals(embeddingProvider) ? ollamaEmbedding : openAiEmbedding,
                    millis(t.started), t.retrievalMs, t.embeddingMs, t.cacheHit, t.generationMs, t.retrieved, t.tokens,
                    t.inputTokensEstimate, t.outputTokensEstimate, t.citations, t.status,
                    eval ? String.join(",", t.keys) : "", t.fallback, t.lexicalFallback);
        } catch (RuntimeException e) {
            // Monitoring failure must not break core application or hide original DI response.
            LOG.warn("RAG metrikų įrašymas nepavyko: {}", e.getClass().getSimpleName());
        }
    }
}
