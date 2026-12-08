package lt.ispk.korepetavimosistema.repository;

import java.util.List;
import lt.ispk.korepetavimosistema.model.ProgressNote;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProgressNoteRepository extends JpaRepository<ProgressNote, Long> {

    List<ProgressNote> findByTutorIdOrderByCreatedAtDesc(Long tutorId);

    List<ProgressNote> findByStudentIdOrderByCreatedAtDesc(Long studentId);
}
