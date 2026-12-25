package com.buildinggovernance.app.data

import android.net.Uri
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class HttpAppBackend : AppBackend {

    override fun signIn(email: String, password: String): AuthSession {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val payload = JSONObject().put("email", email.trim()).put("password", password)
        val response = requestJson(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/token?grant_type=password",
            method = "POST",
            body = payload.toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        return response.toSession(response.optLong("expires_in", 3600))
    }

    override fun createAccount(email: String, password: String): AuthSession? {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val response = requestJson(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/signup",
            method = "POST",
            body = JSONObject().put("email", email.trim()).put("password", password).toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        if (response.optString("access_token").isBlank()) return null
        return response.toSession(response.optLong("expires_in", 3600))
    }

    override fun refresh(session: AuthSession): AuthSession {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val response = requestJson(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/token?grant_type=refresh_token",
            method = "POST",
            body = JSONObject().put("refresh_token", session.refreshToken).toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        return response.toSession(response.optLong("expires_in", 3600))
    }

    override fun acceptInvitation(accessToken: String, invitationToken: String): JSONObject = requestJson(
        url = apiUrl("/v1/invitations/accept"),
        method = "POST",
        body = JSONObject().put("token", invitationToken.trim()).toString(),
        headers = authHeader(accessToken),
    )

    override fun me(accessToken: String): MeResponse {
        requireConfigured(BuildConfig.API_BASE_URL, "API_BASE_URL")
        val res = requestJson(url = apiUrl("/v1/me"), method = "GET", headers = authHeader(accessToken))
        return JsonMappers.parseMe(res)
    }

    override fun createWorkspace(
        accessToken: String,
        name: String,
        address: String,
        totalFloors: Int?,
        basementFloors: Int?,
        operatorCompany: String,
        hotline: String,
        notes: String,
    ): WorkspaceInfo {
        val payload = JSONObject().put("name", name.trim())
        if (address.isNotBlank()) payload.put("address", address.trim())
        if (totalFloors != null) payload.put("totalFloors", totalFloors)
        if (basementFloors != null) payload.put("basementFloors", basementFloors)
        if (operatorCompany.isNotBlank()) payload.put("operatorCompany", operatorCompany.trim())
        if (hotline.isNotBlank()) payload.put("hotline", hotline.trim())
        if (notes.isNotBlank()) payload.put("notes", notes.trim())
        val res = requestJson(
            url = apiUrl("/v1/workspaces"),
            method = "POST",
            body = payload.toString(),
            headers = authHeader(accessToken),
        )
        val ws = res.optJSONObject("workspace") ?: JSONObject()
        val perms = ws.optJSONArray("permissions").toObjectList().map { p ->
            PermissionRule(
                role = ws.str("role"),
                module = p.str("module"),
                action = p.str("action"),
                allowed = p.optBoolean("allowed", true),
            )
        }
        return WorkspaceInfo(
            id = ws.str("id"),
            name = ws.str("name"),
            timezone = ws.str("timezone", "Asia/Ho_Chi_Minh"),
            role = ws.str("role", "admin"),
            boardPosition = ws.str("boardPosition", "Admin chung"),
            isSystemAdmin = ws.optBoolean("isSystemAdmin", true),
            pendingAdminTransfer = null,
            permissions = perms,
        )
    }

    override fun globalTransferCandidates(accessToken: String): List<WorkspaceMember> =
        requestJson(url = apiUrl("/v1/admin/transfer-candidates"), method = "GET", headers = authHeader(accessToken))
            .optJSONArray("members").toObjectList().map(JsonMappers::parseMember)

    override fun updateMyProfile(
        accessToken: String,
        displayName: String?,
        phone: String?,
        avatarUrl: String?,
        clearAvatar: Boolean,
    ): UserProfile {
        val payload = JSONObject()
        displayName?.let { payload.put("displayName", it) }
        phone?.let { payload.put("phone", it) }
        if (clearAvatar) {
            payload.put("avatarUrl", JSONObject.NULL)
        } else {
            avatarUrl?.let { payload.put("avatarUrl", it) }
        }
        val res = requestJson(
            url = apiUrl("/v1/me/profile"),
            method = "PATCH",
            body = payload.toString(),
            headers = authHeader(accessToken),
        )
        return JsonMappers.parseUserProfile(res.optJSONObject("user") ?: JSONObject())
    }

    override fun changePassword(accessToken: String, currentPassword: String, newPassword: String) {
        requestJson(
            url = apiUrl("/v1/me/password"),
            method = "POST",
            body = JSONObject()
                .put("currentPassword", currentPassword)
                .put("newPassword", newPassword)
                .toString(),
            headers = authHeader(accessToken),
        )
    }

    override fun requestPasswordReset(email: String): String {
        requireConfigured(BuildConfig.SUPABASE_URL, "SUPABASE_URL")
        requireConfigured(BuildConfig.SUPABASE_ANON_KEY, "SUPABASE_ANON_KEY")
        val clean = email.trim()
        if (clean.isBlank() || !clean.contains("@")) {
            throw BackendFailure(422, "Vui lòng nhập email hợp lệ để khôi phục mật khẩu.")
        }
        requestJson(
            url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/recover",
            method = "POST",
            body = JSONObject().put("email", clean).toString(),
            headers = mapOf("apikey" to BuildConfig.SUPABASE_ANON_KEY),
        )
        return "Đã gửi hướng dẫn đặt lại mật khẩu tới $clean. Vui lòng kiểm tra hộp thư đến hoặc Spam."
    }

    override fun members(accessToken: String, workspaceId: String): List<WorkspaceMember> =
        requestJson(workspaceUrl(workspaceId, "members"), "GET", headers = authHeader(accessToken))
            .optJSONArray("members").toObjectList().map(JsonMappers::parseMember)

    override fun assignees(accessToken: String, workspaceId: String): List<WorkspaceMember> =
        requestJson(workspaceUrl(workspaceId, "assignees"), "GET", headers = authHeader(accessToken))
            .optJSONArray("members").toObjectList().map(JsonMappers::parseMember)

    override fun createMemberAccount(
        accessToken: String,
        workspaceId: String,
        email: String,
        password: String,
        role: String,
        fullName: String,
        phone: String,
        apartmentCode: String,
    ): WorkspaceMember {
        val body = JSONObject()
            .put("email", email.trim().lowercase())
            .put("password", password)
            .put("role", role.trim())
        if (fullName.isNotBlank()) body.put("fullName", fullName.trim())
        if (phone.isNotBlank()) body.put("phone", phone.trim())
        if (apartmentCode.isNotBlank()) body.put("apartmentCode", apartmentCode.trim())
        val res = requestJson(
            url = workspaceUrl(workspaceId, "members"),
            method = "POST",
            body = body.toString(),
            headers = authHeader(accessToken),
        )
        return JsonMappers.parseMember(res.optJSONObject("member") ?: JSONObject())
    }

    override fun updateMember(
        accessToken: String,
        workspaceId: String,
        userId: String,
        role: String?,
        status: String?,
        boardPosition: String?,
        isSystemAdmin: Boolean?,
        apartmentCode: String?,
        phone: String?,
        fullName: String?,
    ) {
        val body = JSONObject()
        role?.let { body.put("role", it) }
        status?.let { body.put("status", it) }
        boardPosition?.let { body.put("boardPosition", it) }
        isSystemAdmin?.let { body.put("isSystemAdmin", it) }
        apartmentCode?.let { body.put("apartmentCode", it) }
        phone?.let { body.put("phone", it) }
        fullName?.let { body.put("fullName", it) }
        requestJson(
            url = workspaceUrl(workspaceId, "members/${Uri.encode(userId)}"),
            method = "PATCH",
            body = body.toString(),
            headers = authHeader(accessToken),
        )
    }

    override fun permissions(accessToken: String, workspaceId: String): List<PermissionRule> =
        requestJson(workspaceUrl(workspaceId, "permissions"), "GET", headers = authHeader(accessToken))
            .optJSONArray("permissions").toObjectList().map(JsonMappers::parsePermission)

    override fun savePermissions(accessToken: String, workspaceId: String, values: List<PermissionRule>) {
        requestJson(
            url = workspaceUrl(workspaceId, "permissions"),
            method = "PUT",
            body = JSONObject().put("permissions", JsonMappers.permissionsToJson(values)).toString(),
            headers = authHeader(accessToken),
        )
    }

    override fun invitations(accessToken: String, workspaceId: String): List<WorkspaceInvite> =
        requestJson(workspaceUrl(workspaceId, "invitations"), "GET", headers = authHeader(accessToken))
            .optJSONArray("invitations").toObjectList().map(JsonMappers::parseInvite)

    override fun createInvitation(
        accessToken: String,
        workspaceId: String,
        role: String,
        expiresInDays: Int,
        email: String,
        phone: String,
        apartmentCode: String,
        fullName: String,
    ): String {
        val body = JSONObject().put("role", role).put("expiresInDays", expiresInDays)
        if (fullName.isNotBlank()) body.put("fullName", fullName.trim())
        if (email.isNotBlank()) body.put("email", email.trim().lowercase())
        if (phone.isNotBlank()) body.put("phone", phone.trim())
        if (apartmentCode.isNotBlank()) body.put("apartmentCode", apartmentCode.trim())
        return requestJson(
            url = workspaceUrl(workspaceId, "invitations"),
            method = "POST",
            body = body.toString(),
            headers = authHeader(accessToken),
        ).optString("token")
    }

    override fun revokeInvitation(accessToken: String, workspaceId: String, invitationId: String) {
        requestJson(
            url = workspaceUrl(workspaceId, "invitations/${Uri.encode(invitationId)}"),
            method = "PATCH",
            body = JSONObject().put("status", "revoked").toString(),
            headers = authHeader(accessToken),
        )
    }

    override fun adminTransferStatus(accessToken: String, workspaceId: String): AdminTransferRequest? {
        val pending = requestJson(workspaceUrl(workspaceId, "admin-transfer"), "GET", headers = authHeader(accessToken))
            .optJSONObject("pending")
        return pending?.let(JsonMappers::parseAdminTransfer)
    }

    override fun requestAdminTransfer(accessToken: String, workspaceId: String, targetUserId: String): AdminTransferRequest {
        val res = requestJson(
            url = workspaceUrl(workspaceId, "admin-transfer"),
            method = "POST",
            body = JSONObject().put("targetUserId", targetUserId).toString(),
            headers = authHeader(accessToken),
        )
        return JsonMappers.parseAdminTransfer(res.optJSONObject("request") ?: JSONObject())
    }

    override fun respondAdminTransfer(accessToken: String, workspaceId: String, requestId: String, accept: Boolean) {
        val action = if (accept) "accept" else "reject"
        requestJson(
            url = workspaceUrl(workspaceId, "admin-transfer/${Uri.encode(requestId)}/$action"),
            method = "POST",
            body = JSONObject().toString(),
            headers = authHeader(accessToken),
        )
    }

    override fun cancelAdminTransfer(accessToken: String, workspaceId: String, requestId: String) {
        requestJson(
            url = workspaceUrl(workspaceId, "admin-transfer/${Uri.encode(requestId)}"),
            method = "DELETE",
            headers = authHeader(accessToken),
        )
    }

    override fun audit(accessToken: String, workspaceId: String, targetType: String?): List<AuditEvent> {
        val query = if (!targetType.isNullOrBlank()) "?target_type=${Uri.encode(targetType)}&limit=150" else "?limit=150"
        return requestJson(workspaceUrl(workspaceId, "audit$query"), "GET", headers = authHeader(accessToken))
            .optJSONArray("events").toObjectList().map(JsonMappers::parseAudit)
    }

    override fun catalogs(accessToken: String, workspaceId: String, kind: String?): List<CatalogItem> {
        val query = if (!kind.isNullOrBlank()) "?catalog_kind=${Uri.encode(kind)}" else ""
        return records(accessToken, workspaceId, "catalogs$query").map(JsonMappers::parseCatalog)
    }

    override fun createCatalog(accessToken: String, workspaceId: String, kind: String, name: String, items: List<String>): CatalogItem {
        val payload = JSONObject().put("catalog_kind", kind).put("name", name.trim())
        if (items.isNotEmpty()) payload.put("items", JSONArray(items))
        return JsonMappers.parseCatalog(createRecord(accessToken, workspaceId, "catalogs", payload))
    }

    override fun updateCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String, name: String, items: List<String>, active: Boolean): CatalogItem {
        val payload = JSONObject().put("name", name.trim()).put("items", JSONArray(items)).put("active", active)
        return JsonMappers.parseCatalog(patchRecord(accessToken, workspaceId, "catalogs", id, updatedAt, payload))
    }

    override fun deleteCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "catalogs", id, updatedAt)
    }

    override fun dashboard(accessToken: String, workspaceId: String): DashboardData {
        val obj = requestJson(workspaceUrl(workspaceId, "dashboard"), "GET", headers = authHeader(accessToken))
            .optJSONObject("dashboard") ?: JSONObject()
        return JsonMappers.parseDashboard(obj)
    }

    override fun building(accessToken: String, workspaceId: String): BuildingProfile? =
        requestJson(workspaceUrl(workspaceId, "building"), "GET", headers = authHeader(accessToken))
            .optJSONObject("building")?.let(JsonMappers::parseBuilding)

    override fun updateBuilding(accessToken: String, workspaceId: String, updatedAt: String?, payload: JSONObject): BuildingProfile {
        val headers = if (updatedAt.isNullOrBlank()) authHeader(accessToken) else authIfMatch(accessToken, updatedAt)
        val res = requestJson(
            url = workspaceUrl(workspaceId, "building"),
            method = if (updatedAt.isNullOrBlank()) "PUT" else "PATCH",
            body = payload.toString(),
            headers = headers,
        )
        return JsonMappers.parseBuilding(res.optJSONObject("building") ?: JSONObject())
    }

    override fun towers(accessToken: String, workspaceId: String): List<Tower> =
        records(accessToken, workspaceId, "towers?limit=100").map(JsonMappers::parseTower)

    override fun createTower(accessToken: String, workspaceId: String, payload: JSONObject): Tower =
        JsonMappers.parseTower(createRecord(accessToken, workspaceId, "towers", payload))

    override fun updateTower(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Tower =
        JsonMappers.parseTower(patchRecord(accessToken, workspaceId, "towers", id, updatedAt, payload))

    override fun deleteTower(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "towers", id, updatedAt)
    }

    override fun floors(accessToken: String, workspaceId: String, towerId: String): List<FloorItem> =
        records(accessToken, workspaceId, "floors?tower_id=${Uri.encode(towerId)}&limit=200").map(JsonMappers::parseFloor)

    override fun createFloor(accessToken: String, workspaceId: String, towerId: String, floorNumber: Int): FloorItem =
        JsonMappers.parseFloor(
            createRecord(
                accessToken,
                workspaceId,
                "floors",
                JSONObject()
                    .put("tower_id", towerId)
                    .put("floor_number", floorNumber)
                    .put("floor_label", "Tầng $floorNumber"),
            ),
        )

    override fun stacks(accessToken: String, workspaceId: String, towerId: String?): List<ApartmentStack> {
        val q = if (!towerId.isNullOrBlank()) "?tower_id=${Uri.encode(towerId)}&limit=200" else "?limit=200"
        return records(accessToken, workspaceId, "stacks$q").map(JsonMappers::parseStack)
    }

    override fun createStack(accessToken: String, workspaceId: String, payload: JSONObject): ApartmentStack =
        JsonMappers.parseStack(createRecord(accessToken, workspaceId, "stacks", payload))

    override fun updateStack(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): ApartmentStack =
        JsonMappers.parseStack(patchRecord(accessToken, workspaceId, "stacks", id, updatedAt, payload))

    override fun apartments(
        accessToken: String,
        workspaceId: String,
        q: String?,
        towerId: String?,
        floorId: String?,
        status: String?,
        stackId: String?,
        hasContact: Boolean?,
    ): List<Apartment> {
        val params = buildList {
            add("limit=1000")
            if (!q.isNullOrBlank()) add("q=${Uri.encode(q)}")
            if (!towerId.isNullOrBlank()) add("tower_id=${Uri.encode(towerId)}")
            if (!floorId.isNullOrBlank()) add("floor_id=${Uri.encode(floorId)}")
            if (!status.isNullOrBlank()) add("status=${Uri.encode(status)}")
            if (!stackId.isNullOrBlank()) add("stack_id=${Uri.encode(stackId)}")
            if (hasContact != null) add("has_contact=$hasContact")
        }.joinToString("&")
        return records(accessToken, workspaceId, "apartments?$params").map(JsonMappers::parseApartment)
    }

    override fun createApartment(accessToken: String, workspaceId: String, payload: JSONObject): Apartment =
        JsonMappers.parseApartment(createRecord(accessToken, workspaceId, "apartments", payload))

    override fun updateApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Apartment =
        JsonMappers.parseApartment(patchRecord(accessToken, workspaceId, "apartments", id, updatedAt, payload))

    override fun deleteApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "apartments", id, updatedAt)
    }

    override fun boardMembers(accessToken: String, workspaceId: String): List<BoardMember> =
        records(accessToken, workspaceId, "board-members?limit=200").map(JsonMappers::parseBoardMember)

    override fun createBoardMember(accessToken: String, workspaceId: String, payload: JSONObject): BoardMember =
        JsonMappers.parseBoardMember(createRecord(accessToken, workspaceId, "board-members", payload))

    override fun updateBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): BoardMember =
        JsonMappers.parseBoardMember(patchRecord(accessToken, workspaceId, "board-members", id, updatedAt, payload))

    override fun deleteBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "board-members", id, updatedAt)
    }

    override fun financeSummary(accessToken: String, workspaceId: String, year: Int): FinanceSummary =
        JsonMappers.parseFinanceSummary(requestJson(workspaceUrl(workspaceId, "finance/summary?year=$year"), "GET", headers = authHeader(accessToken)))

    override fun updateFund(accessToken: String, workspaceId: String, fundId: String, updatedAt: String, payload: JSONObject) {
        patchRecord(accessToken, workspaceId, "funds", fundId, updatedAt, payload)
    }

    override fun maintenanceBalanceHistory(accessToken: String, workspaceId: String): List<MaintenanceBalanceHistoryEntry> =
        runCatching { audit(accessToken, workspaceId, "funds") }
            .getOrDefault(emptyList())
            .map { ev ->
                MaintenanceBalanceHistoryEntry(
                    id = ev.id,
                    previousBalance = null,
                    newBalance = 0L,
                    recordedDate = ev.createdAt.take(10),
                    notes = "Cập nhật số dư Quỹ bảo trì",
                    actorName = ev.actorEmail.ifBlank { ev.actorId },
                    updatedAt = ev.createdAt,
                )
            }

    override fun maintenanceLimits(accessToken: String, workspaceId: String): List<MaintenanceLimit> =
        records(accessToken, workspaceId, "maintenance-limits?limit=50").map(JsonMappers::parseMaintenanceLimit)

    override fun maintenanceLimitHistory(accessToken: String, workspaceId: String, year: Int?): List<MaintenanceLimitHistoryEntry> =
        runCatching { audit(accessToken, workspaceId, "maintenance_limits") }
            .getOrDefault(emptyList())
            .map { ev ->
                MaintenanceLimitHistoryEntry(
                    id = ev.id,
                    year = year ?: java.time.LocalDate.now().year,
                    previousLimit = null,
                    newLimit = 0L,
                    sourceNotes = if (ev.eventType.endsWith(".insert")) "Thiết lập hạn mức" else "Cập nhật hạn mức",
                    actorName = ev.actorEmail.ifBlank { ev.actorId },
                    updatedAt = ev.createdAt,
                )
            }

    override fun createMaintenanceLimit(accessToken: String, workspaceId: String, year: Int, annualLimit: Long, sourceNotes: String): MaintenanceLimit {
        val payload = JSONObject().put("year", year).put("annual_limit", annualLimit)
        if (sourceNotes.isNotBlank()) payload.put("source_notes", sourceNotes.trim())
        return JsonMappers.parseMaintenanceLimit(createRecord(accessToken, workspaceId, "maintenance-limits", payload))
    }

    override fun updateMaintenanceLimit(accessToken: String, workspaceId: String, id: String, updatedAt: String, annualLimit: Long, sourceNotes: String): MaintenanceLimit {
        val payload = JSONObject().put("annual_limit", annualLimit).put("source_notes", sourceNotes.trim().ifBlank { JSONObject.NULL })
        return JsonMappers.parseMaintenanceLimit(patchRecord(accessToken, workspaceId, "maintenance-limits", id, updatedAt, payload))
    }

    override fun maintenanceSpending(accessToken: String, workspaceId: String): List<MaintenanceSpending> =
        records(accessToken, workspaceId, "maintenance-spending?limit=200").map(JsonMappers::parseMaintenanceSpending)

    override fun createMaintenanceSpending(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceSpending =
        JsonMappers.parseMaintenanceSpending(createRecord(accessToken, workspaceId, "maintenance-spending", payload))

    override fun updateMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceSpending =
        JsonMappers.parseMaintenanceSpending(patchRecord(accessToken, workspaceId, "maintenance-spending", id, updatedAt, payload))

    override fun deleteMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "maintenance-spending", id, updatedAt)
    }

    override fun transactions(accessToken: String, workspaceId: String, fundId: String?, type: String?): List<FundTransaction> {
        val params = buildList {
            add("limit=200")
            if (!fundId.isNullOrBlank()) add("fund_id=${Uri.encode(fundId)}")
            if (!type.isNullOrBlank()) add("transaction_type=${Uri.encode(type)}")
        }.joinToString("&")
        return records(accessToken, workspaceId, "transactions?$params").map(JsonMappers::parseTransaction)
    }

    override fun createTransaction(accessToken: String, workspaceId: String, payload: JSONObject): FundTransaction =
        JsonMappers.parseTransaction(createRecord(accessToken, workspaceId, "transactions", payload))

    override fun updateTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): FundTransaction =
        JsonMappers.parseTransaction(patchRecord(accessToken, workspaceId, "transactions", id, updatedAt, payload))

    override fun deleteTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "transactions", id, updatedAt)
    }

    override fun tasks(accessToken: String, workspaceId: String, status: String?, overdueOnly: Boolean): List<TaskItem> {
        val params = buildList {
            add("limit=200")
            if (!status.isNullOrBlank()) add("status=${Uri.encode(status)}")
            if (overdueOnly) add("overdue=true")
        }.joinToString("&")
        return records(accessToken, workspaceId, "tasks?$params").map(JsonMappers::parseTask)
    }

    override fun createTask(accessToken: String, workspaceId: String, payload: JSONObject): TaskItem =
        JsonMappers.parseTask(createRecord(accessToken, workspaceId, "tasks", payload))

    override fun updateTask(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TaskItem =
        JsonMappers.parseTask(patchRecord(accessToken, workspaceId, "tasks", id, updatedAt, payload))

    override fun deleteTask(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "tasks", id, updatedAt)
    }

    override fun systems(accessToken: String, workspaceId: String): List<TechnicalSystem> =
        records(accessToken, workspaceId, "systems?limit=200").map(JsonMappers::parseSystem)

    override fun createSystem(accessToken: String, workspaceId: String, payload: JSONObject): TechnicalSystem =
        JsonMappers.parseSystem(createRecord(accessToken, workspaceId, "systems", payload))

    override fun updateSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TechnicalSystem =
        JsonMappers.parseSystem(patchRecord(accessToken, workspaceId, "systems", id, updatedAt, payload))

    override fun deleteSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "systems", id, updatedAt)
    }

    override fun assets(accessToken: String, workspaceId: String): List<AssetItem> =
        records(accessToken, workspaceId, "assets?limit=200").map(JsonMappers::parseAsset)

    override fun createAsset(accessToken: String, workspaceId: String, payload: JSONObject): AssetItem =
        JsonMappers.parseAsset(createRecord(accessToken, workspaceId, "assets", payload))

    override fun updateAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): AssetItem =
        JsonMappers.parseAsset(patchRecord(accessToken, workspaceId, "assets", id, updatedAt, payload))

    override fun deleteAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "assets", id, updatedAt)
    }

    override fun issues(accessToken: String, workspaceId: String, status: String?): List<IssueItem> {
        val q = if (!status.isNullOrBlank()) "?status=${Uri.encode(status)}&limit=200" else "?limit=200"
        return records(accessToken, workspaceId, "issues$q").map(JsonMappers::parseIssue)
    }

    override fun createIssue(accessToken: String, workspaceId: String, payload: JSONObject): IssueItem =
        JsonMappers.parseIssue(createRecord(accessToken, workspaceId, "issues", payload))

    override fun updateIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): IssueItem =
        JsonMappers.parseIssue(patchRecord(accessToken, workspaceId, "issues", id, updatedAt, payload))

    override fun deleteIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "issues", id, updatedAt)
    }

    override fun maintenanceRecords(accessToken: String, workspaceId: String): List<MaintenanceRecord> =
        records(accessToken, workspaceId, "maintenance?limit=200").map(JsonMappers::parseMaintenanceRecord)

    override fun createMaintenanceRecord(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceRecord =
        JsonMappers.parseMaintenanceRecord(createRecord(accessToken, workspaceId, "maintenance", payload))

    override fun updateMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceRecord =
        JsonMappers.parseMaintenanceRecord(patchRecord(accessToken, workspaceId, "maintenance", id, updatedAt, payload))

    override fun deleteMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "maintenance", id, updatedAt)
    }

    override fun inspections(accessToken: String, workspaceId: String): List<InspectionRecord> =
        records(accessToken, workspaceId, "inspections").map(JsonMappers::parseInspection)

    override fun createInspection(accessToken: String, workspaceId: String, title: String, areaLocation: String, templateId: String?, items: List<String>): InspectionRecord {
        val payload = JSONObject().put("title", title.trim())
        if (areaLocation.isNotBlank()) payload.put("area_location", areaLocation.trim())
        if (!templateId.isNullOrBlank()) payload.put("template_id", templateId)
        if (items.isNotEmpty()) payload.put("items", JSONArray(items))
        return JsonMappers.parseInspection(createRecord(accessToken, workspaceId, "inspections", payload))
    }

    override fun updateInspection(accessToken: String, workspaceId: String, id: String, updatedAt: String, status: String, notes: String): InspectionRecord {
        val payload = JSONObject().put("status", status)
        if (notes.isNotBlank()) payload.put("notes", notes.trim())
        return JsonMappers.parseInspection(patchRecord(accessToken, workspaceId, "inspections", id, updatedAt, payload))
    }

    override fun addInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, title: String): InspectionChecklistItem {
        val rec = createRecord(accessToken, workspaceId, "inspections/${Uri.encode(inspectionId)}/items", JSONObject().put("title", title.trim()))
        return JsonMappers.parseInspectionItem(rec)
    }

    override fun updateInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, updatedAt: String, result: String, notes: String): InspectionChecklistItem {
        val payload = JSONObject().put("result", result)
        payload.put("notes", notes.trim().ifBlank { JSONObject.NULL })
        val res = requestJson(
            url = workspaceUrl(workspaceId, "inspections/${Uri.encode(inspectionId)}/items/${Uri.encode(itemId)}"),
            method = "PATCH",
            body = payload.toString(),
            headers = authIfMatch(accessToken, updatedAt),
        )
        return JsonMappers.parseInspectionItem(res.optJSONObject("record") ?: JSONObject())
    }

    override fun createIssueFromInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, title: String?, priority: String): IssueItem {
        val payload = JSONObject().put("priority", priority)
        if (!title.isNullOrBlank()) payload.put("title", title.trim())
        val res = requestJson(
            url = workspaceUrl(workspaceId, "inspections/${Uri.encode(inspectionId)}/items/${Uri.encode(itemId)}/issue"),
            method = "POST",
            body = payload.toString(),
            headers = authHeader(accessToken),
        )
        return JsonMappers.parseIssue(res.optJSONObject("issue") ?: JSONObject())
    }

    override fun quickCapture(accessToken: String, workspaceId: String, type: String, data: JSONObject): JSONObject = requestJson(
        url = workspaceUrl(workspaceId, "quick-captures"),
        method = "POST",
        body = JSONObject().put("type", type).put("data", data).toString(),
        headers = authHeader(accessToken),
    ).optJSONObject("record") ?: JSONObject()

    override fun quickCaptureDrafts(accessToken: String, workspaceId: String): List<QuickCaptureDraft> =
        requestJson(workspaceUrl(workspaceId, "quick-captures"), "GET", headers = authHeader(accessToken))
            .optJSONArray("drafts").toObjectList().map(JsonMappers::parseDraft)

    override fun convertDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String, targetType: String, priority: String): JSONObject = requestJson(
        url = workspaceUrl(workspaceId, "quick-captures/${Uri.encode(draftId)}/convert"),
        method = "POST",
        body = JSONObject().put("targetType", targetType).put("priority", priority).toString(),
        headers = authIfMatch(accessToken, updatedAt),
    )

    override fun deleteDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "quick-captures", draftId, updatedAt)
    }

    override fun attachments(accessToken: String, workspaceId: String, relatedEntityType: String?, relatedEntityId: String?): List<AttachmentItem> {
        val q = if (!relatedEntityType.isNullOrBlank() && !relatedEntityId.isNullOrBlank()) {
            "?related_entity_type=${Uri.encode(relatedEntityType)}&related_entity_id=${Uri.encode(relatedEntityId)}"
        } else ""
        return requestJson(workspaceUrl(workspaceId, "attachments$q"), "GET", headers = authHeader(accessToken))
            .optJSONArray("attachments").toObjectList().map(JsonMappers::parseAttachment)
    }

    override fun uploadAttachment(
        accessToken: String,
        workspaceId: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        relatedEntityType: String?,
        relatedEntityId: String?,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): AttachmentItem {
        val connection = (URL(workspaceUrl(workspaceId, "attachments")).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 120_000
            doOutput = true
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("X-File-Name", Uri.encode(fileName, "-_.~"))
            if (!relatedEntityType.isNullOrBlank() && !relatedEntityId.isNullOrBlank()) {
                setRequestProperty("X-Related-Entity-Type", relatedEntityType)
                setRequestProperty("X-Related-Entity-Id", relatedEntityId)
            }
        }
        try {
            connection.outputStream.use { output ->
                var offset = 0
                val chunkSize = 16 * 1024
                while (offset < bytes.size) {
                    val count = minOf(chunkSize, bytes.size - offset)
                    output.write(bytes, offset, count)
                    offset += count
                    onProgress(offset.toLong(), bytes.size.toLong())
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw BackendFailure(status, responseMessage(status, responseText))
            return JsonMappers.parseAttachment(JSONObject(responseText).optJSONObject("attachment") ?: JSONObject())
        } finally {
            connection.disconnect()
        }
    }

    override fun downloadAttachment(
        accessToken: String,
        workspaceId: String,
        attachmentId: String,
        expectedBytes: Long,
        onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit,
    ): ByteArray {
        val connection = (URL(workspaceUrl(workspaceId, "attachments/${Uri.encode(attachmentId)}/content")).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val errorText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw BackendFailure(status, responseMessage(status, errorText))
            }
            val total = connection.getHeaderFieldLong("Content-Length", expectedBytes)
            val output = ByteArrayOutputStream(total.coerceAtLeast(0).coerceAtMost(10L * 1024 * 1024).toInt())
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                var received = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    received += count
                    if (received > 10L * 1024 * 1024) throw IOException("Tệp tải xuống vượt giới hạn 10 MB.")
                    output.write(buffer, 0, count)
                    onProgress(received, total)
                }
            }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    override fun deleteAttachment(accessToken: String, workspaceId: String, attachmentId: String, updatedAt: String) {
        deleteRecord(accessToken, workspaceId, "attachments", attachmentId, updatedAt)
    }

    override fun backups(accessToken: String, workspaceId: String): List<BackupJob> =
        requestJson(workspaceUrl(workspaceId, "backups"), "GET", headers = authHeader(accessToken))
            .optJSONArray("backups").toObjectList().map(JsonMappers::parseBackup)

    override fun createBackup(accessToken: String, workspaceId: String): BackupJob =
        JsonMappers.parseBackup(
            requestJson(workspaceUrl(workspaceId, "backups"), "POST", body = "{}", headers = authHeader(accessToken))
                .optJSONObject("backup") ?: JSONObject(),
        )

    override fun downloadBackup(accessToken: String, workspaceId: String, backupId: String): ByteArray =
        requestBytes(workspaceUrl(workspaceId, "backups/${Uri.encode(backupId)}/download"), accessToken)

    override fun restoreBackup(accessToken: String, workspaceId: String, backupId: String): JSONObject =
        requestJson(
            url = workspaceUrl(workspaceId, "backups/${Uri.encode(backupId)}/restore"),
            method = "POST",
            body = JSONObject().put("confirm", true).toString(),
            headers = authHeader(accessToken),
        )

    override fun exportCsv(accessToken: String, workspaceId: String, resource: String): ByteArray =
        requestBytes(workspaceUrl(workspaceId, "${Uri.encode(resource)}/export"), accessToken)

    private fun authHeader(accessToken: String) = mapOf("Authorization" to "Bearer $accessToken")
    private fun authIfMatch(accessToken: String, updatedAt: String) = mapOf("Authorization" to "Bearer $accessToken", "If-Match" to "\"$updatedAt\"")

    private fun records(accessToken: String, workspaceId: String, resourceAndQuery: String): List<JSONObject> =
        requestJson(workspaceUrl(workspaceId, resourceAndQuery), "GET", headers = authHeader(accessToken))
            .optJSONArray("records").toObjectList()

    private fun createRecord(accessToken: String, workspaceId: String, resource: String, payload: JSONObject): JSONObject =
        requestJson(workspaceUrl(workspaceId, resource), "POST", body = payload.toString(), headers = authHeader(accessToken))
            .optJSONObject("record") ?: JSONObject()

    private fun patchRecord(accessToken: String, workspaceId: String, resource: String, id: String, updatedAt: String, payload: JSONObject): JSONObject =
        requestJson(
            url = workspaceUrl(workspaceId, "$resource/${Uri.encode(id)}"),
            method = "PATCH",
            body = payload.toString(),
            headers = authIfMatch(accessToken, updatedAt),
        ).optJSONObject("record") ?: JSONObject()

    private fun deleteRecord(accessToken: String, workspaceId: String, resource: String, id: String, updatedAt: String) {
        requestJson(
            url = workspaceUrl(workspaceId, "$resource/${Uri.encode(id)}"),
            method = "DELETE",
            headers = authIfMatch(accessToken, updatedAt),
        )
    }

    private fun workspaceUrl(workspaceId: String, resource: String): String =
        apiUrl("/v1/workspaces/${Uri.encode(workspaceId)}/$resource")

    private fun apiUrl(path: String): String {
        requireConfigured(BuildConfig.API_BASE_URL, "API_BASE_URL")
        return "${BuildConfig.API_BASE_URL.trimEnd('/')}$path"
    }

    private fun requireConfigured(value: String, name: String) {
        if (value.isBlank() || value.startsWith("replace-with") || value.contains("your-project")) {
            throw IOException("Chưa cấu hình $name trong app/secrets.properties.")
        }
    }

    private fun requestBytes(url: String, accessToken: String): ByteArray {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val errorText = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw BackendFailure(status, responseMessage(status, errorText))
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun requestJson(url: String, method: String, body: String? = null, headers: Map<String, String> = emptyMap()): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Accept", "application/json")
            headers.forEach(::setRequestProperty)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val response = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                throw BackendFailure(status, responseMessage(status, responseText))
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun responseMessage(status: Int, responseText: String): String {
        val response = runCatching { JSONObject(responseText) }.getOrElse { JSONObject() }
        val raw = response.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: response.optString("error_description").takeIf { it.isNotBlank() }
            ?: response.optString("msg").takeIf { it.isNotBlank() }
            ?: return "Yêu cầu thất bại (HTTP $status)."
        return when {
            raw.equals("Invalid login credentials", ignoreCase = true) ->
                "Tên đăng nhập hoặc mật khẩu không đúng."
            raw.equals("Email not confirmed", ignoreCase = true) ->
                "Tài khoản chưa xác nhận email."
            raw.contains("missing email", ignoreCase = true) ->
                "Vui lòng nhập tên đăng nhập hoặc email."
            else -> raw
        }
    }

    private fun JSONObject.toSession(expiresIn: Long): AuthSession = AuthSession(
        accessToken = getString("access_token"),
        refreshToken = getString("refresh_token"),
        expiresAt = System.currentTimeMillis() / 1000 + expiresIn,
        useInAppSandbox = false,
    )
}
