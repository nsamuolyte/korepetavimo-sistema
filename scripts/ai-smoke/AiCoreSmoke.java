package lt.ispk.korepetavimosistema.ai;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
public class AiCoreSmoke {
    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }
    public static void main(String[] args) throws Exception {
        var now = new AtomicLong();
        var index = new AiCircuit(now::get);
        var chat = new AiCircuit(now::get);
        index.failure(); index.failure();
        check(!index.blocked(), "two failures do not open circuit");
        index.failure();
        check(index.blocked(), "third failure opens indexing circuit");
        chat.success();
        check(!chat.blocked() && index.blocked(), "circuits are independent");
        index.success();
        check(index.blocked(), "in-flight success cannot prematurely close open circuit");
        now.addAndGet(TimeUnit.SECONDS.toNanos(20));
        check(!index.blocked(), "cooldown expires");
        index.failure();
        check(index.blocked(), "failed recovery opens circuit again");
        now.addAndGet(TimeUnit.SECONDS.toNanos(20));
        index.success(); index.failure();
        check(!index.blocked(), "successful recovery resets failure count");
        check(AiPrivacy.redact("a@b.lt +370 61234567 12345678901").equals("[el. paštas] [telefonas] [asmens kodas]"), "contact masking");
        check(AiPrivacy.redactNames("JONAS Petraitis, jonasaitis; a@b.lt", java.util.List.of("Jonas", "Petraitis")).equals("[vardas] [vardas], jonasaitis; [el. paštas]"), "known names masked with word boundaries");
        check(AiPrivacy.limit("a😀b", 2).equals("a"), "truncation preserves surrogate pairs");
        check(AiHistory.latest("old" + "x".repeat(1200) + "new").length() == 1000
                && AiHistory.latest("old" + "x".repeat(1200) + "new").endsWith("new"), "latest 1000, not prefix");
        check(AiHistory.latest("😀" + "x".repeat(999)).equals("x".repeat(999)), "history tail preserves surrogate pairs");
        check(AiHistory.latest("test@demo.lt").equals("[el. paštas]"), "history redacts contacts");
        check(AiHistory.searchQuery("kiek yra 2+3?", "vektoriai").equals("kiek yra 2+3?"), "new question not diluted by old subject");
        check(AiHistory.searchQuery("kodėl?", "vektoriai").endsWith("vektoriai"), "follow-up retrieval uses history");
        check(AiUtf8.decode("\uFEFFLietuviškas tekstas".getBytes(java.nio.charset.StandardCharsets.UTF_8)).equals("Lietuviškas tekstas"), "UTF-8 BOM removed");
        check(AiUtf8.decode(new byte[0]).isEmpty(), "empty TXT remains empty");
        boolean malformed = false;
        try { AiUtf8.decode(new byte[]{(byte) 0xC3, 0x28}); }
        catch (java.nio.charset.CharacterCodingException expected) { malformed = true; }
        check(malformed, "malformed UTF-8 rejected rather than silently replaced");
        var cache = new AiQueryCache(2, 60, now::get);
        float[] original = {1, 2};
        cache.put(1L, "model", "tema", original);
        original[0] = 9;
        check(cache.get(1L, "model", "tema")[0] == 1, "cache defensive input copy");
        cache.get(1L, "model", "tema")[0] = 8;
        check(cache.get(1L, "model", "tema")[0] == 1, "cache defensive output copy");
        check(cache.get(2L, "model", "tema").length == 0 && cache.get(1L, "other", "tema").length == 0, "cache student and model isolation");
        cache.put(1L, "model", "invalid", new float[]{Float.NaN});
        check(cache.get(1L, "model", "invalid").length == 0, "invalid vector not cached");
        cache.put(1L, "model", "zero", new float[]{0});
        check(cache.get(1L, "model", "zero").length == 0, "zero vector not cached");
        cache.put(1L, "model", "second", new float[]{1});
        cache.put(1L, "model", "third", new float[]{1});
        check(cache.get(1L, "model", "tema").length == 0, "cache capacity enforced");
        now.addAndGet(TimeUnit.SECONDS.toNanos(60));
        check(cache.get(1L, "model", "second").length == 0, "cache TTL enforced");
        check(AiSearchTerms.lexical("Kaip paaiškink fotosintezė augaluose").equals("fotosintezė OR augaluose"), "lexical terms remove common words");
        check(AiSearchTerms.lexical("kaip prašau").isEmpty(), "no broad lexical match for stopwords");
        check(AiSearchTerms.prefixQuery("nesuprantu as tos sudinos vektoriu temos").equals("vektor:*"), "casual Lithuanian query without accents");
        check(AiSearchTerms.prefixQuery("nesuprantu as tos sudinos vektorių temos").equals("vektor:*"), "Lithuanian inflected query");
        check(AiAnswerPolicy.crisis("Noriu nusižudyti") && !AiAnswerPolicy.crisis("Biologijos užduotis"), "explicit crisis local routing");
        check(AiAnswerPolicy.safetySignal(" SAUGA "), "safety signal recognized");
        check(!AiAnswerPolicy.validExplanation("https://example.invalid") && AiAnswerPolicy.validExplanation("Paaiškinimas"), "unsafe output link rejected");
        check(!AiAnswerPolicy.withinWordLimit("žodis ".repeat(201)), "answer word limit");
        check(AiPrivacy.redact("LT12 1234 5678 9012 3456 0 61234567 ž@p.lt").equals("[banko sąskaita] [telefonas] [el. paštas]"), "IBAN, local telephone and Unicode email masked");
    }
}
