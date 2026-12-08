package lt.ispk.korepetavimosistema.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Mokinio pateiktas užduoties atlikimas ir korepetitoriaus įvertinimas
 * (US-M06 kr. 4–5, US-K07 kr. 1–2, FR-35, FR-36).
 * Vienai užduočiai – vienas pateikimas; iki įvertinimo jį galima pakeisti.
 */
@Entity
@Table(name = "submissions")
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "assignment_id", nullable = false, unique = true)
    private Assignment assignment;

    @ManyToOne(optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(length = 2000)
    private String comment;

    /** Failas neprivalomas – darbą galima pateikti ir tik tekstu. */
    private String originalFileName;

    private String storedFileName;

    @Column(length = 150)
    private String contentType;

    private Long sizeBytes;

    @Column(nullable = false)
    private LocalDateTime submittedAt = LocalDateTime.now();

    /** Korepetitoriaus įvertinimas 1–10; null – dar neįvertinta. */
    private Integer grade;

    @Column(length = 2000)
    private String feedback;

    private LocalDateTime gradedAt;

    public Submission() {
    }

    public boolean isGraded() {
        return grade != null;
    }

    public boolean hasFile() {
        return storedFileName != null;
    }

    public Long getId() {
        return id;
    }

    public Assignment getAssignment() {
        return assignment;
    }

    public void setAssignment(Assignment assignment) {
        this.assignment = assignment;
    }

    public User getStudent() {
        return student;
    }

    public void setStudent(User student) {
        this.student = student;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public String getStoredFileName() {
        return storedFileName;
    }

    public void setStoredFileName(String storedFileName) {
        this.storedFileName = storedFileName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(Long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public Integer getGrade() {
        return grade;
    }

    public void setGrade(Integer grade) {
        this.grade = grade;
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }

    public LocalDateTime getGradedAt() {
        return gradedAt;
    }

    public void setGradedAt(LocalDateTime gradedAt) {
        this.gradedAt = gradedAt;
    }
}
