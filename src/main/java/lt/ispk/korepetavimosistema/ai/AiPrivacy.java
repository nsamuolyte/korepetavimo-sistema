package lt.ispk.korepetavimosistema.ai;

/** Heuristinis kontaktų maskavimas, ne pilna anonimizacija. */
final class AiPrivacy {
    private AiPrivacy() { }
    static String redact(String text) {
        if (text == null) { return ""; }
        return text.replaceAll("(?i)(?<![\\p{L}0-9])LT[ -]?\\d{2}(?:[ -]?\\d){16}(?![\\p{L}0-9])", "[banko sąskaita]")
                .replaceAll("(?iu)[\\p{L}0-9._%+-]+@[\\p{L}0-9.-]+\\.[\\p{L}]{2,}", "[el. paštas]")
                .replaceAll("(?<!\\d)(?:\\+370|00370|8|0)[ -]?(?:\\d[ -]?){7}\\d(?!\\d)", "[telefonas]")
                .replaceAll("(?<!\\d)\\d{11}(?!\\d)", "[asmens kodas]");
    }
    static String redactNames(String text, java.util.List<String> names) {
        String safe = redact(text);
        for (String name : names) {
            safe = safe.replaceAll("(?iu)(?<![\\p{L}])" + java.util.regex.Pattern.quote(name)
                    + "(?![\\p{L}])", "[vardas]");
        }
        return safe;
    }
    static String limit(String text, int length) {
        String safe = redact(text);
        if (safe.length() <= length) { return safe; }
        int end = Character.isLowSurrogate(safe.charAt(length)) ? length - 1 : length;
        return safe.substring(0, end);
    }
}
