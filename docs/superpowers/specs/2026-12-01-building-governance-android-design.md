# Thiết kế kỹ thuật: Building Governance App

## Mục tiêu

Xây dựng một monorepo gồm Android app và backend cho workspace chung của Ban Quản trị. Người dùng phải đăng nhập; backend sở hữu dữ liệu nghiệp vụ, quy tắc và quyền truy cập; app là giao diện gọi API. Admin quản lý thành viên và quyền chia sẻ dữ liệu trong workspace.

## Goals / Non-goals

**Goals**
- Chia dữ liệu của một building/workspace cho nhiều tài khoản được mời.
- Cung cấp API backend cho Building, Task, Finance, Operations, Dashboard, Quick Capture, attachments và backups.
- Enforce role/module permissions phía server và Supabase RLS.
- Sao lưu dữ liệu server vào object storage và cho Owner/Admin khôi phục có kiểm soát.

**Non-goals**
- Guest/local mode, offline CRUD, public self-service SaaS, nhiều workspace độc lập cho mỗi tổ chức trong MVP.
- Realtime push, offline write queue/merge, resident/BQL apps, accounting, payment hoặc IoT.

## Ràng buộc

- Login bắt buộc trước mọi app feature/API và dữ liệu workspace.
- Bắt buộc online cho login và mọi màn hình/đọc/ghi nghiệp vụ; cache kỹ thuật (nếu có) không tạo thành local mode và không dùng được khi offline.
- Monorepo: `/app` Android, `/backend` Worker/API/migrations, `/docs` tài liệu.
- Supabase Auth + Postgres Free; Cloudflare Workers Free; Cloudflare R2 cho attachments và snapshots.
- Một Workspace tương ứng một Building trong MVP; mỗi user chỉ thuộc một Workspace. Nhiều thành viên có thể cùng đọc/sửa theo quyền; workspace switching/multi-workspace user deferred.
- `ManagementBoardMember` là hồ sơ nghiệp vụ, không đồng nghĩa tài khoản app.

## Approaches

1. **App gọi Supabase trực tiếp cho domain CRUD.** Ít backend code, nhưng domain rules và API authority bị chia giữa client/RLS/SQL; app khó có một nơi thống nhất cho validation, audit và business calculations.
2. **Cloudflare Worker làm API cho mọi nghiệp vụ; Supabase Auth/Postgres cung cấp identity/database; R2 lưu attachments/backups — chọn.** Worker là boundary thống nhất cho permission, domain rules, audit và APIs; RLS tiếp tục bảo vệ dữ liệu nếu một đường truy cập khác xuất hiện.
3. **Supabase Storage thay R2.** Tích hợp đơn giản với Supabase, nhưng quota/file size hiện thấp hơn R2 cho snapshot/attachments. R2 được chọn làm storage, còn Postgres ở Supabase giữ domain data.

## Monorepo và trách nhiệm

| Khu vực | Backend — nguồn sự thật | Android app — client |
|---|---|---|
| Login / workspace | Supabase Auth token validation, invite/member/workspace APIs, role lookup | Login/session, invite accept, workspace context, role-aware navigation |
| Building | CRUD, code generation, stack inheritance, contact/status validation, data access checks | Building forms, lists, filters, details, validation feedback |
| Finance | Fund/transaction rules, calculations, authorization, audit | Forms/history/cards; display server totals |
| Task | Status/date validation, overdue, relations, filters/sort | Quick create, lists, status controls, Home widget |
| Operations | Systems/assets/issues/maintenance APIs and relations | Capture, lists/forms, file picker/camera |
| Inspection/Acceptance (existing BE) | Reuse current domain logic/data; integrate authenticated workspace APIs and permission checks; add adapters/endpoints only for missing app needs | Call the existing BE contract; show and submit checklist/inspection data and related issues |
| Dashboard | Shared aggregates and prioritized summaries | Render summaries and navigation actions |
| Attachments / backup | R2 authorization/metadata/backup/restore/retention | Upload/download progress, backup status and confirmation |

Client validation can improve typing UX, but backend revalidates every command. Client-calculated balances, permissions, apartment codes and overdue indicators are never authoritative.

## Backend design

- TypeScript Cloudflare Worker deployed with Wrangler. Use a small router; keep domain behavior in testable service functions and persistence in repositories/data-access functions.
- Supabase Auth handles identity. Every Worker domain request validates the access token and loads workspace membership/permissions.
- Supabase Postgres is the source of truth for all shared Building, Finance, Task, Operations and Inspection/Acceptance records.
- RLS enabled for all workspace-owned tables. Worker checks membership + module/action permission before queries/writes; neither layer trusts a client-supplied role.
- All domain records are shared at Workspace scope. The same authorized members see the same records, while Admin-configured module/action permissions determine what each role can view or change. No per-device/private copy is a supported business-data mode.
- Normal business queries use the caller's authenticated JWT so RLS applies. Privileged backup/bootstrap paths use server-only credentials, independently recheck workspace scope and write audit events.
- Use migrations for `workspaces`, `workspace_members`, `roles`, `role_permissions`, `invitations`, domain tables, `audit_events`, `attachments` and `backup_jobs`.
- Every business row has `workspace_id`, `created_by`, `updated_by`, timestamps and a version/update token. Stale updates return `409 Conflict`.
- Admin/Finance changes produce audit events. The app can query these for allowed audit views.

