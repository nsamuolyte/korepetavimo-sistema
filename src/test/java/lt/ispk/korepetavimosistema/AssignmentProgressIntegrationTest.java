package lt.ispk.korepetavimosistema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.Lesson;
import lt.ispk.korepetavimosistema.model.LessonStatus;
import lt.ispk.korepetavimosistema.model.LinkStatus;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.ProgressNote;
import lt.ispk.korepetavimosistema.model.Submission;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.AssignmentRow;
import lt.ispk.korepetavimosistema.service.AssignmentService;
import lt.ispk.korepetavimosistema.service.LearningAccessService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.ProgressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 3 sprintas: užduočių pateikimas, vertinimas ir pažangos registravimas
 * (US-M06 kr. 2–5, US-K07, US-M07, US-T05 kr. 3, US-T06; FR-35 – FR-37, NFR-A4).
 */
class AssignmentProgressIntegrationTest extends IntegrationTestBase {

    @Autowired private AssignmentService assignmentService;
    @Autowired private ProgressService progressService;
    @Autowired private LearningAccessService access;

    private User tutor;
    private User student;
    private User guardian;
    private Lesson completedLesson;

    @BeforeEach
    void setUp() {
        tutor = tutor("tutor@test.lt", "20.00");
        student = user("student@test.lt", UserRole.STUDENT);
        guardian = user("guardian@test.lt", UserRole.GUARDIAN);
        link(guardian, student, LinkStatus.APPROVED);
        completedLesson = lessonDirect(tutor, student, lessonStart(10), LessonStatus.COMPLETED, "20.00");
    }

    private Assignment newAssignment() {
        return assignmentService.create(tutor, student.getId(), "Uždaviniai", "Išspręsti 1–5", null, null);
    }

