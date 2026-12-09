# V9 background embedding timeout fix

Observed on Windows: JDBC authentication, Flyway V1-V10 and Spring Boot startup succeeded; background embeddings timed out after 5 seconds.

Background embedding batches now have a separate configurable timeout (`AI_INDEX_TIMEOUT_SECONDS`, default 60 seconds, clamped to 1-120 seconds). The existing interactive timeout, local chat cap and 5500 ms assistant deadline are preserved. Failed index jobs are already retried by the durable queue; no reset, deletion, migration or re-embedding of successful unchanged sources is required. The cause of the slow Ollama requests has not been confirmed.

Apply the small patch in the existing V9 directory to preserve its local `.env`, database identity and volume. Stop the application first, then `setup.cmd starttest`. The full alternative archive will create a fresh database when unpacked to a new directory.

New JUnit regression: a 1.2-second embedding succeeds in the background but exceeds a 1-second interactive timeout. Added, not executed here.
