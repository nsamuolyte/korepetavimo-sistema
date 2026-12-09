package lt.ispk.korepetavimosistema.service;

import java.util.List;
import lt.ispk.korepetavimosistema.model.GuardianStudent;
import lt.ispk.korepetavimosistema.model.LinkStatus;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.repository.GuardianStudentRepository;
import lt.ispk.korepetavimosistema.repository.LessonRepository;
import lt.ispk.korepetavimosistema.repository.UserRepository;
import org.springframework.stereotype.Service;

/**
 * Kas gali matyti ir keisti mokinio mokymosi duomenis (NFR-A4, US-M07 kr. 5, US-T05 kr. 5):
 * mokinys – tik savo, globėjas – tik patvirtintų vaikų, korepetitorius – tik savo mokinių
 * (su kuriais turi ar turėjo pamokų), administratorius – visų.
 */
@Service
public class LearningAccessService {

    private final LessonRepository lessonRepository;
    private final GuardianStudentRepository guardianStudentRepository;
    private final UserRepository userRepository;

    public LearningAccessService(LessonRepository lessonRepository,
                                 GuardianStudentRepository guardianStudentRepository,
                                 UserRepository userRepository) {
        this.lessonRepository = lessonRepository;
        this.guardianStudentRepository = guardianStudentRepository;
        this.userRepository = userRepository;
    }

    public boolean isTutorOfStudent(User tutor, Long studentId) {
        return tutor.getRole() == UserRole.TUTOR
                && studentId != null
                && lessonRepository.existsByTutorIdAndStudentId(tutor.getId(), studentId);
    }

    public boolean isApprovedGuardian(User guardian, Long studentId) {
        return guardian.getRole() == UserRole.GUARDIAN
                && guardianStudentRepository.findByGuardianIdAndStudentId(guardian.getId(), studentId)
                .filter(link -> link.getStatus() == LinkStatus.APPROVED)
                .isPresent();
    }

    /** Ar naudotojas gali matyti šio mokinio mokymosi duomenis. */
    public boolean canViewStudent(User user, Long studentId) {
        return switch (user.getRole()) {
            case ADMIN -> true;
            case STUDENT -> user.getId().equals(studentId);
            case GUARDIAN -> isApprovedGuardian(user, studentId);
            case TUTOR -> isTutorOfStudent(user, studentId);
        };
    }

    /** DI analizei vien atšauktos pamokos nesuteikia prieigos. Baigtos pamokos išlaiko istoriją. */
    public boolean canViewStudentAi(User user, Long studentId) {
        if (!user.isActive() || studentId == null || !canViewStudent(user, studentId)) { return false; }
        if (user.getRole() == UserRole.TUTOR && !lessonRepository.existsByTutorIdAndStudentIdAndStatusNot(
                user.getId(), studentId, lt.ispk.korepetavimosistema.model.LessonStatus.CANCELLED)) { return false; }
        return userRepository.findById(studentId)
                .filter(s -> s.isActive() && s.getRole() == UserRole.STUDENT).isPresent();
    }

    /** Korepetitoriaus mokinys; kitaip – klaida (korepetitorius negali keisti svetimų mokinių duomenų). */
    public User requireTutorStudent(User tutor, Long studentId) {
        if (tutor.getRole() != UserRole.TUTOR) {
            throw new LearningException("Šį veiksmą gali atlikti tik korepetitorius.");
        }
        if (studentId == null) {
            throw new LearningException("Pasirinkite mokinį.");
        }
        User student = userRepository.findById(studentId)
                .filter(u -> u.getRole() == UserRole.STUDENT && u.isActive())
                .orElseThrow(() -> new LearningException("Mokinys nerastas."));
        if (!isTutorOfStudent(tutor, studentId)) {
            throw new LearningException("Galite priskirti tik savo mokiniams – tiems, su kuriais turite pamokų.");
        }
        return student;
    }

    /** Mokiniai, kurių duomenis naudotojas mato „Mokymosi medžiagos“ ir „Pažangos“ languose. */
    public List<User> viewableStudents(User user) {
        return switch (user.getRole()) {
            case STUDENT -> List.of(user);
            case GUARDIAN -> guardianStudentRepository.findByGuardianId(user.getId()).stream()
                    .filter(link -> link.getStatus() == LinkStatus.APPROVED)
                    .map(GuardianStudent::getStudent)
                    .filter(User::isActive)
                    .toList();
            default -> List.of();
        };
    }

    /**
     * Pasirinktas mokinys peržiūrai: mokiniui – jis pats, globėjui – nurodytas
     * (arba pirmas) patvirtintas vaikas. Grąžina null, jei globėjas vaikų neturi.
     */
    public User resolveViewedStudent(User viewer, Long requestedStudentId) {
        List<User> students = viewableStudents(viewer);
        if (requestedStudentId == null) {
            return students.isEmpty() ? null : students.get(0);
        }
        return students.stream()
                .filter(s -> s.getId().equals(requestedStudentId))
                .findFirst()
                .orElseThrow(() -> new LearningException("Neturite teisės matyti šio mokinio duomenų."));
    }

    /** Patvirtinti, aktyvūs mokinio globėjai – jiems siunčiami pranešimai apie įvertinimus. */
    public List<User> approvedGuardians(Long studentId) {
        return guardianStudentRepository.findByStudentIdAndStatus(studentId, LinkStatus.APPROVED).stream()
                .map(GuardianStudent::getGuardian)
                .filter(User::isActive)
                .toList();
    }
}
