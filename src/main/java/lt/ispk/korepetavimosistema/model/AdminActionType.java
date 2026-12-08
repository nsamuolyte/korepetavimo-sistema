package lt.ispk.korepetavimosistema.model;

/**
 * Administratoriaus veiksmo tipas – įrašomas į veiksmų žurnalą (US-A05 kr. 5).
 */
public enum AdminActionType {
    COMPLAINT_UPDATED("Skundo nagrinėjimas"),
    USER_BLOCKED("Naudotojo blokavimas"),
    USER_UNBLOCKED("Naudotojo atblokavimas"),
    TUTOR_APPROVED("Korepetitoriaus patvirtinimas"),
    TUTOR_REJECTED("Korepetitoriaus atmetimas"),
    MATERIAL_REMOVED("Mokymosi medžiagos pašalinimas");

    private final String label;

    AdminActionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
