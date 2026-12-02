# Building Governance MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the authenticated Android + backend monorepo foundation and implement the MVP as connected API/UI vertical slices.

**Architecture:** `/app` is one native Kotlin/Compose Android module; `/backend` is a TypeScript Cloudflare Worker API; Supabase Auth/Postgres is the shared system of record; Cloudflare R2 stores private attachments and server-created backups. The existing Inspection/Acceptance backend should remain its business source and be integrated when its repository/API is provided; that backend is not present in this workspace.

**Tech Stack:** Kotlin, Jetpack Compose, Gradle, Android SDK/Emulator; TypeScript, Cloudflare Workers/Wrangler; Supabase Auth/Postgres/RLS; Cloudflare R2.

**Spec:** `docs/superpowers/specs/2026-12-01-building-governance-android-design.md` and `Personal_Building_Governance_App_MVP_Spec.md`.

## Global Constraints

- Login and online API access are required for every business screen and operation; no guest/local/offline mode.
- Backend owns business rules, validation, calculations, authorization, and persistent data; the app is an authenticated API client.
- Every business row is Workspace-scoped and shared; server authorization and Supabase RLS enforce isolation.
- Admin configures Editor/Viewer module/action permissions; Owner/Admin administer membership and full backup/restore.
- Supabase Postgres is authoritative; R2 is private storage for attachments and backend-generated snapshots.
- Reuse the existing Inspection/Acceptance BE; inventory and adapt its contract/data into shared workspace scope without creating a second source of truth.
- User-requested constraint: do not add or run test suites. Verify setup with tool versions, app builds, and emulator launch only.

## Review Focus

- A user-supplied workspace ID never bypasses membership or RLS checks.
- A revoked member or changed role loses access on the next API request.
- Admin cannot grant Owner powers or elevate their own role.
- Existing Inspection/Acceptance records remain intact and do not become duplicated during integration.
- Backup or restore failure never exposes another workspace or replaces live data with a partial archive.

---

### Task 1: Install Android and Backend Toolchains

**Files:** No project files; install Android Studio for Apple Silicon, Android SDK/emulator, Node.js LTS, and Wrangler where absent.

- [x] Install current stable Android Studio ARM build and its bundled JBR.
- [x] Install Android SDK platform/build-tools, platform-tools, emulator and an ARM64 Google APIs system image.
- [x] Create one Pixel AVD and confirm `adb`, `sdkmanager`, `emulator`, and `studio` resolve.
- [x] Install Node.js LTS and Wrangler; record versions and paths in this plan.
- [x] Launch the AVD once and confirm the emulator reaches Android home.

**Completion:** Android Studio opens; SDK/emulator tools work; Pixel AVD boots; Node and Wrangler versions are recorded.

### Task 2: Scaffold the Monorepo

**Files:** Create `/app`, `/backend`, root `.gitignore`, root `README.md`, `/docs/api`, and environment example files.

- [x] Create one Gradle Android application module with Kotlin, Compose, Material 3, Coroutines and the authenticated app screens; add the Gradle 9.6.0 wrapper with a pinned official distribution checksum.
- [x] Create a TypeScript Cloudflare Worker with Wrangler configuration, health endpoint and versioned API prefix.
- [x] Add Supabase migration directory and environment examples containing names only, never secrets.
- [x] Document local development commands and required Supabase/Cloudflare configuration.
- [x] Build the Android debug variant and Worker bundle. (Worker typecheck/dry-run bundle and Android `:app:assembleDebug` both succeeded.)

**Completion:** Both app and Worker have a reproducible local build; no credentials are committed.

### Task 3: Shared Workspace, Auth and Admin RBAC

**Files:** `/backend/src/auth`, `/backend/src/middleware`, `/backend/src/routes/workspaces.ts`, `/backend/src/routes/admin.ts`, `/backend/supabase/migrations`, `/app/.../data/auth`, `/app/.../feature/auth`, `/app/.../feature/admin`.

- [x] Define Supabase migrations for Workspace, membership, role, permission, invitations and audit records; enable RLS and workspace policies.
- [x] Validate Supabase access tokens in Worker middleware and resolve active workspace membership on each request.
- [x] Implement invite/member/role/permission APIs with Owner/Admin checks and audit events.
- [x] Implement Android sign-in/session, invite acceptance and Admin member/permission screens against the API contract.
- [x] Build the Worker and Android app.

**Completion:** All business routes require auth and membership; app has no guest/local entry path; role permissions are stored and enforced server-side.

### Task 4: Building Vertical Slice

**Files:** `/backend/src/domain/building`, `/backend/src/routes/building.ts`, building migrations, `/app/.../feature/building`, `/app/.../data/building`.

- [x] Implement workspace-scoped Building/Tower/Floor/Stack/Apartment APIs and server validation/code generation from the product spec.
- [x] Implement App list/detail/forms using those APIs; display server-generated apartment codes and validation/conflict states.
- [x] Build the Worker and Android app.

**Completion:** Two authorized members use the same persisted Building records through the API.

### Task 5: Business API/UI Slices

**Files:** Domain routes/services and migrations for Task, Finance, Operations, Dashboard and Quick Capture; matching Android feature/repository packages.

