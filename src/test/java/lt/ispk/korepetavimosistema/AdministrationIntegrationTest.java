package lt.ispk.korepetavimosistema;

import lt.ispk.korepetavimosistema.model.AdminAction;
import lt.ispk.korepetavimosistema.model.AdminActionType;
import lt.ispk.korepetavimosistema.model.Complaint;
import lt.ispk.korepetavimosistema.model.ComplaintCategory;
import lt.ispk.korepetavimosistema.model.ComplaintStatus;
import lt.ispk.korepetavimosistema.model.ErrorLog;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.ComplaintException;
import lt.ispk.korepetavimosistema.service.ComplaintService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 3 sprintas, administravimas: skundai (US-A04), administravimo veiksmų žurnalas (US-A05)
 * ir klaidų registravimas (US-A06, NFR-AP2).
 */
class AdministrationIntegrationTest extends IntegrationTestBase {

    @Autowired
    private ComplaintService complaintService;

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private static RequestPostProcessor loggedInAs(String email, String role) {
        return SecurityMockMvcRequestPostProcessors.user(email).roles(role);
    }

    @Test
    @DisplayName("US-A04: naudotojo skundas išsaugomas, administratorius gauna pranešimą")
    void submittedComplaintNotifiesAdmin() {
        User admin = user("admin@test.lt", UserRole.ADMIN);
        User student = user("student@test.lt", UserRole.STUDENT);
        User tutor = tutor("tutor@test.lt", "20.00");

        Complaint c = complaintService.submit(student, ComplaintCategory.TUTOR, tutor.getId(),
                "Korepetitorius neatvyko", "Pamoka neįvyko, korepetitorius neprisijungė.");

        assertEquals(ComplaintStatus.NEW, c.getStatus());
        assertEquals(tutor.getId(), c.getReportedUser().getId());
        assertEquals(1, complaintService.forAuthor(student).size());
        assertEquals(1, notificationRepository.findByRecipientIdOrderByCreatedAtDesc(admin.getId()).size());
    }

    @Test
    @DisplayName("US-A04: tuščia tema arba skundas dėl savęs atmetami")
    void invalidComplaintIsRejected() {
        User student = user("student@test.lt", UserRole.STUDENT);

        assertThrows(ComplaintException.class, () -> complaintService.submit(
                student, ComplaintCategory.OTHER, null, "  ", "Aprašymas"));
        assertThrows(ComplaintException.class, () -> complaintService.submit(
                student, ComplaintCategory.USER, student.getId(), "Tema", "Aprašymas"));
        assertThrows(ComplaintException.class, () -> complaintService.submit(
                student, null, null, "Tema", "Aprašymas"));
        assertEquals(0, complaintRepository.count());
    }

    @Test
    @DisplayName("US-A04 kr. 3–5, US-A05 kr. 5: išsprendus skundą įrašomas sprendimas, veiksmas ir pranešimas")
    void adminResolvesComplaint() {
        User admin = user("admin@test.lt", UserRole.ADMIN);
        User student = user("student@test.lt", UserRole.STUDENT);
        Complaint c = complaintService.submit(student, ComplaintCategory.PAYMENT, null,
                "Mokėjimas", "Nuskaityti pinigai, paketas neaktyvus.");

        complaintService.update(c.getId(), admin, ComplaintStatus.IN_REVIEW, "");
        complaintService.update(c.getId(), admin, ComplaintStatus.RESOLVED, "Lėšos grąžintos.");

        Complaint saved = complaintRepository.findById(c.getId()).orElseThrow();
        assertEquals(ComplaintStatus.RESOLVED, saved.getStatus());
        assertEquals("Lėšos grąžintos.", saved.getAdminResponse());
        assertEquals(admin.getId(), saved.getHandledBy().getId());
        assertNotNull(saved.getUpdatedAt());

        long complaintNotifications = notificationRepository
                .findByRecipientIdOrderByCreatedAtDesc(student.getId()).stream()
                .filter(n -> n.getType() == NotificationType.COMPLAINT)
                .count();
        assertEquals(2, complaintNotifications);

        List<AdminAction> actions = adminActionRepository.findTop50ByOrderByCreatedAtDesc();
        assertEquals(2, actions.size());
        assertTrue(actions.stream().allMatch(a -> a.getType() == AdminActionType.COMPLAINT_UPDATED));
    }

