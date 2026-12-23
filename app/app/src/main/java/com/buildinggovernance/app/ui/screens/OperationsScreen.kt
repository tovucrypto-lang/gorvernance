package com.buildinggovernance.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.designsystem.components.*
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.tokens.tabular
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private fun issuePriorityWeight(priority: String): Int = when (priority) {
    "high" -> 0
    "medium" -> 1
    else -> 2
}

private fun sortIssuesByPriority(issues: List<IssueItem>): List<IssueItem> =
    issues.sortedWith(
        compareBy<IssueItem> { it.status in listOf("resolved", "closed") }
            .thenBy { issuePriorityWeight(it.priority) }
            .thenByDescending { it.reportedAt },
    )

private sealed class FollowUpWorkItem {
    abstract val sortBucket: Int
    abstract val sortDate: String
    abstract val isOverdue: Boolean
    abstract val typeOrder: Int

    data class TaskEntry(
        val task: TaskItem,
        override val sortBucket: Int,
        override val sortDate: String,
    ) : FollowUpWorkItem() {
        override val isOverdue: Boolean get() = task.isOverdue
        override val typeOrder: Int get() = 0
    }

    data class MaintenanceEntry(
        val record: MaintenanceRecord,
        val systemName: String,
        override val sortBucket: Int,
        override val sortDate: String,
        override val isOverdue: Boolean,
    ) : FollowUpWorkItem() {
        override val typeOrder: Int get() = 1
    }
}

private fun buildFollowUpItems(
    tasks: List<TaskItem>,
    maintenanceRecords: List<MaintenanceRecord>,
    systems: List<TechnicalSystem>,
    assets: List<AssetItem>,
): List<FollowUpWorkItem> {
    val today = LocalDate.now()
    val taskEntries = tasks
        .filter { it.status in listOf("todo", "in_progress", "waiting") }
        .map { task ->
            val bucket = when {
                task.isOverdue -> 0
                task.isDueToday -> 1
                task.priority == "high" || task.status == "in_progress" -> 2
                task.dueDate.isNotBlank() -> 3
                else -> 4
            }
            FollowUpWorkItem.TaskEntry(
                task = task,
                sortBucket = bucket,
                sortDate = task.dueDate.ifBlank { "9999-12-31" },
            )
        }

    val maintEntries = maintenanceRecords
        .filter { it.status in listOf("planned", "in_progress") }
        .map { rec ->
            val overdue = isMaintenanceOverdue(rec, today)
            val dueToday = isMaintenanceDueToday(rec, today)
            val bucket = when {
                overdue -> 0
                dueToday -> 1
                rec.status == "in_progress" -> 2
                rec.scheduledAt.isNotBlank() -> 3
                else -> 4
            }
            FollowUpWorkItem.MaintenanceEntry(
                record = rec,
                systemName = resolveSystemName(rec.systemId, rec.assetId, systems, assets),
                sortBucket = bucket,
                sortDate = rec.scheduledAt.take(10).ifBlank { "9999-12-31" },
                isOverdue = overdue,
            )
        }

    return (taskEntries + maintEntries).sortedWith(
        compareBy<FollowUpWorkItem> { it.sortBucket }
            .thenBy { it.sortDate }
            .thenBy { it.typeOrder },
    )
}

private fun sortMaintenanceByNearestDate(records: List<MaintenanceRecord>): List<MaintenanceRecord> {
    val today = LocalDate.now()
    return records.sortedWith { a, b ->
        val dateA = runCatching { LocalDate.parse(a.scheduledAt.ifBlank { a.completedAt }) }.getOrNull()
        val dateB = runCatching { LocalDate.parse(b.scheduledAt.ifBlank { b.completedAt }) }.getOrNull()
        when {
            dateA == null && dateB == null -> b.updatedAt.compareTo(a.updatedAt)
            dateA == null -> 1
            dateB == null -> -1
            else -> {
                val diffA = abs(ChronoUnit.DAYS.between(today, dateA))
                val diffB = abs(ChronoUnit.DAYS.between(today, dateB))
                if (diffA != diffB) {
                    diffA.compareTo(diffB)
                } else {
                    val upcomingA = if (!dateA.isBefore(today)) 0 else 1
                    val upcomingB = if (!dateB.isBefore(today)) 0 else 1
                    upcomingA.compareTo(upcomingB).takeIf { it != 0 } ?: dateA.compareTo(dateB)
                }
            }
        }
    }
}

private fun latestMaintenanceDateForSystem(
    systemId: String,
    assets: List<AssetItem>,
    maintenanceList: List<MaintenanceRecord>,
): String? {
    val sysAssetIds = assets.filter { it.systemId == systemId }.map { it.id }.toSet()
    val related = maintenanceList.filter { rec ->
        rec.systemId == systemId || (rec.assetId.isNotBlank() && rec.assetId in sysAssetIds)
    }
    if (related.isEmpty()) return null
    val completedDates = related
        .filter { it.status == "completed" }
        .mapNotNull { it.completedAt.ifBlank { it.scheduledAt }.take(10).takeIf { d -> d.isNotBlank() } }
    if (completedDates.isNotEmpty()) return completedDates.maxOrNull()?.let { formatDate(it) }
    return related
        .mapNotNull { it.scheduledAt.ifBlank { it.completedAt }.take(10).takeIf { d -> d.isNotBlank() } }
        .maxOrNull()
        ?.let { formatDate(it) }
}

fun resolveSystemName(
    systemId: String,
    assetId: String,
    systems: List<TechnicalSystem>,
    assets: List<AssetItem>,
): String {
    if (systemId.isNotBlank()) {
        systems.firstOrNull { it.id == systemId }?.name?.let { return it }
    }
    if (assetId.isNotBlank()) {
        val asset = assets.firstOrNull { it.id == assetId }
        if (asset != null) {
            systems.firstOrNull { it.id == asset.systemId }?.name?.let { return it }
            return asset.name
        }
    }
    return "Hệ thống chung"
}

private fun relativeDateTag(dateStr: String): String {
    if (dateStr.isBlank()) return ""
    val target = runCatching { LocalDate.parse(dateStr.take(10)) }.getOrNull() ?: return ""
    val days = ChronoUnit.DAYS.between(LocalDate.now(), target)
    return when {
        days == 0L -> "Hôm nay"
        days > 0L -> "Còn $days ngày"
        else -> "${abs(days)} ngày trước"
    }
}

/**
 * Màn hình Quản trị (thay thế Vận hành): giám sát sự cố, điều phối công việc ưu tiên và mở nhanh Hệ thống / Bảo trì.
 */
