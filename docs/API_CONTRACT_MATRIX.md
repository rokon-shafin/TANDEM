# API contract matrix

**Review date:** 2026-12-18  
**Scope:** Android Retrofit declarations in `TandemApi.kt` versus the entire workspace backend Java source under `src/main/java/**`, application resources, security config, and route-related docs. Static review only; no server or external host was contacted.

## Endpoint inventory and result

The complete endpoint-by-endpoint Android inventory (method/path, Retrofit method, request inputs, response type, auth expectation) is in [`API_ARCHITECTURE_INVESTIGATION.md`](API_ARCHITECTURE_INVESTIGATION.md#android-api-endpoint-inventory-and-compatibility). It contains all 74 declarations. Search covered all backend Java packages, not just `controller`: route annotations/mappings were searched across controllers, web, config, security, services and remaining `src/main/java/**`. No `/api/v1` mapping or `@RestController` implementation was found. Related MVC routes are listed and cross-referenced in that report.

| Android endpoint group | Count | Workspace backend match | Compatibility result |
|---|---:|---|---|
| Authentication and dashboard | 8 | No `/api/v1` route | Missing; web form/session login is different |
| Tasks and goals/milestones | 13 | Legacy MVC pages/actions only | Incompatible paths, verbs, request binding, and HTML/redirect responses |
| Planner and routines | 13 | Legacy planner/routine MVC only | No JSON range/owner contract; incompatible method/body/response shapes |
| Habits and focus | 13 | Legacy MVC pages/actions only | Android session DTO/actions differ from form routes |
| Insights, notifications and FCM device tokens | 11 | Analytics/inbox/browser poll only | JSON page/device registration contract absent |
| Settings, access and administration | 9 | Profile/admin MVC forms only | No JSON settings/access/permission DTO contract |
| Accountability/challenges and related features | 7 | Legacy challenge MVC only | API events/respond/cancel contract absent |
| **Total** | **74** | **0 exact `/api/v1` routes found** | **No endpoint can be treated as contract-compatible** |

Counts are grouped from `TandemApi.kt`; use the detailed inventory as the source of exact per-method declarations. Similar web feature names are not exact route matches.

## Auth, authorization, and error behavior

- `ApiClient` adds bearer authorization when a token exists (except login/refresh), sends `X-Request-ID`, and refreshes on 401 through `/api/v1/auth/refresh`. Many writes add `X-Service-Operation-ID`.
- `TokenVault` encrypts token state locally; `AuthenticationFlow` bounds login/bootstrap. Android expects JSON token and typed resource DTOs.
- `SecurityConfig.securityFilterChain` implements Spring form/session authentication, default CSRF, and `anyRequest().authenticated()`. No bearer validator, token issuer/refresh service, API filter chain, or JSON API auth/error entry point was found.
- Web controller methods commonly use `@ModelAttribute`/`@RequestParam`, POST actions, view names, and redirects. `GlobalExceptionHandler` returns HTML error views. Android sends JSON bodies and expects typed DTOs or Retrofit HTTP errors; it does not carry web session cookies/CSRF tokens.
- `X-Service-Operation-ID` has no corresponding backend persistence/handler in the inspected source, so it does not currently establish server-side idempotency.

## Missing endpoints and important distinctions

All 74 `/api/v1` routes are absent from this workspace source search. Related routes include `/tasks`, `/goals`, `/planner`, `/habits`, `/routine`, `/focus`, `/notifications`, `/notifications/poll`, `/profile`, `/admin`, and challenge pages/actions. These routes are legacy web analogues, not compatible implementations. `/notifications/poll` serves browser polling, not Android's paginated notification-center DTO or FCM token registration/revocation. Android's JSON login/refresh/session listing/revocation is not the Spring form-login/session flow.

## Security matcher nuance

`SecurityConfig.securityFilterChain` uses `RequestMappingHandlerMapping.getHandler(request)` in a custom matcher and permits if it returns null, then requires authentication for other routes. Static inspection cannot determine whether an unknown `/api/v1/**` request resolves to a resource handler or null; exact unauthenticated 404/redirect behavior is unverified. There is no implemented API endpoint in the workspace that is demonstrably blocked by this chain.

## Base URL / service boundary

`android/app/build.gradle.kts` resolves `TANDEM_API_BASE_URL` from a Gradle property/environment variable and otherwise uses `https://tandem-8o56.onrender.com/` for debug and release. Backend `application.properties` sets server port and DB URL but no API prefix/base URL. Project search found no gateway/proxy or separate API implementation configuration. Infrastructure outside this checkout could exist; not contacted.

## Contract-level incompatibilities confirmed by source

1. Path namespace and route availability: Android `/api/v1/**` has no exact implementation in source.
2. Authentication: bearer tokens versus web sessions/form login; server token issuance/refresh absent.
3. Request shape: Android JSON DTOs/PUT/PATCH/DELETE versus mostly MVC form binding and POST actions.
4. Response shape: typed Android JSON versus HTML page/redirect and HTML error templates.
5. CSRF: server web defaults retain CSRF; Android's API client sends no CSRF token.
6. Idempotency semantics: client operation-ID header has no handler.
7. DTO equivalence, status codes, pagination/date/enum/null rules, and validation error schema cannot be established because there is no server API contract.

## Recommended corrective architecture (not implemented)

Preserve the browser session/CSRF chain. Add a clearly separate stateless `/api/v1/**` security chain with explicit bearer access/refresh lifecycle, JSON 401/403 handling and rate limiting. Add REST controllers with validated request/response DTOs that call existing services; define owner/module/action checks and stable error/status/pagination rules. Specify durable idempotency or remove the implication from the client. Publish OpenAPI and contract-test all 74 Retrofit endpoints. Make debug/staging/release base URLs explicit and verify the selected service before release. Test auth, refresh, ownership, CSRF coexistence, DTO decoding and representative CRUD using synthetic isolated data.

## Unverified assumptions / human review

- Whether the Render default is intended to be a distinct API deployment outside this workspace.
- Whether external routing supplies `/api/v1` or a gateway.
- Actual deployed DTO/token behavior and status codes.
- Unknown-route behavior under the custom handler matcher.

No source/configuration changes were made.
