# Study Notebook design proposal

**Status:** Product and architecture proposal only. No implementation performed.

## Recommendation

Model a **Study Notebook** as a distinct study-list aggregate with dated list instances linked to a planner date. Each dated instance has ordered study items and immutable completion events (or an equivalent append-only completion history). It should not be a planner child row: study work has topic/item progress and historical completion semantics beyond a calendar block. It should not be a specialized task collection: task status/priority/deadline behavior is not equivalent to multi-item study progress, and duplicating Tasks would create confusing semantics. Planner integration should display and navigate to the dated notebook instance, while planner time blocks remain optional and independent.

## Conceptual relationships

```mermaid
erDiagram
  USER_ACCOUNT ||--o{ STUDY_NOTEBOOK : owns
  STUDY_NOTEBOOK ||--o{ STUDY_NOTEBOOK_DAY : has_dates
  STUDY_NOTEBOOK_DAY ||--o{ STUDY_ITEM : contains
  STUDY_ITEM ||--o{ STUDY_ITEM_COMPLETION : records
  USER_ACCOUNT ||--o{ STUDY_ITEM_COMPLETION : completes
  STUDY_NOTEBOOK_DAY }o--|| PLANNER_DATE : appears_on
```

`PLANNER_DATE` here is the owner's local calendar date, not necessarily a row in the existing scheduled-activity table. Proposed core fields: notebook `id, owner_id, title, created_at, updated_at, archived_at?`; day instance `id, notebook_id, owner_id, local_date, timezone_id, created_at, updated_at`; item `id, day_id, owner_id, title, notes?, position, archived_at?, created_at, updated_at`; completion event `id, item_id, owner_id, completed_at, completed_by, action` (complete/reopen). Unique rules should prevent accidental duplicate day instances according to chosen product policy and enforce owner consistency through service validation and/or schema design.

## Historical behavior

A list attached to a date is a dated snapshot. Editing today's items updates only today's instance. Previous dates remain queryable. Editing/deleting an item after it has completion history should archive it or record an explicit change event; it should not erase historical completion. Reopening an item adds a new event and derives current state from the latest event, or uses a current-state field plus immutable event history. Product must choose whether editing a template affects future dates; recommended: a reusable notebook template may seed future dated instances, but never rewrite prior instances.

## Workflow and planner integration

1. From Daily Planner, user opens “Study list” for the selected owner-local date.
2. If absent, create a dated instance (optionally seeded from a chosen notebook template); adding the first item may create it lazily.
3. Add, reorder, edit, archive, complete, or reopen individual topics.
4. Planner card displays `completed / total` and a progress indicator, with an action to open the list. Empty state offers “Add study topics.”
5. Past dates open read-only by default with explicit edit/reopen actions governed by policy; history navigation shows both completed and incomplete items.
6. Date boundaries use the owner's stored timezone. Persist an ISO local date and timezone identifier; do not reinterpret old study records when the device zone changes.

## API proposal (only after API/auth architecture exists)

- `GET /api/v1/study/notebooks` — owner-scoped notebook summaries.
- `POST /api/v1/study/notebooks` — create named notebook/template.
- `GET /api/v1/study/days?date=YYYY-MM-DD&ownerId=…` — retrieve date instances and items/progress.
- `PUT /api/v1/study/days/{id}` — update date metadata with version precondition.
- `POST /api/v1/study/days/{id}/items` — create item.
- `PATCH /api/v1/study/items/{id}` — edit/reorder/archive item.
- `POST /api/v1/study/items/{id}/completion-events` — complete/reopen with idempotency key.
- `GET /api/v1/study/history?from=…&to=…&ownerId=…` — paginated historical records including incomplete items.

All APIs need explicit bearer auth, owner/action permission checks, stable JSON errors, ISO date/time rules, pagination/version semantics, and idempotency. Reuse the dedicated API architecture; do not add routes to the current web session contract and imply mobile support.

## Storage, permissions, caching, and sync

Every row is account/owner scoped. Cross-owner planner display follows existing delegated-owner permissions but must require an explicit view/edit action; owner IDs from clients are untrusted. Use repository queries that scope by owner, then service checks for notebook/day/item ownership consistency. Audit create/edit/archive/completion actor separately from legacy row creator attribution. Keep current completion state and events transactionally consistent.

Room should cache day snapshot, items, and event/version metadata per account and owner. Offline writes require a durable outbox with operation IDs, server versions, conflict policy, and account-scoped replay; until that exists, show cached data read-only or clearly label pending writes. Sync should preserve tombstones/archive events and never silently replace a newer server version. Notifications are optional future reminders; no reminder is required for initial release.

## Acceptance criteria

- Users can create multiple dated study lists and add several topics to each.
- Each item can be completed and reopened with a retained event history.
- Planner shows accurate progress and navigates to that exact date's list.
- Editing today's list never changes a prior date's saved list/progress.
- Past lists, completed items, and incomplete items remain queryable.
- Account/owner isolation is enforced for list, day, item, event, and planner aggregate APIs.
- Date selection and history are stable across device timezone changes.
- Duplicate retries do not create duplicate items/completion events.
- Conflict and offline states are visible and do not discard user data.
- Tests cover empty lists, date boundaries, history immutability, owner authorization, retries, pagination, and sync conflicts.
