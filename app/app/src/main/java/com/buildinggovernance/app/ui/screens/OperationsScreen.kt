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
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quản trị",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (canOpsView) {
                    IconButton(onClick = { viewModel.openOverlay(OverlayDestination.OperationsMaintenance) }) {
                        Icon(AppIcons.Calendar, contentDescription = "Lịch bảo trì, sửa chữa", tint = BrandPrimary)
                    }
                    IconButton(onClick = { viewModel.openOverlay(OverlayDestination.OperationsSystems) }) {
                        Icon(AppIcons.SystemChip, contentDescription = "Hệ thống tòa nhà", tint = BrandPrimary)
                    }
                }
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            // Section 1: Sự cố (hiển thị tối đa 2 sự cố xếp từ Cao -> Trung bình -> Thấp)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Sự cố", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Đang theo dõi: $openIssuesCount/${issues.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                )
                            }
                            TextButton(
                                onClick = { viewModel.openOverlay(OverlayDestination.OperationsIssues) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("Xem hết", maxLines = 1, softWrap = false)
                            }
                        }

                        if (canOpsCreate) {
                            OutlinedButton(
                                onClick = { viewModel.openOverlay(OverlayDestination.IssueCreate) },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Thêm sự cố")
                            }
                        }

                        if (topIssues.isEmpty()) {
                            Text(
                                "Chưa ghi nhận sự cố nào cần theo dõi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
                            )
                        } else {
                            topIssues.forEachIndexed { idx, issue ->
                                IssueSummaryRow(
                                    issue = issue,
                                    systemName = resolveSystemName(issue.systemId, issue.assetId, systems, assets),
                                    onClick = { detailIssue = issue },
                                )
                                if (idx < topIssues.lastIndex) {
                                    HorizontalDivider(color = BrandSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Công việc theo dõi (công việc tự tạo + lịch bảo trì, sửa chữa, hiển thị tối đa 5)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Công việc theo dõi", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Đang mở: ${followUpItems.size} · Quá hạn: $overdueCount",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overdueCount > 0) BrandError else BrandMutedText,
                                )
                            }
                            TextButton(
                                onClick = { viewModel.openOverlay(OverlayDestination.Tasks(includeMaintenance = true)) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("Xem tất cả", maxLines = 1, softWrap = false)
                            }
                        }

                        if (canTasksCreate) {
                            OutlinedButton(
                                onClick = { viewModel.openOverlay(OverlayDestination.TaskCreate) },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Thêm công việc")
                            }
                        }

                        if (topFollowUp.isEmpty()) {
                            Text(
                                "Hiện không có công việc nào cần theo dõi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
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
                                    HorizontalDivider(color = BrandSurfaceVariant)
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
        "high" -> BrandError
        "low" -> BrandMutedText
        else -> BrandWarning
    }
    val shortDescription = issue.description.ifBlank {
        listOf(issue.location, systemName, issueSourceLabel(issue.source))
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                PriorityPill(issue.priority)
            }
            if (shortDescription.isNotBlank()) {
                Text(
                    text = shortDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val meta = listOf(issueStatusLabel(issue.status), issue.location.ifBlank { systemName })
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.labelMedium, color = BrandPrimary)
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            AppIcons.ChevronRight,
            contentDescription = "Xem chi tiết ${issue.title}",
            tint = BrandMutedText,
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
            if (canExport) TextButton(onClick = { exportPicker.launch("su-co.csv") }) { Text("CSV") }
            if (canCreate) Button(onClick = { viewModel.openOverlay(OverlayDestination.IssueCreate) }) { Text("+ Sự cố") }
        }

        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = {
                        Icon(AppIcons.Search, contentDescription = null, tint = BrandMutedText)
                    },
                    placeholder = {
                        Text(
                            "Tìm tên sự cố...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(AppIcons.Close, contentDescription = "Xóa từ khóa")
                            }
                        }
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                isSearchMode = true
                            }
                        },
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (hasActiveFilter) BrandPrimaryContainer else BrandBackground,
                    border = BorderStroke(
                        1.dp,
                        if (hasActiveFilter) BrandPrimary else BrandSurfaceVariant,
                    ),
                ) {
                    FilterIconButtonWithBadge(
                        activeCount = filterCriteria.activeCount,
                        contentDescription = "Lọc sự cố",
                        modifier = Modifier.size(52.dp),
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
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("Đóng")
                    }
                }
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (isSearchMode) {
            HorizontalDivider(color = BrandSurfaceVariant)
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                style = MaterialTheme.typography.titleMedium,
                                color = BrandPrimary,
                            )
                            if (searchHistory.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        searchHistory = clearScopedSearchHistory(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Xóa tất cả")
                                }
                            }
                        }
                    }

                    if (searchHistory.isEmpty()) {
                        item {
                            Text(
                                "Chưa có lịch sử tìm kiếm. Nhập tên sự cố để tra cứu.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
                            )
                        }
                    } else {
                        items(searchHistory, key = { "issue_hist_$it" }) { term ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        searchQuery = term
                                        searchHistory = saveScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, term)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        AppIcons.History,
                                        contentDescription = null,
                                        tint = BrandMutedText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        term,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(
                                        onClick = {
                                            searchHistory = removeScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, term)
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            AppIcons.Close,
                                            contentDescription = "Xóa lịch sử $term",
                                            tint = BrandMutedText,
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
                            style = MaterialTheme.typography.titleMedium,
                            color = BrandPrimary,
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
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        searchHistory = saveScopedSearchHistoryTerm(context, ISSUE_SEARCH_HISTORY_PREFS, historyKey, searchQuery)
                                        detailIssue = issue
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Column(Modifier.padding(14.dp)) {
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
            }
        } else {
            InfoBanner(info) { info = null }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    ErrorBanner(error) { error = null }
                }

                if (hasActiveFilter) {
                    item {
                        Surface(
                            color = BrandPrimaryContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Đang áp dụng ${filterCriteria.activeCount} tiêu chí lọc",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandPrimary,
                                    fontWeight = FontWeight.Medium,
                                )
                                TextButton(
                                    onClick = { filterCriteria = IssueFilterCriteria() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Xóa lọc")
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
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { detailIssue = issue },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(Modifier.padding(14.dp)) {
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

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text("Tên sự cố *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Vị trí (Tòa / Tầng / Khu vực)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Mô tả ngắn / chi tiết") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("Mức độ:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("high", "medium", "low").forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(priorityLabel(p)) })
                        }
                    }

                    if (isEdit) {
                        Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("open", "in_progress", "waiting", "resolved", "closed").forEach { st ->
                                FilterChip(
                                    selected = status == st,
                                    onClick = { status = st },
                                    label = { Text(issueStatusLabel(st)) },
                                )
                            }
                        }
                    }

                    Text("Nguồn phát hiện:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("personal_observation", "resident_feedback", "bql_report", "technical_incident", "vendor_report").forEach { src ->
                            FilterChip(selected = source == src, onClick = { source = src }, label = { Text(issueSourceLabel(src)) })
                        }
                    }

                    TechnicalSystemDropdownField(
                        systems = systems,
                        selectedSystemId = systemId,
                        onSelectSystem = { systemId = it },
                        label = "Hệ thống liên quan",
                        noneLabel = "Không chọn hệ thống",
                    )

                    OutlinedTextField(
                        value = responsible,
                        onValueChange = { responsible = it },
                        label = { Text("Đơn vị / Người xử lý") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onBack,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = !saving && title.isNotBlank(),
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
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        when {
                            saving -> "Đang lưu..."
                            isEdit -> "Cập nhật"
                            else -> "Ghi nhận sự cố"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tiêu chí lọc sự cố", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            Text("Mức độ", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = draft.priority == null,
                    onClick = { draft = draft.copy(priority = null) },
                    label = { Text("Tất cả") },
                )
                listOf("high", "medium", "low").forEach { p ->
                    FilterChip(
                        selected = draft.priority == p,
                        onClick = { draft = draft.copy(priority = if (draft.priority == p) null else p) },
                        label = { Text(priorityLabel(p)) },
                    )
                }
            }

            Text("Trạng thái", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = draft.status == null,
                    onClick = { draft = draft.copy(status = null) },
                    label = { Text("Tất cả") },
                )
                listOf("open", "in_progress", "waiting", "resolved", "closed").forEach { st ->
                    FilterChip(
                        selected = draft.status == st,
                        onClick = { draft = draft.copy(status = if (draft.status == st) null else st) },
                        label = { Text(issueStatusLabel(st)) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) {
                    Text("Đặt lại")
                }
                Button(onClick = { onApply(draft) }, modifier = Modifier.weight(1f)) {
                    Text("Áp dụng")
                }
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
            if (canExport) TextButton(onClick = { exportPicker.launch("he-thong.csv") }) { Text("CSV") }
            if (canCreate) Button(onClick = { viewModel.openOverlay(OverlayDestination.SystemCreate) }) { Text("+ Hệ thống") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            item {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Tất cả (${systems.size})") },
                    )
                    listOf("active", "under_maintenance", "inactive").forEach { st ->
                        val cnt = systems.count { it.status == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text("${systemStatusLabel(st)} ($cnt)") },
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
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { detailSystemId = sys.id },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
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
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = sys.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(systemStatusLabel(sys.status), stBg, stFg)
                                }
                                Text(
                                    text = "Vị trí: ${sys.location.ifBlank { "Chưa cập nhật" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Bảo trì / sửa chữa gần nhất: ${latestDate ?: "Chưa ghi nhận"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (latestDate != null) BrandPrimary else BrandMutedText,
                                    fontWeight = if (latestDate != null) FontWeight.Medium else FontWeight.Normal,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Icon(AppIcons.ChevronRight, contentDescription = "Xem chi tiết ${sys.name}", tint = BrandMutedText)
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
            if (canExport) TextButton(onClick = { exportPicker.launch("bao-tri-sua-chua.csv") }) { Text("CSV") }
            if (canCreate) Button(onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceCreate()) }) { Text("+ Tạo lịch") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            item {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Tất cả (${records.size})") },
                    )
                    listOf("planned", "in_progress", "completed", "cancelled").forEach { st ->
                        val cnt = records.count { it.status == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text("${maintenanceStatusLabel(st)} ($cnt)") },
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

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { detailRecord = rec },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = rec.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(maintenanceStatusLabel(rec.status), stBg, stFg)
                                }

                                Text(
                                    text = contentDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                Text(
                                    text = "Hệ thống: $systemName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandPrimary,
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
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (relTag == "Hôm nay") BrandWarning else BrandMutedText,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                AppIcons.ChevronRight,
                                contentDescription = "Xem chi tiết ${rec.title}",
                                tint = BrandMutedText,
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(issue.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "Đóng") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PriorityPill(issue.priority)
                StatusPill(issueStatusLabel(issue.status), BrandPrimaryContainer, BrandPrimary)
            }
            if (issue.description.isNotBlank()) {
                Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                    Text(issue.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(12.dp))
                }
            }
            AttachmentCtaButton(
                label = "Ảnh / Tệp",
                icon = AppIcons.Camera,
                onClick = onAttachments,
            )
            Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Surface(color = BrandSuccessContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        "Kết quả khắc phục: ${issue.resolutionDetails}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrandSuccess,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
            if (canDelete || canUpdate) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canDelete) {
                        TextButton(enabled = !saving, onClick = onDelete) { Text("Xóa", color = BrandError) }
                    }
                    if (canUpdate) {
                        Button(enabled = !saving, onClick = onEdit, modifier = Modifier.weight(1f)) {
                            Text("Cập nhật", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(task.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "Đóng") }
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PriorityPill(task.priority)
                StatusPill(taskStatusLabel(task.status), statusBg, statusFg)
                if (task.isOverdue) StatusPill("Quá hạn", BrandErrorContainer, BrandError)
                else if (task.isDueToday) StatusPill("Hôm nay", BrandWarningContainer, BrandWarning)
            }
            if (task.description.isNotBlank()) {
                Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                    Text(task.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(12.dp))
                }
            }
            if (onAttachments != null) {
                AttachmentCtaButton(
                    label = "Xem tài liệu",
                    icon = AppIcons.Document,
                    onClick = onAttachments,
                )
            }
            Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (task.category.isNotBlank()) OpsDetailRow("Danh mục", task.category)
                    OpsDetailRow("Hạn hoàn thành", formatDate(task.dueDate, fallback = "Chưa đặt"))
                    if (!assigneeLabel.isNullOrBlank()) OpsDetailRow("Người thực hiện", assigneeLabel)
                    if (task.notes.isNotBlank()) OpsDetailRow("Ghi chú", task.notes)
                }
            }
            if ((canDelete && onDelete != null) || canUpdate) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canDelete && onDelete != null) {
                        TextButton(enabled = !saving, onClick = onDelete) { Text("Xóa", color = BrandError) }
                    }
                    if (canUpdate) {
                        Button(enabled = !saving, onClick = onEdit, modifier = Modifier.weight(1f)) {
                            Text("Cập nhật", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(stBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(systemCategoryIcon(system.category), contentDescription = null, tint = stFg)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(system.name, style = MaterialTheme.typography.titleLarge)
                    StatusPill(systemStatusLabel(system.status), stBg, stFg)
                }
                IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "Đóng") }
            }

            Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OpsDetailRow("Danh mục", system.category)
                    OpsDetailRow("Vị trí", system.location.ifBlank { "Chưa cập nhật" })
                    OpsDetailRow("Bảo trì gần nhất", latestMaintenanceDate ?: "Chưa ghi nhận")
                    if (system.notes.isNotBlank()) OpsDetailRow("Ghi chú", system.notes)
                    if (canUpdate) {
                        Spacer(Modifier.height(4.dp))
                        Button(
                            enabled = !saving,
                            onClick = onEditSystem,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Cập nhật")
                        }
                    }
                }
            }

            // Lịch bảo trì / sửa chữa ở trạng thái Dự kiến hoặc Đang thực hiện
            Text("Lịch bảo trì / sửa chữa", style = MaterialTheme.typography.titleMedium)
            if (activeMaintenance.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Chưa có lịch dự kiến hoặc đang thực hiện.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    if (canCreateMaintenance) {
                        OutlinedButton(
                            onClick = onAddMaintenance,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("+ Thêm lịch bảo trì / sửa chữa")
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    activeMaintenance.forEach { rec ->
                        val (mBg, mFg) = maintenanceStatusColors(rec.status)
                        Surface(
                            color = BrandBackground,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenMaintenanceDetail(rec) },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(rec.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatDate(rec.scheduledAt.ifBlank { rec.completedAt }), style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusPill(maintenanceStatusLabel(rec.status), mBg, mFg)
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    AppIcons.ChevronRight,
                                    contentDescription = "Xem chi tiết ${rec.title}",
                                    tint = BrandMutedText,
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(record.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "Đóng") }
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill("Bảo trì, sửa chữa", BrandSecondaryContainer, BrandSecondary)
                StatusPill(maintenanceStatusLabel(record.status), stBg, stFg)
            }

            Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nội dung bảo trì / sửa chữa", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                    if (record.notes.isNotBlank()) {
                        Text(record.notes, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text("Chưa có nội dung chi tiết", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    }
                    AttachmentCtaButton(
                        label = attachmentsLabel,
                        icon = AppIcons.Document,
                        onClick = onAttachments,
                    )
                }
            }

            Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canDelete) {
                        TextButton(enabled = !saving, onClick = onDelete) { Text("Xóa", color = BrandError) }
                    }
                    if (canUpdate) {
                        Button(enabled = !saving, onClick = onEdit, modifier = Modifier.weight(1f)) {
                            Text("Cập nhật", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun OpsDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
    }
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

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = { Text("Tên hệ thống *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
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
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Vị trí (Tòa / Tầng / Khu vực)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("active" to "Hoạt động", "under_maintenance" to "Đang bảo trì", "inactive" to "Ngưng hoạt động").forEach { (k, lbl) ->
                            FilterChip(selected = status == k, onClick = { status = k }, label = { Text(lbl) })
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Ghi chú") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onBack,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = !saving && name.isNotBlank() && category.isNotBlank(),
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
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        when {
                            saving -> "Đang lưu..."
                            isEdit -> "Cập nhật"
                            else -> "Thêm hệ thống"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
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

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text("Tiêu đề lịch *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Nội dung bảo trì / sửa chữa") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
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
                    OutlinedTextField(
                        value = vendor,
                        onValueChange = { vendor = it },
                        label = { Text("Đơn vị thực hiện") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = it.filter(Char::isDigit) },
                        label = { Text("Chi phí dự kiến / thực tế (${systemCurrencyUnit()})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("Chu kỳ định kỳ:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("none" to "1 lần", "monthly" to "Tháng", "quarterly" to "Quý", "yearly" to "Năm").forEach { (k, lbl) ->
                            FilterChip(selected = recurrence == k, onClick = { recurrence = k }, label = { Text(lbl) })
                        }
                    }

                    Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("planned", "in_progress", "completed", "cancelled").forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = {
                                    status = st
                                    if (st == "completed" && completedAt.isBlank()) completedAt = todayDisplay
                                },
                                label = { Text(maintenanceStatusLabel(st)) },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onBack,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = !saving && title.isNotBlank(),
                    onClick = {
                        val isoScheduled = parseDateInputToIso(scheduled)
                        if (isoScheduled == null) {
                            error = "Ngày bảo trì không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@Button
                        }
                        val isoCompleted = if (status == "completed") {
                            parseDateInputToIso(completedAt.ifBlank { todayDisplay })
                        } else {
                            ""
                        }
                        if (isoCompleted == null) {
                            error = "Ngày hoàn thành không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@Button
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
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        when {
                            saving -> "Đang lưu..."
                            isEdit -> "Cập nhật"
                            else -> "Tạo lịch"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
