package lt.ispk.korepetavimosistema.config;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lt.ispk.korepetavimosistema.model.*;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import lt.ispk.korepetavimosistema.service.StoredFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Additive, synthetic, repeatable dataset for local testing, never for a real production DB. */
@Component
@Profile("!test")
@ConditionalOnProperty(name = "app.demo.expanded", havingValue = "true")
@Order(4)
public class ExpandedDemoSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(ExpandedDemoSeeder.class);
    private static final String DATASET = "expanded-demo-v11";
    public static final int TUTOR_COUNT = 40;
    public static final int STUDENT_COUNT = 48;
    public static final int GUARDIAN_COUNT = 32;
    private static final int SECONDARY_PAIRS = 24;
    private static final List<String> SUBJECTS = List.of("Matematika", "Fizika", "Anglų kalba",
            "Lietuvių kalba", "Chemija", "Informatika", "Biologija", "Istorija");
    private static final List<String> FIRST_NAMES = List.of("Adomas", "Agnė", "Arnas", "Austėja",
            "Benas", "Dovilė", "Dominykas", "Emilija", "Erikas", "Gintarė", "Ieva", "Jokūbas",
            "Justė", "Karolis", "Kotryna", "Liepa", "Mantas", "Monika", "Nojus", "Patricija",
            "Rokas", "Saulė", "Simas", "Ugnė", "Viltė", "Vytautas", "Žygimantas", "Rugilė");
    private static final List<String> LAST_NAMES = List.of("Demo-Aitvaras", "Demo-Beržas", "Demo-Dobilas",
            "Demo-Ežeras", "Demo-Gintaras", "Demo-Jūra", "Demo-Klevas", "Demo-Liepa",
            "Demo-Mėta", "Demo-Neris", "Demo-Pušis", "Demo-Rytas", "Demo-Saulė", "Demo-Šilas",
            "Demo-Vėjas", "Demo-Žiedas");
    private static final List<String> LEVELS = List.of("9–12 klasės", "5–10 klasės", "8–12 klasės", "11–12 klasės");
    private static final List<String> TEACHING = List.of("Aiškinu nuo pagrindų, naudojame vaizdinius pavyzdžius.",
            "Ruošiu PUPP ir VBE, sudarome individualų mokymosi planą.",
            "Dirbame pagal mokinio tempą, po pamokos pateikiu praktikos užduotis.",
            "Daug dėmesio skiriu sprendimų argumentavimui ir klaidų analizei.");
    private final EntityManager em;
    private final FileStorageService storage;
    private final PasswordEncoder encoder;

    public ExpandedDemoSeeder(EntityManager em, FileStorageService storage, PasswordEncoder encoder) {
        this.em = em;
        this.storage = storage;
        this.encoder = encoder;
    }

    private record Tutor(User user, String subject, BigDecimal rate, LessonPackage pack) { }

    @Override
    @Transactional
    public void run(String... args) {
        if (em.find(DemoDatasetMarker.class, DATASET) != null) {
            log.info("Išplėstas demonstracinių duomenų rinkinys jau sukurtas; praleidžiama.");
            return;
        }
        User admin = demoUser(DataSeeder.MARKER_EMAIL, UserRole.ADMIN);
        if (admin == null) {
            log.warn("Išplėstas demo rinkinys nekuriamas: nerasta pradinė demonstracinė paskyra.");
            return;
        }
        // Identity is inserted first, in the same DB transaction as every generated row.
        // A concurrent duplicate insert fails before writing any uploaded files.
        save(new DemoDatasetMarker(DATASET));
        em.flush();
        String hash = encoder.encode(DataSeeder.DEMO_PASSWORD);
        List<Tutor> approved = new ArrayList<>();
        for (int i = 0; i < TUTOR_COUNT; i++) {
            Tutor tutor = tutor(i, hash);
            if (i % 10 != 9) { approved.add(tutor); }
        }
        List<User> guardians = new ArrayList<>();
        for (int i = 0; i < GUARDIAN_COUNT; i++) {
            guardians.add(user("guardian", i, UserRole.GUARDIAN, hash, 67));
        }
        List<User> students = new ArrayList<>();
        List<User> buyers = new ArrayList<>();
        for (int i = 0; i < STUDENT_COUNT; i++) {
            User student = user("student", i, UserRole.STUDENT, hash, 31);
            students.add(student);
            User guardian = guardians.get(i % GUARDIAN_COUNT);
            LinkStatus status = i % 11 == 0 ? LinkStatus.PENDING : i % 13 == 0 ? LinkStatus.REJECTED : LinkStatus.APPROVED;
            GuardianStudent link = new GuardianStudent();
            link.setGuardian(guardian); link.setStudent(student); link.setStatus(status);
            save(link);
            buyers.add(status == LinkStatus.APPROVED && i % 3 != 0 ? guardian : student);
        }
        int pairs = 0;
        for (int i = 0; i < STUDENT_COUNT; i++) {
            Tutor tutor = approved.get(i % approved.size());
            pair(tutor, students.get(i), buyers.get(i), DayOfWeek.MONDAY, 9 + i / approved.size(), pairs++);
        }
        for (int i = 0; i < SECONDARY_PAIRS; i++) {
            Tutor tutor = approved.get((i + 12) % approved.size());
            pair(tutor, students.get(i), buyers.get(i), DayOfWeek.TUESDAY, 11, pairs++);
        }
        // Existing demo logins remain useful: each original student has extra material,
        // and Jonas gets multiple new students without modifying old lessons or files.
        String[] oldStudents = {"lukas@demo.lt", "ieva@demo.lt", "matas@demo.lt", "gabija@demo.lt"};
        for (int i = 0; i < oldStudents.length; i++) {
            User student = demoUser(oldStudents[i], UserRole.STUDENT);
            if (student != null) {
                pair(approved.get(i * 5), student, student, DayOfWeek.WEDNESDAY, 10, pairs++);
            }
        }
        User jonas = demoUser("jonas@demo.lt", UserRole.TUTOR);
        if (jonas != null) {
            Tutor oldTutor = new Tutor(jonas, "Matematika", BigDecimal.valueOf(20), null);
            int[] hours = {15, 17, 18, 16};
            for (int i = 0; i < hours.length; i++) {
                pair(oldTutor, students.get(i), buyers.get(i), i == 3 ? DayOfWeek.MONDAY : DayOfWeek.THURSDAY,
                        hours[i], pairs++);
            }
            // Avoid the original Monday lessons; Thursday at 16 is already in Jonas's availability.
            User lukas = demoUser("lukas@demo.lt", UserRole.STUDENT);
            if (lukas != null) { pair(oldTutor, lukas, lukas, DayOfWeek.THURSDAY, 16, pairs++); }
        }
        for (int i = 0; i < 30; i++) { complaint(students.get(i), approved.get(i).user(), admin, i); }
        for (int i = 0; i < approved.size(); i++) {
            Tutor tutor = approved.get(i);
            Payout payout = new Payout();
            payout.setTutor(tutor.user()); payout.setAmount(tutor.rate());
            payout.setStatus(i % 3 == 0 ? PayoutStatus.REQUESTED : PayoutStatus.PAID);
            payout.setRequestedAt(LocalDateTime.now().minusDays(2)); save(payout);
        }
        em.flush();
        log.info("Išplėstas DEMO: +{} korepetitorių, +{} mokinių, +{} globėjų, {} mokymosi porų, {} pamokų, {} failų, {} užduočių, {} pažangos įrašų.",
                TUTOR_COUNT, STUDENT_COUNT, GUARDIAN_COUNT, pairs, pairs * 6, pairs * 2, pairs * 6, pairs * 4);
        log.info("Sintetinės paskyros: demo-tutor-01@demo.lt, demo-student-01@demo.lt, demo-guardian-01@demo.lt. Naudojamas įprastas demo slaptažodis.");
    }

    private User demoUser(String email, UserRole role) {
        return em.createQuery("select u from User u where u.email = :email and u.role = :role", User.class)
                .setParameter("email", email).setParameter("role", role).getResultList().stream().findFirst().orElse(null);
    }

    private <T> T save(T value) { em.persist(value); return value; }

    private User user(String prefix, int i, UserRole role, String hash, int offset) {
        User u = new User();
        u.setFirstName(FIRST_NAMES.get((i + offset) % FIRST_NAMES.size()));
        u.setLastName(LAST_NAMES.get((i / FIRST_NAMES.size() + offset) % LAST_NAMES.size()));
        u.setEmail(String.format(Locale.ROOT, "demo-%s-%02d@demo.lt", prefix, i + 1));
        u.setPasswordHash(hash); u.setRole(role); u.setActive(true); return save(u);
    }

    static String subjectFor(int i) {
        if (i < 12) { return SUBJECTS.get(0); }
        if (i < 20) { return SUBJECTS.get(1); }
        if (i < 36) { return SUBJECTS.get(2 + (i - 20) / 4); }
        return SUBJECTS.get(6 + (i - 36) / 2);
    }

    private Tutor tutor(int i, String hash) {
        User user = user("tutor", i, UserRole.TUTOR, hash, 0);
        String subject = subjectFor(i);
        BigDecimal rate = BigDecimal.valueOf(14 + (i * 7) % 32);
        boolean approved = i % 10 != 9;
        TutorProfile profile = new TutorProfile();
        profile.setUser(user); profile.setSubject(subject);
        profile.setEducationLevel(LEVELS.get(i % LEVELS.size())); profile.setHourlyRate(rate);
        profile.setExperienceYears(1 + i % 15); profile.setApproved(approved);
        profile.setRejected(!approved && i % 20 == 19);
        profile.setDescription(subject + ". " + TEACHING.get(i % TEACHING.size()) + " Temos: "
                + DemoCurriculum.topics(subject).stream().map(DemoCurriculum.Topic::name).reduce((a,b) -> a + ", " + b).orElse(""));
        save(profile);
        for (DayOfWeek day : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)) {
            save(new Availability(user, day, LocalTime.of(9, 0), LocalTime.of(17 + i % 4, 0)));
        }
        if (i % 2 == 0) { save(new Availability(user, DayOfWeek.SATURDAY, LocalTime.of(9, 0), LocalTime.of(14, 0))); }
        LessonPackage pack = save(new LessonPackage(user, "10 pamokų paketas", 10, rate.multiply(BigDecimal.valueOf(9))));
        save(new LessonPackage(user, "5 pamokų paketas", 5, rate.multiply(BigDecimal.valueOf(5))));
        return new Tutor(user, subject, rate, pack);
    }

    private void pair(Tutor tutor, User student, User buyer, DayOfWeek day, int hour, int serial) {
        LocalDate now = LocalDate.now();
        LocalDate next = now.with(TemporalAdjusters.next(day));
        LocalDateTime future = next.atTime(hour, 0);
        // The entire time series stays past/future-correct even on the lesson weekday.
        List<DemoCurriculum.Topic> topics = DemoCurriculum.topics(tutor.subject());
        int first = serial % topics.size();
        DemoCurriculum.Topic a = topics.get(first), b = topics.get((first + 1) % topics.size());
        LearningMaterial m1 = material(tutor, student, a, future.minusWeeks(8));
        LearningMaterial m2 = material(tutor, student, b, future.minusWeeks(5));
        PackagePurchase pack = null;
        if (tutor.pack() != null && serial % 3 == 0) {
            pack = new PackagePurchase(); pack.setBuyer(buyer); pack.setStudent(student);
            pack.setLessonPackage(tutor.pack()); pack.setActive(true); pack.setRemainingLessons(5);
            pack.setPurchasedAt(future.minusWeeks(9)); save(pack);
            payment(buyer, null, pack, tutor.pack().getPrice(), PaymentStatus.SUCCEEDED,
                    future.minusWeeks(9), serial + "-package");
        }
        int[] weeks = {8, 6, 3, 1};
        for (int i = 0; i < weeks.length; i++) {
            LocalDateTime time = future.minusWeeks(weeks[i]);
            // A previous occurrence of today's weekday can still be in the future today.
            if (!time.isBefore(LocalDateTime.now().minusDays(3))) { time = time.minusWeeks(1); }
            Lesson lesson = lesson(tutor, student, buyer, time, LessonStatus.COMPLETED, pack, true, serial + "-" + i);
            DemoCurriculum.Topic topic = i < 2 ? a : b;
            int grade = grade(serial, i);
            note(tutor, student, lesson, topic, grade);
            assignment(tutor, student, i < 2 ? m1 : m2, topic, i, grade, time.plusHours(1), true);
            if (i == 1 || i == 3) { review(lesson, student, 6 + (serial + i) % 5); }
        }
        lesson(tutor, student, buyer, future, LessonStatus.SCHEDULED, pack, serial % 4 != 0, serial + "-future");
        LessonStatus secondStatus = serial % 4 == 0 ? LessonStatus.CANCELLED : LessonStatus.SCHEDULED;
        lesson(tutor, student, buyer, future.plusWeeks(1), secondStatus, null, false, serial + "-next");
        assignment(tutor, student, m2, b, 4, null, LocalDateTime.now().minusDays(2), true);
        assignment(tutor, student, m1, a, 5, null, LocalDateTime.now().minusDays(3), false);
        Message question = new Message(student, tutor.user(), "Ar per kitą pamoką pakartosime temą „" + b.name() + "“?");
        question.setSentAt(LocalDateTime.now().minusDays(2)); question.setRead(true); save(question);
        Message answer = new Message(tutor.user(), student, "Taip. Pirmiausia pakartok konspektą ir pabandyk savarankiškai atlikti pratimą.");
        answer.setSentAt(LocalDateTime.now().minusDays(1)); answer.setRead(serial % 2 == 0); save(answer);
        save(new Notification(student, NotificationType.ASSIGNMENT, "Nauja užduotis: " + a.name(), "/learning"));
        save(new Notification(tutor.user(), NotificationType.SUBMISSION, "Mokinys pateikė darbą: " + b.name(), "/tutor/assignments"));
    }

    static int grade(int serial, int i) {
        return switch (serial % 3) {
            case 0 -> 5 + serial % 2 + i;
            case 1 -> 9 - i;
            default -> 7 + (serial + i) % 3;
        };
    }

    private LearningMaterial material(Tutor tutor, User student, DemoCurriculum.Topic topic, LocalDateTime time) {
        String content = tutor.subject() + ": " + topic.name() + "\n\n" + topic.theory()
                + "\n\nSavarankiška praktika: " + topic.exercise()
                + "\n\nDažna klaida: " + topic.misconception();
        StoredFile file = storage.storeBytes(FileStorageService.MATERIALS, "demo-konspektas.txt",
                content.getBytes(StandardCharsets.UTF_8), "text/plain");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) { storage.delete(FileStorageService.MATERIALS, file.storedName()); }
            }
        });
        LearningMaterial m = new LearningMaterial(); m.setTutor(tutor.user()); m.setStudent(student);
        m.setTitle(tutor.subject() + ": " + topic.name() + " (demo praktika)"); m.setSubject(tutor.subject());
        m.setDescription("Teorija, sprendimo principas ir savarankiška praktika.");
        m.setOriginalFileName(file.originalName()); m.setStoredFileName(file.storedName());
        m.setContentType(file.contentType()); m.setSizeBytes(file.size()); m.setUploadedAt(time); return save(m);
    }

    private Lesson lesson(Tutor tutor, User student, User buyer, LocalDateTime time, LessonStatus status,
                          PackagePurchase pack, boolean paid, String serial) {
        Lesson l = new Lesson(); l.setTutor(tutor.user()); l.setStudent(student); l.setBookedBy(buyer);
        l.setSubject(tutor.subject()); l.setStartTime(time); l.setEndTime(time.plusHours(1));
        LocalDateTime created = time.minusDays(5);
        if (created.isAfter(LocalDateTime.now().minusDays(1))) { created = LocalDateTime.now().minusDays(1); }
        l.setStatus(status); l.setPrice(tutor.rate()); l.setCreatedAt(created); l.setPackagePurchase(pack);
        if (status == LessonStatus.CANCELLED) { l.setCancellationReason("Mokinys negali dalyvauti suplanuotu laiku."); }
        LocalDateTime paidAt = time.minusDays(3);
        if (paidAt.isAfter(LocalDateTime.now())) { paidAt = LocalDateTime.now(); }
        if (pack == null && paid && status != LessonStatus.CANCELLED) { l.setPaidAt(paidAt); }
        save(l);
        if (pack == null && paid && status != LessonStatus.CANCELLED) {
            payment(buyer, l, null, tutor.rate(), PaymentStatus.SUCCEEDED, paidAt, serial);
        }
        return l;
    }

    private void payment(User buyer, Lesson lesson, PackagePurchase pack, BigDecimal amount,
                         PaymentStatus status, LocalDateTime time, String serial) {
        Payment p = new Payment(); p.setPayer(buyer); p.setLesson(lesson); p.setPackagePurchase(pack);
        p.setAmount(amount); p.setStatus(status); p.setCreatedAt(time); p.setExternalId("MOCK-DEMO11-" + serial); save(p);
    }

    private void note(Tutor tutor, User student, Lesson lesson, DemoCurriculum.Topic topic, int grade) {
        ProgressNote n = new ProgressNote(); n.setTutor(tutor.user()); n.setStudent(student); n.setLesson(lesson);
        n.setTopic(topic.name()); n.setScore(grade); n.setCreatedAt(lesson.getEndTime());
        n.setNote((grade >= 8 ? "Mokinys geba paaiškinti pagrindinį principą ir atlikti pratimą savarankiškai. "
                : "Mokiniui dar reikia pagalbos taikant pagrindinį principą. ") + topic.misconception()
                + " Kitai pamokai: " + topic.exercise()); save(n);
    }

    private void assignment(Tutor tutor, User student, LearningMaterial material, DemoCurriculum.Topic topic,
                            int index, Integer grade, LocalDateTime created, boolean submitted) {
        Assignment a = new Assignment(); a.setTutor(tutor.user()); a.setStudent(student); a.setMaterial(material);
        a.setTitle(topic.name() + ": praktika " + (index + 1)); a.setDescription(topic.exercise() + " Paaiškink sprendimo eigą.");
        a.setCreatedAt(created); a.setDueDate(created.toLocalDate().plusDays(index == 5 ? (student.getId() % 2 == 0 ? 1 : 7) : 5)); save(a);
        if (!submitted) { return; }
        Submission s = new Submission(); s.setAssignment(a); s.setStudent(student); s.setSubmittedAt(created.plusDays(1));
        s.setComment(grade != null && grade >= 8 ? topic.solution() : "Bandžiau pritaikyti konspekte pateiktą principą; dar reikia pasitikrinti rezultatą.");
        if (grade != null) { s.setGrade(grade); s.setGradedAt(created.plusDays(2)); s.setFeedback(topic.misconception()); }
        save(s);
    }

    private void review(Lesson lesson, User author, int rating) {
        Review review = new Review(); review.setLesson(lesson); review.setAuthor(author); review.setRating(rating);
        review.setComment(rating >= 9 ? "Aiškūs paaiškinimai ir naudingi pavyzdžiai." : "Pamoka naudinga, norėčiau daugiau savarankiškos praktikos."); save(review);
    }

    private void complaint(User student, User tutor, User admin, int i) {
        Complaint c = new Complaint(); c.setAuthor(student); c.setReportedUser(tutor); c.setCategory(ComplaintCategory.LESSON);
        c.setSubject("Demonstracinis klausimas dėl pamokos " + (i + 1));
        c.setDescription("Sintetinis testavimo įrašas: prašoma patikslinti pamokos laiko keitimo tvarką.");
        c.setCreatedAt(LocalDateTime.now().minusDays(i + 1));
        if (i % 3 != 0) {
            c.setStatus(i % 3 == 1 ? ComplaintStatus.IN_REVIEW : ComplaintStatus.RESOLVED);
            c.setHandledBy(admin); c.setAdminResponse("Demonstracinis atsakymas: patikrinome pamokos informaciją.");
            c.setUpdatedAt(LocalDateTime.now());
        }
        save(c);
    }
}
