package lt.ispk.korepetavimosistema.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Administratoriaus atlikto veiksmo įrašas (US-A05 kr. 5, FR-38).
 */
@Entity
@Table(name = "admin_actions")
public class AdminAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Veiksmą atlikęs administratorius (gali būti nežinomas, pvz. sisteminis veiksmas). */
    @ManyToOne
    @JoinColumn(name = "admin_id")
    private User admin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AdminActionType type;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public AdminAction() {
    }

    public AdminAction(User admin, AdminActionType type, String description) {
        this.admin = admin;
        this.type = type;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public User getAdmin() {
        return admin;
    }

    public AdminActionType getType() {
        return type;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
