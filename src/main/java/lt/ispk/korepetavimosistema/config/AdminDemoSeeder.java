package lt.ispk.korepetavimosistema.config;

import lt.ispk.korepetavimosistema.model.Complaint;
import lt.ispk.korepetavimosistema.model.ComplaintCategory;
import lt.ispk.korepetavimosistema.model.ComplaintStatus;
import lt.ispk.korepetavimosistema.model.User;
import lt.ispk.korepetavimosistema.repository.ComplaintRepository;
import lt.ispk.korepetavimosistema.repository.UserRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 3 sprinto demonstraciniai skundai (US-A04). Vykdoma po DataSeeder,
 * tik jei demo naudotojai jau yra, o skundų lentelė tuščia.
 */
@Component
@Profile("!test")
public class AdminDemoSeeder {

    private static final int DAYS_AGO_OLD = 5;
    private static final int DAYS_AGO_MID = 3;

    private final ComplaintRepository complaintRepository;
    private final UserRepository userRepository;

    public AdminDemoSeeder(ComplaintRepository complaintRepository,
                           UserRepository userRepository) {
        this.complaintRepository = complaintRepository;
        this.userRepository = userRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        if (complaintRepository.count() > 0) {
            return;
        }
        User admin = userRepository.findByEmail("admin@demo.lt").orElse(null);
        User lukas = userRepository.findByEmail("lukas@demo.lt").orElse(null);
        User ieva = userRepository.findByEmail("ieva@demo.lt").orElse(null);
        User darius = userRepository.findByEmail("darius@demo.lt").orElse(null);
        User tomas = userRepository.findByEmail("tomas@demo.lt").orElse(null);
        if (admin == null || lukas == null || ieva == null || darius == null) {
            return;
        }

        Complaint resolved = complaint(darius, null, ComplaintCategory.PAYMENT,
                "Mokėjimas nuskaitytas, bet paketas neaktyvus",
                "Apmokėjau 5 pamokų paketą, pinigai nuskaityti, tačiau paketas rodomas kaip neaktyvus.",
                DAYS_AGO_OLD);
        resolved.setStatus(ComplaintStatus.RESOLVED);
        resolved.setAdminResponse("Patikrinome mokėjimą – jis buvo nepavykęs, lėšos grąžintos. "
                + "Paketą galite įsigyti iš naujo.");
        resolved.setHandledBy(admin);
        resolved.setUpdatedAt(LocalDateTime.now().minusDays(DAYS_AGO_MID));

        Complaint inReview = complaint(ieva, tomas, ComplaintCategory.LESSON,
                "Korepetitorius vėlavo į pamoką",
                "Pamoka prasidėjo 20 minučių vėliau, tačiau buvo apmokėta visa trukmė.",
                DAYS_AGO_MID);
        inReview.setStatus(ComplaintStatus.IN_REVIEW);
        inReview.setAdminResponse("Susisiekėme su korepetitoriumi, laukiame jo paaiškinimo.");
        inReview.setHandledBy(admin);
        inReview.setUpdatedAt(LocalDateTime.now().minusDays(1));

        Complaint fresh = complaint(lukas, null, ComplaintCategory.TECHNICAL,
                "Neatsidaro pranešimų puslapis telefone",
                "Telefone paspaudus „Pranešimai“, puslapis kraunasi labai ilgai.",
                1);

        complaintRepository.save(resolved);
        complaintRepository.save(inReview);
        complaintRepository.save(fresh);
    }

    private static Complaint complaint(User author, User reported, ComplaintCategory category,
                                       String subject, String description, int daysAgo) {
        Complaint c = new Complaint();
        c.setAuthor(author);
        c.setReportedUser(reported);
        c.setCategory(category);
        c.setSubject(subject);
        c.setDescription(description);
        c.setCreatedAt(LocalDateTime.now().minusDays(daysAgo));
        return c;
    }
}
