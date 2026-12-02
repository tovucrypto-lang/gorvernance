package com.buildinggovernance.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

@Composable
fun TasksScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("tasks", "create")
    val canUpdate = viewModel.can("tasks", "update")
    val canDelete = viewModel.can("tasks", "delete")
    val canExport = viewModel.can("tasks", "export")

    var tasks by remember(wsId) { mutableStateOf<List<TaskItem>>(emptyList()) }
    var filterKey by remember { mutableStateOf("all") }
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskItem?>(null) }
    var deleteTarget by remember { mutableStateOf<TaskItem?>(null) }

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

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            tasks = viewModel.runAuthed { t, a -> a.tasks(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải công việc."
        } finally { loading = false }
    }

    val filtered = remember(tasks, filterKey) {
        when (filterKey) {
            "all" -> tasks
            "overdue" -> tasks.filter { it.isOverdue }
            else -> tasks.filter { it.status == filterKey }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Công việc (${filtered.size})", onBack) {
            if (canExport) TextButton(onClick = { exportPicker.launch("cong-viec.csv") }) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Mới") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "all" to "Tất cả",
                    "overdue" to "Quá hạn",
                    "todo" to "Cần làm",
                    "in_progress" to "Đang thực hiện",
                    "waiting" to "Đang chờ",
                    "completed" to "Hoàn thành",
                    "cancelled" to "Đã hủy",
                ).forEach { (key, label) ->
                    FilterChip(selected = filterKey == key, onClick = { filterKey = key }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(10.dp))

            if (filtered.isEmpty() && !loading) {
                EmptyStateCard("Chưa có công việc ở mục này", "Tạo công việc mới hoặc chọn bộ lọc khác.")
            } else {
                filtered.forEach { task ->
                    val assigneeLabel = uiState.assignees.firstOrNull { it.userId == task.assignedTo }?.label
                    Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                when {
                                    task.isOverdue -> StatusPill("Quá hạn", BrandErrorContainer, BrandError)
                                    task.isDueToday -> StatusPill("Hôm nay", BrandWarningContainer, BrandWarning)
                                    else -> PriorityPill(task.priority)
                                }
                            }
                            val meta = buildList {
                                add(taskStatusLabel(task.status))
                                if (task.category.isNotBlank()) add(task.category)
                                if (task.dueDate.isNotBlank()) add("Hạn ${task.dueDate}")
                                if (!assigneeLabel.isNullOrBlank()) add("Giao: $assigneeLabel")
                            }.joinToString(" · ")
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            if (task.description.isNotBlank()) Text(task.description, style = MaterialTheme.typography.bodySmall)

                            if (canUpdate) {
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("todo", "in_progress", "waiting", "completed", "cancelled").forEach { nextSt ->
                                        if (task.status != nextSt) {
                                            TextButton(enabled = !saving, onClick = {
                                                scope.launch {
                                                    saving = true; error = null
                                                    try {
                                                        viewModel.runAuthed { t, a ->
                                                            a.updateTask(t, wsId, task.id, task.updatedAt, JSONObject().put("status", nextSt))
                                                        }
                                                        reloadKey += 1
                                                    } catch (e: Exception) {
                                                        error = e.message ?: "Xung đột cập nhật."
                                                    } finally { saving = false }
                                                }
                                            }) { Text("→ ${taskStatusLabel(nextSt)}") }
                                        }
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canUpdate) TextButton(enabled = !saving, onClick = { editing = task }) { Text("Sửa chi tiết") }
                                TextButton(onClick = { viewModel.openOverlay(OverlayDestination.Attachments("task", task.id, task.title)) }) { Text("Tệp") }
                                if (canDelete) TextButton(enabled = !saving, onClick = { deleteTarget = task }) { Text("Xóa", color = BrandError) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        TaskFormDialog(
            existing = editing,
            catalogs = uiState.catalogs.filter { it.catalogKind == "task_category" && it.active },
            assignees = uiState.assignees,
            onDismiss = { showCreate = false; editing = null },
            onSubmit = { payload ->
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        if (editing == null) {
                            viewModel.runAuthed { t, a -> a.createTask(t, wsId, payload) }
                            info = "Đã tạo công việc mới."
                        } else {
                            viewModel.runAuthed { t, a -> a.updateTask(t, wsId, editing!!.id, editing!!.updatedAt, payload) }
                            info = "Đã cập nhật công việc."
                        }
                        showCreate = false; editing = null; reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể lưu công việc."
                    } finally { saving = false }
                }
            },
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
}

@Composable
private fun TaskFormDialog(
    existing: TaskItem?,
    catalogs: List<CatalogItem>,
    assignees: List<WorkspaceMember>,
    onDismiss: () -> Unit,
    onSubmit: (JSONObject) -> Unit,
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "") }
    var priority by remember { mutableStateOf(existing?.priority ?: "medium") }
    var status by remember { mutableStateOf(existing?.status ?: "todo") }
    var startDate by remember { mutableStateOf(existing?.startDate ?: LocalDate.now().toString()) }
    var dueDate by remember { mutableStateOf(existing?.dueDate ?: "") }
    var assignedTo by remember { mutableStateOf(existing?.assignedTo ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tạo công việc" else "Sửa công việc") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Tiêu đề công việc *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(desc, { desc = it }, label = { Text("Mô tả") }, modifier = Modifier.fillMaxWidth())
                Text("Mức độ ưu tiên:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("low", "medium", "high").forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(priorityLabel(p)) })
                    }
                }
                Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("todo", "in_progress", "waiting", "completed", "cancelled").forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(taskStatusLabel(st)) })
                    }
                }
                if (catalogs.isNotEmpty()) {
                    Text("Danh mục:", style = MaterialTheme.typography.labelMedium)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        catalogs.forEach { c -> FilterChip(selected = category == c.name, onClick = { category = c.name }, label = { Text(c.name) }) }
                    }
                }
                OutlinedTextField(category, { category = it }, label = { Text("Danh mục (hoặc tự nhập)") }, modifier = Modifier.fillMaxWidth())
                if (assignees.isNotEmpty()) {
                    Text("Giao cho:", style = MaterialTheme.typography.labelMedium)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = assignedTo.isBlank(), onClick = { assignedTo = "" }, label = { Text("Chưa gán") })
                        assignees.forEach { m -> FilterChip(selected = assignedTo == m.userId, onClick = { assignedTo = m.userId }, label = { Text(m.label) }) }
                    }
                }
                OutlinedTextField(startDate, { startDate = it }, label = { Text("Ngày bắt đầu (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dueDate, { dueDate = it }, label = { Text("Hạn hoàn thành (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank(), onClick = {
                val p = JSONObject()
                    .put("title", title.trim())
                    .put("description", desc.trim().ifBlank { JSONObject.NULL })
                    .put("category", category.trim().ifBlank { JSONObject.NULL })
                    .put("priority", priority)
                    .put("status", status)
                    .put("start_date", startDate.trim().ifBlank { JSONObject.NULL })
                    .put("due_date", dueDate.trim().ifBlank { JSONObject.NULL })
                    .put("assigned_to", assignedTo.ifBlank { JSONObject.NULL })
                    .put("notes", notes.trim().ifBlank { JSONObject.NULL })
                onSubmit(p)
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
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
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ghi nhận nhanh tại hiện trường. Backend phân quyền và lưu đúng module.", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "task" to "Công việc",
                    "issue" to "Sự cố",
                    "transaction" to "Giao dịch",
                    "inspection" to "Kiểm tra",
                    "note" to "Nháp Ghi chú",
                    "photo" to "Nháp Ảnh",
                ).forEach { (k, lbl) ->
                    FilterChip(selected = captureType == k, onClick = { captureType = k; error = null; info = null }, label = { Text(lbl) })
                }
            }
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            if (captureType == "transaction") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = transactionType == "expense", onClick = { transactionType = "expense" }, label = { Text("Chi") })
                    FilterChip(selected = transactionType == "income", onClick = { transactionType = "income" }, label = { Text("Thu") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    funds.forEach { f -> FilterChip(selected = selectedFundId == f.id, onClick = { selectedFundId = f.id }, label = { Text(fundKindLabel(f.kind)) }) }
                }
                OutlinedTextField(purpose, { purpose = it }, label = { Text(if (transactionType == "income") "Nguồn thu *" else "Khoản chi *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Số tiền (VND) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            } else {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(
                            when (captureType) {
                                "task" -> "Tên công việc *"
                                "issue" -> "Tiêu đề sự cố *"
                                "inspection" -> "Tiêu đề kiểm tra *"
                                else -> "Tiêu đề nháp *"
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (captureType == "task") {
                    OutlinedTextField(dueDate, { dueDate = it }, label = { Text("Hạn (YYYY-MM-DD, tùy chọn)") }, modifier = Modifier.fillMaxWidth())
                }
                if (captureType == "inspection") {
                    OutlinedTextField(areaLocation, { areaLocation = it }, label = { Text("Khu vực kiểm tra") }, modifier = Modifier.fillMaxWidth())
                }
                if (captureType in listOf("task", "issue")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("low", "medium", "high").forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(priorityLabel(p)) })
                        }
                    }
                }
                OutlinedTextField(description, { description = it }, label = { Text("Mô tả / Ghi chú nhanh") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }

            Button(enabled = canSubmit, modifier = Modifier.fillMaxWidth(), onClick = {
                val data = when (captureType) {
                    "task" -> JSONObject().put("title", title.trim()).put("priority", priority).apply {
                        if (dueDate.isNotBlank()) put("due_date", dueDate.trim())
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
            }) { Text(if (saving) "Đang lưu…" else "Ghi nhanh ngay") }

            SectionHeader("Bản nháp gần đây (${drafts.size})")
            if (drafts.isEmpty()) {
                EmptyStateCard("Chưa có bản nháp Ghi chú / Ảnh", "Nháp ghi nhanh có thể chuyển thành Công việc hoặc Sự cố bất kỳ lúc nào.")
            } else {
                drafts.forEach { d ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(d.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusPill(
                                    if (d.status == "converted") "Đã chuyển" else if (d.kind == "photo") "Nháp Ảnh" else "Nháp Ghi chú",
                                    if (d.status == "converted") BrandSuccessContainer else BrandWarningContainer,
                                    if (d.status == "converted") BrandSuccess else BrandWarning,
                                )
                            }
                            if (d.content.isNotBlank()) Text(d.content, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (d.status == "draft") {
                                    TextButton(enabled = !saving, onClick = {
                                        scope.launch {
                                            saving = true; error = null
                                            try {
                                                viewModel.runAuthed { t, a -> a.convertDraft(t, wsId, d.id, d.updatedAt, "task", "medium") }
                                                info = "Đã chuyển nháp thành Công việc."
                                                reloadKey += 1
                                            } catch (e: Exception) { error = e.message } finally { saving = false }
                                        }
                                    }) { Text("→ Công việc") }
                                    TextButton(enabled = !saving, onClick = {
                                        scope.launch {
                                            saving = true; error = null
                                            try {
                                                viewModel.runAuthed { t, a -> a.convertDraft(t, wsId, d.id, d.updatedAt, "issue", "medium") }
                                                info = "Đã chuyển nháp thành Sự cố."
                                                reloadKey += 1
                                            } catch (e: Exception) { error = e.message } finally { saving = false }
                                        }
                                    }) { Text("→ Sự cố") }
                                }
                                TextButton(onClick = { viewModel.openOverlay(OverlayDestination.Attachments("draft", d.id, d.title)) }) { Text("Ảnh") }
                                TextButton(enabled = !saving, onClick = {
                                    scope.launch {
                                        saving = true; error = null
                                        try {
                                            viewModel.runAuthed { t, a -> a.deleteDraft(t, wsId, d.id, d.updatedAt) }
                                            reloadKey += 1
                                        } catch (e: Exception) { error = e.message } finally { saving = false }
                                    }
                                }) { Text("Xóa", color = BrandError) }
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
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(AppIcons.Back, contentDescription = "Quay lại") }
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            actions()
        }
    }
}
