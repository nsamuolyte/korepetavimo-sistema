package lt.ispk.korepetavimosistema.controller;

import lt.ispk.korepetavimosistema.model.ComplaintCategory;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.ComplaintException;
import lt.ispk.korepetavimosistema.service.ComplaintService;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Skundų ir problemų pateikimas (US-A04): naudotojas pateikia skundą
 * ir mato savo skundų būseną bei administratoriaus atsakymą.
 */
@Controller
@RequestMapping("/complaints")
public class ComplaintController {

    private final ComplaintService complaintService;
    private final CurrentUserService currentUserService;

    public ComplaintController(ComplaintService complaintService,
                               CurrentUserService currentUserService) {
        this.complaintService = complaintService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String myComplaints(Authentication authentication, Model model) {
        User me = currentUserService.get(authentication);
        if (me.getRole() == UserRole.ADMIN) {
            return "redirect:/admin/complaints";
        }
        model.addAttribute("complaints", complaintService.forAuthor(me));
        return "complaints";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) Long userId,
                          @RequestParam(required = false) ComplaintCategory category,
                          Model model) {
        fillForm(model, userId, category, "", "");
        return "complaint-new";
    }

    @PostMapping("/new")
    public String submit(@RequestParam(required = false) Long userId,
                         @RequestParam(required = false) ComplaintCategory category,
                         @RequestParam(defaultValue = "") String subject,
                         @RequestParam(defaultValue = "") String description,
                         Authentication authentication,
                         Model model) {
        User me = currentUserService.get(authentication);
        try {
            complaintService.submit(me, category, userId, subject, description);
        } catch (ComplaintException e) {
            fillForm(model, userId, category, subject, description);
            model.addAttribute("error", e.getMessage());
            return "complaint-new";
        }
        return "redirect:/complaints?submitted";
    }

    private void fillForm(Model model, Long userId, ComplaintCategory category,
                          String subject, String description) {
        model.addAttribute("categories", ComplaintCategory.values());
        model.addAttribute("reportedUser", complaintService.findUser(userId));
        model.addAttribute("selectedCategory", category);
        model.addAttribute("subject", subject);
        model.addAttribute("description", description);
        model.addAttribute("maxSubject", ComplaintService.MAX_SUBJECT);
        model.addAttribute("maxText", ComplaintService.MAX_TEXT);
    }
}
