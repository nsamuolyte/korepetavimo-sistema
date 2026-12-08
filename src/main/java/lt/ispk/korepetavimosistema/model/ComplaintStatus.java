package lt.ispk.korepetavimosistema.model;

/**
 * Skundo būsena (US-A04).
 */
public enum ComplaintStatus {
    NEW("Pateiktas"),
    IN_REVIEW("Nagrinėjamas"),
    RESOLVED("Išspręstas");

    private final String label;

    ComplaintStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
