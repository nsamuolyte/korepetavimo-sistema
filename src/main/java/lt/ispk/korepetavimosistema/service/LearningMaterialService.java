package lt.ispk.korepetavimosistema.service;

import java.util.List;
import java.util.Locale;
import lt.ispk.korepetavimosistema.model.AdminActionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.AssignmentRepository;
import lt.ispk.korepetavimosistema.repository.LearningMaterialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
    private final AdminActionService actions;

    public LearningMaterialService(LearningMaterialRepository materialRepository,
                                   AssignmentRepository assignmentRepository,
                                   LearningAccessService access,
                                   FileStorageService storage,
                                   NotificationService notificationService, AdminActionService actions) {
        this.materialRepository = materialRepository;
        this.assignmentRepository = assignmentRepository;
        this.access = access;
        this.storage = storage;
        this.notificationService = notificationService;
        this.actions = actions;
    }

    /**
     * Korepetitorius įkelia medžiagą savo mokiniui.
     *
     * @param legalConfirmed ar korepetitorius patvirtino, kad turi teisę naudoti medžiagą (NFR-J4)
     */
    @Transactional
    public LearningMaterial upload(User tutor, Long studentId, String title, String description,
                                   MultipartFile file, boolean legalConfirmed) {
        return upload(tutor, studentId, title, description, file, legalConfirmed, null);
    }

    @Transactional
    public LearningMaterial upload(User tutor, Long studentId, String title, String description,
                                   MultipartFile file, boolean legalConfirmed, String subject) {
        User student = access.requireTutorStudent(tutor, studentId);
        if (!legalConfirmed) {
            throw new LearningException(
                    "Patvirtinkite, kad turite teisę naudoti ir platinti įkeliamą medžiagą.");
        }
        String cleanTitle = TextRules.required(title, TITLE_MAX, "Įveskite medžiagos pavadinimą.");
        String cleanDescription = TextRules.optional(description, TEXT_MAX);
        String cleanSubject = TextRules.optional(subject, 150);

        StoredFile stored = storage.store(file, FileStorageService.MATERIALS);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        storage.delete(FileStorageService.MATERIALS, stored.storedName());
                    }
                }
            });
        }

        LearningMaterial material = new LearningMaterial();
        material.setTutor(tutor);
        material.setStudent(student);
        material.setTitle(cleanTitle);
        material.setDescription(cleanDescription);
        material.setSubject(cleanSubject);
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
        return update(tutor, materialId, title, description, null);
    }

    @Transactional
    public LearningMaterial update(User tutor, Long materialId, String title, String description, String subject) {
        LearningMaterial material = lockOwned(tutor, materialId);
        if (subject != null) {
            String clean = TextRules.optional(subject, 150);
            material.setSubject(clean);
        }
        material.setTitle(TextRules.required(title, TITLE_MAX, "Įveskite medžiagos pavadinimą."));
        material.setDescription(TextRules.optional(description, TEXT_MAX));
        LearningMaterial saved = materialRepository.save(material);

        return saved;
    }

    /** Pašalina medžiagą ir jos failą; užduotys lieka, tik be susietos medžiagos. */
    @Transactional
    public void delete(User tutor, Long materialId) {
        remove(lockOwned(tutor, materialId));
    }

    private LearningMaterial lockOwned(User tutor, Long materialId) {
        LearningMaterial material = materialRepository.lockForRemoval(materialId)
                .orElseThrow(() -> new LearningException("Medžiaga nerasta."));
        if (tutor == null || tutor.getRole() != UserRole.TUTOR || !tutor.isActive()
                || !material.getTutor().getId().equals(tutor.getId())) {
            throw new LearningException("Galite keisti tik savo įkeltą medžiagą.");
        }
        return material;
    }

    public Page<LearningMaterial> moderationList(User admin, String query, int page) {
        requireAdmin(admin);
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (q.length() > 150) { q = q.substring(0, 150); }
        return materialRepository.searchForModeration(q, PageRequest.of(Math.max(0, Math.min(100000, page)),
                25, Sort.by(Sort.Direction.DESC, "uploadedAt", "id")));
    }

    public LearningMaterial moderationDetails(User admin, Long id) {
        requireAdmin(admin);
        return materialRepository.findById(id).orElseThrow(() -> new LearningException("Medžiaga nerasta."));
    }

    /** Visa sistemos mokymosi medžiaga; naudojama administravimo paslaugos testuose. */
    public List<LearningMaterial> allForAdmin() {
        return materialRepository.findAllByOrderByUploadedAtDesc();
    }

    /** V16 suderinamumo metodas: prieigos patikra prieš bendrą moderavimo operaciją. */
    @Transactional
    public void moderate(User admin, Long id, String reason) {
        requireAdmin(admin);
        removeByAdmin(admin, id, reason);
    }

    /** US-A05: pašalina medžiagą, informuoja naudotojus ir registruoja priežastį. */
    @Transactional
    public void removeByAdmin(User admin, Long materialId, String reason) {
        if (admin == null || admin.getRole() != UserRole.ADMIN || !admin.isActive()) {
            throw new LearningException("Šalinti kitų naudotojų medžiagą gali tik administratorius.");
        }
        String cleanReason = TextRules.required(reason, REASON_MAX, "Nurodykite pašalinimo priežastį.");
        LearningMaterial material = materialRepository.lockForRemoval(materialId)
                .orElseThrow(() -> new LearningException("Medžiaga nerasta."));
        // DB žurnalo ir pranešimų riba – 500 simbolių; visa priežastis išsaugoma.
        String title = material.getTitle();
        String shortTitle = title.length() > 80 ? title.substring(0, 77) + "..." : title;
        String audit = "Medžiaga #" + materialId + "; korepetitorius #" + material.getTutor().getId()
                + "; mokinys #" + material.getStudent().getId() + "; priežastis: " + cleanReason
                + "; pavadinimas: " + shortTitle;
        actions.record(admin, AdminActionType.MATERIAL_REMOVED, audit);
        notificationService.notify(material.getTutor(), NotificationType.MATERIAL,
                "Administratorius pašalino jūsų medžiagą „" + shortTitle + "“. Priežastis: " + cleanReason,
                "/tutor/materials");
        notificationService.notify(material.getStudent(), NotificationType.MATERIAL,
                "Administratorius pašalino mokymosi medžiagą: „" + title + "“.", "/learning");
        remove(material);
    }

    private static void requireAdmin(User admin) {
        if (admin == null || admin.getRole() != UserRole.ADMIN || !admin.isActive()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        }
    }

    private void remove(LearningMaterial material) {
        Long materialId = material.getId();
        List<Assignment> linked = assignmentRepository.findByMaterialId(materialId);
        for (Assignment assignment : linked) {
            assignment.setMaterial(null);
        }
        assignmentRepository.saveAll(linked);
        materialRepository.delete(material);
        String storedName = material.getStoredFileName();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    storage.delete(FileStorageService.MATERIALS, storedName);
                }
            });
        } else {
            storage.delete(FileStorageService.MATERIALS, storedName);
        }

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
