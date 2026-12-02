package com.buildinggovernance.app.model

import org.json.JSONArray
import org.json.JSONObject

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val useInAppSandbox: Boolean = false,
)

data class UserProfile(
    val id: String,
    val email: String,
)

data class PermissionRule(
    val role: String,
    val module: String,
    val action: String,
    val allowed: Boolean,
)

data class WorkspaceInfo(
    val id: String,
    val name: String,
    val timezone: String,
    val role: String,
    val permissions: List<PermissionRule>,
) {
    val isAdmin: Boolean get() = role == "owner" || role == "admin"

    fun can(module: String, action: String): Boolean {
        if (isAdmin) return true
        return permissions.firstOrNull { it.module == module && it.action == action }?.allowed ?: false
    }
}

data class MeResponse(
    val user: UserProfile,
    val workspaces: List<WorkspaceInfo>,
)

data class WorkspaceMember(
    val userId: String,
    val email: String,
    val displayName: String,
    val role: String,
    val status: String,
    val joinedAt: String,
) {
    val label: String get() = displayName.ifBlank { email.ifBlank { userId.take(8) + "…" } }
}

data class WorkspaceInvite(
    val id: String,
    val role: String,
    val status: String,
    val expiresAt: String,
)

data class AuditEvent(
    val id: String,
    val actorId: String,
    val actorEmail: String,
    val eventType: String,
    val targetType: String,
    val targetId: String,
    val createdAt: String,
)

data class CatalogItem(
    val id: String,
    val catalogKind: String,
    val name: String,
    val items: List<String>,
    val sortOrder: Int,
    val active: Boolean,
    val updatedAt: String,
)

data class BuildingProfile(
    val id: String,
    val name: String,
    val address: String,
    val totalFloors: Int?,
    val basementFloors: Int?,
    val operatorCompany: String,
    val hotline: String,
    val website: String,
    val notes: String,
    val updatedAt: String,
)

data class Tower(
    val id: String,
    val code: String,
    val totalFloors: Int,
    val apartmentFloors: Int?,
    val basementFloors: Int,
    val residentialAreaSqm: Double?,
    val serviceAreaSqm: Double?,
    val communityAreaSqm: Double?,
    val notes: String,
    val updatedAt: String,
)

data class FloorItem(
    val id: String,
    val towerId: String,
    val floorNumber: Int,
    val floorLabel: String,
    val notes: String,
    val updatedAt: String,
)

data class ApartmentStack(
    val id: String,
    val towerId: String,
    val stackNumber: Int,
    val apartmentType: String,
    val areaSqm: Double?,
    val notes: String,
    val updatedAt: String,
)

data class Apartment(
    val id: String,
    val towerId: String,
    val floorId: String,
    val stackId: String,
    val apartmentNumber: Int,
    val apartmentCode: String,
    val status: String,
    val apartmentTypeOverride: String,
    val areaSqmOverride: Double?,
    val effectiveApartmentType: String,
    val effectiveAreaSqm: Double?,
    val contactName: String,
    val contactPhone: String,
    val contactEmail: String,
    val contactNotes: String,
    val handoverDate: String,
    val notes: String,
    val updatedAt: String,
)

data class BoardMember(
    val id: String,
    val fullName: String,
    val position: String,
    val phone: String,
    val email: String,
    val apartmentId: String,
    val startDate: String,
    val endDate: String,
    val active: Boolean,
    val notes: String,
    val updatedAt: String,
)

data class LatestTransactionSummary(
    val id: String,
    val transactionType: String,
    val amount: Long,
    val transactionDate: String,
    val sourceOrPurpose: String,
)

data class FundItem(
    val id: String,
    val kind: String,
    val openingBalance: Long,
    val openingBalanceDate: String,
    val notes: String,
    val totalIncome: Long,
    val totalExpense: Long,
    val currentBalance: Long,
    val updatedAt: String,
    val latestTransaction: LatestTransactionSummary?,
)

data class MaintenanceSummary(
    val year: Int,
    val annualLimit: Long,
    val actualSpent: Long,
    val planned: Long,
    val remainingLimit: Long,
    val usagePercent: Double,
)

data class FinanceSummary(
    val year: Int,
    val funds: List<FundItem>,
    val maintenance: MaintenanceSummary,
)

data class MaintenanceLimit(
    val id: String,
    val year: Int,
    val annualLimit: Long,
    val sourceNotes: String,
    val updatedAt: String,
)

data class MaintenanceSpending(
    val id: String,
    val title: String,
    val purpose: String,
    val amount: Long,
    val spendingDate: String,
    val category: String,
    val vendor: String,
    val towerId: String,
    val systemId: String,
    val assetId: String,
    val status: String,
    val notes: String,
    val updatedAt: String,
)

