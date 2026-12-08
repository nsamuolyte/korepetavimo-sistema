package lt.ispk.korepetavimosistema.service;

/**
 * Mokymosi modulio (medžiaga, užduotys, pažanga) taisyklės pažeidimas.
 * Pranešimas rodomas naudotojui (VIR-P4), todėl jis lietuviškas ir suprantamas.
 */
public class LearningException extends RuntimeException {

    public LearningException(String message) {
        super(message);
    }
}
