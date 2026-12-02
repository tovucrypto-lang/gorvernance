# Building Governance App — Product & MVP Specification

> **Mục đích tài liệu:** Đây là Product Brief + MVP Specification để cung cấp cho Codex làm đầu vào xây dựng ứng dụng Android. Nội dung thể hiện các quyết định đã thống nhất trong quá trình định hướng sản phẩm. Nếu có điểm chưa được quyết định, hãy giữ thiết kế linh hoạt và hỏi trước khi tự ý mở rộng phạm vi.

## 1. Product Overview

### 1.1. Product Name
Working name: **Building Governance App** (tên sản phẩm có thể đổi sau).

### 1.2. Product Purpose
Ứng dụng Android cho workspace của Ban Quản trị (BQT), trong đó mỗi thành viên có tài khoản và quyền riêng:
- Thu thập và lưu trữ thông tin chung cư có cấu trúc.
- Theo dõi căn hộ, tình trạng bàn giao và tình trạng sử dụng.
- Theo dõi thông tin các thành viên BQT.
- Ghi nhận, theo dõi các quỹ theo dữ liệu chung của workspace và quyền được cấp.
- Theo dõi hệ thống kỹ thuật, tài sản, sự cố, kiểm tra và bảo trì.
- Tạo, phân công và theo dõi công việc của workspace (Task/To-do).
- Cung cấp Dashboard, thông tin tổng quan và báo cáo cơ bản để hỗ trợ công việc BQT.

### 1.3. Product Model / Constraints
- Nền tảng: Android mobile app.
- Bắt buộc đăng nhập để vào app và gọi nghiệp vụ; không có guest/local mode.
- Online-first cho MVP: dữ liệu nghiệp vụ đọc/ghi qua backend API. Offline CRUD không được hỗ trợ; app có thể giữ cache kỹ thuật nhưng cache không phải nguồn dữ liệu chính.
- Nhiều tài khoản được chia sẻ dữ liệu trong một workspace/building theo quyền; không có dữ liệu public.
- Repository là monorepo gồm Android app và backend: `/app` và `/backend`.
- Backend là nguồn dữ liệu nghiệp vụ chuẩn: Supabase Postgres lưu domain records; Cloudflare Workers cung cấp API, xác thực quyền, quy tắc nghiệp vụ và truy vấn.
- Supabase Auth dùng cho tất cả người dùng. Cloudflare R2 lưu attachments và server-generated backups; app upload/download qua API Worker có xác thực, không nhận object key hay credential của R2.
- Admin quản lý thành viên, vai trò và quyền theo module; dữ liệu nghiệp vụ được chia sẻ trong workspace/building của thành viên.
- Dữ liệu nhập thủ công qua form.
- App có thể cache dữ liệu phù hợp cho hiển thị, nhưng mọi thay đổi nghiệp vụ được xác nhận qua API và lưu ở backend.
- Backend tạo backup dữ liệu server và hỗ trợ khôi phục; app cung cấp màn hình điều khiển/hiển thị trạng thái backup.
- Đây là **công cụ theo dõi cá nhân**, không phải hệ thống quản lý vận hành chung cư, hệ thống kế toán, ứng dụng cư dân hay phần mềm BQL/BQT dùng chung.
- Dữ liệu do người dùng nhập không được xem là dữ liệu đã xác thực độc lập.

### 1.4. Product Principles
1. **Capture Fast** — ghi nhận nhanh khi đang đi kiểm tra, quan sát hoặc họp.
2. **Structured by Default** — dữ liệu có cấu trúc, không chỉ là ghi chú rời.
3. **Connected Information** — cho phép liên kết Task, Issue, Asset, Finance và các record liên quan.
4. **Insight over Data** — ưu tiên thông tin giúp hiểu và hành động, không chỉ lưu dữ liệu.
5. **Workspace Workflow** — quyền và cách theo dõi phù hợp vai trò của từng thành viên.
6. **Shared Data & Ownership** — dữ liệu thuộc workspace; quyền truy cập luôn được backend kiểm tra.
7. **Honest Data Representation** — hiển thị rõ dữ liệu do cá nhân ghi nhận, không ngụ ý xác thực.

---

## 2. Scope

### 2.1. MVP 1 — In Scope
- HOME Dashboard
- BUILDING
  - Building profile
  - Multiple towers
  - Floors
  - Apartments
  - Apartment status and contact information
  - Apartment stack/type/area
  - Building area information (3 area categories per tower)
  - Management Board member list
- FINANCE
  - Maintenance Fund (annual limit + spending records)
  - Operation Fund (opening balance + income/expense)
  - Management Board Fund (opening balance + income/expense)
- OPERATIONS
  - Technical systems
  - Assets
  - Issues/incidents
  - Maintenance records/plans (basic)
  - Inspection/checklists (basic)
- TASK
  - Workspace To-do/task tracking with creator and optional assignee
  - 5 statuses
  - Priority, due date, category, notes, attachments, optional links
- Quick Capture
- Basic Insights/summary
- Settings
- Bắt buộc đăng ký/đăng nhập Supabase Auth để dùng app
- Workspace/building dùng chung, thành viên và lời mời tham gia
- Admin quản lý role và quyền truy cập theo module
- Admin audit log for member, permission and sensitive Finance changes
- Backend API cho các nghiệp vụ chính: Building, Apartments, Board Members, Finance, Tasks, Operations, Dashboard/Insights, Quick Capture
- Backend API cho workspace, membership, invitation, roles/permissions, attachments and backup jobs
- Supabase Postgres là database nghiệp vụ chuẩn
- Cloudflare R2 cho attachments và backup do backend tạo
- Backend backup/restore, retention/quota status và export

### 2.2. Not in MVP 1
- GOVERNANCE module (meeting management, resolution/decision workflow, detailed contract governance)
- Resident-facing app
- BQL-facing app
- Public/self-service multi-tenant SaaS với nhiều workspace/building độc lập
- Offline CRUD, hàng đợi ghi thay đổi và conflict merge khi reconnect
- Realtime push updates/background sync giữa thiết bị
- Custom workflow builder hoặc permission rules tùy biến ngoài role/module matrix
- Web dashboard
- Push notifications
- Online payment
- IoT/live monitoring
- Real-time building-system integrations
- Accounting or bank reconciliation
- Formal approval workflow
- Web dashboard

---

## 3. Suggested App Navigation / IA

