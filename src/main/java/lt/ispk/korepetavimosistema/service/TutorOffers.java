package lt.ispk.korepetavimosistema.service;

import java.util.List;
import lt.ispk.korepetavimosistema.model.TutorProfile;

/**
 * Vieno korepetitoriaus paketų pasiūlymai (su palyginimu), rodomi mokėjimų puslapyje.
 */
public class TutorOffers {

    private final TutorProfile profile;
    private final List<PackageOffer> offers;

    public TutorOffers(TutorProfile profile, List<PackageOffer> offers) {
        this.profile = profile;
        this.offers = offers;
    }

    public TutorProfile getProfile() {
        return profile;
    }

    public List<PackageOffer> getOffers() {
        return offers;
    }
}