### API groups

- `/v1/me`, `/v1/workspaces`, `/v1/workspaces/{id}/members`, `/roles`, `/invitations`.
- `/v1/workspaces/{id}/building`, `/towers`, `/floors`, `/stacks`, `/apartments`, `/board-members`.
- `/v1/workspaces/{id}/funds`, `/maintenance-spending`, `/transactions`.
- `/v1/workspaces/{id}/tasks`.
- `/v1/workspaces/{id}/systems`, `/assets`, `/issues`, `/maintenance`, `/inspections`.
- `/v1/workspaces/{id}/dashboard`, `/quick-captures`, `/attachments`, `/backups`, `/catalogs`.

Every route requires authentication except health checks and the initial Supabase Auth flow. Workspace ID in a path is only a selector; Worker must verify the caller is an active member before returning data.

The Inspection/Acceptance API already exists in the current backend. Integrate its API and domain behavior under the monorepo backend, then align its contract and workspace/member authorization. Inventory the existing schema/data store and migrate its records to the shared Supabase Workspace model if needed; do not create a second source of truth or rebuild the inspection domain. Add a Worker adapter or missing endpoints only when the Android API contract requires them.

## Workspace roles and data sharing

Suggested workspace roles:
- **Owner:** full access, workspace lifecycle and owner transfer; one primary owner.
- **Admin:** all business modules, invitations, member/role rules and backup restore; cannot remove/transfer Owner.
- **Editor:** module/action permissions granted by the workspace matrix; no membership, role or workspace lifecycle administration.
- **Viewer:** read-only permissions granted by the matrix.

Admin may assign predefined roles, configure `view/create/update/delete/export` per module for Editor/Viewer, and manage workspace catalogs/checklists. Owner/Admin-only powers (`manage_members`, `manage_roles`, `manage_catalogs`, `restore_backup`, `delete_workspace`) are not available to lower roles. Full workspace backup/export/restore is Owner/Admin-only; module export follows `export`. Permission checks happen on every API; the app only hides disallowed controls.

All Building, Finance, Task, Operations and Inspection records belong to the shared Workspace rather than a member or app installation. Membership/permission changes are enforced by the next API request; revoked users lose access without waiting for a client refresh.

Workspace is invite-only. Supabase Auth uses email/password; Owner/Admin creates a one-time expiring invite bound to the workspace/role and shares a copyable code/link. Store only a hash of the invite token. The invitee signs up/signs in and accepts the invite before domain APIs work. Provision the initial Owner through a one-time secure backend bootstrap, not “first user wins.”

## Android app

- Kotlin, Jetpack Compose/Material 3, Navigation Compose, ViewModel, Coroutines/Flow and a repository/API client.
- Screens for mandatory login, one workspace context, Admin members/permissions/catalog/audit and each MVP business module.
- App sends API commands/queries and renders server results. Handles loading, network errors, `401`, `403`, validation errors and `409` conflicts.
- Store short-lived session data securely. Clear workspace cache on sign-out or membership revocation.
- Room may exist only as a replaceable cache. There is no guest/local mode and the app cannot be operated offline; online authentication and API access are required for all business screens and reads/writes.
- R2 attachment transfers pass through authenticated Worker routes; the app receives no object key or R2 credential.

## Data model and business rules

- `Workspace` → one Building in MVP; Workspace → many members and invites; Member → one workspace role; every domain record belongs to Workspace.
- Business entities remain those in the product spec: Tower/Floor/Stack/Apartment/contact, BQT member, Funds/transactions, Task, system/asset/issue/maintenance/inspection, attachments. Inspection/Acceptance behavior and stored records reuse the existing backend.
- Preserve exact statuses, calculations, apartment code generation and stack inheritance from the product specification, but compute/validate them on the server.
- Keep the latest apartment contact when hidden by a status change; confirm replacement. Full occupant history is deferred.
- Apartment type/area overrides are nullable columns; stack updates do not overwrite them.
- Task has authenticated creator and optional WorkspaceMember assignee; overdue uses Workspace timezone (`Asia/Ho_Chi_Minh` default); finance uses VND integer units.
- Business records use soft deletion with actor/time for audit; financial totals exclude deleted records.
- Task/Issue/Finance/Inspection Quick Capture creates a minimal canonical domain record; Note/Photo may remain QuickCaptureDraft.
- Admin manages configurable task/finance/operations catalogs and inspection templates. Owner/Admin can review audit records.
- ManagementBoardMember records never grant app login.

