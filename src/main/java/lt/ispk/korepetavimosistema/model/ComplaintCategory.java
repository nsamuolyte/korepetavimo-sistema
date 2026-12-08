package lt.ispk.korepetavimosistema.model;

/**
 * Skundo kategorija – padeda administratoriui greičiau suprasti problemą.
 */
public enum ComplaintCategory {
    TUTOR("Korepetitorius"),
    LESSON("Pamoka"),
    PAYMENT("Mokėjimas"),
    MATERIAL("Mokymosi medžiaga"),
    USER("Kitas naudotojas"),
    TECHNICAL("Techninė problema"),
    OTHER("Kita");

    private final String label;

    ComplaintCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
