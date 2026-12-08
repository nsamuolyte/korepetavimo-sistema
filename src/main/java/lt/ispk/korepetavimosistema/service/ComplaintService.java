package lt.ispk.korepetavimosistema.service;

import lt.ispk.korepetavimosistema.model.AdminActionType;
import lt.ispk.korepetavimosistema.model.Complaint;
import lt.ispk.korepetavimosistema.model.ComplaintCategory;
import lt.ispk.korepetavimosistema.model.ComplaintStatus;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.ComplaintRepository;
import lt.ispk.korepetavimosistema.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Naudotojų skundų pateikimas ir nagrinėjimas (US-A04, FR-38).
 */
@Service
public class ComplaintService {

    public static final int MAX_SUBJECT = 150;
    public static final int MAX_TEXT = 2000;

    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AdminActionService adminActionService;

    public ComplaintService(ComplaintRepository complaintRepository,
                            UserRepository userRepository,
                            NotificationService notificationService,
                            AdminActionService adminActionService) {
        this.complaintRepository = complaintRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.adminActionService = adminActionService;
    }

    /** Naudotojas pateikia skundą. Apie jį informuojami visi administratoriai. */
    @Transactional
    public Complaint submit(User author, ComplaintCategory category, Long reportedUserId,
                            String subject, String description) {
        if (category == null) {
            throw new ComplaintException("Pasirinkite skundo kategoriją.");
        }
        Complaint complaint = new Complaint();
        complaint.setAuthor(author);
        complaint.setCategory(category);
        complaint.setReportedUser(findReportedUser(author, reportedUserId));
        complaint.setSubject(requireText(subject, MAX_SUBJECT, "Tema"));
        complaint.setDescription(requireText(description, MAX_TEXT, "Aprašymas"));
        complaintRepository.save(complaint);

        for (User admin : userRepository.findByRoleAndActiveTrue(UserRole.ADMIN)) {
            notificationService.notify(admin, NotificationType.COMPLAINT,
                    "Naujas skundas: " + complaint.getSubject(),
                    "/admin/complaints/" + complaint.getId());
        }
        return complaint;
    }

    /** Administratorius keičia būseną ir užregistruoja sprendimą (US-A04 kr. 3–5). */
    @Transactional
    public Complaint update(Long id, User admin, ComplaintStatus status, String response) {
        Complaint complaint = get(id);
        if (status == null || status == ComplaintStatus.NEW) {
            throw new ComplaintException("Būseną galima pakeisti tik į „Nagrinėjamas“ arba „Išspręstas“.");
        }
        String text = response == null ? "" : response.trim();
        if (text.length() > MAX_TEXT) {
            throw new ComplaintException("Atsakymas per ilgas (daugiausia " + MAX_TEXT + " simbolių).");
        }
        if (status == ComplaintStatus.RESOLVED && text.isEmpty()) {
            throw new ComplaintException("Išsprendžiant skundą būtina įrašyti priimtą sprendimą.");
        }

        complaint.setStatus(status);
        if (!text.isEmpty()) {
            complaint.setAdminResponse(text);
        }
        complaint.setHandledBy(admin);
        complaint.setUpdatedAt(LocalDateTime.now());
        complaintRepository.save(complaint);

        notificationService.notify(complaint.getAuthor(), NotificationType.COMPLAINT,
                "Jūsų skundo „" + complaint.getSubject() + "“ būsena: " + status.getLabel(),
                "/complaints");
        adminActionService.record(admin, AdminActionType.COMPLAINT_UPDATED,
                "Skundas #" + complaint.getId() + " – būsena „" + status.getLabel() + "“");
        return complaint;
    }

    public Complaint get(Long id) {
        return complaintRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Skundas nerastas"));
    }

    public List<Complaint> forAuthor(User author) {
        return complaintRepository.findByAuthorIdOrderByCreatedAtDesc(author.getId());
    }

    /** Visi skundai administratoriui; jei nurodyta būsena – tik tos būsenos. */
    public List<Complaint> all(ComplaintStatus status) {
        return status == null
                ? complaintRepository.findAllByOrderByCreatedAtDesc()
                : complaintRepository.findByStatusOrderByCreatedAtDesc(status);
    }

    public long openCount() {
        return complaintRepository.countByStatusNot(ComplaintStatus.RESOLVED);
    }

    public User findUser(Long id) {
        return id == null ? null : userRepository.findById(id).orElse(null);
    }

    private User findReportedUser(User author, Long reportedUserId) {
        if (reportedUserId == null) {
            return null;
        }
        User reported = userRepository.findById(reportedUserId)
                .orElseThrow(() -> new ComplaintException("Nurodytas naudotojas nerastas."));
        if (reported.getId().equals(author.getId())) {
            throw new ComplaintException("Negalima pateikti skundo dėl savęs.");
        }
        return reported;
    }

    private static String requireText(String value, int max, String field) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new ComplaintException("Užpildykite lauką „" + field + "“.");
        }
        if (text.length() > max) {
            throw new ComplaintException("Laukas „" + field + "“ per ilgas (daugiausia " + max + " simbolių).");
        }
        return text;
    }
}
