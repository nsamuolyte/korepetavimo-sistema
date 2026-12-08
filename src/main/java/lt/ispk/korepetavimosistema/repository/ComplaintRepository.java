package lt.ispk.korepetavimosistema.repository;

import lt.ispk.korepetavimosistema.model.Complaint;
import lt.ispk.korepetavimosistema.model.ComplaintStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    List<Complaint> findByAuthorIdOrderByCreatedAtDesc(Long authorId);

    List<Complaint> findAllByOrderByCreatedAtDesc();

    List<Complaint> findByStatusOrderByCreatedAtDesc(ComplaintStatus status);

    long countByStatusNot(ComplaintStatus status);
}
