package lt.ispk.korepetavimosistema.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;

/** RAG source context budget; count labels, titles and delimiters as well as text. */
final class AiContext {
    private static final JTokkitTokenCountEstimator ESTIMATOR = new JTokkitTokenCountEstimator();
    private static final int MAX_TOKENS = 3000;
    private AiContext() { }

    record Context(String text, List<AiIndex.Hit> hits, int tokens) { }

    static int tokens(String text) { return ESTIMATOR.estimate(text); }

    static Context build(List<AiIndex.Hit> retrieved) {
        List<AiIndex.Hit> accepted = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (var hit : retrieved) {
            String part = "[S" + (accepted.size() + 1) + "] " + AiPrivacy.limit(hit.title(), 250)
                    + "\n" + hit.content() + "\n---\n";
            if (tokens(text.toString() + part) > MAX_TOKENS) { continue; }
            accepted.add(hit);
            text.append(part);
        }
        return new Context(text.toString(), List.copyOf(accepted), tokens(text.toString()));
    }
}
