package lt.ispk.korepetavimosistema.ai;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import lt.ispk.korepetavimosistema.service.ErrorLogService;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Best-effort, rate-limited operational log. Never persist provider response bodies or prompts. */
@Component
final class AiFailureLog {
    private final ErrorLogService errors;
    private final AtomicLong nextIndex = new AtomicLong();

    AiFailureLog(ErrorLogService errors) { this.errors = errors; }

    void index(Throwable error) {
        Throwable actual = error instanceof AiUnavailable && error.getCause() != null ? error.getCause() : error;
        record(nextIndex, "AiIndexEvents", actual);
    }

    private void record(AtomicLong next, String component, Throwable error) {
        long now = System.currentTimeMillis();
        long old = next.get();
        if (now < old || !next.compareAndSet(old, now + TimeUnit.MINUTES.toMillis(1))) { return; }
        try { errors.recordAiFailure(component, error.getClass().getSimpleName()); }
        catch (RuntimeException ignored) {
            LoggerFactory.getLogger(AiFailureLog.class).debug("DI klaidos žurnalas nepasiekiamas.");
        }
    }
}
