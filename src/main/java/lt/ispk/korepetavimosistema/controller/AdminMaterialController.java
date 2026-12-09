package lt.ispk.korepetavimosistema.controller;

import java.util.List;
import java.util.Locale;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LearningMaterialService;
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
 * Mokymosi medžiagos priežiūra administratoriaus aplinkoje: visos medžiagos peržiūra
 * ir netinkamos medžiagos pašalinimas (US-A05, FR-38). Prieiga – tik ADMIN (/admin/**).
 */
@Controller
@RequestMapping("/admin/materials")
public class AdminMaterialController {

    private final LearningMaterialService materialService;
    private final CurrentUserService currentUserService;

    public AdminMaterialController(LearningMaterialService materialService,
                                   CurrentUserService currentUserService) {
        this.materialService = materialService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String q, Model model) {
        List<LearningMaterial> materials = materialService.allForAdmin();
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase(Locale.ROOT);
            materials = materials.stream().filter(m -> matches(m, needle)).toList();
        }
        model.addAttribute("materials", materials);
        model.addAttribute("q", q);
        model.addAttribute("reasonMax", LearningMaterialService.REASON_MAX);
        return "admin-materials";
    }

    @PostMapping("/{id}/remove")
    public String remove(Authentication authentication,
                         @PathVariable Long id,
                         @RequestParam(defaultValue = "") String reason,
                         RedirectAttributes redirect) {
        try {
            materialService.removeByAdmin(currentUserService.get(authentication), id, reason);
            redirect.addFlashAttribute("success",
                    "Medžiaga pašalinta, korepetitorius informuotas, veiksmas įrašytas į žurnalą.");
        } catch (LearningException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/materials";
    }

    private static boolean matches(LearningMaterial m, String needle) {
        String text = String.join(" ", m.getTitle(), m.getOriginalFileName(),
                m.getTutor().getFirstName(), m.getTutor().getLastName(), m.getTutor().getEmail(),
                m.getStudent().getFirstName(), m.getStudent().getLastName(), m.getStudent().getEmail());
        return text.toLowerCase(Locale.ROOT).contains(needle);
    }
}
