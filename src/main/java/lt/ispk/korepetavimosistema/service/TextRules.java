package lt.ispk.korepetavimosistema.service;

/**
 * Bendros tekstinių laukų patikros mokymosi moduliui.
 */
final class TextRules {

    private TextRules() {
    }

    static String required(String value, int maxLength, String emptyMessage) {
        if (value == null || value.isBlank()) {
            throw new LearningException(emptyMessage);
        }
        return limit(value.trim(), maxLength);
    }

    static String optional(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return limit(value.trim(), maxLength);
    }

    static Integer score(Integer value, String message) {
        if (value == null) {
            return null;
        }
        if (value < 1 || value > 10) {
            throw new LearningException(message);
        }
        return value;
    }

    private static String limit(String value, int maxLength) {
        if (value.length() > maxLength) {
            throw new LearningException("Tekstas per ilgas – leidžiama iki " + maxLength + " simbolių.");
        }
        return value;
    }
}
