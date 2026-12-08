package lt.ispk.korepetavimosistema.service;

/**
 * Diske išsaugoto failo aprašas.
 *
 * @param originalName failo pavadinimas, kaip jį įkėlė naudotojas
 * @param storedName   unikalus pavadinimas diske
 * @param contentType  MIME tipas
 * @param size         dydis baitais
 */
public record StoredFile(String originalName, String storedName, String contentType, long size) {
}
