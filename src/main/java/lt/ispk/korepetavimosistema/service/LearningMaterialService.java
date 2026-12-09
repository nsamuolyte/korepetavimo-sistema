package lt.ispk.korepetavimosistema.service;

import java.util.List;
import lt.ispk.korepetavimosistema.model.AdminActionType;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.AssignmentRepository;
import lt.ispk.korepetavimosistema.repository.LearningMaterialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Mokymosi medžiagos įkėlimas, redagavimas, šalinimas ir peržiūra
 * (US-K06, US-M06 kr. 1, US-T05 kr. 1, FR-33, FR-34, NFR-VI6, NFR-J4).
 */
@Service
public class LearningMaterialService {

    public static final int TITLE_MAX = 200;
    public static final int TEXT_MAX = 2000;
    /** Didžiausias administratoriaus nurodomos pašalinimo priežasties ilgis. */
    public static final int REASON_MAX = 300;

    private final LearningMaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final LearningAccessService access;
    private final FileStorageService storage;
    private final NotificationService notificationService;
    private final AdminActionService adminActionService;

    public LearningMaterialService(LearningMaterialRepository materialRepository,
                                   AssignmentRepository assignmentRepository,
                                   LearningAccessService access,
                                   FileStorageService storage,
                                   NotificationService notificationService,
                                   AdminActionService adminActionService) {
        this.materialRepository = materialRepository;
        this.assignmentRepository = assignmentRepository;
        this.access = access;
        this.storage = storage;
        this.notificationService = notificationService;
        this.adminActionService = adminActionService;
    }

    /**
     * Korepetitorius įkelia medžiagą savo mokiniui.
     *
     * @param legalConfirmed ar korepetitorius patvirtino, kad turi teisę naudoti medžiagą (NFR-J4)
     */
    @Transactional
    public LearningMaterial upload(User tutor, Long studentId, String title, String description,
                                   MultipartFile file, boolean legalConfirmed) {
        User student = access.requireTutorStudent(tutor, studentId);
        if (!legalConfirmed) {
            throw new LearningException(
                    "Patvirtinkite, kad turite teisę naudoti ir platinti įkeliamą medžiagą.");
        }
        String cleanTitle = TextRules.required(title, TITLE_MAX, "Įveskite medžiagos pavadinimą.");
        String cleanDescription = TextRules.optional(description, TEXT_MAX);

        StoredFile stored = storage.store(file, FileStorageService.MATERIALS);

        LearningMaterial material = new LearningMaterial();
        material.setTutor(tutor);
        material.setStudent(student);
        material.setTitle(cleanTitle);
        material.setDescription(cleanDescription);
        material.setOriginalFileName(stored.originalName());
        material.setStoredFileName(stored.storedName());
        material.setContentType(stored.contentType());
        material.setSizeBytes(stored.size());
        LearningMaterial saved = materialRepository.save(material);

        notificationService.notify(student, NotificationType.MATERIAL,
                LessonService.fullName(tutor) + " įkėlė naują mokymosi medžiagą: „" + cleanTitle + "“.",
                "/learning");
        return saved;
    }

    @Transactional
    public LearningMaterial update(User tutor, Long materialId, String title, String description) {
        LearningMaterial material = getOwned(tutor, materialId);
        material.setTitle(TextRules.required(title, TITLE_MAX, "Įveskite medžiagos pavadinimą."));
        material.setDescription(TextRules.optional(description, TEXT_MAX));
        return materialRepository.save(material);
    }

    /** Pašalina medžiagą ir jos failą; užduotys lieka, tik be susietos medžiagos. */
    @Transactional
    public void delete(User tutor, Long materialId) {
        removeMaterial(getOwned(tutor, materialId));
    }

    /**
     * Administratorius pašalina netinkamą mokymosi medžiagą (mokymosi medžiagos priežiūra, US-A05).
     * Priežastis privaloma: ji nusiunčiama korepetitoriui ir įrašoma į administravimo veiksmų žurnalą.
     */
    @Transactional
    public void removeByAdmin(User admin, Long materialId, String reason) {
        if (admin.getRole() != UserRole.ADMIN) {
            throw new LearningException("Šalinti kitų naudotojų medžiagą gali tik administratorius.");
        }
        String cleanReason = TextRules.required(reason, REASON_MAX, "Nurodykite pašalinimo priežastį.");
        LearningMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new LearningException("Medžiaga nerasta."));

        String what = "„" + material.getTitle() + "“ (korepetitorius " + LessonService.fullName(material.getTutor())
                + ", mokinys " + LessonService.fullName(material.getStudent()) + ")";
        removeMaterial(material);

        notificationService.notify(material.getTutor(), NotificationType.MATERIAL,
                "Administratorius pašalino jūsų įkeltą mokymosi medžiagą „" + material.getTitle()
                        + "“. Priežastis: " + cleanReason,
                "/tutor/materials");
        adminActionService.record(admin, AdminActionType.MATERIAL_REMOVED,
                "Pašalinta mokymosi medžiaga " + what + ". Priežastis: " + cleanReason);
    }

    /** Visa sistemos mokymosi medžiaga administratoriui. */
    public List<LearningMaterial> allForAdmin() {
        return materialRepository.findAllByOrderByUploadedAtDesc();
    }

    /** Pašalina medžiagą ir jos failą; užduotys lieka, tik be susietos medžiagos. */
    private void removeMaterial(LearningMaterial material) {
        List<Assignment> linked = assignmentRepository.findByMaterialId(material.getId());
        for (Assignment assignment : linked) {
            assignment.setMaterial(null);
        }
        assignmentRepository.saveAll(linked);
        materialRepository.delete(material);
        storage.delete(FileStorageService.MATERIALS, material.getStoredFileName());
    }

    /** Korepetitoriaus įkelta medžiaga; svetimos – klaida (US-K06 kr. 6). */
    public LearningMaterial getOwned(User tutor, Long materialId) {
        LearningMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new LearningException("Medžiaga nerasta."));
        if (!material.getTutor().getId().equals(tutor.getId())) {
            throw new LearningException("Galite keisti tik savo įkeltą medžiagą.");
        }
        return material;
    }

    /** Medžiaga atsisiuntimui, jei naudotojas turi teisę ją matyti. */
    public LearningMaterial getForDownload(User user, Long materialId) {
        LearningMaterial material = materialRepository.findById(materialId)
                .orElseThrow(() -> new LearningException("Medžiaga nerasta."));
        boolean owner = material.getTutor().getId().equals(user.getId());
        boolean viewer = user.getRole() != UserRole.TUTOR
                && access.canViewStudent(user, material.getStudent().getId());
        if (!owner && !viewer) {
            throw new LearningException("Neturite teisės atsisiųsti šios medžiagos.");
        }
        return material;
    }

    public List<LearningMaterial> forTutor(User tutor) {
        return materialRepository.findByTutorIdOrderByUploadedAtDesc(tutor.getId());
    }

    public List<LearningMaterial> forStudent(Long studentId) {
        return materialRepository.findByStudentIdOrderByUploadedAtDesc(studentId);
    }
}
