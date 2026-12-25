package com.buildinggovernance.app.data

import com.buildinggovernance.app.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class BackendFailure(val status: Int, message: String) : IOException(message)

interface AppBackend {
    fun signIn(email: String, password: String): AuthSession
    fun createAccount(email: String, password: String): AuthSession?
    fun refresh(session: AuthSession): AuthSession
    fun requestPasswordReset(email: String): String
    fun acceptInvitation(accessToken: String, invitationToken: String): JSONObject
    fun me(accessToken: String): MeResponse
    fun createWorkspace(
        accessToken: String,
        name: String,
        address: String = "",
        totalFloors: Int? = null,
        basementFloors: Int? = null,
        operatorCompany: String = "",
        hotline: String = "",
        notes: String = "",
    ): WorkspaceInfo
    fun globalTransferCandidates(accessToken: String): List<WorkspaceMember>
    fun updateMyProfile(
        accessToken: String,
        displayName: String? = null,
        phone: String? = null,
        avatarUrl: String? = null,
        clearAvatar: Boolean = false,
    ): UserProfile
    fun changePassword(accessToken: String, currentPassword: String, newPassword: String)

    fun members(accessToken: String, workspaceId: String): List<WorkspaceMember>
    fun assignees(accessToken: String, workspaceId: String): List<WorkspaceMember>
    fun createMemberAccount(
        accessToken: String,
        workspaceId: String,
        email: String,
        password: String,
        role: String,
        fullName: String = "",
        phone: String = "",
        apartmentCode: String = "",
    ): WorkspaceMember
    fun updateMember(
        accessToken: String,
        workspaceId: String,
        userId: String,
        role: String? = null,
        status: String? = null,
        boardPosition: String? = null,
        isSystemAdmin: Boolean? = null,
        apartmentCode: String? = null,
        phone: String? = null,
        fullName: String? = null,
    )
    fun permissions(accessToken: String, workspaceId: String): List<PermissionRule>
    fun savePermissions(accessToken: String, workspaceId: String, values: List<PermissionRule>)
    fun invitations(accessToken: String, workspaceId: String): List<WorkspaceInvite>
    fun createInvitation(
        accessToken: String,
        workspaceId: String,
        role: String,
        expiresInDays: Int = 3,
        email: String = "",
        phone: String = "",
        apartmentCode: String = "",
        fullName: String = "",
    ): String
    fun revokeInvitation(accessToken: String, workspaceId: String, invitationId: String)
    fun adminTransferStatus(accessToken: String, workspaceId: String): AdminTransferRequest?
    fun requestAdminTransfer(accessToken: String, workspaceId: String, targetUserId: String): AdminTransferRequest
    fun respondAdminTransfer(accessToken: String, workspaceId: String, requestId: String, accept: Boolean)
    fun cancelAdminTransfer(accessToken: String, workspaceId: String, requestId: String)
    fun audit(accessToken: String, workspaceId: String, targetType: String? = null): List<AuditEvent>

