package lt.ispk.korepetavimosistema.service;

import lt.ispk.korepetavimosistema.model.*;
import lt.ispk.korepetavimosistema.payment.PaymentGateway;
import lt.ispk.korepetavimosistema.repository.LessonPackageRepository;
import lt.ispk.korepetavimosistema.repository.PackagePurchaseRepository;
import lt.ispk.korepetavimosistema.repository.PaymentRepository;
import lt.ispk.korepetavimosistema.repository.TutorProfileRepository;
import lt.ispk.korepetavimosistema.util.LtFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pamokų paketai, jų ir atskirai rezervuotų pamokų apmokėjimas (US-M09, US-T08, FR-23–FR-26).
 * Paketas aktyvuojamas tik gavus mokėjimų sistemos patvirtinimą (NFR-R2),
 * būsenų pakeitimai vykdomi vienoje transakcijoje (NFR-P2).
 */
@Service
public class PaymentService {

    private final LessonPackageRepository lessonPackageRepository;
    private final PackagePurchaseRepository packagePurchaseRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;
    private final LessonService lessonService;
    private final NotificationService notificationService;
    private final TutorProfileRepository tutorProfileRepository;

    public PaymentService(LessonPackageRepository lessonPackageRepository,
                          PackagePurchaseRepository packagePurchaseRepository,
                          PaymentRepository paymentRepository,
                          PaymentGateway paymentGateway,
                          LessonService lessonService,
                          NotificationService notificationService,
                          TutorProfileRepository tutorProfileRepository) {
        this.lessonPackageRepository = lessonPackageRepository;
        this.packagePurchaseRepository = packagePurchaseRepository;
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
        this.lessonService = lessonService;
        this.notificationService = notificationService;
        this.tutorProfileRepository = tutorProfileRepository;
    }

    // ======================= Paketai =======================

    public List<LessonPackage> activePackages(Long tutorId) {
        return lessonPackageRepository.findByTutorIdAndActiveTrueOrderByPriceAsc(tutorId);
    }

    public List<LessonPackage> allPackages(Long tutorId) {
        return lessonPackageRepository.findByTutorIdOrderByPriceAsc(tutorId);
    }

    public LessonPackage getActivePackage(Long packageId) {
        LessonPackage pkg = lessonPackageRepository.findById(packageId)
                .orElseThrow(() -> new BookingException("Paketas nerastas."));
        if (!pkg.isActive() || !pkg.getTutor().isActive()) {
            throw new BookingException("Šis paketas šiuo metu neparduodamas.");
        }
        return pkg;
    }

