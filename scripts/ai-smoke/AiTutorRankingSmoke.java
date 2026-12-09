package lt.ispk.korepetavimosistema.ai;
import java.util.Map;
public final class AiTutorRankingSmoke {
    private static int passed;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Ranking check " + (passed + 1));
        passed++;
    }
    public static void main(String[] args) {
        String source = "Dirbame pagal mokinio tempą.";
        String reason = "Mokiniui gali tikti lėtesnis mokymosi tempas.";
        var data = Map.of(1L, source, 2L, "Ruošiu PUPP ir VBE.");
        String valid = "1|" + reason + "|" + source;
        check(AiTutorRanking.parse(valid, data).size() == 1);
        check(AiTutorRanking.parse(valid + "\n" + valid, data).size() == 1);
        check(AiTutorRanking.parse("2|" + reason + "|" + source, data).isEmpty());
        check(AiTutorRanking.parse("999|" + reason + "|" + source, data).isEmpty());
        check(AiTutorRanking.parse("1|Tinka", data).isEmpty());
        check(AiTutorRanking.parse("1|" + reason + "|tempą", data).isEmpty());
        check(AiTutorRanking.parse("1|" + reason + "|Išgalvota informacija", data).isEmpty());
        check(AiTutorRanking.parse("2|Padės ruoštis egzaminams pagal aprašymą.|Ruošiu PUPP ir VBE.\n" + valid, data).get(0).id() == 2L);
        check(Math.abs(AiTutorRanking.ratingScore(null, 0) - 0.7) < 0.0001);
        check(AiTutorRanking.ratingScore(10.0, 100) <= 1.0);
        check(AiTutorRanking.ratingScore(9.0, 10) > AiTutorRanking.ratingScore(8.0, 10));
        check(AiTutorRanking.ratingScore(10.0, 1) < AiTutorRanking.ratingScore(9.0, 100));
        check(Math.abs(AiTutorRanking.ratingScore(Double.NaN, 100) - 0.7) < 0.0001);
        System.out.println("Tutor ranking smoke: " + passed + "/13 passed");
    }
}
