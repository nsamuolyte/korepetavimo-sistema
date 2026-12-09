package lt.ispk.korepetavimosistema.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lt.ispk.korepetavimosistema.model.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    Optional<Submission> findByAssignmentId(Long assignmentId);

    List<Submission> findByAssignmentIdIn(Collection<Long> assignmentIds);

    List<Submission> findByAssignmentStudentIdAndStudentId(Long assignmentStudentId, Long studentId);

    /** Mokinio įvertinti darbai, naujausi viršuje (US-M07, US-T06). */
    List<Submission> findByAssignmentStudentIdAndGradeIsNotNullOrderByGradedAtDesc(Long studentId);
}
