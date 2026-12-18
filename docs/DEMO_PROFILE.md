# Demo profile

The `demo` Spring profile seeds a fresh disposable PostgreSQL database with two accounts and sample tasks, goals, habits, journal entries, a challenge, scheduled activities, class routines, and active focus sessions. The seeder is idempotent: if either reserved demo email already exists, it does not modify or duplicate data. It does not delete records.

Never run the profile against production or a database containing user data. Create a separate database first, for example `tandem_demo`, and point `DATABASE_URL` at that database.

```bash
export SPRING_PROFILES_ACTIVE=demo
export DATABASE_URL=jdbc:postgresql://localhost:5432/tandem_demo
export DATABASE_USERNAME=tandem
export DATABASE_PASSWORD='your-demo-database-password'
export TANDEM_DEMO_PASSWORD='a-unique-demo-login-password-at-least-12-characters'
export TANDEM_REMEMBER_ME_KEY="$(openssl rand -base64 48)"
PORT=8081 UPLOAD_DIR="$HOME/tandem-demo-uploads" mvn spring-boot:run
```

Both demo accounts use the value of `TANDEM_DEMO_PASSWORD`:

- `admin@tandem.demo` — Master Admin
- `member@tandem.demo` — regular member

The demo profile itself is not activated by default. The remember-me key guard requires a non-default key because `demo` is not the explicit `dev` profile. Do not use the demo password or demo data in a deployed environment.
