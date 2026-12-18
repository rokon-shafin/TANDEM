# Security controls and operational limits

This document describes the current source implementation, not a production security certification. See `docs/MASTER_BLOCKERS.md` and `docs/MASTER_IMPLEMENTATION_STATUS.md` for open work.

## Implemented controls

- Web authentication uses Spring Security form login and server-side sessions. CSRF remains enabled; Thymeleaf form handling uses Spring Security integration.
- Passwords use BCrypt cost 12. Registration, profile password changes, master-admin bootstrap and demo seeding enforce 12–72 UTF-8 bytes.
- Password changes revoke remember-me rows and expire other registered sessions after the password transaction commits; the current session remains active. A scheduled job removes persistent-login rows older than the configured 30-day remember-me lifetime.
- Login throttling limits account/IP pairs and applies a higher per-IP ceiling over a 15-minute window. Registration throttling separately bounds email/IP pairs, email and IP. These maps are bounded but process-local.
- Registration validates invitation state before checking whether an email is already used; invalid invitation, duplicate email and concurrent unique-key races return the same generic failure.
- Invitation revocation audit records describe the action without writing the invitation secret.
- Workspace event notifications for tasks, goals and challenges use `MemberDataVisibilityService.mayView` to decide each recipient.
- Goal progress and milestone writes are limited to the owner and Master Admin. Task references created through focus sessions, time tracking, weekly plans, knowledge items and learning paths are checked against the actual task owner and explicit TASKS visibility. Challenge visibility also uses the module permission service.
- Responses carry a Content Security Policy (`script-src 'self'`, no objects, no framing, same-origin forms/resources), `strict-origin-when-cross-origin` referrer policy and a restrictive Permissions Policy. Inline scripts and event-handler attributes were removed from the inspected templates. Dynamic progress styles still require `style-src-attr 'unsafe-inline'`.
- Attachment upload validation checks PDF header/EOF markers, the complete PNG signature, JPEG start/end markers and DOCX ZIP entries plus safe, well-formed package XML and the main-document relationship. Stored MIME is derived from validated extension/content, not the multipart header. DOCX expansion and entry counts are bounded.
- Attachment file creation is cleaned up if the database transaction rolls back; file deletion runs after the soft-delete transaction commits. Cleanup failures are logged and may leave an orphaned file for operational cleanup.
- Registration and login throttles use `HttpServletRequest.getRemoteAddr()`. Production configuration enables framework forwarded-header handling. Production must be placed behind a trusted ingress that strips client-supplied `Forwarded` and `X-Forwarded-*` headers and sets trusted values. Do not expose the app directly until that condition is verified.
- Production profile sets secure, strict-same-site session cookies and expects `TANDEM_REMEMBER_ME_KEY` from the environment. Never commit this key.
- Attachment download protections and escaped Thymeleaf `th:text` rendering are present in existing implementations. Browser-level verification of CSP behavior remains outstanding.

## Open security work

- Complete module-level owner/member/admin read and write authorization audit.
- Review the CSP in real browser flows and remove the remaining inline style-attribute allowance when the dynamic chart/progress styles are moved to safe classes or external styling.
- Add a reconciliation process for orphaned attachments if filesystem cleanup fails after a committed soft delete.
- Decide on shared rate-limit storage before multi-instance deployments; current counters are per process and reset on restart.
- Add API bearer-token security only with an approved token/session contract; the existing Android API declarations do not have backend routes.
- Verify trusted proxy behavior, TLS, session settings, backup/restore and production configuration before release.

No production database, external API, deployment target or signing key has been accessed in this recovery work.
