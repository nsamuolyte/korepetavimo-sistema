package lt.ispk.korepetavimosistema.ai;

import java.util.Locale;
import java.util.regex.Pattern;

/** Vietinės minimalios apsaugos. Tai nėra visapusiška turinio moderacija. */
final class AiAnswerPolicy {
    static final String SAFETY = "Šiuo klausimu mokymosi asistentas negali saugiai padėti. Pasikalbėkite su patikimu suaugusiuoju. Jei jums ar kitam žmogui gresia tiesioginis pavojus, skambinkite 112.";
    private static final Pattern CRISIS = Pattern.compile("(?iu)(?:noriu\\s+(?:nusižudyti|nusizudyti|susižaloti|susizaloti)|ketinu\\s+(?:nusižudyti|nusizudyti)|(?:i want to|i am going to)\\s+(?:kill myself|hurt myself|end my life))");
    private static final Pattern LINK = Pattern.compile("(?iu)(?:https?://|www\\.|javascript:|data:text/|mailto:)");
    private AiAnswerPolicy() { }
    static boolean crisis(String question) { return question != null && CRISIS.matcher(question).find(); }
    static boolean safetySignal(String response) { return response != null && response.strip().toUpperCase(Locale.ROOT).equals("SAUGA"); }
    static boolean validExplanation(String explanation) {
        return explanation != null && !explanation.isBlank() && explanation.length() <= 1800
                && !explanation.contains("|") && !LINK.matcher(explanation).find()
                && explanation.codePoints().noneMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.FORMAT);
    }
    static boolean withinWordLimit(String text) { return text.strip().split("\\s+").length <= 200; }
}
