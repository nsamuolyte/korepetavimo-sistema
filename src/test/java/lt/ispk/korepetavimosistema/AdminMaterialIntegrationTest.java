package lt.ispk.korepetavimosistema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import lt.ispk.korepetavimosistema.model.AdminAction;
import lt.ispk.korepetavimosistema.model.AdminActionType;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.LessonStatus;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.AssignmentService;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LearningMaterialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * 3 sprintas: mokymosi medžiagos priežiūra – administratorius pašalina netinkamą medžiagą (US-A05, FR-38).
 */
class AdminMaterialIntegrationTest extends IntegrationTestBase {

    @Autowired private LearningMaterialService materialService;
    @Autowired private AssignmentService assignmentService;
    @Autowired private WebApplicationContext context;

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    private MockMvc mvc;
    private User admin;
    private User tutor;
    private User student;
    private LearningMaterial material;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = user("admin@test.lt", UserRole.ADMIN);
        tutor = tutor("tutor@test.lt", "20.00");
        student = user("student@test.lt", UserRole.STUDENT);
        lessonDirect(tutor, student, lessonStart(10), LessonStatus.COMPLETED, "20.00");
        material = materialService.upload(tutor, student.getId(), "Netinkama medžiaga", "Aprašymas",
                new MockMultipartFile("file", "medziaga.pdf", "application/pdf",
                        "turinys".getBytes(StandardCharsets.UTF_8)), true);
    }

    private static RequestPostProcessor loggedInAs(String email, String role) {
        return SecurityMockMvcRequestPostProcessors.user(email).roles(role);
    }

    @Test
    @DisplayName("Administratorius pašalina medžiagą: failas ištrinamas, užduotis atsiejama, "
            + "korepetitorius informuojamas, veiksmas įrašomas į žurnalą")
    void adminRemovesMaterial() {
        Assignment assignment = assignmentService.create(tutor, student.getId(), "Užduotis", null, null,
                material.getId());
        Path file = Paths.get(uploadsDir, FileStorageService.MATERIALS, material.getStoredFileName());
        assertTrue(Files.exists(file));
        assertEquals(1, materialService.allForAdmin().size());

        materialService.removeByAdmin(admin, material.getId(), "Pažeidžiamos autorių teisės");

        assertTrue(learningMaterialRepository.findById(material.getId()).isEmpty());
        assertFalse(Files.exists(file));
        assertNull(assignmentRepository.findById(assignment.getId()).orElseThrow().getMaterial());
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(tutor.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.MATERIAL
                        && n.getText().contains("Pažeidžiamos autorių teisės")));

        List<AdminAction> actions = adminActionRepository.findTop50ByOrderByCreatedAtDesc();
        assertEquals(1, actions.size());
        assertEquals(AdminActionType.MATERIAL_REMOVED, actions.get(0).getType());
        assertEquals(admin.getId(), actions.get(0).getAdmin().getId());
        assertTrue(actions.get(0).getDescription().contains("Netinkama medžiaga"));
    }

    @Test
    @DisplayName("Be priežasties pašalinti negalima; korepetitorius ir mokinys administratoriaus šalinimo naudoti negali")
    void removalRules() {
        assertThrows(LearningException.class, () -> materialService.removeByAdmin(admin, material.getId(), " "));
        assertThrows(LearningException.class, () -> materialService.removeByAdmin(tutor, material.getId(), "Priežastis"));
        assertThrows(LearningException.class, () -> materialService.removeByAdmin(student, material.getId(), "Priežastis"));

        assertTrue(learningMaterialRepository.findById(material.getId()).isPresent());
        assertTrue(adminActionRepository.findAll().isEmpty());
    }

    @Test
    @DisplayName("Medžiagos priežiūros puslapis ir šalinimas prieinami tik administratoriui")
    void adminMaterialPagesAreRestricted() throws Exception {
        mvc.perform(get("/admin/materials").with(loggedInAs("tutor@test.lt", "TUTOR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/materials/" + material.getId() + "/remove").param("reason", "Bandymas")
                        .with(csrf()).with(loggedInAs("tutor@test.lt", "TUTOR")))
                .andExpect(status().isForbidden());
        assertTrue(learningMaterialRepository.findById(material.getId()).isPresent());

        mvc.perform(get("/admin/materials").with(loggedInAs("admin@test.lt", "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/admin/materials").param("q", "netinkama").with(loggedInAs("admin@test.lt", "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(post("/admin/materials/" + material.getId() + "/remove").param("reason", "Netinkamas turinys")
                        .with(csrf()).with(loggedInAs("admin@test.lt", "ADMIN")))
                .andExpect(status().is3xxRedirection());
        assertTrue(learningMaterialRepository.findById(material.getId()).isEmpty());
    }
}
