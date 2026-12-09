package lt.ispk.korepetavimosistema.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Atominis naudotojo užklausų limitas; išlieka perkrovus aplikaciją. */
@Service
public class AiUsage {
    private final JdbcTemplate db;
    private final int minuteLimit;
    private final int dayLimit;
    private final boolean enabled;
    public AiUsage(JdbcTemplate db, @Value("${app.ai.minute-limit:30}") int minuteLimit,
                   @Value("${app.ai.day-limit:200}") int dayLimit,
                   @Value("${app.ai.usage-enabled:true}") boolean enabled) {
        this.db = db;
        this.minuteLimit = Math.max(1, minuteLimit);
        this.dayLimit = Math.max(1, dayLimit);
        this.enabled = enabled;
    }
    public void take(Long userId) {
        if (!enabled) { return; }
        int count = db.update("""
                INSERT INTO ai_usage_limits(user_id,minute_bucket,minute_count,day_bucket,day_count)
                VALUES (?,date_trunc('minute',now()),1,CURRENT_DATE,1)
                ON CONFLICT(user_id) DO UPDATE SET
                    minute_bucket=EXCLUDED.minute_bucket,
                    minute_count=CASE WHEN ai_usage_limits.minute_bucket=EXCLUDED.minute_bucket THEN ai_usage_limits.minute_count+1 ELSE 1 END,
                    day_bucket=EXCLUDED.day_bucket,
                    day_count=CASE WHEN ai_usage_limits.day_bucket=EXCLUDED.day_bucket THEN ai_usage_limits.day_count+1 ELSE 1 END
                WHERE (ai_usage_limits.minute_bucket<>EXCLUDED.minute_bucket OR ai_usage_limits.minute_count<?)
                  AND (ai_usage_limits.day_bucket<>EXCLUDED.day_bucket OR ai_usage_limits.day_count<?)
                """, userId, minuteLimit, dayLimit);
        if (count == 0) { throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Pasiektas DI užklausų limitas. Pabandykite vėliau."); }
    }
}
