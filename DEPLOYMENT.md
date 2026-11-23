# Deployment

Build with Java 21 or newer using `mvn clean package` and run `java -jar target/tandem-0.1.0-SNAPSHOT.jar`. Configure `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `TANDEM_ADMIN_EMAIL`, `TANDEM_ADMIN_PASSWORD`, `APP_TIME_ZONE`, and a unique high-entropy `TANDEM_REMEMBER_ME_KEY` as platform secrets. Never use the checked-in development key in production. Set `SPRING_PROFILES_ACTIVE=prod`; the local fallback key is allowed only when the sole active profile is `dev`. Use a PostgreSQL JDBC URL. Flyway migrates on startup.

Use managed PostgreSQL, HTTPS at the public ingress, restricted database networking, secret storage, durable storage mounted at `UPLOAD_DIR`, and verified backups. Attachment files are stored on the configured filesystem and are not automatically replicated with the database. Configure secure session cookies in a production profile before going public. Deploy code and review migration/startup logs.

Environment-specific values: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `TANDEM_ADMIN_EMAIL`, `TANDEM_ADMIN_PASSWORD`, `APP_TIME_ZONE`, and `UPLOAD_DIR`. The implementation verification used an isolated temporary PostgreSQL instance because the system PostgreSQL cluster was unavailable under the authoring container's process restrictions. Do not point production at that temporary instance.
