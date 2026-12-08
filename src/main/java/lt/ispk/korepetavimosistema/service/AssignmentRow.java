package lt.ispk.korepetavimosistema.service;

import java.time.LocalDate;
import lt.ispk.korepetavimosistema.model.Assignment;
import lt.ispk.korepetavimosistema.model.Submission;

/**
 * Užduotis kartu su jos pateikimu – sąrašams ir būsenos ženkleliams
 * („Laukia pateikimo“, „Pateikta“, „Įvertinta“; US-T05 kr. 3).
 */
public class AssignmentRow {

    private final Assignment assignment;
    private final Submission submission;

    public AssignmentRow(Assignment assignment, Submission submission) {
        this.assignment = assignment;
        this.submission = submission;
    }

    public Assignment getAssignment() {
        return assignment;
    }

    public Submission getSubmission() {
        return submission;
    }

    public boolean isSubmitted() {
        return submission != null;
    }

    public boolean isGraded() {
        return submission != null && submission.isGraded();
    }

    /** Terminas praėjęs, o darbas dar nepateiktas. */
    public boolean isOverdue() {
        return submission == null
                && assignment.getDueDate() != null
                && assignment.getDueDate().isBefore(LocalDate.now());
    }

    public String getStatusLabel() {
        if (isGraded()) {
            return "Įvertinta: " + submission.getGrade() + "/10";
        }
        if (isSubmitted()) {
            return "Pateikta, laukia įvertinimo";
        }
        return isOverdue() ? "Vėluojama pateikti" : "Laukia pateikimo";
    }

    /** Bootstrap ženklelio klasė pagal būseną. */
    public String getStatusCss() {
        if (isGraded()) {
            return "bg-success";
        }
        if (isSubmitted()) {
            return "bg-primary";
        }
        return isOverdue() ? "bg-danger" : "bg-warning";
    }
}
