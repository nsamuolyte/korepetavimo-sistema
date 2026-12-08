package lt.ispk.korepetavimosistema.repository;

import lt.ispk.korepetavimosistema.model.AdminAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdminActionRepository extends JpaRepository<AdminAction, Long> {

    List<AdminAction> findTop50ByOrderByCreatedAtDesc();
}
