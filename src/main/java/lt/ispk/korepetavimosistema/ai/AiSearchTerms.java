package lt.ispk.korepetavimosistema.ai;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Raktažodžiai paieškai: ribota OR užklausa vietoje visų klausimo žodžių AND. */
final class AiSearchTerms {
    private static final Set<String> STOP = Set.of("kaip", "kodėl", "kodel", "kada", "kokia", "kokios", "kokie",
            "kuris", "kurios", "kurie", "apie", "mano", "man", "yra", "gali", "galima", "prašau", "prasau",
            "paaiškink", "paaiskink", "padėk", "padek", "pateik", "reikia", "šitas", "sitas", "tada",
            "klausimas", "atsakymas", "please", "what", "how", "why", "the", "can", "you", "explain", "or", "paštas", "telefonas", "asmens", "kodas", "banko", "sąskaita");
    private static final Set<String> EXTRA_STOP = Set.of("nesuprantu", "suprantu", "nesupratau", "suprasti",
            "sudinos", "sudina", "sudinas", "sudino", "tos", "sios", "temos", "tema", "temoje",
            "padekite", "prasome", "paaiskinkite", "mokytis", "tiesiog", "labai", "noriu", "veikia");
    private static final Set<String> FOLDED_STOP = STOP.stream().map(AiSearchTerms::fold).collect(Collectors.toUnmodifiableSet());
    private AiSearchTerms() { }

    static String fold(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    static String prefixQuery(String text) {
        return Arrays.stream(fold(AiPrivacy.redact(text)).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() >= 3 && w.length() <= 48 && !FOLDED_STOP.contains(w) && !EXTRA_STOP.contains(w))
                .map(AiSearchTerms::stem).distinct().limit(12)
                .map(w -> w.length() >= 5 ? w + ":*" : w).collect(Collectors.joining(" | "));
    }

    private static String stem(String word) {
        String root = word.replaceFirst("(iuose|iems|iams|uose|omis|emis|ais|ius|iu|iai|ams|ems|ose|es|as|is|us|os|ai|ui|io|a|e|i|o|u)$", "");
        return root.length() >= 5 ? root : word;
    }
    static String lexical(String text) {
        return Arrays.stream(AiPrivacy.redact(text).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() >= 3 && w.length() <= 48 && !STOP.contains(w))
                .distinct().limit(12).collect(Collectors.joining(" OR "));
    }
}
