package lt.ispk.korepetavimosistema.repository;

import java.util.List;
import lt.ispk.korepetavimosistema.model.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    List<Assignment> findByTutorIdOrderByCreatedAtDesc(Long tutorId);

    List<Assignment> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    List<Assignment> findByMaterialId(Long materialId);
}
