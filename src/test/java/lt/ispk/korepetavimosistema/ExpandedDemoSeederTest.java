package lt.ispk.korepetavimosistema;

import jakarta.persistence.EntityManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import lt.ispk.korepetavimosistema.config.DataSeeder;
import lt.ispk.korepetavimosistema.config.DemoCurriculum;
import lt.ispk.korepetavimosistema.config.ExpandedDemoSeeder;
import lt.ispk.korepetavimosistema.model.Lesson;
import lt.ispk.korepetavimosistema.model.LessonStatus;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

class ExpandedDemoSeederTest extends IntegrationTestBase {
    @Autowired private EntityManager em;
    @TempDir Path files;

    @Test
    @Transactional
    void expandedDatasetHasConsistentRelationsAndDoesNotDuplicate() throws Exception {
        user(DataSeeder.MARKER_EMAIL, UserRole.ADMIN);
        tutor("jonas@demo.lt", "20.00");
        for (String email : List.of("lukas@demo.lt", "ieva@demo.lt", "matas@demo.lt", "gabija@demo.lt")) {
            user(email, UserRole.STUDENT);
        }
        var seeder = new ExpandedDemoSeeder(em, new FileStorageService(files.toString()), passwordEncoder);
        seeder.run();
        em.flush();
        assertEquals(126L, userRepository.count());
        assertEquals(41L, tutorProfileRepository.count());
        assertEquals(48L, guardianStudentRepository.count());
        assertEquals(486L, lessonRepository.count());
        assertEquals(162L, learningMaterialRepository.count());
        assertEquals(486L, assignmentRepository.count());
        assertEquals(405L, submissionRepository.count());
        assertEquals(324L, progressNoteRepository.count());
        assertEquals(162L, reviewRepository.count());
        assertEquals(30L, complaintRepository.count());
        assertEquals(80L, lessonPackageRepository.count());
        assertEquals(36L, payoutRepository.count());
        assertEquals(0L, em.createQuery("select count(s) from Submission s where s.submittedAt > :now or s.gradedAt > :now", Long.class)
                .setParameter("now", LocalDateTime.now()).getSingleResult());
        assertEquals(0L, em.createQuery("select count(n) from ProgressNote n where n.lesson.student.id <> n.student.id or n.lesson.tutor.id <> n.tutor.id", Long.class).getSingleResult());
        assertEquals(0L, em.createQuery("select count(a) from Assignment a where a.material.student.id <> a.student.id or a.material.tutor.id <> a.tutor.id", Long.class).getSingleResult());
        List<Lesson> lessons = lessonRepository.findAll();
        for (Lesson a : lessons) {
            assertTrue(a.getStatus() != LessonStatus.COMPLETED || a.getEndTime().isBefore(LocalDateTime.now()));
            if (a.getStatus() == LessonStatus.CANCELLED) { continue; }
            for (Lesson b : lessons) {
                if (b.getStatus() == LessonStatus.CANCELLED || a.getId().equals(b.getId())) { continue; }
                boolean shared = a.getTutor().getId().equals(b.getTutor().getId()) || a.getStudent().getId().equals(b.getStudent().getId());
                assertFalse(shared && a.getStartTime().isBefore(b.getEndTime()) && b.getStartTime().isBefore(a.getEndTime()), "Overlapping demo lessons");
            }
        }
        try (var stream = Files.list(files.resolve(FileStorageService.MATERIALS))) {
            assertEquals(162L, stream.count());
        }
        seeder.run();
        em.flush();
        assertEquals(486L, lessonRepository.count());
        assertEquals(162L, learningMaterialRepository.count());
        try (var stream = Files.list(files.resolve(FileStorageService.MATERIALS))) {
            assertEquals(162L, stream.count());
        }
    }

    @Test
    void allSubjectsHaveMeaningfulOriginalTheoryAndExercises() {
        for (String subject : List.of("Matematika", "Fizika", "Anglų kalba", "Lietuvių kalba", "Chemija", "Informatika", "Biologija", "Istorija")) {
            var topics = DemoCurriculum.topics(subject);
            assertTrue(topics.size() >= 2);
            for (var topic : topics) {
                assertTrue(topic.theory().length() > 100);
                assertFalse(topic.exercise().isBlank());
                assertFalse(topic.solution().isBlank());
                assertFalse(topic.misconception().isBlank());
            }
        }
    }
}
