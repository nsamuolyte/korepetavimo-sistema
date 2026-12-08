package lt.ispk.korepetavimosistema.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.Submission;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.AssignmentRepository;
import lt.ispk.korepetavimosistema.repository.LearningMaterialRepository;
import lt.ispk.korepetavimosistema.repository.SubmissionRepository;
import lt.ispk.korepetavimosistema.util.LtFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Užduočių kūrimas, mokinių darbų pateikimas ir vertinimas
 * (US-K06 kr. 3, US-M06 kr. 2–5, US-T05 kr. 2–3, US-K07 kr. 1–2; FR-33 – FR-36).
 */
@Service
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final LearningMaterialRepository materialRepository;
    private final LearningAccessService access;
    private final FileStorageService storage;
    private final NotificationService notificationService;

    public AssignmentService(AssignmentRepository assignmentRepository,
                             SubmissionRepository submissionRepository,
                             LearningMaterialRepository materialRepository,
                             LearningAccessService access,
                             FileStorageService storage,
                             NotificationService notificationService) {
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.materialRepository = materialRepository;
        this.access = access;
        this.storage = storage;
        this.notificationService = notificationService;
    }

    // ======================= Užduotys =======================

    @Transactional
    public Assignment create(User tutor, Long studentId, String title, String description,
                             LocalDate dueDate, Long materialId) {
        User student = access.requireTutorStudent(tutor, studentId);
        if (dueDate != null && dueDate.isBefore(LocalDate.now())) {
            throw new LearningException("Atlikimo terminas negali būti praeityje.");
        }

        Assignment assignment = new Assignment();
        assignment.setTutor(tutor);
        assignment.setStudent(student);
        assignment.setTitle(TextRules.required(title, LearningMaterialService.TITLE_MAX,
                "Įveskite užduoties pavadinimą."));
        assignment.setDescription(TextRules.optional(description, LearningMaterialService.TEXT_MAX));
        assignment.setDueDate(dueDate);
        assignment.setMaterial(materialFor(tutor, student, materialId));
        Assignment saved = assignmentRepository.save(assignment);

        String due = dueDate == null ? "" : " Atlikti iki " + LtFormat.date(dueDate) + ".";
        notificationService.notify(student, NotificationType.ASSIGNMENT,
                LessonService.fullName(tutor) + " paskyrė naują užduotį: „" + saved.getTitle() + "“." + due,
                "/learning/assignments/" + saved.getId());
        return saved;
    }

    /** Susieta medžiaga turi būti to paties korepetitoriaus ir skirta tam pačiam mokiniui. */
    private LearningMaterial materialFor(User tutor, User student, Long materialId) {
        if (materialId == null) {
            return null;
        }
        LearningMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new LearningException("Pasirinkta medžiaga nerasta."));
        if (!material.getTutor().getId().equals(tutor.getId())
                || !material.getStudent().getId().equals(student.getId())) {
            throw new LearningException("Galima susieti tik su šiam mokiniui įkelta savo medžiaga.");
        }
        return material;
    }

    /** Užduotis, jei naudotojas turi teisę ją matyti (korepetitorius – tik savo sukurtas). */
    public Assignment getForViewer(User user, Long assignmentId) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new LearningException("Užduotis nerasta."));
        boolean allowed = user.getRole() == UserRole.TUTOR
                ? assignment.getTutor().getId().equals(user.getId())
                : access.canViewStudent(user, assignment.getStudent().getId());
        if (!allowed) {
            throw new LearningException("Neturite teisės matyti šios užduoties.");
        }
        return assignment;
    }

    public List<AssignmentRow> rowsForTutor(User tutor) {
        return rows(assignmentRepository.findByTutorIdOrderByCreatedAtDesc(tutor.getId()));
    }

    public List<AssignmentRow> rowsForStudent(Long studentId) {
        return rows(assignmentRepository.findByStudentIdOrderByCreatedAtDesc(studentId));
    }

    private List<AssignmentRow> rows(List<Assignment> assignments) {
        if (assignments.isEmpty()) {
            return List.of();
        }
        Map<Long, Submission> byAssignment = submissionRepository
                .findByAssignmentIdIn(assignments.stream().map(Assignment::getId).toList())
                .stream()
                .collect(Collectors.toMap(s -> s.getAssignment().getId(), Function.identity()));
        return assignments.stream()
                .map(a -> new AssignmentRow(a, byAssignment.get(a.getId())))
                .toList();
    }

    public Optional<Submission> submissionFor(Long assignmentId) {
        return submissionRepository.findByAssignmentId(assignmentId);
    }

    // ======================= Pateikimas =======================

    /**
     * Mokinys pateikia atliktą darbą (tekstu ir (arba) failu). Iki įvertinimo
     * pateikimą galima pakeisti – senas failas pakeičiamas nauju.
     */
    @Transactional
    public Submission submit(User student, Long assignmentId, String comment, MultipartFile file) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new LearningException("Užduotis nerasta."));
        if (student.getRole() != UserRole.STUDENT
                || !assignment.getStudent().getId().equals(student.getId())) {
            throw new LearningException("Galite pateikti tik jums paskirtą užduotį.");
        }
        String cleanComment = TextRules.optional(comment, LearningMaterialService.TEXT_MAX);
        boolean hasFile = file != null && !file.isEmpty();
        if (cleanComment == null && !hasFile) {
            throw new LearningException("Įkelkite failą arba parašykite atsakymą.");
        }

        Submission submission = submissionRepository.findByAssignmentId(assignmentId).orElse(null);
        if (submission != null && submission.isGraded()) {
            throw new LearningException("Darbas jau įvertintas – jo pakeisti nebegalima.");
        }
        StoredFile stored = hasFile ? storage.store(file, FileStorageService.SUBMISSIONS) : null;
        boolean resubmitted = submission != null;
        if (submission == null) {
            submission = new Submission();
            submission.setAssignment(assignment);
            submission.setStudent(student);
        }
        if (stored != null) {
            storage.delete(FileStorageService.SUBMISSIONS, submission.getStoredFileName());
            submission.setOriginalFileName(stored.originalName());
            submission.setStoredFileName(stored.storedName());
            submission.setContentType(stored.contentType());
            submission.setSizeBytes(stored.size());
        }
        submission.setComment(cleanComment);
        submission.setSubmittedAt(LocalDateTime.now());
        Submission saved = submissionRepository.save(submission);

        notificationService.notify(assignment.getTutor(), NotificationType.SUBMISSION,
                LessonService.fullName(student) + (resubmitted ? " atnaujino" : " pateikė")
                        + " užduotį „" + assignment.getTitle() + "“.",
                "/tutor/assignments/" + assignment.getId());
        return saved;
    }

    /** Pateiktas darbas atsisiuntimui, jei naudotojas turi teisę jį matyti. */
    public Submission getSubmissionForDownload(User user, Long submissionId) {
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new LearningException("Pateiktas darbas nerastas."));
        getForViewer(user, submission.getAssignment().getId());
        if (!submission.hasFile()) {
            throw new LearningException("Prie šio darbo failas nepridėtas.");
        }
        return submission;
    }

    // ======================= Vertinimas =======================

    /** Korepetitorius įvertina darbą 1–10 ir parašo pastabas (US-K07 kr. 1–2, 4). */
    @Transactional
    public Submission grade(User tutor, Long assignmentId, Integer grade, String feedback) {
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new LearningException("Užduotis nerasta."));
        if (!assignment.getTutor().getId().equals(tutor.getId())) {
            throw new LearningException("Galite vertinti tik savo paskirtas užduotis.");
        }
        Submission submission = submissionRepository.findByAssignmentId(assignmentId)
                .orElseThrow(() -> new LearningException("Mokinys šios užduoties dar nepateikė."));
        if (grade == null) {
            throw new LearningException("Įveskite įvertinimą nuo 1 iki 10.");
        }
        submission.setGrade(TextRules.score(grade, "Įvertinimas turi būti nuo 1 iki 10."));
        submission.setFeedback(TextRules.optional(feedback, LearningMaterialService.TEXT_MAX));
        submission.setGradedAt(LocalDateTime.now());
        Submission saved = submissionRepository.save(submission);

        User student = assignment.getStudent();
        String text = "Užduotis „" + assignment.getTitle() + "“ įvertinta: " + grade + "/10.";
        notificationService.notify(student, NotificationType.GRADE, text, "/learning/progress");
        for (User guardian : access.approvedGuardians(student.getId())) {
            notificationService.notify(guardian, NotificationType.GRADE,
                    LessonService.fullName(student) + ": " + text,
                    "/learning/progress?studentId=" + student.getId());
        }
        return saved;
    }
}
