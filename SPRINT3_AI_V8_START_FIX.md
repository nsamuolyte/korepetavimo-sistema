# V8 Windows startup fix

Observed: the in-container password check succeeded, but Spring Boot failed with SQLState 28P01. The devtools Maven run reported success despite the application exiting. The precise root cause (e.g. IPv6 localhost or overridden credentials) has not been verified on Windows.

The local setup now explicitly uses the authenticated Docker service credentials, IPv4 published port and identical Flyway/JPA connection settings; runs a Windows-host JDBC probe using the actual packaged driver; launches the executable JAR without devtools. The existing .env, database volume, Groq key and Ollama models are unchanged. No password is passed in command arguments or printed by the new code. Keep the application terminal open. Run `setup.cmd starttest` and open http://127.0.0.1:8080 after the Spring Boot started message. If the JDBC probe fails, share the error line and SQLState, not .env.

The probe runs after packaging (on Start and Setup). `setup.cmd dbtest` is unchanged. Windows/Docker execution has not been performed in the authoring environment.
