package lt.ispk.korepetavimosistema.controller;

import java.nio.charset.StandardCharsets;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.Submission;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.service.AssignmentService;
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
import org.springframework.util.InvalidMimeTypeException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Mokymosi medžiagos ir pateiktų darbų failų atsisiuntimas.
 * Kiekvieną kartą tikrinama, ar naudotojas turi teisę matyti failą (NFR-A4).
 */
@Controller
@RequestMapping("/files")
public class FileDownloadController {

    private final LearningMaterialService materialService;
    private final AssignmentService assignmentService;
    private final FileStorageService storage;
    private final CurrentUserService currentUserService;

    public FileDownloadController(LearningMaterialService materialService,
                                  AssignmentService assignmentService,
                                  FileStorageService storage,
                                  CurrentUserService currentUserService) {
        this.materialService = materialService;
        this.assignmentService = assignmentService;
        this.storage = storage;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/materials/{id}")
    public ResponseEntity<Resource> material(@PathVariable Long id, Authentication authentication) {
        User user = currentUserService.get(authentication);
        try {
            LearningMaterial material = materialService.getForDownload(user, id);
            return download(storage.load(FileStorageService.MATERIALS, material.getStoredFileName()),
                    material.getOriginalFileName(), material.getContentType());
        } catch (LearningException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        }
    }

    @GetMapping("/submissions/{id}")
    public ResponseEntity<Resource> submission(@PathVariable Long id, Authentication authentication) {
        User user = currentUserService.get(authentication);
        try {
            Submission submission = assignmentService.getSubmissionForDownload(user, id);
            return download(storage.load(FileStorageService.SUBMISSIONS, submission.getStoredFileName()),
                    submission.getOriginalFileName(), submission.getContentType());
        } catch (LearningException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        }
    }

    private static ResponseEntity<Resource> download(Resource resource, String fileName, String contentType) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(fileName, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(mediaType(contentType))
                .body(resource);
    }

    private static MediaType mediaType(String contentType) {
        try {
            return contentType == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
        } catch (InvalidMimeTypeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
