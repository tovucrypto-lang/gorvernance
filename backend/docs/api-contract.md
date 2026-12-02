# API Contract (v1)

All routes except `GET /health` require `Authorization: Bearer <Supabase access token>`. The Worker validates the token through Supabase Auth, resolves active workspace membership and checks the permission for the requested module/action. A workspace ID is a selector only; it never grants access.

## Identity and administration

| Method | Route | Access |
|---|---|---|
| GET | `/health` | Public operational check; no workspace data |
| GET | `/v1/me` | Authenticated; returns caller and active workspace memberships |
| GET | `/v1/workspaces/{workspaceId}/members` | Owner/Admin |
| PATCH | `/v1/workspaces/{workspaceId}/members/{userId}` | Owner/Admin; Admin assigns Editor/Viewer, Owner may assign Admin; Owner record is protected |
| GET | `/v1/workspaces/{workspaceId}/permissions` | Owner/Admin |
| PUT | `/v1/workspaces/{workspaceId}/permissions` | Owner/Admin; accepts Editor/Viewer module/action matrix |
| GET | `/v1/workspaces/{workspaceId}/invitations` | Owner/Admin; token hashes are never returned |
| POST | `/v1/workspaces/{workspaceId}/invitations` | Owner/Admin; returns a single-use secret token once |
| PATCH | `/v1/workspaces/{workspaceId}/invitations/{invitationId}` | Owner/Admin; revoke pending invite |
| POST | `/v1/invitations/accept` | Authenticated user with an invite token; atomic one-time membership creation |
| POST | `/internal/bootstrap/owner` | Bootstrap secret only; callable once before the first workspace exists |

Supabase Auth handles password sign-in directly from the Android login screen. Only the public anon key may be in Android; service-role credentials belong in Worker secrets.

## Business routes

Every route below uses `GET` for lists/details, `POST` for create, `PATCH` for edits, and `DELETE` for a soft delete where applicable. The response for list reads is `{ "records": [...] }`; a detail or create/update response is `{ "record": {...} }`. All reads and writes filter by the path workspace and are protected again by Supabase RLS.

| Resource | Route | Permission module | Backend rules |
|---|---|---|---|
| Building profile | `/v1/workspaces/{id}/building` (`GET`, `PUT`, `PATCH`) | `building` | Workspace has one profile, seeded from workspace name |
| Towers | `/v1/workspaces/{id}/towers` | `building` | Unique tower code; creates floor rows 1..total_floors |
| Floors | `/v1/workspaces/{id}/floors` | `building` | Tower must belong to the same workspace |
| Apartment stacks | `/v1/workspaces/{id}/stacks` | `building` | Unique stack number per tower |
| Apartments | `/v1/workspaces/{id}/apartments` | `building` | Server generates apartment code and links/creates the tower stack; Owner-occupied/Rented requires contact name and phone |
| Board members | `/v1/workspaces/{id}/board-members` | `building` | Separate from app accounts and login roles |
| Fund setup | `/v1/workspaces/{id}/funds` | `finance` | Three seeded kinds: maintenance, operation and board |
| Annual maintenance limits | `/v1/workspaces/{id}/maintenance-limits` | `finance` | One limit per year |
| Maintenance spending | `/v1/workspaces/{id}/maintenance-spending` | `finance` | Planned records do not reduce actual spending |
| Operation/BQT transactions | `/v1/workspaces/{id}/transactions` | `finance` | Positive VND amount, income/expense type, shared ledger |
| Finance summary | `/v1/workspaces/{id}/finance/summary?year=YYYY` | `finance` | Database function calculates balances, actual and planned maintenance totals |
| Tasks | `/v1/workspaces/{id}/tasks` | `tasks` | Five supported states and three priorities; due date cannot precede start date |
| Quick Capture | `POST /v1/workspaces/{id}/quick-captures` | `tasks`, `operations` or `finance` according to capture type | Creates a canonical task, issue or transaction; validation and persistence use the target domain rules and permission |
| Technical systems | `/v1/workspaces/{id}/systems` | `operations` | Workspace-scoped system records |
| Assets | `/v1/workspaces/{id}/assets` | `operations` | Optional link to a system in the same workspace |
| Issues | `/v1/workspaces/{id}/issues` | `operations` | Optional same-workspace system, asset or apartment links |
| Maintenance | `/v1/workspaces/{id}/maintenance` | `operations` | Optional same-workspace asset/system/issue links |
| Audit history | `/v1/workspaces/{id}/audit` | `dashboard` + Owner/Admin | Records actor, action, table and target ID; excludes submitted field values |
| Attachments | `/v1/workspaces/{id}/attachments` | `attachments` | Raw-body upload (`x-file-name` is URI-encoded UTF-8; optional `x-related-entity-type`/`x-related-entity-id` link a task or issue; allowed image/PDF types, max 10 MB); Worker proxies private R2 transfer and the app shows progress |
| Attachment list | `GET /v1/workspaces/{id}/attachments?related_entity_type=task&related_entity_id={uuid}` | `attachments.view` | Omitting both filters lists shared workspace files; task/issue filters show only that record’s attachments |
| Attachment download | `/v1/workspaces/{id}/attachments/{attachmentId}/content` | `attachments.view` | Worker checks membership/permission and streams the object |
| Backup history | `/v1/workspaces/{id}/backups` | Owner/Admin | Lists job state and checksum without exposing R2 keys |
| Create backup | `POST /v1/workspaces/{id}/backups` | Owner/Admin | Server snapshots Supabase records and copies referenced R2 attachments into private backup objects |
| Download backup | `/v1/workspaces/{id}/backups/{backupId}/download` | Owner/Admin | Worker streams a workspace-scoped JSON snapshot |
| Restore backup | `POST /v1/workspaces/{id}/backups/{backupId}/restore` | Owner/Admin | Requires `{ "confirm": true }`; checksum/schema/workspace are checked, a pre-restore snapshot is stored, then Postgres applies the restore in one transaction |
| Dashboard | `/v1/workspaces/{id}/dashboard` | `dashboard.view` | RLS-aware counts for apartments, tasks and open issues |

List filters accept resource fields such as `tower_id`, `status`, `priority`, `fund_id`, and `limit` (capped at 200). Apartment `q` searches its generated display code. Update and soft-delete calls must include `If-Match: "<updated_at>"`; missing versions return `428`, stale versions return `409`. Delete marks a record deleted and preserves history.

The Worker currently has no Inspection/Acceptance source repository or API implementation available in this workspace. Its route group remains unavailable until that existing BE is supplied/configured; this implementation does not create a duplicate inspection source of truth.

The current backup encoder caps one workspace snapshot at 50 MB, stores daily and on-demand snapshots for 30 days by default, and keeps membership/role permissions outside the restore transaction. The free Worker CPU budget and real Supabase/R2 quotas still need a deployed small/medium dataset run before relying on the configured daily schedule.

Quick Capture supports canonical tasks, issues and finance transactions. Catalog administration, note/photo draft capture and Inspection/Acceptance integration remain. R2 attachment/backup flows are source-implemented but still require real bucket bindings and account configuration before they can run.

## Error envelope

```json
{
  "error": { "code": "permission_denied", "message": "Vai trò của bạn không được phép thực hiện thao tác này." },
  "requestId": "uuid"
}
```

Common statuses: `401` missing/invalid session, `403` membership/permission denied, `404` missing route/record, `409` stale update, `422` invalid domain data, `5xx` backend or storage error.


