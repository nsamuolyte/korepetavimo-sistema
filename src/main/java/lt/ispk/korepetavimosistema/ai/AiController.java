package lt.ispk.korepetavimosistema.ai;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.web.server.ResponseStatusException;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import lt.ispk.korepetavimosistema.service.LearningAccessService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;

@Controller
public class AiController {
    private final CurrentUserService users;
    private final LearningAccessService access;
    private final AiLearningService learning;
    private final AiTutorService tutors;
    private final AiIndexEvents indexEvents;
    private final AiIndex index;
    private final AiUsage usage;
    private final AiRagTelemetry telemetry;

    public AiController(CurrentUserService users, LearningAccessService access, AiLearningService learning,
                        AiTutorService tutors, AiIndexEvents indexEvents, AiIndex index, AiUsage usage, AiRagTelemetry telemetry) {
        this.users = users;
        this.access = access;
        this.learning = learning;
        this.tutors = tutors;
        this.indexEvents = indexEvents;
        this.index = index;
        this.usage = usage;
        this.telemetry = telemetry;
    }

    @GetMapping("/ai/recommendations")
    public String recommendations(Authentication auth, Model model) {
        User viewer = users.get(auth);
        recommendationModel(viewer, model);
        return "ai-recommendations";
    }

    @PostMapping("/ai/recommendations")
    public String recommend(Authentication auth, @RequestParam(required = false) Long studentId,
                            @RequestParam String subject, @RequestParam String level,
                            @RequestParam BigDecimal budget, @RequestParam(defaultValue = "") String needs,
                            @RequestParam(defaultValue = "60") int minutes,
                            @RequestParam(required = false) DayOfWeek day,
                            @RequestParam(required = false) LocalTime after, Model model) {
        User viewer = users.get(auth);
        recommendationModel(viewer, model);
        Long selected = viewer.getRole() == UserRole.STUDENT ? viewer.getId() : studentId;
        model.addAttribute("studentId", selected);
        model.addAttribute("subject", subject);
        model.addAttribute("level", level);
        model.addAttribute("budget", budget);
        model.addAttribute("needs", needs);
        model.addAttribute("minutes", minutes);
        model.addAttribute("day", day);
        model.addAttribute("after", after);
        try {
            if (selected == null || !access.canViewStudentAi(viewer, selected)) { throw AiLearningService.forbidden(); }
            usage.take(viewer.getId());
            var recommendations = tutors.recommend(viewer, selected, subject, level, budget, needs, minutes, day, after);
            if (!access.canViewStudentAi(viewer, selected)) { throw AiLearningService.forbidden(); }
            model.addAttribute("recommendations", recommendations);
            model.addAttribute("aiRankedCount", recommendations.stream().filter(AiTutorService.Recommendation::aiRanked).count());
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() != 429) { throw e; }
            model.addAttribute("aiError", e.getReason());
        } catch (AiUnavailable | IllegalArgumentException e) {
            model.addAttribute("aiError", e.getMessage());
        }
        return "ai-recommendations";
    }

    private void recommendationModel(User viewer, Model model) {
        if (!viewer.isActive() || (viewer.getRole() != UserRole.STUDENT && viewer.getRole() != UserRole.GUARDIAN)) {
            throw AiLearningService.forbidden();
        }
        model.addAttribute("viewer", viewer);
        model.addAttribute("subjects", tutors.subjects());
        model.addAttribute("students", access.viewableStudents(viewer));
    }

    @PostMapping({"/learning/progress/ai", "/tutor/progress/ai"})
    public String insights(Authentication auth, @RequestParam Long studentId, Model model) {
        User viewer = users.get(auth);
        model.addAttribute("back", viewer.getRole() == UserRole.TUTOR ? "/tutor/progress"
                : "/learning/progress?studentId=" + studentId);
        if (!viewer.isActive() || viewer.getRole() == UserRole.ADMIN || !access.canViewStudentAi(viewer, studentId)) { throw AiLearningService.forbidden(); }
        try {
            usage.take(viewer.getId());
            var result = learning.insights(viewer, studentId);
            if (!access.canViewStudentAi(viewer, studentId)) { throw AiLearningService.forbidden(); }
            model.addAttribute("insights", result.text());
            model.addAttribute("aiGenerated", result.generated());
            model.addAttribute("metrics", result.metrics());
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() != 429) { throw e; }
            model.addAttribute("aiError", e.getReason());
        } catch (AiUnavailable e) {
            model.addAttribute("aiError", e.getMessage());
        }
        return "ai-insights";
    }

    @GetMapping("/learning/assistant")
    public String assistant(Authentication auth, HttpSession session, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        User student = users.get(auth);
        if (student.getRole() != UserRole.STUDENT || !student.isActive()) { throw AiLearningService.forbidden(); }
        indexEvents.requestRefresh(student.getId());
        model.addAttribute("conversationId", AiConversation.of(session, student.getId()).create());
        model.addAttribute("indexStatus", index.status(student.getId()));
        model.addAttribute("aiSubjects", index.subjects(student.getId()));
        return "ai-assistant";
    }

    @GetMapping("/learning/assistant/status")
    @ResponseBody
    public ResponseEntity<java.util.Map<String, String>> assistantStatus(Authentication auth) {
        User student = users.get(auth);
        if (student.getRole() != UserRole.STUDENT || !student.isActive()) { throw AiLearningService.forbidden(); }
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(java.util.Map.of("status", index.status(student.getId())));
        } catch (org.springframework.dao.DataAccessException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                    .body(java.util.Map.of("status", "DI duomenų paslauga šiuo metu nepasiekiama."));
        }
    }

    public record AssistantResponse(String text, List<AiLearningService.Citation> sources) { }

    @PostMapping("/learning/assistant/ask")
    @ResponseBody
    public ResponseEntity<AssistantResponse> ask(Authentication auth, HttpSession session, @RequestParam String question,
                                                    @RequestParam(required = false) String conversationId,
                                                    @RequestParam(defaultValue = "") String subject, HttpServletResponse response) {
        User student = users.get(auth);
        if (student.getRole() != UserRole.STUDENT || !student.isActive()) { throw AiLearningService.forbidden(); }
        AiConversation conversation = AiConversation.of(session, student.getId());
        boolean begun = false;
        var trace = telemetry.begin();
        response.setHeader("X-RAG-Request-Id", trace.id.toString());
        try {
            if (subject.length() > 255) { throw new IllegalArgumentException("Netinkamas dalykas."); }
            if (question.isBlank() || question.length() > 2000) {
                throw new IllegalArgumentException("Įveskite klausimą (iki 2000 simbolių).");
            }
            // Statinės užklausos (pvz. našumo testas) neturi pokalbio konteksto.
            long revision = conversationId == null ? 0 : index.revision(student.getId());
            String history = conversationId == null ? "" : conversation.begin(conversationId, revision);
            begun = conversationId != null;
            usage.take(student.getId());
            var answer = learning.ask(student, question, history, subject);
            User current = users.get(auth);
            if (!current.isActive() || current.getRole() != UserRole.STUDENT || !student.getId().equals(current.getId())) {
                if (begun) { conversation.invalidate(conversationId); }
                throw AiLearningService.forbidden();
            }
            if (begun && index.revision(student.getId()) != revision) {
                conversation.invalidate(conversationId);
                throw new AiUnavailable("Mokymosi medžiaga pasikeitė. Pakartokite klausimą.");
            }
            if (begun) {
                var names = AiKnownNames.of(student);
                conversation.remember(conversationId, AiPrivacy.redactNames(question, names),
                        AiPrivacy.redactNames(answer.text(), names));
            }
            trace.citations = answer.sources().size();
            trace.status = !answer.sources().isEmpty() ? "ANSWERED"
                    : AiLearningService.NOT_FOUND.equals(answer.text()) ? "NOT_FOUND"
                    : answer.text().startsWith(AiLearningService.GENERAL_PREFIX) ? "GENERAL" : "SAFETY";
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(new AssistantResponse(answer.text(), answer.sources()));
        } catch (IllegalArgumentException e) {
            trace.status = "INVALID";
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(new AssistantResponse(e.getMessage(), List.of()));
        } catch (ResponseStatusException e) {
            trace.status = "HTTP_" + e.getStatusCode().value();
            return ResponseEntity.status(e.getStatusCode()).cacheControl(CacheControl.noStore()).body(new AssistantResponse(e.getReason(), List.of()));
        } catch (AiUnavailable e) {
            trace.status = "UNAVAILABLE";
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                    .body(new AssistantResponse(e.getMessage(), List.of()));
        } catch (org.springframework.dao.DataAccessException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                    .body(new AssistantResponse("DI duomenų paslauga šiuo metu nepasiekiama.", List.of()));
        } finally {
            if (begun) { conversation.end(conversationId); }
            telemetry.finish(trace);
            telemetry.evalHeaders(trace, response);
        }
    }
}
