package lt.ispk.korepetavimosistema.controller;

import java.nio.charset.StandardCharsets;
import lt.ispk.korepetavimosistema.service.CurrentUserService;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import lt.ispk.korepetavimosistema.service.LearningException;
import lt.ispk.korepetavimosistema.service.LearningMaterialService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** US-A05, FR-38: atskira tik administratoriui pasiekiama moderavimo sąsaja. */
@Controller
@RequestMapping("/admin/materials")
public class AdminMaterialController {
    private final LearningMaterialService materials;
    private final CurrentUserService users;
    private final FileStorageService storage;

    public AdminMaterialController(LearningMaterialService materials, CurrentUserService users,
                                   FileStorageService storage) {
        this.materials = materials;
        this.users = users;
        this.storage = storage;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
                       Authentication auth, Model model) {
        String query = q.length() > 150 ? q.substring(0, 150) : q;
        model.addAttribute("materials", materials.moderationList(users.get(auth), query, page));
        model.addAttribute("q", query);
        model.addAttribute("reasonMax", LearningMaterialService.REASON_MAX);
        return "admin-materials";
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Authentication auth, Model model) {
        try {
            model.addAttribute("material", materials.moderationDetails(users.get(auth), id));
            model.addAttribute("reasonMax", LearningMaterialService.REASON_MAX);
            return "admin-material-details";
        } catch (LearningException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Medžiaga nerasta.");
        }
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id, Authentication auth) {
        try {
            var material = materials.moderationDetails(users.get(auth), id);
            Resource file = storage.load(FileStorageService.MATERIALS, material.getStoredFileName());
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(material.getOriginalFileName(), StandardCharsets.UTF_8).build().toString())
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .header("X-Content-Type-Options", "nosniff").body(file);
        } catch (LearningException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Medžiaga nerasta.");
        }
    }

    @PostMapping("/{id}/remove")
    public String remove(@PathVariable Long id, @RequestParam(defaultValue = "") String reason, Authentication auth,
                         RedirectAttributes flash) {
        try {
            materials.removeByAdmin(users.get(auth), id, reason);
            flash.addFlashAttribute("success", "Medžiaga pašalinta, korepetitorius informuotas, veiksmas įrašytas į žurnalą.");
            return "redirect:/admin/materials";
        } catch (LearningException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/materials";
        }
    }
}
