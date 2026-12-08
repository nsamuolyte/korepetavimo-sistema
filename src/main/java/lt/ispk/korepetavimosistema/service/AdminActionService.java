package lt.ispk.korepetavimosistema.service;

import lt.ispk.korepetavimosistema.model.AdminAction;
import lt.ispk.korepetavimosistema.model.AdminActionType;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.repository.AdminActionRepository;
import lt.ispk.korepetavimosistema.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Administravimo veiksmų žurnalas (US-A05 kr. 5, FR-38):
 * sistema išsaugo, kas, kada ir kokį administravimo veiksmą atliko.
 */
@Service
public class AdminActionService {

    private static final int MAX_DESCRIPTION = 500;

    private final AdminActionRepository adminActionRepository;
    private final UserRepository userRepository;

    public AdminActionService(AdminActionRepository adminActionRepository,
                              UserRepository userRepository) {
        this.adminActionRepository = adminActionRepository;
        this.userRepository = userRepository;
    }

    /** Įrašo veiksmą, kurį atliko nurodytas administratorius. */
    @Transactional
    public void record(User admin, AdminActionType type, String description) {
        String text = description.length() > MAX_DESCRIPTION
                ? description.substring(0, MAX_DESCRIPTION)
                : description;
        adminActionRepository.save(new AdminAction(admin, type, text));
    }

    /** Įrašo veiksmą, kurį atliko šiuo metu prisijungęs administratorius. */
    @Transactional
    public void record(AdminActionType type, String description) {
        record(currentAdmin(), type, description);
    }

    public List<AdminAction> recent() {
        return adminActionRepository.findTop50ByOrderByCreatedAtDesc();
    }

    private User currentAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).orElse(null);
    }
}
