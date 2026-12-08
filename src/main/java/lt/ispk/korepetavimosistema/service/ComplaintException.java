package lt.ispk.korepetavimosistema.service;

/**
 * Netinkami skundo duomenys. Pranešimas rodomas naudotojui, todėl jis lietuviškas.
 */
public class ComplaintException extends RuntimeException {

    public ComplaintException(String message) {
        super(message);
    }
}
