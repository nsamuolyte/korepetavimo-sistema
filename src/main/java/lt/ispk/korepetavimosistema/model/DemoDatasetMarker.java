package lt.ispk.korepetavimosistema.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Persisted in the same transaction as the synthetic dataset. */
@Entity
@Table(name = "demo_dataset_markers")
public class DemoDatasetMarker {
    @Id
    @Column(name = "dataset_id", length = 100, nullable = false)
    private String datasetId;

    protected DemoDatasetMarker() { }

    public DemoDatasetMarker(String datasetId) {
        this.datasetId = datasetId;
    }
}
