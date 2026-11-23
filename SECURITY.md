# Security

- Spring Security form login uses a server-side session.
- Passwords use BCrypt cost 12; the initial administrator secret is supplied by environment variables.
- Keep CSRF enabled. Thymeleaf forms include CSRF fields through Spring Security integration.
- `/admin/**` requires `MASTER_ADMIN`. Task status writes check the current identity against the task owner. All members may read workspace tasks.
- Registration requires a cryptographically random admin-created invitation with an expiry and use limit.
- Task removal is soft deletion. Invitation creation and task removal write audit rows in the same transaction.
- JPA uses bound parameters and escaped Thymeleaf `th:text` output.
- Session cookies are HttpOnly and SameSite=Lax. Configure Secure cookies and TLS termination in production.

Before public production use, add rate limiting, password reset/change, account activation controls, complete audit events for every admin edit, database-enforced append-only audit permissions, upload security, and authorization integration tests. This early revision is not production-hardened.