Use a bottom navigation with five primary destinations:

1. **Home**
2. **Building**
3. **Finance**
4. **Operations**
5. **More**

Task must be easy to reach from Home and More (and optionally a global quick-create affordance). Do not add Task as a bottom-nav item unless usability testing/implementation later demonstrates that it deserves a dedicated slot.

### 3.1. HOME
- Building Overview
- My Tasks
- Priority Issues
- Finance Snapshot
- Recent Activity
- Quick Capture

### 3.2. BUILDING
- Building Overview / Profile
- Towers
- Floors
- Apartments
- Apartment Stacks
- Management Board
- Building Area Information

### 3.3. FINANCE
- Finance Overview
- Maintenance Fund
- Operation Fund
- Management Board Fund

### 3.4. OPERATIONS
- Technical Systems
- Assets
- Issues & Incidents
- Maintenance
- Inspection

### 3.5. MORE
- Task / My Tasks
- Workspace Members & Permissions (Admin only)
- Audit Log (Admin only)
- Search (optional MVP)
- Documents & Media
- Backup & Restore
- Settings

---

## 4. HOME — Dashboard

Home is an **action-oriented dashboard**, not a full data catalog.

### Recommended content order
1. Header: building name, optional search, Quick Capture
2. Building Overview: towers, apartment count, apartment status summary
3. My Tasks: overdue, due today, To do, In Progress; show a small prioritized list
4. Priority Issues: open/high-severity issues
5. Finance Snapshot: three funds summary
6. Recent Activity: recent records added/updated

### 4.1. Building Overview widget
Display, where available:
- Number of towers
- Total apartment count
- Count by apartment status:
  - Chưa bàn giao
  - Chủ sở hữu sử dụng
  - Cho thuê
  - Để trống
  - Chưa xác định

### 4.2. My Tasks widget
- Show 3–5 tasks maximum on Home.
- Sort order recommendation:
  1. Overdue
  2. Due today
  3. High priority
  4. Upcoming
  5. Other
- Summary counts: To do, In Progress, Overdue.
- CTA: view all tasks.
- Include quick add task affordance.

### 4.3. Priority Issues
Show a limited number of open issues, prioritized by severity/priority and recency. Tapping opens the issue detail.

### 4.4. Finance Snapshot
Show 3 fund cards:
- Maintenance Fund: annual limit, spent, remaining (for selected/current year)
- Operation Fund: current balance, latest transaction
- Management Board Fund: current balance, latest transaction

Do not add Maintenance Fund annual limit to the actual balances of the other funds or present it as an available cash balance.

### 4.5. Recent Activity
Local activity feed of recent record creation/updates, if this can be implemented without excessive complexity. If activity logging is not part of MVP, show recently added records instead.

---

## 5. BUILDING — Building Information Hub

Building data is organized around a building complex that can contain multiple towers.

### 5.1. Building Profile
Fields (editable):
- Building/complex name
- Address
- Number of towers (derived from tower records, not manually maintained if possible)
- Total floors (optional summary; may be derived or manually provided if tower structure varies)
- Total apartments (derived from apartment records)
- Basement floors (optional)
- Management/operation company (optional)
- Management contact/hotline (optional)
- Website (optional)
- Notes

**Do not include these fields in the MVP building profile:**
- Developer/Investor information
- Overall handover date
- Date put into operation

### 5.2. Towers
A building can contain multiple towers. Tower is a first-class data entity.

Tower fields:
- Tower name/code (e.g., A, B, C)
- Total floors
- Apartment floors (optional)
- Basement floors (optional)
- Notes
- Area information:
  - Residential area (m²)
  - Service area (m²)
  - Community area (m²)

All three area values are tracked separately for **each tower**. Do not collapse them into one area field. Building-wide totals can be calculated by summing tower values.

### 5.3. Floors
Floor belongs to a tower.

Suggested fields:
- Tower reference
- Floor number (numeric; support floors such as B2/B1/G/1/... if needed, but ask before designing a complicated floor numbering system)
- Optional floor label
- Notes

### 5.4. Apartments
Apartment is an individual record.

Apartment code display format: **`1205-A`**
- `12` = floor 12
- `05` = apartment number 05 on that floor
- `A` = Tower A

Format rule: floor + two-digit apartment number + hyphen + tower code. Examples:
- `0301-A` = Floor 03, apartment 01, Tower A
- `0305-A` = Floor 03, apartment 05, Tower A
- `1205-A` = Floor 12, apartment 05, Tower A
- `1206-B` = Floor 12, apartment 06, Tower B
- `2108-C` = Floor 21, apartment 08, Tower C

The code must be generated by the app from Tower, Floor, and Apartment Number. Do not ask the user to type the display code manually. Preserve leading zeroes for floor/apartment number as required by the display format. Avoid duplicate apartment codes within a tower.

### 5.5. Apartment Status — Single Status Field
Do **not** split status into Delivery Status and Occupancy Status. Use exactly one apartment status field with these five values:

1. `Chưa bàn giao`
2. `Chủ sở hữu sử dụng`
3. `Cho thuê`
4. `Để trống`
5. `Chưa xác định`

Default status for every newly created apartment: **`Chưa xác định`**.

Status meaning:
- Chưa bàn giao: not handed over yet.
- Chủ sở hữu sử dụng: owner currently uses the apartment.
- Cho thuê: apartment is currently rented/occupied by tenant.
- Để trống: handed over but currently vacant.
- Chưa xác định: status is not known or not recorded.

### 5.6. Contact Fields — Conditional
Only show/input contact information when status is:
- `Chủ sở hữu sử dụng`
- `Cho thuê`

When `Chủ sở hữu sử dụng`, contact information refers to the owner/current owner occupant.
When `Cho thuê`, contact information refers to the current tenant/occupant.

Suggested contact fields:
- Contact name
- Relationship/type (Owner / Tenant / Other; can be inferred from status or shown read-only)
- Phone number
- Email (optional)
- Notes (optional)

Hide contact input when status is:
- Chưa bàn giao
- Để trống
- Chưa xác định

Important data-retention behavior: changing apartment status away from Owner-occupied or Rented must not erase the last contact. MVP keeps one latest contact record and retains it when hidden; replacing it with a new contact requires confirmation. Full occupant history is deferred.

### 5.7. Apartment Information — Full Input Fields
Keep a full apartment form. Suggested structure:

