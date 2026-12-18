# Security controls and operational limits

This document describes the current source implementation, not a production security certification. See `docs/MASTER_BLOCKERS.md` and `docs/MASTER_IMPLEMENTATION_STATUS.md` for open work.

## Implemented controls

- Web authentication uses Spring Security form login and server-side sessions. CSRF remains enabled; Thymeleaf form handling uses Spring Security integration.
- Passwords use BCrypt cost 12. Registration, profile password changes, master-admin bootstrap and demo seeding enforce 12–72 UTF-8 bytes.
- Password changes revoke remember-me rows and expire other registered sessions after the password transaction commits; the current session remains active. A scheduled job removes persistent-login rows older than the configured 30-day remember-me lifetime.
- Login throttling limits account/IP pairs and applies a higher per-IP ceiling over a 15-minute window. Registration throttling separately bounds email/IP pairs, email and IP. These maps are bounded but process-local.
- Registration validates invitation state before checking whether an email is already used; invalid invitation, duplicate email and concurrent unique-key races return the same generic failure.
- Workspace event notifications for tasks, goals and challenges use `MemberDataVisibilityService.mayView` to decide each recipient.
- Registration and login throttles use `HttpServletRequest.getRemoteAddr()`. Production configuration enables framework forwarded-header handling. Production must be placed behind a trusted ingress that strips client-supplied `Forwarded` and `X-Forwarded-*` headers and sets trusted values. Do not expose the app directly until that condition is verified.
- Production profile sets secure, strict-same-site session cookies and expects `TANDEM_REMEMBER_ME_KEY` from the environment. Never commit this key.
- Attachment download protections and escaped Thymeleaf `th:text` rendering are present in existing implementations; attachment upload validation and a complete CSP/header policy still require review.

## Open security work

- Complete module-level owner/member/admin read and write authorization audit.
- Add and regression-test Content Security Policy and remaining security headers without breaking current templates.
- Validate uploaded files using their actual structure and content, including DOCX ZIP, PNG signatures and JPEG boundaries; make filesystem persistence transaction-safe and prevent orphaned files.
- Decide on shared rate-limit storage before multi-instance deployments; current counters are per process and reset on restart.
- Add API bearer-token security only with an approved token/session contract; the existing Android API declarations do not have backend routes.
- Verify trusted proxy behavior, TLS, session settings, backup/restore and production configuration before release.

No production database, external API, deployment target or signing key has been accessed in this recovery work.
