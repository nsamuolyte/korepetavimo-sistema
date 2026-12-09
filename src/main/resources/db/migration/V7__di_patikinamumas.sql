-- Patvari eilė: įrašoma toje pačioje transakcijoje kaip šaltinio pakeitimas.
ALTER TABLE ai_chunks ADD COLUMN source_state VARCHAR(20) NOT NULL DEFAULT 'READY';
CREATE TABLE ai_index_jobs (
    student_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    generation BIGINT NOT NULL DEFAULT 1,
    model_key VARCHAR(250) NOT NULL DEFAULT '',
    state VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','PROCESSING','READY','FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_token UUID,
    lease_until TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ai_index_jobs_due ON ai_index_jobs(state, next_attempt);
CREATE FUNCTION ai_source_changed() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE sid BIGINT;
BEGIN
    -- ID ir savininko keitimas nėra palaikomas: šaltiniai priklauso konkrečiam mokiniui.
    IF TG_OP = 'UPDATE' THEN
        IF OLD.student_id IS DISTINCT FROM NEW.student_id OR OLD.id IS DISTINCT FROM NEW.id THEN
            RAISE EXCEPTION 'AI source identity cannot change';
        END IF;
    END IF;
    IF TG_OP = 'DELETE' THEN sid := OLD.student_id; ELSE sid := NEW.student_id; END IF;
    -- Naudotojo CASCADE trynimo metu naujos užduoties nekurti.
    INSERT INTO ai_index_jobs(student_id) SELECT id FROM users WHERE id=sid
    ON CONFLICT(student_id) DO UPDATE SET generation=ai_index_jobs.generation+1,
        state='PENDING', attempts=0, next_attempt=now(), lease_token=NULL, lease_until=NULL, updated_at=now();
    -- Pasenę fragmentai neturi likti pasiekiami po redagavimo.
    IF TG_OP = 'UPDATE' THEN
        IF TG_TABLE_NAME = 'learning_materials' THEN
            DELETE FROM ai_chunks WHERE material_id = OLD.id;
        ELSE
            DELETE FROM ai_chunks WHERE note_id = OLD.id;
        END IF;
    END IF;
    RETURN NULL;
END;
$$;
CREATE TRIGGER ai_material_changed AFTER INSERT OR UPDATE OR DELETE ON learning_materials
    FOR EACH ROW EXECUTE FUNCTION ai_source_changed();
CREATE TRIGGER ai_note_changed AFTER INSERT OR UPDATE OR DELETE ON progress_notes
    FOR EACH ROW EXECUTE FUNCTION ai_source_changed();
INSERT INTO ai_index_jobs(student_id)
SELECT student_id FROM (SELECT student_id FROM learning_materials UNION SELECT student_id FROM progress_notes) AS existing_sources WHERE true
ON CONFLICT DO NOTHING;
CREATE TABLE ai_usage_limits (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    minute_bucket TIMESTAMPTZ NOT NULL,
    minute_count INTEGER NOT NULL,
    day_bucket DATE NOT NULL,
    day_count INTEGER NOT NULL
);
-- GIN raktažodžių paieškai; vektoriai išlieka kintamos dimensijos, todėl vieno bendro HNSW indekso nėra.
CREATE INDEX ai_chunks_lexical ON ai_chunks USING GIN (to_tsvector('simple', content));