**Basic**
- Tower (required)
- Floor (required)
- Apartment number (required; numeric 1–99 in MVP, displayed as two digits)
- Apartment code (generated/read-only)
- Apartment Stack (required or auto-linked from tower + apartment number)
- Apartment type (inherited from stack; per-apartment override supported)
- Area (m²; inherited from stack; per-apartment override supported)
- Notes

**Status**
- Apartment status (required; default `Chưa xác định`)

**Contact**
- Conditional contact name
- Conditional contact type/relationship
- Conditional phone
- Conditional email
- Conditional contact note

**Optional additional information**
- Handover date (optional apartment-level field; do not add a building-wide handover date)
- Attachments/photo
- Notes

### 5.8. Apartment Stack / Vertical Stack
Apartments sharing the same apartment number (e.g. `05`) across floors of the **same tower** are assumed to lie on the same vertical stack and generally share:
- Apartment type/layout
- Apartment area

Model this with a Stack entity per Tower + apartment number.

Stack fields:
- Tower
- Stack number (e.g., 05)
- Apartment type (e.g., Studio, 1BR, 2BR, 3BR, Duplex, Penthouse, Other; allow user-defined type)
- Area (m²)
- Optional layout image/plan
- Notes

Apartment records reference the Stack and inherit type and area by default. MVP supports nullable per-apartment type/area overrides; changing Stack values must not overwrite those overrides.

When creating apartments on the same stack, do not repeatedly ask for type and area. Use stack values.

### 5.9. Apartment List & Filters
Apartment list should support:
- Search apartment code
- Filter by tower
- Filter by floor
- Filter by apartment status
- Filter by apartment type/stack
- Filter by whether contact information exists

Suggested list row:
- Apartment code (e.g., 1205-A)
- Apartment type
- Area
- Floor
- Status badge

Apartment Overview should show:
- Total apartments
- Count by each of the five statuses

---

## 6. MANAGEMENT BOARD — BQT Members

Store a list of multiple BQT members.

Suggested fields:
- Full name
- Position (Trưởng ban / Phó ban / Thành viên / custom)
- Phone
- Email (optional)
- Apartment/tower association (optional)
- Start date (optional)
- End date (optional)
- Status (Active / Inactive)
- Notes

ManagementBoardMember is a building record, separate from login accounts and app roles. MVP stores member records/contact details but does not use those records for authentication or permissions. App account roles are defined in Section 12.3.

---

## 7. FINANCE — Shared Fund Tracking

### 7.1. Financial Data Disclaimer / Product Behavior
Finance data is entered manually and is not from an independently authenticated accounting source. The app should represent it as recorded workspace data, not verified accounting information.

There are exactly three fund categories:
1. **Quỹ bảo trì (Maintenance Fund)**
2. **Quỹ hoạt động (Operation Fund)**
3. **Quỹ BQT (Management Board Fund)**

Do not force the three funds into one identical data-entry model. Their logic differs.

### 7.2. Finance Overview
Show three fund cards and relevant metrics:
- Maintenance Fund: annual limit, spending, remaining limit, usage %
- Operation Fund: current balance, latest income/expense
- Management Board Fund: current balance, latest income/expense

Recent transaction feed may combine income/expense transactions from Operation and Management Board Funds, with fund name clearly labeled. Maintenance spending can be shown separately.

### 7.3. Maintenance Fund
Management model: **Annual Spending Limit + Spending Records**. MVP does not require income transactions for this fund.

Input:
**Annual limit**
- Year
- Annual spending limit
- Notes/source context (optional)

**Spending record**
- Spending title
- Purpose/details
- Amount
- Spending date
- Category (optional)
- Tower/technical system/asset association (optional)
- Provider/vendor (optional)
- Status: Planned / Spent (or equivalent Vietnamese labels)
- Attachments (optional)
- Notes (optional)

Output:
- Annual limit
- Actual spent amount (sum of records marked Spent)
- Remaining limit = annual limit − actual spending
- Percentage used
- Spending records/history
- Planned spending shown separately; planned records should not reduce actual remaining limit unless a future explicit decision changes this.

Calculation:
`Actual Spent = SUM(amount where status = Spent and year = selected year)`
`Remaining Limit = Annual Limit − Actual Spent`
`Usage % = Actual Spent / Annual Limit` (handle zero/undefined limit safely)

Support year selection/history. Each year has its own limit and spending records.

### 7.4. Operation Fund
Management model: **Opening Balance + Income + Expense**.

Input:
**Opening balance**
- Opening/current starting balance amount
- Date recorded
- Notes (optional)

**Income transaction**
- Received from/source
- Amount
- Date received
- Description
- Attachment (optional)
- Notes (optional)

**Expense transaction**
- Purpose/paid for
- Amount
- Date paid
- Category (optional)
- Description (optional)
- Attachment (optional)
- Notes (optional)

Output:
- Current balance
- Total income
- Total expense
- Latest transaction (income or expense)
- Transaction history

Calculation:
`Current Balance = Opening Balance + Total Income − Total Expense`

Latest transaction is determined by transaction date (with a stable tie-breaker if two transactions have the same date). Display whether it is Income or Expense.

### 7.5. Management Board Fund (Quỹ BQT)
Use the same transaction model as Operation Fund.

Input:
- Opening balance
- Opening balance date
- Income: source, amount, date, description, optional note/attachment
- Expense: purpose, amount, date, description/category, optional note/attachment

Output:
- Current balance
- Total income
- Total expense
- Latest transaction (income or expense)
- Transaction history

Calculation:
`Current Balance = Opening Balance + Total Income − Total Expense`

### 7.6. Finance UX
- Keep the forms short and appropriate for manual entry.
- Use sensible date defaults.
- Validate amount as non-negative and currency input.
- Do not silently change or delete transaction history.
- Provide editing/deletion with confirmation as appropriate.
- Fund balance should be recalculated from records, not manually overwritten after transaction records exist.
- Use clear distinction between recorded data and calculated output.
- MVP currency is VND; store amounts as integer đồng and format in the app.

---

## 8. TASK — Workspace To-do & Work Tracking

Task is an independent module and a core MVP feature. It is also surfaced on Home.

### 8.1. Task Fields
- Task ID (generated)
- Title (required)
- Description (optional)
- Category (optional; configurable)
- Priority (Low / Medium / High; default Medium)
- Status (required; default To do)
- Created date (system)
- Start date (optional)
- Due date (optional)
- Completed date (set when completed; allow appropriate edit if needed)
- Created by (authenticated WorkspaceMember)
- Assigned to (optional WorkspaceMember; shared workspace task)
- Related Issue (optional)
- Related Asset (optional)
- Related Fund/Transaction (optional)
- Attachments (optional)
- Notes (optional)

