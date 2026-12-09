package lt.ispk.korepetavimosistema.service;

import java.util.List;
import java.util.OptionalDouble;
import lt.ispk.korepetavimosistema.model.Lesson;
import lt.ispk.korepetavimosistema.model.LessonStatus;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.ProgressNote;
import lt.ispk.korepetavimosistema.model.Submission;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.repository.LessonRepository;
import lt.ispk.korepetavimosistema.repository.ProgressNoteRepository;
import lt.ispk.korepetavimosistema.repository.SubmissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mokymosi pažangos registravimas ir peržiūra
 * (US-K07 kr. 3–6, US-M07, US-T06; FR-36, FR-37, NFR-A4).
 */
@Service
public class ProgressService {

    private final ProgressNoteRepository noteRepository;
    private final SubmissionRepository submissionRepository;
    private final LessonRepository lessonRepository;
    private final LearningAccessService access;
    private final NotificationService notificationService;

    public ProgressService(ProgressNoteRepository noteRepository,
                           SubmissionRepository submissionRepository,
                           LessonRepository lessonRepository,
                           LearningAccessService access,
                           NotificationService notificationService) {
        this.noteRepository = noteRepository;
        this.submissionRepository = submissionRepository;
        this.lessonRepository = lessonRepository;
        this.access = access;
        this.notificationService = notificationService;
    }

    /**
     * Korepetitorius užregistruoja mokinio pažangą po pamokos.
     *
     * @param lessonId įvykusi pamoka (neprivaloma)
     * @param score    temos įsisavinimas 1–10 (neprivaloma)
     */
    @Transactional
    public ProgressNote addNote(User tutor, Long studentId, Long lessonId,
                                String topic, String note, Integer score) {
        User student = access.requireTutorStudent(tutor, studentId);

        ProgressNote progress = new ProgressNote();
        progress.setTutor(tutor);
        progress.setStudent(student);
        progress.setLesson(lessonFor(tutor, student, lessonId));
        progress.setTopic(TextRules.required(topic, LearningMaterialService.TITLE_MAX, "Įveskite temą."));
        progress.setNote(TextRules.required(note, LearningMaterialService.TEXT_MAX,
                "Įrašykite pastabas apie mokinio pažangą."));
        progress.setScore(TextRules.score(score, "Temos įsisavinimas vertinamas nuo 1 iki 10."));
        ProgressNote saved = noteRepository.save(progress);

        String text = LessonService.fullName(tutor) + " įrašė pažangos pastabą: „" + saved.getTopic() + "“.";
        notificationService.notify(student, NotificationType.PROGRESS, text, "/learning/progress");
        for (User guardian : access.approvedGuardians(student.getId())) {
            notificationService.notify(guardian, NotificationType.PROGRESS,
                    LessonService.fullName(student) + ": " + text,
                    "/learning/progress?studentId=" + student.getId());
        }

        return saved;
    }

    /** Pažangos įrašas gali būti susietas tik su įvykusia šio korepetitoriaus ir mokinio pamoka. */
    private Lesson lessonFor(User tutor, User student, Long lessonId) {
        if (lessonId == null) {
            return null;
        }
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new LearningException("Pamoka nerasta."));
        if (!lesson.getTutor().getId().equals(tutor.getId())
                || !lesson.getStudent().getId().equals(student.getId())
                || lesson.getStatus() != LessonStatus.COMPLETED) {
            throw new LearningException("Pasirinkite įvykusią savo pamoką su šiuo mokiniu.");
        }
        return lesson;
    }

    /** Įvykusios korepetitoriaus pamokos (pažangos formos pasirinkimui), naujausios viršuje. */
    public List<Lesson> completedLessons(User tutor) {
        return lessonRepository.findByTutorIdOrderByStartTimeAsc(tutor.getId()).stream()
                .filter(l -> l.getStatus() == LessonStatus.COMPLETED)
                .sorted((a, b) -> b.getStartTime().compareTo(a.getStartTime()))
                .toList();
    }

    public List<ProgressNote> notesOfTutor(User tutor) {
        return noteRepository.findByTutorIdOrderByCreatedAtDesc(tutor.getId());
    }

    public List<ProgressNote> notesForStudent(Long studentId) {
        return noteRepository.findByStudentIdOrderByCreatedAtDesc(studentId);
    }

    public List<Submission> gradedSubmissions(Long studentId) {
        return submissionRepository.findByAssignmentStudentIdAndGradeIsNotNullOrderByGradedAtDesc(studentId);
    }

    /** Įvertintų darbų vidurkis; null – jei įvertinimų dar nėra. */
    public Double averageGrade(List<Submission> graded) {
        OptionalDouble average = graded.stream().mapToInt(Submission::getGrade).average();
        return average.isPresent() ? Math.round(average.getAsDouble() * 10) / 10.0 : null;
    }
}
