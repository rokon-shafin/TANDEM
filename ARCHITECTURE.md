# TANDEM architecture

TANDEM is a Spring Boot 3.5 modular monolith. Spring MVC controllers serve Thymeleaf pages and accept CSRF-protected form posts. Services hold transactional business rules and ownership checks; Spring Data JPA persists PostgreSQL records; Flyway owns schema evolution. Vanilla JavaScript progressively enhances navigation, themes, time selection, confirmation dialogs, and browser notifications.

```mermaid
flowchart LR
  Browser -->|HTML forms + session| MVC[Spring MVC / Thymeleaf]
  MVC --> Security[Spring Security]
  MVC --> Service[Transactional services]
  Service --> Repository[Spring Data JPA]
  Repository --> PG[(PostgreSQL)]
  Browser --> Static[CSS, JavaScript, PWA assets]
  Static -->|authenticated polling| MVC
```

## Packages and data

- `controller`: HTTP routes, form binding and view models.
- `service`: transactions, authorization and business logic.
- `repository`: JPA queries and fetch plans.
- `model`: JPA entities and domain validation.
- `config` and `security`: authentication, remember-me storage, account status, login throttling, and request authorization.
- `src/main/resources/templates`: server-rendered pages.
- `static/css` and `static/js`: shared appearance, responsive layout and browser enhancements.
- `db/migration`: immutable Flyway history. V1–V12 and V20 already exist; only future additive migrations should be added.

Primary modules include accounts/invitations, dashboard, tasks, goals, calendar, 24-Hour Planner, weekly plan, class routine, habits, focus, time tracking, learning paths, knowledge base, journal, challenges, analytics, achievements, notifications, attachments, reports, and administration/cleanup.

Authorization is enforced by Spring Security and service checks. Tasks, goals, and journal entries support member visibility rules; Master Admin has administrative cleanup and recovery actions. Attachments are stored under `UPLOAD_DIR`; persistent shared hosting requires a durable volume or external storage.

The service worker handles notification clicks only. It does not cache authenticated pages or provide offline assets. Browser notices use authenticated polling, and desktop notifications need browser permission and a running client. The app has a responsive token layer, but full selector-by-selector theme migration and browser visual verification remain outstanding.

## Verification boundaries

The current automated suite has 68 passing tests on a Java 25 bytecode target. Maven tests do not start PostgreSQL or render every page. Repository startup validation, migration execution against a production-like database, role-by-role full-page rendering, browser layout, and client-side interactions remain unverified. See `docs/archive/AUDIT_REPORT.md` and `docs/archive/TEST_REPORT.md`.


## Frontend structure

Thymeleaf pages share navigation fragments and progressive enhancement through same-origin files under `static/js`. The consolidated token and component stylesheet is `static/css/app.css`; see `DESIGN_SYSTEM.md` for current theme behavior and known visual/CSP gaps.

The authenticated `/system` page acts as the settings/admin hub; master administration links remain protected by the `MASTER_ADMIN` role. The shared navigation fragment defines the 11 primary sections; the secondary legacy tools are linked from that hub and keep their original controllers and repositories.
