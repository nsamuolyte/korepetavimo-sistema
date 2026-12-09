# V10 RAG repair (on top of V9 UTF-8)

- Existing databases and V1–V10 migrations are preserved. Flyway V11 adds an optional material subject field and a normalized Lithuanian full-text GIN index.
- Query embedding in TEST/PROD is allowed up to 2.5 seconds by default (bounded by the original 5.5 second assistant deadline). A separate query worker pool reduces interference from local chat calls; the local attempt reserves up to 2 seconds for cloud fallback. Indexing still uses its separate 60-second default.
- Startup attempts a synthetic Ollama embedding warmup; failure does not stop the base application. No real student content is used for warmup.
- Lithuanian accent folding and conservative suffix/prefix search apply to both hybrid and degraded retrieval, keeping student, model generation and subject filters. This is a lightweight heuristic, not general typo correction or a linguistic stemmer. Sources are still mandatory and missing-source answers are not invented.
- Tutors can optionally specify/edit the subject of a material. Existing unlabeled files remain available under all materials. The existing demo Lukas/Jonas math pair gets an actual vector tutorial with formulas and examples; no grades are added or changed. The seed checks for its title and original demo material, so it may recreate the demo tutorial if the tutor deletes it while the original demo material remains.
- No changes to Groq key, existing .env, Docker identity, databases, uploads, previous migrations, or user access in the incremental ZIP. Full archive is private, inherits the prior local key/config and should not be published.

## Validation

Java syntax parser: 158 files. Standalone Java smoke: 29/29. Python eval tests: 3/3. Added unit and PostgreSQL regression checks for the exact Lithuanian query and isolation. Full Java 27 Maven compilation, PMD, Flyway V11, PostgreSQL and real Ollama/Groq requests must still be verified on Windows; the build host lacks those runtimes. The 6-second performance criterion is not established by this change.

## Existing V9 install

Stop application; extract incremental archive into the existing project root; do not replace .env; run setup.cmd starttest. Flyway applies V11 and demo seeding runs on startup. Open /learning/assistant as demo student, wait until indexing is ready, select Matematika and ask about vectors. For automated checks, stop the app and run setup.cmd. If query embedding is still unavailable, capture the provider warning and ollama ps output without secrets.