    fun catalogs(accessToken: String, workspaceId: String, kind: String? = null): List<CatalogItem>
    fun createCatalog(accessToken: String, workspaceId: String, kind: String, name: String, items: List<String> = emptyList()): CatalogItem
    fun updateCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String, name: String, items: List<String>, active: Boolean): CatalogItem
    fun deleteCatalog(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun dashboard(accessToken: String, workspaceId: String): DashboardData

    fun building(accessToken: String, workspaceId: String): BuildingProfile?
    fun updateBuilding(accessToken: String, workspaceId: String, updatedAt: String?, payload: JSONObject): BuildingProfile
    fun towers(accessToken: String, workspaceId: String): List<Tower>
    fun createTower(accessToken: String, workspaceId: String, payload: JSONObject): Tower
    fun updateTower(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Tower
    fun deleteTower(accessToken: String, workspaceId: String, id: String, updatedAt: String)
    fun floors(accessToken: String, workspaceId: String, towerId: String): List<FloorItem>
    fun createFloor(accessToken: String, workspaceId: String, towerId: String, floorNumber: Int): FloorItem
    fun stacks(accessToken: String, workspaceId: String, towerId: String? = null): List<ApartmentStack>
    fun createStack(accessToken: String, workspaceId: String, payload: JSONObject): ApartmentStack
    fun updateStack(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): ApartmentStack
    fun apartments(
        accessToken: String,
        workspaceId: String,
        q: String? = null,
        towerId: String? = null,
        floorId: String? = null,
        status: String? = null,
        stackId: String? = null,
        hasContact: Boolean? = null,
    ): List<Apartment>
    fun createApartment(accessToken: String, workspaceId: String, payload: JSONObject): Apartment
    fun updateApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): Apartment
    fun deleteApartment(accessToken: String, workspaceId: String, id: String, updatedAt: String)
    fun boardMembers(accessToken: String, workspaceId: String): List<BoardMember>
    fun createBoardMember(accessToken: String, workspaceId: String, payload: JSONObject): BoardMember
    fun updateBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): BoardMember
    fun deleteBoardMember(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun financeSummary(accessToken: String, workspaceId: String, year: Int): FinanceSummary
    fun updateFund(accessToken: String, workspaceId: String, fundId: String, updatedAt: String, payload: JSONObject)
    fun maintenanceBalanceHistory(accessToken: String, workspaceId: String): List<MaintenanceBalanceHistoryEntry>
    fun maintenanceLimits(accessToken: String, workspaceId: String): List<MaintenanceLimit>
    fun maintenanceLimitHistory(accessToken: String, workspaceId: String, year: Int? = null): List<MaintenanceLimitHistoryEntry>
    fun createMaintenanceLimit(accessToken: String, workspaceId: String, year: Int, annualLimit: Long, sourceNotes: String): MaintenanceLimit
    fun updateMaintenanceLimit(accessToken: String, workspaceId: String, id: String, updatedAt: String, annualLimit: Long, sourceNotes: String): MaintenanceLimit
    fun maintenanceSpending(accessToken: String, workspaceId: String): List<MaintenanceSpending>
    fun createMaintenanceSpending(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceSpending
    fun updateMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceSpending
    fun deleteMaintenanceSpending(accessToken: String, workspaceId: String, id: String, updatedAt: String)
    fun transactions(accessToken: String, workspaceId: String, fundId: String? = null, type: String? = null): List<FundTransaction>
    fun createTransaction(accessToken: String, workspaceId: String, payload: JSONObject): FundTransaction
    fun updateTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): FundTransaction
    fun deleteTransaction(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun tasks(accessToken: String, workspaceId: String, status: String? = null, overdueOnly: Boolean = false): List<TaskItem>
    fun createTask(accessToken: String, workspaceId: String, payload: JSONObject): TaskItem
    fun updateTask(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TaskItem
    fun deleteTask(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun systems(accessToken: String, workspaceId: String): List<TechnicalSystem>
    fun createSystem(accessToken: String, workspaceId: String, payload: JSONObject): TechnicalSystem
    fun updateSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): TechnicalSystem
    fun deleteSystem(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun assets(accessToken: String, workspaceId: String): List<AssetItem>
    fun createAsset(accessToken: String, workspaceId: String, payload: JSONObject): AssetItem
    fun updateAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): AssetItem
    fun deleteAsset(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun issues(accessToken: String, workspaceId: String, status: String? = null): List<IssueItem>
    fun createIssue(accessToken: String, workspaceId: String, payload: JSONObject): IssueItem
    fun updateIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): IssueItem
    fun deleteIssue(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun maintenanceRecords(accessToken: String, workspaceId: String): List<MaintenanceRecord>
    fun createMaintenanceRecord(accessToken: String, workspaceId: String, payload: JSONObject): MaintenanceRecord
    fun updateMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String, payload: JSONObject): MaintenanceRecord
    fun deleteMaintenanceRecord(accessToken: String, workspaceId: String, id: String, updatedAt: String)

    fun inspections(accessToken: String, workspaceId: String): List<InspectionRecord>
    fun createInspection(accessToken: String, workspaceId: String, title: String, areaLocation: String, templateId: String?, items: List<String>): InspectionRecord
    fun updateInspection(accessToken: String, workspaceId: String, id: String, updatedAt: String, status: String, notes: String): InspectionRecord
    fun addInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, title: String): InspectionChecklistItem
    fun updateInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, updatedAt: String, result: String, notes: String): InspectionChecklistItem
    fun createIssueFromInspectionItem(accessToken: String, workspaceId: String, inspectionId: String, itemId: String, title: String?, priority: String): IssueItem

    fun quickCapture(accessToken: String, workspaceId: String, type: String, data: JSONObject): JSONObject
    fun quickCaptureDrafts(accessToken: String, workspaceId: String): List<QuickCaptureDraft>
    fun convertDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String, targetType: String, priority: String): JSONObject
    fun deleteDraft(accessToken: String, workspaceId: String, draftId: String, updatedAt: String)

    fun attachments(accessToken: String, workspaceId: String, relatedEntityType: String? = null, relatedEntityId: String? = null): List<AttachmentItem>
    fun uploadAttachment(
        accessToken: String,
        workspaceId: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        relatedEntityType: String? = null,
        relatedEntityId: String? = null,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): AttachmentItem
    fun downloadAttachment(
        accessToken: String,
        workspaceId: String,
        attachmentId: String,
        expectedBytes: Long,
        onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit,
    ): ByteArray
    fun deleteAttachment(accessToken: String, workspaceId: String, attachmentId: String, updatedAt: String)

    fun backups(accessToken: String, workspaceId: String): List<BackupJob>
    fun createBackup(accessToken: String, workspaceId: String): BackupJob
    fun downloadBackup(accessToken: String, workspaceId: String, backupId: String): ByteArray
    fun restoreBackup(accessToken: String, workspaceId: String, backupId: String): JSONObject

    fun exportCsv(accessToken: String, workspaceId: String, resource: String): ByteArray
}

