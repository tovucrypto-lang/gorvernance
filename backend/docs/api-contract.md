# API Contract (v1)

All routes except `GET /health` require `Authorization: Bearer <Supabase access token>`. The Worker validates the token through Supabase Auth, resolves active workspace membership and checks the permission for the requested module/action. A workspace ID is a selector only; it never grants access.

## Identity and administration

| Method | Route | Access |
|---|---|---|
| GET | `/health` | Public operational check; no workspace data |
| GET | `/v1/me` | Authenticated; returns caller, active workspace memberships, and current role permission matrix |
| GET | `/v1/workspaces/{workspaceId}/members` | Owner/Admin; includes email, display name, role and status |
| GET | `/v1/workspaces/{workspaceId}/assignees` | Active workspace members (for Task assignment pickers) |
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

Every resource route below supports `GET` for lists/details, `POST` for create, `PATCH` for edits, and `DELETE` for a soft delete where applicable. The response for list reads is `{ "records": [...] }`; a detail or create/update response is `{ "record": {...} }`. All reads and writes filter explicitly by `workspace_id` and are protected again by Supabase RLS.

| Resource | Route | Permission module | Backend rules |
|---|---|---|---|
| Building profile | `/v1/workspaces/{id}/building` (`GET`, `PUT`, `PATCH`) | `building` | Workspace has one profile, seeded from workspace name |
| Towers | `/v1/workspaces/{id}/towers` | `building` | Unique tower code; creates floor rows 1..total_floors; stores 3 area categories separately |
| Floors | `/v1/workspaces/{id}/floors` | `building` | Tower must belong to the same workspace |
| Apartment stacks | `/v1/workspaces/{id}/stacks` | `building` | Unique stack number per tower; editing stack preserves per-apartment overrides |
| Apartments | `/v1/workspaces/{id}/apartments` | `building` | Server generates apartment code (`1205-A`) and links/creates the tower stack; Owner-occupied/Rented requires contact name and phone; retains prior contact when hidden |
| Board members | `/v1/workspaces/{id}/board-members` | `building` | Separate from app accounts and login roles |
| Fund setup | `/v1/workspaces/{id}/funds` (`GET`, `PATCH`) | `finance` | Three seeded kinds (`maintenance`, `operation`, `board`); cannot be created or deleted via API |
| Annual maintenance limits | `/v1/workspaces/{id}/maintenance-limits` | `finance` | One limit per year |
| Maintenance spending | `/v1/workspaces/{id}/maintenance-spending` | `finance` | Planned records do not reduce actual spending |
| Operation/BQT transactions | `/v1/workspaces/{id}/transactions` | `finance` | Positive VND amount, income/expense type, shared ledger |
| Finance summary | `/v1/workspaces/{id}/finance/summary?year=YYYY` | `finance` | Database function calculates balances, latestTransaction, actual/planned maintenance totals and usage % |
| Tasks | `/v1/workspaces/{id}/tasks` | `tasks` | Five supported states and three priorities; due date cannot precede start date; supports `overdue=true`, `Asia/Ho_Chi_Minh` overdue calculation, and optional links to apartment/issue/asset/transaction/maintenance |
| Technical systems | `/v1/workspaces/{id}/systems` | `operations` | Workspace-scoped system records |
| Assets | `/v1/workspaces/{id}/assets` | `operations` | Optional link to a system; stores model, serial, vendor, warranty contract |
| Issues | `/v1/workspaces/{id}/issues` | `operations` | Tracks source, category, location, responsible party, resolution details, and optional system/asset/apartment/inspection_item links |
| Maintenance | `/v1/workspaces/{id}/maintenance` | `operations` | Optional asset/system/issue/tower links and recurrence |
| Inspections | `/v1/workspaces/{id}/inspections` | `inspection` | Create from template (`template_id`) or items; manage checklist items (`passed`/`failed`/`follow_up`/`na`) at `/inspections/{id}/items` and create linked Issue via `POST /inspections/{id}/items/{itemId}/issue` |
| Quick Capture & Drafts | `/v1/workspaces/{id}/quick-captures` | Target module or `tasks`/`operations` | `POST` creates `task`, `issue`, `transaction`, `inspection`, or `note`/`photo` draft; `GET` lists drafts; `POST /quick-captures/{id}/convert` converts draft to Task/Issue; `DELETE` soft-deletes draft |
| Workspace catalogs | `/v1/workspaces/{id}/catalogs` | Member `view`; Owner/Admin write | Configurable task/finance/maintenance/system/issue categories and inspection templates |
| CSV Export | `/v1/workspaces/{id}/{resource}/export` | Module `export` | UTF-8 BOM CSV export for `apartments`, `board-members`, `transactions`, `maintenance-spending`, `tasks`, `systems`, `assets`, `issues`, `maintenance`, `inspections` |
| Audit history | `/v1/workspaces/{id}/audit` | `dashboard` + Owner/Admin | Lists actor email, event type, target table and target ID; supports `target_type` and `limit` |
| Attachments | `/v1/workspaces/{id}/attachments` | `attachments` | Raw-body upload (`x-file-name` URI-encoded UTF-8; optional `x-related-entity-type`/`x-related-entity-id` for `task`, `issue`, `apartment`, `asset`, `maintenance`, `inspection`, `draft`, `transaction`, `maintenance_spending`; JPEG/PNG/WebP/PDF ≤ 10 MB); supports `DELETE /{attachmentId}` soft-delete with `If-Match` |
| Attachment download | `/v1/workspaces/{id}/attachments/{attachmentId}/content` | `attachments.view` | Worker checks membership/permission and streams the object |
| Backup history | `/v1/workspaces/{id}/backups` | Owner/Admin | Lists job state and checksum without exposing R2 keys |
| Create backup | `/v1/workspaces/{id}/backups` | Owner/Admin | Server snapshots Supabase records (`schemaVersion: 2`) and copies referenced R2 attachments into private backup objects |
| Download backup | `/v1/workspaces/{id}/backups/{backupId}/download` | Owner/Admin | Worker streams a workspace-scoped JSON snapshot |
| Restore backup | `/v1/workspaces/{id}/backups/{backupId}/restore` | Owner/Admin | Requires `{ "confirm": true }`; validates v1/v2 snapshot checksum & workspace, saves pre-restore snapshot, applies atomic restore transaction |
| Dashboard | `/v1/workspaces/{id}/dashboard` | `dashboard.view` | Counts for towers/areas/apartments, task states, top 5 priorityTasks, top 5 priorityIssues, finance snapshot, and recentActivity |

List filters accept resource fields such as `tower_id`, `status`, `priority`, `fund_id`, `has_contact`, `apartment_type`, `overdue`, and `limit` (capped at 200). Apartment `q` searches its generated display code. Update and soft-delete calls must include `If-Match: "<updated_at>"`; missing versions return `428`, stale versions return `409`. Delete marks a record deleted and preserves history.

## Error envelope

```json
{
  "error": { "code": "permission_denied", "message": "Vai trò của bạn không được phép thực hiện thao tác này." },
  "requestId": "uuid"
}
```

Common statuses: `401` missing/invalid session, `403` membership/permission denied, `404` missing route/record, `409` stale update or conflict, `422` invalid domain data, `428` missing `If-Match` version header, `5xx` backend or storage error.
