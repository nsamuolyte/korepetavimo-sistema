package lt.ispk.korepetavimosistema.repository;

import lt.ispk.korepetavimosistema.model.Payment;
import lt.ispk.korepetavimosistema.model.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByPayerIdOrderByCreatedAtDesc(Long payerId);

    /** Pamokos mokėjimai pagal būseną (pvz. laukiantys arba sėkmingi). */
    List<Payment> findByLessonIdAndStatus(Long lessonId, PaymentStatus status);

    /** Ar paketo pirkimas turi mokėjimą su nurodyta būsena (pvz. dar nebaigtą). */
    boolean existsByPackagePurchaseIdAndStatus(Long packagePurchaseId, PaymentStatus status);
}
