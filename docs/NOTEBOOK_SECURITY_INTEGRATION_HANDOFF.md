# Study Notebook integration handoff

## Outstanding web handlers

The existing `GET /study` index displays dated pages and completion history. `POST /study` creates a notebook. Detail anchors on the index are read-only.

The remaining handlers need to support notebook rename, archive and restore; dated-page creation, archive and restore; and topic creation, editing, ordering, archive, completion and reopening. Preserve the selected date and return validation or revision-conflict feedback without discarding the user's input.

## Planner actions

Planner cards already display dated topics and link to the index. Completion and reopening actions remain outstanding. Use the page revision and a stable operation ID for each submitted transition. Recalculate the card from the same page summary after a successful change. Preserve history when reopening.

## Backend API contracts

Provide operations for notebook listing and lifecycle, dated pages, topic edits and ordering, transitions, history and date-specific planner cards. The existing `StudyPayloads` records define response and command shapes. `StudyNotebookService` provides the transactional operations, revision checks and completion history. `StudyPlannerCard` and `StudyPageSummary` provide the shared progress representation.

## Android integration

Connect the existing `StudyNotebookModels`, `StudyNotebookSupport`, `StudyNotebookScreen` and Planner card presentation to real backend responses through the existing client and repository infrastructure. Populate and refresh the presentation state from those responses. Preserve pending or conflict state and retained content on failures. No live notebook loader is currently connected.

## Authorized integration and verification

An authorized developer must complete the access-control integration for identifier-based operations and the authenticated API, including the existing account-scoped Android transport requirements. This work was deferred in this session. No access-control changes or verification were performed.

Verify the completed web and Android journeys with the existing application infrastructure. Business scenarios include creation, ordering, completion and reopening, stale revisions, retry handling, archive/restore, historical timestamps and Planner date changes. Verify that the resulting progress agrees across the notebook and Planner.
