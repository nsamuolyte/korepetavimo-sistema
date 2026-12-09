# V7 DB authentication fix

Windows run 2026-12-09: 132 application and 24 test Java sources compiled; 126 tests passed, 2 pgvector tests initially skipped; Maven verify passed (PMD and Checkstyle warnings). V1–V9 SQL executed in the previous temporary database. The separate pgvector run failed twice before executing test assertions because PostgreSQL rejected the password.

`setup.cmd dbtest` now starts a disposable pgvector container on a randomly allocated loopback port with fresh credentials, runs migrations and both tests, and removes only that container and its anonymous volume. It does not start or recreate the development Compose stack.

`setup.cmd` and `setup.cmd start*` check actual development DB TCP authentication, not merely pg_isready. The development database may still have the original password from its persistent Docker volume. Restore DB_NAME, DB_USER and DB_PASSWORD from the previous working .env; never delete the volume to repair authentication. Do not send secrets.

No Java, SQL migrations or AI logic changed in this hotfix. Windows script and new container test must be run on the user's machine.
