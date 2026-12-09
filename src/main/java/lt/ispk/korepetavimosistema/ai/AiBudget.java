package lt.ispk.korepetavimosistema.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Patvarus bendras dienos biudžetas. Skaičiuojami bandymai ir įvesties simboliai, ne eurai. */
@Service
public class AiBudget {
    enum Lane { INTERACTIVE, INDEX }
    static final class Exhausted extends AiUnavailable {
        Exhausted() { super("Pasiektas bendras DI dienos limitas. Pabandykite rytoj."); }
    }
    private final JdbcTemplate db;
    private final long interactiveCalls;
    private final long interactiveChars;
    private final long indexCalls;
    private final long indexChars;

    public AiBudget(JdbcTemplate db,
                    @Value("${app.ai.budget.interactive-calls:2000}") long interactiveCalls,
                    @Value("${app.ai.budget.interactive-chars:12000000}") long interactiveChars,
                    @Value("${app.ai.budget.index-calls:1000}") long indexCalls,
                    @Value("${app.ai.budget.index-chars:12000000}") long indexChars) {
        this.db = db;
        this.interactiveCalls = Math.max(0, interactiveCalls);
        this.interactiveChars = Math.max(0, interactiveChars);
        this.indexCalls = Math.max(0, indexCalls);
        this.indexChars = Math.max(0, indexChars);
    }

    void reserve(Lane lane, long chars) {
        long callLimit = lane == Lane.INDEX ? indexCalls : interactiveCalls;
        long charLimit = lane == Lane.INDEX ? indexChars : interactiveChars;
        if (chars < 0 || callLimit < 1 || chars > charLimit) { throw new Exhausted(); }
        int count = db.update("""
                INSERT INTO ai_daily_budget(day_bucket,lane,calls,input_chars)
                VALUES ((now() AT TIME ZONE 'UTC')::date,?,1,?)
                ON CONFLICT(day_bucket,lane) DO UPDATE SET
                    calls=ai_daily_budget.calls+1, input_chars=ai_daily_budget.input_chars+EXCLUDED.input_chars
                WHERE ai_daily_budget.calls < ? AND ai_daily_budget.input_chars <= ? - EXCLUDED.input_chars
                """, lane.name(), chars, callLimit, charLimit);
        if (count != 1) { throw new Exhausted(); }
    }
}
