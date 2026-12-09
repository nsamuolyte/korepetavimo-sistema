package lt.ispk.korepetavimosistema.controller;

import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.User;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Korepetitoriaus langas „Mokymosi medžiaga“ (US-K06, VIR-FK3).
 */
@Controller
@RequestMapping("/tutor/materials")
public class TutorMaterialController {

    private static final String REDIRECT_LIST = "redirect:/tutor/materials";

    private final LearningMaterialService materialService;
    private final LessonService lessonService;
    private final CurrentUserService currentUserService;

    public TutorMaterialController(LearningMaterialService materialService,
                                   LessonService lessonService,
                                   CurrentUserService currentUserService) {
        this.materialService = materialService;
        this.lessonService = lessonService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String list(Authentication authentication, Model model) {
        User tutor = currentUserService.get(authentication);
        model.addAttribute("materials", materialService.forTutor(tutor));
        model.addAttribute("students", lessonService.tutorStudents(tutor));
        return "tutor-materials";
    }

    @PostMapping
    public String upload(Authentication authentication,
                         @RequestParam(required = false) Long studentId,
                         @RequestParam(required = false) String title,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) String subject,
                         @RequestParam(value = "file", required = false) MultipartFile file,
                         @RequestParam(defaultValue = "false") boolean legalConfirmed,
                         RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            LearningMaterial material = materialService.upload(
                    tutor, studentId, title, description, file, legalConfirmed, subject);
            redirect.addFlashAttribute("success", "Medžiaga „" + material.getTitle()
                    + "“ įkelta – mokinys ją jau mato.");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return REDIRECT_LIST;
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Authentication authentication,
                           Model model, RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            model.addAttribute("material", materialService.getOwned(tutor, id));
            return "tutor-material-edit";
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return REDIRECT_LIST;
        }
    }

    @PostMapping("/{id}/edit")
    public String update(@PathVariable Long id, Authentication authentication,
                         @RequestParam(required = false) String title,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) String subject,
                         RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            materialService.update(tutor, id, title, description, subject);
            redirect.addFlashAttribute("success", "Medžiagos informacija atnaujinta.");
            return REDIRECT_LIST;
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/tutor/materials/" + id + "/edit";
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, Authentication authentication,
                         RedirectAttributes redirect) {
        User tutor = currentUserService.get(authentication);
        try {
            materialService.delete(tutor, id);
            redirect.addFlashAttribute("success", "Medžiaga pašalinta.");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return REDIRECT_LIST;
    }
}
