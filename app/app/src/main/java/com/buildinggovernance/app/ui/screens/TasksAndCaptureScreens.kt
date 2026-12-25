package com.buildinggovernance.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.designsystem.components.*
import com.buildinggovernance.app.ui.designsystem.illustrations.BqtEmptyStateVariant
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

private const val TASK_SEARCH_HISTORY_PREFS = "task_search_history"

private data class TaskFilterCriteria(
    val source: String? = null,
    val priority: String? = null,
    val status: String? = null,
) {
    val activeCount: Int
        get() = listOfNotNull(source, priority, status).size
}

@Composable
fun TasksScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    includeMaintenance: Boolean = false,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val historyKey = if (wsId.isBlank()) "" else "history_$wsId"
    val canCreate = viewModel.can("tasks", "create")
    val canAssignTasks = viewModel.canAssignTasks()
    val canUpdate = viewModel.can("tasks", "update")
    val canDelete = viewModel.can("tasks", "delete")
    val canExport = viewModel.can("tasks", "export")
    val canOpsView = includeMaintenance && viewModel.can("operations", "view")
    val canOpsCreate = includeMaintenance && viewModel.can("operations", "create")
    val canOpsUpdate = includeMaintenance && viewModel.can("operations", "update")
    val canOpsDelete = includeMaintenance && viewModel.can("operations", "delete")

    var tasks by remember(wsId) { mutableStateOf<List<TaskItem>>(emptyList()) }
    var maintenanceRecords by remember(wsId) { mutableStateOf<List<MaintenanceRecord>>(emptyList()) }
    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }

    var searchQuery by remember(wsId) { mutableStateOf("") }
    var isSearchMode by remember(wsId) { mutableStateOf(false) }
    var searchHistory by remember(wsId) {
        mutableStateOf(readScopedSearchHistory(context, TASK_SEARCH_HISTORY_PREFS, historyKey))
    }
    var filterCriteria by remember(wsId) { mutableStateOf(TaskFilterCriteria()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TaskItem?>(null) }
    var detailTask by remember { mutableStateOf<TaskItem?>(null) }
    var deleteMaintenanceTarget by remember { mutableStateOf<MaintenanceRecord?>(null) }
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
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, "tasks") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất danh sách công việc (CSV)."
                } catch (e: Exception) { error = e.message }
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

    LaunchedEffect(wsId, reloadKey, includeMaintenance, canOpsView) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            coroutineScope {
                val tasksDef = async { viewModel.runAuthed { t, a -> a.tasks(t, wsId) } }
                val maintDef = if (canOpsView) async { viewModel.runAuthed { t, a -> a.maintenanceRecords(t, wsId) } } else null
                val sysDef = if (canOpsView) async { viewModel.runAuthed { t, a -> a.systems(t, wsId) } } else null
                val assetsDef = if (canOpsView) async { viewModel.runAuthed { t, a -> a.assets(t, wsId) } } else null
                tasks = tasksDef.await()
                maintenanceRecords = maintDef?.await() ?: emptyList()
                systems = sysDef?.await() ?: emptyList()
                assets = assetsDef?.await() ?: emptyList()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải công việc."
        } finally { loading = false }
    }

    val today = LocalDate.now()
    val hasActiveFilter = filterCriteria.activeCount > 0

    fun buildCombinedEntries(titleNeedle: String): List<FollowUpScreenEntry> {
        val src = filterCriteria.source
        val prio = filterCriteria.priority
        val st = filterCriteria.status
        val needle = titleNeedle.trim()

        val matchedTasks = if (includeMaintenance && src == "maintenance") {
            emptyList()
        } else {
            tasks.filter { task ->
                val matchTitle = needle.isBlank() || task.title.contains(needle, ignoreCase = true)
                val matchPrio = prio == null || task.priority == prio
                val matchStatus = when (st) {
                    null -> true
                    "overdue" -> task.isOverdue
                    else -> task.status == st
                }
                matchTitle && matchPrio && matchStatus
            }
        }

        val matchedMaintenance = if (!canOpsView || src == "tasks" || prio != null) {
            emptyList()
        } else {
            maintenanceRecords.filter { rec ->
                val matchTitle = needle.isBlank() || rec.title.contains(needle, ignoreCase = true)
                val matchStatus = when (st) {
                    null -> true
                    "overdue" -> isMaintenanceOverdue(rec, today)
                    "todo" -> rec.status == "planned"
                    else -> rec.status == st
                }
                matchTitle && matchStatus
            }
        }

        if (!includeMaintenance) {
            return matchedTasks.map {
                FollowUpScreenEntry.Task(it, sortGroup = 0, sortBucket = 0, sortDate = it.dueDate)
            }
        }

        val taskEntries = matchedTasks.map { task ->
            val isClosed = task.status in listOf("completed", "cancelled")
            val bucket = when {
                isClosed -> 5
                task.isOverdue -> 0
                task.isDueToday -> 1
                task.priority == "high" || task.status == "in_progress" -> 2
                task.dueDate.isNotBlank() -> 3
                else -> 4
            }
            FollowUpScreenEntry.Task(
                task = task,
                sortGroup = if (isClosed) 1 else 0,
                sortBucket = bucket,
                sortDate = task.dueDate.ifBlank { "9999-12-31" },
            )
        }
        val maintEntries = matchedMaintenance.map { rec ->
            val isClosed = rec.status in listOf("completed", "cancelled")
            val overdue = isMaintenanceOverdue(rec, today)
            val dueToday = isMaintenanceDueToday(rec, today)
            val bucket = when {
                isClosed -> 5
                overdue -> 0
                dueToday -> 1
                rec.status == "in_progress" -> 2
                rec.scheduledAt.isNotBlank() -> 3
                else -> 4
            }
            FollowUpScreenEntry.Maintenance(
                record = rec,
                systemName = resolveSystemName(rec.systemId, rec.assetId, systems, assets),
                overdue = overdue,
                dueToday = dueToday,
                sortGroup = if (isClosed) 1 else 0,
                sortBucket = bucket,
                sortDate = rec.scheduledAt.take(10).ifBlank { rec.completedAt.take(10) }.ifBlank { "9999-12-31" },
            )
        }
        return (taskEntries + maintEntries).sortedWith(
            compareBy<FollowUpScreenEntry> { it.sortGroup }
                .thenBy { it.sortBucket }
                .thenBy { it.sortDate },
        )
    }

    val displayEntries = remember(tasks, maintenanceRecords, systems, assets, filterCriteria, includeMaintenance, canOpsView) {
        buildCombinedEntries("")
    }

    val searchMatchedEntries = remember(tasks, maintenanceRecords, systems, assets, searchQuery, filterCriteria, includeMaintenance, canOpsView) {
        if (searchQuery.isBlank()) emptyList() else buildCombinedEntries(searchQuery)
    }

    val screenTitle = if (includeMaintenance) {
        "Bảo trì sửa chữa (${displayEntries.size})"
    } else {
        "Công việc (${displayEntries.size})"
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = BqtTheme.colors.surface.surface, shadowElevation = BqtTheme.elevation.card) {
            Column {
                BqtTopOverlayBar(
                    title = screenTitle,
                    onBack = onBack,
                    showDivider = false,
                    shadowElevation = 0.dp,
                ) {
                    if (includeMaintenance) {
                        if (canAssignTasks) {
                            BqtSmallActionButton(
                                text = "Giao việc",
                                onClick = { viewModel.openOverlay(OverlayDestination.TaskCreate) },
                                tone = BqtTone.Brand,
                            )
                        }
                        if (canOpsCreate) {
                            if (canAssignTasks) Spacer(Modifier.width(BqtTheme.spacing.space2))
                            BqtSmallActionButton(
                                text = "+ Lịch",
                                onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceCreate()) },
                                tone = BqtTone.Brand,
                            )
                        }
                    } else {
                        if (canExport) {
                            BqtSmallActionButton(
                                text = "CSV",
                                onClick = { exportPicker.launch("cong-viec.csv") },
                                tone = BqtTone.Neutral,
                            )
                        }
                        if (canCreate && canAssignTasks) {
                            if (canExport) Spacer(Modifier.width(BqtTheme.spacing.space2))
                            BqtSmallActionButton(
                                text = "Giao việc",
                                onClick = { viewModel.openOverlay(OverlayDestination.TaskCreate) },
                                tone = BqtTone.Brand,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = BqtTheme.spacing.space4, end = BqtTheme.spacing.space4, bottom = BqtTheme.spacing.space3),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                ) {
                    BqtTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "",
                        placeholder = if (includeMaintenance) "Tìm lịch bảo trì, sửa chữa" else "Tìm tên công việc...",
                        leadingIcon = {
                            Icon(AppIcons.Search, contentDescription = null, tint = BqtTheme.colors.text.tertiary)
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                val q = searchQuery.trim()
                                if (q.isNotBlank()) {
                                    searchHistory = saveScopedSearchHistoryTerm(context, TASK_SEARCH_HISTORY_PREFS, historyKey, q)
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
                    FilterIconButtonWithBadge(
                        activeCount = filterCriteria.activeCount,
                        isActive = hasActiveFilter,
                        contentDescription = if (includeMaintenance) "Lọc bảo trì sửa chữa" else "Lọc công việc",
                        borderColor = if (hasActiveFilter) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                        onClick = { showFilterSheet = true },
                    )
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
                                        searchHistory = clearScopedSearchHistory(context, TASK_SEARCH_HISTORY_PREFS, historyKey)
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
                                if (includeMaintenance) {
                                    "Chưa có lịch sử tìm kiếm. Nhập nội dung bảo trì hoặc công việc để tra cứu."
                                } else {
                                    "Chưa có lịch sử tìm kiếm. Nhập tên công việc để tra cứu."
                                },
                                style = BqtTheme.typography.bodySm,
                                color = BqtTheme.colors.text.secondary,
                            )
                        }
                    } else {
                        items(searchHistory, key = { "task_hist_$it" }) { term ->
                            BqtCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    searchQuery = term
                                    searchHistory = saveScopedSearchHistoryTerm(context, TASK_SEARCH_HISTORY_PREFS, historyKey, term)
                                },
                                contentPadding = PaddingValues(
                                    horizontal = BqtTheme.spacing.space3,
                                    vertical = BqtTheme.spacing.space3,
                                ),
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
                                            searchHistory = removeScopedSearchHistoryTerm(context, TASK_SEARCH_HISTORY_PREFS, historyKey, term)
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
                            "Kết quả tìm kiếm (${searchMatchedEntries.size})",
                            style = BqtTheme.typography.titleCard,
                            color = BqtTheme.colors.text.primary,
                        )
                    }
                    if (searchMatchedEntries.isEmpty()) {
                        item {
                            EmptyStateCard(variant = BqtEmptyStateVariant.Search)
                        }
                    } else {
                        items(
                            searchMatchedEntries,
                            key = { entry ->
                                when (entry) {
                                    is FollowUpScreenEntry.Task -> "search_task_${entry.task.id}"
                                    is FollowUpScreenEntry.Maintenance -> "search_maint_${entry.record.id}"
                                }
                            },
                        ) { entry ->
                            FollowUpEntryCard(
                                entry = entry,
                                assignees = uiState.assignees,
                                showTypeBadge = includeMaintenance,
                                showAttachmentButton = !includeMaintenance,
                                onOpenAttachments = { type, id, title ->
                                    searchHistory = saveScopedSearchHistoryTerm(context, TASK_SEARCH_HISTORY_PREFS, historyKey, searchQuery)
                                    viewModel.openOverlay(OverlayDestination.Attachments(type, id, title))
                                },
                                onOpenDetail = {
                                    searchHistory = saveScopedSearchHistoryTerm(context, TASK_SEARCH_HISTORY_PREFS, historyKey, searchQuery)
                                    when (entry) {
                                        is FollowUpScreenEntry.Task -> detailTask = entry.task
                                        is FollowUpScreenEntry.Maintenance -> detailMaintenance = entry.record
                                    }
                                },
                            )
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
                                    onClick = { filterCriteria = TaskFilterCriteria() },
                                    contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 0.dp),
                                ) {
                                    Text("Xóa lọc", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.brand.primary)
                                }
                            }
                        }
                    }
                }

                if (displayEntries.isEmpty() && !loading) {
                    item {
                        EmptyStateCard("Chưa có công việc ở mục này", "Tạo công việc mới hoặc chọn bộ lọc khác.")
                    }
                } else {
                    items(
                        displayEntries,
                        key = { entry ->
                            when (entry) {
                                is FollowUpScreenEntry.Task -> "task_${entry.task.id}"
                                is FollowUpScreenEntry.Maintenance -> "maint_${entry.record.id}"
                            }
                        },
                    ) { entry ->
                        FollowUpEntryCard(
                            entry = entry,
                            assignees = uiState.assignees,
                            showTypeBadge = includeMaintenance,
                            showAttachmentButton = !includeMaintenance,
                            onOpenAttachments = { type, id, title ->
                                viewModel.openOverlay(OverlayDestination.Attachments(type, id, title))
                            },
                            onOpenDetail = {
                                when (entry) {
                                    is FollowUpScreenEntry.Task -> detailTask = entry.task
                                    is FollowUpScreenEntry.Maintenance -> detailMaintenance = entry.record
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        TaskFilterBottomSheet(
            current = filterCriteria,
            showSourceFilter = canOpsView,
            onApply = { applied ->
                filterCriteria = applied
                showFilterSheet = false
            },
            onReset = {
                filterCriteria = TaskFilterCriteria()
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa công việc?",
            message = "Xóa mềm \"${target.title}\" khỏi danh sách công việc.",
            confirmText = "Xóa",
            onConfirm = {
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteTask(t, wsId, target.id, target.updatedAt) }
                        info = "Đã xóa mềm công việc."
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }

    deleteMaintenanceTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa lịch bảo trì?",
            message = "Xóa mềm \"${target.title}\" khỏi danh sách bảo trì, sửa chữa.",
            confirmText = "Xóa",
            onConfirm = {
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteMaintenanceRecord(t, wsId, target.id, target.updatedAt) }
                        info = "Đã xóa mềm lịch bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
                deleteMaintenanceTarget = null
            },
            onDismiss = { deleteMaintenanceTarget = null },
        )
    }

    detailTask?.let { task ->
        TaskQuickDetailBottomSheet(
            task = task,
            assigneeLabel = uiState.assignees.firstOrNull { it.userId == task.assignedTo }?.label,
            canUpdate = canUpdate,
            canDelete = canDelete,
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
                deleteTarget = task
            },
            onDismiss = { detailTask = null },
        )
    }

    detailMaintenance?.let { record ->
        MaintenanceDetailBottomSheet(
            record = record,
            systemName = resolveSystemName(record.systemId, record.assetId, systems, assets),
            assetName = assets.firstOrNull { it.id == record.assetId }?.name,
            canUpdate = canOpsUpdate,
            canDelete = canOpsDelete,
            saving = saving,
            attachmentsLabel = "Xem tài liệu",
            onAttachments = {
                detailMaintenance = null
                viewModel.openOverlay(OverlayDestination.Attachments("maintenance", record.id, record.title))
            },
            onEdit = {
                detailMaintenance = null
                viewModel.openOverlay(OverlayDestination.MaintenanceEdit(record))
            },
            onDelete = {
                detailMaintenance = null
                deleteMaintenanceTarget = record
            },
            onDismiss = { detailMaintenance = null },
        )
    }
}

private sealed class FollowUpScreenEntry {
    abstract val sortGroup: Int
    abstract val sortBucket: Int
    abstract val sortDate: String

    data class Task(
        val task: TaskItem,
        override val sortGroup: Int,
        override val sortBucket: Int,
        override val sortDate: String,
    ) : FollowUpScreenEntry()

    data class Maintenance(
        val record: MaintenanceRecord,
        val systemName: String,
        val overdue: Boolean,
        val dueToday: Boolean,
        override val sortGroup: Int,
        override val sortBucket: Int,
        override val sortDate: String,
    ) : FollowUpScreenEntry()
}

@Composable
private fun FollowUpEntryCard(
    entry: FollowUpScreenEntry,
    assignees: List<WorkspaceMember>,
    showTypeBadge: Boolean = false,
    showAttachmentButton: Boolean = true,
    onOpenAttachments: (entityType: String, entityId: String, title: String) -> Unit,
    onOpenDetail: () -> Unit,
) {
    when (entry) {
        is FollowUpScreenEntry.Task -> {
            val task = entry.task
            val assigneeLabel = assignees.firstOrNull { it.userId == task.assignedTo }?.label
            val shortContent = task.description.ifBlank {
                buildList {
                    if (task.category.isNotBlank()) add(task.category)
                    if (task.dueDate.isNotBlank()) add("Hạn ${formatDate(task.dueDate)}")
                    if (!assigneeLabel.isNullOrBlank()) add("Giao: $assigneeLabel")
                }.joinToString(" · ")
            }.ifBlank { "Chưa có mô tả chi tiết" }
            val (statusBg, statusFg) = taskStatusColors(task.status)

            FollowUpCardLayout(
                title = task.title,
                shortContent = shortContent,
                pills = {
                    if (showTypeBadge) {
                        BqtStatusPill("Giao việc", BqtTone.Brand)
                    }
                    PriorityPill(task.priority)
                    StatusPill(taskStatusLabel(task.status), statusBg, statusFg)
                    if (task.isOverdue) {
                        BqtStatusPill("Quá hạn", BqtTone.Danger)
                    } else if (task.isDueToday) {
                        BqtStatusPill("Hôm nay", BqtTone.Warning)
                    }
                },
                onOpenAttachments = if (showAttachmentButton) {
                    { onOpenAttachments("task", task.id, task.title) }
                } else {
                    null
                },
                onOpenDetail = onOpenDetail,
            )
        }

        is FollowUpScreenEntry.Maintenance -> {
            val record = entry.record
            val shortContent = record.notes.ifBlank {
                buildList {
                    if (entry.systemName.isNotBlank()) add(entry.systemName)
                    if (record.scheduledAt.isNotBlank()) add("Lịch ${formatDate(record.scheduledAt)}")
                    if (record.vendor.isNotBlank()) add("Đơn vị: ${record.vendor}")
                }.joinToString(" · ")
            }.ifBlank { "Lịch bảo trì, sửa chữa" }
            val (statusBg, statusFg) = maintenanceStatusColors(record.status)

            FollowUpCardLayout(
                title = record.title,
                shortContent = shortContent,
                pills = {
                    BqtStatusPill("Bảo trì, sửa chữa", BqtTone.Info)
                    StatusPill(maintenanceStatusLabel(record.status), statusBg, statusFg)
                    if (entry.overdue) {
                        BqtStatusPill("Quá hạn", BqtTone.Danger)
                    } else if (entry.dueToday) {
                        BqtStatusPill("Hôm nay", BqtTone.Warning)
                    }
                },
                onOpenAttachments = if (showAttachmentButton) {
                    { onOpenAttachments("maintenance", record.id, record.title) }
                } else {
                    null
                },
                onOpenDetail = onOpenDetail,
            )
        }
    }
}

@Composable
private fun FollowUpCardLayout(
    title: String,
    shortContent: String,
    pills: @Composable () -> Unit,
    onOpenAttachments: (() -> Unit)?,
    onOpenDetail: () -> Unit,
) {
    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenDetail,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                Text(
                    text = title,
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = shortContent,
                    style = BqtTheme.typography.bodySm,
                    color = BqtTheme.colors.text.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                ) {
                    pills()
                }
                if (onOpenAttachments != null) {
                    AttachmentCtaButton(
                        label = "Xem tài liệu",
                        icon = AppIcons.Document,
                        onClick = onOpenAttachments,
                    )
                }
            }
            Spacer(Modifier.width(BqtTheme.spacing.space2))
            Icon(
                AppIcons.ChevronRight,
                contentDescription = "Xem chi tiết $title",
                tint = BqtTheme.colors.text.tertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskFilterBottomSheet(
    current: TaskFilterCriteria,
    showSourceFilter: Boolean,
    onApply: (TaskFilterCriteria) -> Unit,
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
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (showSourceFilter) "Tiêu chí lọc bảo trì & công việc" else "Tiêu chí lọc công việc",
                    style = BqtTheme.typography.headingSection,
                    color = BqtTheme.colors.text.primary,
                )
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            if (showSourceFilter) {
                Text("Nguồn công việc", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                ) {
                    BqtFilterChip(
                        selected = draft.source == null,
                        onClick = { draft = draft.copy(source = null) },
                        label = "Tất cả",
                    )
                    BqtFilterChip(
                        selected = draft.source == "tasks",
                        onClick = { draft = draft.copy(source = if (draft.source == "tasks") null else "tasks") },
                        label = "Giao việc",
                    )
                    BqtFilterChip(
                        selected = draft.source == "maintenance",
                        onClick = { draft = draft.copy(source = if (draft.source == "maintenance") null else "maintenance") },
                        label = "Lịch bảo trì, sửa chữa",
                    )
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
                listOf(
                    "overdue" to "Quá hạn",
                    "todo" to "Cần làm",
                    "in_progress" to "Đang thực hiện",
                    "waiting" to "Đang chờ",
                    "completed" to "Hoàn thành",
                    "cancelled" to "Đã hủy",
                ).forEach { (st, lbl) ->
                    BqtFilterChip(
                        selected = draft.status == st,
                        onClick = { draft = draft.copy(status = if (draft.status == st) null else st) },
                        label = lbl,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = BqtTheme.spacing.space2, bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Đặt lại",
                    onClick = onReset,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Áp dụng",
                    onClick = { onApply(draft) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Màn hình mới: Thêm hoặc cập nhật công việc (ẩn Trạng thái khi thêm mới, hiển thị Trạng thái khi cập nhật).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    existing: TaskItem? = null,
    onBack: () -> Unit,
) {
    val isEdit = existing != null
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val catalogs = remember(uiState.catalogs) {
        uiState.catalogs.filter { it.catalogKind == "task_category" && it.active }
    }
    val canAssignTasks = viewModel.canAssignTasks()
    val currentUserId = uiState.me?.user?.id.orEmpty()
    val assignees = remember(uiState.assignees, currentUserId, existing?.assignedTo) {
        uiState.assignees
            .filter { it.userId != currentUserId || it.userId == existing?.assignedTo }
            .ifEmpty { uiState.assignees }
    }

    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var desc by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var priority by remember(existing?.id) { mutableStateOf(existing?.priority ?: "medium") }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "todo") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "") }
    var assignedTo by remember(existing?.id) { mutableStateOf(existing?.assignedTo ?: "") }
    var startDate by remember(existing?.id) {
        mutableStateOf(formatDate(existing?.startDate?.ifBlank { LocalDate.now().toString() } ?: LocalDate.now().toString()))
    }
    var dueDate by remember(existing?.id) { mutableStateOf(formatDate(existing?.dueDate.orEmpty())) }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }

    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(if (isEdit) "Cập nhật việc giao" else "Giao việc", onBack)
        if (saving) {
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
                .padding(horizontal = BqtTheme.spacing.space6, vertical = BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }
            if (!isEdit && !canAssignTasks) {
                ErrorBanner("Chỉ Admin, Trưởng ban hoặc Phó ban mới có quyền giao việc.") {}
            }

            BqtTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = "Tiêu đề công việc *",
                placeholder = "Nhập tiêu đề công việc...",
                singleLine = true,
            )
            BqtTextField(
                value = desc,
                onValueChange = { desc = it },
                label = "Mô tả",
                placeholder = "Chi tiết nội dung công việc...",
                singleLine = false,
                minLines = 3,
            )

            Text("Mức độ ưu tiên:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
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
                    listOf("todo", "in_progress", "waiting", "completed", "cancelled").forEach { st ->
                        BqtFilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = taskStatusLabel(st),
                        )
                    }
                }
            }

            TaskCategoryDropdown(
                catalogs = catalogs,
                selectedCategory = category,
                onSelectCategory = { category = it },
            )

            if (assignees.isNotEmpty()) {
                SearchableDropdownField(
                    items = assignees,
                    selectedId = assignedTo,
                    itemId = { it.userId },
                    itemTitle = { it.label },
                    itemSubtitle = { m -> listOf(m.resolvedBoardPosition, m.email).filter { it.isNotBlank() }.joinToString(" · ") },
                    label = "Giao cho thành viên *",
                    placeholder = "Chọn thành viên nhận việc...",
                    noneLabel = "Chọn thành viên",
                    onSelectId = { assignedTo = it; error = null },
                )
            }

            DateInputField(
                value = startDate,
                onValueChange = { startDate = it; error = null },
                label = "Ngày bắt đầu",
                sheetTitle = "Ngày bắt đầu",
                modifier = Modifier.fillMaxWidth(),
            )
            DateInputField(
                value = dueDate,
                onValueChange = { dueDate = it; error = null },
                label = "Hạn hoàn thành",
                sheetTitle = "Hạn hoàn thành",
                modifier = Modifier.fillMaxWidth(),
            )
            BqtTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Ghi chú",
                placeholder = "Ghi chú thêm...",
                singleLine = false,
                minLines = 2,
            )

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
                    text = if (isEdit) "Cập nhật" else "Giao việc",
                    enabled = !saving && title.isNotBlank() && (isEdit || canAssignTasks),
                    loading = saving,
                    onClick = {
                        if (!isEdit && !canAssignTasks) {
                            error = "Chỉ Admin, Trưởng ban hoặc Phó ban mới có quyền giao việc."
                            return@BqtPrimaryButton
                        }
                        if (!isEdit && assignedTo.isBlank() && assignees.isNotEmpty()) {
                            error = "Vui lòng chọn thành viên nhận việc."
                            return@BqtPrimaryButton
                        }
                        val isoStart = parseDateInputToIso(startDate)
                        if (isoStart == null) {
                            error = "Ngày bắt đầu không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                        val isoDue = parseDateInputToIso(dueDate)
                        if (isoDue == null) {
                            error = "Hạn hoàn thành không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val payload = JSONObject()
                                    .put("title", title.trim())
                                    .put("description", desc.trim().ifBlank { JSONObject.NULL })
                                    .put("category", category.trim().ifBlank { JSONObject.NULL })
                                    .put("priority", priority)
                                    .put("status", if (isEdit) status else "todo")
                                    .put("start_date", isoStart.ifBlank { JSONObject.NULL })
                                    .put("due_date", isoDue.ifBlank { JSONObject.NULL })
                                    .put("assigned_to", assignedTo.ifBlank { JSONObject.NULL })
                                    .put("notes", notes.trim().ifBlank { JSONObject.NULL })
                                val editingRecord = existing
                                if (editingRecord == null) {
                                    viewModel.runAuthed { t, a -> a.createTask(t, wsId, payload) }
                                    viewModel.postNotice("Đã giao việc cho thành viên.")
                                } else {
                                    viewModel.runAuthed { t, a ->
                                        a.updateTask(t, wsId, editingRecord.id, editingRecord.updatedAt, payload)
                                    }
                                    viewModel.postNotice("Đã cập nhật công việc.")
                                }
                                onBack()
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu công việc."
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
fun TaskCreateScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) =
    TaskFormScreen(uiState = uiState, viewModel = viewModel, existing = null, onBack = onBack)

@Composable
private fun TaskCategoryDropdown(
    catalogs: List<CatalogItem>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
) {
    val options = remember(catalogs, selectedCategory) {
        val base = catalogs.map { it.name }.filter { it.isNotBlank() }.distinct()
        if (selectedCategory.isNotBlank() && base.none { it.equals(selectedCategory, ignoreCase = true) }) {
            listOf(selectedCategory) + base
        } else {
            base
        }
    }
    SearchableDropdownField(
        items = options,
        selectedId = selectedCategory,
        itemId = { it },
        itemTitle = { it },
        label = "Danh mục",
        placeholder = "Nhập ký tự để lọc danh mục...",
        noneLabel = "Không chọn danh mục",
        emptyResultLabel = "Không tìm thấy danh mục phù hợp",
        clearContentDescription = "Xóa chọn danh mục",
        onSelectId = onSelectCategory,
    )
}

@Composable
fun QuickCaptureScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    initialType: String,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    var captureType by remember { mutableStateOf(initialType) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("medium") }
    var areaLocation by remember { mutableStateOf("") }
    var transactionType by remember { mutableStateOf("expense") }
    var amount by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }

    var funds by remember(wsId) { mutableStateOf<List<FundItem>>(emptyList()) }
    var selectedFundId by remember { mutableStateOf("") }
    var drafts by remember(wsId) { mutableStateOf<List<QuickCaptureDraft>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, captureType, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        try {
            drafts = viewModel.runAuthed { t, a -> a.quickCaptureDrafts(t, wsId) }
            if (captureType == "transaction") {
                val fin = viewModel.runAuthed { t, a -> a.financeSummary(t, wsId, LocalDate.now().year) }
                funds = fin.funds
                if (selectedFundId.isBlank() || funds.none { it.id == selectedFundId }) {
                    selectedFundId = funds.firstOrNull()?.id.orEmpty()
                }
            }
        } catch (e: Exception) {
            error = e.message
        }
    }

    val canSubmit = when (captureType) {
        "transaction" -> !saving && selectedFundId.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0 && purpose.isNotBlank()
        else -> !saving && title.isNotBlank()
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Ghi nhanh & Nháp", onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Text(
                "Ghi nhận nhanh tại hiện trường. Backend phân quyền và lưu đúng module.",
                style = BqtTheme.typography.bodySm,
                color = BqtTheme.colors.text.secondary,
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                listOf(
                    "task" to "Công việc",
                    "issue" to "Sự cố",
                    "transaction" to "Giao dịch",
                    "inspection" to "Kiểm tra",
                    "note" to "Nháp Ghi chú",
                    "photo" to "Nháp Ảnh",
                ).forEach { (k, lbl) ->
                    BqtFilterChip(selected = captureType == k, onClick = { captureType = k; error = null; info = null }, label = lbl)
                }
            }
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    if (captureType == "transaction") {
                        Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            BqtFilterChip(selected = transactionType == "expense", onClick = { transactionType = "expense" }, label = "Chi")
                            BqtFilterChip(selected = transactionType == "income", onClick = { transactionType = "income" }, label = "Thu")
                        }
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        ) {
                            funds.forEach { f ->
                                BqtFilterChip(selected = selectedFundId == f.id, onClick = { selectedFundId = f.id }, label = fundKindLabel(f.kind))
                            }
                        }
                        BqtTextField(
                            value = purpose,
                            onValueChange = { purpose = it },
                            label = if (transactionType == "income") "Nguồn thu *" else "Khoản chi *",
                            placeholder = "Nhập nội dung giao dịch...",
                        )
                        BqtTextField(
                            value = amount,
                            onValueChange = { amount = it.filter(Char::isDigit) },
                            label = "Số tiền (${systemCurrencyUnit()}) *",
                            placeholder = "0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            tabularText = true,
                        )
                    } else {
                        BqtTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = when (captureType) {
                                "task" -> "Tên công việc *"
                                "issue" -> "Tiêu đề sự cố *"
                                "inspection" -> "Tiêu đề kiểm tra *"
                                else -> "Tiêu đề nháp *"
                            },
                            placeholder = "Nhập tiêu đề...",
                        )
                        if (captureType == "task") {
                            DateInputField(
                                value = dueDate,
                                onValueChange = { dueDate = it; error = null },
                                label = "Hạn (${systemDateLabel()}, tùy chọn)",
                                sheetTitle = "Hạn hoàn thành",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (captureType == "inspection") {
                            BqtTextField(
                                value = areaLocation,
                                onValueChange = { areaLocation = it },
                                label = "Khu vực kiểm tra",
                                placeholder = "VD: Tầng hầm B1, sảnh A...",
                            )
                        }
                        if (captureType in listOf("task", "issue")) {
                            Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                                listOf("low", "medium", "high").forEach { p ->
                                    BqtFilterChip(selected = priority == p, onClick = { priority = p }, label = priorityLabel(p))
                                }
                            }
                        }
                        BqtTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = "Mô tả / Ghi chú nhanh",
                            placeholder = "Nhập ghi chú nhanh tại hiện trường...",
                            singleLine = false,
                            minLines = 2,
                        )
                    }
                }
            }

            BqtPrimaryButton(
                text = "Ghi nhanh ngay",
                enabled = canSubmit,
                loading = saving,
                onClick = {
                    val isoDueDate = if (captureType == "task" && dueDate.isNotBlank()) {
                        parseDateInputToIso(dueDate) ?: run {
                            error = "Ngày hạn không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                    } else {
                        ""
                    }
                    val data = when (captureType) {
                        "task" -> JSONObject().put("title", title.trim()).put("priority", priority).apply {
                            if (isoDueDate.isNotBlank()) put("due_date", isoDueDate)
                            if (description.isNotBlank()) put("description", description.trim())
                        }
                        "issue" -> JSONObject().put("title", title.trim()).put("priority", priority).apply {
                            if (description.isNotBlank()) put("description", description.trim())
                        }
                        "inspection" -> JSONObject().put("title", title.trim()).apply {
                            if (areaLocation.isNotBlank()) put("area_location", areaLocation.trim())
                            if (description.isNotBlank()) put("notes", description.trim())
                        }
                        "note", "photo" -> JSONObject().put("title", title.trim()).apply {
                            if (description.isNotBlank()) put("content", description.trim())
                        }
                        else -> JSONObject().put("fund_id", selectedFundId).put("transaction_type", transactionType)
                            .put("amount", amount.toLong()).put("transaction_date", LocalDate.now().toString()).put("source_or_purpose", purpose.trim())
                    }
                    scope.launch {
                        saving = true; error = null; info = null
                        try {
                            viewModel.runAuthed { t, a -> a.quickCapture(t, wsId, captureType, data) }
                            info = "Đã lưu thành công."
                            title = ""; description = ""; dueDate = ""; amount = ""; purpose = ""; areaLocation = ""
                            reloadKey += 1
                        } catch (e: Exception) {
                            error = e.message ?: "Không thể tạo bản ghi."
                        } finally { saving = false }
                    }
                },
            )

            SectionHeader("Bản nháp gần đây (${drafts.size})")
            if (drafts.isEmpty()) {
                EmptyStateCard("Chưa có bản nháp Ghi chú / Ảnh", "Nháp ghi nhanh có thể chuyển thành Công việc hoặc Sự cố bất kỳ lúc nào.")
            } else {
                drafts.forEach { d ->
                    BqtCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    d.title,
                                    style = BqtTheme.typography.titleCard,
                                    color = BqtTheme.colors.text.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(BqtTheme.spacing.space2))
                                BqtStatusPill(
                                    text = if (d.status == "converted") "Đã chuyển" else if (d.kind == "photo") "Nháp Ảnh" else "Nháp Ghi chú",
                                    tone = if (d.status == "converted") BqtTone.Success else BqtTone.Warning,
                                )
                            }
                            if (d.content.isNotBlank()) {
                                Text(d.content, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
                            }
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                            ) {
                                if (d.status == "draft") {
                                    BqtSmallActionButton(
                                        text = "→ Công việc",
                                        enabled = !saving,
                                        tone = BqtTone.Brand,
                                        onClick = {
                                            scope.launch {
                                                saving = true; error = null
                                                try {
                                                    viewModel.runAuthed { t, a -> a.convertDraft(t, wsId, d.id, d.updatedAt, "task", "medium") }
                                                    info = "Đã chuyển nháp thành Công việc."
                                                    reloadKey += 1
                                                } catch (e: Exception) { error = e.message } finally { saving = false }
                                            }
                                        },
                                    )
                                    BqtSmallActionButton(
                                        text = "→ Sự cố",
                                        enabled = !saving,
                                        tone = BqtTone.Warning,
                                        onClick = {
                                            scope.launch {
                                                saving = true; error = null
                                                try {
                                                    viewModel.runAuthed { t, a -> a.convertDraft(t, wsId, d.id, d.updatedAt, "issue", "medium") }
                                                    info = "Đã chuyển nháp thành Sự cố."
                                                    reloadKey += 1
                                                } catch (e: Exception) { error = e.message } finally { saving = false }
                                            }
                                        },
                                    )
                                }
                                BqtSmallActionButton(
                                    text = "Ảnh",
                                    leadingIcon = AppIcons.Document,
                                    tone = BqtTone.Neutral,
                                    onClick = { viewModel.openOverlay(OverlayDestination.Attachments("draft", d.id, d.title)) },
                                )
                                BqtSmallActionButton(
                                    text = "Xóa",
                                    leadingIcon = AppIcons.Delete,
                                    enabled = !saving,
                                    tone = BqtTone.Danger,
                                    onClick = {
                                        scope.launch {
                                            saving = true; error = null
                                            try {
                                                viewModel.runAuthed { t, a -> a.deleteDraft(t, wsId, d.id, d.updatedAt) }
                                                reloadKey += 1
                                            } catch (e: Exception) { error = e.message } finally { saving = false }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
fun TopOverlayBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    BqtTopOverlayBar(title = title, onBack = onBack, actions = actions)
}
