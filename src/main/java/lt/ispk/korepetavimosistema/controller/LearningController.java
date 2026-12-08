package lt.ispk.korepetavimosistema.controller;

import java.util.List;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.Submission;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.AssignmentService;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import lt.ispk.korepetavimosistema.service.LearningAccessService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LearningMaterialService;
import lt.ispk.korepetavimosistema.service.ProgressService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Mokinio ir globėjo langai „Mokymosi medžiaga“, „Užduotys“ ir „Pažanga“
 * (US-M06, US-M07, US-T05, US-T06; VIR-FK3).
 * Globėjas mato tik patvirtintų vaikų duomenis ir darbų nepateikia.
 */
@Controller
@RequestMapping("/learning")
public class LearningController {

    private final LearningMaterialService materialService;
    private final AssignmentService assignmentService;
    private final ProgressService progressService;
    private final LearningAccessService access;
    private final CurrentUserService currentUserService;

    public LearningController(LearningMaterialService materialService,
                              AssignmentService assignmentService,
                              ProgressService progressService,
                              LearningAccessService access,
                              CurrentUserService currentUserService) {
        this.materialService = materialService;
        this.assignmentService = assignmentService;
        this.progressService = progressService;
        this.access = access;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String overview(Authentication authentication,
                           @RequestParam(required = false) Long studentId,
                           Model model, RedirectAttributes redirect) {
        User viewer = currentUserService.get(authentication);
        User student;
        try {
            student = access.resolveViewedStudent(viewer, studentId);
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/learning";
        }
        addViewerAttributes(model, viewer, student);
        if (student != null) {
            model.addAttribute("materials", materialService.forStudent(student.getId()));
            model.addAttribute("rows", assignmentService.rowsForStudent(student.getId()));
        } else {
            model.addAttribute("materials", List.of());
            model.addAttribute("rows", List.of());
        }
        return "learning";
    }

    @GetMapping("/assignments/{id}")
    public String assignment(@PathVariable Long id, Authentication authentication,
                             Model model, RedirectAttributes redirect) {
        User viewer = currentUserService.get(authentication);
        try {
            Assignment assignment = assignmentService.getForViewer(viewer, id);
            Submission submission = assignmentService.submissionFor(id).orElse(null);
            model.addAttribute("me", viewer);
            model.addAttribute("assignment", assignment);
            model.addAttribute("submission", submission);
            model.addAttribute("canSubmit", viewer.getRole() == UserRole.STUDENT
                    && (submission == null || !submission.isGraded()));
            return "learning-assignment";
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/learning";
        }
    }

    @PostMapping("/assignments/{id}/submit")
    public String submit(@PathVariable Long id, Authentication authentication,
                         @RequestParam(required = false) String comment,
                         @RequestParam(value = "file", required = false) MultipartFile file,
                         RedirectAttributes redirect) {
        User student = currentUserService.get(authentication);
        try {
            assignmentService.submit(student, id, comment, file);
            redirect.addFlashAttribute("success", "Darbas pateiktas – korepetitorius informuotas.");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/learning/assignments/" + id;
    }

    @GetMapping("/progress")
    public String progress(Authentication authentication,
                           @RequestParam(required = false) Long studentId,
                           Model model, RedirectAttributes redirect) {
        User viewer = currentUserService.get(authentication);
        User student;
        try {
            student = access.resolveViewedStudent(viewer, studentId);
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/learning/progress";
        }
        addViewerAttributes(model, viewer, student);
        List<Submission> graded = student == null ? List.of() : progressService.gradedSubmissions(student.getId());
        model.addAttribute("graded", graded);
        model.addAttribute("averageGrade", progressService.averageGrade(graded));
        model.addAttribute("notes", student == null ? List.of() : progressService.notesForStudent(student.getId()));
        return "progress";
    }

    private void addViewerAttributes(Model model, User viewer, User student) {
        model.addAttribute("me", viewer);
        model.addAttribute("students", access.viewableStudents(viewer));
        model.addAttribute("student", student);
    }
}
