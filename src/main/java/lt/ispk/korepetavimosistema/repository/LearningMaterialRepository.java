package lt.ispk.korepetavimosistema.repository;

import java.util.List;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface LearningMaterialRepository extends JpaRepository<LearningMaterial, Long> {

    @Query("""
            select m from LearningMaterial m join m.tutor t join m.student s
            where :q = '' or locate(:q, lower(concat(t.firstName, ' ', t.lastName))) > 0
              or locate(:q, lower(concat(s.firstName, ' ', s.lastName))) > 0
              or locate(:q, lower(t.email)) > 0 or locate(:q, lower(s.email)) > 0
              or locate(:q, lower(m.title)) > 0 or locate(:q, lower(m.originalFileName)) > 0
              or locate(:q, lower(coalesce(m.subject, ''))) > 0
            """)
    Page<LearningMaterial> searchForModeration(@Param("q") String query, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from LearningMaterial m where m.id = :id")
    Optional<LearningMaterial> lockForRemoval(@Param("id") Long id);

    List<LearningMaterial> findByTutorIdOrderByUploadedAtDesc(Long tutorId);

    List<LearningMaterial> findByStudentIdOrderByUploadedAtDesc(Long studentId);

    /** Visa sistemos mokymosi medžiaga, naujausia viršuje (administratoriaus priežiūrai). */
    List<LearningMaterial> findAllByOrderByUploadedAtDesc();
}