@Composable
fun OperationsScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()

    val canOpsView = viewModel.can("operations", "view")
    val canOpsCreate = viewModel.can("operations", "create")
    val canOpsUpdate = viewModel.can("operations", "update")
    val canOpsDelete = viewModel.can("operations", "delete")
    val canTasksView = viewModel.can("tasks", "view")
    val canTasksCreate = viewModel.can("tasks", "create")
    val canTasksUpdate = viewModel.can("tasks", "update")
    val canTasksDelete = viewModel.can("tasks", "delete")

    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }
    var issues by remember(wsId) { mutableStateOf<List<IssueItem>>(emptyList()) }
    var tasks by remember(wsId) { mutableStateOf<List<TaskItem>>(emptyList()) }
    var maintenanceRecords by remember(wsId) { mutableStateOf<List<MaintenanceRecord>>(emptyList()) }

    var detailIssue by remember { mutableStateOf<IssueItem?>(null) }

    var detailTask by remember { mutableStateOf<TaskItem?>(null) }

    var detailMaintenance by remember { mutableStateOf<MaintenanceRecord?>(null) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val sysDef = async { if (canOpsView) viewModel.runAuthed { t, a -> a.systems(t, wsId) } else emptyList() }
                val assetsDef = async { if (canOpsView) viewModel.runAuthed { t, a -> a.assets(t, wsId) } else emptyList() }
                val issuesDef = async { if (canOpsView) viewModel.runAuthed { t, a -> a.issues(t, wsId) } else emptyList() }
                val tasksDef = async { if (canTasksView) viewModel.runAuthed { t, a -> a.tasks(t, wsId) } else emptyList() }
                val maintDef = async { if (canOpsView) viewModel.runAuthed { t, a -> a.maintenanceRecords(t, wsId) } else emptyList() }
                systems = sysDef.await()
                assets = assetsDef.await()
                issues = issuesDef.await()
                tasks = tasksDef.await()
                maintenanceRecords = maintDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải dữ liệu quản trị."
        } finally {
            loading = false
        }
    }

    val openIssuesCount = remember(issues) { issues.count { it.status !in listOf("resolved", "closed") } }
    val topIssues = remember(issues) { sortIssuesByPriority(issues).take(2) }
    val followUpItems = remember(tasks, maintenanceRecords, systems, assets) {
        buildFollowUpItems(tasks, maintenanceRecords, systems, assets)
    }
    val topFollowUp = remember(followUpItems) { followUpItems.take(5) }
    val overdueCount = remember(followUpItems) { followUpItems.count { it.isOverdue } }

    Column(Modifier.fillMaxSize()) {
        // AppBar có title "Quản trị" và 2 CTA: Lịch bảo trì/sửa chữa + Hệ thống
        Surface(color = BqtTheme.colors.surface.surface, shadowElevation = BqtTheme.elevation.card) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(start = BqtTheme.spacing.space4, end = BqtTheme.spacing.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quản trị",
                    style = BqtTheme.typography.headingPage,
                    color = BqtTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (canOpsView) {
                    IconButton(
                        onClick = { viewModel.openOverlay(OverlayDestination.OperationsMaintenance) },
                        modifier = Modifier.bqtMinTouchTarget(),
                    ) {
                        Icon(AppIcons.Calendar, contentDescription = "Lịch bảo trì, sửa chữa", tint = BqtTheme.colors.brand.primary)
                    }
                    IconButton(
                        onClick = { viewModel.openOverlay(OverlayDestination.OperationsSystems) },
                        modifier = Modifier.bqtMinTouchTarget(),
                    ) {
                        Icon(AppIcons.SystemChip, contentDescription = "Hệ thống tòa nhà", tint = BqtTheme.colors.brand.primary)
                    }
                }
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            // Section 1: Sự cố (hiển thị tối đa 2 sự cố xếp từ Cao -> Trung bình -> Thấp)
            if (canOpsView) item {
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Sự cố", style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                                Text(
                                    "Đang theo dõi: $openIssuesCount/${issues.size}",
                                    style = BqtTheme.typography.bodySm,
                                    color = BqtTheme.colors.text.secondary,
                                )
                            }
                            TextButton(
                                onClick = { viewModel.openOverlay(OverlayDestination.OperationsIssues) },
                                contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 2.dp),
                            ) {
                                Text(
                                    "Xem hết",
                                    style = BqtTheme.typography.labelBtn,
                                    color = BqtTheme.colors.brand.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        if (canOpsCreate) {
                            BqtSecondaryButton(
                                text = "Thêm sự cố",
                                leadingIcon = AppIcons.Add,
                                onClick = { viewModel.openOverlay(OverlayDestination.IssueCreate) },
                                fullWidth = true,
                            )
                        }

                        if (topIssues.isEmpty()) {
                            Text(
                                "Chưa ghi nhận sự cố nào cần theo dõi.",
                                style = BqtTheme.typography.bodySm,
                                color = BqtTheme.colors.text.secondary,
                            )
                        } else {
                            topIssues.forEachIndexed { idx, issue ->
                                IssueSummaryRow(
                                    issue = issue,
                                    systemName = resolveSystemName(issue.systemId, issue.assetId, systems, assets),
                                    onClick = { detailIssue = issue },
                                )
                                if (idx < topIssues.lastIndex) {
                                    BqtDivider()
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Công việc theo dõi (công việc tự tạo + lịch bảo trì, sửa chữa, hiển thị tối đa 5)
            if (canTasksView || canOpsView) item {
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Công việc theo dõi", style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                                Text(
                                    "Đang mở: ${followUpItems.size} · Quá hạn: $overdueCount",
                                    style = BqtTheme.typography.bodySm,
                                    color = if (overdueCount > 0) BqtTheme.colors.status.danger.onSubtle else BqtTheme.colors.text.secondary,
                                )
                            }
                            TextButton(
                                onClick = { viewModel.openOverlay(OverlayDestination.Tasks(includeMaintenance = true)) },
                                contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 2.dp),
                            ) {
                                Text(
                                    "Xem tất cả",
                                    style = BqtTheme.typography.labelBtn,
                                    color = BqtTheme.colors.brand.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        if (canTasksCreate) {
                            BqtSecondaryButton(
                                text = "Thêm công việc",
                                leadingIcon = AppIcons.Add,
                                onClick = { viewModel.openOverlay(OverlayDestination.TaskCreate) },
                                fullWidth = true,
                            )
                        }

                        if (topFollowUp.isEmpty()) {
                            Text(
                                "Hiện không có công việc nào cần theo dõi.",
                                style = BqtTheme.typography.bodySm,
                                color = BqtTheme.colors.text.secondary,
                            )
                        } else {
                            topFollowUp.forEachIndexed { idx, entry ->
                                when (entry) {
                                    is FollowUpWorkItem.TaskEntry -> {
                                        TaskPrioritySummaryRow(
                                            task = entry.task,
                                            showChevron = true,
                                            originBadge = "Tự tạo",
                                            onClick = { detailTask = entry.task },
                                        )
                                    }
                                    is FollowUpWorkItem.MaintenanceEntry -> {
                                        MaintenanceFollowUpSummaryRow(
                                            record = entry.record,
                                            systemName = entry.systemName,
                                            showChevron = true,
                                            showOriginBadge = true,
                                            onClick = { detailMaintenance = entry.record },
                                        )
                                    }
                                }
                                if (idx < topFollowUp.lastIndex) {
                                    BqtDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detailIssue?.let { issue ->
        IssueDetailBottomSheet(
            issue = issue,
            systemName = resolveSystemName(issue.systemId, issue.assetId, systems, assets),
            assetName = assets.firstOrNull { it.id == issue.assetId }?.name,
            canUpdate = canOpsUpdate,
            canDelete = canOpsDelete,
            saving = saving,
            onAttachments = {
                detailIssue = null
                viewModel.openOverlay(OverlayDestination.Attachments("issue", issue.id, issue.title))
            },
            onEdit = {
                detailIssue = null
                viewModel.openOverlay(OverlayDestination.IssueEdit(issue))
            },
            onDelete = {
                detailIssue = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteIssue(t, wsId, issue.id, issue.updatedAt) }
                        info = "Đã xóa mềm sự cố."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa sự cố."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { detailIssue = null },
        )
    }

    detailTask?.let { task ->
        TaskQuickDetailBottomSheet(
            task = task,
            assigneeLabel = uiState.assignees.firstOrNull { it.userId == task.assignedTo }?.label,
            canUpdate = canTasksUpdate,
            canDelete = canTasksDelete,
            saving = saving,
            onAttachments = {
                detailTask = null
                viewModel.openOverlay(OverlayDestination.Attachments("task", task.id, task.title))
            },
            onEdit = {
                detailTask = null
                viewModel.openOverlay(OverlayDestination.TaskEdit(task))
            },
            onDelete = {
                detailTask = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteTask(t, wsId, task.id, task.updatedAt) }
                        info = "Đã xóa mềm công việc."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa công việc."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { detailTask = null },
        )
    }

    detailMaintenance?.let { rec ->
        MaintenanceDetailBottomSheet(
            record = rec,
            systemName = resolveSystemName(rec.systemId, rec.assetId, systems, assets),
            assetName = assets.firstOrNull { it.id == rec.assetId }?.name,
            canUpdate = canOpsUpdate,
            canDelete = canOpsDelete,
            saving = saving,
            onAttachments = {
                detailMaintenance = null
                viewModel.openOverlay(OverlayDestination.Attachments("maintenance", rec.id, rec.title))
            },
            onEdit = {
                detailMaintenance = null
                viewModel.openOverlay(OverlayDestination.MaintenanceEdit(rec))
            },
            onDelete = {
                detailMaintenance = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteMaintenanceRecord(t, wsId, rec.id, rec.updatedAt) }
                        info = "Đã xóa mềm bản ghi bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa bản ghi bảo trì."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { detailMaintenance = null },
        )
    }
}

@Composable
private fun IssueSummaryRow(
    issue: IssueItem,
    systemName: String,
    onClick: () -> Unit,
) {
    val dotColor = when (issue.priority) {
        "high" -> BqtTheme.colors.status.danger.solid
        "low" -> BqtTheme.colors.text.tertiary
        else -> BqtTheme.colors.status.warning.solid
    }
    val shortDescription = issue.description.ifBlank {
        listOf(issue.location, systemName, issueSourceLabel(issue.source))
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(BqtTheme.radius.mdShape)
            .clickable(onClick = onClick)
            .padding(vertical = BqtTheme.spacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(BqtTheme.spacing.space3))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = issue.title,
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(BqtTheme.spacing.space2))
                PriorityPill(issue.priority)
            }
            if (shortDescription.isNotBlank()) {
                Text(
                    text = shortDescription,
                    style = BqtTheme.typography.bodySm,
                    color = BqtTheme.colors.text.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val meta = listOf(issueStatusLabel(issue.status), issue.location.ifBlank { systemName })
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            Text(meta, style = BqtTheme.typography.labelBadge, color = BqtTheme.colors.brand.primary)
        }
        Spacer(Modifier.width(BqtTheme.spacing.space2))
        Icon(
            AppIcons.ChevronRight,
            contentDescription = "Xem chi tiết ${issue.title}",
            tint = BqtTheme.colors.text.tertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}

private const val ISSUE_SEARCH_HISTORY_PREFS = "issue_search_history"

private data class IssueFilterCriteria(
    val priority: String? = null,
    val status: String? = null,
) {
    val activeCount: Int
        get() = listOfNotNull(priority, status).size
}

/**
 * Màn hình danh sách đầy đủ Theo dõi sự cố (mở khi bấm "Xem hết" ở Quản trị).
 */
@Composable
fun OperationsIssuesScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val historyKey = if (wsId.isBlank()) "" else "history_$wsId"

    val canCreate = viewModel.can("operations", "create")
    val canUpdate = viewModel.can("operations", "update")
    val canDelete = viewModel.can("operations", "delete")
    val canExport = viewModel.can("operations", "export")

    var issues by remember(wsId) { mutableStateOf<List<IssueItem>>(emptyList()) }
    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }

    var searchQuery by remember(wsId) { mutableStateOf("") }
    var isSearchMode by remember(wsId) { mutableStateOf(false) }
    var searchHistory by remember(wsId) {
        mutableStateOf(readScopedSearchHistory(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey))
    }
    var filterCriteria by remember(wsId) { mutableStateOf(IssueFilterCriteria()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var detailIssue by remember { mutableStateOf<IssueItem?>(null) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, "issues") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất danh sách sự cố (CSV)."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            coroutineScope {
                val iDef = async { viewModel.runAuthed { t, a -> a.issues(t, wsId) } }
                val sDef = async { viewModel.runAuthed { t, a -> a.systems(t, wsId) } }
                val aDef = async { viewModel.runAuthed { t, a -> a.assets(t, wsId) } }
                issues = iDef.await()
                systems = sDef.await()
                assets = aDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách sự cố."
        } finally {
            loading = false
        }
    }

    val hasActiveFilter = filterCriteria.activeCount > 0

    val filtered = remember(issues, filterCriteria) {
        sortIssuesByPriority(
            issues.filter { issue ->
                (filterCriteria.priority == null || issue.priority == filterCriteria.priority) &&
                    (filterCriteria.status == null || issue.status == filterCriteria.status)
            },
        )
    }

    val searchMatchedIssues = remember(issues, searchQuery, filterCriteria) {
        val needle = searchQuery.trim()
        if (needle.isBlank()) {
            emptyList()
        } else {
            sortIssuesByPriority(
                issues.filter { issue ->
                    issue.title.contains(needle, ignoreCase = true) &&
                        (filterCriteria.priority == null || issue.priority == filterCriteria.priority) &&
                        (filterCriteria.status == null || issue.status == filterCriteria.status)
                },
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Theo dõi sự cố (${filtered.size})", onBack) {
            if (canExport) {
                BqtSmallActionButton(
                    text = "CSV",
                    onClick = { exportPicker.launch("su-co.csv") },
                    tone = BqtTone.Neutral,
                )
            }
            if (canCreate) {
                if (canExport) Spacer(Modifier.width(BqtTheme.spacing.space2))
                BqtSmallActionButton(
                    text = "+ Sự cố",
                    onClick = { viewModel.openOverlay(OverlayDestination.IssueCreate) },
                    tone = BqtTone.Brand,
                )
            }
        }

        Surface(color = BqtTheme.colors.surface.surface, shadowElevation = BqtTheme.elevation.card) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BqtTheme.spacing.space4, vertical = BqtTheme.spacing.space2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                BqtTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "",
                    placeholder = "Tìm tên sự cố...",
                    leadingIcon = {
                        Icon(AppIcons.Search, contentDescription = null, tint = BqtTheme.colors.text.tertiary)
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val q = searchQuery.trim()
                            if (q.isNotBlank()) {
                                searchHistory = saveScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, q)
                            }
                            keyboardController?.hide()
                        },
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                isSearchMode = true
                            }
                        },
                )
                Surface(
                    shape = BqtTheme.radius.mdShape,
                    color = if (hasActiveFilter) BqtTheme.colors.brand.primarySubtle else BqtTheme.colors.surface.surfaceSubtle,
                    border = BorderStroke(
                        BqtTheme.strokes.card,
                        if (hasActiveFilter) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                    ),
                ) {
                    FilterIconButtonWithBadge(
                        activeCount = filterCriteria.activeCount,
                        contentDescription = "Lọc sự cố",
                        modifier = Modifier.size(BqtTheme.sizes.inputHeight),
                        onClick = { showFilterSheet = true },
                    )
                }
                if (isSearchMode) {
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            isSearchMode = false
                            focusManager.clearFocus()
                        },
                        contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2),
                    ) {
                        Text("Đóng", style = BqtTheme.typography.labelBtn, color = BqtTheme.colors.brand.primary)
                    }
                }
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }

        if (isSearchMode) {
            BqtDivider()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = PaddingValues(BqtTheme.spacing.space4),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                if (searchQuery.isBlank()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lịch sử tìm kiếm",
                                style = BqtTheme.typography.titleCard,
                                color = BqtTheme.colors.text.primary,
                            )
                            if (searchHistory.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        searchHistory = clearScopedSearchHistory(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey)
                                    },
                                    contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 0.dp),
                                ) {
                                    Text("Xóa tất cả", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.brand.primary)
                                }
                            }
                        }
                    }

                    if (searchHistory.isEmpty()) {
                        item {
                            Text(
                                "Chưa có lịch sử tìm kiếm. Nhập tên sự cố để tra cứu.",
                                style = BqtTheme.typography.bodySm,
                                color = BqtTheme.colors.text.secondary,
                            )
                        }
                    } else {
                        items(searchHistory, key = { "issue_hist_$it" }) { term ->
                            BqtCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    searchQuery = term
                                    searchHistory = saveScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, term)
                                },
                                contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space3, vertical = BqtTheme.spacing.space3),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        AppIcons.History,
                                        contentDescription = null,
                                        tint = BqtTheme.colors.text.tertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(BqtTheme.spacing.space3))
                                    Text(
                                        term,
                                        style = BqtTheme.typography.bodyMd,
                                        color = BqtTheme.colors.text.primary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(
                                        onClick = {
                                            searchHistory = removeScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, term)
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            AppIcons.Close,
                                            contentDescription = "Xóa lịch sử $term",
                                            tint = BqtTheme.colors.text.tertiary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            "Kết quả tìm kiếm (${searchMatchedIssues.size})",
                            style = BqtTheme.typography.titleCard,
                            color = BqtTheme.colors.text.primary,
                        )
                    }
                    if (searchMatchedIssues.isEmpty()) {
                        item {
                            EmptyStateCard(
                                "Không tìm thấy sự cố phù hợp",
                                "Thử nhập từ khóa tên sự cố khác hoặc điều chỉnh bộ lọc.",
                            )
                        }
                    } else {
                        items(searchMatchedIssues, key = { "issue_search_${it.id}" }) { issue ->
                            val systemName = resolveSystemName(issue.systemId, issue.assetId, systems, assets)
                            BqtCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    searchHistory = saveScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, searchQuery)
                                    detailIssue = issue
                                },
                            ) {
                                IssueSummaryRow(
                                    issue = issue,
                                    systemName = systemName,
                                    onClick = {
                                        searchHistory = saveScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, searchQuery)
                                        detailIssue = issue
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            InfoBanner(info) { info = null }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(BqtTheme.spacing.space4),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                item {
                    ErrorBanner(error) { error = null }
                }

                if (hasActiveFilter) {
                    item {
                        Surface(
                            color = BqtTheme.colors.brand.primarySubtle,
                            shape = BqtTheme.radius.mdShape,
                            border = BorderStroke(BqtTheme.strokes.card, BqtTheme.colors.brand.primary.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = BqtTheme.spacing.space3, vertical = BqtTheme.spacing.space2),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Đang áp dụng ${filterCriteria.activeCount} tiêu chí lọc",
                                    style = BqtTheme.typography.bodySm,
                                    color = BqtTheme.colors.brand.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                                TextButton(
                                    onClick = { filterCriteria = IssueFilterCriteria() },
                                    contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 0.dp),
                                ) {
                                    Text("Xóa lọc", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.brand.primary)
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty() && !loading) {
                    item {
                        EmptyStateCard("Chưa có sự cố phù hợp", "Thử thay đổi bộ lọc hoặc bấm + Sự cố để ghi nhận mới.")
                    }
                } else {
                    items(filtered, key = { it.id }) { issue ->
                        val systemName = resolveSystemName(issue.systemId, issue.assetId, systems, assets)
                        BqtCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { detailIssue = issue },
                        ) {
                            IssueSummaryRow(
                                issue = issue,
                                systemName = systemName,
                                onClick = { detailIssue = issue },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        IssueFilterBottomSheet(
            current = filterCriteria,
            onApply = { applied ->
                filterCriteria = applied
                showFilterSheet = false
            },
            onReset = {
                filterCriteria = IssueFilterCriteria()
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    detailIssue?.let { issue ->
        IssueDetailBottomSheet(
            issue = issue,
            systemName = resolveSystemName(issue.systemId, issue.assetId, systems, assets),
            assetName = assets.firstOrNull { it.id == issue.assetId }?.name,
            canUpdate = canUpdate,
            canDelete = canDelete,
            saving = saving,
            onAttachments = {
                detailIssue = null
                viewModel.openOverlay(OverlayDestination.Attachments("issue", issue.id, issue.title))
            },
            onEdit = {
                detailIssue = null
                viewModel.openOverlay(OverlayDestination.IssueEdit(issue))
            },
            onDelete = {
                detailIssue = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteIssue(t, wsId, issue.id, issue.updatedAt) }
                        info = "Đã xóa mềm sự cố."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa sự cố."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { detailIssue = null },
        )
    }
}

/**
 * Màn hình mới: Ghi nhận hoặc cập nhật sự cố (ẩn Trạng thái khi thêm mới, hiển thị Trạng thái khi cập nhật).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IssueFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    existing: IssueItem? = null,
    onBack: () -> Unit,
) {
    val isEdit = existing != null
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()

    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var loadingSystems by remember(wsId) { mutableStateOf(true) }

    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var location by remember(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var desc by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var priority by remember(existing?.id) { mutableStateOf(existing?.priority ?: "medium") }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "open") }
    var source by remember(existing?.id) { mutableStateOf(existing?.source ?: "personal_observation") }
    var systemId by remember(existing?.id) { mutableStateOf(existing?.systemId ?: "") }
    var responsible by remember(existing?.id) { mutableStateOf(existing?.responsibleParty ?: "") }

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        loadingSystems = true
        runCatching { viewModel.runAuthed { t, a -> a.systems(t, wsId) } }
            .onSuccess { systems = it }
        loadingSystems = false
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(if (isEdit) "Cập nhật sự cố" else "Ghi nhận sự cố", onBack)
        if (loadingSystems || saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    BqtTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = "Tên sự cố *",
                        placeholder = "Nhập tên sự cố...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = "Vị trí (Tòa / Tầng / Khu vực)",
                        placeholder = "VD: Tháp A - Tầng 12...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = "Mô tả ngắn / chi tiết",
                        placeholder = "Mô tả tình trạng sự cố...",
                        singleLine = false,
                        minLines = 3,
                    )

                    Text("Mức độ:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        listOf("high", "medium", "low").forEach { p ->
                            BqtFilterChip(selected = priority == p, onClick = { priority = p }, label = priorityLabel(p))
                        }
                    }

                    if (isEdit) {
                        Text("Trạng thái:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        ) {
                            listOf("open", "in_progress", "waiting", "resolved", "closed").forEach { st ->
                                BqtFilterChip(
                                    selected = status == st,
                                    onClick = { status = st },
                                    label = issueStatusLabel(st),
                                )
                            }
                        }
                    }

                    Text("Nguồn phát hiện:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        listOf("personal_observation", "resident_feedback", "bql_report", "technical_incident", "vendor_report").forEach { src ->
                            BqtFilterChip(selected = source == src, onClick = { source = src }, label = issueSourceLabel(src))
                        }
                    }

                    TechnicalSystemDropdownField(
                        systems = systems,
                        selectedSystemId = systemId,
                        onSelectSystem = { systemId = it },
                        label = "Hệ thống liên quan",
                        noneLabel = "Không chọn hệ thống",
                    )

                    BqtTextField(
                        value = responsible,
                        onValueChange = { responsible = it },
                        label = "Đơn vị / Người xử lý",
                        placeholder = "Nhập đơn vị hoặc người phụ trách...",
                        singleLine = true,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onBack,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (isEdit) "Cập nhật" else "Ghi nhận sự cố",
                    enabled = !saving && title.isNotBlank(),
                    loading = saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val editingRecord = existing
                                val payload = JSONObject()
                                    .put("title", title.trim())
                                    .put("location", location.trim().ifBlank { JSONObject.NULL })
                                    .put("description", desc.trim().ifBlank { JSONObject.NULL })
                                    .put("source", source)
                                    .put("priority", priority)
                                    .put("status", if (isEdit) status else "open")
                                    .put("responsible_party", responsible.trim().ifBlank { JSONObject.NULL })
                                    .put("resolution_details", editingRecord?.resolutionDetails?.trim()?.ifBlank { null } ?: JSONObject.NULL)
                                    .put("system_id", systemId.ifBlank { JSONObject.NULL })
                                    .put("asset_id", editingRecord?.assetId?.ifBlank { null } ?: JSONObject.NULL)
                                if (editingRecord == null) {
                                    viewModel.runAuthed { t, a -> a.createIssue(t, wsId, payload) }
                                    viewModel.postNotice("Đã ghi nhận sự cố mới.")
                                } else {
                                    viewModel.runAuthed { t, a ->
                                        a.updateIssue(t, wsId, editingRecord.id, editingRecord.updatedAt, payload)
                                    }
                                    viewModel.postNotice("Đã cập nhật sự cố.")
                                }
                                onBack()
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu sự cố."
                            } finally {
                                saving = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }
}

@Composable
fun IssueCreateScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) =
    IssueFormScreen(uiState = uiState, viewModel = viewModel, existing = null, onBack = onBack)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun IssueFilterBottomSheet(
    current: IssueFilterCriteria,
    onApply: (IssueFilterCriteria) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(current) { mutableStateOf(current) }

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tiêu chí lọc sự cố", style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            Text("Mức độ", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                BqtFilterChip(
                    selected = draft.priority == null,
                    onClick = { draft = draft.copy(priority = null) },
                    label = "Tất cả",
                )
                listOf("high", "medium", "low").forEach { p ->
                    BqtFilterChip(
                        selected = draft.priority == p,
                        onClick = { draft = draft.copy(priority = if (draft.priority == p) null else p) },
                        label = priorityLabel(p),
                    )
                }
            }

            Text("Trạng thái", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                BqtFilterChip(
                    selected = draft.status == null,
                    onClick = { draft = draft.copy(status = null) },
                    label = "Tất cả",
                )
                listOf("open", "in_progress", "waiting", "resolved", "closed").forEach { st ->
                    BqtFilterChip(
                        selected = draft.status == st,
                        onClick = { draft = draft.copy(status = if (draft.status == st) null else st) },
                        label = issueStatusLabel(st),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = BqtTheme.spacing.space2, bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(text = "Đặt lại", onClick = onReset, fullWidth = true, modifier = Modifier.weight(1f))
                BqtPrimaryButton(text = "Áp dụng", onClick = { onApply(draft) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * Màn hình Hệ thống: gộp Hệ thống kỹ thuật và Tài sản/Thiết bị làm một.
 */
@Composable
fun OperationsSystemsScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val canCreate = viewModel.can("operations", "create")
    val canUpdate = viewModel.can("operations", "update")
    val canDelete = viewModel.can("operations", "delete")
    val canExport = viewModel.can("operations", "export")

    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }
    var maintenanceList by remember(wsId) { mutableStateOf<List<MaintenanceRecord>>(emptyList()) }

    var statusFilter by remember { mutableStateOf<String?>(null) }
    var detailSystemId by remember { mutableStateOf<String?>(null) }
    var detailMaintenance by remember { mutableStateOf<MaintenanceRecord?>(null) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, "systems") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất danh sách hệ thống (CSV)."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            coroutineScope {
                val sDef = async { viewModel.runAuthed { t, a -> a.systems(t, wsId) } }
                val aDef = async { viewModel.runAuthed { t, a -> a.assets(t, wsId) } }
                val mDef = async { viewModel.runAuthed { t, a -> a.maintenanceRecords(t, wsId) } }
                systems = sDef.await()
                assets = aDef.await()
                maintenanceList = mDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách hệ thống."
        } finally {
            loading = false
        }
    }

    val filteredSystems = remember(systems, statusFilter) {
        if (statusFilter == null) systems else systems.filter { it.status == statusFilter }
    }
    val detailSystem = remember(systems, detailSystemId) { systems.firstOrNull { it.id == detailSystemId } }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Hệ thống tòa nhà (${filteredSystems.size})", onBack) {
            if (canExport) {
                BqtSmallActionButton(
                    text = "CSV",
                    onClick = { exportPicker.launch("he-thong.csv") },
                    tone = BqtTone.Neutral,
                )
            }
            if (canCreate) {
                if (canExport) Spacer(Modifier.width(BqtTheme.spacing.space2))
                BqtSmallActionButton(
                    text = "+ Hệ thống",
                    onClick = { viewModel.openOverlay(OverlayDestination.SystemCreate) },
                    tone = BqtTone.Brand,
                )
            }
        }
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            item {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                ) {
                    BqtFilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = "Tất cả (${systems.size})",
                    )
                    listOf("active", "under_maintenance", "inactive").forEach { st ->
                        val cnt = systems.count { it.status == st }
                        BqtFilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = "${systemStatusLabel(st)} ($cnt)",
                        )
                    }
                }
            }

            if (filteredSystems.isEmpty() && !loading) {
                item {
                    EmptyStateCard("Chưa có hệ thống nào", "Bấm + Hệ thống để thêm hệ thống kỹ thuật cho tòa nhà.")
                }
            } else {
                items(filteredSystems, key = { it.id }) { sys ->
                    val latestDate = remember(sys.id, assets, maintenanceList) {
                        latestMaintenanceDateForSystem(sys.id, assets, maintenanceList)
                    }
                    val (stBg, stFg) = systemStatusColors(sys.status)
                    BqtCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { detailSystemId = sys.id },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(BqtTheme.radius.mdShape)
                                    .background(stBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    systemCategoryIcon(sys.category),
                                    contentDescription = sys.category,
                                    tint = stFg,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(Modifier.width(BqtTheme.spacing.space3))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = sys.name,
                                        style = BqtTheme.typography.titleCard,
                                        color = BqtTheme.colors.text.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(BqtTheme.spacing.space2))
                                    StatusPill(systemStatusLabel(sys.status), stBg, stFg)
                                }
                                Text(
                                    text = "Vị trí: ${sys.location.ifBlank { "Chưa cập nhật" }}",
                                    style = BqtTheme.typography.bodySm,
                                    color = BqtTheme.colors.text.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Bảo trì / sửa chữa gần nhất: ${latestDate ?: "Chưa ghi nhận"}",
                                    style = BqtTheme.typography.bodySm,
                                    color = if (latestDate != null) BqtTheme.colors.brand.primary else BqtTheme.colors.text.secondary,
                                    fontWeight = if (latestDate != null) FontWeight.Medium else FontWeight.Normal,
                                )
                            }
                            Spacer(Modifier.width(BqtTheme.spacing.space2))
                            Icon(AppIcons.ChevronRight, contentDescription = "Xem chi tiết ${sys.name}", tint = BqtTheme.colors.text.tertiary)
                        }
                    }
                }
            }
        }
    }

    detailSystem?.let { sys ->
        val sysAssetIds = remember(sys.id, assets) {
            assets.filter { it.systemId == sys.id }.map { it.id }.toSet()
        }
        val activeMaintenance = remember(sys.id, sysAssetIds, maintenanceList) {
            sortMaintenanceByNearestDate(
                maintenanceList.filter { rec ->
                    (rec.systemId == sys.id || (rec.assetId.isNotBlank() && rec.assetId in sysAssetIds)) &&
                        rec.status in listOf("planned", "in_progress")
                },
            )
        }
        val latestDate = remember(sys.id, assets, maintenanceList) {
            latestMaintenanceDateForSystem(sys.id, assets, maintenanceList)
        }
        SystemDetailBottomSheet(
            system = sys,
            latestMaintenanceDate = latestDate,
            systemMaintenance = activeMaintenance,
            canCreateMaintenance = canCreate,
            canUpdate = canUpdate,
            saving = saving,
            onEditSystem = {
                detailSystemId = null
                viewModel.openOverlay(OverlayDestination.SystemEdit(sys))
            },
            onAddMaintenance = {
                detailSystemId = null
                viewModel.openOverlay(OverlayDestination.MaintenanceCreate(defaultSystemId = sys.id))
            },
            onOpenMaintenanceDetail = { rec ->
                detailSystemId = null
                detailMaintenance = rec
            },
            onDismiss = { detailSystemId = null },
        )
    }

    detailMaintenance?.let { rec ->
        MaintenanceDetailBottomSheet(
            record = rec,
            systemName = resolveSystemName(rec.systemId, rec.assetId, systems, assets),
            assetName = assets.firstOrNull { it.id == rec.assetId }?.name,
            canUpdate = canUpdate,
            canDelete = canDelete,
            saving = saving,
            attachmentsLabel = "Xem tài liệu",
            onAttachments = {
                detailMaintenance = null
                viewModel.openOverlay(OverlayDestination.Attachments("maintenance", rec.id, rec.title))
            },
            onEdit = {
                detailMaintenance = null
                viewModel.openOverlay(OverlayDestination.MaintenanceEdit(rec))
            },
            onDelete = {
                detailMaintenance = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteMaintenanceRecord(t, wsId, rec.id, rec.updatedAt) }
                        info = "Đã xóa mềm bản ghi bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa bản ghi bảo trì."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { detailMaintenance = null },
        )
    }
}