internal object JsonMappers {
    fun parseUserProfile(u: JSONObject) = UserProfile(
        id = u.str("id"),
        email = u.str("email"),
        displayName = u.str("displayName"),
        phone = u.str("phone"),
        avatarUrl = u.str("avatarUrl"),
    )

    fun parseMe(obj: JSONObject): MeResponse {
        val u = obj.optJSONObject("user") ?: JSONObject()
        val workspaces = obj.optJSONArray("workspaces").toObjectList().map { ws ->
            val perms = ws.optJSONArray("permissions").toObjectList().map { p ->
                PermissionRule(
                    role = ws.str("role"),
                    module = p.str("module"),
                    action = p.str("action"),
                    allowed = p.optBoolean("allowed", false),
                )
            }
            val role = ws.str("role")
            val pendingTransferObj = ws.optJSONObject("pendingAdminTransfer")
            WorkspaceInfo(
                id = ws.str("id"),
                name = ws.str("name"),
                timezone = ws.str("timezone", "Asia/Ho_Chi_Minh"),
                role = role,
                boardPosition = ws.str("boardPosition"),
                isSystemAdmin = ws.optBoolean("isSystemAdmin", false),
                pendingAdminTransfer = pendingTransferObj?.let(::parseAdminTransfer),
                permissions = perms,
            )
        }
        return MeResponse(
            user = parseUserProfile(u),
            workspaces = workspaces,
        )
    }

    fun parseAdminTransfer(o: JSONObject) = AdminTransferRequest(
        id = o.str("id"),
        workspaceId = o.str("workspaceId"),
        fromUserId = o.str("fromUserId"),
        fromUserName = o.str("fromUserName"),
        toUserId = o.str("toUserId"),
        toUserName = o.str("toUserName"),
        status = o.str("status"),
        createdAt = o.str("createdAt"),
    )

    fun parseMember(o: JSONObject) = WorkspaceMember(
        userId = o.str("user_id"),
        email = o.str("email"),
        displayName = o.str("display_name"),
        role = o.str("role"),
        status = o.str("status"),
        joinedAt = o.str("joined_at"),
        phone = o.str("phone"),
        avatarUrl = o.str("avatar_url"),
        boardPosition = o.str("board_position"),
        isSystemAdmin = o.optBoolean("is_system_admin", false),
        pendingConnection = o.optBoolean("pending_connection", o.optBoolean("pendingConnection", false)),
        apartmentCode = o.str("apartment_code").ifBlank { o.str("apartmentCode") },
        workspaceName = o.str("workspace_name").ifBlank { o.str("workspaceName") },
    )

