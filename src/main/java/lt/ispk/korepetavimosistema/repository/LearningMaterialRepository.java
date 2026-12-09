package lt.ispk.korepetavimosistema.repository;

import java.util.List;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LearningMaterialRepository extends JpaRepository<LearningMaterial, Long> {

    List<LearningMaterial> findByTutorIdOrderByUploadedAtDesc(Long tutorId);

    List<LearningMaterial> findByStudentIdOrderByUploadedAtDesc(Long studentId);

    /** Visa sistemos mokymosi medžiaga, naujausia viršuje (administratoriaus priežiūrai). */
    List<LearningMaterial> findAllByOrderByUploadedAtDesc();
}
