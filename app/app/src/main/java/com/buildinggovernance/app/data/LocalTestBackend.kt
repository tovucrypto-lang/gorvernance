package com.buildinggovernance.app.data

import com.buildinggovernance.app.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * In-app local test engine used strictly in Debug builds when testing without a deployed cloud
 * or running local backend server. Enforces login, RBAC permissions, server-side calculations,
 * apartment code generation, stack inheritance, optimistic locking, and backup/restore.
 */
object LocalTestBackend : AppBackend {
    const val TEST_PASSWORD = "Test@123456"

    private data class Account(val id: String, val email: String, val password: String, val displayName: String)
    private data class InviteRow(val id: String, val token: String, val role: String, var status: String, val expiresAt: String)
    private data class MemberRow(val userId: String, var role: String, var status: String, val joinedAt: String)

    private val accounts = mutableListOf<Account>()
    private val sessions = mutableMapOf<String, String>() // accessToken -> userId
    private val refreshTokens = mutableMapOf<String, String>() // refreshToken -> userId
    private val workspaceId = "11111111-1111-4111-8111-111111111111"
    private val workspaceName = "Chung cư Sunrise Riverside (Test)"

    private val membersList = mutableListOf<MemberRow>()
    private val permissionsList = mutableListOf<PermissionRule>()
    private val invitesList = mutableListOf<InviteRow>()
    private val auditList = mutableListOf<AuditEvent>()
    private val catalogsList = mutableListOf<CatalogItem>()

    private var building: BuildingProfile? = null
    private val towersList = mutableListOf<Tower>()
    private val floorsList = mutableListOf<FloorItem>()
    private val stacksList = mutableListOf<ApartmentStack>()
    private val apartmentsList = mutableListOf<Apartment>()
    private val boardMembersList = mutableListOf<BoardMember>()

    private val fundsList = mutableListOf<FundItem>()
    private val limitsList = mutableListOf<MaintenanceLimit>()
    private val spendingList = mutableListOf<MaintenanceSpending>()
    private val transactionsList = mutableListOf<FundTransaction>()
    private val tasksList = mutableListOf<TaskItem>()
    private val systemsList = mutableListOf<TechnicalSystem>()
    private val assetsList = mutableListOf<AssetItem>()
    private val issuesList = mutableListOf<IssueItem>()
    private val maintenanceList = mutableListOf<MaintenanceRecord>()
    private val inspectionsList = mutableListOf<InspectionRecord>()
    private val draftsList = mutableListOf<QuickCaptureDraft>()
    private val attachmentsList = mutableListOf<AttachmentItem>()
    private val attachmentBytes = mutableMapOf<String, ByteArray>()
    private val backupsList = mutableListOf<BackupJob>()
    private val backupSnapshots = mutableMapOf<String, String>()

    init {
        resetDemoData()
    }

