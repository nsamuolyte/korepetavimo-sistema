package lt.ispk.korepetavimosistema.service;

import lt.ispk.korepetavimosistema.model.PackagePurchase;
import lt.ispk.korepetavimosistema.model.User;

/**
 * Rezervacijos mokėjimo būdo pasirinkimas konkrečiam mokiniui:
 * ar jis turi aktyvų šio korepetitoriaus paketą, iš kurio galima nurašyti pamoką.
 */
public class PaymentOption {

    private final User student;
    private final PackagePurchase purchase;

    public PaymentOption(User student, PackagePurchase purchase) {
        this.student = student;
        this.purchase = purchase;
    }

    public User getStudent() {
        return student;
    }

    /** Aktyvus paketas, iš kurio bus nurašyta pamoka, arba null. */
    public PackagePurchase getPurchase() {
        return purchase;
    }

    public boolean isHasPackage() {
        return purchase != null;
    }

    /** Kiek pamokų paketė liks po šios rezervacijos. */
    public int getRemainingAfter() {
        return purchase == null ? 0 : purchase.getRemainingLessons() - 1;
    }
}