### 8.2. Task Status — Exactly Five
1. `To do` — Chưa bắt đầu
2. `In Progress` — Đang thực hiện
3. `Waiting` — Đang chờ
4. `Completed` — Hoàn thành
5. `Cancelled` — Đã hủy

Status is flexible; do not force a strict linear workflow. Allow practical transitions, such as To do → Completed or In Progress → Cancelled.

### 8.3. Task Priority
- Low
- Medium (default)
- High

### 8.4. Task Categories (suggested defaults)
- Kỹ thuật
- Vận hành
- Tài chính
- BQT
- Cư dân
- Nhà cung cấp
- Kiểm tra
- Khác

Categories should be configurable if feasible. Category is optional in Quick Create.

### 8.5. Task Views
MVP should use one Task screen with filters rather than separate screens for every status:
- All
- To do
- In Progress
- Waiting
- Completed
- Cancelled
- Overdue (computed from due date and incomplete status)

Sort recommendation:
1. Overdue
2. Due today
3. High priority
4. Upcoming due dates
5. No due date / other

### 8.6. Task Quick Create
Required field:
- Title

Optional fields:
- Description
- Priority
- Due date
- Category
- Related Issue
- Related Asset
- Related Fund/Transaction
- Attachment
- Notes

Defaults:
- Status = To do
- Priority = Medium
- Created date = server timestamp; due-date/overdue boundaries use Workspace timezone (`Asia/Ho_Chi_Minh` default)

### 8.7. Task Relations
Tasks may be standalone or linked to:
- Issue
- Asset
- Fund/Transaction
- Maintenance record

Examples:
- Issue: leak in B2 → Task: contact management team and follow up.
- Asset: water pump P01 → Task: inspect pump.
- Finance: planned repair cost → Task: review quote.
- Standalone Task: prepare personal notes for BQT meeting.

Task linking must not make creation burdensome. Relations are optional.

### 8.8. Home Task Widget
Show:
- Summary counts (To do, In Progress, Overdue)
- 3–5 prioritized tasks
- Overdue and due-today indicators
- CTA to view all
- Quick-add Task

Overdue is a computed condition: due date is earlier than today and status is not Completed or Cancelled.
The backend calculates “today” using the Workspace timezone; default `Asia/Ho_Chi_Minh`.

---

## 9. OPERATIONS — Technical Systems, Assets, Issues, Maintenance, Inspection

### 9.1. Technical Systems
Track the building's technical systems as structured categories. Suggested initial categories:
- Electrical system
- Water supply
- Drainage
- Fire protection & fire alarm
- Elevators
- Ventilation
- Shared HVAC (if applicable)
- CCTV
- Access control
- Wastewater treatment
- Generator
- BMS
- Other

Categories should allow adding custom systems.

### 9.2. Assets
Asset fields (suggested):
- Asset name
- Asset code/ID
- Technical system/category
- Tower/area/location
- Floor (optional)
- Installation/location details (optional)
- Manufacturer/model (optional)
- Serial number (optional)
- Provider/maintenance vendor (optional)
- In-service date (optional)
- Warranty/contract relation (optional)
- Status (Active / Inactive / Under maintenance; keep simple)
- Notes
- Photos/documents

Assets may link to Issues, Tasks, Maintenance records, and Documents.

### 9.3. Issues & Incidents
Issue can originate from:
- Personal observation
- Resident feedback
- BQL report
- Inspection
- Technical incident
- Provider/vendor report
- Other

Suggested fields:
- Issue ID (generated)
- Title
- Description
- Category
- Location (tower/floor/area)
- Related Asset (optional)
- Date/time observed
- Severity/priority
- Status
- Source
- Responsible party/provider (optional)
- Resolution details (optional)
- Evidence/photo
- Timeline/history (if feasible)
- Notes

Suggested status:
- Recorded
- Tracking
- In Progress
- Completed

Do not imply the app independently verifies resolution. Completion is user-recorded.

### 9.4. Maintenance
Basic maintenance tracking:
- Maintenance title
- Related asset/system
- Tower/area
- Planned date
- Recurrence (optional/simple)
- Provider
- Cost (optional)
- Status
- Notes
- Attachments

### 9.5. Inspection
Basic checklists can be configured or use templates:
- Basement
- Elevators
- Technical rooms
- Fire safety
- Hygiene
- Common areas
- Lighting
- Security

Checklist result options:
- Passed
- Failed
- Follow-up
- N/A

A failed/follow-up item may offer a shortcut to create an Issue.

---

## 10. GOVERNANCE — Deferred
Governance is **not part of MVP 1**.

Future possible features:
- Meetings
- Meeting agendas/notes
- Decisions/resolutions
- Contracts
- BQT work tracking
- Formal governance records

Do not implement these in MVP unless specifically requested later.

---

## 11. Quick Capture

Quick Capture is a low-friction entry point for on-the-go capture.

Suggested capture types:
- Task
- Issue
- Finance transaction/record
- Inspection
- Photo
- Note

Quick Capture should capture minimum information first and allow the record to be completed later. Avoid making every field required.

Task, Issue, Finance and Inspection capture types create the corresponding canonical domain record through a minimal backend API. Note and Photo can remain QuickCaptureDraft records until converted into a domain record.

Example: While walking in basement B2, user captures a water leak with a photo and short description. Later, the record can be enriched into a full Issue with category, severity, system/asset, provider, status, etc.

---

## 12. Data Model — Conceptual Entities

Suggested entities for shared relational storage:
- Workspace (one shared building/team scope)
- WorkspaceMember (Supabase Auth user linked to a Workspace)
- Role / RolePermission (workspace-scoped role and module permission matrix)
- Invitation (single-use, expiring invite to join a workspace)
- AuditEvent (who changed what, when, workspace scope)
- Building
- Tower
- Floor
- ApartmentStack
- Apartment
- Contact (or apartment-specific contact record)
- ManagementBoardMember
- Fund
- MaintenanceFundAnnualLimit
- MaintenanceFundSpending
- FundTransaction (income/expense for Operation and BQT funds)
- TechnicalSystem
- Asset
- Issue
- MaintenanceRecord
- Inspection
- InspectionTemplate / ChecklistItem
- Task
- Document
- Media/Attachment
- QuickCapture (optional; can be represented as draft records in appropriate tables)

