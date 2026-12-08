package lt.ispk.korepetavimosistema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import lt.ispk.korepetavimosistema.model.Lesson;
import lt.ispk.korepetavimosistema.model.LessonPackage;
import lt.ispk.korepetavimosistema.model.LinkStatus;
import lt.ispk.korepetavimosistema.model.NotificationType;
import lt.ispk.korepetavimosistema.model.PackagePurchase;
import lt.ispk.korepetavimosistema.model.Payment;
import lt.ispk.korepetavimosistema.model.PaymentStatus;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.model.UserRole;
import lt.ispk.korepetavimosistema.service.BookingException;
import lt.ispk.korepetavimosistema.service.LessonService;
import lt.ispk.korepetavimosistema.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Atskirai (ne iš paketo) rezervuotų pamokų apmokėjimas per mokėjimų sistemos imitaciją.
 */
class LessonPaymentIntegrationTest extends IntegrationTestBase {

    @Autowired private LessonService lessonService;
    @Autowired private PaymentService paymentService;

    private User tutor;
    private User student;

    @BeforeEach
    void setUp() {
        tutor = tutor("tutor@test.lt", "20.00");
        student = user("student@test.lt", UserRole.STUDENT);
    }

    private Lesson bookSingle(User actor, Long studentId, int hour) {
        return lessonService.book(actor, tutor.getId(), studentId, lessonStart(hour), 60, null, false);
    }

    @Test
    @DisplayName("Atskirai rezervuota pamoka rodoma kaip neapmokėta; sėkmingai apmokėjus – pažymima apmokėta")
    void payLessonSuccessfully() {
        Lesson lesson = bookSingle(student, null, 10);
        assertEquals(1, paymentService.unpaidLessons(student).size());
        assertEquals(new BigDecimal("20.00"), paymentService.unpaidTotal(paymentService.unpaidLessons(student)));

        Payment payment = paymentService.startLessonCheckout(student, lesson.getId());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals(new BigDecimal("20.00"), payment.getAmount());
        assertTrue(payment.getPurpose().startsWith("Pamoka: Matematika"));

        // Pakartotinai spaudžiant „Apmokėti“ naudojamas tas pats nebaigtas mokėjimas
        assertEquals(payment.getId(), paymentService.startLessonCheckout(student, lesson.getId()).getId());

        Payment done = paymentService.completeCheckout(student, payment.getId(), true);
        assertEquals(PaymentStatus.SUCCEEDED, done.getStatus());
        assertNotNull(lessonRepository.findById(lesson.getId()).orElseThrow().getPaidAt());
        assertTrue(paymentService.unpaidLessons(student).isEmpty());
        assertTrue(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(tutor.getId()).stream()
                .anyMatch(n -> n.getType() == NotificationType.PAYMENT));
        assertThrows(BookingException.class, () -> paymentService.startLessonCheckout(student, lesson.getId()));
    }

    @Test
    @DisplayName("Atmesta kortelė: mokėjimas nepavyksta, pamoka lieka neapmokėta ir galima bandyti dar kartą")
    void declinedPaymentKeepsLessonUnpaid() {
        Lesson lesson = bookSingle(student, null, 10);
        Payment payment = paymentService.startLessonCheckout(student, lesson.getId());

        assertEquals(PaymentStatus.FAILED, paymentService.completeCheckout(student, payment.getId(), false).getStatus());
        assertNull(lessonRepository.findById(lesson.getId()).orElseThrow().getPaidAt());
        assertEquals(1, paymentService.unpaidLessons(student).size());

        Payment retry = paymentService.startLessonCheckout(student, lesson.getId());
        assertNotEquals(payment.getId(), retry.getId());
    }

    @Test
    @DisplayName("Paketu apmokėtos pamokos mokėti nereikia; svetimas mokinys ir korepetitorius mokėti negali")
    void lessonPaymentRules() {
        LessonPackage pkg = lessonPackageRepository.save(
                new LessonPackage(tutor, "5 pamokų paketas", 5, new BigDecimal("95.00")));
        PackagePurchase purchase = new PackagePurchase();
        purchase.setBuyer(student);
        purchase.setStudent(student);
        purchase.setLessonPackage(pkg);
        purchase.setRemainingLessons(5);
        purchase.setActive(true);
        packagePurchaseRepository.save(purchase);

        Lesson fromPackage = lessonService.book(student, tutor.getId(), null, lessonStart(10), 60, null, true);
        assertThrows(BookingException.class, () -> paymentService.startLessonCheckout(student, fromPackage.getId()));
        assertTrue(paymentService.unpaidLessons(student).isEmpty());

        Lesson single = bookSingle(student, null, 12);
        User other = user("other@test.lt", UserRole.STUDENT);
        assertThrows(BookingException.class, () -> paymentService.startLessonCheckout(other, single.getId()));
        assertThrows(BookingException.class, () -> paymentService.startLessonCheckout(tutor, single.getId()));
    }

    @Test
    @DisplayName("Globėjas apmoka vaiko pamoką; atšaukus apmokėtą pamoką, mokėjimas grąžinamas")
    void guardianPaysAndRefundOnCancel() {
        User guardian = user("guardian@test.lt", UserRole.GUARDIAN);
        link(guardian, student, LinkStatus.APPROVED);
        Lesson lesson = bookSingle(guardian, student.getId(), 10);
        assertEquals(1, paymentService.unpaidLessons(guardian).size());

        Payment payment = paymentService.startLessonCheckout(guardian, lesson.getId());
        paymentService.completeCheckout(guardian, payment.getId(), true);

        lessonService.cancel(guardian, lesson.getId(), "Liga");
        assertEquals(PaymentStatus.REFUNDED, paymentRepository.findById(payment.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Paketo pirkimas: pakartotinai paspaudus „Pirkti“ tęsiamas tas pats mokėjimas, "
            + "o nepavykęs pirkimas „Mano paketuose“ nebelieka kaip neapmokėtas")
    void packageCheckoutIsReusedAndFailedHidden() {
        LessonPackage pkg = lessonPackageRepository.save(
                new LessonPackage(tutor, "5 pamokų paketas", 5, new BigDecimal("95.00")));

        Payment first = paymentService.startCheckout(student, pkg.getId(), null);
        assertEquals(first.getId(), paymentService.startCheckout(student, pkg.getId(), null).getId());
        assertEquals(1, paymentService.purchases(student).size());

        paymentService.completeCheckout(student, first.getId(), false);
        assertTrue(paymentService.purchases(student).isEmpty());

        Payment retry = paymentService.startCheckout(student, pkg.getId(), null);
        assertNotEquals(first.getId(), retry.getId());
        paymentService.completeCheckout(student, retry.getId(), true);
        assertEquals(1, paymentService.purchases(student).size());
        assertTrue(paymentService.purchases(student).get(0).isActive());
    }

    @Test
    @DisplayName("Mokėjimų puslapyje siūlomi korepetitorių, pas kuriuos mokinys turi pamokų, paketai")
    void offersForMyTutors() {
        lessonPackageRepository.save(new LessonPackage(tutor, "10 pamokų paketas", 10, new BigDecimal("160.00")));
        assertTrue(paymentService.offersForMyTutors(student).isEmpty());

        bookSingle(student, null, 10);
        var offers = paymentService.offersForMyTutors(student);
        assertEquals(1, offers.size());
        assertEquals(20, offers.get(0).getOffers().get(0).getSavingsPercent());
    }
}