- [ ] Implement each module's server-owned validation/calculations and workspace authorization. (Building, Task, Finance and Operations API tables/routes are in place; UI currently covers Building, Task and a Finance overview/expense flow.)
- [ ] Integrate the current Inspection/Acceptance BE, preserve its behavior/data, and adapt its API to workspace/member permissions; migrate its records only if required by the Supabase system-of-record decision.
- [ ] Implement matching Android screens as API clients; do not calculate authoritative totals or permissions in the app.
- [ ] Build the Worker and Android app after each connected slice.

**Completion:** Every in-scope business workflow is API-backed and shared according to current membership permissions.

### Task 6: Attachments, Backup and Restore

**Files:** `/backend/src/storage-api.ts`, `/backend/supabase/migrations/202612010002_business_domains.sql`, R2 bindings/config, Android `BackendClient.kt`, `AttachmentsPanel.kt`, and backup panel.

- [x] Implement private R2 upload/download through authenticated Worker routes; keep R2 object keys and credentials out of the app.
- [x] Generate workspace snapshots in the backend, store metadata/checksums, expose status/history and schedule backup jobs.
- [x] Restrict full backup/restore to Owner/Admin; record backup job state in the audit log; keep restore workspace-scoped and failure-safe.
- [x] Implement Android file selection and upload/download progress, plus backup/restore status and confirmation.
- [x] Build the Worker and Android app.

**Completion:** Backup originates from Supabase data and referenced R2 objects, never an app-local database.

### Task 7: Device and Delivery Readiness

- [x] Build the debug APK and install it on the Pixel AVD.
- [x] Launch the app on the emulator and confirm the mandatory login screen is visible.
- [ ] Exercise sign-in against configured Supabase and Worker endpoints; cloud credentials are not present in this workspace.
- [x] Document remaining external configuration/deployment steps.
- [x] Document free-tier limits in `docs/free-tier-limits.md` (quota snapshot checked 2026-12-01).

**Completion:** A buildable Android app runs on the installed AVD; backend builds and documents required credentials/deploy setup.

## Execution Ledger

- Ruling: The workspace has no `.git` metadata and contains only the approved specification/design, so implement directly in the requested workspace instead of initializing a new repository solely to create a worktree. Cost if wrong: changes lack Git isolation/history until the user initializes a repository.
- Ruling: Supabase/Cloudflare credentials are not present; provide `.env.example`/Wrangler binding names and complete local code, but do not deploy or contact a user's cloud account without credentials.
- Ruling: Use the official Android Studio ARM DMG and bundled JBR; the host is Apple Silicon/macOS 13.2.1 with 16 GB RAM. Cost if wrong: SDK downloads/AVD storage reduce available disk.
- Ruling: Stream attachment uploads/downloads through authenticated Worker routes rather than expose signed R2 URLs. This lets the Worker recheck workspace permission on each request and keeps object access private; the 10 MB cap remains until Free-tier CPU is measured. Cost if wrong: proxying large files consumes Worker CPU/memory/request capacity that direct signed transfers would avoid.

## Progress

- [x] Task 1: Android and backend toolchains (Android Studio Rabbit 2 | 2026.2.2 Patch 3 installed in `/Applications`; `--version` and GUI launch work, and the official DMG SHA-256/disk image were verified. Node.js 22.23.5 is under ignored `.tooling/`; Wrangler 4.169.1 is installed. Android command-line tools, Platform Tools, emulator 37.3.10, API 37.0/37.1, Build Tools 36/37, and the ARM64 Google APIs image are installed. Pixel 7 AVD `BuildingGovernance_Pixel_7_API_37` reaches Android home (`sys.boot_completed=1`). Gradle 9.6.0 and the wrapper are installed; the wrapper JAR SHA-256 matches Gradle's published checksum. `wrangler dev` needs macOS 13.5+ while this host is macOS 13.2.1.)
- [x] Task 2: Monorepo scaffold (root/app/Worker configuration, mandatory-login screen, Gradle wrapper, Supabase migrations and environment examples are in place; Worker typecheck/dry-run bundle and Android debug build succeed. APK is installed on the Pixel AVD.)
- [ ] Task 3: Auth/workspace/admin RBAC (migrations/RLS, token and membership enforcement, invite/member/permission API, and Android admin UI are implemented and build; migration apply and live authorization validation need Supabase credentials.)
- [ ] Task 4: Building vertical slice (workspace-scoped schema/API and Android tower/apartment flows are implemented and build; shared-record validation needs live Supabase.)
- [ ] Task 5: Business API/UI slices (Worker Task, Finance and Operations endpoints, finance summary, dashboard and permission-checked Quick Capture for canonical tasks/issues/transactions are implemented. Android covers tasks/status, finance summary/expense/history, operations systems/assets/issues/maintenance, and Quick Capture. Catalog administration, note/photo drafts and existing Inspection/Acceptance BE integration remain.)
- [ ] Task 6: Attachments/backup/restore (Worker R2 upload/download and workspace permission checks, task/issue links, server snapshots, checksums, retention, scheduled/on-demand backups, restore pre-snapshot and audit metadata are implemented. Android picker/list/download/upload progress and Admin backup status/confirmation are implemented and build. Real R2/Supabase execution and Free-tier CPU/size measurement need cloud credentials.)
- [x] Task 7: Emulator delivery readiness (debug APK builds and installs on Pixel 7 API 37; AVD boots, app process stays active, and the login-only screen is visible. Actual sign-in needs cloud credentials.)
