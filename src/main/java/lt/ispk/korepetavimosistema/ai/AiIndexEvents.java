package lt.ispk.korepetavimosistema.ai;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Patvari eilė valdoma DB trigeriais; darbuotojas atskirtas nuo priminimų planuoklio. */
@Component
public class AiIndexEvents {
    private static final Logger LOG = LoggerFactory.getLogger(AiIndexEvents.class);
    public record Changed(Long studentId) { }
    private record Job(long studentId, long generation, UUID token) { }
    private final AiIndex index;
    private final AiGateway ai;
    private final JdbcTemplate db;
    private final AiFailureLog failures;
    private final ExecutorService worker;
    private final int parallelism;
    private final AtomicInteger running = new AtomicInteger();

    public AiIndexEvents(AiIndex index, AiGateway ai, JdbcTemplate db,
                         @Value("${app.ai.index-workers:2}") int parallelism, AiFailureLog failures) {
        this.index = index;
        this.ai = ai;
        this.db = db;
        this.failures = failures;
        this.parallelism = Math.max(1, Math.min(2, parallelism));
        this.worker = Executors.newFixedThreadPool(this.parallelism);
    }

    @Scheduled(fixedDelay = 2000, initialDelay = 2000)
    public void poll() {
        if (worker.isShutdown() || !ai.enabled()) { return; }
        while (true) {
            int active = running.get();
            if (active >= parallelism) { return; }
            if (!running.compareAndSet(active, active + 1)) { continue; }
            try {
                worker.execute(() -> {
                    try { process(); }
                    catch (RuntimeException e) {
                        LOG.warn("DI eilės klaida: {}", e.getClass().getSimpleName());
                        failures.index(e);
                    }
                    finally { running.decrementAndGet(); }
                });
            } catch (java.util.concurrent.RejectedExecutionException e) {
                running.decrementAndGet();
                return;
            }
            // Vienas poll pateikia daugiausia vieną darbą, kad tuščia eilė nesukeltų aktyvaus ciklo.
            return;
        }
    }

    private void process() {
        // Pasikeitus tiekėjui/modeliui, visi ankstesni šaltiniai perindeksuojami.
        db.update("""
                UPDATE ai_index_jobs SET model_key=?, generation=generation+1, state='PENDING',
                    attempts=0, next_attempt=now(), lease_token=NULL, lease_until=NULL, updated_at=now()
                WHERE model_key<>?
                """, index.modelKey(), index.modelKey());
        UUID token = UUID.randomUUID();
        var jobs = db.query("""
                WITH candidate AS (
                    SELECT j.student_id FROM ai_index_jobs j JOIN users u ON u.id=j.student_id
                    WHERE u.active=true AND j.model_key=? AND ((j.state IN ('PENDING','FAILED') AND j.next_attempt<=now())
                        OR (j.state='PROCESSING' AND j.lease_until<now()))
                    ORDER BY j.next_attempt, j.student_id FOR UPDATE OF j SKIP LOCKED LIMIT 1
                ) UPDATE ai_index_jobs j SET state='PROCESSING', attempts=LEAST(j.attempts+1,1000),
                    lease_token=?, lease_until=now()+interval '5 minutes', updated_at=now()
                FROM candidate c WHERE j.student_id=c.student_id
                RETURNING j.student_id,j.generation
                """, (rs, row) -> new Job(rs.getLong(1), rs.getLong(2), token), index.modelKey(), token);
        for (Job job : jobs) {
            try {
                index.refresh(job.studentId(), job.generation(), job.token());
                db.update("""
                        UPDATE ai_index_jobs SET state='READY', attempts=0, lease_token=NULL, lease_until=NULL, updated_at=now()
                        WHERE student_id=? AND generation=? AND lease_token=? AND state='PROCESSING' AND lease_until>now()
                        """, job.studentId(), job.generation(), job.token());
            } catch (AiBudget.Exhausted e) {
                db.update("""
                        UPDATE ai_index_jobs SET state='FAILED', lease_token=NULL, lease_until=NULL,
                            next_attempt=(date_trunc('day',now() AT TIME ZONE 'UTC')+interval '1 day') AT TIME ZONE 'UTC', updated_at=now()
                        WHERE student_id=? AND generation=? AND lease_token=? AND state='PROCESSING'
                        """, job.studentId(), job.generation(), job.token());
            } catch (AiIndex.LeaseLost e) {
                LOG.debug("DI šaltinis pakeistas; nauja užduotis jau eilėje arba baigėsi nuoma.");
            } catch (RuntimeException e) {
                failures.index(e);
                LOG.warn("DI indeksavimo klaida: {}", e.getClass().getSimpleName());
                db.update("""
                        UPDATE ai_index_jobs SET state='FAILED', lease_token=NULL, lease_until=NULL,
                        next_attempt=now()+make_interval(secs=>LEAST(900, 5*power(2,LEAST(attempts,8)))::integer), updated_at=now()
                        WHERE student_id=? AND generation=? AND lease_token=? AND state='PROCESSING' AND lease_until>now()
                        """, job.studentId(), job.generation(), job.token());
            }
        }
    }

    /** Puslapio atidarymas tik pažadina darbuotoją, neperindeksuoja dokumentų HTTP gijoje. */
    public void requestRefresh(Long studentId) { poll(); }

    @PreDestroy
    public void close() { worker.shutdownNow(); }
}
