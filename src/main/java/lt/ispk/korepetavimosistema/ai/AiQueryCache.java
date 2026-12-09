package lt.ispk.korepetavimosistema.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Trumpalaikis podėlis tik klausimų vektoriams; niekada neatsakymams ar šaltiniams. */
final class AiQueryCache {
    private record Key(Long studentId, String model, String hash) { }
    private record Entry(float[] vector, long created) { }
    private final int capacity;
    private final long ttl;
    private final LongSupplier clock;
    private final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);

    AiQueryCache(int capacity, long ttlSeconds) { this(capacity, ttlSeconds, System::nanoTime); }
    AiQueryCache(int capacity, long ttlSeconds, LongSupplier clock) {
        this.capacity = Math.max(0, Math.min(256, capacity));
        this.ttl = TimeUnit.SECONDS.toNanos(Math.max(0, Math.min(300, ttlSeconds)));
        this.clock = clock;
    }
    private static Key key(Long studentId, String model, String text) {
        try {
            return new Key(studentId, model, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8))));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    synchronized float[] get(Long studentId, String model, String text) {
        var key = key(studentId, model, text);
        var entry = entries.get(key);
        if (entry == null) { return new float[0]; }
        if (clock.getAsLong() - entry.created() >= ttl) { entries.remove(key); return new float[0]; }
        return entry.vector().clone();
    }
    synchronized void put(Long studentId, String model, String text, float[] vector) {
        if (capacity == 0 || ttl == 0 || vector == null || vector.length == 0 || vector.length > 16000) { return; }
        double norm = 0;
        for (float v : vector) { if (!Float.isFinite(v)) { return; } norm += (double)v * v; }
        if (norm == 0) { return; }
        long now = clock.getAsLong();
        entries.entrySet().removeIf(e -> now - e.getValue().created() >= ttl);
        entries.put(key(studentId, model, text), new Entry(vector.clone(), now));
        while (entries.size() > capacity) { entries.remove(entries.keySet().iterator().next()); }
    }
    synchronized void remove(Long studentId, String model, String text) { entries.remove(key(studentId, model, text)); }
    synchronized void clearExpired() {
        long now = clock.getAsLong();
        entries.entrySet().removeIf(e -> now - e.getValue().created() >= ttl);
    }
}
