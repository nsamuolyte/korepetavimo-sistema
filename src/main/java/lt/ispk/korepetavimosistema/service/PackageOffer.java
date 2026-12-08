package lt.ispk.korepetavimosistema.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import lt.ispk.korepetavimosistema.model.LessonPackage;

/**
 * Pamokų paketo palyginimas su atskirai perkamomis pamokomis: kiek kainuoja viena pamoka,
 * kiek sutaupoma ir nuo kelių išnaudotų pamokų paketas apsimoka.
 * Lyginama su 60 min. pamokos kaina pagal korepetitoriaus valandinį įkainį.
 */
public final class PackageOffer {

    /** Su kokios trukmės pamoka lyginama (min.). */
    public static final int COMPARED_MINUTES = 60;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final LessonPackage lessonPackage;
    private final BigDecimal singlePrice;
    private final BigDecimal perLesson;
    private final BigDecimal singlesTotal;
    private final BigDecimal savings;
    private final int savingsPercent;
    private final int breakEven;
    private boolean best;

    private PackageOffer(LessonPackage lessonPackage, BigDecimal hourlyRate) {
        this.lessonPackage = lessonPackage;
        int count = Math.max(1, lessonPackage.getLessonCount());
        BigDecimal price = lessonPackage.getPrice();

        this.singlePrice = LessonService.calculatePrice(hourlyRate, COMPARED_MINUTES);
        this.perLesson = price.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        this.singlesTotal = singlePrice.multiply(BigDecimal.valueOf(count));
        this.savings = singlesTotal.subtract(price);
        this.savingsPercent = singlesTotal.signum() == 0 ? 0
                : savings.multiply(HUNDRED).divide(singlesTotal, 0, RoundingMode.HALF_UP).intValue();
        this.breakEven = singlePrice.signum() == 0 ? count
                : price.divide(singlePrice, 0, RoundingMode.CEILING).intValue();
    }

    public static PackageOffer of(LessonPackage lessonPackage, BigDecimal hourlyRate) {
        return new PackageOffer(lessonPackage, hourlyRate);
    }

    /**
     * Visų paketų palyginimas, surikiuotas nuo pigiausios vienos pamokos kainos.
     * Didžiausią nuolaidą procentais teikiantis apsimokantis paketas pažymimas kaip geriausias.
     */
    public static List<PackageOffer> compare(List<LessonPackage> packages, BigDecimal hourlyRate) {
        List<PackageOffer> offers = packages.stream()
                .map(p -> of(p, hourlyRate))
                .sorted(Comparator.comparing(PackageOffer::getPerLesson))
                .toList();
        offers.stream()
                .filter(PackageOffer::isWorthIt)
                .max(Comparator.comparingInt(PackageOffer::getSavingsPercent))
                .ifPresent(o -> o.best = true);
        return offers;
    }

    public LessonPackage getLessonPackage() {
        return lessonPackage;
    }

    /** Vienos 60 min. pamokos kaina perkant atskirai. */
    public BigDecimal getSinglePrice() {
        return singlePrice;
    }

    /** Vienos pamokos kaina pakete. */
    public BigDecimal getPerLesson() {
        return perLesson;
    }

    /** Kiek kainuotų tiek pat pamokų, perkant jas atskirai. */
    public BigDecimal getSinglesTotal() {
        return singlesTotal;
    }

    /** Sutaupoma suma, išnaudojus visas paketo pamokas (neigiama – paketas brangesnis). */
    public BigDecimal getSavings() {
        return savings;
    }

    public int getSavingsPercent() {
        return savingsPercent;
    }

    /** Mažiausias išnaudotų pamokų skaičius, nuo kurio paketas nebebrangesnis už atskiras pamokas. */
    public int getBreakEven() {
        return breakEven;
    }

    public boolean isWorthIt() {
        return savings.signum() > 0;
    }

    public boolean isBest() {
        return best;
    }

    /** Trumpa išvada naudotojui. */
    public String getVerdict() {
        int count = lessonPackage.getLessonCount();
        if (savings.signum() < 0) {
            return "Neapsimoka – atskiros pamokos pigesnės.";
        }
        if (savings.signum() == 0) {
            return "Kaina tokia pati kaip perkant atskirai.";
        }
        if (breakEven >= count) {
            return "Apsimoka, jei išnaudosite visas " + count + " pamokas.";
        }
        return "Apsimoka, jei išnaudosite bent " + breakEven + " iš " + count + " pamokų.";
    }
}