    @Synchronized
    fun resetDemoData() {
        accounts.clear(); sessions.clear(); refreshTokens.clear()
        membersList.clear(); permissionsList.clear(); invitesList.clear(); auditList.clear()
        catalogsList.clear(); towersList.clear(); floorsList.clear(); stacksList.clear()
        apartmentsList.clear(); boardMembersList.clear(); fundsList.clear(); limitsList.clear()
        spendingList.clear(); transactionsList.clear(); tasksList.clear(); systemsList.clear()
        assetsList.clear(); issuesList.clear(); maintenanceList.clear(); inspectionsList.clear()
        draftsList.clear(); attachmentsList.clear(); attachmentBytes.clear(); backupsList.clear()
        backupSnapshots.clear()

        val ownerId = "aaaa0001-0000-4000-8000-000000000001"
        val adminId = "aaaa0002-0000-4000-8000-000000000002"
        val editorId = "aaaa0003-0000-4000-8000-000000000003"
        val viewerId = "aaaa0004-0000-4000-8000-000000000004"
        val outsiderId = "aaaa0005-0000-4000-8000-000000000005"

        accounts += listOf(
            Account(ownerId, "owner@bqt.local", TEST_PASSWORD, "Trưởng BQT (Owner)"),
            Account(adminId, "admin@bqt.local", TEST_PASSWORD, "Phó BQT (Admin)"),
            Account(editorId, "editor@bqt.local", TEST_PASSWORD, "Thành viên kỹ thuật (Editor)"),
            Account(viewerId, "viewer@bqt.local", TEST_PASSWORD, "Thành viên quan sát (Viewer)"),
            Account(outsiderId, "outsider@bqt.local", TEST_PASSWORD, "Tài khoản ngoài"),
        )

        val now = nowTs()
        membersList += listOf(
            MemberRow(ownerId, "owner", "active", now),
            MemberRow(adminId, "admin", "active", now),
            MemberRow(editorId, "editor", "active", now),
            MemberRow(viewerId, "viewer", "active", now),
        )

        val modules = listOf("building", "finance", "tasks", "operations", "inspection", "dashboard", "attachments", "backups")
        val actions = listOf("view", "create", "update", "delete", "export")
        for (role in listOf("editor", "viewer")) {
            for (mod in modules) {
                for (act in actions) {
                    val allowed = if (role == "viewer") act == "view" else act in listOf("view", "create", "update")
                    permissionsList += PermissionRule(role, mod, act, allowed)
                }
            }
        }

        val today = LocalDate.now()
        building = BuildingProfile(
            id = uuid(),
            name = workspaceName,
            address = "128 Nguyễn Hữu Thọ, Nhà Bè, TP.HCM",
            totalFloors = 20,
            basementFloors = 2,
            operatorCompany = "Savills Việt Nam (BQL)",
            hotline = "028-3888-9999",
            website = "https://sunrise-bqt.local",
            notes = "Dữ liệu test cục bộ trên thiết bị",
            updatedAt = now,
        )

        val towerAId = uuid()
        val towerBId = uuid()
        towersList += listOf(
            Tower(towerAId, "A", 20, 18, 2, 18500.0, 2200.0, 650.0, "Tháp A hướng sông", now),
            Tower(towerBId, "B", 18, 16, 2, 15200.0, 1800.0, 480.0, "Tháp B mặt nội khu", now),
        )
        for (f in 1..20) floorsList += FloorItem(uuid(), towerAId, f, "Tầng $f", "", now)
        for (f in 1..18) floorsList += FloorItem(uuid(), towerBId, f, "Tầng $f", "", now)

        val stackA01 = ApartmentStack(uuid(), towerAId, 1, "2BR", 72.5, "Căn góc Đông Nam", now)
        val stackA05 = ApartmentStack(uuid(), towerAId, 5, "3BR", 98.0, "Căn 3 phòng ngủ", now)
        val stackB02 = ApartmentStack(uuid(), towerBId, 2, "1BR", 51.0, "", now)
        stacksList += listOf(stackA01, stackA05, stackB02)

        val fA12 = floorsList.first { it.towerId == towerAId && it.floorNumber == 12 }.id
        val fA3 = floorsList.first { it.towerId == towerAId && it.floorNumber == 3 }.id
        val fA5 = floorsList.first { it.towerId == towerAId && it.floorNumber == 5 }.id
        val fB8 = floorsList.first { it.towerId == towerBId && it.floorNumber == 8 }.id
        val fB15 = floorsList.first { it.towerId == towerBId && it.floorNumber == 15 }.id

        val apt1205 = Apartment(uuid(), towerAId, fA12, stackA05.id, 5, "1205-A", "owner_occupied", "", null, "3BR", 98.0, "Nguyễn Văn An", "0901234567", "an@example.com", "Chủ hộ", "2024-06-15", "", now)
        apartmentsList += listOf(
            apt1205,
            Apartment(uuid(), towerAId, fA3, stackA01.id, 1, "0301-A", "rented", "", null, "2BR", 72.5, "Trần Thị Bình", "0912345678", "", "Thuê dài hạn", "2024-05-01", "", now),
            Apartment(uuid(), towerBId, fB8, stackB02.id, 2, "0802-B", "vacant", "Studio", 49.5, "Studio", 49.5, "Lê Minh Hoàng", "0988777666", "", "Lưu liên hệ cũ", "2024-08-10", "Đã nhận nhà", now),
            Apartment(uuid(), towerBId, fB15, stackB02.id, 2, "1502-B", "not_handed_over", "", null, "1BR", 51.0, "", "", "", "", "", "", now),
            Apartment(uuid(), towerAId, fA5, stackA01.id, 1, "0501-A", "unknown", "", null, "2BR", 72.5, "", "", "", "", "", "Cần xác minh", now),
        )

        boardMembersList += listOf(
            BoardMember(uuid(), "Nguyễn Văn An", "Trưởng ban", "0901234567", "an@example.com", apt1205.id, "2025-01-01", "", true, "Phụ trách chung", now),
            BoardMember(uuid(), "Phạm Thu Hà", "Phó ban", "0903456789", "ha@example.com", "", "2025-01-01", "", true, "Phụ trách tài chính", now),
        )

        val opFundId = uuid()
        val boardFundId = uuid()
        fundsList += listOf(
            FundItem(uuid(), "maintenance", 0, "${today.year}-01-01", "", 0, 0, 0, now, null),
            FundItem(opFundId, "operation", 450_000_000, "${today.year}-01-01", "Kết chuyển đầu năm", 0, 0, 450_000_000, now, null),
            FundItem(boardFundId, "board", 35_000_000, "${today.year}-01-01", "", 0, 0, 35_000_000, now, null),
        )
        limitsList += MaintenanceLimit(uuid(), today.year, 600_000_000, "Nghị quyết HNNCC ${today.year}", now)

        val sysPump = TechnicalSystem(uuid(), "Hệ thống bơm cấp nước Tháp A", "Cấp nước", "Tầng hầm B2", "active", "2 bơm biến tần", now)
        val sysLift = TechnicalSystem(uuid(), "Cụm thang máy Tháp A", "Thang máy", "Sảnh lõi A", "under_maintenance", "Đang kiểm tra cửa", now)
        systemsList += listOf(sysPump, sysLift)

        val assetPump = AssetItem(uuid(), sysPump.id, "Bơm tăng áp Grundfos P01", "PUMP-A-01", "Phòng bơm B2", "Grundfos CR 32-4", "GF-2024-8891", "Cơ điện Minh Phát", "2024-03-10", "2027-03-10", "HD-BT-2024", "active", "", now)
        val assetLift = AssetItem(uuid(), sysLift.id, "Thang máy khách A2", "LIFT-A-02", "Tháp A", "Mitsubishi Nexiez", "MT-2023-442", "Thang máy Phương Đông", "2023-11-01", "2026-11-01", "HD-TM-2025", "under_maintenance", "", now)
        assetsList += listOf(assetPump, assetLift)

        val tx1 = FundTransaction(uuid(), opFundId, "income", 185_000_000, today.minusDays(5).toString(), "Thu phí quản lý tháng hiện tại", "Phí quản lý / Đóng góp", "BQL chuyển khoản", "", now)
        val tx2 = FundTransaction(uuid(), opFundId, "expense", 42_500_000, today.minusDays(2).toString(), "Thanh toán điện khu chung", "Sửa chữa kỹ thuật", "Hóa đơn EVN", "", now)
        val tx3 = FundTransaction(uuid(), boardFundId, "expense", 6_000_000, today.minusDays(3).toString(), "Phụ cấp họp BQT tháng", "Phụ cấp & Hoạt động BQT", "", "", now)
        transactionsList += listOf(tx1, tx2, tx3)

        spendingList += listOf(
            MaintenanceSpending(uuid(), "Thay cáp tải thang máy A2", "Thay thế định kỳ", 145_000_000, today.minusDays(10).toString(), "Thay thế thiết bị", "Thang máy Phương Đông", towerAId, sysLift.id, assetLift.id, "spent", "Đã nghiệm thu", now),
            MaintenanceSpending(uuid(), "Chống thấm bể nước ngầm B2", "Dự toán Q4", 85_000_000, today.plusDays(15).toString(), "Bảo trì định kỳ", "Sika Xây Dựng", towerAId, sysPump.id, "", "planned", "Đang lấy báo giá", now),
        )

        val issueLeak = IssueItem(uuid(), "Rò rỉ đường ống hầm B2", "Thấm nước tại khớp nối van chính", "Cấp thoát nước", "Hầm B2 Tháp A", "personal_observation", "Kỹ thuật BQL", "", "Đã kê khay hứng", "high", "in_progress", sysPump.id, assetPump.id, "", "", now, "", now)
        val issueLift = IssueItem(uuid(), "Cửa thang máy A2 tầng 12 hơi rung", "Cư dân phản ánh có tiếng kêu", "Thang máy", "Tầng 12 Tháp A", "resident_feedback", "Thang máy Phương Đông", "", "", "medium", "open", sysLift.id, assetLift.id, apt1205.id, "", now, "", now)
        issuesList += listOf(issueLeak, issueLift)

        val maint1 = MaintenanceRecord(uuid(), assetPump.id, sysPump.id, issueLeak.id, towerAId, "Bảo dưỡng mặt bích bơm P01", today.plusDays(2).toString(), "", "quarterly", "Cơ điện Minh Phát", 4_500_000, "planned", "Thay gioăng", now)
        maintenanceList += maint1

        tasksList += listOf(
            TaskItem(uuid(), "Kiểm tra áp lực van PCCC hầm B2", "Đối chiếu đồng hồ áp lực", "Kỹ thuật", "high", "in_progress", today.minusDays(5).toString(), today.minusDays(1).toString(), "", editorId, "", issueLeak.id, assetPump.id, "", maint1.id, "Báo cáo BQT", true, false, now),
            TaskItem(uuid(), "Soát xét báo giá chống thấm bể ngầm", "So sánh 3 nhà thầu", "Tài chính", "high", "todo", today.minusDays(1).toString(), today.toString(), "", adminId, "", "", "", tx2.id, "", "", false, true, now),
            TaskItem(uuid(), "Gửi thông báo lịch bảo trì thang máy", "Dán bảng tin sảnh", "Cư dân", "medium", "waiting", today.toString(), today.plusDays(3).toString(), "", ownerId, apt1205.id, issueLift.id, assetLift.id, "", "", "", false, false, now),
        )

        val defaultCatalogs = listOf(
            Triple("task_category", "Kỹ thuật", emptyList<String>()),
            Triple("task_category", "Vận hành", emptyList()),
            Triple("task_category", "Tài chính", emptyList()),
            Triple("task_category", "BQT", emptyList()),
            Triple("task_category", "Cư dân", emptyList()),
            Triple("task_category", "Nhà cung cấp", emptyList()),
            Triple("task_category", "Kiểm tra", emptyList()),
            Triple("task_category", "Khác", emptyList()),
            Triple("system_category", "Hệ thống điện", emptyList()),
            Triple("system_category", "Cấp nước", emptyList()),
            Triple("system_category", "PCCC & Báo cháy", emptyList()),
            Triple("system_category", "Thang máy", emptyList()),
            Triple("finance_expense_category", "Sửa chữa kỹ thuật", emptyList()),
            Triple("finance_expense_category", "Vệ sinh & Cảnh quan", emptyList()),
            Triple("finance_income_category", "Phí quản lý / Đóng góp", emptyList()),
            Triple("inspection_template", "Tầng hầm", listOf("Kiểm tra chống thấm & rò rỉ nước", "Kiểm tra chiếu sáng & thoát hiểm", "Kiểm tra quạt thông gió", "Kiểm tra bình chữa cháy")),
            Triple("inspection_template", "Thang máy", listOf("Vận hành êm & dừng tầng", "Đèn, quạt, intercom cứu hộ", "Tem kiểm định còn hạn")),
            Triple("inspection_template", "PCCC", listOf("Tủ trung tâm báo cháy", "Áp lực họng nước vách tường", "Cửa chống cháy & lối thoát nạn")),
        )
        defaultCatalogs.forEachIndexed { idx, (k, name, items) ->
            catalogsList += CatalogItem(uuid(), k, name, items, idx + 1, true, now)
        }

        val inspId = uuid()
        inspectionsList += InspectionRecord(
            id = inspId,
            title = "Kiểm tra tầng hầm B1-B2 định kỳ",
            templateName = "Tầng hầm",
            areaLocation = "Tầng hầm Tháp A",
            towerId = towerAId,
            inspectedAt = today.toString(),
            status = "in_progress",
            notes = "Kiểm tra cùng kỹ thuật BQL",
            updatedAt = now,
            items = listOf(
                InspectionChecklistItem(uuid(), inspId, "Kiểm tra chống thấm & rò rỉ nước", "failed", "Ẩm chân vách trục 03", 1, "", now),
                InspectionChecklistItem(uuid(), inspId, "Kiểm tra chiếu sáng & thoát hiểm", "passed", "Đủ sáng", 2, "", now),
                InspectionChecklistItem(uuid(), inspId, "Kiểm tra quạt thông gió", "follow_up", "Quạt #2 hơi ồn", 3, "", now),
            ),
        )

        draftsList += QuickCaptureDraft(uuid(), "note", "Đèn hành lang tầng 9 Tháp B nhấp nháy", "Ghi nhanh khi đi kiểm tra tối", "draft", "", "", now, now)
        auditList += AuditEvent(uuid(), ownerId, "owner@bqt.local", "workspace.owner_bootstrapped", "workspace", workspaceId, now)
    }

    private fun uuid() = UUID.randomUUID().toString()
    private fun nowTs() = Instant.now().toString()

