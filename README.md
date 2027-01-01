# TANDEM

TANDEM is a shared productivity and accountability app built with Java, Spring Boot, Thymeleaf and PostgreSQL. It includes invitation-based accounts, a shared dashboard, tasks and goals with histories, calendar, analytics, focus sessions, journal, challenges, notifications, achievements, attachments, CSV exports and administration. See [IMPLEMENTATION_CHECKLIST.md](IMPLEMENTATION_CHECKLIST.md) for implemented areas and known gaps.

## Requirements

Java 25, Maven 3.6.3+, and PostgreSQL 14+. The project compiles for Java 25.

## Local setup

Create a PostgreSQL role and database:

```sql
CREATE USER tandem WITH PASSWORD 'choose-a-local-password';
CREATE DATABASE tandem OWNER tandem;
```

Set environment variables (see `.env.example`; never commit secrets):

```bash
export DATABASE_URL=jdbc:postgresql://localhost:5432/tandem
export DATABASE_USERNAME=tandem
export DATABASE_PASSWORD='choose-a-local-password'
export TANDEM_ADMIN_EMAIL='you@example.com'
export TANDEM_ADMIN_PASSWORD='a-long-unique-password'
export SPRING_PROFILES_ACTIVE=dev
export TANDEM_REMEMBER_ME_KEY='tandem-local-development-key-change-before-deployment'
```

Set `UPLOAD_DIR` to a persistent directory for attachments (default: `./uploads`). Run `mvn spring-boot:run`, open <http://localhost:8080>, sign in as the initialized admin, then generate an invitation in Administration for another member. Flyway applies schema changes and Hibernate validates the schema. Use `mvn test` and `mvn package` for checks/build.

## Demo data

A demo-only profile seeds a fresh disposable PostgreSQL database for UI review. Follow [docs/DEMO_PROFILE.md](docs/DEMO_PROFILE.md); never point it at production or user data.

## Pages available

Pages include `/login`, `/register`, `/` dashboard, `/capture`, `/tasks`, `/goals`, `/calendar`, `/planner`, `/weekly`, `/routine`, `/habits`, `/focus`, `/time`, `/learn`, `/knowledge`, `/journal`, `/challenges`, `/notifications`, `/achievements`, `/analytics`, `/reports`, `/profile`, `/appearance`, `/admin`, and `/admin/cleanup`. Writes use authenticated sessions and CSRF protection. Admin initialization is idempotent and never changes an existing account password.

Master Admin invitation creation includes a per-module access checklist. New members inherit those selections, and Administration lets Master Admin change a regular member's modules later. Restricted modules are hidden from navigation and blocked on direct authenticated URLs. Existing users retain full feature access after the additive Flyway migration. The Class Routine page presents separate Monday–Sunday weekly charts for both members.

Class Routine uses separate weekly load charts for each member. Times throughout the interface use 12-hour AM/PM display and selection, while form submissions keep the existing `HH:mm` format.

Run `mvn test` and `mvn package` before deployment. CI runs the complete backend and Android suites. See [release readiness](docs/RELEASE_READINESS.md) for current setup requirements, migration constraints, and release limitations.

## Limitations

Some requested areas remain partial: password reset delivery, WebSocket delivery (browser notices use periodic authenticated polling), Excel export, comprehensive per-user scoring, milestone achievement types, expanded goal/admin recovery controls, cloud attachment storage, and broad browser/integration testing. The service worker only handles notification clicks; it does not cache offline assets or authenticated HTML. See the checklist and latest audit/test reports for verification limits. Use HTTPS and durable storage in production; filesystem attachments default to local disk. The checked-in remember-me key is for the explicit `dev` profile only; use a unique high-entropy `TANDEM_REMEMBER_ME_KEY` outside `dev`.


See [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) for the current tokens, theme behavior, component reuse, and visual verification gaps.


The sidebar exposes 11 primary sections. Secondary workspace tools remain available from **System Management** at `/system`; removing a module from the main navigation does not remove its stored data. See [RESTRUCTURING_REPORT.md](RESTRUCTURING_REPORT.md) for the current implementation and verification status.

On a phone, open TANDEM in Chrome on Android or Safari on iPhone and use the browser menu/share sheet to **Install app** or **Add to Home Screen**. The installed PWA opens without browser chrome and uses the responsive phone layout; a browser extension itself is desktop-only. Installation requires serving TANDEM from HTTPS (localhost is also trusted for local development).