    @Transactional
    public LessonPackage addPackage(User tutor, String name, int lessonCount, BigDecimal price) {
        if (tutor.getRole() != UserRole.TUTOR) {
            throw new BookingException("Paketus kurti gali tik korepetitorius.");
        }
        if (name == null || name.isBlank() || name.length() > 100) {
            throw new BookingException("Įveskite paketo pavadinimą (iki 100 simbolių).");
        }
        if (lessonCount < 1 || lessonCount > 50) {
            throw new BookingException("Pamokų skaičius turi būti nuo 1 iki 50.");
        }
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BookingException("Paketo kaina turi būti didesnė už 0.");
        }
        return lessonPackageRepository.save(new LessonPackage(
                tutor, name.trim(), lessonCount, price.setScale(2, RoundingMode.HALF_UP)));
    }

    @Transactional
    public void setPackageActive(User tutor, Long packageId, boolean active) {
        LessonPackage pkg = lessonPackageRepository.findById(packageId)
                .orElseThrow(() -> new BookingException("Paketas nerastas."));
        if (!pkg.getTutor().getId().equals(tutor.getId())) {
            throw new BookingException("Negalite keisti kito korepetitoriaus paketo.");
        }
        pkg.setActive(active);
        lessonPackageRepository.save(pkg);
    }

    // ======================= Apmokėjimas =======================

    /**
     * 1 žingsnis: sukuria neaktyvų paketo pirkimą ir PENDING mokėjimą,
     * užregistruoja sesiją išorinėje mokėjimų sistemoje.
     */
    @Transactional
    public Payment startCheckout(User actor, Long packageId, Long studentId) {
        LessonPackage pkg = getActivePackage(packageId);
        User student = resolveStudent(actor, studentId);

        // Jei šiam mokiniui šis paketas jau pradėtas pirkti, bet neapmokėtas – tęsiamas tas pats mokėjimas,
        // kad nesusidarytų keli neapmokėti to paties paketo pirkimai.
        for (Payment existing : paymentRepository.findByPayerIdOrderByCreatedAtDesc(actor.getId())) {
            PackagePurchase p = existing.getPackagePurchase();
            if (existing.getStatus() == PaymentStatus.PENDING && p != null
                    && p.getLessonPackage().getId().equals(pkg.getId())
                    && p.getStudent().getId().equals(student.getId())) {
                return existing;
            }
        }

        PackagePurchase purchase = new PackagePurchase();
        purchase.setBuyer(actor);
        purchase.setStudent(student);
        purchase.setLessonPackage(pkg);
        purchase.setRemainingLessons(pkg.getLessonCount());
        purchase.setActive(false);
        packagePurchaseRepository.save(purchase);

        Payment payment = new Payment();
        payment.setPayer(actor);
        payment.setPackagePurchase(purchase);
        payment.setAmount(pkg.getPrice());
        payment.setStatus(PaymentStatus.PENDING);
        payment.setExternalId(paymentGateway.createSession(pkg.getPrice(),
                pkg.getName() + " – " + LessonService.fullName(pkg.getTutor())));

        return paymentRepository.save(payment);
    }

    /**
     * Atskirai (ne iš paketo) rezervuotos pamokos apmokėjimo pradžia: sukuriamas PENDING mokėjimas.
     * Jei šiai pamokai jau yra nebaigtas to paties mokėtojo mokėjimas – grąžinamas jis.
     */
    @Transactional
    public Payment startLessonCheckout(User actor, Long lessonId) {
        if (actor.getRole() != UserRole.STUDENT && actor.getRole() != UserRole.GUARDIAN) {
            throw new BookingException("Apmokėti pamoką gali mokinys arba jo globėjas.");
        }
        Lesson lesson = lessonService.getForUser(actor, lessonId);
        if (lesson.getPackagePurchase() != null) {
            throw new BookingException("Ši pamoka jau apmokėta paketu.");
        }
        if (lesson.getPaidAt() != null) {
            throw new BookingException("Ši pamoka jau apmokėta.");
        }
        if (lesson.getStatus() == LessonStatus.CANCELLED) {
            throw new BookingException("Atšauktos pamokos apmokėti nereikia.");
        }

        for (Payment pending : paymentRepository.findByLessonIdAndStatus(lessonId, PaymentStatus.PENDING)) {
            if (pending.getPayer().getId().equals(actor.getId())) {
                return pending;
            }
        }

        Payment payment = new Payment();
        payment.setPayer(actor);
        payment.setLesson(lesson);
        payment.setAmount(lesson.getPrice());
        payment.setStatus(PaymentStatus.PENDING);
        payment.setExternalId(paymentGateway.createSession(lesson.getPrice(),
                "Pamoka: " + lesson.getSubject() + " – " + LessonService.fullName(lesson.getTutor())));
        return paymentRepository.save(payment);
    }

    /**
     * 2 žingsnis: mokėjimų sistemos atsakymas. Paketas aktyvuojamas (arba pamoka pažymima apmokėta)
     * tik sėkmės atveju.
     */
    @Transactional
    public Payment completeCheckout(User actor, Long paymentId, boolean approvedByUser) {
        Payment payment = getForPayer(actor, paymentId);

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new BookingException("Šis mokėjimas jau apdorotas.");
        }

        PaymentGateway.PaymentResult result =
                paymentGateway.confirm(payment.getExternalId(), approvedByUser);

        if (payment.getLesson() != null) {
            return completeLessonPayment(actor, payment, result);
        }

        PackagePurchase purchase = payment.getPackagePurchase();
        LessonPackage pkg = purchase.getLessonPackage();
        String amount = LtFormat.money(payment.getAmount());

        if (result.success()) {
            payment.setStatus(PaymentStatus.SUCCEEDED);
            purchase.setActive(true);
            packagePurchaseRepository.save(purchase);

            notificationService.notify(actor, NotificationType.PAYMENT,
                    "Mokėjimas " + amount + " už „" + pkg.getName() + "“ sėkmingas. Paketas aktyvuotas.",
                    "/payments");
            notificationService.notify(pkg.getTutor(), NotificationType.PAYMENT,
                    LessonService.fullName(actor) + " įsigijo „" + pkg.getName() + "“ mokiniui "
                            + LessonService.fullName(purchase.getStudent()) + ".",
                    "/tutor/earnings");
        } else {
            payment.setStatus(PaymentStatus.FAILED);
            notificationService.notify(actor, NotificationType.PAYMENT,
                    "Mokėjimas " + amount + " nepavyko: " + result.message() + " Paketas neaktyvuotas.",
                    "/payments");
        }

        return paymentRepository.save(payment);
    }

    private Payment completeLessonPayment(User actor, Payment payment, PaymentGateway.PaymentResult result) {
        Lesson lesson = payment.getLesson();
        String amount = LtFormat.money(payment.getAmount());
        String what = "pamoką „" + lesson.getSubject() + "“ " + LtFormat.dateTime(lesson.getStartTime());

        if (result.success()) {
            payment.setStatus(PaymentStatus.SUCCEEDED);
            lesson.setPaidAt(LocalDateTime.now());
            notificationService.notify(actor, NotificationType.PAYMENT,
                    "Mokėjimas " + amount + " už " + what + " sėkmingas.", "/payments");
            notificationService.notify(lesson.getTutor(), NotificationType.PAYMENT,
                    LessonService.fullName(actor) + " apmokėjo " + what + " (" + amount + ").",
                    "/tutor/earnings");
        } else {
            payment.setStatus(PaymentStatus.FAILED);
            notificationService.notify(actor, NotificationType.PAYMENT,
                    "Mokėjimas " + amount + " už " + what + " nepavyko: " + result.message(), "/payments");
        }
        return paymentRepository.save(payment);
    }

    /** Neapmokėtos atskirai rezervuotos pamokos: mokiniui – jo, globėjui – vaikų. */
    public List<Lesson> unpaidLessons(User user) {
        if (user.getRole() != UserRole.STUDENT && user.getRole() != UserRole.GUARDIAN) {
            return List.of();
        }
        return lessonService.lessonsFor(user).stream()
                .filter(Lesson::isPaymentDue)
                .toList();
    }

    /** Suma, kurią reikia sumokėti už neapmokėtas pamokas. */
    public BigDecimal unpaidTotal(List<Lesson> lessons) {
        return lessons.stream().map(Lesson::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Paketų pasiūlymai iš korepetitorių, pas kuriuos mokinys (ar globėjo vaikai) jau turi pamokų,
     * su palyginimu „ar apsimoka“.
     */
    public List<TutorOffers> offersForMyTutors(User user) {
        if (user.getRole() != UserRole.STUDENT && user.getRole() != UserRole.GUARDIAN) {
            return List.of();
        }
        return lessonService.lessonsFor(user).stream()
                .map(l -> l.getTutor().getId())
                .distinct()
                .map(tutorId -> tutorProfileRepository.findByUserId(tutorId).orElse(null))
                .filter(Objects::nonNull)
                .filter(p -> p.isApproved() && p.getUser().isActive())
                .map(p -> new TutorOffers(p, PackageOffer.compare(activePackages(p.getUser().getId()),
                        p.getHourlyRate())))
                .filter(t -> !t.getOffers().isEmpty())
                .toList();
    }

    public Payment getForPayer(User actor, Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new BookingException("Mokėjimas nerastas."));
        if (!payment.getPayer().getId().equals(actor.getId())) {
            throw new BookingException("Neturite teisės matyti šio mokėjimo.");
        }
        return payment;
    }

    private User resolveStudent(User actor, Long studentId) {
        return switch (actor.getRole()) {
            case STUDENT -> actor;
            case GUARDIAN -> {
                if (studentId == null) {
                    throw new BookingException("Pasirinkite, kuriam vaikui perkate paketą.");
                }
                yield lessonService.approvedChildren(actor).stream()
                        .filter(s -> s.getId().equals(studentId))
                        .findFirst()
                        .orElseThrow(() -> new BookingException(
                                "Paketą galite pirkti tik patvirtintam susietam vaikui."));
            }
            default -> throw new BookingException("Paketus gali pirkti mokiniai ir globėjai.");
        };
    }

    // ======================= Istorija =======================

    /** Naudotojo atlikti mokėjimai (FR-26). */
    public List<Payment> paymentHistory(User user) {
        return paymentRepository.findByPayerIdOrderByCreatedAtDesc(user.getId());
    }

    /** Paketai, kuriuos naudotojas pirko arba kurie nupirkti jam (mokiniui – ir globėjo pirkti). */
    public List<PackagePurchase> purchases(User user) {
        Map<Long, PackagePurchase> unique = new LinkedHashMap<>();
        for (PackagePurchase p : packagePurchaseRepository.findByBuyerIdOrderByPurchasedAtDesc(user.getId())) {
            unique.put(p.getId(), p);
        }
        for (PackagePurchase p : packagePurchaseRepository.findByStudentIdOrderByPurchasedAtDesc(user.getId())) {
            unique.putIfAbsent(p.getId(), p);
        }
        // Nepavykę ar nutraukti pirkimai (neaktyvūs ir be laukiančio mokėjimo) nerodomi –
        // jie matomi mokėjimų istorijoje kaip „Nepavyko“.
        List<PackagePurchase> list = new ArrayList<>();
        for (PackagePurchase p : unique.values()) {
            if (p.isActive() || paymentRepository.existsByPackagePurchaseIdAndStatus(p.getId(), PaymentStatus.PENDING)) {
                list.add(p);
            }
        }
        list.sort(Comparator.comparing(PackagePurchase::getPurchasedAt).reversed());
        return list;
    }
}
