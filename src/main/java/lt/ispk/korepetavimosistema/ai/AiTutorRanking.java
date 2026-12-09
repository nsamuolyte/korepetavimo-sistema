package lt.ispk.korepetavimosistema.ai;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Accepts only eligible candidates and quotations from the exact data sent to the model. */
final class AiTutorRanking {
    private static final int MAX_RESULTS = 5;
    private static final int MAX_REASON = 450;
    private static final int MIN_EVIDENCE = 12;
    private static final int MAX_EVIDENCE = 220;
    private static final double MAX_RATING = 10.0;
    private static final double PRIOR_RATING = 7.0;
    private static final double PRIOR_COUNT = 5.0;

    private AiTutorRanking() { }

    record Selection(long id, String reason, String evidence) { }

    static double ratingScore(Double rating, long count) {
        double observations = rating == null || !Double.isFinite(rating) ? 0 : Math.max(0, count);
        double value = observations == 0 ? PRIOR_RATING : Math.max(0, Math.min(MAX_RATING, rating));
        return (value * observations + PRIOR_RATING * PRIOR_COUNT) / (observations + PRIOR_COUNT) / MAX_RATING;
    }

    static List<Selection> parse(String result, Map<Long, String> candidates) {
        if (result == null || result.isBlank()) { return List.of(); }
        List<Selection> selections = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        for (String line : result.split("\\R")) {
            String[] fields = line.strip().split("\\|", -1);
            if (fields.length != 3 || !fields[0].strip().matches("[0-9]{1,18}")) { continue; }
            long id = Long.parseLong(fields[0].strip());
            String data = candidates.get(id);
            String reason = fields[1].strip();
            String evidence = fields[2].strip();
            if (data == null || used.contains(id) || !validReason(reason) || !validEvidence(evidence, data)) { continue; }
            selections.add(new Selection(id, reason, evidence));
            used.add(id);
            if (selections.size() == MAX_RESULTS) { break; }
        }
        return List.copyOf(selections);
    }

    private static boolean validReason(String reason) {
        return reason.length() <= MAX_REASON && AiAnswerPolicy.validExplanation(reason)
                && reason.split("\\s+").length >= 5;
    }

    private static boolean validEvidence(String evidence, String data) {
        return evidence.length() >= MIN_EVIDENCE && evidence.length() <= MAX_EVIDENCE
                && AiAnswerPolicy.validExplanation(evidence)
                && normalized(data).contains(normalized(evidence));
    }

    private static String normalized(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
