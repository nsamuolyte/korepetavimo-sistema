package lt.ispk.korepetavimosistema.ai;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.UUID;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Ribota sesijos istorija. Pasikeitus šaltiniams, ankstesnis kontekstas pašalinamas. */
final class AiConversation {
    private static final String KEY = AiConversation.class.getName();
    private static final int MAX_THREADS = 8;
    private static final int MAX_TURNS = 3;
    private final Long owner;
    private final LinkedHashMap<String, ThreadState> threads = new LinkedHashMap<>();
    private static final class ThreadState {
        final ArrayDeque<String> history = new ArrayDeque<>();
        long revision = Long.MIN_VALUE;
        boolean busy;
    }
    private AiConversation(Long owner) { this.owner = owner; }
    static AiConversation of(HttpSession session, Long owner) {
        synchronized (session) {
            Object existing = session.getAttribute(KEY);
            if (existing instanceof AiConversation c && c.owner.equals(owner)) { return c; }
            AiConversation c = new AiConversation(owner);
            session.setAttribute(KEY, c);
            return c;
        }
    }
    synchronized String create() {
        while (threads.size() >= MAX_THREADS) {
            String idle = threads.entrySet().stream().filter(e -> !e.getValue().busy)
                    .map(java.util.Map.Entry::getKey).findFirst().orElseThrow(() ->
                            new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Per daug aktyvių pokalbių."));
            threads.remove(idle);
        }
        String id = UUID.randomUUID().toString();
        threads.put(id, new ThreadState());
        return id;
    }
    synchronized String context(String id) { return AiHistory.latest(String.join("\n", thread(id).history)); }
    synchronized void remember(String id, String question, String answer) {
        var history = thread(id).history;
        history.addLast("Klausimas: " + AiHistory.latest(question) + "\nAtsakymo kontekstas: " + AiHistory.latest(answer));
        while (history.size() > MAX_TURNS) { history.removeFirst(); }
    }
    synchronized String begin(String id, long revision) {
        var state = thread(id);
        if (state.busy) { throw new ResponseStatusException(HttpStatus.CONFLICT, "Palaukite ankstesnio atsakymo."); }
        if (state.revision != revision) { state.history.clear(); state.revision = revision; }
        state.busy = true;
        return AiHistory.latest(String.join("\n", state.history));
    }
    synchronized void end(String id) { thread(id).busy = false; }
    synchronized void invalidate(String id) { thread(id).history.clear(); }
    private ThreadState thread(String id) {
        var state = threads.get(id);
        if (state == null) { throw new IllegalArgumentException("Pokalbis nebegalioja. Atnaujinkite puslapį."); }
        return state;
    }
}
