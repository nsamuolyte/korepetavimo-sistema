package lt.ispk.korepetavimosistema.ai;

/** Ribota paskutinė pokalbio dalis, ne pirmi 1000 simbolių. */
final class AiHistory {
    static final int MAX_CHARS = 1000;
    private AiHistory() { }

    // A previous unrelated topic must not drown out an explicit new question.
    private static final java.util.regex.Pattern FOLLOW_UP = java.util.regex.Pattern.compile(
            "(?iu)^(?:o\\s+)?(?:kodėl|kodel|kaip\\s+(?:tai|tą|ta|šitą|sita)|paaiškink\\s+(?:plačiau|dar)|paaiskink\\s+(?:placiau|dar)|(?:duok|pateik|parodyk)\\s+(?:dar|pavyzdį|pavyzdi)|(?:ar\\s+)?(?:tai|tas|šis|sis|šita|sita)\\b).*" );

    static String searchQuery(String question, String history) {
        return !history.isBlank() && FOLLOW_UP.matcher(question.strip()).matches()
                ? question + "\n" + latest(history) : question;
    }

    static String latest(String text) {
        String safe = AiPrivacy.redact(text);
        if (safe.length() <= MAX_CHARS) { return safe; }
        int start = safe.length() - MAX_CHARS;
        if (Character.isLowSurrogate(safe.charAt(start))) { start++; }
        return safe.substring(start);
    }
}
