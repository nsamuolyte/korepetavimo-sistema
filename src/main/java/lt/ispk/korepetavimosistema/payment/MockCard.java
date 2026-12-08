package lt.ispk.korepetavimosistema.payment;

import java.time.YearMonth;
import java.time.DateTimeException;
import java.util.List;
import java.util.Locale;

/**
 * Mokėjimo kortelės patikra mokėjimų sistemos imitacijai (testinė aplinka).
 * Kortelės duomenys tik patikrinami ir niekur nesaugomi bei nerašomi į žurnalą (NFR-A5).
 * Testinės kortelės parinktos pagal populiarių mokėjimų sistemų testinius numerius.
 */
public final class MockCard {

    /** Sėkmingas mokėjimas. */
    public static final String TEST_SUCCESS = "4242 4242 4242 4242";
    /** Kortelė atmetama (bendras atmetimas). */
    public static final String TEST_DECLINED = "4000 0000 0000 0002";
    /** Nepakanka lėšų. */
    public static final String TEST_NO_FUNDS = "4000 0000 0000 9995";

    private static final int MIN_DIGITS = 13;
    private static final int MAX_DIGITS = 19;
    private static final int LUHN_MOD = 10;
    private static final int LUHN_MAX_DIGIT = 9;

    /** Patikros rezultatas. */
    public enum Result {
        APPROVED(true, false, "Mokėjimas patvirtintas."),
        DECLINED(false, false, "Kortelė atmesta. Naudokite kitą kortelę."),
        NO_FUNDS(false, false, "Kortelėje nepakanka lėšų."),
        MISSING_HOLDER(false, true, "Įveskite kortelės savininko vardą ir pavardę."),
        INVALID_NUMBER(false, true, "Neteisingas kortelės numeris."),
        INVALID_EXPIRY(false, true, "Galiojimo data turi būti formatu MM/YY (pvz. 12/28)."),
        EXPIRED(false, true, "Kortelės galiojimo laikas pasibaigęs."),
        INVALID_CVC(false, true, "CVC kodas turi būti 3 skaitmenų.");

        private final boolean approved;
        private final boolean inputError;
        private final String message;

        Result(boolean approved, boolean inputError, String message) {
            this.approved = approved;
            this.inputError = inputError;
            this.message = message;
        }

        public boolean isApproved() {
            return approved;
        }

        /** Neteisingai įvesti duomenys – mokėjimas lieka nepatvirtintas ir galima bandyti dar kartą. */
        public boolean isInputError() {
            return inputError;
        }

        public String getMessage() {
            return message;
        }
    }

    /** Testinės kortelės, rodomos mokėjimo lange: numeris ir rezultatas. */
    public static final List<String[]> TEST_CARDS = List.of(
            new String[]{TEST_SUCCESS, "Sėkmingas mokėjimas"},
            new String[]{TEST_NO_FUNDS, "Nepakanka lėšų"},
            new String[]{TEST_DECLINED, "Kortelė atmesta"});

    private MockCard() {
    }

    /**
     * Patikrina kortelės duomenis.
     *
     * @param expiry galiojimo data formatu MM/YY arba MM/YYYY
     * @param now    dabartinis mėnuo (testams)
     */
    public static Result check(String holder, String number, String expiry, String cvc, YearMonth now) {
        if (holder == null || holder.isBlank()) {
            return Result.MISSING_HOLDER;
        }
        String digits = digitsOnly(number);
        if (!digits.matches("\\d+") || digits.length() < MIN_DIGITS || digits.length() > MAX_DIGITS
                || !luhn(digits)) {
            return Result.INVALID_NUMBER;
        }
        YearMonth valid = parseExpiry(expiry);
        if (valid == null) {
            return Result.INVALID_EXPIRY;
        }
        if (valid.isBefore(now)) {
            return Result.EXPIRED;
        }
        if (cvc == null || !cvc.trim().matches("\\d{3}")) {
            return Result.INVALID_CVC;
        }
        if (digits.equals(digitsOnly(TEST_DECLINED))) {
            return Result.DECLINED;
        }
        if (digits.equals(digitsOnly(TEST_NO_FUNDS))) {
            return Result.NO_FUNDS;
        }
        return Result.APPROVED;
    }

    /** Luhn kontrolinės sumos patikra. */
    public static boolean luhn(String digits) {
        int sum = 0;
        boolean twice = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (twice) {
                d *= 2;
                if (d > LUHN_MAX_DIGIT) {
                    d -= LUHN_MAX_DIGIT;
                }
            }
            sum += d;
            twice = !twice;
        }
        return sum % LUHN_MOD == 0;
    }

    /** Paskutiniai 4 kortelės skaitmenys (pranešimams; visas numeris nesaugomas). */
    public static String last4(String number) {
        String digits = digitsOnly(number);
        return digits.length() < 4 ? digits : digits.substring(digits.length() - 4);
    }

    private static String digitsOnly(String value) {
        return value == null ? "" : value.replaceAll("[\\s-]", "").replaceAll("\\D", "x");
    }

    private static YearMonth parseExpiry(String expiry) {
        if (expiry == null) {
            return null;
        }
        String v = expiry.trim().toUpperCase(Locale.ROOT);
        if (!v.matches("(0[1-9]|1[0-2])/(\\d{2}|\\d{4})")) {
            return null;
        }
        try {
            int month = Integer.parseInt(v.substring(0, 2));
            String y = v.substring(3);
            int year = y.length() == 2 ? 2000 + Integer.parseInt(y) : Integer.parseInt(y);
            return YearMonth.of(year, month);
        } catch (NumberFormatException | DateTimeException e) {
            return null;
        }
    }
}
