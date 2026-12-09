package lt.ispk.korepetavimosistema.ai;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

/** TXT turi būti UTF-8. Sugadinti baitai netampa klaidinančia RAG medžiaga. */
final class AiUtf8 {
    private AiUtf8() { }

    static String decode(byte[] bytes) throws CharacterCodingException {
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }
}
