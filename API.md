# HTTP routes

The current UI uses Thymeleaf forms; there is no JSON API yet.

| Method | Route | Access | Behavior |
|---|---|---|---|
| GET/POST | `/login` | public | Sign in |
| GET/POST | `/register` | public + valid invitation | Create regular user |
| GET | `/` | authenticated | Shared dashboard |
| GET/POST | `/tasks` | authenticated | View shared tasks / create own |
| POST | `/tasks/{id}/status` | owner or Master Admin | Change status |
| POST | `/tasks/{id}/delete` | Master Admin | Soft delete and audit |
| GET/POST | `/goals` | authenticated | View / create own goal |
| POST | `/goals/{id}/progress` | owner, shared member, or admin | Update progress |
| GET | `/admin` | Master Admin | Accounts, invitations, audit history |
| POST | `/admin/invitations` | Master Admin | Create seven-day invitation |
| POST | `/logout` | authenticated | Invalidate session |

All POSTs require CSRF. Any future mobile API should use explicit DTOs and preserve server-side authorization.
