package lt.ispk.korepetavimosistema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.LessonStatus;
import lt.ispk.korepetavimosistema.model.LinkStatus;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.AssignmentService;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import lt.ispk.korepetavimosistema.service.LearningAccessService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LearningMaterialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 3 sprintas: mokymosi medžiagos įkėlimas ir peržiūra
 * (US-K06, US-M06 kr. 1, US-T05 kr. 1, 5; FR-33, FR-34, NFR-VI6, NFR-J4, NFR-A4).
 */
class LearningMaterialIntegrationTest extends IntegrationTestBase {

    @Autowired private LearningMaterialService materialService;
    @Autowired private AssignmentService assignmentService;
    @Autowired private LearningAccessService access;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    private User tutor;
    private User student;

    @BeforeEach
    void setUp() {
        tutor = tutor("tutor@test.lt", "20.00");
        student = user("student@test.lt", UserRole.STUDENT);
        lessonDirect(tutor, student, lessonStart(10), LessonStatus.COMPLETED, "20.00");
    }

    private static MockMultipartFile file(String name, String content) {
        return new MockMultipartFile("file", name, "application/pdf", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Korepetitorius įkelia medžiagą savo mokiniui – mokinys ir patvirtintas globėjas ją mato, mokinys gauna pranešimą")
    void uploadedMaterialIsVisibleToStudentAndGuardian() {
        User guardian = user("guardian@test.lt", UserRole.GUARDIAN);
        link(guardian, student, LinkStatus.APPROVED);

        LearningMaterial material = materialService.upload(tutor, student.getId(), "Trupmenos",
                "Teorija", file("trupmenos.pdf", "PDF turinys"), true);

        assertEquals(1, materialService.forStudent(student.getId()).size());
        assertEquals("trupmenos.pdf", material.getOriginalFileName());
        assertEquals(material.getId(), materialService.getForDownload(student, material.getId()).getId());
        assertEquals(material.getId(), materialService.getForDownload(guardian, material.getId()).getId());
        assertTrue(Files.exists(Paths.get(uploadsDir, FileStorageService.MATERIALS, material.getStoredFileName())));
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(student.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.MATERIAL));
    }

    @Test
    @DisplayName("NFR-A4: medžiagos negalima įkelti mokiniui, su kuriuo korepetitorius neturi pamokų")
    void cannotUploadForForeignStudent() {
        User stranger = user("stranger@test.lt", UserRole.STUDENT);

        assertThrows(LearningException.class, () -> materialService.upload(tutor, stranger.getId(),
                "Medžiaga", null, file("a.pdf", "x"), true));
        assertTrue(learningMaterialRepository.findAll().isEmpty());
    }

    @Test
    @DisplayName("NFR-VI6: netinkamo formato failas atmetamas")
    void invalidFormatIsRejected() {
        MockMultipartFile exe = new MockMultipartFile("file", "virusas.exe", "application/octet-stream",
                new byte[]{1, 2, 3});

        LearningException e = assertThrows(LearningException.class, () ->
                materialService.upload(tutor, student.getId(), "Programa", null, exe, true));
        assertTrue(e.getMessage().contains("PDF, TXT, ZIP, DOC, DOCX"));
    }

    @Test
    @DisplayName("NFR-VI6: didesnis nei 20 MB failas atmetamas")
    void tooLargeFileIsRejected() {
        MockMultipartFile large = new MockMultipartFile("file", "didelis.pdf", "application/pdf",
                new byte[(int) FileStorageService.MAX_FILE_SIZE + 1]);

        LearningException e = assertThrows(LearningException.class, () ->
                materialService.upload(tutor, student.getId(), "Didelis", null, large, true));
        assertTrue(e.getMessage().contains("20 MB"));
    }

    @Test
    @DisplayName("NFR-J4: be patvirtinimo apie teisėtą medžiagą įkelti negalima")
    void legalConfirmationIsRequired() {
        assertThrows(LearningException.class, () -> materialService.upload(tutor, student.getId(),
                "Medžiaga", null, file("a.pdf", "x"), false));
    }

    @Test
    @DisplayName("Svetimas mokinys ir nesusietas globėjas medžiagos atsisiųsti negali")
    void foreignUsersCannotDownload() {
        User otherStudent = user("other@test.lt", UserRole.STUDENT);
        User pendingGuardian = user("pending@test.lt", UserRole.GUARDIAN);
        link(pendingGuardian, student, LinkStatus.PENDING);
        LearningMaterial material = materialService.upload(tutor, student.getId(), "Medžiaga", null,
                file("a.pdf", "x"), true);

        assertThrows(LearningException.class, () -> materialService.getForDownload(otherStudent, material.getId()));
        assertThrows(LearningException.class, () -> materialService.getForDownload(pendingGuardian, material.getId()));
        assertFalse(access.canViewStudent(otherStudent, student.getId()));
    }

    @Test
    @DisplayName("US-K06 kr. 6: korepetitorius redaguoja ir šalina savo medžiagą, svetimos – negali")
    void tutorEditsAndDeletesOwnMaterialOnly() throws Exception {
        User otherTutor = tutor("other.tutor@test.lt", "25.00");
        LearningMaterial material = materialService.upload(tutor, student.getId(), "Senas", null,
                file("a.pdf", "x"), true);
        Assignment assignment = assignmentService.create(tutor, student.getId(), "Užduotis", null,
                null, material.getId());

        assertThrows(LearningException.class, () -> materialService.update(otherTutor, material.getId(), "X", null));
        assertThrows(LearningException.class, () -> materialService.delete(otherTutor, material.getId()));

        assertEquals("Naujas", materialService.update(tutor, material.getId(), "Naujas", "Aprašas").getTitle());

        Path stored = Paths.get(uploadsDir, FileStorageService.MATERIALS, material.getStoredFileName());
        materialService.delete(tutor, material.getId());

        assertTrue(learningMaterialRepository.findById(material.getId()).isEmpty());
        assertFalse(Files.exists(stored));
        assertNull(assignmentRepository.findById(assignment.getId()).orElseThrow().getMaterial());
    }

    @Test
    void materialFilesFollowTransactionOutcome() {
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        Path rolledBackFile = tx.execute(status -> {
            var material = materialService.upload(tutor, student.getId(), "Rollback", null, file("a.pdf", "x"), true);
            Path path = Paths.get(uploadsDir, FileStorageService.MATERIALS, material.getStoredFileName());
            assertTrue(Files.exists(path));
            status.setRollbackOnly();
            return path;
        });
        assertFalse(Files.exists(rolledBackFile));
        var material = materialService.upload(tutor, student.getId(), "Keep", null, file("b.pdf", "x"), true);
        Path path = Paths.get(uploadsDir, FileStorageService.MATERIALS, material.getStoredFileName());
        tx.executeWithoutResult(status -> {
            materialService.delete(tutor, material.getId());
            assertTrue(Files.exists(path));
            status.setRollbackOnly();
        });
        assertTrue(Files.exists(path));
        assertTrue(learningMaterialRepository.findById(material.getId()).isPresent());
        materialService.delete(tutor, material.getId());
        assertFalse(Files.exists(path));
    }

    @Test
    @DisplayName("Užduoties negalima susieti su kitam mokiniui įkelta medžiaga ir terminas negali būti praeityje")
    void assignmentValidation() {
        User otherStudent = user("other@test.lt", UserRole.STUDENT);
        lessonDirect(tutor, otherStudent, lessonStart(12), LessonStatus.COMPLETED, "20.00");
        LearningMaterial forOther = materialService.upload(tutor, otherStudent.getId(), "Kitam", null,
                file("a.pdf", "x"), true);

        assertThrows(LearningException.class, () -> assignmentService.create(tutor, student.getId(),
                "Užduotis", null, null, forOther.getId()));
        assertThrows(LearningException.class, () -> assignmentService.create(tutor, student.getId(),
                "Užduotis", null, LocalDate.now().minusDays(1), null));
        assertThrows(LearningException.class, () -> assignmentService.create(tutor, student.getId(),
                " ", null, null, null));
    }
    @Test
    void administratorCanSearchAndRemoveMaterialWithAuditAndPreserveAssignment() {
        User admin = user("admin@test.lt", UserRole.ADMIN);
        LearningMaterial material = materialService.upload(tutor, student.getId(), "Vektorių konspektas", null,
                file("a.pdf", "x"), true, "Matematika");
        Assignment assignment = assignmentService.create(tutor, student.getId(), "Užduotis", null, null, material.getId());
        Path stored = Paths.get(uploadsDir, FileStorageService.MATERIALS, material.getStoredFileName());
        assertEquals(1, materialService.moderationList(admin, "matematika", 0).getTotalElements());
        assertEquals(material.getId(), materialService.moderationDetails(admin, material.getId()).getId());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> materialService.moderationList(student, "", 0));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> materialService.moderate(tutor, material.getId(), "Priežastis"));
        assertThrows(LearningException.class, () -> materialService.moderate(admin, material.getId(), " "));
        assertTrue(Files.exists(stored));
        materialService.moderate(admin, material.getId(), "Netinkama medžiaga");
        assertTrue(learningMaterialRepository.findById(material.getId()).isEmpty());
        assertNull(assignmentRepository.findById(assignment.getId()).orElseThrow().getMaterial());
        assertFalse(Files.exists(stored));
        assertTrue(adminActionRepository.findAll().stream().anyMatch(a ->
                a.getType() == lt.ispk.korepetavimosistema.model.AdminActionType.MATERIAL_REMOVED));
        assertThrows(LearningException.class, () -> materialService.getForDownload(student, material.getId()));
    }
}