/**
 * Màn hình Bảo trì, sửa chữa: hiển thị các lịch theo thứ tự ngày tháng gần nhất.
 */
@Composable
fun OperationsMaintenanceScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val canCreate = viewModel.can("operations", "create")
    val canUpdate = viewModel.can("operations", "update")
    val canDelete = viewModel.can("operations", "delete")
    val canExport = viewModel.can("operations", "export")

    var records by remember(wsId) { mutableStateOf<List<MaintenanceRecord>>(emptyList()) }
    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }

    var statusFilter by remember { mutableStateOf<String?>(null) }
    var detailRecord by remember { mutableStateOf<MaintenanceRecord?>(null) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, "maintenance") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất lịch bảo trì, sửa chữa (CSV)."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            coroutineScope {
                val mDef = async { viewModel.runAuthed { t, a -> a.maintenanceRecords(t, wsId) } }
                val sDef = async { viewModel.runAuthed { t, a -> a.systems(t, wsId) } }
                val aDef = async { viewModel.runAuthed { t, a -> a.assets(t, wsId) } }
                records = mDef.await()
                systems = sDef.await()
                assets = aDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải lịch bảo trì, sửa chữa."
        } finally {
            loading = false
        }
    }

    val sortedRecords = remember(records, statusFilter) {
        val base = if (statusFilter == null) records else records.filter { it.status == statusFilter }
        sortMaintenanceByNearestDate(base)
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Bảo trì, sửa chữa (${sortedRecords.size})", onBack) {
            if (canExport) {
                BqtSmallActionButton(
                    text = "CSV",
                    onClick = { exportPicker.launch("bao-tri-sua-chua.csv") },
                    tone = BqtTone.Neutral,
                )
            }
            if (canCreate) {
                if (canExport) Spacer(Modifier.width(BqtTheme.spacing.space2))
                BqtSmallActionButton(
                    text = "+ Tạo lịch",
                    onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceCreate()) },
                    tone = BqtTone.Brand,
                )
            }
        }
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            item {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                ) {
                    BqtFilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = "Tất cả (${records.size})",
                    )
                    listOf("planned", "in_progress", "completed", "cancelled").forEach { st ->
                        val cnt = records.count { it.status == st }
                        BqtFilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = "${maintenanceStatusLabel(st)} ($cnt)",
                        )
                    }
                }
            }

            if (sortedRecords.isEmpty() && !loading) {
                item {
                    EmptyStateCard(
                        "Chưa có lịch bảo trì, sửa chữa",
                        "Nhấn + Tạo lịch để lập kế hoạch bảo trì hoặc sửa chữa hệ thống tòa nhà.",
                    )
                }
            } else {
                items(sortedRecords, key = { it.id }) { rec ->
                    val systemName = resolveSystemName(rec.systemId, rec.assetId, systems, assets)
                    val dateStr = rec.scheduledAt.ifBlank { rec.completedAt }.take(10)
                    val relTag = relativeDateTag(dateStr)
                    val contentDesc = rec.notes.ifBlank {
                        listOf(rec.vendor, assets.firstOrNull { it.id == rec.assetId }?.name)
                            .filter { !it.isNullOrBlank() }
                            .joinToString(" · ")
                            .ifBlank { "Bảo trì, sửa chữa định kỳ theo kế hoạch" }
                    }
                    val (stBg, stFg) = maintenanceStatusColors(rec.status)

                    BqtCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { detailRecord = rec },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = rec.title,
                                        style = BqtTheme.typography.titleCard,
                                        color = BqtTheme.colors.text.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(BqtTheme.spacing.space2))
                                    StatusPill(maintenanceStatusLabel(rec.status), stBg, stFg)
                                }

                                Text(
                                    text = contentDesc,
                                    style = BqtTheme.typography.bodySm,
                                    color = BqtTheme.colors.text.secondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                Text(
                                    text = "Hệ thống: $systemName",
                                    style = BqtTheme.typography.bodySm,
                                    color = BqtTheme.colors.brand.primary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                val dateLabel = buildString {
                                    append("Ngày: ")
                                    append(formatDate(dateStr, fallback = "Chưa ấn định"))
                                    if (relTag.isNotBlank()) append(" · $relTag")
                                }
                                Text(
                                    text = dateLabel,
                                    style = BqtTheme.typography.labelBadge,
                                    color = if (relTag == "Hôm nay") BqtTheme.colors.status.warning.onSubtle else BqtTheme.colors.text.secondary,
                                )
                            }
                            Spacer(Modifier.width(BqtTheme.spacing.space2))
                            Icon(
                                AppIcons.ChevronRight,
                                contentDescription = "Xem chi tiết ${rec.title}",
                                tint = BqtTheme.colors.text.tertiary,
                            )
                        }
                    }
                }
            }
        }
    }

    detailRecord?.let { rec ->
        MaintenanceDetailBottomSheet(
            record = rec,
            systemName = resolveSystemName(rec.systemId, rec.assetId, systems, assets),
            assetName = assets.firstOrNull { it.id == rec.assetId }?.name,
            canUpdate = canUpdate,
            canDelete = canDelete,
            saving = saving,
            onAttachments = {
                detailRecord = null
                viewModel.openOverlay(OverlayDestination.Attachments("maintenance", rec.id, rec.title))
            },
            onEdit = {
                detailRecord = null
                viewModel.openOverlay(OverlayDestination.MaintenanceEdit(rec))
            },
            onDelete = {
                detailRecord = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteMaintenanceRecord(t, wsId, rec.id, rec.updatedAt) }
                        info = "Đã xóa mềm bản ghi bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa bản ghi bảo trì."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { detailRecord = null },
        )
    }
}