data class FundTransaction(
    val id: String,
    val fundId: String,
    val transactionType: String,
    val amount: Long,
    val transactionDate: String,
    val sourceOrPurpose: String,
    val category: String,
    val description: String,
    val notes: String,
    val updatedAt: String,
)

data class TaskItem(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val priority: String,
    val status: String,
    val startDate: String,
    val dueDate: String,
    val completedAt: String,
    val assignedTo: String,
    val relatedApartmentId: String,
    val relatedIssueId: String,
    val relatedAssetId: String,
    val relatedTransactionId: String,
    val relatedMaintenanceId: String,
    val notes: String,
    val isOverdue: Boolean,
    val isDueToday: Boolean,
    val updatedAt: String,
)

data class TechnicalSystem(
    val id: String,
    val name: String,
    val category: String,
    val location: String,
    val status: String,
    val notes: String,
    val updatedAt: String,
)

data class AssetItem(
    val id: String,
    val systemId: String,
    val name: String,
    val assetCode: String,
    val location: String,
    val manufacturerModel: String,
    val serialNumber: String,
    val vendor: String,
    val purchaseDate: String,
    val warrantyUntil: String,
    val warrantyContract: String,
    val status: String,
    val notes: String,
    val updatedAt: String,
)

data class IssueItem(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val location: String,
    val source: String,
    val responsibleParty: String,
    val resolutionDetails: String,
    val notes: String,
    val priority: String,
    val status: String,
    val systemId: String,
    val assetId: String,
    val apartmentId: String,
    val inspectionItemId: String,
    val reportedAt: String,
    val resolvedAt: String,
    val updatedAt: String,
)

data class MaintenanceRecord(
    val id: String,
    val assetId: String,
    val systemId: String,
    val issueId: String,
    val towerId: String,
    val title: String,
    val scheduledAt: String,
    val completedAt: String,
    val recurrence: String,
    val vendor: String,
    val cost: Long?,
    val status: String,
    val notes: String,
    val updatedAt: String,
)

data class InspectionChecklistItem(
    val id: String,
    val inspectionId: String,
    val title: String,
    val result: String,
    val notes: String,
    val sortOrder: Int,
    val relatedIssueId: String,
    val updatedAt: String,
)

data class InspectionRecord(
    val id: String,
    val title: String,
    val templateName: String,
    val areaLocation: String,
    val towerId: String,
    val inspectedAt: String,
    val status: String,
    val notes: String,
    val updatedAt: String,
    val items: List<InspectionChecklistItem>,
)

data class QuickCaptureDraft(
    val id: String,
    val kind: String,
    val title: String,
    val content: String,
    val status: String,
    val convertedEntityType: String,
    val convertedEntityId: String,
    val createdAt: String,
    val updatedAt: String,
)

data class AttachmentItem(
    val id: String,
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val checksumSha256: String,
    val relatedEntityType: String,
    val relatedEntityId: String,
    val createdAt: String,
    val updatedAt: String,
)

data class BackupJob(
    val id: String,
    val status: String,
    val sizeBytes: Long,
    val checksumSha256: String,
    val schemaVersion: Int,
    val errorCode: String,
    val createdAt: String,
    val completedAt: String,
)

data class DashboardBuildingOverview(
    val towers: Int,
    val apartments: Int,
    val notHandedOver: Int,
    val ownerOccupied: Int,
    val rented: Int,
    val vacant: Int,
    val unknown: Int,
    val residentialAreaSqm: Double,
    val serviceAreaSqm: Double,
    val communityAreaSqm: Double,
)

data class DashboardTasksSummary(
    val open: Int,
    val todo: Int,
    val inProgress: Int,
    val waiting: Int,
    val completed: Int,
    val overdue: Int,
)

data class DashboardActivity(
    val id: String,
    val eventType: String,
    val targetType: String,
    val targetId: String,
    val createdAt: String,
)

data class DashboardData(
    val building: DashboardBuildingOverview,
    val tasks: DashboardTasksSummary,
    val priorityTasks: List<TaskItem>,
    val openIssues: Int,
    val priorityIssues: List<IssueItem>,
    val finance: FinanceSummary?,
    val recentActivity: List<DashboardActivity>,
)

internal fun JSONObject.str(key: String, default: String = ""): String {
    if (!has(key) || isNull(key)) return default
    val v = optString(key, default)
    return if (v == "null") default else v
}

internal fun JSONObject.optIntOrNull(key: String): Int? =
    if (!has(key) || isNull(key)) null else optInt(key)

internal fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else optDouble(key)

internal fun JSONObject.optLongOrNull(key: String): Long? =
    if (!has(key) || isNull(key)) null else optLong(key)

internal fun JSONArray?.toObjectList(): List<JSONObject> {
    val array = this ?: return emptyList()
    return buildList {
        for (i in 0 until array.length()) array.optJSONObject(i)?.let(::add)
    }
}