### 12.1. Key Relationships
- Workspace → one Building in MVP
- MVP has one active Workspace per app deployment/account context; a user belongs to one Workspace. Multi-workspace switching is deferred.
- Workspace → many WorkspaceMembers and Invitations
- WorkspaceMember → one workspace-scoped Role
- Role → module permissions (view/create/update/delete/export/manage_members/manage_roles/manage_catalogs)
- Every domain record → one Workspace (tenant boundary)
- Workspace → AuditEvents
- Building → many Towers
- Tower → many Floors
- Tower → many ApartmentStacks
- Floor → many Apartments
- ApartmentStack → many Apartments (by tower and stack number)
- Apartment → optional current contact
- Building → many ManagementBoardMembers
- Building → three Fund records (or fund types represented by enum)
- MaintenanceFund → annual limit records and spending records
- OperationFund → income/expense transactions
- ManagementBoardFund → income/expense transactions
- Building → many TechnicalSystems/Assets
- Asset → many Issues / Maintenance records
- Issue → optional related Asset and Tasks
- Task → optional related Issue, Asset, Fund/Transaction, Maintenance record
- Records → optional attachments

### 12.2. Data Integrity
- Use stable internal IDs (UUID or equivalent), not display labels as primary keys.
- Apartment display code should be generated and unique within the building.
- Stack identity should be tower + apartment number.
- Stack Type/Area should be the default source for apartments in that stack.
- Changing Stack Type/Area should not silently overwrite apartment-specific overrides.
- Business records are soft-deleted with `deleted_at`/`deleted_by`; no client hard-delete.
- MVP uses soft delete for business records with `deleted_at`/`deleted_by`; no client hard-delete. Financial calculations exclude soft-deleted records while audit retains the change.
- Financial totals must be derived from transactions/spending records.
- Status and amount/date validation should be consistent.
- Business data access is always scoped by a server-verified WorkspaceMember; client-supplied workspace/user IDs do not grant access.
- Auth user accounts are distinct from ManagementBoardMember domain records; a BQT member does not automatically receive an app login.
- Concurrent updates use a server version/updated_at precondition; stale updates return a conflict instead of silently overwriting another user's changes.

### 12.3. Workspace Roles and Authorization

Authorization is defined per Workspace and enforced in the backend for every API; hiding a button in the app is not a security control.

Suggested built-in roles:
- **Owner:** one primary owner; all permissions, member/role administration, workspace deletion and transfer.
- **Admin:** all business modules, invites, role/permission settings, catalogs and audit log; cannot transfer/remove the Owner.
- **Editor:** read/create/update/delete only in modules granted by the Workspace role-permission matrix; cannot manage users, roles or workspace settings.
- **Viewer:** read-only access only to modules granted by the matrix.

The Admin can enable/disable module capabilities (`view`, `create`, `update`, `delete`, `export`) for Editor/Viewer roles and manage configurable catalogs/checklists. Member/role management, catalog management, workspace lifecycle and full backup/restore remain Owner/Admin-only. Module export follows the assigned `export` permission. Backend API and Supabase RLS must enforce the same workspace boundary and permissions. Admin actions and sensitive Finance changes are recorded in AuditEvent; Owner/Admin can review the audit log in the app.

**Shared-data rule:** business records belong to the Workspace, not to an individual app installation or member. Authorized members work on the same Building, Finance, Task, Operations and Inspection records; their role controls which modules and actions they can use. There is no private/local copy of business records. Permission changes and membership revocation take effect on subsequent backend requests.

Workspace access is invite-only in MVP: Owner/Admin creates a one-time, expiring invite bound to the workspace and role; the app displays a copyable invite code/link, and the user signs up/signs in with Supabase Auth email/password before accepting it. Store only a hash of the invite token. The first Owner is provisioned through a one-time secure backend bootstrap, not “first user wins.” No public account can read or create workspace business records.

---

## 13. Backend, API, App Architecture, Security & Backup

### 13.1. System of Record and Monorepo
- Login is mandatory before entering any app feature or reading shared workspace data; there is no guest/local mode.
- Supabase Postgres is the authoritative database for all business records. The app does not keep a separate authoritative Room dataset.
- Every business read/write goes through authenticated Cloudflare Worker APIs. The Android app must not write business tables directly through Supabase PostgREST.
- Monorepo layout:
  - `/app`: Android Kotlin/Compose client.
  - `/backend`: TypeScript Cloudflare Worker, API contracts and versioned Supabase SQL migrations.
  - `/docs`: product, design and technical documentation.
- Supabase Auth handles user identity; Supabase Postgres stores shared business data and workspace membership/permissions; R2 stores private attachments and backend-created snapshots.
- Online access is required for login and all core business reads/writes. Offline use is not supported in MVP. An optional cache may improve display performance but is not available as an unauthenticated mode or write target.

### 13.2. Backend Responsibilities and API Surface
The backend owns the domain rules and exposes APIs for every module used by the app:
- Identity/session validation, workspace membership, invite acceptance, role/permission checks.
- Building: profile, towers, floors, tower areas, apartment stacks, apartment code generation, apartment/contact rules, management-board-member records.
- Finance: fund setup, opening balances, annual maintenance limits/spending, transactions, validated totals and current balances.
- Tasks: status/priority validation, due-date and overdue calculation, filters, relations and Home task summaries.
- Operations: technical systems, assets, issues and maintenance. Inspection/Acceptance remains a separate existing backend capability and may create a related Issue from a failed checklist item through its API integration.
- Inspection/Acceptance: reuse the existing backend business capability. Integrate its API and domain behavior under the monorepo backend with authenticated workspace access and the shared permission model; add or adjust endpoints only where the existing API contract is missing what the app needs. Align its data with the shared Supabase Workspace model, migrating existing records if needed. Do not create a second source of truth or rebuild the inspection/acceptance domain.
- Dashboard/Insights and Quick Capture endpoints over workspace-scoped data.
- Attachments: workspace-scoped metadata and private R2 transfer proxied by authenticated Worker APIs.
- Backup/export: server-side workspace snapshots in R2 and authorized restore/export operations.

