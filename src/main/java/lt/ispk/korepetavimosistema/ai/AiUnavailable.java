package lt.ispk.korepetavimosistema.ai;

public class AiUnavailable extends RuntimeException {
    public AiUnavailable() {
        this("DI paslauga šiuo metu nepasiekiama. Pabandykite vėliau.");
    }

    public AiUnavailable(String message) { super(message); }
}
