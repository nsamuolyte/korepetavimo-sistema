package lt.ispk.korepetavimosistema.ai;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiTutorRankingTest {
    private static final String REASON = "Mokiniui gali tikti lėtesnis mokymosi tempas.";
    private static final String SOURCE = "Dirbame pagal mokinio tempą.";
    private static final Map<Long, String> DATA = Map.of(1L, SOURCE, 2L, "Ruošiu PUPP ir VBE.");

    @Test void realEvidenceAndRankArePreserved() {
        var result = AiTutorRanking.parse("2|Padės ruoštis egzaminams pagal aprašymą.|Ruošiu PUPP ir VBE.\n1|"
                + REASON + "|" + SOURCE, DATA);
        assertEquals(2, result.size());
        assertEquals(2L, result.getFirst().id());
        assertEquals(REASON, result.getLast().reason());
    }

    @Test void wrongCandidateAndInventedEvidenceAreRejected() {
        assertTrue(AiTutorRanking.parse("3|" + REASON + "|" + SOURCE, DATA).isEmpty());
        assertTrue(AiTutorRanking.parse("2|" + REASON + "|" + SOURCE, DATA).isEmpty());
        assertTrue(AiTutorRanking.parse("1|" + REASON + "|Moko vektorių ir trigonometrijos.", DATA).isEmpty());
    }

    @Test void duplicateShortOrLegacyOutputIsRejected() {
        String valid = "1|" + REASON + "|" + SOURCE;
        assertEquals(1, AiTutorRanking.parse(valid + "\n" + valid, DATA).size());
        assertTrue(AiTutorRanking.parse("1|Tinka", DATA).isEmpty());
        assertTrue(AiTutorRanking.parse("1|" + REASON + "|tempą", DATA).isEmpty());
    }

    @Test void ratingUsesActualTenPointScaleAndRegularization() {
        assertEquals(0.7, AiTutorRanking.ratingScore(null, 0), 0.0001);
        assertTrue(AiTutorRanking.ratingScore(10.0, 100) <= 1.0);
        assertTrue(AiTutorRanking.ratingScore(9.0, 10) > AiTutorRanking.ratingScore(8.0, 10));
        assertTrue(AiTutorRanking.ratingScore(10.0, 1) < AiTutorRanking.ratingScore(9.0, 100));
        assertEquals(0.7, AiTutorRanking.ratingScore(Double.NaN, 100), 0.0001);
    }
}
