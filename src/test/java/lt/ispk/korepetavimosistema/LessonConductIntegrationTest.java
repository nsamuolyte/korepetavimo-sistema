package lt.ispk.korepetavimosistema;

import lt.ispk.korepetavimosistema.model.*;
import lt.ispk.korepetavimosistema.service.BookingException;
import lt.ispk.korepetavimosistema.service.LessonService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pamokos vedimo integraciniai testai (FR-31–FR-32).
 */
class LessonConductIntegrationTest extends IntegrationTestBase {

    @Autowired
    private LessonService lessonService;

    @Test
    @DisplayName("Korepetitorius pradeda pamoką, mokinys gauna pranešimą")
    void tutorStartsLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusMinutes(5),
                LessonStatus.SCHEDULED, "20.00");

        lessonService.start(tutor, lesson.getId());

        assertEquals(LessonStatus.IN_PROGRESS,
                lessonRepository.findById(lesson.getId())
                        .orElseThrow().getStatus());

        assertEquals(1,
                notificationRepository.countByRecipientIdAndReadFalse(
                        student.getId()));
    }

    @Test
    @DisplayName("Mokinys negali pradėti pamokos")
    void studentCannotStartLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusMinutes(5),
                LessonStatus.SCHEDULED, "20.00");

        assertThrows(BookingException.class,
                () -> lessonService.start(student, lesson.getId()));
    }

    @Test
    @DisplayName("Pamokos negalima pradėti anksčiau numatyto laiko")
    void lessonCannotStartTooEarly() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().plusHours(1),
                LessonStatus.SCHEDULED, "20.00");

        assertThrows(BookingException.class,
                () -> lessonService.start(tutor, lesson.getId()));
    }

    @Test
    @DisplayName("Mokinys ir korepetitorius gali prisijungti prie vykstančios pamokos")
    void participantsCanJoinLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusMinutes(5),
                LessonStatus.IN_PROGRESS, "20.00");

        assertDoesNotThrow(
                () -> lessonService.join(student, lesson.getId()));

        assertDoesNotThrow(
                () -> lessonService.join(tutor, lesson.getId()));
    }

    @Test
    @DisplayName("Pašalinis mokinys negali prisijungti prie svetimos pamokos")
    void foreignStudentCannotJoinLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);
        User otherStudent = user("other@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusMinutes(5),
                LessonStatus.IN_PROGRESS, "20.00");

        assertThrows(BookingException.class,
                () -> lessonService.join(otherStudent, lesson.getId()));
    }

    @Test
    @DisplayName("Mokinys negali prisijungti prie dar nepradėtos pamokos")
    void studentCannotJoinScheduledLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().plusHours(1),
                LessonStatus.SCHEDULED, "20.00");

        assertThrows(BookingException.class,
                () -> lessonService.join(student, lesson.getId()));
    }

    @Test
    @DisplayName("Korepetitorius užbaigia vykstančią pamoką")
    void tutorCompletesLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusMinutes(5),
                LessonStatus.IN_PROGRESS, "20.00");

        lessonService.complete(tutor, lesson.getId());

        assertEquals(LessonStatus.COMPLETED,
                lessonRepository.findById(lesson.getId())
                        .orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Mokinys negali prisijungti prie užbaigtos pamokos")
    void studentCannotJoinCompletedLesson() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusHours(2),
                LessonStatus.COMPLETED, "20.00");

        assertThrows(BookingException.class,
                () -> lessonService.join(student, lesson.getId()));
    }

    @Test
    @DisplayName("Jau pradėtos pamokos negalima pradėti pakartotinai")
    void lessonCannotBeStartedTwice() {
        User tutor = tutor("tutor@test.lt", "20.00");
        User student = user("student@test.lt", UserRole.STUDENT);

        Lesson lesson = lessonDirect(tutor, student,
                LocalDateTime.now().minusMinutes(5),
                LessonStatus.IN_PROGRESS, "20.00");

        assertThrows(BookingException.class,
                () -> lessonService.start(tutor, lesson.getId()));
    }
}
