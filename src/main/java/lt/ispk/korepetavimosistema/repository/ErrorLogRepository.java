package lt.ispk.korepetavimosistema.repository;

import lt.ispk.korepetavimosistema.model.ErrorLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface ErrorLogRepository extends JpaRepository<ErrorLog, Long> {

    List<ErrorLog> findTop100ByOrderByOccurredAtDesc();

    List<ErrorLog> findTop100ByTypeOrderByOccurredAtDesc(String type);

    long countByOccurredAtAfter(LocalDateTime time);

    @Query("SELECT DISTINCT e.type FROM ErrorLog e ORDER BY e.type")
    List<String> findDistinctTypes();
}