    fun parsePermission(o: JSONObject) = PermissionRule(
        role = o.str("role"),
        module = o.str("module"),
        action = o.str("action"),
        allowed = o.optBoolean("allowed", false),
    )

    fun parseInvite(o: JSONObject) = WorkspaceInvite(
        id = o.str("id"),
        role = o.str("role"),
        status = o.str("status"),
        expiresAt = o.str("expires_at"),
        fullName = o.str("full_name").ifBlank { o.str("fullName") },
        email = o.str("email"),
        phone = o.str("phone"),
        apartmentCode = o.str("apartment_code").ifBlank { o.str("apartmentCode") },
    )

    fun parseAudit(o: JSONObject) = AuditEvent(
        id = o.str("id"),
        actorId = o.str("actor_id"),
        actorEmail = o.str("actor_email"),
        eventType = o.str("event_type"),
        targetType = o.str("target_type"),
        targetId = o.str("target_id"),
        createdAt = o.str("created_at"),
    )

    fun parseCatalog(o: JSONObject): CatalogItem {
        val itemsArr = o.optJSONArray("items")
        val items = buildList {
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    val v = itemsArr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }
        return CatalogItem(
            id = o.str("id"),
            catalogKind = o.str("catalog_kind"),
            name = o.str("name"),
            items = items,
            sortOrder = o.optInt("sort_order", 0),
            active = o.optBoolean("active", true),
            updatedAt = o.str("updated_at"),
        )
    }

