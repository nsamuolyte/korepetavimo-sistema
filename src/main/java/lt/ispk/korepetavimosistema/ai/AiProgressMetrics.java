package lt.ispk.korepetavimosistema.ai;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.ProgressNote;
import lt.ispk.korepetavimosistema.model.Submission;

/** Deterministiniai skaičiavimai. Užduoties pateikimas nėra tas pats kaip įvertinimas. */
public final class AiProgressMetrics {
    public record Topic(String name, double average, int count) { }
    public record Week(String date, double average, int count) { }
    public record Summary(int tasks, int submitted, int overdue, int grades, Double average,
                   Double change30Days, List<Topic> topics, List<Week> weeks) {
        String facts() {
            StringBuilder result = new StringBuilder("Užduotys: " + tasks + "; pateiktos: " + submitted
                    + "; vėluojančios (nepateiktos): " + overdue + "; įvertinti darbai: " + grades + '\n');
            result.append("Įvertinimų vidurkis: ").append(average == null ? "nėra" : average).append('\n');
            result.append("Paskutinių 30 dienų ir ankstesnių 30 dienų vidurkių skirtumas: ")
                    .append(change30Days == null ? "nepakanka duomenų" : change30Days).append('\n');
            for (Topic t : topics) { result.append("Tema: ").append(t.name()).append(" | balų vidurkis: ")
                    .append(t.average()).append(" | įrašai: ").append(t.count()).append('\n'); }
            for (Week w : weeks) { result.append("Savaitė nuo ").append(w.date()).append(" | vidurkis: ")
                    .append(w.average()).append(" | įvertinimai: ").append(w.count()).append('\n'); }
            return result.toString();
        }
    }
    private AiProgressMetrics() { }

    static Summary calculate(List<Assignment> tasks, List<Submission> submissions, List<Submission> grades,
                             List<ProgressNote> notes, LocalDate today) {
        Set<Long> submittedIds = submissions.stream().map(s -> s.getAssignment().getId()).collect(Collectors.toSet());
        int submitted = (int) tasks.stream().filter(t -> submittedIds.contains(t.getId())).count();
        int overdue = (int) tasks.stream().filter(t -> !submittedIds.contains(t.getId())
                && t.getDueDate() != null && t.getDueDate().isBefore(today)).count();
        List<Submission> rated = grades.stream().filter(g -> g.getGrade() != null).toList();
        Double avg = average(rated);
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        LocalDateTime middle = end.minusDays(30);
        var recent = rated.stream().filter(g -> inPeriod(g, middle, end)).toList();
        var prior = rated.stream().filter(g -> inPeriod(g, middle.minusDays(30), middle)).toList();
        Double change = recent.size() >= 2 && prior.size() >= 2 ? round(average(recent) - average(prior)) : null;
        Map<String, List<Integer>> grouped = new TreeMap<>();
        for (ProgressNote note : notes) {
            if (note.getScore() != null && note.getTopic() != null) {
                String topic = note.getTopic().strip().toLowerCase(Locale.ROOT);
                grouped.computeIfAbsent(topic, k -> new ArrayList<>()).add(note.getScore());
            }
        }
        List<Topic> topics = grouped.entrySet().stream().map(e -> new Topic(e.getKey(),
                round(e.getValue().stream().mapToInt(Integer::intValue).average().orElseThrow()), e.getValue().size()))
                .sorted(Comparator.comparingDouble(Topic::average)).limit(30).toList();
        Map<LocalDate, List<Submission>> byWeek = new TreeMap<>();
        for (Submission grade : rated) {
            if (!inPeriod(grade, end.minusWeeks(12), end)) { continue; }
            LocalDate day = grade.getGradedAt().toLocalDate();
            LocalDate monday = day.minusDays(day.getDayOfWeek().getValue() - 1L);
            byWeek.computeIfAbsent(monday, k -> new ArrayList<>()).add(grade);
        }
        List<Week> weeks = byWeek.entrySet().stream().map(e -> new Week(e.getKey().toString(),
                average(e.getValue()), e.getValue().size())).toList();
        return new Summary(tasks.size(), submitted, overdue, rated.size(), avg, change, topics, weeks);
    }
    private static boolean inPeriod(Submission g, LocalDateTime from, LocalDateTime to) {
        return g.getGradedAt() != null && !g.getGradedAt().isBefore(from) && g.getGradedAt().isBefore(to);
    }
    private static Double average(List<Submission> grades) {
        return grades.isEmpty() ? null : round(grades.stream().mapToInt(Submission::getGrade).average().orElseThrow());
    }
    private static double round(double value) { return Math.round(value * 100) / 100.0; }
}
