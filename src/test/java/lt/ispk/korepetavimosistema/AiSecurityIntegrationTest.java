package lt.ispk.korepetavimosistema;

import lt.ispk.korepetavimosistema.model.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AiSecurityIntegrationTest extends IntegrationTestBase {
    @Autowired private WebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void t12DisabledAiDoesNotBreakBasicFunctions() throws Exception {
        var student = user("ai-student@test.lt", UserRole.STUDENT);
        var auth = SecurityMockMvcRequestPostProcessors.user(student.getEmail()).roles("STUDENT");
        mvc.perform(get("/learning/assistant").with(auth)).andExpect(status().isOk());
        mvc.perform(post("/learning/assistant/ask").with(auth).with(csrf()).param("question", "Tema"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.text").value("DI paslauga šiuo metu nepasiekiama. Pabandykite vėliau."));
        mvc.perform(get("/lessons").with(auth)).andExpect(status().isOk());
        mvc.perform(get("/tutors").with(auth)).andExpect(status().isOk());
    }

    @Test
    void assistantRejectsGuardianAndStudentCannotViewOtherProgress() throws Exception {
        var guardian = user("ai-guardian@test.lt", UserRole.GUARDIAN);
        var a = user("a@test.lt", UserRole.STUDENT);
        var b = user("b@test.lt", UserRole.STUDENT);
        mvc.perform(get("/learning/assistant").with(SecurityMockMvcRequestPostProcessors.user(guardian.getEmail()).roles("GUARDIAN")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/learning/progress/ai").with(SecurityMockMvcRequestPostProcessors.user(a.getEmail()).roles("STUDENT")).with(csrf())
                        .param("studentId", b.getId().toString())).andExpect(status().isForbidden());
    }
}