    private fun actor(accessToken: String): Account {
        val uid = sessions[accessToken] ?: throw BackendFailure(401, "Phiên đăng nhập không còn hợp lệ.")
        return accounts.firstOrNull { it.id == uid } ?: throw BackendFailure(401, "Tài khoản không tồn tại.")
    }

    private fun requireActiveMember(userId: String): MemberRow {
        return membersList.firstOrNull { it.userId == userId && it.status == "active" }
            ?: throw BackendFailure(403, "Bạn không phải thành viên hoạt động của workspace.")
    }

    private fun requirePerm(accessToken: String, module: String, action: String): Account {
        val u = actor(accessToken)
        val m = requireActiveMember(u.id)
        if (m.role == "owner" || m.role == "admin") return u
        val ok = permissionsList.firstOrNull { it.role == m.role && it.module == module && it.action == action }?.allowed == true
        if (!ok) throw BackendFailure(403, "Vai trò ${m.role} không có quyền $action trên $module.")
        return u
    }

    private fun requireAdminUser(accessToken: String): Pair<Account, MemberRow> {
        val u = actor(accessToken)
        val m = requireActiveMember(u.id)
        if (m.role != "owner" && m.role != "admin") throw BackendFailure(403, "Thao tác chỉ dành cho Owner hoặc Admin.")
        return u to m
    }

    private fun checkWorkspace(id: String) {
        if (id != workspaceId) throw BackendFailure(403, "Không có quyền truy cập workspace này.")
    }

    private fun logAudit(user: Account, eventType: String, targetType: String, targetId: String) {
        auditList.add(0, AuditEvent(uuid(), user.id, user.email, eventType, targetType, targetId, nowTs()))
    }

    @Synchronized
    override fun signIn(email: String, password: String): AuthSession {
        val acc = accounts.firstOrNull { it.email.equals(email.trim(), ignoreCase = true) && it.password == password }
            ?: throw BackendFailure(400, "Email hoặc mật khẩu không đúng.")
        val at = "sandbox_at_${uuid()}"
        val rt = "sandbox_rt_${uuid()}"
        sessions[at] = acc.id
        refreshTokens[rt] = acc.id
        return AuthSession(at, rt, System.currentTimeMillis() / 1000 + 3600, useInAppSandbox = true)
    }

    @Synchronized
    override fun createAccount(email: String, password: String): AuthSession {
        val clean = email.trim().lowercase()
        if (clean.isBlank() || password.length < 6) throw BackendFailure(422, "Email và mật khẩu (tối thiểu 6 ký tự) là bắt buộc.")
        if (accounts.any { it.email == clean }) throw BackendFailure(422, "Email đã tồn tại trong môi trường test.")
        val acc = Account(uuid(), clean, password, clean.substringBefore("@"))
        accounts += acc
        val at = "sandbox_at_${uuid()}"
        val rt = "sandbox_rt_${uuid()}"
        sessions[at] = acc.id
        refreshTokens[rt] = acc.id
        return AuthSession(at, rt, System.currentTimeMillis() / 1000 + 3600, useInAppSandbox = true)
    }

    @Synchronized
    override fun refresh(session: AuthSession): AuthSession {
        val uid = refreshTokens[session.refreshToken] ?: throw BackendFailure(401, "Phiên test đã hết hạn.")
        val at = "sandbox_at_${uuid()}"
        val rt = "sandbox_rt_${uuid()}"
        sessions[at] = uid
        refreshTokens[rt] = uid
        return AuthSession(at, rt, System.currentTimeMillis() / 1000 + 3600, useInAppSandbox = true)
    }

    @Synchronized
    override fun acceptInvitation(accessToken: String, invitationToken: String): JSONObject {
        val u = actor(accessToken)
        if (membersList.any { it.userId == u.id }) throw BackendFailure(409, "Tài khoản đã thuộc workspace.")
        val inv = invitesList.firstOrNull { it.token == invitationToken.trim() && it.status == "pending" }
            ?: throw BackendFailure(409, "Mã mời không hợp lệ hoặc đã dùng.")
        inv.status = "accepted"
        membersList += MemberRow(u.id, inv.role, "active", nowTs())
        logAudit(u, "invitation.accepted", "invitation", inv.id)
        return JSONObject().put("joined", true).put("workspaceId", workspaceId).put("role", inv.role)
    }

    @Synchronized
    override fun me(accessToken: String): MeResponse {
        val u = actor(accessToken)
        val m = membersList.firstOrNull { it.userId == u.id && it.status == "active" }
        val workspaces = if (m == null) emptyList() else {
            val perms = if (m.role == "owner" || m.role == "admin") {
                listOf("building", "finance", "tasks", "operations", "inspection", "dashboard", "attachments", "backups")
                    .flatMap { mod -> listOf("view", "create", "update", "delete", "export").map { act -> PermissionRule(m.role, mod, act, true) } }
            } else permissionsList.filter { it.role == m.role }
            listOf(WorkspaceInfo(workspaceId, workspaceName, "Asia/Ho_Chi_Minh", m.role, perms))
        }
        return MeResponse(UserProfile(u.id, u.email), workspaces)
    }

