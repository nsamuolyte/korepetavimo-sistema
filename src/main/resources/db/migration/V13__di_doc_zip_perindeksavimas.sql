-- Only existing DOC and ZIP sources need to be revisited after extraction support changes.
INSERT INTO ai_index_jobs(student_id)
SELECT DISTINCT student_id FROM learning_materials
WHERE lower(original_file_name) LIKE '%.doc' OR lower(original_file_name) LIKE '%.zip'
ON CONFLICT(student_id) DO UPDATE SET generation=ai_index_jobs.generation+1,
    state='PENDING', attempts=0, next_attempt=now(), lease_token=NULL, lease_until=NULL, updated_at=now();
