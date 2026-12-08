package lt.ispk.korepetavimosistema.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.service.AssignmentService;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LearningMaterialService;
import lt.ispk.korepetavimosistema.service.LessonService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Korepetitoriaus langas „Užduotys“: kūrimas, pateiktų darbų peržiūra ir vertinimas
 * (US-K06 kr. 3, US-K07 kr. 1–2).
 */
@Controller
@RequestMapping("/tutor/assignments")
public class TutorAssignmentController {

    private static final String REDIRECT_LIST = "redirect:/tutor/assignments";

    private final AssignmentService assignmentService;
    private final LearningMaterialService materialService;
    private final LessonService lessonService;
    private final CurrentUserService currentUserService;

    public TutorAssignmentController(AssignmentService assignmentService,
                                     LearningMaterialService materialService,
                                     LessonService lessonService,
                                     CurrentUserService currentUserService) {
        this.assignmentService = assignmentService;
        this.materialService = materialService;
        this.lessonService = lessonService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String list(Authentication authentication, Model model) {
        User tutor = currentUserService.get(authentication);
        model.addAttribute("rows", assignmentService.rowsForTutor(tutor));
        model.addAttribute("students", lessonService.tutorStudents(tutor));
        model.addAttribute("materials", materialService.forTutor(tutor));
        model.addAttribute("minDate", LocalDate.now());
        return "tutor-assignments";
    }

    @PostMapping
    public String create(Authentication authentication,
                         @RequestParam(required = false) Long studentId,
                         @RequestParam(required = false) String title,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) String dueDate,
                         @RequestParam(required = false) Long materialId,
                         RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            LocalDate due = dueDate == null || dueDate.isBlank() ? null : LocalDate.parse(dueDate);
            Assignment assignment = assignmentService.create(
                    tutor, studentId, title, description, due, materialId);
            redirect.addFlashAttribute("success", "Užduotis „" + assignment.getTitle()
                    + "“ paskirta mokiniui " + LessonService.fullName(assignment.getStudent()) + ".");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        } catch (DateTimeParseException e) {
            redirect.addFlashAttribute("error", "Neteisinga atlikimo termino data.");
        }
        return REDIRECT_LIST;
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Authentication authentication,
                         Model model, RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            model.addAttribute("assignment", assignmentService.getForViewer(tutor, id));
            model.addAttribute("submission", assignmentService.submissionFor(id).orElse(null));
            return "tutor-assignment";
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return REDIRECT_LIST;
        }
    }

    @PostMapping("/{id}/grade")
    public String grade(@PathVariable Long id, Authentication authentication,
                        @RequestParam(required = false) Integer grade,
                        @RequestParam(required = false) String feedback,
                        RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            assignmentService.grade(tutor, id, grade, feedback);
            redirect.addFlashAttribute("success", "Įvertinimas išsaugotas – mokinys ir globėjai informuoti.");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/tutor/assignments/" + id;
    }
}
