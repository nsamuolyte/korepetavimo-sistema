package lt.ispk.korepetavimosistema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.YearMonth;
import lt.ispk.korepetavimosistema.payment.MockCard;
import lt.ispk.korepetavimosistema.payment.MockCard.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Mokėjimų sistemos imitacijos kortelės patikra (testinės kortelės, Luhn, galiojimas, CVC).
 */
class MockCardUnitTest {

    private static final YearMonth NOW = YearMonth.of(2026, 12);

    private static Result check(String number, String expiry, String cvc) {
        return MockCard.check("Testas Testaitis", number, expiry, cvc, NOW);
    }

    @Test
    @DisplayName("Testinės kortelės: 4242… – sėkmė, 4000…0002 – atmesta, 4000…9995 – nepakanka lėšų")
    void testCards() {
        assertEquals(Result.APPROVED, check(MockCard.TEST_SUCCESS, "12/30", "123"));
        assertEquals(Result.DECLINED, check(MockCard.TEST_DECLINED, "12/30", "123"));
        assertEquals(Result.NO_FUNDS, check(MockCard.TEST_NO_FUNDS, "12/30", "123"));
        assertTrue(Result.APPROVED.isApproved());
        assertFalse(Result.DECLINED.isInputError());
    }

    @Test
    @DisplayName("Neteisingi duomenys atmetami kaip įvesties klaidos (mokėjimas nebandomas)")
    void invalidInput() {
        assertEquals(Result.INVALID_NUMBER, check("4242 4242 4242 4241", "12/30", "123"));
        assertEquals(Result.INVALID_NUMBER, check("4242 abcd 4242 4242", "12/30", "123"));
        assertEquals(Result.INVALID_EXPIRY, check(MockCard.TEST_SUCCESS, "13/30", "123"));
        assertEquals(Result.EXPIRED, check(MockCard.TEST_SUCCESS, "11/26", "123"));
        assertEquals(Result.APPROVED, check(MockCard.TEST_SUCCESS, "12/26", "123"));
        assertEquals(Result.INVALID_CVC, check(MockCard.TEST_SUCCESS, "12/30", "12"));
        assertEquals(Result.MISSING_HOLDER, MockCard.check(" ", MockCard.TEST_SUCCESS, "12/30", "123", NOW));
        assertTrue(Result.EXPIRED.isInputError());
    }

    @Test
    @DisplayName("Luhn patikra ir paskutiniai 4 skaitmenys")
    void luhnAndLast4() {
        assertTrue(MockCard.luhn("5555555555554444"));
        assertFalse(MockCard.luhn("5555555555554445"));
        assertEquals("4242", MockCard.last4(MockCard.TEST_SUCCESS));
    }
}
