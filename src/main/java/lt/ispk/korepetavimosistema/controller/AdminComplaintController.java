package lt.ispk.korepetavimosistema.controller;

import lt.ispk.korepetavimosistema.model.Complaint;
import lt.ispk.korepetavimosistema.model.ComplaintStatus;
import lt.ispk.korepetavimosistema.service.ComplaintException;
import lt.ispk.korepetavimosistema.service.ComplaintService;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Skundų nagrinėjimas administratoriaus aplinkoje (US-A04, FR-38).
 */
@Controller
@RequestMapping("/admin/complaints")
public class AdminComplaintController {

    private final ComplaintService complaintService;
    private final CurrentUserService currentUserService;

    public AdminComplaintController(ComplaintService complaintService,
                                    CurrentUserService currentUserService) {
        this.complaintService = complaintService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) ComplaintStatus status, Model model) {
        model.addAttribute("complaints", complaintService.all(status));
        model.addAttribute("statuses", ComplaintStatus.values());
        model.addAttribute("selectedStatus", status);
        return "admin-complaints";
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        fillDetails(model, complaintService.get(id));
        return "admin-complaint-details";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @RequestParam(required = false) ComplaintStatus status,
                         @RequestParam(defaultValue = "") String response,
                         Authentication authentication,
                         Model model) {
        try {
            complaintService.update(id, currentUserService.get(authentication), status, response);
        } catch (ComplaintException e) {
            fillDetails(model, complaintService.get(id));
            model.addAttribute("error", e.getMessage());
            model.addAttribute("response", response);
            return "admin-complaint-details";
        }
        return "redirect:/admin/complaints/" + id + "?saved";
    }

    private void fillDetails(Model model, Complaint complaint) {
        model.addAttribute("complaint", complaint);
        model.addAttribute("statuses", new ComplaintStatus[] {ComplaintStatus.IN_REVIEW, ComplaintStatus.RESOLVED});
        model.addAttribute("maxText", ComplaintService.MAX_TEXT);
        if (!model.containsAttribute("response")) {
            model.addAttribute("response",
                    complaint.getAdminResponse() == null ? "" : complaint.getAdminResponse());
        }
    }
}
