# V9 UTF-8 and indexing fix

Apply the combined patch to the existing V9 project directory; stop the app first.
No .env, private key, uploads, Docker data or SQL migrations are changed by the patch.
Run `setup.cmd starttest` (or `setup.cmd startprod`). The CMD code page is set to
65001 before PowerShell starts; PowerShell input/output/native decoding is UTF-8;
Maven and the application JVM use explicit UTF-8 stream encodings; Spring Boot
logging uses UTF-8. Existing log files are not retroactively converted.

The previous background indexing timeout fix is included (60 s by default),
without increasing the 5.5 s interactive deadline. A new complete archive may
initialize its own separate database; use the patch for the existing working DB.

Validation: static inspection and archive integrity checks; Windows console
rendering and the new timeout JUnit test still require a real Windows run.