    fun parseBuilding(o: JSONObject) = BuildingProfile(
        id = o.str("id"),
        name = o.str("name"),
        address = o.str("address"),
        totalFloors = o.optIntOrNull("total_floors"),
        basementFloors = o.optIntOrNull("basement_floors"),
        operatorCompany = o.str("operator_company"),
        hotline = o.str("hotline"),
        website = o.str("website"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseTower(o: JSONObject) = Tower(
        id = o.str("id"),
        code = o.str("code"),
        totalFloors = o.optInt("total_floors", 0),
        serviceFloors = o.optIntOrNull("service_floors"),
        apartmentFloors = o.optIntOrNull("apartment_floors"),
        basementFloors = o.optInt("basement_floors", 0),
        apartmentsPerFloor = o.optIntOrNull("apartments_per_floor"),
        residentialAreaSqm = o.optDoubleOrNull("residential_area_sqm"),
        serviceAreaSqm = o.optDoubleOrNull("service_area_sqm"),
        rentedServiceAreaSqm = o.optDoubleOrNull("rented_service_area_sqm"),
        communityAreaSqm = o.optDoubleOrNull("community_area_sqm"),
        communityRoomStatus = o.str("community_room_status", "free"),
        communityTenantName = o.str("community_tenant_name"),
        communityTenantPhone = o.str("community_tenant_phone"),
        communityRentFromMonth = o.str("community_rent_from_month"),
        communityRentToMonth = o.str("community_rent_to_month"),
        communityRentPrice = o.optLongOrNull("community_rent_price"),
        communityEventName = o.str("community_event_name"),
        communityBookerApartmentId = o.str("community_booker_apartment_id"),
        communityBookerName = o.str("community_booker_name"),
        communityBookerApartmentCode = o.str("community_booker_apartment_code"),
        communityEventDate = o.str("community_event_date"),
        communityBookedDate = o.str("community_booked_date"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseFloor(o: JSONObject) = FloorItem(
        id = o.str("id"),
        towerId = o.str("tower_id"),
        floorNumber = o.optInt("floor_number", 0),
        floorLabel = o.str("floor_label"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseStack(o: JSONObject) = ApartmentStack(
        id = o.str("id"),
        towerId = o.str("tower_id"),
        stackNumber = o.optInt("stack_number", 0),
        apartmentType = o.str("apartment_type"),
        bathroomCount = o.optIntOrNull("bathroom_count"),
        areaSqm = o.optDoubleOrNull("area_sqm"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseApartment(o: JSONObject) = Apartment(
        id = o.str("id"),
        towerId = o.str("tower_id"),
        floorId = o.str("floor_id"),
        stackId = o.str("stack_id"),
        apartmentNumber = o.optInt("apartment_number", 0),
        apartmentCode = o.str("apartment_code"),
        status = o.str("status", "unknown"),
        apartmentTypeOverride = o.str("apartment_type_override"),
        bathroomCountOverride = o.optIntOrNull("bathroom_count_override"),
        areaSqmOverride = o.optDoubleOrNull("area_sqm_override"),
        effectiveApartmentType = o.str("effective_apartment_type"),
        effectiveBathroomCount = o.optIntOrNull("effective_bathroom_count"),
        effectiveAreaSqm = o.optDoubleOrNull("effective_area_sqm"),
        contactName = o.str("contact_name"),
        contactPhone = o.str("contact_phone"),
        contactEmail = o.str("contact_email"),
        contactNotes = o.str("contact_notes"),
        tenantName = o.str("tenant_name"),
        tenantPhone = o.str("tenant_phone"),
        tenantEmail = o.str("tenant_email"),
        handoverDate = o.str("handover_date"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseBoardMember(o: JSONObject) = BoardMember(
        id = o.str("id"),
        fullName = o.str("full_name"),
        position = o.str("position"),
        phone = o.str("phone"),
        email = o.str("email"),
        apartmentId = o.str("apartment_id"),
        startDate = o.str("start_date"),
        endDate = o.str("end_date"),
        active = o.optBoolean("active", true),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseFinanceSummary(o: JSONObject): FinanceSummary {
        val funds = o.optJSONArray("funds").toObjectList().map { f ->
            val lt = f.optJSONObject("latestTransaction")?.let {
                LatestTransactionSummary(
                    id = it.str("id"),
                    transactionType = it.str("transactionType"),
                    amount = it.optLong("amount", 0),
                    transactionDate = it.str("transactionDate"),
                    sourceOrPurpose = it.str("sourceOrPurpose"),
                    counterparty = it.str("counterparty"),
                    status = it.str("status", "completed"),
                )
            }
            FundItem(
                id = f.str("id"),
                kind = f.str("kind"),
                openingBalance = f.optLong("openingBalance", 0),
                openingBalanceDate = f.str("openingBalanceDate"),
                notes = f.str("notes"),
                totalIncome = f.optLong("totalIncome", 0),
                totalExpense = f.optLong("totalExpense", 0),
                pendingIncome = f.optLong("pendingIncome", 0),
                pendingExpense = f.optLong("pendingExpense", 0),
                currentBalance = f.optLong("currentBalance", 0),
                updatedAt = f.str("updatedAt"),
                latestTransaction = lt,
            )
        }
        val m = o.optJSONObject("maintenance") ?: JSONObject()
        val limit = m.optLong("annualLimit", 0)
        val spent = m.optLong("actualSpent", 0)
        val ls = m.optJSONObject("latestSpending")?.let {
            LatestMaintenanceSpendingSummary(
                id = it.str("id"),
                title = it.str("title"),
                amount = it.optLong("amount", 0),
                spendingDate = it.str("spendingDate"),
                status = it.str("status", "planned"),
                vendor = it.str("vendor"),
            )
        }
        return FinanceSummary(
            year = m.optInt("year", o.optInt("year", 2026)),
            funds = funds,
            maintenance = MaintenanceSummary(
                year = m.optInt("year", o.optInt("year", 2026)),
                annualLimit = limit,
                actualSpent = spent,
                planned = m.optLong("planned", 0),
                remainingLimit = m.optLong("remainingLimit", limit - spent),
                usagePercent = m.optDouble("usagePercent", if (limit > 0) spent * 100.0 / limit else 0.0),
                fundId = m.str("fundId"),
                openingBalance = m.optLong("openingBalance", 0),
                openingBalanceDate = m.str("openingBalanceDate"),
                fundUpdatedAt = m.str("fundUpdatedAt"),
                currentBalance = m.optLong("currentBalance", 0),
                latestSpending = ls,
            ),
        )
    }

    fun parseMaintenanceLimit(o: JSONObject) = MaintenanceLimit(
        id = o.str("id"),
        year = o.optInt("year", 2026),
        annualLimit = o.optLong("annual_limit", 0),
        sourceNotes = o.str("source_notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseMaintenanceSpending(o: JSONObject) = MaintenanceSpending(
        id = o.str("id"),
        title = o.str("title"),
        purpose = o.str("purpose"),
        amount = o.optLong("amount", 0),
        spendingDate = o.str("spending_date"),
        category = o.str("category"),
        vendor = o.str("vendor"),
        towerId = o.str("tower_id"),
        systemId = o.str("system_id"),
        assetId = o.str("asset_id"),
        status = o.str("status", "planned"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseTransaction(o: JSONObject) = FundTransaction(
        id = o.str("id"),
        fundId = o.str("fund_id"),
        transactionType = o.str("transaction_type"),
        amount = o.optLong("amount", 0),
        transactionDate = o.str("transaction_date"),
        sourceOrPurpose = o.str("source_or_purpose"),
        counterparty = o.str("counterparty"),
        status = o.str("status", "completed"),
        category = o.str("category"),
        description = o.str("description"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseTask(o: JSONObject) = TaskItem(
        id = o.str("id"),
        title = o.str("title"),
        description = o.str("description"),
        category = o.str("category"),
        priority = o.str("priority", "medium"),
        status = o.str("status", "todo"),
        startDate = o.str("start_date"),
        dueDate = o.str("due_date"),
        completedAt = o.str("completed_at"),
        assignedTo = o.str("assigned_to"),
        relatedApartmentId = o.str("related_apartment_id"),
        relatedIssueId = o.str("related_issue_id"),
        relatedAssetId = o.str("related_asset_id"),
        relatedTransactionId = o.str("related_transaction_id"),
        relatedMaintenanceId = o.str("related_maintenance_id"),
        notes = o.str("notes"),
        isOverdue = o.optBoolean("is_overdue", false),
        isDueToday = o.optBoolean("is_due_today", false),
        updatedAt = o.str("updated_at"),
    )

    fun parseSystem(o: JSONObject) = TechnicalSystem(
        id = o.str("id"),
        name = o.str("name"),
        category = o.str("category"),
        location = o.str("location"),
        status = o.str("status", "active"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseAsset(o: JSONObject) = AssetItem(
        id = o.str("id"),
        systemId = o.str("system_id"),
        name = o.str("name"),
        assetCode = o.str("asset_code"),
        location = o.str("location"),
        manufacturerModel = o.str("manufacturer_model"),
        serialNumber = o.str("serial_number"),
        vendor = o.str("vendor"),
        purchaseDate = o.str("purchase_date"),
        warrantyUntil = o.str("warranty_until"),
        warrantyContract = o.str("warranty_contract"),
        status = o.str("status", "active"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseIssue(o: JSONObject) = IssueItem(
        id = o.str("id"),
        title = o.str("title"),
        description = o.str("description"),
        category = o.str("category"),
        location = o.str("location"),
        source = o.str("source", "personal_observation"),
        responsibleParty = o.str("responsible_party"),
        resolutionDetails = o.str("resolution_details"),
        notes = o.str("notes"),
        priority = o.str("priority", "medium"),
        status = o.str("status", "open"),
        systemId = o.str("system_id"),
        assetId = o.str("asset_id"),
        apartmentId = o.str("apartment_id"),
        inspectionItemId = o.str("inspection_item_id"),
        reportedAt = o.str("reported_at"),
        resolvedAt = o.str("resolved_at"),
        updatedAt = o.str("updated_at"),
    )

    fun parseMaintenanceRecord(o: JSONObject) = MaintenanceRecord(
        id = o.str("id"),
        assetId = o.str("asset_id"),
        systemId = o.str("system_id"),
        issueId = o.str("issue_id"),
        towerId = o.str("tower_id"),
        title = o.str("title"),
        scheduledAt = o.str("scheduled_at"),
        completedAt = o.str("completed_at"),
        recurrence = o.str("recurrence"),
        vendor = o.str("vendor"),
        cost = o.optLongOrNull("cost"),
        status = o.str("status", "planned"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
    )

    fun parseInspectionItem(o: JSONObject) = InspectionChecklistItem(
        id = o.str("id"),
        inspectionId = o.str("inspection_id"),
        title = o.str("title"),
        result = o.str("result", "na"),
        notes = o.str("notes"),
        sortOrder = o.optInt("sort_order", 0),
        relatedIssueId = o.str("related_issue_id"),
        updatedAt = o.str("updated_at"),
    )

    fun parseInspection(o: JSONObject) = InspectionRecord(
        id = o.str("id"),
        title = o.str("title"),
        templateName = o.str("template_name"),
        areaLocation = o.str("area_location"),
        towerId = o.str("tower_id"),
        inspectedAt = o.str("inspected_at"),
        status = o.str("status", "in_progress"),
        notes = o.str("notes"),
        updatedAt = o.str("updated_at"),
        items = o.optJSONArray("items").toObjectList().map(::parseInspectionItem),
    )

    fun parseDraft(o: JSONObject) = QuickCaptureDraft(
        id = o.str("id"),
        kind = o.str("kind", "note"),
        title = o.str("title"),
        content = o.str("content"),
        status = o.str("status", "draft"),
        convertedEntityType = o.str("converted_entity_type"),
        convertedEntityId = o.str("converted_entity_id"),
        createdAt = o.str("created_at"),
        updatedAt = o.str("updated_at"),
    )

    fun parseAttachment(o: JSONObject) = AttachmentItem(
        id = o.str("id"),
        fileName = o.str("file_name"),
        contentType = o.str("content_type"),
        sizeBytes = o.optLong("size_bytes", 0),
        checksumSha256 = o.str("checksum_sha256"),
        relatedEntityType = o.str("related_entity_type"),
        relatedEntityId = o.str("related_entity_id"),
        createdAt = o.str("created_at"),
        updatedAt = o.str("updated_at"),
    )

    fun parseBackup(o: JSONObject) = BackupJob(
        id = o.str("id"),
        status = o.str("status"),
        sizeBytes = o.optLong("size_bytes", 0),
        checksumSha256 = o.str("checksum_sha256"),
        schemaVersion = o.optInt("schema_version", 1),
        errorCode = o.str("error_code"),
        createdAt = o.str("created_at"),
        completedAt = o.str("completed_at"),
    )

    fun parseDashboard(o: JSONObject): DashboardData {
        val b = o.optJSONObject("building") ?: JSONObject()
        val t = o.optJSONObject("tasks") ?: JSONObject()
        val financeObj = o.optJSONObject("finance")
        return DashboardData(
            building = DashboardBuildingOverview(
                towers = b.optInt("towers", 0),
                apartments = b.optInt("apartments", 0),
                notHandedOver = b.optInt("notHandedOver", 0),
                ownerOccupied = b.optInt("ownerOccupied", 0),
                rented = b.optInt("rented", 0),
                vacant = b.optInt("vacant", 0),
                unknown = b.optInt("unknown", 0),
                residentialAreaSqm = b.optDouble("residentialAreaSqm", 0.0),
                serviceAreaSqm = b.optDouble("serviceAreaSqm", 0.0),
                communityAreaSqm = b.optDouble("communityAreaSqm", 0.0),
            ),
            tasks = DashboardTasksSummary(
                open = t.optInt("open", 0),
                todo = t.optInt("todo", 0),
                inProgress = t.optInt("inProgress", 0),
                waiting = t.optInt("waiting", 0),
                completed = t.optInt("completed", 0),
                overdue = t.optInt("overdue", 0),
            ),
            priorityTasks = o.optJSONArray("priorityTasks").toObjectList().map(::parseTask),
            openIssues = o.optInt("openIssues", 0),
            priorityIssues = o.optJSONArray("priorityIssues").toObjectList().map(::parseIssue),
            finance = financeObj?.let(::parseFinanceSummary),
            recentActivity = o.optJSONArray("recentActivity").toObjectList().map { a ->
                DashboardActivity(
                    id = a.str("id"),
                    eventType = a.str("eventType"),
                    targetType = a.str("targetType"),
                    targetId = a.str("targetId"),
                    createdAt = a.str("createdAt"),
                )
            },
        )
    }

    fun permissionsToJson(values: List<PermissionRule>): JSONArray = JSONArray().apply {
        values.forEach { value ->
            put(
                JSONObject()
                    .put("role", value.role)
                    .put("module", value.module)
                    .put("action", value.action)
                    .put("allowed", value.allowed),
            )
        }
    }
}
