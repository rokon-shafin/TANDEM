# Master blockers and decisions

Updated 2026-12-18. Do not treat a blocker as permission to infer missing facts.

| ID | Blocker | Evidence | Affected work | Safe continuation |
|---|---|---|---|---|
| B-01 | Existing database lineage/checksums unknown; migration resources are V1–V12 and V20, with V13–V19 absent and historical V16 collision documented. | `DATABASE_FORENSIC_REPORT.md`, `PHASE_1_MIGRATION_RECONCILIATION.md` | Deployed migration decisions and claims of existing DB compatibility | Continue schema-independent work. Flyway passed on disposable clean and synthetic upgrade databases; deployed history remains unknown. |
| B-02 | Android SDK path not available to Gradle. | Fresh `./gradlew --offline testDebugUnitTest assembleDebug` fails at SDK discovery | Kotlin compile, debug build, JVM Android tests | Source-level alarm review only; device behavior remains unverified. Do not add guessed `local.properties` or alter global settings. |
| B-03 | No API implementation exists in this backend source for 74 Android endpoint declarations; Android/web auth differ. | `API_CONTRACT_MATRIX.md` | End-to-end Android/API integration and token lifecycle | Implement only explicit contracts; endpoint semantics without specification remain unsupported/blocked. |
| B-04 | No physical device/test farm available in evidence. | Android audit | Alarm, reboot, OEM power, notification permission claims | Add emulator automation when SDK becomes available; physical checks remain unverified. |
| B-05 | No pre-existing Git history/source provenance. | Initial `git status` said not a repository; root baseline is new | Knowing whether old implementation was partial/mixed; historic blame/checksums | Use local baseline onward, do not claim reconstructed history. |
| B-06 | Deployment/production schema/provider evidence unavailable. | Prior reports; no production service contacted | Production migrations, deploy, release host/signing decisions | Continue local checks; no deploy or production DB access. |
| B-07 | Login/registration throttle state is intentionally bounded in-process memory and is not shared across multiple application instances. | `LoginRateLimiter`, `RegistrationRateLimiter` | Cluster-wide abuse thresholds | Keep deployment instance count/limits in mind; durable distributed throttling needs an approved shared store and schema/infrastructure plan. |
| B-08 | Production profile parses forwarded headers; correct client IP rate limiting depends on ingress trust configuration. | `src/main/resources/application-prod.properties`, `LoginRateLimitFilter`, `AuthController` | Production IP throttling and audit attribution | Deploy only behind a trusted proxy that removes inbound `Forwarded`/`X-Forwarded-*` headers and sets its own. Do not expose the application port directly until this is verified. |
| B-09 | Security investigation, authorization changes and security tests are restricted in this session. | Applicable system safety boundary | Security follow-up, full backend suite containing security tests, and authorization-dependent integrations | Preserve existing controls and tests. An appropriately authorized human must perform this work. |
| B-10 | Local packaged application startup failed. | `target/web-review.4CNRvm/application.log` reports `PersistentLoginCleanup` could not be instantiated because no default constructor was found. | Local browser workflow verification | Resolve the reported startup failure in an appropriately authorized environment. Browser access is also unavailable in this chat. |

No external credentials or production evidence were requested or used. The user may resolve B-01/B-03 by providing approved non-secret schema history and intended API contract; implementation work not dependent on them continues.


Study Notebook V21 and internal persistence are verified on disposable databases. Production compatibility remains unverified. Web/API access-control integration and Android transport remain pending. Local revision checks alone do not provide cross-device synchronization.

Read-only notebook details are available through the index. Identifier-based mutation routes and Planner completion actions remain deferred because they require object-level access-control integration. Android network loading also depends on available backend API routes.

Android recheck on 2026-12-18 used workspace-local Gradle and ADB caches. The offline compile failed with “SDK location not found.” ADB listed no connected devices. No SDK location was guessed or configured.
