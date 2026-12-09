package lt.ispk.korepetavimosistema.ai;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Atskira trumpalaikė DI operacijų apsauga, naudojanti monotoninį laiką. */
final class AiCircuit {
    private final LongSupplier clock;
    private int failures;
    private long openedAt;
    private boolean open;
    AiCircuit() { this(System::nanoTime); }
    AiCircuit(LongSupplier clock) { this.clock = clock; }
    synchronized boolean blocked() {
        return open && clock.getAsLong() - openedAt < TimeUnit.SECONDS.toNanos(20);
    }
    synchronized void success() {
        if (!blocked()) { failures = 0; open = false; }
    }
    synchronized void failure() {
        if (blocked()) { return; }
        if (++failures >= 3 || open) {
            openedAt = clock.getAsLong(); open = true; failures = 0;
        }
    }
}