## Backup and storage

- Supabase Postgres stores business data; Cloudflare R2 stores private attachments and server-generated workspace snapshots.
- Backup is created by backend from Postgres and referenced R2 attachments; the app does not upload a local database as the backup source.
- Owner/Admin can request a backup and inspect job/history/status. Proposed automated cadence: daily Worker Cron snapshots, subject to proving the free plan can finish reliably; Admin-triggered snapshot remains available.
- Snapshot contains workspace records, schema version, manifest/checksums and referenced attachment objects. Exclude passwords, auth tokens and secrets. Track workspace, actor, timestamp, size, status and checksum in `backup_jobs`.
- Restore is Owner/Admin-only, workspace-scoped, audited and confirmed. Validate/migrate to staging, preserve a pre-restore snapshot, apply atomically, and keep live workspace unchanged on failure. Restore never changes Auth identities or grants membership.
- Full workspace export is Owner/Admin-only JSON plus attachments in a versioned archive; module CSV export follows role permission. Never export passwords, auth tokens or secrets.
- R2 uses encryption at rest; bucket is private and TLS is required. The Worker checks workspace permissions for attachment transfers. [R2 data security](https://developers.cloudflare.com/r2/reference/data-security/)

## Free-tier constraints (checked 2026-12-01)

- Supabase Free currently includes 500 MB database/project and 1 GB file storage, may pause a project after one week of inactivity, and does not include automatic database backups. [Supabase pricing](https://supabase.com/pricing)
- Supabase Storage Free currently limits an individual file to 50 MB. [Supabase upload limits](https://supabase.com/docs/guides/storage/uploads/file-limits)
- Cloudflare Workers Free currently allows 100,000 requests/day and 10 ms CPU per invocation; backup generation must be chunked and measured early. [Workers limits](https://developers.cloudflare.com/workers/platform/limits/)
- R2 Standard free tier currently includes 10 GB-month, 1M Class A and 10M Class B operations/month, with free egress. [R2 pricing](https://developers.cloudflare.com/r2/pricing/)
- Quotas/availability can change. Free tiers are an MVP budget, not a production availability or retention guarantee.

## Build sequence

1. **Monorepo/auth/workspace:** app/backend skeleton, Supabase Auth, schema/RLS, invite-only Owner bootstrap, API client/login/admin entry.
2. **Admin/RBAC:** invite/member/role/permission APIs and Admin screens; verify cross-workspace denial.
3. **Building:** API + UI for Building/Tower/Floor/Stack/Apartment/BQT member, including apartment codes/contact rules.
4. **Task:** API calculations/relations + app screens and Home widget.
5. **Finance:** server-side transactions/calculations/permission + client forms/history.
6. **Operations and existing Inspection BE:** backend APIs for systems/assets/issues/maintenance; integrate the existing Inspection/Acceptance backend with workspace identity, Admin-configured RBAC and the app API contract, adding only missing adapters/endpoints; client workflows use those APIs.
7. **Dashboard/attachments/backup:** aggregates, R2 attachment flow, backend snapshots/restore, admin status UI, quotas and reliability checks.

Each increment includes BE API contract, data/permission rules, server tests, and App screens against the deployed API or development Worker/Supabase environment.

## Acceptance criteria

- No app feature or workspace data is available before authenticated login.
- Authorized members see shared workspace records according to their current role; revoked members lose access on the next API request.
- Every in-scope module has BE CRUD/query APIs and server-side validation/calculation; the app uses those APIs.
- Existing Inspection/Acceptance BE remains the source for that workflow; members share its workspace records under Admin-configured permissions.
- RLS and Worker authorization prevent cross-workspace access and role escalation.
- Admin can invite members and change allowed module permissions; Editor/Viewer cannot administer membership or roles.
- Admin can manage catalogs/checklists and Owner/Admin can view the audit log.
- Owner/Admin can review workspace audit records.
- Concurrent stale edits do not silently overwrite newer records.
- Backup is generated by BE to private R2; restore is workspace-scoped and failure-safe.

## Open decisions / proposed defaults

- Default roles/permission matrix above; Admin can configure Editor/Viewer module permissions.
- Workspace invite-only; one Owner created via secure bootstrap. Invite delivery is a copyable expiring invite link/code, shared by Admin outside the app.
- Online login/API access required for every business screen and read/write; there is no guest or local operating mode.
- Daily snapshots plus on-demand Admin snapshots; retention count and exact schedule need user confirmation.
- R2 is the storage interpretation; switch to Supabase Storage only if specifically intended.
- File types and per-file/total attachment limits remain to be set before attachment implementation.
- Inspection catalog defaults are seed data; whether Admin can customize all checklists is an open product choice.
- Actual free-tier feasibility, especially daily snapshot CPU/time and R2 retention, must be proven in the first backup increment.
- Minimum Android version, supported device range, and attachment size limits are decided during scaffold based on target devices and free-tier limits.