    @Test
    @DisplayName("US-A04: skundo išspręsti be sprendimo aprašymo negalima")
    void resolvingRequiresResponse() {
        User admin = user("admin@test.lt", UserRole.ADMIN);
        User student = user("student@test.lt", UserRole.STUDENT);
        Complaint c = complaintService.submit(student, ComplaintCategory.OTHER, null, "Tema", "Aprašymas");

        assertThrows(ComplaintException.class,
                () -> complaintService.update(c.getId(), admin, ComplaintStatus.RESOLVED, " "));
        assertThrows(ComplaintException.class,
                () -> complaintService.update(c.getId(), admin, ComplaintStatus.NEW, "Atsakymas"));
        assertEquals(ComplaintStatus.NEW, complaintRepository.findById(c.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("FR-38: skundų nagrinėjimas ir stebėsena prieinami tik administratoriui")
    void adminPagesAreRestricted() throws Exception {
        user("student@test.lt", UserRole.STUDENT);
        user("admin@test.lt", UserRole.ADMIN);

        mvc.perform(get("/admin/complaints").with(loggedInAs("student@test.lt", "STUDENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/monitoring").with(loggedInAs("student@test.lt", "STUDENT")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/admin/complaints").with(loggedInAs("admin@test.lt", "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/admin/monitoring").with(loggedInAs("admin@test.lt", "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/complaints").with(loggedInAs("student@test.lt", "STUDENT")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("NFR-AP2: sistemos klaida įrašoma su laiku, tipu ir komponentu")
    void serverErrorIsLogged() {
        user("admin@test.lt", UserRole.ADMIN);

        assertThrows(Exception.class, () -> mvc.perform(post("/admin/monitoring/test-error")
                .with(csrf())
                .with(loggedInAs("admin@test.lt", "ADMIN"))));

        List<ErrorLog> logs = errorLogRepository.findTop100ByOrderByOccurredAtDesc();
        assertEquals(1, logs.size());
        ErrorLog log = logs.get(0);
        assertEquals("IllegalStateException", log.getType());
        assertEquals("AdminMonitoringController", log.getComponent());
        assertEquals("/admin/monitoring/test-error", log.getRequestPath());
        assertEquals("admin@test.lt", log.getUsername());
        assertNotNull(log.getOccurredAt());
    }

    @Test
    @DisplayName("NFR-AP2: naudotojo klaidos (pvz. 404) į klaidų žurnalą neįrašomos")
    void clientErrorIsNotLogged() throws Exception {
        user("admin@test.lt", UserRole.ADMIN);

        mvc.perform(get("/admin/complaints/999999").with(loggedInAs("admin@test.lt", "ADMIN")))
                .andExpect(status().isNotFound());

        assertEquals(0, errorLogRepository.count());
    }
    @Autowired private lt.ispk.korepetavimosistema.service.LearningMaterialService materials;
    @Autowired private lt.ispk.korepetavimosistema.service.ErrorLogService errors;

    @Test
    void moderationRoutesRequireAdminAndCsrf() throws Exception {
        User admin = user("moderator@test.lt", UserRole.ADMIN);
        User student = user("student@test.lt", UserRole.STUDENT);
        User tutor = tutor("tutor@test.lt", "20.00");
        lessonDirect(tutor, student, lessonStart(10), lt.ispk.korepetavimosistema.model.LessonStatus.COMPLETED, "20.00");
        var file = new org.springframework.mock.web.MockMultipartFile("file", "tema.txt", "text/plain",
                "Vektoriai".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var material = materials.upload(tutor, student.getId(), "Vektoriai", null, file, true, "Matematika");
        String path = "/admin/materials/" + material.getId();
        var adminAuth = loggedInAs(admin.getEmail(), "ADMIN");
        var studentAuth = loggedInAs(student.getEmail(), "STUDENT");
        mvc.perform(get("/admin/materials").with(studentAuth)).andExpect(status().isForbidden());
        mvc.perform(get(path + "/download").with(studentAuth)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/materials").with(adminAuth)).andExpect(status().isOk());
        mvc.perform(get(path).with(adminAuth)).andExpect(status().isOk());
        mvc.perform(get(path + "/download").with(adminAuth)).andExpect(status().isOk());
        mvc.perform(post(path + "/remove").with(adminAuth).param("reason", "Netinkama"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "/remove").with(studentAuth).with(csrf()).param("reason", "Netinkama"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "/remove").with(adminAuth).with(csrf()).param("reason", "Netinkama"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get(path + "/download").with(adminAuth)).andExpect(status().isNotFound());
    }

    @Test
    void operationalAiErrorContainsOnlyTechnicalMetadata() {
        errors.recordAiFailure("AiIndexEvents", "TimeoutException");
        ErrorLog error = errorLogRepository.findAll().getFirst();
        assertEquals("AiIndexEvents", error.getComponent());
        assertEquals("TimeoutException", error.getType());
        assertNotNull(error.getOccurredAt());
        org.junit.jupiter.api.Assertions.assertNull(error.getUsername());
        org.junit.jupiter.api.Assertions.assertNull(error.getStackTrace());
    }
}