    private static MockMultipartFile file(String name) {
        return new MockMultipartFile("file", name, "text/plain", "sprendimai".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Mokinys pateikia darbą – korepetitorius jį mato ir gauna pranešimą; būsena „Pateikta“")
    void studentSubmitsAndTutorSeesIt() {
        Assignment assignment = newAssignment();

        assignmentService.submit(student, assignment.getId(), "Mano atsakymai", file("sprendimai.txt"));

        Submission submission = assignmentService.submissionFor(assignment.getId()).orElseThrow();
        assertEquals("sprendimai.txt", submission.getOriginalFileName());
        assertEquals(submission.getId(), assignmentService.getSubmissionForDownload(tutor, submission.getId()).getId());
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(tutor.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.SUBMISSION));

        AssignmentRow row = assignmentService.rowsForStudent(student.getId()).get(0);
        assertTrue(row.isSubmitted());
        assertFalse(row.isGraded());
    }

    @Test
    @DisplayName("Tuščio darbo pateikti negalima; iki įvertinimo darbą galima pakeisti, po įvertinimo – ne")
    void resubmitOnlyUntilGraded() {
        Assignment assignment = newAssignment();

        assertThrows(LearningException.class, () -> assignmentService.submit(student, assignment.getId(), " ", null));

        assignmentService.submit(student, assignment.getId(), "Pirma versija", null);
        assignmentService.submit(student, assignment.getId(), "Antra versija", null);
        assertEquals("Antra versija", assignmentService.submissionFor(assignment.getId()).orElseThrow().getComment());
        assertEquals(1, submissionRepository.count());

        assignmentService.grade(tutor, assignment.getId(), 8, "Gerai");
        assertThrows(LearningException.class, () ->
                assignmentService.submit(student, assignment.getId(), "Trečia versija", null));
    }

    @Test
    @DisplayName("NFR-A4: kitas mokinys negali matyti ar pateikti svetimos užduoties")
    void otherStudentCannotAccessAssignment() {
        Assignment assignment = newAssignment();
        User other = user("other@test.lt", UserRole.STUDENT);

        assertThrows(LearningException.class, () -> assignmentService.getForViewer(other, assignment.getId()));
        assertThrows(LearningException.class, () ->
                assignmentService.submit(other, assignment.getId(), "Svetimas", null));
        assertThrows(LearningException.class, () ->
                assignmentService.submit(guardian, assignment.getId(), "Globėjas", null));
    }

    @Test
    @DisplayName("US-K07: korepetitorius įvertina darbą 1–10 – mokinys ir globėjas gauna pranešimą ir mato įvertinimą")
    void tutorGradesSubmission() {
        Assignment assignment = newAssignment();
        assignmentService.submit(student, assignment.getId(), "Atsakymai", null);

        assignmentService.grade(tutor, assignment.getId(), 9, "Puiku");

        List<Submission> graded = progressService.gradedSubmissions(student.getId());
        assertEquals(1, graded.size());
        assertEquals(9, graded.get(0).getGrade());
        assertEquals("Puiku", graded.get(0).getFeedback());
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(student.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.GRADE));
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(guardian.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.GRADE));
        assertEquals(assignment.getId(), assignmentService.getForViewer(guardian, assignment.getId()).getId());
    }

    @Test
    @DisplayName("Įvertinimas už 1–10 ribų atmetamas; kitas korepetitorius vertinti negali")
    void gradeValidation() {
        Assignment assignment = newAssignment();
        assignmentService.submit(student, assignment.getId(), "Atsakymai", null);
        User otherTutor = tutor("other.tutor@test.lt", "25.00");

        assertThrows(LearningException.class, () -> assignmentService.grade(tutor, assignment.getId(), 0, null));
        assertThrows(LearningException.class, () -> assignmentService.grade(tutor, assignment.getId(), 11, null));
        assertThrows(LearningException.class, () -> assignmentService.grade(otherTutor, assignment.getId(), 9, null));
        assertNull(assignmentService.submissionFor(assignment.getId()).orElseThrow().getGrade());
    }

    @Test
    @DisplayName("Nepateikto darbo įvertinti negalima")
    void cannotGradeWithoutSubmission() {
        Assignment assignment = newAssignment();

        assertThrows(LearningException.class, () -> assignmentService.grade(tutor, assignment.getId(), 9, null));
    }

    @Test
    @DisplayName("US-K07 kr. 3: pažangos įrašas po pamokos matomas mokiniui ir globėjui, kitiems – ne")
    void progressNoteVisibility() {
        ProgressNote note = progressService.addNote(tutor, student.getId(), completedLesson.getId(),
                "Lygtys", "Supranta gerai", 8);

        assertEquals(1, progressService.notesForStudent(student.getId()).size());
        assertEquals(completedLesson.getId(), note.getLesson().getId());
        assertTrue(access.canViewStudent(student, student.getId()));
        assertTrue(access.canViewStudent(guardian, student.getId()));

        User otherStudent = user("other@test.lt", UserRole.STUDENT);
        User otherGuardian = user("other.guardian@test.lt", UserRole.GUARDIAN);
        assertFalse(access.canViewStudent(otherStudent, student.getId()));
        assertFalse(access.canViewStudent(otherGuardian, student.getId()));
        assertThrows(LearningException.class, () -> access.resolveViewedStudent(otherGuardian, student.getId()));
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(guardian.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.PROGRESS));
    }

    @Test
    @DisplayName("US-K07 kr. 6: korepetitorius negali registruoti pažangos ne savo mokiniui ar neįvykusiai pamokai")
    void progressNoteRules() {
        User otherStudent = user("other@test.lt", UserRole.STUDENT);
        Lesson scheduled = lessonDirect(tutor, student, lessonStart(14), LessonStatus.SCHEDULED, "20.00");

        assertThrows(LearningException.class, () -> progressService.addNote(tutor, otherStudent.getId(), null,
                "Tema", "Pastabos", null));
        assertThrows(LearningException.class, () -> progressService.addNote(tutor, student.getId(), scheduled.getId(),
                "Tema", "Pastabos", null));
        assertThrows(LearningException.class, () -> progressService.addNote(tutor, student.getId(), null,
                "Tema", "Pastabos", 11));
        assertThrows(LearningException.class, () -> progressService.addNote(tutor, student.getId(), null,
                "Tema", " ", null));
        assertTrue(progressNoteRepository.findAll().isEmpty());
    }

    @Test
    @DisplayName("Pažangos suvestinėje teisingai apskaičiuojamas įvertinimų vidurkis")
    void averageGradeIsCalculated() {
        Assignment first = newAssignment();
        Assignment second = newAssignment();
        assignmentService.submit(student, first.getId(), "A", null);
        assignmentService.submit(student, second.getId(), "B", null);
        assignmentService.grade(tutor, first.getId(), 8, null);
        assignmentService.grade(tutor, second.getId(), 9, null);

        assertEquals(8.5, progressService.averageGrade(progressService.gradedSubmissions(student.getId())));
        assertNull(progressService.averageGrade(List.of()));
    }
}