Suggested API groups (all business endpoints require a valid Supabase Auth token and workspace membership):
- `/v1/me`, `/v1/workspaces`, `/v1/workspaces/{workspaceId}/members`, `/roles`, `/invitations`.
- `/v1/workspaces/{workspaceId}/building`, `/towers`, `/floors`, `/stacks`, `/apartments`, `/board-members`.
- `/v1/workspaces/{workspaceId}/funds`, `/transactions`, `/maintenance-spending`.
- `/v1/workspaces/{workspaceId}/tasks`.
- `/v1/workspaces/{workspaceId}/systems`, `/assets`, `/issues`, `/maintenance`, `/inspections`.
- `/v1/workspaces/{workspaceId}/dashboard`, `/quick-captures`, `/attachments`, `/backups`.
- `/v1/workspaces/{workspaceId}/catalogs` for Admin-managed task/finance/operations categories and inspection templates.

Keep all user input validation at the backend. The app may mirror simple validation for usability, but backend-calculated balances, apartment codes, overdue state, permissions and dashboard aggregates are authoritative.

### 13.3. Shared Data and Authorization
- Every business record is scoped to a `workspace_id`; one workspace represents the shared building/team in MVP.
- Workspace timezone defaults to `Asia/Ho_Chi_Minh`; Task overdue/date boundaries use that timezone. Finance uses VND integer units.
- Backend derives the actor from the validated token and verifies membership/permission for the requested workspace on every read/write. Never trust a client role, owner ID or workspace ID without membership validation.
- Supabase Row Level Security is enabled on all workspace-owned tables and provides a second isolation boundary. Worker code applies module/action permissions before writes.
- Normal business queries use the caller's authenticated token so RLS applies. Any privileged backup/bootstrap operation uses server-only credentials in a separate backend path, rechecks workspace scope and writes an audit event.
- The Admin manages invitations, member roles and the module permission matrix described in Section 12.3. The Android app hides unavailable actions, but only backend enforcement grants access.
- Record changes use a server version or update timestamp. Stale writes return a conflict response rather than silently overwriting another user's changes.
- Record `created_by`, `updated_by`, timestamps and `workspace_id`; write AuditEvent entries for membership/permission changes and sensitive Finance edits/deletes.
- Auth accounts are separate from ManagementBoardMember records; a board member does not get app access unless invited.

### 13.4. App Responsibilities and Android Stack
The app is an authenticated API client and owns presentation/device interactions:
- Kotlin, Jetpack Compose/Material 3, Navigation Compose, MVVM/ViewModel, Coroutines/Flow and a repository/API-client layer.
- Login/session UX, workspace context, role-aware navigation, member/role admin screens, forms, filters, lists, details and dashboards.
- Client-side validation for fast feedback; sends commands/queries to APIs and renders returned data/calculations.
- Handles loading, network errors, `401` reauthentication, `403` permission denial and `409` update conflicts.
- Uses native photo/file pickers and authenticated Worker APIs for attachment upload/download; never stores R2 credentials.
- Room may be used only as a replaceable cache if needed. Clear private cached workspace data on sign-out or membership loss. No offline CRUD in MVP.
- No screen, dashboard, or business operation is available in a guest/local mode. Online login and backend access are required; cache is an implementation detail and cannot operate as an offline mode.