// ---------- Shared BottomSheets & Form Dialogs ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IssueDetailBottomSheet(
    issue: IssueItem,
    systemName: String,
    assetName: String?,
    canUpdate: Boolean,
    canDelete: Boolean,
    saving: Boolean,
    onAttachments: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(issue.title, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                PriorityPill(issue.priority)
                BqtStatusPill(issueStatusLabel(issue.status), BqtTone.Brand)
            }
            if (issue.description.isNotBlank()) {
                BqtSubtleBox {
                    Text(issue.description, style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                }
            }
            AttachmentCtaButton(
                label = "Ảnh / Tệp",
                icon = AppIcons.Camera,
                onClick = onAttachments,
            )
            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    OpsDetailRow("Nguồn phát hiện", issueSourceLabel(issue.source))
                    if (issue.location.isNotBlank()) OpsDetailRow("Vị trí", issue.location)
                    if (systemName.isNotBlank()) OpsDetailRow("Hệ thống", systemName)
                    if (!assetName.isNullOrBlank()) OpsDetailRow("Thiết bị", assetName)
                    if (issue.responsibleParty.isNotBlank()) OpsDetailRow("Đơn vị xử lý", issue.responsibleParty)
                    if (issue.reportedAt.isNotBlank()) OpsDetailRow("Thời gian báo cáo", formatDate(issue.reportedAt))
                    if (issue.resolvedAt.isNotBlank()) OpsDetailRow("Thời gian khắc phục", formatDate(issue.resolvedAt))
                }
            }
            if (issue.resolutionDetails.isNotBlank()) {
                Surface(
                    color = BqtTheme.colors.status.success.subtle,
                    shape = BqtTheme.radius.mdShape,
                    border = BorderStroke(BqtTheme.strokes.card, BqtTheme.colors.status.success.border),
                ) {
                    Text(
                        "Kết quả khắc phục: ${issue.resolutionDetails}",
                        style = BqtTheme.typography.bodyMd,
                        color = BqtTheme.colors.status.success.onSubtle,
                        modifier = Modifier.fillMaxWidth().padding(BqtTheme.spacing.space3),
                    )
                }
            }
            if (canDelete || canUpdate) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canDelete) {
                        BqtButton(
                            text = "Xóa",
                            variant = BqtButtonVariant.DangerTonal,
                            enabled = !saving,
                            leadingIcon = AppIcons.Delete,
                            onClick = onDelete,
                        )
                    }
                    if (canUpdate) {
                        BqtPrimaryButton(
                            text = "Cập nhật",
                            enabled = !saving,
                            onClick = onEdit,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(BqtTheme.spacing.space4))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskQuickDetailBottomSheet(
    task: TaskItem,
    assigneeLabel: String?,
    canUpdate: Boolean,
    saving: Boolean,
    onEdit: () -> Unit,
    canDelete: Boolean = false,
    onDelete: (() -> Unit)? = null,
    onAttachments: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (statusBg, statusFg) = taskStatusColors(task.status)
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(task.title, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                PriorityPill(task.priority)
                StatusPill(taskStatusLabel(task.status), statusBg, statusFg)
                if (task.isOverdue) BqtStatusPill("Quá hạn", BqtTone.Danger)
                else if (task.isDueToday) BqtStatusPill("Hôm nay", BqtTone.Warning)
            }
            if (task.description.isNotBlank()) {
                BqtSubtleBox {
                    Text(task.description, style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                }
            }
            if (onAttachments != null) {
                AttachmentCtaButton(
                    label = "Xem tài liệu",
                    icon = AppIcons.Document,
                    onClick = onAttachments,
                )
            }
            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    if (task.category.isNotBlank()) OpsDetailRow("Danh mục", task.category)
                    OpsDetailRow("Hạn hoàn thành", formatDate(task.dueDate, fallback = "Chưa đặt"))
                    if (!assigneeLabel.isNullOrBlank()) OpsDetailRow("Người thực hiện", assigneeLabel)
                    if (task.notes.isNotBlank()) OpsDetailRow("Ghi chú", task.notes)
                }
            }
            if ((canDelete && onDelete != null) || canUpdate) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canDelete && onDelete != null) {
                        BqtButton(
                            text = "Xóa",
                            variant = BqtButtonVariant.DangerTonal,
                            enabled = !saving,
                            leadingIcon = AppIcons.Delete,
                            onClick = onDelete,
                        )
                    }
                    if (canUpdate) {
                        BqtPrimaryButton(
                            text = "Cập nhật",
                            enabled = !saving,
                            onClick = onEdit,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(BqtTheme.spacing.space4))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SystemDetailBottomSheet(
    system: TechnicalSystem,
    latestMaintenanceDate: String?,
    systemMaintenance: List<MaintenanceRecord>,
    canCreateMaintenance: Boolean,
    canUpdate: Boolean,
    saving: Boolean,
    onEditSystem: () -> Unit,
    onAddMaintenance: () -> Unit,
    onOpenMaintenanceDetail: (MaintenanceRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (stBg, stFg) = systemStatusColors(system.status)
    val activeMaintenance = remember(systemMaintenance) {
        systemMaintenance.filter { it.status in listOf("planned", "in_progress") }
    }
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(44.dp).clip(BqtTheme.radius.mdShape).background(stBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(systemCategoryIcon(system.category), contentDescription = null, tint = stFg)
                }
                Spacer(Modifier.width(BqtTheme.spacing.space3))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                    Text(system.name, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                    StatusPill(systemStatusLabel(system.status), stBg, stFg)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    OpsDetailRow("Danh mục", system.category)
                    OpsDetailRow("Vị trí", system.location.ifBlank { "Chưa cập nhật" })
                    OpsDetailRow("Bảo trì gần nhất", latestMaintenanceDate ?: "Chưa ghi nhận")
                    if (system.notes.isNotBlank()) OpsDetailRow("Ghi chú", system.notes)
                    if (canUpdate) {
                        Spacer(Modifier.height(BqtTheme.spacing.space1))
                        BqtPrimaryButton(
                            text = "Cập nhật",
                            enabled = !saving,
                            onClick = onEditSystem,
                        )
                    }
                }
            }

            // Lịch bảo trì / sửa chữa ở trạng thái Dự kiến hoặc Đang thực hiện
            Text("Lịch bảo trì / sửa chữa", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
            if (activeMaintenance.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                ) {
                    Text(
                        "Chưa có lịch dự kiến hoặc đang thực hiện.",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                    if (canCreateMaintenance) {
                        BqtSecondaryButton(
                            text = "+ Thêm lịch bảo trì / sửa chữa",
                            onClick = onAddMaintenance,
                            fullWidth = true,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(bottom = BqtTheme.spacing.space4),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                ) {
                    activeMaintenance.forEach { rec ->
                        val (mBg, mFg) = maintenanceStatusColors(rec.status)
                        BqtCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenMaintenanceDetail(rec) },
                            contentPadding = PaddingValues(BqtTheme.spacing.space3),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        rec.title,
                                        style = BqtTheme.typography.bodyMd,
                                        color = BqtTheme.colors.text.primary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        formatDate(rec.scheduledAt.ifBlank { rec.completedAt }),
                                        style = BqtTheme.typography.bodySm.tabular(),
                                        color = BqtTheme.colors.text.secondary,
                                    )
                                }
                                Spacer(Modifier.width(BqtTheme.spacing.space2))
                                StatusPill(maintenanceStatusLabel(rec.status), mBg, mFg)
                                Spacer(Modifier.width(BqtTheme.spacing.space1))
                                Icon(
                                    AppIcons.ChevronRight,
                                    contentDescription = "Xem chi tiết ${rec.title}",
                                    tint = BqtTheme.colors.text.tertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceDetailBottomSheet(
    record: MaintenanceRecord,
    systemName: String,
    assetName: String?,
    canUpdate: Boolean,
    canDelete: Boolean,
    saving: Boolean,
    attachmentsLabel: String = "Biên bản / Tệp",
    onAttachments: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (stBg, stFg) = maintenanceStatusColors(record.status)
    val recLabel = when (record.recurrence) {
        "monthly" -> "Hàng tháng"
        "quarterly" -> "Hàng quý"
        "yearly" -> "Hàng năm"
        else -> "1 lần"
    }
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(record.title, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                BqtStatusPill("Bảo trì, sửa chữa", BqtTone.Info)
                StatusPill(maintenanceStatusLabel(record.status), stBg, stFg)
            }

            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    Text("Nội dung bảo trì / sửa chữa", style = BqtTheme.typography.labelBadge, color = BqtTheme.colors.text.secondary)
                    if (record.notes.isNotBlank()) {
                        Text(record.notes, style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    } else {
                        Text("Chưa có nội dung chi tiết", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
                    }
                    AttachmentCtaButton(
                        label = attachmentsLabel,
                        icon = AppIcons.Document,
                        onClick = onAttachments,
                    )
                }
            }

            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    OpsDetailRow("Hệ thống", systemName)
                    if (!assetName.isNullOrBlank()) OpsDetailRow("Thiết bị", assetName)
                    OpsDetailRow("Ngày dự kiến", formatDate(record.scheduledAt, fallback = "Chưa ấn định"))
                    if (record.completedAt.isNotBlank()) OpsDetailRow("Ngày hoàn thành", formatDate(record.completedAt))
                    OpsDetailRow("Chu kỳ", recLabel)
                    if (record.vendor.isNotBlank()) OpsDetailRow("Đơn vị thực hiện", record.vendor)
                    record.cost?.let { OpsDetailRow("Chi phí", formatVnd(it)) }
                }
            }

            if (canDelete || canUpdate) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canDelete) {
                        BqtButton(
                            text = "Xóa",
                            variant = BqtButtonVariant.DangerTonal,
                            enabled = !saving,
                            leadingIcon = AppIcons.Delete,
                            onClick = onDelete,
                        )
                    }
                    if (canUpdate) {
                        BqtPrimaryButton(
                            text = "Cập nhật",
                            enabled = !saving,
                            onClick = onEdit,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(BqtTheme.spacing.space4))
            }
        }
    }
}

@Composable
private fun OpsDetailRow(label: String, value: String) {
    BqtKeyValueRow(label = label, value = value)
}

@Composable
private fun TechnicalSystemDropdownField(
    systems: List<TechnicalSystem>,
    selectedSystemId: String,
    onSelectSystem: (String) -> Unit,
    label: String = "Hệ thống liên quan",
    noneLabel: String = "Không chọn hệ thống",
) {
    SearchableDropdownField(
        items = systems,
        selectedId = selectedSystemId,
        itemId = { it.id },
        itemTitle = { it.name },
        itemSubtitle = { it.location },
        label = label,
        placeholder = "Nhập ký tự để lọc tên hệ thống...",
        noneLabel = noneLabel,
        emptyResultLabel = "Không tìm thấy hệ thống phù hợp",
        clearContentDescription = "Xóa chọn hệ thống",
        onSelectId = onSelectSystem,
    )
}

/**
 * Màn hình mới: Thêm mới hoặc cập nhật hệ thống kỹ thuật.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    existing: TechnicalSystem? = null,
    onBack: () -> Unit,
) {
    val isEdit = existing != null
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()

    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var loadingSystems by remember(wsId) { mutableStateOf(true) }

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "") }
    var location by remember(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "active") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        loadingSystems = true
        runCatching { viewModel.runAuthed { t, a -> a.systems(t, wsId) } }
            .onSuccess { systems = it }
        loadingSystems = false
    }

    val categorySuggestions = remember(uiState.catalogs, systems) {
        (uiState.catalogs.filter { it.catalogKind == "system_category" && it.active }.map { it.name } +
            systems.map { it.category })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(if (isEdit) "Cập nhật hệ thống" else "Thêm hệ thống", onBack)
        if (loadingSystems || saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    BqtTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = "Tên hệ thống *",
                        placeholder = "VD: Thang máy Tháp A...",
                        singleLine = true,
                    )
                    AutocompleteTextField(
                        value = category,
                        onValueChange = { category = it; error = null },
                        suggestions = categorySuggestions,
                        label = "Danh mục hệ thống *",
                        placeholder = "Nhập ký tự để xem gợi ý hoặc nhập mới...",
                        newItemPrefix = "Hệ thống mới",
                        clearContentDescription = "Xóa danh mục hệ thống",
                    )
                    BqtTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = "Vị trí (Tòa / Tầng / Khu vực)",
                        placeholder = "VD: Tầng hầm B1, phòng kỹ thuật...",
                        singleLine = true,
                    )

                    Text("Trạng thái:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        listOf("active" to "Hoạt động", "under_maintenance" to "Đang bảo trì", "inactive" to "Ngưng hoạt động").forEach { (k, lbl) ->
                            BqtFilterChip(selected = status == k, onClick = { status = k }, label = lbl)
                        }
                    }

                    BqtTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "Ghi chú",
                        placeholder = "Ghi chú thêm...",
                        singleLine = false,
                        minLines = 3,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onBack,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (isEdit) "Cập nhật" else "Thêm hệ thống",
                    enabled = !saving && name.isNotBlank() && category.isNotBlank(),
                    loading = saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val editingRecord = existing
                                val payload = JSONObject()
                                    .put("name", name.trim())
                                    .put("category", category.trim())
                                    .put("status", status)
                                    .put("location", location.trim().ifBlank { JSONObject.NULL })
                                    .put("notes", notes.trim().ifBlank { JSONObject.NULL })
                                if (editingRecord == null) {
                                    viewModel.runAuthed { t, a -> a.createSystem(t, wsId, payload) }
                                    viewModel.postNotice("Đã thêm hệ thống kỹ thuật mới.")
                                } else {
                                    viewModel.runAuthed { t, a ->
                                        a.updateSystem(t, wsId, editingRecord.id, editingRecord.updatedAt, payload)
                                    }
                                    viewModel.postNotice("Đã cập nhật hệ thống.")
                                }
                                onBack()
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu hệ thống."
                            } finally {
                                saving = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }
}

/**
 * Màn hình mới: Tạo hoặc cập nhật lịch bảo trì, sửa chữa.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaintenanceFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    existing: MaintenanceRecord? = null,
    defaultSystemId: String = "",
    onBack: () -> Unit,
) {
    val isEdit = existing != null
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val todayIso = remember { LocalDate.now().toString() }
    val todayDisplay = formatDate(todayIso)

    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var loadingSystems by remember(wsId) { mutableStateOf(true) }

    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    var systemId by remember(existing?.id, defaultSystemId) { mutableStateOf(existing?.systemId ?: defaultSystemId) }
    var scheduled by remember(existing?.id) {
        mutableStateOf(formatDate(existing?.scheduledAt?.ifBlank { todayIso } ?: todayIso))
    }
    var completedAt by remember(existing?.id) {
        mutableStateOf(
            if (existing?.status == "completed" && existing.completedAt.isBlank()) todayDisplay
            else formatDate(existing?.completedAt.orEmpty()),
        )
    }
    var vendor by remember(existing?.id) { mutableStateOf(existing?.vendor ?: "") }
    var cost by remember(existing?.id) { mutableStateOf(existing?.cost?.toString() ?: "") }
    var recurrence by remember(existing?.id) { mutableStateOf(existing?.recurrence ?: "none") }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "planned") }

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        loadingSystems = true
        runCatching { viewModel.runAuthed { t, a -> a.systems(t, wsId) } }
            .onSuccess { systems = it }
        loadingSystems = false
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(if (isEdit) "Cập nhật lịch bảo trì" else "Tạo lịch bảo trì, sửa chữa", onBack)
        if (loadingSystems || saving) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    BqtTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = "Tiêu đề lịch *",
                        placeholder = "VD: Bảo trì định kỳ thang máy T1...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "Nội dung bảo trì / sửa chữa",
                        placeholder = "Chi tiết hạng mục thực hiện...",
                        singleLine = false,
                        minLines = 3,
                    )
                    TechnicalSystemDropdownField(
                        systems = systems,
                        selectedSystemId = systemId,
                        onSelectSystem = { systemId = it },
                        label = "Hệ thống",
                        noneLabel = "Chung (không chọn hệ thống)",
                    )
                    DateInputField(
                        value = scheduled,
                        onValueChange = { scheduled = it; error = null },
                        label = "Ngày bảo trì (${systemDateLabel()})",
                        sheetTitle = "Ngày bảo trì",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (status == "completed") {
                        DateInputField(
                            value = completedAt,
                            onValueChange = { completedAt = it; error = null },
                            label = "Ngày hoàn thành (${systemDateLabel()})",
                            sheetTitle = "Ngày hoàn thành",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BqtTextField(
                        value = vendor,
                        onValueChange = { vendor = it },
                        label = "Đơn vị thực hiện",
                        placeholder = "Nhập tên nhà thầu / đơn vị...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = cost,
                        onValueChange = { cost = it.filter(Char::isDigit) },
                        label = "Chi phí dự kiến / thực tế (${systemCurrencyUnit()})",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        tabularText = true,
                    )

                    Text("Chu kỳ định kỳ:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        listOf("none" to "1 lần", "monthly" to "Tháng", "quarterly" to "Quý", "yearly" to "Năm").forEach { (k, lbl) ->
                            BqtFilterChip(selected = recurrence == k, onClick = { recurrence = k }, label = lbl)
                        }
                    }

                    Text("Trạng thái:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        listOf("planned", "in_progress", "completed", "cancelled").forEach { st ->
                            BqtFilterChip(
                                selected = status == st,
                                onClick = {
                                    status = st
                                    if (st == "completed" && completedAt.isBlank()) completedAt = todayDisplay
                                },
                                label = maintenanceStatusLabel(st),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onBack,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (isEdit) "Cập nhật" else "Tạo lịch",
                    enabled = !saving && title.isNotBlank(),
                    loading = saving,
                    onClick = {
                        val isoScheduled = parseDateInputToIso(scheduled)
                        if (isoScheduled == null) {
                            error = "Ngày bảo trì không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                        val isoCompleted = if (status == "completed") {
                            parseDateInputToIso(completedAt.ifBlank { todayDisplay })
                        } else {
                            ""
                        }
                        if (isoCompleted == null) {
                            error = "Ngày hoàn thành không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val editingRecord = existing
                                val payload = JSONObject()
                                    .put("title", title.trim())
                                    .put("status", status)
                                    .put("system_id", systemId.ifBlank { JSONObject.NULL })
                                    .put("asset_id", editingRecord?.assetId?.ifBlank { null } ?: JSONObject.NULL)
                                    .put("scheduled_at", isoScheduled.ifBlank { JSONObject.NULL })
                                    .put("completed_at", if (status == "completed") isoCompleted.ifBlank { todayIso } else JSONObject.NULL)
                                    .put("vendor", vendor.trim().ifBlank { JSONObject.NULL })
                                    .put("cost", cost.toLongOrNull() ?: JSONObject.NULL)
                                    .put("recurrence", recurrence.ifBlank { JSONObject.NULL })
                                    .put("notes", notes.trim().ifBlank { JSONObject.NULL })
                                if (editingRecord == null) {
                                    viewModel.runAuthed { t, a -> a.createMaintenanceRecord(t, wsId, payload) }
                                    viewModel.postNotice("Đã tạo lịch bảo trì, sửa chữa.")
                                } else {
                                    viewModel.runAuthed { t, a ->
                                        a.updateMaintenanceRecord(t, wsId, editingRecord.id, editingRecord.updatedAt, payload)
                                    }
                                    viewModel.postNotice("Đã cập nhật lịch bảo trì, sửa chữa.")
                                }
                                onBack()
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu lịch bảo trì."
                            } finally {
                                saving = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }
}
