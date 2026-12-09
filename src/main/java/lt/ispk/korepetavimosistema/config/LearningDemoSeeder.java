package lt.ispk.korepetavimosistema.config;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.model.Lesson;
import lt.ispk.korepetavimosistema.model.LessonStatus;
import lt.ispk.korepetavimosistema.model.ProgressNote;
import lt.ispk.korepetavimosistema.model.Submission;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.repository.AssignmentRepository;
import lt.ispk.korepetavimosistema.repository.LearningMaterialRepository;
import lt.ispk.korepetavimosistema.repository.LessonRepository;
import lt.ispk.korepetavimosistema.repository.ProgressNoteRepository;
import lt.ispk.korepetavimosistema.repository.SubmissionRepository;
import lt.ispk.korepetavimosistema.repository.UserRepository;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import lt.ispk.korepetavimosistema.service.StoredFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 3 sprinto demonstraciniai duomenys: mokymosi medžiaga, užduotys, pateikti darbai
 * ir pažangos įrašai. Vykdoma po {@link DataSeeder} ir tik tada, kai medžiagos dar nėra,
 * todėl veikia ir jau užpildytose duomenų bazėse.
 */
@Component
@Profile("!test")
@Order(2)
public class LearningDemoSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LearningDemoSeeder.class);

    /** Korepetitoriaus ir mokinio poros, kurioms kuriami duomenys (jei turi bendrų pamokų). */
    private static final List<String[]> PAIRS = List.of(
            new String[]{"jonas@demo.lt", "lukas@demo.lt"},
            new String[]{"mantas@demo.lt", "emilija@demo.lt"});

    private final UserRepository userRepository;
    private final LessonRepository lessonRepository;
    private final LearningMaterialRepository materialRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final ProgressNoteRepository noteRepository;
    private final FileStorageService storage;

    public LearningDemoSeeder(UserRepository userRepository,
                              LessonRepository lessonRepository,
                              LearningMaterialRepository materialRepository,
                              AssignmentRepository assignmentRepository,
                              SubmissionRepository submissionRepository,
                              ProgressNoteRepository noteRepository,
                              FileStorageService storage) {
        this.userRepository = userRepository;
        this.lessonRepository = lessonRepository;
        this.materialRepository = materialRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.noteRepository = noteRepository;
        this.storage = storage;
    }

    @Override
    public void run(String... args) {
        if (materialRepository.count() > 0) {
            log.info("Pagrindiniai mokymosi demonstraciniai duomenys jau yra.");
            seedVectorDemo();
            return;
        }
        int seeded = 0;
        for (String[] pair : PAIRS) {
            Optional<User> tutor = userRepository.findByEmail(pair[0]);
            Optional<User> student = userRepository.findByEmail(pair[1]);
            if (tutor.isPresent() && student.isPresent()
                    && lessonRepository.existsByTutorIdAndStudentId(tutor.get().getId(), student.get().getId())) {
                seedPair(tutor.get(), student.get());
                seeded++;
            }
        }
        log.info("Mokymosi demonstraciniai duomenys sukurti {} korepetitoriaus ir mokinio poroms.", seeded);
        seedVectorDemo();
    }

    /** Additive synthetic teaching material, never overwrites uploaded files or grades. */
    private void seedVectorDemo() {
        var tutor = userRepository.findByEmail("jonas@demo.lt");
        var student = userRepository.findByEmail("lukas@demo.lt");
        if (tutor.isEmpty() || student.isEmpty()) { return; }
        var lessons = lessonRepository.findByTutorIdAndStudentIdAndStatusOrderByStartTimeDesc(
                tutor.get().getId(), student.get().getId(), LessonStatus.COMPLETED);
        if (lessons.stream().noneMatch(l -> "Matematika".equals(l.getSubject()))) { return; }
        var existing = materialRepository.findByStudentIdOrderByUploadedAtDesc(student.get().getId());
        String title = "Matematika: vektoriai ir koordinatės (demo)";
        if (existing.stream().anyMatch(m -> m.getTitle().equals(title) && m.getTutor().getId().equals(tutor.get().getId()))) { return; }
        // Only enrich the already seeded demo pair; no content added to ordinary student accounts.
        if (existing.stream().noneMatch(m -> m.getTutor().getId().equals(tutor.get().getId())
                && "konspektas.txt".equals(m.getOriginalFileName()) && "Matematika: teorijos konspektas".equals(m.getTitle()))) { return; }
        material(tutor.get(), student.get(), title, "Vektorių teorija, formulės ir sprendimo pavyzdžiai.",
                "vektoriai-demo.txt", """
                Vektoriai ir koordinatės. Vektorius yra dydis, turintis kryptį ir ilgį (modulį).
                Plokštumoje vektorius užrašomas a = (x; y). Nulinis vektorius yra (0; 0).
                Vektoriaus AB koordinatės gaunamos iš taško B koordinačių atėmus taško A koordinates.
                Jeigu A(1; 2), B(4; 6), tai AB = (4-1; 6-2) = (3; 4).
                Vektoriaus ilgis: |a| = sqrt(x^2 + y^2). Vektoriaus (3; 4) ilgis yra 5.
                Vektoriai sudedami sudedant atitinkamas koordinates: (2; 3) + (4; 1) = (6; 4).
                Atimant vektorius, atimamos atitinkamos koordinatės: (5; 7) - (2; 3) = (3; 4).
                Dauginant iš skaičiaus k, abi koordinatės dauginamos iš k: 2(3; 4) = (6; 8).
                Skaliarinė sandauga: a·b = ax*bx + ay*by. Pavyzdžiui (2; 3)·(4; 1) = 11.
                Du nenuliniai vektoriai yra statmeni, kai jų skaliarinė sandauga lygi nuliui.
                Du nenuliniai vektoriai yra lygiagretūs, kai vienas yra kito skaliarinis kartotinis.
                Dažnos klaidos: nepainioti taško koordinačių su vektoriaus koordinatėmis, nepamiršti kvadratinės šaknies skaičiuojant ilgį ir atimti pradžios tašką iš pabaigos taško.
                Savarankiška praktika: rask AB, kai A(-2; 1), B(3; 5), tada apskaičiuok jo ilgį. Pirmiausia nustatyk abiejų koordinačių skirtumus.
                """, LocalDateTime.now(), "Matematika");
        log.info("Pridėta demonstracinė vektorių mokymosi medžiaga.");
    }

    private void seedPair(User tutor, User student) {
        List<Lesson> completed = lessonRepository.findByTutorIdAndStudentIdAndStatusOrderByStartTimeDesc(
                tutor.getId(), student.getId(), LessonStatus.COMPLETED);
        String subject = completed.isEmpty() ? "Mokomasis dalykas" : completed.get(0).getSubject();
        LocalDateTime now = LocalDateTime.now();

        LearningMaterial theory = material(tutor, student, subject + ": teorijos konspektas",
                "Pagrindinės sąvokos ir pavyzdžiai iš pamokų.", "konspektas.txt",
                "Konspektas – " + subject + "\n\n1. Pagrindinės sąvokos.\n2. Sprendimo pavyzdžiai.\n3. Dažniausios klaidos.\n",
                now.minusDays(12), subject);
        LearningMaterial exercises = material(tutor, student, subject + ": uždavinių rinkinys",
                "Uždaviniai savarankiškam darbui.", "uzdaviniai.txt",
                "Uždavinių rinkinys – " + subject + "\n\n1–5: lengvesni.\n6–10: sudėtingesni.\n",
                now.minusDays(9), subject);

        Assignment graded = assignment(tutor, student, "Uždaviniai 1–5", exercises,
                "Išspręskite pirmus penkis rinkinio uždavinius ir pateikite sprendimus.",
                LocalDate.now().minusDays(4), now.minusDays(9));
        Submission done = submission(graded, student, "Visi penki uždaviniai išspręsti, 4-ame dvejojau dėl ženklo.",
                null, now.minusDays(5));
        done.setGrade(9);
        done.setFeedback("Puikiai! 4 uždavinyje ženklas teisingas – pasitikėk savo sprendimu.");
        done.setGradedAt(now.minusDays(4));
        submissionRepository.save(done);

        Assignment waiting = assignment(tutor, student, "Uždaviniai 6–10", exercises,
                "Išspręskite sudėtingesnius uždavinius. Sprendimus galite pateikti failu.",
                LocalDate.now().plusDays(3), now.minusDays(3));
        StoredFile file = storage.storeBytes(FileStorageService.SUBMISSIONS, "sprendimai.txt",
                "6) ...\n7) ...\n8) ...\n9) ...\n10) ...\n".getBytes(StandardCharsets.UTF_8), "text/plain");
        submission(waiting, student, "Pateikiu sprendimus faile.", file, now.minusDays(1));

        assignment(tutor, student, "Pasiruošimas kontroliniam", theory,
                "Peržiūrėkite konspektą ir parašykite 3 klausimus, kurie dar neaiškūs.",
                LocalDate.now().plusDays(6), now.minusHours(20));

        note(tutor, student, completed.size() > 1 ? completed.get(1) : null, "Pagrindinės sąvokos",
                "Sąvokas supranta gerai, bet skubėdamas daro aritmetinių klaidų. Namuose – 5 pratimai.",
                7, now.minusDays(8));
        note(tutor, student, completed.isEmpty() ? null : completed.get(0), "Uždavinių sprendimas",
                "Didelė pažanga – savarankiškai išsprendė 4 iš 5 uždavinių. Toliau – sudėtingesni uždaviniai.",
                9, now.minusDays(2));
    }

    private LearningMaterial material(User tutor, User student, String title, String description,
                                      String fileName, String content, LocalDateTime uploadedAt, String subject) {
        StoredFile file = storage.storeBytes(FileStorageService.MATERIALS, fileName,
                content.getBytes(StandardCharsets.UTF_8), "text/plain");
        LearningMaterial m = new LearningMaterial();
        m.setTutor(tutor);
        m.setStudent(student);
        m.setTitle(title);
        m.setDescription(description);
        m.setSubject(subject);
        m.setOriginalFileName(file.originalName());
        m.setStoredFileName(file.storedName());
        m.setContentType(file.contentType());
        m.setSizeBytes(file.size());
        m.setUploadedAt(uploadedAt);
        return materialRepository.save(m);
    }

    private Assignment assignment(User tutor, User student, String title, LearningMaterial material,
                                  String description, LocalDate dueDate, LocalDateTime createdAt) {
        Assignment a = new Assignment();
        a.setTutor(tutor);
        a.setStudent(student);
        a.setTitle(title);
        a.setMaterial(material);
        a.setDescription(description);
        a.setDueDate(dueDate);
        a.setCreatedAt(createdAt);
        return assignmentRepository.save(a);
    }

    private Submission submission(Assignment assignment, User student, String comment,
                                  StoredFile file, LocalDateTime submittedAt) {
        Submission s = new Submission();
        s.setAssignment(assignment);
        s.setStudent(student);
        s.setComment(comment);
        if (file != null) {
            s.setOriginalFileName(file.originalName());
            s.setStoredFileName(file.storedName());
            s.setContentType(file.contentType());
            s.setSizeBytes(file.size());
        }
        s.setSubmittedAt(submittedAt);
        return submissionRepository.save(s);
    }

    private void note(User tutor, User student, Lesson lesson, String topic, String text,
                      int score, LocalDateTime createdAt) {
        ProgressNote n = new ProgressNote();
        n.setTutor(tutor);
        n.setStudent(student);
        n.setLesson(lesson);
        n.setTopic(topic);
        n.setNote(text);
        n.setScore(score);
        n.setCreatedAt(createdAt);
        noteRepository.save(n);
    }
}
