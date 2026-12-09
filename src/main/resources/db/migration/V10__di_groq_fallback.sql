-- Keep old vectors/indexes for backwards-compatible configuration; model_key isolates generations.
CREATE INDEX ai_chunks_hnsw_1024 ON ai_chunks USING hnsw ((embedding::vector(1024)) vector_cosine_ops)
WHERE vector_dims(embedding)=1024 AND source_state='READY';
ALTER TABLE rag_query_log ADD COLUMN fallback_used BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE rag_query_log ADD COLUMN lexical_fallback BOOLEAN NOT NULL DEFAULT FALSE;