### 13.5. Backend Stack and Security
- TypeScript Cloudflare Worker deployed with Wrangler on Workers Free; use a lightweight API router.
- Supabase Auth and Postgres Free; versioned SQL migrations, RLS policies and indexes on workspace/member filter columns.
- Cloudflare R2 Standard with private buckets for attachments and snapshots. Worker verifies membership and proxies object access; direct object keys are never accepted from an untrusted client.
- Store Supabase service credentials as Worker secrets only. The app receives only its user access token and never receives storage credentials.
- TLS for every network call, strict request-size/type validation, rate limits for auth/invite/backup routes, and no PII/financial values in logs.
- Supabase Free currently includes 500 MB database/project and 1 GB file storage (50 MB maximum file size), may pause after a week of inactivity, and does not include automatic database backups. See [Supabase pricing](https://supabase.com/pricing) and [upload limits](https://supabase.com/docs/guides/storage/uploads/file-limits).
- Cloudflare R2 currently includes 10 GB-month Standard storage, 1 million Class A and 10 million Class B operations/month, with free egress. See [R2 pricing](https://developers.cloudflare.com/r2/pricing/).
- R2 objects are encrypted at rest by Cloudflare; use private buckets and authenticated Worker proxy routes. See [R2 data security](https://developers.cloudflare.com/r2/reference/data-security/).
- Cloudflare Workers Free currently allows 100,000 requests/day and 10 ms CPU per invocation; scheduled backup/export must be chunked and measured against this cap. See [Workers limits](https://developers.cloudflare.com/workers/platform/limits/).
- Quotas were checked 2026-12-01 and must be rechecked before deployment. Free tiers do not provide an availability or retention guarantee for production shared data.

### 13.6. Backend Backup and Restore
- Backup is generated by the backend from Supabase Postgres and R2 attachments; the app never uploads a local database as the authoritative backup.
- Admin can request an on-demand workspace backup and view backup status/history. A daily scheduled Worker backup is the proposed cadence; if it cannot reliably fit Free CPU/storage quotas, reduce scope/retention or use a paid plan rather than silently skipping backups.
- Snapshot includes workspace business rows, an export manifest, schema version, checksums and referenced attachment objects. Do not include passwords, access tokens or Supabase Auth secrets.
- Store snapshot objects under a private workspace-scoped R2 prefix. Track backup ID, workspace, time, schema version, size, checksum, status and initiating actor in Supabase metadata.
- Restore is Owner/Admin-only, workspace-scoped, audited and requires confirmation. Validate snapshot/object checksums and schema, then restore in a transaction/staging path; preserve a pre-restore backup and leave the live workspace unchanged on failure.
- Restore does not grant memberships or alter Supabase Auth identities. Current membership/role permissions remain controlled by Owner/Admin.
- Full workspace export and backup/restore are Owner/Admin-only; module CSV export follows the role's module `export` permission.
- Full workspace export is JSON plus attachments in a versioned archive; individual module export is CSV. No passwords or authentication secrets are exported.
- Define retention and cleanup to fit the Free R2 quota; show storage/backup failure state in the app. Supabase Free does not provide automatic Postgres backups, so backend snapshots are an explicit MVP responsibility.

### 13.7. Business Responsibility Split: Backend vs Android App

| Area | Backend (authoritative) | Android app (client) |
|---|---|---|
| Identity, workspace, admin | Authenticate requests; create/accept invitations; manage members, roles and module permissions; audit admin actions. | Login/session screens; invite acceptance; Admin member/permission and audit screens; hide unavailable actions for usability. |
| Building | CRUD APIs and validation for Building, Towers, Floors, areas, Stacks, Apartments and BQT member records; generate apartment code; enforce status/contact and stack-inheritance rules. | Building overview, lists, forms, search/filters and details; display generated values and server validation errors. |
| Finance | Validate fund types/transactions; calculate annual maintenance usage, balances, latest transaction and history; enforce Finance permissions. | Finance forms, cards, history and formatted totals returned by API. |
| Task | Validate status/priority/date; compute overdue/sort values; validate related-record IDs and access. | Task creation/editing, filters, prioritized list and Home widget using API results. |
| Operations | CRUD and relations for systems, assets, issues and maintenance; enforce statuses and support links to Inspection/Acceptance records. | Capture forms, lists, details, photos and navigation between related records. |
| Inspection/Acceptance (existing BE) | Reuse existing domain logic/data; expose or adapt authenticated workspace-scoped APIs, enforce the shared permission matrix and preserve existing behavior. | Call the existing backend through its agreed API contract; display and submit inspection/checklist data and related issues. |
| Dashboard and Quick Capture | Aggregate shared data and return summary/priority counts; create minimal valid domain records/drafts. | Render dashboard/quick-create entry points and gather user input. |
| Attachments and backups | Authorize workspace access, proxy private R2 transfers, store metadata, generate/restore server snapshots, enforce retention. | Pick files, upload/download through authenticated APIs, show progress and backup/restore confirmation/status. |

The app can mirror small validation rules to improve typing UX, but the backend revalidates every command. Never treat client-calculated balances, role state, workspace IDs or hidden buttons as authoritative.

---

## 14. UX / UI Requirements

### 14.1. Form Design
All data is entered manually; forms must minimize friction:
- Short forms first, optional fields progressively available.
- Quick Create for Task and Issue.
- Save draft where useful.
- Date defaults to current device date.
- Dropdown/select from existing catalogs, with add-new option when appropriate.
- Allow free text for categories if a catalog is incomplete.
- Attach photo/document where useful.
- Edit records after creation.
- Clear validation and inline errors.
- Avoid duplicate entry where Stack inheritance or relation lookup can prefill data.

### 14.2. Navigation & Layout
- Mobile-first Android UI.
- Use Material 3/Compose patterns where appropriate.
- Bottom navigation: Home, Building, Finance, Operations, More.
- Use clear empty states and first-use guidance.
- Do not overload Home.
- Task is accessible quickly from Home and More.

### 14.3. Language
- Default UI language: Vietnamese.
- English technical names may be used in code, model identifiers, and internal documentation.
- UI copy should be consistent and concise.

### 14.4. CTA / Button Copy
Preferred concise labels. Where practical, keep CTA text to four words or fewer. Use clear verb + noun or noun-only labels.

---

## 15. Suggested MVP Build Sequence

Build each milestone as a working API + app increment. In every module, BE owns domain data and rules; Android provides screens and invokes APIs.

### Milestone 0 — Monorepo, Identity and Shared Workspace Foundation
- BE: Cloudflare Worker/TypeScript/Wrangler skeleton, Supabase Auth, Postgres migrations, Workspace/Member/Role/Permission/Invitation tables, RLS and health endpoint.
- App: Kotlin/Compose scaffold, mandatory login/session flow, workspace loading and authenticated API client.
- Dev setup: separate local app/Worker environments and documented secrets; no secret committed or embedded in Android.

### Milestone 1 — Authorization and Admin
- BE: invite-only onboarding, workspace membership, role/module permission APIs, audit events and authorization middleware.
- App: login, invite acceptance, member list, role/permission admin, catalog settings and audit screens, role-aware navigation.
- Acceptance: user cannot call domain APIs before joining a workspace; backend rejects unauthorized module actions.

### Milestone 2 — Building Foundation
- BE: Building/Tower/Floor/Area/Stack/Apartment/BQT member APIs, apartment-code generation, contact visibility/retention and stack inheritance rules.
- App: Building profile, tower/floor/area, stack/apartment CRUD, member screens, search/filter and server error states.
- Acceptance: multiple authorized users see the same workspace records; edits are validated and persisted by BE.

### Milestone 3 — Task
- BE: Task CRUD, five statuses, priority validation, relations, overdue calculation and filter/sort/dashboard query.
- App: Task list/detail/forms, status/priority controls, filters and Home task widget.

### Milestone 4 — Finance
- BE: fund and transaction APIs, annual maintenance limits, calculations, validation and Finance permissions/audit.
- App: finance overview/cards, forms, transaction history and server-calculated summaries.

### Milestone 5 — Operations, Existing Inspection BE and Quick Capture
- BE: Technical Systems, Assets, Issues, Maintenance and Quick Capture APIs; validate relations and issue-from-inspection workflow. Integrate the existing Inspection/Acceptance BE into `/backend`; inventory its API/schema, align it with workspace identity, Admin-configured permissions and Supabase shared data (migrate existing records if needed), then add only missing endpoints/adapters.
- App: operations screens, checklist UI using the existing Inspection/Acceptance APIs, capture forms, photo selection and related-record navigation.

### Milestone 6 — Dashboard, Attachments and Backup/Export
- BE: workspace-scoped Dashboard/Insights, private R2 attachment APIs, on-demand and scheduled workspace backups, restore/export APIs, retention/quota handling.
- App: Dashboard, backup/admin screens, attachment upload/download progress, restore confirmation and error/status UX.
- Add concurrency conflicts, migrations, audit review, empty states, accessibility and operational documentation.

The sequence can be adjusted for dependencies, but each deliverable must include the BE contract/business rule and its App UI integration; do not build disconnected static screens.

---

## 16. MVP Acceptance Criteria (High-Level)

### General
- Login is required before any app feature or workspace data can be accessed.
- Core business CRUD uses authenticated backend APIs; Supabase Postgres is the authoritative shared database.
- User can create, view, edit, and delete supported records.
- Authorized workspace members see the same shared Building, Finance, Task and Operations records.
- Owner/Admin can invite members and configure role/module permissions; Editor/Viewer access follows the configured matrix.
- Owner/Admin can manage catalogs/checklists and review workspace audit events.
- Inspection/Acceptance continues to use the existing BE; invited members see and update the same workspace records according to Admin-configured permissions.
- Every API verifies membership and permission server-side; unauthorized users cannot access another workspace's data.
- App may cache API responses, but offline edits are not accepted as authoritative in MVP.
- No Supabase service-role key or permanent R2 credential is embedded in Android.

### Building
- User can create multiple towers.
- User can create floors under each tower.
- User can store 3 area values for each tower: Residential, Service, Community.
- User can create apartments with generated code in format `1205-A`.
- User can create Stack definitions per tower and apartment number.
- Apartments inherit Stack type and area by default.
- User can override apartment type/area if the implementation supports exception handling safely.
- Apartment status defaults to `Chưa xác định`.
- Exactly five apartment statuses are available.
- Contact fields only appear for `Chủ sở hữu sử dụng` and `Cho thuê`.
- Apartment list can search/filter.
- User can manage multiple BQT members.

### Finance
- Three fund types are available.
- Maintenance Fund calculates spent/remaining against annual limit.
- Planned spending is not counted as actual spending.
- Operation and BQT funds calculate current balance from opening balance + income − expense.
- Latest transaction is correctly identified.
- History is available.

### Task
- User can create tasks with title.
- Task status supports exactly five states.
- Default status To do; default priority Medium.
- Due-date overdue calculation works.
- Home shows a prioritized task subset.
- Task can exist independently or link to records.

### Operations
- User can create systems/assets/issues.
- Issues can link to assets.
- User can record maintenance and inspection data.
- Failed inspection items can optionally create Issues.

### Backup
- Backup is generated by BE from the authoritative Supabase workspace data and associated R2 attachments, not from an app-local Room database.
- Owner/Admin can view backup history and request an on-demand workspace backup; scheduled backup status is visible.
- Restore is Owner/Admin-only, confirmed, audited, workspace-scoped and validated before applying.
- Failed restore leaves the live workspace unchanged and preserves a pre-restore snapshot.
- Free-tier quota, Supabase pause behavior and the lack of provider automatic backups are documented.

### Backend and Permissions
- Backend provides CRUD/query APIs for every in-scope business module and server-authoritative calculations.
- Workspace membership/role/permission policies are enforced by Worker middleware and Supabase RLS.
- Admin changes and Finance edits/deletes are present in the audit trail.
- Owner/Admin can review workspace audit events in app.
- Stale concurrent updates return a conflict response and do not silently overwrite newer data.

---

## 17. Implementation Guidance for Codex

1. Read this specification before coding.
2. Treat sections marked as decisions/constraints as authoritative.
3. Implement core business rules/APIs in BE; keep the Android app as an authenticated UI client. Enforce workspace roles in BE and Supabase RLS.
4. Do not silently expand MVP scope.
5. Build a functional app with persistence and navigation, not a collection of disconnected UI screens.
6. Start with monorepo/auth/workspace/RBAC, then build each domain as a BE API + App UI slice: Building, Task, Finance, Operations, Dashboard/Quick Capture, Backup.
7. Keep calculations and status rules in testable business logic.
8. Use seed/sample data only for development/demo; provide a way to clear it.
9. If an ambiguity affects data model, UX behavior, or scope, list the ambiguity and ask rather than making a major assumption.
10. Keep the codebase maintainable and document setup/build/run instructions.
11. Add tests for:
    - Apartment code generation
    - Stack inheritance
    - Apartment status/contact conditional behavior
    - Maintenance Fund calculations
    - Operation/BQT Fund balances
    - Task overdue logic
    - Workspace RLS and role/module authorization (allowed and denied cases)
    - Invite acceptance/expiry and membership revocation
    - Backup generation/restore workspace isolation and failed-restore rollback
    - Stale concurrent update rejection
12. Deliver working app increments and explain how to build/run on an Android device or emulator.

### Recommended First Coding Task
Build one vertical slice that proves authentication, workspace authorization, backend persistence and the app/backend boundary:
- Monorepo with `/app` Android and `/backend` Cloudflare Worker.
- Supabase Auth, workspace/member/role/permission schema, RLS and an invite-only first workspace.
- Building → Tower → Floor → Stack → Apartment API with apartment code/status/contact rules.
- Compose login, Admin member/role screens, Building list/detail/forms and API repository.
- Verify two invited users see the same allowed records and a user outside the workspace receives `403`/no data.
- Add an Owner/Admin workspace backup to R2 and a safe restore test after the API slice works.

This validates data sharing and the BE authority boundary before adding Finance and Operations.

---

## 18. Decisions / Open Questions

These items are not fully locked and should be handled conservatively:

- Floor naming: whether the building uses B2/B1/G/1/... and how floor numbers should be encoded in apartment code.
- Cloud backup cadence and retention; current proposal is daily server-side snapshots plus Admin-triggered snapshots.
- Cloudflare R2 is the storage proposal; use Supabase Storage instead if that was intended.
- Free-tier Worker CPU/quota feasibility for server-side snapshots and restore must be proven in the backup vertical slice; if the free tier cannot complete reliable backups, use a paid plan or adjust the deployment target.
- Minimum Android version and actual device range; choose at scaffold based on target devices.
- Finance transaction categories: default list and customization.
- Maintenance Fund spending categories: default list and customization.
- Inspection templates: exact checklist contents.
- Document attachment file types and maximum size.
- App lock/biometric requirement.
- Whether Task should have reminders/local notifications (not currently required; do not add without confirmation).

Do not make these questions blockers for foundational implementation unless they directly affect the first vertical slice.

---

## 19. Product Summary

This app is an authenticated, online Android workspace for a condominium Management Board team. It stores shared building, finance, task and operations data in Supabase Postgres, with Cloudflare Workers APIs enforcing domain rules and workspace permissions. Cloudflare R2 stores private attachments and server-generated backups. The product does not replace the official management system, validate accounting, or provide real-time building monitoring.

Core pillars:
- **Collect** — capture shared building information, records and observations.
- **Connect** — link apartments, stacks, assets, issues, funds and tasks.
- **Understand** — surface workspace status, summaries and trends.
- **Act** — support follow-up through Tasks, priorities and records.
- **Govern access** — let Owner/Admin invite members and manage workspace permissions.

Keep the MVP lean, useful, authenticated, shared, persistent and recoverable. The backend is the source of truth; the Android app is the client for API-backed workflows.
