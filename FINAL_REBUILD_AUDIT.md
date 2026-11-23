# TANDEM rebuild audit status

Updated: 2026-11-23. Status describes actual repository evidence after the latest implementation pass. `DONE` means the requested implementation is present; runtime claims are limited to the verification section.

| # | Requirement | Status | Evidence / remaining work |
|---:|---|---|---|
| 1 | Baseline/routes/templates/DB startup notes | PARTIAL | Routes/templates and prior logs recorded in `docs/REBUILD_NOTES.md`; no isolated PostgreSQL available to run app safely. |
| 2 | Safe demo profile with two roles and sample data | DONE | Demo-only seeder, explicit password guard, idempotence/content tests and docs added. Persistence not DB-tested. |
| 3 | Render every full page for both roles | PARTIAL | Existing MockMvc coverage is not a complete role/template sweep; DB unavailable. |
| 4 | One stylesheet, organized token system, responsive rules | PARTIAL | One linked stylesheet and no remote font request; legacy aliases/colors and mixed breakpoints remain. |
| 5 | Shared full Design D shell, command UI, toasts, skeletons | PARTIAL | Existing shell/nav and shared controls remain; requested topbar command palette, full toast/skeleton architecture and complete shell are not done. |
| 6 | Light/Dark/System with no flash and preferences | PARTIAL | Early theme init/server preference tokens exist; core palettes updated; Gradient remains; browser theme switching unverified and duplicate customizer behavior needs cleanup. |
| 7 | Replace all glyphs with SVG sprite | PARTIAL | Navigation uses local SVG sprite; content glyphs remain. |
| 8 | Accessibility baseline / AA / keyboard | PARTIAL | Landmarks, `lang`, skip link and focus rings exist; exhaustive control/contrast/keyboard review not done. |
| 9 | PWA/head and static-only cache | PARTIAL | Manifest, icons and service worker exist; cache policy/security behavior not browser-tested. |
| 10 | Full data-driven dashboard spec | PARTIAL | Real priorities/goals/habits/KPIs/schedule/feed exist; requested trend/weekly charts, rail and insights are incomplete. |
| 11 | Task list/board, accessible interactions and filters | PARTIAL | List filters, pagination, sorting and status flows exist; keyboard Kanban/drag-drop and AJAX inline status are absent. |
| 12 | Goals/habits/challenges visualizations | PARTIAL | Progress, streaks and leaderboard exist; full rings/grid/milestone timeline not complete. |
| 13 | Calendar/planner/routine visuals and time inputs | PARTIAL | Planner modes/grid/lanes and reusable routine/habit time controls exist; browser testing unavailable and not all time fields are custom controls. |
| 14 | Focus/time/journal/knowledge/learning/capture/shutdown redesign | PARTIAL | Functional modules exist; requested comprehensive redesign/interaction depth is incomplete. |
| 15 | Analytics/achievement/report charts and print | PARTIAL | Existing analytics/CSV/print pages; polished charts/range UI and print visual QA incomplete. |
| 16 | Notifications/settings/admin/auth redesign | PARTIAL | Core flows exist; requested table/menu redesign and comprehensive auth UI not complete. |
| 17 | Command palette and global shortcuts | PARTIAL | Not implemented. |
| 18 | Mobile bottom tabs and 360px usability | PARTIAL | Responsive drawer/rules exist; bottom tabs and actual 360px testing absent. |
| 19 | Disabled login message and saved request | DONE | Existing code/tests cover disabled feedback and return path. |
| 20 | Safe anonymous/authenticated error handling | PARTIAL | Safe shared handling exists; complete error-path matrix not run. |
| 21 | Bean Validation all forms and preserved errors | PARTIAL | Several create flows validate and rerender; coverage is not complete across all form controllers. |
| 22 | Shared confirmation for every destructive action | PARTIAL | Shared confirmation exists; Planner confirmation was converted to shared hook; every destructive flow has not been audited end-to-end. |
| 23 | Cursor notifications/dedupe/no unused websocket | DONE | Cursor polling and cross-tab coordination exist; prior implementation removed unused websocket dependency. Browser not tested. |
| 24 | User loaded once, due-only reminders, N+1 audit | PARTIAL | Performance issues were identified in prior audit; complete fixes/query tests are outstanding. |
| 25 | Bounded privacy-safe activity feed and tests | PARTIAL | Feed is limited; hidden visibility integration tests remain absent. |
| 26 | Stream secure attachments | DONE | Streaming/path checks and authorization exist; live HTTP download tests absent. |
| 27 | Security headers, CSP, rate limits, Flyway PG18 | PARTIAL | Remember key guard/rate limiting/security behavior exists; strict CSP not ready because `th:style` remains; Flyway dependency not upgraded/verified for PG18. |
| 28 | Consistent user timezone/day boundaries | PARTIAL | Account timezone used in several areas; full display/reminder boundary suite remains. |
| 29 | Database-level focus/time mutual exclusion | PARTIAL | Service-level exclusion exists, but race-proof database guard and concurrency test remain. |
| 30 | Other discovered bugs fixed | PARTIAL | Inline page scripts/handlers were externalized; full form/page runtime audit unavailable. |
| 31 | Full automated integration/security suite | PARTIAL | 34 Maven tests pass; listed exhaustive integration matrix does not exist. |
| 32 | Browser screenshots/smokes at requested sizes | SKIPPED | Browser automation unavailable; no screenshots or visual assertions claimed. |
| 33 | Asset performance budget, local fonts | PARTIAL | CSS is 74,897 bytes uncompressed and no external font request; JS budget/gzip and optimized self-hosted font not verified/provided. |
| 34 | README/architecture/checklist/design docs and ignore | PARTIAL | README, architecture, checklist, design-system and audit docs updated; some historical claims remain and `.gitignore` was previously updated. |

## Bugs discovered and fixed in this continuation

- The two stylesheet links loaded overlapping style systems, making ownership of visual rules unclear. Consolidated into one `app.css` and removed the second link/file.
- The base stylesheet contacted Google Fonts at runtime despite the no-external-requests requirement. Removed that import and switched to a system font stack.
- Several pages embedded executable JavaScript and inline event handlers, preventing strict CSP. Moved page behaviors to same-origin deferred scripts and replaced inline handlers with listeners/shared confirmation attributes.
- The planner script depended on Thymeleaf JavaScript inlining. Its date/timezone values now come from server-rendered `data-*` attributes so the script itself can be external.

## Verification evidence

- `mvn -Dmaven.repo.local=/tmp/tandem-m2 test`: **34 tests, 0 failures, 0 errors, 0 skipped**.
- `mvn -Dmaven.repo.local=/tmp/tandem-m2 package`: **BUILD SUCCESS**.
- Static template scan: 29 template files, one linked stylesheet (`/css/app.css`), no executable inline script bodies, and no inline event-handler attributes in the templates scanned.
- `node --check` could not run because Node.js is not installed.
- No PostgreSQL service, browser automation, reference screenshots, or Git repository metadata were available. Migration execution, database query validation, browser rendering/responsiveness, theme visual comparison, and Git commits remain unverified/unavailable. Flyway V1–V10 were not edited in this pass.
