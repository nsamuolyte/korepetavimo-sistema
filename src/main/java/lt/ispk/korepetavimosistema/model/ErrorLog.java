package lt.ispk.korepetavimosistema.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Sistemos veikimo klaidos įrašas (US-A06, NFR-AP2):
 * klaidos laikas, tipas ir komponentas, kuriame ji įvyko.
 */
@Entity
@Table(name = "error_logs")
public class ErrorLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime occurredAt = LocalDateTime.now();

    /** Klaidos tipas – išimties klasė, pvz. IllegalStateException. */
    @Column(nullable = false)
    private String type;

    /** Komponentas (klasė), kuriame klaida įvyko, pvz. LessonService. */
    @Column(nullable = false)
    private String component;

    /** Tiksli vieta: klasė.metodas:eilutė. */
    private String source;

    @Column(length = 1000)
    private String message;

    private String httpMethod;

    @Column(length = 500)
    private String requestPath;

    /** Prisijungusio naudotojo el. paštas, jei klaida įvyko jo užklausoje. */
    private String username;

    @Column(length = 4000)
    private String stackTrace;

    public ErrorLog() {
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getComponent() {
        return component;
    }

    public void setComponent(String component) {
        this.component = component;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public String getRequestPath() {
        return requestPath;
    }

    public void setRequestPath(String requestPath) {
        this.requestPath = requestPath;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getStackTrace() {
        return stackTrace;
    }

    public void setStackTrace(String stackTrace) {
        this.stackTrace = stackTrace;
    }
}
