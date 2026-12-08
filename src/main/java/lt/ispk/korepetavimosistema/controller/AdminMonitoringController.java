package lt.ispk.korepetavimosistema.controller;

import lt.ispk.korepetavimosistema.repository.UserRepository;
import lt.ispk.korepetavimosistema.service.AdminActionService;
import lt.ispk.korepetavimosistema.service.ComplaintService;
import lt.ispk.korepetavimosistema.service.ErrorLogService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Sistemos veiklos priežiūros aplinka (US-A06, NFR-AP2):
 * suvestinė, užregistruotos klaidos ir administravimo veiksmų žurnalas.
 */
@Controller
@RequestMapping("/admin/monitoring")
public class AdminMonitoringController {

    private final ErrorLogService errorLogService;
    private final AdminActionService adminActionService;
    private final ComplaintService complaintService;
    private final UserRepository userRepository;

    public AdminMonitoringController(ErrorLogService errorLogService,
                                     AdminActionService adminActionService,
                                     ComplaintService complaintService,
                                     UserRepository userRepository) {
        this.errorLogService = errorLogService;
        this.adminActionService = adminActionService;
        this.complaintService = complaintService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public String overview(@RequestParam(required = false) String type, Model model) {
        model.addAttribute("userCount", userRepository.count());
        model.addAttribute("blockedCount", userRepository.countByActiveFalse());
        model.addAttribute("openComplaints", complaintService.openCount());
        model.addAttribute("errorsLast24h", errorLogService.countLast24Hours());

        model.addAttribute("errors", errorLogService.list(type));
        model.addAttribute("types", errorLogService.types());
        model.addAttribute("selectedType", type);
        model.addAttribute("actions", adminActionService.recent());
        return "admin-monitoring";
    }

    @GetMapping("/errors/{id}")
    public String errorDetails(@PathVariable Long id, Model model) {
        model.addAttribute("entry", errorLogService.get(id));
        return "admin-error-details";
    }

    /**
     * Bandomoji klaida – leidžia administratoriui patikrinti,
     * ar klaidų registravimas veikia (naudojama demonstracijai ir testams).
     */
    @PostMapping("/test-error")
    public String testError() {
        throw new IllegalStateException("Bandomoji klaida, sukurta administratoriaus veiklos priežiūros aplinkoje");
    }
}