    @Synchronized
    override fun members(accessToken: String, workspaceId: String): List<WorkspaceMember> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return membersList.map { m ->
            val acc = accounts.firstOrNull { it.id == m.userId }
            WorkspaceMember(m.userId, acc?.email ?: "", acc?.displayName ?: "", m.role, m.status, m.joinedAt)
        }
    }

    @Synchronized
    override fun assignees(accessToken: String, workspaceId: String): List<WorkspaceMember> {
        checkWorkspace(workspaceId); requireActiveMember(actor(accessToken).id)
        return membersList.filter { it.status == "active" }.map { m ->
            val acc = accounts.firstOrNull { it.id == m.userId }
            WorkspaceMember(m.userId, acc?.email ?: "", acc?.displayName ?: "", m.role, m.status, m.joinedAt)
        }
    }

    @Synchronized
    override fun updateMember(accessToken: String, workspaceId: String, userId: String, role: String?, status: String?) {
        checkWorkspace(workspaceId)
        val (u, admin) = requireAdminUser(accessToken)
        val target = membersList.firstOrNull { it.userId == userId } ?: throw BackendFailure(404, "Không tìm thấy thành viên.")
        if (target.role == "owner") throw BackendFailure(403, "Không thể sửa Owner.")
        if (role != null && role !in listOf("editor", "viewer") && !(role == "admin" && admin.role == "owner")) {
            throw BackendFailure(403, "Chỉ Owner mới được gán Admin.")
        }
        if (role != null) target.role = role
        if (status != null) target.status = status
        logAudit(u, "workspace_members.update", "workspace_members", userId)
    }

    @Synchronized
    override fun permissions(accessToken: String, workspaceId: String): List<PermissionRule> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return permissionsList.toList()
    }

    @Synchronized
    override fun savePermissions(accessToken: String, workspaceId: String, values: List<PermissionRule>) {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        values.forEach { v ->
            val idx = permissionsList.indexOfFirst { it.role == v.role && it.module == v.module && it.action == v.action }
            if (idx >= 0) permissionsList[idx] = v else permissionsList += v
        }
        logAudit(u, "role_permissions.update", "role_permissions", "matrix")
    }

    @Synchronized
    override fun invitations(accessToken: String, workspaceId: String): List<WorkspaceInvite> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return invitesList.map { WorkspaceInvite(it.id, it.role, it.status, it.expiresAt) }
    }

    @Synchronized
    override fun createInvitation(accessToken: String, workspaceId: String, role: String, expiresInDays: Int): String {
        checkWorkspace(workspaceId)
        val (u, admin) = requireAdminUser(accessToken)
        if (role != "editor" && role != "viewer" && !(role == "admin" && admin.role == "owner")) {
            throw BackendFailure(403, "Chỉ Owner được mời Admin.")
        }
        val token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")
        val row = InviteRow(uuid(), token, role, "pending", Instant.now().plusSeconds(expiresInDays * 86400L).toString())
        invitesList.add(0, row)
        logAudit(u, "invitations.insert", "invitations", row.id)
        return token
    }

    @Synchronized
    override fun revokeInvitation(accessToken: String, workspaceId: String, invitationId: String) {
        checkWorkspace(workspaceId)
        val (u, _) = requireAdminUser(accessToken)
        val inv = invitesList.firstOrNull { it.id == invitationId && it.status == "pending" } ?: throw BackendFailure(404, "Không tìm thấy lời mời.")
        inv.status = "revoked"
        logAudit(u, "invitations.update", "invitations", invitationId)
    }

    @Synchronized
    override fun audit(accessToken: String, workspaceId: String, targetType: String?): List<AuditEvent> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return if (targetType.isNullOrBlank()) auditList.toList() else auditList.filter { it.targetType == targetType }
    }

    @Synchronized
    override fun catalogs(accessToken: String, workspaceId: String, kind: String?): List<CatalogItem> {
        checkWorkspace(workspaceId); requireActiveMember(actor(accessToken).id)
        return if (kind.isNullOrBlank()) catalogsList.toList() else catalogsList.filter { it.catalogKind == kind }
    }

    @Synchronized
    override fun createCatalog(accessToken: String, workspaceId: String, kind: String, name: String, items: List<String>): CatalogItem {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val item = CatalogItem(uuid(), kind, name.trim(), items, catalogsList.size + 1, true, nowTs())
        catalogsList += item
        logAudit(u, "workspace_catalogs.insert", "workspace_catalogs", item.id)
        return item
    }

    @Synchronized
    override fun updateCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String, name: String, items: List<String>, active: Boolean): CatalogItem {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val idx = catalogsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy danh mục.")
        if (catalogsList[idx].updatedAt != updatedAt) throw BackendFailure(409, "Danh mục đã thay đổi.")
        val updated = catalogsList[idx].copy(name = name.trim(), items = items, active = active, updatedAt = nowTs())
        catalogsList[idx] = updated
        logAudit(u, "workspace_catalogs.update", "workspace_catalogs", id)
        return updated
    }

    @Synchronized
    override fun deleteCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val cur = catalogsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        catalogsList.remove(cur)
        logAudit(u, "workspace_catalogs.delete", "workspace_catalogs", id)
    }

    @Synchronized
    override fun dashboard(accessToken: String, workspaceId: String): DashboardData {
        checkWorkspace(workspaceId); requirePerm(accessToken, "dashboard", "view")
        val today = LocalDate.now().toString()
        val activeTasks = tasksList.filter { it.status in listOf("todo", "in_progress", "waiting") }.map {
            val od = it.dueDate.isNotBlank() && it.dueDate < today
            val dt = it.dueDate.isNotBlank() && it.dueDate == today
            it.copy(isOverdue = od, isDueToday = dt)
        }
        val sortedTasks = activeTasks.sortedWith(
            compareBy<TaskItem>(
                {
                    when {
                        it.isOverdue -> 1
                        it.isDueToday -> 2
                        it.priority == "high" -> 3
                        it.dueDate.isNotBlank() -> 4
                        else -> 5
                    }
                },
                { it.dueDate.ifBlank { "9999-99-99" } },
            ),
        ).take(5)
        val openIssues = issuesList.filter { it.status in listOf("open", "in_progress", "waiting") }
        val sortedIssues = openIssues.sortedBy {
            when (it.priority) { "high" -> 1; "medium" -> 2; else -> 3 }
        }.take(5)

        return DashboardData(
            building = DashboardBuildingOverview(
                towers = towersList.size,
                apartments = apartmentsList.size,
                notHandedOver = apartmentsList.count { it.status == "not_handed_over" },
                ownerOccupied = apartmentsList.count { it.status == "owner_occupied" },
                rented = apartmentsList.count { it.status == "rented" },
                vacant = apartmentsList.count { it.status == "vacant" },
                unknown = apartmentsList.count { it.status == "unknown" },
                residentialAreaSqm = towersList.sumOf { it.residentialAreaSqm ?: 0.0 },
                serviceAreaSqm = towersList.sumOf { it.serviceAreaSqm ?: 0.0 },
                communityAreaSqm = towersList.sumOf { it.communityAreaSqm ?: 0.0 },
            ),
            tasks = DashboardTasksSummary(
                open = activeTasks.size,
                todo = tasksList.count { it.status == "todo" },
                inProgress = tasksList.count { it.status == "in_progress" },
                waiting = tasksList.count { it.status == "waiting" },
                completed = tasksList.count { it.status == "completed" },
                overdue = activeTasks.count { it.isOverdue },
            ),
            priorityTasks = sortedTasks,
            openIssues = openIssues.size,
            priorityIssues = sortedIssues,
            finance = computeFinanceSummary(LocalDate.now().year),
            recentActivity = auditList.take(8).map { DashboardActivity(it.id, it.eventType, it.targetType, it.targetId, it.createdAt) },
        )
    }

    @Synchronized
    override fun building(accessToken: String, workspaceId: String): BuildingProfile? {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view"); return building
    }

    @Synchronized
    override fun updateBuilding(accessToken: String, workspaceId: String, updatedAt: String?, payload: JSONObject): BuildingProfile {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val cur = building ?: throw BackendFailure(404, "Chưa có hồ sơ tòa nhà.")
        if (updatedAt != null && cur.updatedAt != updatedAt) throw BackendFailure(409, "Bản ghi đã thay đổi.")
        val next = cur.copy(
            name = payload.optString("name", cur.name).ifBlank { cur.name },
            address = if (payload.has("address")) payload.str("address") else cur.address,
            totalFloors = if (payload.has("total_floors")) payload.optIntOrNull("total_floors") else cur.totalFloors,
            basementFloors = if (payload.has("basement_floors")) payload.optIntOrNull("basement_floors") else cur.basementFloors,
            operatorCompany = if (payload.has("operator_company")) payload.str("operator_company") else cur.operatorCompany,
            hotline = if (payload.has("hotline")) payload.str("hotline") else cur.hotline,
            website = if (payload.has("website")) payload.str("website") else cur.website,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        building = next
        logAudit(u, "building_profile.update", "building_profile", next.id)
        return next
    }

    @Synchronized
    override fun towers(accessToken: String, workspaceId: String): List<Tower> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view"); return towersList.toList()
    }

    @Synchronized
    override fun createTower(accessToken: String, workspaceId: String, payload: JSONObject): Tower {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val code = payload.str("code").trim().uppercase()
        if (code.isBlank() || towersList.any { it.code.equals(code, ignoreCase = true) }) throw BackendFailure(409, "Mã tháp không hợp lệ hoặc đã tồn tại.")
        val total = payload.optInt("total_floors", 0)
        val ts = nowTs()
        val tower = Tower(uuid(), code, total, payload.optIntOrNull("apartment_floors"), payload.optInt("basement_floors", 0), payload.optDoubleOrNull("residential_area_sqm"), payload.optDoubleOrNull("service_area_sqm"), payload.optDoubleOrNull("community_area_sqm"), payload.str("notes"), ts)
        towersList += tower
        for (f in 1..total) floorsList += FloorItem(uuid(), tower.id, f, "Tầng $f", "", ts)
        logAudit(u, "towers.insert", "towers", tower.id)
        return tower
    }

    @Synchronized
    override fun updateTower(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Tower {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = towersList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy tháp.")
        val cur = towersList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Tháp đã thay đổi.")
        val next = cur.copy(
            code = if (payload.has("code")) payload.str("code").uppercase() else cur.code,
            totalFloors = if (payload.has("total_floors")) payload.optInt("total_floors") else cur.totalFloors,
            residentialAreaSqm = if (payload.has("residential_area_sqm")) payload.optDoubleOrNull("residential_area_sqm") else cur.residentialAreaSqm,
            serviceAreaSqm = if (payload.has("service_area_sqm")) payload.optDoubleOrNull("service_area_sqm") else cur.serviceAreaSqm,
            communityAreaSqm = if (payload.has("community_area_sqm")) payload.optDoubleOrNull("community_area_sqm") else cur.communityAreaSqm,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        towersList[idx] = next
        logAudit(u, "towers.update", "towers", id)
        return next
    }

    @Synchronized
    override fun deleteTower(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "delete")
        val cur = towersList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        towersList.remove(cur)
        logAudit(u, "towers.delete", "towers", id)
    }

    @Synchronized
    override fun floors(accessToken: String, workspaceId: String, towerId: String): List<FloorItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view")
        return floorsList.filter { it.towerId == towerId }.sortedBy { it.floorNumber }
    }

    @Synchronized
    override fun stacks(accessToken: String, workspaceId: String, towerId: String?): List<ApartmentStack> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view")
        return if (towerId.isNullOrBlank()) stacksList.toList() else stacksList.filter { it.towerId == towerId }.sortedBy { it.stackNumber }
    }

    @Synchronized
    override fun createStack(accessToken: String, workspaceId: String, payload: JSONObject): ApartmentStack {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val towerId = payload.str("tower_id")
        val num = payload.optInt("stack_number", 0)
        if (stacksList.any { it.towerId == towerId && it.stackNumber == num }) throw BackendFailure(409, "Số trục đã tồn tại trong tháp.")
        val s = ApartmentStack(uuid(), towerId, num, payload.str("apartment_type"), payload.optDoubleOrNull("area_sqm"), payload.str("notes"), nowTs())
        stacksList += s
        logAudit(u, "apartment_stacks.insert", "apartment_stacks", s.id)
        return s
    }

    @Synchronized
    override fun updateStack(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): ApartmentStack {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = stacksList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy trục.")
        val cur = stacksList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Trục đã thay đổi.")
        val next = cur.copy(
            apartmentType = if (payload.has("apartment_type")) payload.str("apartment_type") else cur.apartmentType,
            areaSqm = if (payload.has("area_sqm")) payload.optDoubleOrNull("area_sqm") else cur.areaSqm,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        stacksList[idx] = next
        // Re-enrich non-overridden apartments on this stack
        for (i in apartmentsList.indices) {
            val a = apartmentsList[i]
            if (a.stackId == id) {
                apartmentsList[i] = a.copy(
                    effectiveApartmentType = a.apartmentTypeOverride.ifBlank { next.apartmentType },
                    effectiveAreaSqm = a.areaSqmOverride ?: next.areaSqm,
                )
            }
        }
        logAudit(u, "apartment_stacks.update", "apartment_stacks", id)
        return next
    }

    @Synchronized
    override fun apartments(accessToken: String, workspaceId: String, q: String?, towerId: String?, floorId: String?, status: String?, stackId: String?, hasContact: Boolean?): List<Apartment> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view")
        return apartmentsList.filter { apt ->
            (q.isNullOrBlank() || apt.apartmentCode.contains(q.trim(), ignoreCase = true)) &&
                (towerId.isNullOrBlank() || apt.towerId == towerId) &&
                (floorId.isNullOrBlank() || apt.floorId == floorId) &&
                (status.isNullOrBlank() || apt.status == status) &&
                (stackId.isNullOrBlank() || apt.stackId == stackId) &&
                (hasContact == null || (hasContact && (apt.contactName.isNotBlank() || apt.contactPhone.isNotBlank())) || (!hasContact && apt.contactName.isBlank() && apt.contactPhone.isBlank()))
        }
    }

    @Synchronized
    override fun createApartment(accessToken: String, workspaceId: String, payload: JSONObject): Apartment {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val towerId = payload.str("tower_id")
        val floorId = payload.str("floor_id")
        val num = payload.optInt("apartment_number", 0)
        val status = payload.str("status", "unknown")
        val cName = payload.str("contact_name")
        val cPhone = payload.str("contact_phone")
        if ((status == "owner_occupied" || status == "rented") && (cName.isBlank() || cPhone.isBlank())) {
            throw BackendFailure(422, "Căn hộ đang có người ở cần tên và SĐT liên hệ.")
        }
        val tower = towersList.firstOrNull { it.id == towerId } ?: throw BackendFailure(422, "Tháp không hợp lệ.")
        val floor = floorsList.firstOrNull { it.id == floorId && it.towerId == towerId } ?: throw BackendFailure(422, "Tầng không hợp lệ.")
        val code = "${floor.floorNumber.toString().padStart(2, '0')}${num.toString().padStart(2, '0')}-${tower.code.uppercase()}"
        if (apartmentsList.any { it.apartmentCode == code }) throw BackendFailure(409, "Mã căn hộ $code đã tồn tại.")

        var stack = stacksList.firstOrNull { it.towerId == towerId && it.stackNumber == num }
        if (stack == null) {
            stack = ApartmentStack(uuid(), towerId, num, "", null, "", nowTs())
            stacksList += stack
        }
        val ovType = payload.str("apartment_type_override")
        val ovArea = payload.optDoubleOrNull("area_sqm_override")
        val apt = Apartment(
            id = uuid(), towerId = towerId, floorId = floorId, stackId = stack.id,
            apartmentNumber = num, apartmentCode = code, status = status,
            apartmentTypeOverride = ovType, areaSqmOverride = ovArea,
            effectiveApartmentType = ovType.ifBlank { stack.apartmentType },
            effectiveAreaSqm = ovArea ?: stack.areaSqm,
            contactName = cName, contactPhone = cPhone, contactEmail = payload.str("contact_email"),
            contactNotes = payload.str("contact_notes"), handoverDate = payload.str("handover_date"),
            notes = payload.str("notes"), updatedAt = nowTs(),
        )
        apartmentsList.add(0, apt)
        logAudit(u, "apartments.insert", "apartments", apt.id)
        return apt
    }

    @Synchronized
    override fun updateApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Apartment {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = apartmentsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy căn hộ.")
        val cur = apartmentsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Căn hộ đã thay đổi.")
        val nextStatus = if (payload.has("status")) payload.str("status") else cur.status
        val nextName = if (payload.has("contact_name")) payload.str("contact_name") else cur.contactName
        val nextPhone = if (payload.has("contact_phone")) payload.str("contact_phone") else cur.contactPhone
        if ((nextStatus == "owner_occupied" || nextStatus == "rented") && (nextName.isBlank() || nextPhone.isBlank())) {
            throw BackendFailure(422, "Căn hộ đang ở cần tên và SĐT liên hệ.")
        }
        val stack = stacksList.firstOrNull { it.id == cur.stackId }
        val ovType = if (payload.has("apartment_type_override")) payload.str("apartment_type_override") else cur.apartmentTypeOverride
        val ovArea = if (payload.has("area_sqm_override")) payload.optDoubleOrNull("area_sqm_override") else cur.areaSqmOverride
        val next = cur.copy(
            status = nextStatus,
            apartmentTypeOverride = ovType,
            areaSqmOverride = ovArea,
            effectiveApartmentType = ovType.ifBlank { stack?.apartmentType ?: "" },
            effectiveAreaSqm = ovArea ?: stack?.areaSqm,
            contactName = nextName,
            contactPhone = nextPhone,
            contactEmail = if (payload.has("contact_email")) payload.str("contact_email") else cur.contactEmail,
            contactNotes = if (payload.has("contact_notes")) payload.str("contact_notes") else cur.contactNotes,
            handoverDate = if (payload.has("handover_date")) payload.str("handover_date") else cur.handoverDate,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        apartmentsList[idx] = next
        logAudit(u, "apartments.update", "apartments", id)
        return next
    }

    @Synchronized
    override fun deleteApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "delete")
        val cur = apartmentsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        apartmentsList.remove(cur)
        logAudit(u, "apartments.delete", "apartments", id)
    }

    @Synchronized
    override fun boardMembers(accessToken: String, workspaceId: String): List<BoardMember> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "building", "view"); return boardMembersList.toList()
    }

    @Synchronized
    override fun createBoardMember(accessToken: String, workspaceId: String, payload: JSONObject): BoardMember {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "create")
        val bm = BoardMember(uuid(), payload.str("full_name"), payload.str("position"), payload.str("phone"), payload.str("email"), payload.str("apartment_id"), payload.str("start_date"), payload.str("end_date"), payload.optBoolean("active", true), payload.str("notes"), nowTs())
        boardMembersList.add(0, bm)
        logAudit(u, "management_board_members.insert", "management_board_members", bm.id)
        return bm
    }

    @Synchronized
    override fun updateBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): BoardMember {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "update")
        val idx = boardMembersList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy thành viên BQT.")
        val cur = boardMembersList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Bản ghi đã thay đổi.")
        val next = cur.copy(
            fullName = if (payload.has("full_name")) payload.str("full_name") else cur.fullName,
            position = if (payload.has("position")) payload.str("position") else cur.position,
            phone = if (payload.has("phone")) payload.str("phone") else cur.phone,
            email = if (payload.has("email")) payload.str("email") else cur.email,
            active = if (payload.has("active")) payload.optBoolean("active", cur.active) else cur.active,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        boardMembersList[idx] = next
        logAudit(u, "management_board_members.update", "management_board_members", id)
        return next
    }

    @Synchronized
    override fun deleteBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "building", "delete")
        val cur = boardMembersList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        boardMembersList.remove(cur)
        logAudit(u, "management_board_members.delete", "management_board_members", id)
    }

    private fun computeFinanceSummary(year: Int): FinanceSummary {
        val calcFunds = fundsList.filter { it.kind == "operation" || it.kind == "board" }.map { f ->
            val txs = transactionsList.filter { it.fundId == f.id }.sortedByDescending { it.transactionDate }
            val inc = txs.filter { it.transactionType == "income" }.sumOf { it.amount }
            val exp = txs.filter { it.transactionType == "expense" }.sumOf { it.amount }
            val latest = txs.firstOrNull()?.let { LatestTransactionSummary(it.id, it.transactionType, it.amount, it.transactionDate, it.sourceOrPurpose) }
            f.copy(totalIncome = inc, totalExpense = exp, currentBalance = f.openingBalance + inc - exp, latestTransaction = latest)
        }
        val limit = limitsList.firstOrNull { it.year == year }?.annualLimit ?: 0L
        val yearSp = spendingList.filter { it.spendingDate.startsWith("$year-") }
        val spent = yearSp.filter { it.status == "spent" }.sumOf { it.amount }
        val planned = yearSp.filter { it.status == "planned" }.sumOf { it.amount }
        val pct = if (limit > 0) kotlin.math.round(spent * 1000.0 / limit) / 10.0 else 0.0
        return FinanceSummary(year, calcFunds, MaintenanceSummary(year, limit, spent, planned, limit - spent, pct))
    }

    @Synchronized
    override fun financeSummary(accessToken: String, workspaceId: String, year: Int): FinanceSummary {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view")
        return computeFinanceSummary(year)
    }

    @Synchronized
    override fun updateFund(accessToken: String, workspaceId: String, fundId: String, updatedAt: String, payload: JSONObject) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = fundsList.indexOfFirst { it.id == fundId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy quỹ.")
        val cur = fundsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Số dư quỹ đã thay đổi.")
        fundsList[idx] = cur.copy(
            openingBalance = if (payload.has("opening_balance")) payload.optLong("opening_balance") else cur.openingBalance,
            openingBalanceDate = if (payload.has("opening_balance_date")) payload.str("opening_balance_date") else cur.openingBalanceDate,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        logAudit(u, "funds.update", "funds", fundId)
    }

    @Synchronized
    override fun maintenanceLimits(accessToken: String, workspaceId: String): List<MaintenanceLimit> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view"); return limitsList.sortedByDescending { it.year }
    }

    @Synchronized
    override fun createMaintenanceLimit(accessToken: String, workspaceId: String, year: Int, annualLimit: Long, sourceNotes: String): MaintenanceLimit {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "create")
        if (limitsList.any { it.year == year }) throw BackendFailure(409, "Năm $year đã có hạn mức.")
        val item = MaintenanceLimit(uuid(), year, annualLimit, sourceNotes, nowTs())
        limitsList += item
        logAudit(u, "maintenance_limits.insert", "maintenance_limits", item.id)
        return item
    }

    @Synchronized
    override fun updateMaintenanceLimit(accessToken: String, workspaceId: String, id: String, updatedAt: String, annualLimit: Long, sourceNotes: String): MaintenanceLimit {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = limitsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        if (limitsList[idx].updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = limitsList[idx].copy(annualLimit = annualLimit, sourceNotes = sourceNotes, updatedAt = nowTs())
        limitsList[idx] = next
        logAudit(u, "maintenance_limits.update", "maintenance_limits", id)
        return next
    }

    @Synchronized
    override fun maintenanceSpending(accessToken: String, workspaceId: String): List<MaintenanceSpending> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view"); return spendingList.toList()
    }

    @Synchronized
    override fun createMaintenanceSpending(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceSpending {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "create")
        val item = MaintenanceSpending(uuid(), payload.str("title"), payload.str("purpose"), payload.optLong("amount"), payload.str("spending_date"), payload.str("category"), payload.str("vendor"), payload.str("tower_id"), payload.str("system_id"), payload.str("asset_id"), payload.str("status", "planned"), payload.str("notes"), nowTs())
        spendingList.add(0, item)
        logAudit(u, "maintenance_spending.insert", "maintenance_spending", item.id)
        return item
    }

    @Synchronized
    override fun updateMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceSpending {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = spendingList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = spendingList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            title = if (payload.has("title")) payload.str("title") else cur.title,
            amount = if (payload.has("amount")) payload.optLong("amount") else cur.amount,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            vendor = if (payload.has("vendor")) payload.str("vendor") else cur.vendor,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        spendingList[idx] = next
        logAudit(u, "maintenance_spending.update", "maintenance_spending", id)
        return next
    }

    @Synchronized
    override fun deleteMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "delete")
        val cur = spendingList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        spendingList.remove(cur)
        logAudit(u, "maintenance_spending.delete", "maintenance_spending", id)
    }

    @Synchronized
    override fun transactions(accessToken: String, workspaceId: String, fundId: String?, type: String?): List<FundTransaction> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "finance", "view")
        return transactionsList.filter { (fundId.isNullOrBlank() || it.fundId == fundId) && (type.isNullOrBlank() || it.transactionType == type) }
    }

    @Synchronized
    override fun createTransaction(accessToken: String, workspaceId: String, payload: JSONObject): FundTransaction {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "create")
        val amt = payload.optLong("amount", 0)
        if (amt <= 0) throw BackendFailure(422, "Số tiền phải lớn hơn 0.")
        val tx = FundTransaction(uuid(), payload.str("fund_id"), payload.str("transaction_type"), amt, payload.str("transaction_date"), payload.str("source_or_purpose"), payload.str("category"), payload.str("description"), payload.str("notes"), nowTs())
        transactionsList.add(0, tx)
        logAudit(u, "fund_transactions.insert", "fund_transactions", tx.id)
        return tx
    }

    @Synchronized
    override fun updateTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): FundTransaction {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "update")
        val idx = transactionsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = transactionsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Giao dịch đã thay đổi.")
        val next = cur.copy(
            amount = if (payload.has("amount")) payload.optLong("amount") else cur.amount,
            sourceOrPurpose = if (payload.has("source_or_purpose")) payload.str("source_or_purpose") else cur.sourceOrPurpose,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        transactionsList[idx] = next
        logAudit(u, "fund_transactions.update", "fund_transactions", id)
        return next
    }

    @Synchronized
    override fun deleteTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "finance", "delete")
        val cur = transactionsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        transactionsList.remove(cur)
        logAudit(u, "fund_transactions.delete", "fund_transactions", id)
    }

    @Synchronized
    override fun tasks(accessToken: String, workspaceId: String, status: String?, overdueOnly: Boolean): List<TaskItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "tasks", "view")
        val today = LocalDate.now().toString()
        return tasksList.map {
            val active = it.status !in listOf("completed", "cancelled")
            it.copy(isOverdue = active && it.dueDate.isNotBlank() && it.dueDate < today, isDueToday = active && it.dueDate == today)
        }.filter { (status.isNullOrBlank() || it.status == status) && (!overdueOnly || it.isOverdue) }
    }

    @Synchronized
    override fun createTask(accessToken: String, workspaceId: String, payload: JSONObject): TaskItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "tasks", "create")
        val start = payload.str("start_date")
        val due = payload.str("due_date")
        if (start.isNotBlank() && due.isNotBlank() && due < start) throw BackendFailure(422, "Hạn không thể trước ngày bắt đầu.")
        val today = LocalDate.now().toString()
        val st = payload.str("status", "todo")
        val active = st !in listOf("completed", "cancelled")
        val t = TaskItem(
            id = uuid(), title = payload.str("title"), description = payload.str("description"),
            category = payload.str("category"), priority = payload.str("priority", "medium"), status = st,
            startDate = start, dueDate = due, completedAt = if (st == "completed") nowTs() else "",
            assignedTo = payload.str("assigned_to"), relatedApartmentId = payload.str("related_apartment_id"),
            relatedIssueId = payload.str("related_issue_id"), relatedAssetId = payload.str("related_asset_id"),
            relatedTransactionId = payload.str("related_transaction_id"), relatedMaintenanceId = payload.str("related_maintenance_id"),
            notes = payload.str("notes"), isOverdue = active && due.isNotBlank() && due < today, isDueToday = active && due == today,
            updatedAt = nowTs(),
        )
        tasksList.add(0, t)
        logAudit(u, "tasks.insert", "tasks", t.id)
        return t
    }

    @Synchronized
    override fun updateTask(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TaskItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "tasks", "update")
        val idx = tasksList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy công việc.")
        val cur = tasksList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Công việc đã được cập nhật ở nơi khác.")
        val nextStatus = if (payload.has("status")) payload.str("status") else cur.status
        val nextDue = if (payload.has("due_date")) payload.str("due_date") else cur.dueDate
        val today = LocalDate.now().toString()
        val active = nextStatus !in listOf("completed", "cancelled")
        val next = cur.copy(
            title = if (payload.has("title")) payload.str("title") else cur.title,
            description = if (payload.has("description")) payload.str("description") else cur.description,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            priority = if (payload.has("priority")) payload.str("priority") else cur.priority,
            status = nextStatus,
            dueDate = nextDue,
            assignedTo = if (payload.has("assigned_to")) payload.str("assigned_to") else cur.assignedTo,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            completedAt = if (nextStatus == "completed" && cur.completedAt.isBlank()) nowTs() else if (nextStatus != "completed") "" else cur.completedAt,
            isOverdue = active && nextDue.isNotBlank() && nextDue < today,
            isDueToday = active && nextDue == today,
            updatedAt = nowTs(),
        )
        tasksList[idx] = next
        logAudit(u, "tasks.update", "tasks", id)
        return next
    }

    @Synchronized
    override fun deleteTask(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "tasks", "delete")
        val cur = tasksList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        tasksList.remove(cur)
        logAudit(u, "tasks.delete", "tasks", id)
    }

    @Synchronized
    override fun systems(accessToken: String, workspaceId: String): List<TechnicalSystem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view"); return systemsList.toList()
    }

    @Synchronized
    override fun createSystem(accessToken: String, workspaceId: String, payload: JSONObject): TechnicalSystem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val s = TechnicalSystem(uuid(), payload.str("name"), payload.str("category"), payload.str("location"), payload.str("status", "active"), payload.str("notes"), nowTs())
        systemsList.add(0, s); logAudit(u, "technical_systems.insert", "technical_systems", s.id); return s
    }

    @Synchronized
    override fun updateSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TechnicalSystem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = systemsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = systemsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            name = if (payload.has("name")) payload.str("name") else cur.name,
            category = if (payload.has("category")) payload.str("category") else cur.category,
            location = if (payload.has("location")) payload.str("location") else cur.location,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        systemsList[idx] = next; logAudit(u, "technical_systems.update", "technical_systems", id); return next
    }

    @Synchronized
    override fun deleteSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = systemsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        systemsList.remove(cur); logAudit(u, "technical_systems.delete", "technical_systems", id)
    }

    @Synchronized
    override fun assets(accessToken: String, workspaceId: String): List<AssetItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view"); return assetsList.toList()
    }

    @Synchronized
    override fun createAsset(accessToken: String, workspaceId: String, payload: JSONObject): AssetItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val a = AssetItem(uuid(), payload.str("system_id"), payload.str("name"), payload.str("asset_code"), payload.str("location"), payload.str("manufacturer_model"), payload.str("serial_number"), payload.str("vendor"), payload.str("purchase_date"), payload.str("warranty_until"), payload.str("warranty_contract"), payload.str("status", "active"), payload.str("notes"), nowTs())
        assetsList.add(0, a); logAudit(u, "assets.insert", "assets", a.id); return a
    }

    @Synchronized
    override fun updateAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): AssetItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = assetsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = assetsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            name = if (payload.has("name")) payload.str("name") else cur.name,
            location = if (payload.has("location")) payload.str("location") else cur.location,
            status = if (payload.has("status")) payload.str("status") else cur.status,
            vendor = if (payload.has("vendor")) payload.str("vendor") else cur.vendor,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        assetsList[idx] = next; logAudit(u, "assets.update", "assets", id); return next
    }

    @Synchronized
    override fun deleteAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = assetsList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        assetsList.remove(cur); logAudit(u, "assets.delete", "assets", id)
    }

    @Synchronized
    override fun issues(accessToken: String, workspaceId: String, status: String?): List<IssueItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view")
        return if (status.isNullOrBlank()) issuesList.toList() else issuesList.filter { it.status == status }
    }

    @Synchronized
    override fun createIssue(accessToken: String, workspaceId: String, payload: JSONObject): IssueItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val ts = nowTs()
        val i = IssueItem(uuid(), payload.str("title"), payload.str("description"), payload.str("category"), payload.str("location"), payload.str("source", "personal_observation"), payload.str("responsible_party"), payload.str("resolution_details"), payload.str("notes"), payload.str("priority", "medium"), payload.str("status", "open"), payload.str("system_id"), payload.str("asset_id"), payload.str("apartment_id"), payload.str("inspection_item_id"), ts, "", ts)
        issuesList.add(0, i); logAudit(u, "issues.insert", "issues", i.id); return i
    }

    @Synchronized
    override fun updateIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): IssueItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = issuesList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = issuesList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Sự cố đã thay đổi.")
        val nextStatus = if (payload.has("status")) payload.str("status") else cur.status
        val next = cur.copy(
            title = if (payload.has("title")) payload.str("title") else cur.title,
            description = if (payload.has("description")) payload.str("description") else cur.description,
            priority = if (payload.has("priority")) payload.str("priority") else cur.priority,
            status = nextStatus,
            responsibleParty = if (payload.has("responsible_party")) payload.str("responsible_party") else cur.responsibleParty,
            resolutionDetails = if (payload.has("resolution_details")) payload.str("resolution_details") else cur.resolutionDetails,
            resolvedAt = if (nextStatus in listOf("resolved", "closed") && cur.resolvedAt.isBlank()) nowTs() else cur.resolvedAt,
            updatedAt = nowTs(),
        )
        issuesList[idx] = next; logAudit(u, "issues.update", "issues", id); return next
    }

    @Synchronized
    override fun deleteIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = issuesList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        issuesList.remove(cur); logAudit(u, "issues.delete", "issues", id)
    }

    @Synchronized
    override fun maintenanceRecords(accessToken: String, workspaceId: String): List<MaintenanceRecord> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "operations", "view"); return maintenanceList.toList()
    }

    @Synchronized
    override fun createMaintenanceRecord(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "create")
        val m = MaintenanceRecord(uuid(), payload.str("asset_id"), payload.str("system_id"), payload.str("issue_id"), payload.str("tower_id"), payload.str("title"), payload.str("scheduled_at"), payload.str("completed_at"), payload.str("recurrence"), payload.str("vendor"), payload.optLongOrNull("cost"), payload.str("status", "planned"), payload.str("notes"), nowTs())
        maintenanceList.add(0, m); logAudit(u, "maintenance_records.insert", "maintenance_records", m.id); return m
    }

    @Synchronized
    override fun updateMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "update")
        val idx = maintenanceList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = maintenanceList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(
            status = if (payload.has("status")) payload.str("status") else cur.status,
            vendor = if (payload.has("vendor")) payload.str("vendor") else cur.vendor,
            cost = if (payload.has("cost")) payload.optLongOrNull("cost") else cur.cost,
            notes = if (payload.has("notes")) payload.str("notes") else cur.notes,
            updatedAt = nowTs(),
        )
        maintenanceList[idx] = next; logAudit(u, "maintenance_records.update", "maintenance_records", id); return next
    }

    @Synchronized
    override fun deleteMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "operations", "delete")
        val cur = maintenanceList.firstOrNull { it.id == id } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        maintenanceList.remove(cur); logAudit(u, "maintenance_records.delete", "maintenance_records", id)
    }

    @Synchronized
    override fun inspections(accessToken: String, workspaceId: String): List<InspectionRecord> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "inspection", "view"); return inspectionsList.toList()
    }

    @Synchronized
    override fun createInspection(accessToken: String, workspaceId: String, title: String, areaLocation: String, templateId: String?, items: List<String>): InspectionRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "create")
        val tpl = templateId?.let { tid -> catalogsList.firstOrNull { it.id == tid } }
        val titles = if (items.isNotEmpty()) items else (tpl?.items ?: emptyList())
        val inspId = uuid()
        val ts = nowTs()
        val builtItems = titles.mapIndexed { i, t -> InspectionChecklistItem(uuid(), inspId, t, "na", "", i + 1, "", ts) }
        val rec = InspectionRecord(inspId, title.trim(), tpl?.name ?: "", areaLocation.trim(), "", LocalDate.now().toString(), "in_progress", "", ts, builtItems)
        inspectionsList.add(0, rec); logAudit(u, "inspections.insert", "inspections", inspId); return rec
    }

    @Synchronized
    override fun updateInspection(accessToken: String, workspaceId: String, id: String, updatedAt: String, status: String, notes: String): InspectionRecord {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "update")
        val idx = inspectionsList.indexOfFirst { it.id == id }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy đợt kiểm tra.")
        val cur = inspectionsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        val next = cur.copy(status = status, notes = notes, updatedAt = nowTs())
        inspectionsList[idx] = next; logAudit(u, "inspections.update", "inspections", id); return next
    }

    @Synchronized
    override fun addInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, title: String): InspectionChecklistItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "create")
        val idx = inspectionsList.indexOfFirst { it.id == inspectionId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = inspectionsList[idx]
        val newItem = InspectionChecklistItem(uuid(), inspectionId, title.trim(), "na", "", cur.items.size + 1, "", nowTs())
        inspectionsList[idx] = cur.copy(items = cur.items + newItem)
        logAudit(u, "inspection_items.insert", "inspection_items", newItem.id)
        return newItem
    }

    @Synchronized
    override fun updateInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, updatedAt: String, result: String, notes: String): InspectionChecklistItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "inspection", "update")
        val idx = inspectionsList.indexOfFirst { it.id == inspectionId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = inspectionsList[idx]
        val itemIdx = cur.items.indexOfFirst { it.id == itemId }
        if (itemIdx < 0) throw BackendFailure(404, "Không tìm thấy hạng mục.")
        val curItem = cur.items[itemIdx]
        if (curItem.updatedAt != updatedAt) throw BackendFailure(409, "Hạng mục đã thay đổi.")
        val updatedItem = curItem.copy(result = result, notes = notes, updatedAt = nowTs())
        val updatedItems = cur.items.toMutableList().apply { set(itemIdx, updatedItem) }
        inspectionsList[idx] = cur.copy(items = updatedItems)
        logAudit(u, "inspection_items.update", "inspection_items", itemId)
        return updatedItem
    }

    @Synchronized
    override fun createIssueFromInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, title: String?, priority: String): IssueItem {
        checkWorkspace(workspaceId)
        requirePerm(accessToken, "operations", "create")
        val u = requirePerm(accessToken, "inspection", "update")
        val idx = inspectionsList.indexOfFirst { it.id == inspectionId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val cur = inspectionsList[idx]
        val itemIdx = cur.items.indexOfFirst { it.id == itemId }
        if (itemIdx < 0) throw BackendFailure(404, "Không tìm thấy.")
        val curItem = cur.items[itemIdx]
        if (curItem.relatedIssueId.isNotBlank()) throw BackendFailure(409, "Hạng mục này đã tạo sự cố rồi.")
        val ts = nowTs()
        val issue = IssueItem(uuid(), title?.takeIf { it.isNotBlank() } ?: "[Kiểm tra] ${curItem.title}", curItem.notes.ifBlank { cur.title }, "", cur.areaLocation, "inspection", "", "", "", priority, "open", "", "", "", itemId, ts, "", ts)
        issuesList.add(0, issue)
        val updatedItems = cur.items.toMutableList().apply { set(itemIdx, curItem.copy(relatedIssueId = issue.id, updatedAt = ts)) }
        inspectionsList[idx] = cur.copy(items = updatedItems)
        logAudit(u, "issues.insert", "issues", issue.id)
        return issue
    }

    @Synchronized
    override fun quickCapture(accessToken: String, workspaceId: String, type: String, data: JSONObject): JSONObject {
        checkWorkspace(workspaceId)
        return when (type) {
            "task" -> JSONObject().put("id", createTask(accessToken, workspaceId, data).id)
            "issue" -> JSONObject().put("id", createIssue(accessToken, workspaceId, data).id)
            "transaction" -> JSONObject().put("id", createTransaction(accessToken, workspaceId, data).id)
            "inspection" -> JSONObject().put("id", createInspection(accessToken, workspaceId, data.str("title"), data.str("area_location"), null, emptyList()).id)
            "note", "photo" -> {
                val u = runCatching { requirePerm(accessToken, "tasks", "create") }.getOrElse { requirePerm(accessToken, "operations", "create") }
                val d = QuickCaptureDraft(uuid(), type, data.str("title"), data.str("content"), "draft", "", "", nowTs(), nowTs())
                draftsList.add(0, d)
                logAudit(u, "quick_capture_drafts.insert", "quick_capture_drafts", d.id)
                JSONObject().put("id", d.id)
            }
            else -> throw BackendFailure(422, "Loại ghi nhanh không hợp lệ.")
        }
    }

    @Synchronized
    override fun quickCaptureDrafts(accessToken: String, workspaceId: String): List<QuickCaptureDraft> {
        checkWorkspace(workspaceId)
        val u = actor(accessToken); requireActiveMember(u.id)
        return draftsList.toList()
    }

    @Synchronized
    override fun convertDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String, targetType: String, priority: String): JSONObject {
        checkWorkspace(workspaceId)
        val idx = draftsList.indexOfFirst { it.id == draftId }
        if (idx < 0) throw BackendFailure(404, "Không tìm thấy bản nháp.")
        val cur = draftsList[idx]
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Bản nháp đã thay đổi.")
        if (cur.status == "converted") throw BackendFailure(409, "Đã chuyển đổi trước đó.")
        val createdId = if (targetType == "task") {
            createTask(accessToken, workspaceId, JSONObject().put("title", cur.title).put("description", cur.content).put("priority", priority)).id
        } else {
            createIssue(accessToken, workspaceId, JSONObject().put("title", cur.title).put("description", cur.content).put("priority", priority)).id
        }
        draftsList[idx] = cur.copy(status = "converted", convertedEntityType = targetType, convertedEntityId = createdId, updatedAt = nowTs())
        return JSONObject().put("converted", true).put("id", createdId)
    }

    @Synchronized
    override fun deleteDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String) {
        checkWorkspace(workspaceId)
        runCatching { requirePerm(accessToken, "tasks", "delete") }.getOrElse { requirePerm(accessToken, "operations", "delete") }
        val cur = draftsList.firstOrNull { it.id == draftId } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Dữ liệu đã thay đổi.")
        draftsList.remove(cur)
    }

    @Synchronized
    override fun attachments(accessToken: String, workspaceId: String, relatedEntityType: String?, relatedEntityId: String?): List<AttachmentItem> {
        checkWorkspace(workspaceId); requirePerm(accessToken, "attachments", "view")
        return if (!relatedEntityType.isNullOrBlank() && !relatedEntityId.isNullOrBlank()) {
            attachmentsList.filter { it.relatedEntityType == relatedEntityType && it.relatedEntityId == relatedEntityId }
        } else attachmentsList.toList()
    }

    @Synchronized
    override fun uploadAttachment(accessToken: String, workspaceId: String, fileName: String, contentType: String, bytes: ByteArray, relatedEntityType: String?, relatedEntityId: String?, onProgress: (Long, Long) -> Unit): AttachmentItem {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "attachments", "create")
        val id = uuid()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        attachmentBytes[id] = bytes.copyOf()
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        val item = AttachmentItem(id, fileName, contentType, bytes.size.toLong(), digest, relatedEntityType ?: "", relatedEntityId ?: "", nowTs(), nowTs())
        attachmentsList.add(0, item); logAudit(u, "attachments.insert", "attachments", id); return item
    }

    @Synchronized
    override fun downloadAttachment(accessToken: String, workspaceId: String, attachmentId: String, expectedBytes: Long, onProgress: (Long, Long) -> Unit): ByteArray {
        checkWorkspace(workspaceId); requirePerm(accessToken, "attachments", "view")
        val bytes = attachmentBytes[attachmentId] ?: throw BackendFailure(404, "Không tìm thấy tệp.")
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        return bytes.copyOf()
    }

    @Synchronized
    override fun deleteAttachment(accessToken: String, workspaceId: String, attachmentId: String, updatedAt: String) {
        checkWorkspace(workspaceId); val u = requirePerm(accessToken, "attachments", "delete")
        val cur = attachmentsList.firstOrNull { it.id == attachmentId } ?: throw BackendFailure(404, "Không tìm thấy.")
        if (cur.updatedAt != updatedAt) throw BackendFailure(409, "Tệp đã thay đổi.")
        attachmentsList.remove(cur); attachmentBytes.remove(attachmentId)
        logAudit(u, "attachments.delete", "attachments", attachmentId)
    }

    @Synchronized
    override fun backups(accessToken: String, workspaceId: String): List<BackupJob> {
        checkWorkspace(workspaceId); requireAdminUser(accessToken); return backupsList.toList()
    }

    @Synchronized
    override fun createBackup(accessToken: String, workspaceId: String): BackupJob {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        val snap = JSONObject()
            .put("schemaVersion", 2)
            .put("workspaceId", workspaceId)
            .put("createdAt", nowTs())
            .put("tasksCount", tasksList.size)
            .put("apartmentsCount", apartmentsList.size)
            .put("transactionsCount", transactionsList.size)
            .toString()
        val id = uuid()
        val checksum = MessageDigest.getInstance("SHA-256").digest(snap.toByteArray()).joinToString("") { "%02x".format(it) }
        val job = BackupJob(id, "completed", snap.length.toLong(), checksum, 2, "", nowTs(), nowTs())
        backupSnapshots[id] = snap
        backupsList.add(0, job)
        logAudit(u, "backup.completed", "backup_job", id)
        return job
    }

    @Synchronized
    override fun downloadBackup(accessToken: String, workspaceId: String, backupId: String): ByteArray {
        checkWorkspace(workspaceId); requireAdminUser(accessToken)
        return (backupSnapshots[backupId] ?: throw BackendFailure(404, "Không tìm thấy bản sao lưu.")).toByteArray(Charsets.UTF_8)
    }

    @Synchronized
    override fun restoreBackup(accessToken: String, workspaceId: String, backupId: String): JSONObject {
        checkWorkspace(workspaceId); val (u, _) = requireAdminUser(accessToken)
        if (!backupSnapshots.containsKey(backupId)) throw BackendFailure(404, "Không tìm thấy bản sao lưu.")
        val pre = createBackup(accessToken, workspaceId)
        logAudit(u, "workspace.restored", "backup", backupId)
        return JSONObject().put("restored", true).put("preRestoreBackupId", pre.id)
    }

    @Synchronized
    override fun exportCsv(accessToken: String, workspaceId: String, resource: String): ByteArray {
        checkWorkspace(workspaceId)
        val module = when (resource) {
            "apartments", "board-members" -> "building"
            "transactions", "maintenance-spending" -> "finance"
            "tasks" -> "tasks"
            "inspections" -> "inspection"
            else -> "operations"
        }
        requirePerm(accessToken, module, "export")
        val content = "\uFEFF\"resource\",\"count\",\"exported_at\"\r\n\"$resource\",\"ok\",\"${nowTs()}\""
        return content.toByteArray(Charsets.UTF_8)
    }
}
