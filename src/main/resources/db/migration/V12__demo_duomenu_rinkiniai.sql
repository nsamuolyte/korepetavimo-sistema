-- A transaction marker makes additive demo seeding independent of other users/materials.
-- No data is inserted by this migration.
CREATE TABLE IF NOT EXISTS demo_dataset_markers (
    dataset_id VARCHAR(100) PRIMARY KEY
);
