package lt.ispk.korepetavimosistema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import lt.ispk.korepetavimosistema.model.LessonPackage;
import lt.ispk.korepetavimosistema.service.PackageOffer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Paketo ir atskirų pamokų palyginimo skaičiavimai („ar apsimoka paketas“).
 */
class PackageOfferUnitTest {

    private static final BigDecimal RATE = new BigDecimal("20.00");

    private static LessonPackage pkg(String name, int count, String price) {
        return new LessonPackage(null, name, count, new BigDecimal(price));
    }

    @Test
    @DisplayName("5 pamokos už 95 € (įkainis 20 €/val.): 19 € už pamoką, sutaupoma 5 € (5 %)")
    void calculatesPerLessonPriceAndSavings() {
        PackageOffer offer = PackageOffer.of(pkg("5 pamokų paketas", 5, "95.00"), RATE);

        assertEquals(new BigDecimal("19.00"), offer.getPerLesson());
        assertEquals(new BigDecimal("100.00"), offer.getSinglesTotal());
        assertEquals(new BigDecimal("5.00"), offer.getSavings());
        assertEquals(5, offer.getSavingsPercent());
        assertEquals(5, offer.getBreakEven());
        assertTrue(offer.isWorthIt());
        assertEquals("Apsimoka, jei išnaudosite visas 5 pamokas.", offer.getVerdict());
    }

    @Test
    @DisplayName("10 pamokų už 160 €: apsimoka jau išnaudojus 8 pamokas")
    void breakEvenBeforeAllLessonsUsed() {
        PackageOffer offer = PackageOffer.of(pkg("10 pamokų paketas", 10, "160.00"), RATE);

        assertEquals(8, offer.getBreakEven());
        assertEquals(20, offer.getSavingsPercent());
        assertEquals("Apsimoka, jei išnaudosite bent 8 iš 10 pamokų.", offer.getVerdict());
    }

    @Test
    @DisplayName("Paketas, brangesnis už atskiras pamokas, pažymimas kaip neapsimokantis")
    void moreExpensivePackageIsNotWorthIt() {
        PackageOffer offer = PackageOffer.of(pkg("Brangus paketas", 4, "84.00"), RATE);

        assertFalse(offer.isWorthIt());
        assertEquals(new BigDecimal("-4.00"), offer.getSavings());
        assertEquals("Neapsimoka – atskiros pamokos pigesnės.", offer.getVerdict());
    }

    @Test
    @DisplayName("Palyginime paketai rikiuojami pagal pamokos kainą, geriausias – didžiausia nuolaida")
    void compareSortsAndMarksBest() {
        List<PackageOffer> offers = PackageOffer.compare(List.of(
                pkg("A", 4, "84.00"), pkg("B", 10, "160.00"), pkg("C", 5, "95.00")), RATE);

        assertEquals(List.of("B", "C", "A"), offers.stream().map(o -> o.getLessonPackage().getName()).toList());
        assertTrue(offers.get(0).isBest());
        assertFalse(offers.get(1).isBest());
        assertFalse(offers.get(2).isBest());
    }
}
