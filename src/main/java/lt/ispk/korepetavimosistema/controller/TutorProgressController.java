package lt.ispk.korepetavimosistema.controller;

import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LessonService;
import lt.ispk.korepetavimosistema.service.ProgressService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Korepetitoriaus langas „Pažanga“: pažangos įrašai po pamokų (US-K07 kr. 3–4).
 */
@Controller
@RequestMapping("/tutor/progress")
public class TutorProgressController {

    private final ProgressService progressService;
    private final LessonService lessonService;
    private final CurrentUserService currentUserService;

    public TutorProgressController(ProgressService progressService,
                                   LessonService lessonService,
                                   CurrentUserService currentUserService) {
        this.progressService = progressService;
        this.lessonService = lessonService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String list(Authentication authentication, Model model) {
        User tutor = currentUserService.get(authentication);
        model.addAttribute("notes", progressService.notesOfTutor(tutor));
        model.addAttribute("students", lessonService.tutorStudents(tutor));
        model.addAttribute("lessons", progressService.completedLessons(tutor));
        return "tutor-progress";
    }

    @PostMapping
    public String add(Authentication authentication,
                      @RequestParam(required = false) Long studentId,
                      @RequestParam(required = false) Long lessonId,
                      @RequestParam(required = false) String topic,
                      @RequestParam(required = false) String note,
                      @RequestParam(required = false) Integer score,
                      RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            progressService.addNote(tutor, studentId, lessonId, topic, note, score);
            redirect.addFlashAttribute("success", "Pažangos įrašas išsaugotas – mokinys ir globėjai jį mato.");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/tutor/progress";
    }
}
