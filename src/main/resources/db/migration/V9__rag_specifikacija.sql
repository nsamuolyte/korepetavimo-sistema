-- V9: no edits to migrations V1-V8. Subject is text in the existing domain model.
ALTER TABLE ai_chunks ADD COLUMN tutor_id BIGINT;
ALTER TABLE ai_chunks ADD COLUMN lesson_id BIGINT;
ALTER TABLE ai_chunks ADD COLUMN subject VARCHAR(255);
ALTER TABLE ai_chunks ADD COLUMN lesson_date TIMESTAMP;
ALTER TABLE ai_chunks ADD COLUMN source_type VARCHAR(16);
CREATE INDEX ai_chunks_student_subject ON ai_chunks(student_id, model_key, subject);
-- Partial expression index preserves support for legacy non-1536-dimensional vectors.
CREATE INDEX ai_chunks_hnsw_1536 ON ai_chunks USING hnsw ((embedding::vector(1536)) vector_cosine_ops)
WHERE vector_dims(embedding)=1536 AND source_state='READY';
CREATE TABLE rag_query_log (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    chat_provider VARCHAR(40) NOT NULL,
    chat_model VARCHAR(100) NOT NULL,
    embedding_model VARCHAR(100) NOT NULL,
    latency_ms BIGINT NOT NULL,
    retrieval_ms BIGINT NOT NULL,
    embedding_ms BIGINT NOT NULL,
    cache_hit BOOLEAN NOT NULL,
    generation_ms BIGINT NOT NULL,
    retrieved_chunks INTEGER NOT NULL,
    context_tokens INTEGER NOT NULL,
    input_tokens_estimate INTEGER NOT NULL,
    output_tokens_estimate INTEGER NOT NULL,
    citation_count INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    retrieved_source_keys TEXT NOT NULL DEFAULT ''
);
CREATE INDEX rag_query_log_created ON rag_query_log(created_at);

-- Refresh note metadata when its real lesson subject/date changes.
CREATE FUNCTION ai_lesson_metadata_changed() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.subject IS DISTINCT FROM NEW.subject OR OLD.start_time IS DISTINCT FROM NEW.start_time THEN
        UPDATE progress_notes SET lesson_id=lesson_id WHERE lesson_id=NEW.id;
    END IF;
    RETURN NULL;
END;
$$;
CREATE TRIGGER ai_lesson_metadata_changed AFTER UPDATE OF subject,start_time ON lessons
    FOR EACH ROW EXECUTE FUNCTION ai_lesson_metadata_changed();
