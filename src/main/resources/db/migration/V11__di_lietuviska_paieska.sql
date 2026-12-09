-- Lithuanian accent-folded prefix lookup. All lookups still restrict student, model, and subject.
CREATE FUNCTION ai_lexical_vector(input_text text) RETURNS tsvector
LANGUAGE sql IMMUTABLE PARALLEL SAFE AS $$
    SELECT to_tsvector('simple'::regconfig, translate(lower(coalesce(input_text,'')),
        'ąčęėįšųūž', 'aceeisuuz'));
$$;
CREATE INDEX ai_chunks_lexical_lt ON ai_chunks USING GIN (ai_lexical_vector(content));
ALTER TABLE learning_materials ADD COLUMN subject VARCHAR(150);
