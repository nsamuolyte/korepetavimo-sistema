package lt.ispk.korepetavimosistema.ai;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.function.Supplier;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;

/** Verslo logika nepriklauso nuo DI tiekėjo. Ribotas lygiagretumas ir laukimo trukmė. */
@Service
public class AiGateway {
    private static final Logger LOG = LoggerFactory.getLogger(AiGateway.class);
    private final ObjectProvider<ChatModel> chat;
    private final ObjectProvider<EmbeddingModel> embeddings;
    private final long timeout;
    @Value("${app.ai.index-timeout-seconds:60}")
    private long indexTimeoutSeconds = 60;
    @Value("${app.ai.query-timeout-ms:2500}")
    private long queryTimeoutMs = 2500;
    private static final long CLOUD_RESERVE_MS = 2000;
    private final AiBudget budget;
    private final ThreadLocal<Long> deadline = new ThreadLocal<>();
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(4, 8, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), new ThreadPoolExecutor.AbortPolicy());

    private final ThreadPoolExecutor queryExecutor = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2), new ThreadPoolExecutor.AbortPolicy());
    private final ThreadPoolExecutor indexingExecutor = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2), new ThreadPoolExecutor.AbortPolicy());
    private final AiCircuit chatCircuit = new AiCircuit();
    private final AiCircuit groqCircuit = new AiCircuit();
    private final ThreadPoolExecutor cloudExecutor = new ThreadPoolExecutor(2, 4, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(4), new ThreadPoolExecutor.AbortPolicy());
    private AiGroq groq;
    @Value("${app.ai.cloud-fallback:false}")
    private boolean cloudFallback;
    @Value("${app.ai.local-chat-timeout-ms:2000}")
    private long localTimeoutMs = 2000;

    @Autowired
    void configureGroq(AiGroq provider) { this.groq = provider; }

    /** Only provider failures can trigger a cloud fallback, not authorization or quota failures. */
    static final class ProviderFailure extends AiUnavailable { }

    private boolean fallbackEnabled() {
        return cloudFallback && "ollama".equals(configuredProvider) && groq != null && groq.available();
    }

    private boolean groqPrimary() { return "groq".equals(configuredProvider); }

    boolean cloudChatConfigured() { return groqPrimary() ? groq != null && groq.available() : fallbackEnabled(); }
    private final AiCircuit queryCircuit = new AiCircuit();
    private final AiCircuit indexCircuit = new AiCircuit();
    @Value("${spring.ai.model.chat:none}")
    private String configuredProvider;
    @Value("${spring.ai.model.embedding:none}")
    private String embeddingProvider;
    @Value("${spring.ai.openai.api-key:}")
    private String apiKey;

    private boolean missingKey(String provider) {
        return "openai".equalsIgnoreCase(provider) && (apiKey == null || apiKey.isBlank()
                || "missing-api-key".equals(apiKey) || "replace-me".equals(apiKey));
    }

    public AiGateway(ObjectProvider<ChatModel> chat, ObjectProvider<EmbeddingModel> embeddings,
                     @Value("${app.ai.timeout-seconds:5}") long timeout) {
        this(chat, embeddings, timeout, null);
    }

    @Autowired
    public AiGateway(ObjectProvider<ChatModel> chat, ObjectProvider<EmbeddingModel> embeddings,
                     @Value("${app.ai.timeout-seconds:5}") long timeout, AiBudget budget) {
        this.chat = chat;
        this.embeddings = embeddings;
        this.timeout = Math.max(1, Math.min(60, timeout));
        this.budget = budget;
    }

    public boolean chatEnabled() {
        if (missingKey(configuredProvider)) { return false; }
        try {
            return groqPrimary() ? groq != null && groq.available()
                    : chat.getIfAvailable() != null || fallbackEnabled();
        } catch (RuntimeException e) { return false; }
    }

    public boolean enabled() {
        try { return chatEnabled() && !missingKey(embeddingProvider) && embeddings.getIfAvailable() != null; }
        catch (RuntimeException e) { return false; }
    }

    /** Asistento užklausa su identišku pilnu promptu; galima iškart rinktis Groq. */
    public String answerAssistant(String instruction, String data, boolean preferGroq) {
        if (!preferGroq || !cloudChatConfigured() || groqPrimary()) { return answer(instruction, data); }
        String safe = AiPrivacy.limit(data, 40000);
        String result;
        try {
            result = cloudAnswer(instruction, safe, false);
        } catch (ProviderFailure failure) {
            if (Thread.currentThread().isInterrupted()) { throw failure; }
            // TEST can still use its local model if the preferred Groq request fails.
            // Do not call answer() here: it could retry the failed cloud provider.
            LOG.info("Groq nepasiekiamas; bandomas lokalus DI modelis.");
            AiRagTelemetry.actualChat(configuredProvider, null, true);
            result = bounded(() -> invokeChat(chat.getIfAvailable(), instruction, safe), executor,
                    chatCircuit, configuredProvider, TimeUnit.SECONDS.toMillis(timeout));
        }
        AiRagTelemetry.modelTokens(instruction, safe, result);
        return result;
    }

    public String answer(String instruction, String data) {
        String safe = AiPrivacy.limit(data, 40000);
        String answer;
        if (groqPrimary()) {
            answer = cloudAnswer(instruction, safe);
        } else {
            try {
                long limit = localChatLimit();
                if (limit <= 0) { throw new ProviderFailure(); }
                AiRagTelemetry.actualChat(configuredProvider, null, false);
                answer = bounded(() -> invokeChat(chat.getIfAvailable(), instruction, safe),
                        executor, chatCircuit, configuredProvider, limit);
            } catch (ProviderFailure failure) {
                if (!fallbackEnabled() || Thread.currentThread().isInterrupted()) { throw failure; }
                LOG.info("Lokalus DI nepasiekiamas; naudojamas sukonfigūruotas Groq atsarginis modelis.");
                answer = cloudAnswer(instruction, safe);
            }
        }
        AiRagTelemetry.modelTokens(instruction, safe, answer);
        return answer;
    }

    private long localChatLimit() {
        long limit = TimeUnit.SECONDS.toMillis(timeout);
        if (!fallbackEnabled()) { return limit; }
        limit = Math.min(limit, Math.max(100, Math.min(localTimeoutMs, 3000)));
        Long end = deadline.get();
        if (end != null) {
            long remainingMs = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime());
            limit = Math.min(limit, remainingMs - CLOUD_RESERVE_MS);
        }
        return limit;
    }

    private String cloudAnswer(String instruction, String safe) {
        return cloudAnswer(instruction, safe, !groqPrimary());
    }

    private String cloudAnswer(String instruction, String safe, boolean fallback) {
        if (groq == null || !groq.available()) { throw new AiUnavailable("Groq API raktas nesukonfigūruotas."); }
        AiRagTelemetry.actualChat("groq", groq.modelName(), fallback);
        return bounded(() -> invokeChat(groq.client(), instruction, safe), cloudExecutor, groqCircuit,
                "groq", TimeUnit.SECONDS.toMillis(timeout));
    }

    private String invokeChat(ChatModel model, String instruction, String safe) {
        if (model == null) { throw new ProviderFailure(); }
        reserve(AiBudget.Lane.INTERACTIVE, (long) instruction.length() + safe.length());
        String result = model.call(new SystemMessage(instruction), new UserMessage(safe));
        if (result == null || result.isBlank()) { throw new ProviderFailure(); }
        return result.strip();
    }

    public float[] embed(String text) {
        return bounded(() -> {
            EmbeddingModel model = embeddings.getIfAvailable();
            if (model == null) { throw new AiUnavailable(); }
            reserve(AiBudget.Lane.INTERACTIVE, text.length());
            return model.embed(text);
        }, queryExecutor, queryCircuit, embeddingProvider, cloudChatConfigured()
                ? Math.min(Math.max(100L, Math.min(queryTimeoutMs, 3500L)), TimeUnit.SECONDS.toMillis(timeout))
                : TimeUnit.SECONDS.toMillis(timeout));
    }

    public List<float[]> embedBatch(List<String> texts) {
        return bounded(() -> {
            EmbeddingModel model = embeddings.getIfAvailable();
            if (model == null) { throw new AiUnavailable(); }
            reserve(AiBudget.Lane.INDEX, texts.stream().mapToLong(String::length).sum());
            return model.embed(texts);
        }, indexingExecutor, indexCircuit, embeddingProvider,
                TimeUnit.SECONDS.toMillis(Math.max(1, Math.min(120, indexTimeoutSeconds))));
    }

    private void reserve(AiBudget.Lane lane, long chars) {
        if (budget != null) { budget.reserve(lane, chars); }
    }

    /** Bendra asistento užklausos DI operacijų laiko riba, o ne po 5 s kiekvienai. */
    public <T> T withinAssistantBudget(Supplier<T> operation) {
        deadline.set(System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(5500));
        try { return operation.get(); }
        finally { deadline.remove(); }
    }

    private <T> T bounded(Supplier<T> operation, ThreadPoolExecutor pool, AiCircuit circuit, String provider,
                          long timeoutMs) {
        if (missingKey(provider) || circuit.blocked()) { throw new ProviderFailure(); }
        long started = System.nanoTime();
        long nanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        Long end = deadline.get();
        if (end != null) { nanos = Math.min(nanos, end - System.nanoTime()); }
        if (nanos <= 0) { throw new AiUnavailable(); }
        Future<T> future;
        try {
            future = pool.submit(operation::get);
        } catch (RejectedExecutionException e) {
            throw new ProviderFailure();
        }
        try {
            T result = future.get(nanos, TimeUnit.NANOSECONDS);
            circuit.success();
            LOG.debug("DI operacija: {} ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            cancel(future, pool);
            throw new AiUnavailable();
        } catch (ExecutionException | TimeoutException e) {
            cancel(future, pool);
            if (e instanceof ExecutionException && e.getCause() instanceof AiBudget.Exhausted exhausted) {
                throw exhausted;
            }
            if (e instanceof ExecutionException && e.getCause() instanceof DataAccessException) {
                throw new AiUnavailable("DI naudojimo kontrolė šiuo metu nepasiekiama.");
            }
            circuit.failure();
            Throwable cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
            LOG.warn("DI tiekėjo {} operacija nepavyko: {} ({} ms)", provider, cause.getClass().getSimpleName(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            throw new ProviderFailure();
        }
    }

    private static void cancel(Future<?> future, ThreadPoolExecutor pool) {
        future.cancel(true);
        // Atšaukta, dar nepradėta užklausa neturi užimti ribotos eilės.
        if (future instanceof Runnable task) { pool.remove(task); }
    }

    @PreDestroy
    public void close() {
        executor.shutdownNow();
        queryExecutor.shutdownNow();
        indexingExecutor.shutdownNow();
        cloudExecutor.shutdownNow();
    }
}
