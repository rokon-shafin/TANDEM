# TANDEM recovery audit — workspace and source baseline

**Review date:** 2026-12-18  
**Method:** Static inspection of this workspace only.

## Workspace verification

The initial `pwd` returned `/home/rokon-yeamony-shafin/TANDEM_NEW`. Required paths were verified: `pom.xml` is a file, and `android/` and `src/` are directories. The project root also contains Maven, Gradle wrapper, deployment, architecture, security, and recovery planning documents.

The directory is not a Git repository (`git status --short` returned “fatal: not a git repository”). As a result, no HEAD commit, branch, upstream, staged/unstaged delta, or migration history can be verified from this workspace. Existing documents' branch and commit references are historical claims, not local Git evidence.

## Observed architecture

- Backend/web: Java 25 Maven application, Spring Boot 3.5.16, Spring MVC/Security, Thymeleaf, Spring Data JPA, PostgreSQL and Flyway.
- Android: Kotlin/Jetpack Compose app in `android/app`, Gradle Kotlin DSL, Retrofit/OkHttp, Room, DataStore, WorkManager, and Firebase Messaging dependencies.
- Web assets: server-rendered templates and static CSS/JavaScript under `src/main/resources`.
- Database scripts currently present: V1–V12 plus V20. See [database lineage](RECOVERY_AUDIT_DATABASE.md).
- Android API client declares routes for authentication/device sessions, dashboard, tasks, goals, planner, accountability, and other features. Server compatibility is not established by client declarations alone.

## Build/repository evidence

`pom.xml` declares Java 25 and Spring Boot 3.5.16. Android configuration declares compile SDK 35, min SDK 26, target SDK 35, Java/Kotlin target 17, and a Gradle 9.6.0 wrapper. These are configuration facts only; no compiler or build was invoked.

There are existing historical reports with different test totals and dates (for example, the rebuild audit and implementation checklist record different Maven counts). They should not be combined into a current pass claim. No test suite was executed for this audit.

## Recovery risks

1. **Unverifiable provenance:** lack of `.git` metadata makes source lineage, recent modifications, and correspondence to a deployed artifact unknown.
2. **Historical document drift:** README, security, architecture, mobile roadmap, and later Phase 1 planning material describe different stages. Prefer source evidence for present structure and preserve the date/scope of every prior claim.
3. **Generated artifacts in workspace:** `target/` and `android/.gradle/` are present. They may be stale; do not use them as proof of current source buildability or production identity.
4. **No local runtime evidence:** application startup, database compatibility, authorization behavior, UI rendering, and mobile behavior remain unverified.

## Recovery evidence to capture next

- Trusted commit/source archive identifier and SHA-256 manifest.
- Maven and Android toolchain versions and clean build logs.
- Artifact hashes and dependency/SBOM records for the exact release candidate.
- A current route and migration inventory generated from the trusted source revision.

No source files were changed during this audit.
