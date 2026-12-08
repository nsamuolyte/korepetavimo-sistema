package lt.ispk.korepetavimosistema.model;

import jakarta.persistence.*;

import lt.ispk.korepetavimosistema.util.LtFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Mokėjimas už pamokų paketą arba atskirai rezervuotą pamoką (US-M09, US-T08, FR-24–FR-26).
 * Kortelės duomenys nesaugomi (NFR-A5) – saugomas tik išorinės sistemos ID.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "payer_id", nullable = false)
    private User payer;

    /** Apmokamas paketo pirkimas (jei mokama už paketą). */
    @ManyToOne
    @JoinColumn(name = "package_purchase_id")
    private PackagePurchase packagePurchase;

    /** Apmokama pamoka (jei mokama už atskirai rezervuotą pamoką). */
    @ManyToOne
    @JoinColumn(name = "lesson_id")
    private Lesson lesson;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status = PaymentStatus.PENDING;

    /** Išorinės mokėjimų sistemos transakcijos identifikatorius. */
    private String externalId;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Payment() {
    }

    public Long getId() {
        return id;
    }

    public User getPayer() {
        return payer;
    }

    public void setPayer(User payer) {
        this.payer = payer;
    }

    public PackagePurchase getPackagePurchase() {
        return packagePurchase;
    }

    public void setPackagePurchase(PackagePurchase packagePurchase) {
        this.packagePurchase = packagePurchase;
    }

    public Lesson getLesson() {
        return lesson;
    }

    public void setLesson(Lesson lesson) {
        this.lesson = lesson;
    }

    /** Mokėjimo paskirtis, rodoma istorijoje ir mokėjimo lange. */
    public String getPurpose() {
        if (lesson != null) {
            return "Pamoka: " + lesson.getSubject() + ", "
                    + LtFormat.dateTime(lesson.getStartTime())
                    + " (" + lesson.getStudent().getFirstName() + ")";
        }
        if (packagePurchase != null) {
            return packagePurchase.getLessonPackage().getName()
                    + " (" + packagePurchase.getStudent().getFirstName() + ")";
        }
        return "Mokėjimas";
    }

    /** Korepetitorius, kuriam skirtas mokėjimas. */
    public User getTutor() {
        if (lesson != null) {
            return lesson.getTutor();
        }
        return packagePurchase == null ? null : packagePurchase.getLessonPackage().getTutor();
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }

    public String getExternalId() {
        return externalId;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
