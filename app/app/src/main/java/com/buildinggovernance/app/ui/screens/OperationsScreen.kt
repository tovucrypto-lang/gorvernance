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

private enum class OpsSubTab(val label: String) {
    Issues("Sự cố"),
    Inspections("Kiểm tra"),
    Systems("Hệ thống"),
    Assets("Tài sản"),
    Maintenance("Bảo trì"),
}

@Composable
fun OperationsScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val canOpsCreate = viewModel.can("operations", "create")
    val canOpsUpdate = viewModel.can("operations", "update")
    val canOpsDelete = viewModel.can("operations", "delete")
    val canOpsExport = viewModel.can("operations", "export")
    val canInspCreate = viewModel.can("inspection", "create")
    val canInspUpdate = viewModel.can("inspection", "update")
    val canInspExport = viewModel.can("inspection", "export")

    var subTab by remember { mutableStateOf(OpsSubTab.Issues) }
    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }
    var issues by remember(wsId) { mutableStateOf<List<IssueItem>>(emptyList()) }
    var maintenanceList by remember(wsId) { mutableStateOf<List<MaintenanceRecord>>(emptyList()) }
    var inspections by remember(wsId) { mutableStateOf<List<InspectionRecord>>(emptyList()) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val res = pendingExport
        pendingExport = null
        if (uri != null && res != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, res) }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất tệp CSV."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            systems = if (viewModel.can("operations", "view")) viewModel.runAuthed { t, a -> a.systems(t, wsId) } else emptyList()
            assets = if (viewModel.can("operations", "view")) viewModel.runAuthed { t, a -> a.assets(t, wsId) } else emptyList()
            issues = if (viewModel.can("operations", "view")) viewModel.runAuthed { t, a -> a.issues(t, wsId) } else emptyList()
            maintenanceList = if (viewModel.can("operations", "view")) viewModel.runAuthed { t, a -> a.maintenanceRecords(t, wsId) } else emptyList()
            inspections = if (viewModel.can("inspection", "view")) viewModel.runAuthed { t, a -> a.inspections(t, wsId) } else emptyList()
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải dữ liệu vận hành."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = subTab.ordinal, edgePadding = 12.dp) {
            OpsSubTab.entries.forEach { tab ->
                Tab(selected = subTab == tab, onClick = { subTab = tab }, text = { Text(tab.label) })
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            when (subTab) {
                OpsSubTab.Issues -> IssuesSection(
                    issues = issues,
                    systems = systems,
                    assets = assets,
                    canCreate = canOpsCreate,
                    canUpdate = canOpsUpdate,
                    canDelete = canOpsDelete,
                    canExport = canOpsExport,
                    saving = saving,
                    onExport = { pendingExport = "issues"; exportPicker.launch("su-co.csv") },
                    onAttachments = { issue -> viewModel.openOverlay(OverlayDestination.Attachments("issue", issue.id, issue.title)) },
                    onSave = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    viewModel.runAuthed { t, a -> a.createIssue(t, wsId, payload) }
                                    info = "Đã ghi nhận sự cố."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateIssue(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật sự cố."
                                }
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onDelete = { issue ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteIssue(t, wsId, issue.id, issue.updatedAt) }
                                info = "Đã xóa mềm sự cố."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )

                OpsSubTab.Inspections -> InspectionsSection(
                    inspections = inspections,
                    templates = uiState.catalogs.filter { it.catalogKind == "inspection_template" && it.active },
                    canCreate = canInspCreate,
                    canUpdate = canInspUpdate,
                    canCreateIssue = canOpsCreate && canInspUpdate,
                    canExport = canInspExport,
                    saving = saving,
                    onExport = { pendingExport = "inspections"; exportPicker.launch("kiem-tra.csv") },
                    onAttachments = { insp -> viewModel.openOverlay(OverlayDestination.Attachments("inspection", insp.id, insp.title)) },
                    onCreateInspection = { title, location, tplId, items ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                viewModel.runAuthed { t, a -> a.createInspection(t, wsId, title, location, tplId, items) }
                                info = "Đã tạo đợt kiểm tra."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onUpdateItem = { insp, item, result, notes ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.updateInspectionItem(t, wsId, insp.id, item.id, item.updatedAt, result, notes) }
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onAddItem = { insp, title ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.addInspectionItem(t, wsId, insp.id, title) }
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onCreateIssueFromItem = { insp, item ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                val issue = viewModel.runAuthed { t, a ->
                                    a.createIssueFromInspectionItem(t, wsId, insp.id, item.id, null, "high")
                                }
                                info = "Đã tạo sự cố \"${issue.title}\" từ mục kiểm tra."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )

                OpsSubTab.Systems -> SystemsSection(
                    systems = systems,
                    catalogs = uiState.catalogs.filter { it.catalogKind == "system_category" && it.active },
                    canCreate = canOpsCreate,
                    canUpdate = canOpsUpdate,
                    canDelete = canOpsDelete,
                    canExport = canOpsExport,
                    saving = saving,
                    onExport = { pendingExport = "systems"; exportPicker.launch("he-thong.csv") },
                    onSave = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) viewModel.runAuthed { t, a -> a.createSystem(t, wsId, payload) }
                                else viewModel.runAuthed { t, a -> a.updateSystem(t, wsId, existing.id, existing.updatedAt, payload) }
                                info = "Đã lưu hệ thống kỹ thuật."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onDelete = { sys ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteSystem(t, wsId, sys.id, sys.updatedAt) }
                                info = "Đã xóa mềm hệ thống."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )

                OpsSubTab.Assets -> AssetsSection(
                    assets = assets,
                    systems = systems,
                    canCreate = canOpsCreate,
                    canUpdate = canOpsUpdate,
                    canDelete = canOpsDelete,
                    canExport = canOpsExport,
                    saving = saving,
                    onExport = { pendingExport = "assets"; exportPicker.launch("tai-san.csv") },
                    onAttachments = { asset -> viewModel.openOverlay(OverlayDestination.Attachments("asset", asset.id, asset.name)) },
                    onSave = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) viewModel.runAuthed { t, a -> a.createAsset(t, wsId, payload) }
                                else viewModel.runAuthed { t, a -> a.updateAsset(t, wsId, existing.id, existing.updatedAt, payload) }
                                info = "Đã lưu tài sản."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onDelete = { asset ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteAsset(t, wsId, asset.id, asset.updatedAt) }
                                info = "Đã xóa mềm tài sản."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )

                OpsSubTab.Maintenance -> MaintenanceOpsSection(
                    records = maintenanceList,
                    assets = assets,
                    systems = systems,
                    canCreate = canOpsCreate,
                    canUpdate = canOpsUpdate,
                    canDelete = canOpsDelete,
                    canExport = canOpsExport,
                    saving = saving,
                    onExport = { pendingExport = "maintenance"; exportPicker.launch("bao-tri.csv") },
                    onAttachments = { rec -> viewModel.openOverlay(OverlayDestination.Attachments("maintenance", rec.id, rec.title)) },
                    onSave = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) viewModel.runAuthed { t, a -> a.createMaintenanceRecord(t, wsId, payload) }
                                else viewModel.runAuthed { t, a -> a.updateMaintenanceRecord(t, wsId, existing.id, existing.updatedAt, payload) }
                                info = "Đã lưu lịch bảo trì."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onDelete = { rec ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteMaintenanceRecord(t, wsId, rec.id, rec.updatedAt) }
                                info = "Đã xóa mềm bản ghi bảo trì."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )
            }
            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun IssuesSection(
    issues: List<IssueItem>,
    systems: List<TechnicalSystem>,
    assets: List<AssetItem>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (IssueItem) -> Unit,
    onSave: (IssueItem?, JSONObject) -> Unit,
    onDelete: (IssueItem) -> Unit,
) {
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<IssueItem?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    val filtered = if (statusFilter == null) issues else issues.filter { it.status == statusFilter }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Sự cố (${filtered.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Sự cố") }
        }
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("Tất cả") })
        listOf("open", "in_progress", "waiting", "resolved", "closed").forEach { st ->
            FilterChip(selected = statusFilter == st, onClick = { statusFilter = if (statusFilter == st) null else st }, label = { Text(issueStatusLabel(st)) })
        }
    }
    Spacer(Modifier.height(6.dp))

    if (filtered.isEmpty()) {
        EmptyStateCard("Chưa có sự cố", "Ghi nhận sự cố kỹ thuật hoặc phản ánh cư dân để theo dõi xử lý.")
    } else {
        filtered.forEach { issue ->
            val assetName = assets.firstOrNull { it.id == issue.assetId }?.name
            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(issue.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        PriorityPill(issue.priority)
                    }
                    Text("${issueStatusLabel(issue.status)} · ${issueSourceLabel(issue.source)}" + (if (issue.location.isNotBlank()) " · ${issue.location}" else ""), style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    if (assetName != null) Text("Tài sản: $assetName", style = MaterialTheme.typography.bodySmall, color = BrandPrimary)
                    if (issue.description.isNotBlank()) Text(issue.description, style = MaterialTheme.typography.bodySmall)
                    if (issue.resolutionDetails.isNotBlank()) Text("Khắc phục: ${issue.resolutionDetails}", style = MaterialTheme.typography.bodySmall, color = BrandSuccess)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canUpdate) TextButton(enabled = !saving, onClick = { editing = issue }) { Text("Sửa / Cập nhật") }
                        TextButton(onClick = { onAttachments(issue) }) { Text("Ảnh / Tệp") }
                        if (canDelete) TextButton(enabled = !saving, onClick = { onDelete(issue) }) { Text("Xóa", color = BrandError) }
                    }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        var title by remember { mutableStateOf(editing?.title ?: "") }
        var desc by remember { mutableStateOf(editing?.description ?: "") }
        var location by remember { mutableStateOf(editing?.location ?: "") }
        var source by remember { mutableStateOf(editing?.source ?: "personal_observation") }
        var priority by remember { mutableStateOf(editing?.priority ?: "medium") }
        var status by remember { mutableStateOf(editing?.status ?: "open") }
        var responsible by remember { mutableStateOf(editing?.responsibleParty ?: "") }
        var resolution by remember { mutableStateOf(editing?.resolutionDetails ?: "") }
        var systemId by remember { mutableStateOf(editing?.systemId ?: "") }
        var assetId by remember { mutableStateOf(editing?.assetId ?: "") }

        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Ghi nhận sự cố" else "Cập nhật sự cố") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Tiêu đề sự cố *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("Mô tả chi tiết") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("Vị trí (Tháp / Tầng / Khu vực)") }, modifier = Modifier.fillMaxWidth())
                    Text("Mức độ:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("low", "medium", "high").forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(priorityLabel(p)) })
                        }
                    }
                    Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("open", "in_progress", "waiting", "resolved", "closed").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(issueStatusLabel(st)) })
                        }
                    }
                    Text("Nguồn phát hiện:", style = MaterialTheme.typography.labelMedium)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("personal_observation", "resident_feedback", "bql_report", "technical_incident", "vendor_report").forEach { src ->
                            FilterChip(selected = source == src, onClick = { source = src }, label = { Text(issueSourceLabel(src)) })
                        }
                    }
                    if (assets.isNotEmpty()) {
                        Text("Tài sản liên quan:", style = MaterialTheme.typography.labelMedium)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = assetId.isBlank(), onClick = { assetId = "" }, label = { Text("Không chọn") })
                            assets.take(8).forEach { a ->
                                FilterChip(selected = assetId == a.id, onClick = { assetId = a.id; if (a.systemId.isNotBlank()) systemId = a.systemId }, label = { Text(a.name) })
                            }
                        }
                    }
                    OutlinedTextField(responsible, { responsible = it }, label = { Text("Đơn vị / Người xử lý") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(resolution, { resolution = it }, label = { Text("Kết quả khắc phục (nếu có)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    val p = JSONObject()
                        .put("title", title.trim())
                        .put("description", desc.trim().ifBlank { JSONObject.NULL })
                        .put("location", location.trim().ifBlank { JSONObject.NULL })
                        .put("source", source)
                        .put("priority", priority)
                        .put("status", status)
                        .put("responsible_party", responsible.trim().ifBlank { JSONObject.NULL })
                        .put("resolution_details", resolution.trim().ifBlank { JSONObject.NULL })
                        .put("system_id", systemId.ifBlank { JSONObject.NULL })
                        .put("asset_id", assetId.ifBlank { JSONObject.NULL })
                    onSave(editing, p)
                    showCreate = false; editing = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun InspectionsSection(
    inspections: List<InspectionRecord>,
    templates: List<CatalogItem>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canCreateIssue: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (InspectionRecord) -> Unit,
    onCreateInspection: (title: String, areaLocation: String, templateId: String?, items: List<String>) -> Unit,
    onUpdateItem: (InspectionRecord, InspectionChecklistItem, result: String, notes: String) -> Unit,
    onAddItem: (InspectionRecord, title: String) -> Unit,
    onCreateIssueFromItem: (InspectionRecord, InspectionChecklistItem) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    var addingItemFor by remember { mutableStateOf<InspectionRecord?>(null) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Kiểm tra & Checklist (${inspections.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Đợt kiểm tra") }
        }
    }
    Spacer(Modifier.height(8.dp))

    if (inspections.isEmpty()) {
        EmptyStateCard("Chưa có đợt kiểm tra", "Chọn mẫu kiểm tra từ danh mục để đánh giá Đạt / Không đạt / Theo dõi và tạo sự cố nhanh.")
    } else {
        inspections.forEach { insp ->
            Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(insp.title, style = MaterialTheme.typography.titleMedium)
                            val sub = listOf(insp.inspectedAt, insp.templateName, insp.areaLocation).filter { it.isNotBlank() }.joinToString(" · ")
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        }
                        TextButton(onClick = { onAttachments(insp) }) { Text("Ảnh") }
                    }
                    insp.items.forEach { item ->
                        Surface(color = BrandBackground, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium)
                                if (item.notes.isNotBlank()) Text("Ghi chú: ${item.notes}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("passed", "failed", "follow_up", "na").forEach { res ->
                                        FilterChip(
                                            selected = item.result == res,
                                            enabled = canUpdate && !saving,
                                            onClick = { onUpdateItem(insp, item, res, item.notes) },
                                            label = { Text(inspectionResultLabel(res)) },
                                        )
                                    }
                                    if (canCreateIssue && (item.result == "failed" || item.result == "follow_up") && item.relatedIssueId.isBlank()) {
                                        FilledTonalButton(
                                            enabled = !saving,
                                            onClick = { onCreateIssueFromItem(insp, item) },
                                        ) { Text("Tạo sự cố") }
                                    } else if (item.relatedIssueId.isNotBlank()) {
                                        StatusPill("Đã tạo sự cố", BrandSuccessContainer, BrandSuccess)
                                    }
                                }
                            }
                        }
                    }
                    if (canCreate) {
                        TextButton(onClick = { addingItemFor = insp }) { Text("+ Thêm hạng mục kiểm tra") }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var title by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var selectedTplId by remember { mutableStateOf(templates.firstOrNull()?.id) }
        var customItems by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Tạo đợt kiểm tra mới") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Tiêu đề đợt kiểm tra *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("Khu vực / Tháp") }, modifier = Modifier.fillMaxWidth())
                    if (templates.isNotEmpty()) {
                        Text("Mẫu checklist:", style = MaterialTheme.typography.labelMedium)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = selectedTplId == null, onClick = { selectedTplId = null }, label = { Text("Tự nhập") })
                            templates.forEach { tpl ->
                                FilterChip(selected = selectedTplId == tpl.id, onClick = { selectedTplId = tpl.id; if (title.isBlank()) title = "Kiểm tra ${tpl.name}" }, label = { Text(tpl.name) })
                            }
                        }
                    }
                    if (selectedTplId == null) {
                        OutlinedTextField(customItems, { customItems = it }, label = { Text("Các mục kiểm tra (mỗi dòng 1 mục)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    val items = customItems.lines().map { it.trim() }.filter { it.isNotBlank() }
                    onCreateInspection(title, location, selectedTplId, items)
                    showCreate = false
                }) { Text("Tạo") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Hủy") } },
        )
    }

    addingItemFor?.let { insp ->
        var itemTitle by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingItemFor = null },
            title = { Text("Thêm hạng mục vào \"${insp.title}\"") },
            text = { OutlinedTextField(itemTitle, { itemTitle = it }, label = { Text("Nội dung kiểm tra *") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(enabled = itemTitle.isNotBlank(), onClick = { onAddItem(insp, itemTitle); addingItemFor = null }) { Text("Thêm") }
            },
            dismissButton = { TextButton(onClick = { addingItemFor = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun SystemsSection(
    systems: List<TechnicalSystem>,
    catalogs: List<CatalogItem>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onSave: (TechnicalSystem?, JSONObject) -> Unit,
    onDelete: (TechnicalSystem) -> Unit,
) {
    var editing by remember { mutableStateOf<TechnicalSystem?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Hệ thống kỹ thuật (${systems.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Hệ thống") }
        }
    }
    Spacer(Modifier.height(8.dp))
    systems.forEach { sys ->
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(sys.name, style = MaterialTheme.typography.titleMedium)
                Text("${sys.category} · ${sys.location.ifBlank { "Chưa rõ vị trí" }} · ${sys.status}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canUpdate) TextButton(enabled = !saving, onClick = { editing = sys }) { Text("Sửa") }
                    if (canDelete) TextButton(enabled = !saving, onClick = { onDelete(sys) }) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        var name by remember { mutableStateOf(editing?.name ?: "") }
        var category by remember { mutableStateOf(editing?.category ?: catalogs.firstOrNull()?.name.orEmpty()) }
        var location by remember { mutableStateOf(editing?.location ?: "") }
        var status by remember { mutableStateOf(editing?.status ?: "active") }
        var notes by remember { mutableStateOf(editing?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Thêm hệ thống kỹ thuật" else "Sửa hệ thống") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Tên hệ thống *") }, modifier = Modifier.fillMaxWidth())
                    if (catalogs.isNotEmpty()) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            catalogs.forEach { c -> FilterChip(selected = category == c.name, onClick = { category = c.name }, label = { Text(c.name) }) }
                        }
                    }
                    OutlinedTextField(category, { category = it }, label = { Text("Danh mục hệ thống *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("Vị trí") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("active" to "Hoạt động", "under_maintenance" to "Bảo trì", "inactive" to "Ngưng").forEach { (k, lbl) ->
                            FilterChip(selected = status == k, onClick = { status = k }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank() && category.isNotBlank(), onClick = {
                    onSave(
                        editing,
                        JSONObject().put("name", name.trim()).put("category", category.trim()).put("status", status)
                            .put("location", location.trim().ifBlank { JSONObject.NULL })
                            .put("notes", notes.trim().ifBlank { JSONObject.NULL }),
                    )
                    showCreate = false; editing = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun AssetsSection(
    assets: List<AssetItem>,
    systems: List<TechnicalSystem>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (AssetItem) -> Unit,
    onSave: (AssetItem?, JSONObject) -> Unit,
    onDelete: (AssetItem) -> Unit,
) {
    var editing by remember { mutableStateOf<AssetItem?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Tài sản & Thiết bị (${assets.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Tài sản") }
        }
    }
    Spacer(Modifier.height(8.dp))
    assets.forEach { asset ->
        val sysName = systems.firstOrNull { it.id == asset.systemId }?.name
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(asset.name, style = MaterialTheme.typography.titleMedium)
                val info = listOfNotNull(asset.assetCode.takeIf { it.isNotBlank() }, asset.location.takeIf { it.isNotBlank() }, sysName, asset.status).joinToString(" · ")
                Text(info, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                if (asset.manufacturerModel.isNotBlank() || asset.vendor.isNotBlank()) {
                    Text(listOf(asset.manufacturerModel, asset.vendor).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canUpdate) TextButton(enabled = !saving, onClick = { editing = asset }) { Text("Sửa") }
                    TextButton(onClick = { onAttachments(asset) }) { Text("Tài liệu") }
                    if (canDelete) TextButton(enabled = !saving, onClick = { onDelete(asset) }) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        var name by remember { mutableStateOf(editing?.name ?: "") }
        var code by remember { mutableStateOf(editing?.assetCode ?: "") }
        var location by remember { mutableStateOf(editing?.location ?: "") }
        var model by remember { mutableStateOf(editing?.manufacturerModel ?: "") }
        var serial by remember { mutableStateOf(editing?.serialNumber ?: "") }
        var vendor by remember { mutableStateOf(editing?.vendor ?: "") }
        var warranty by remember { mutableStateOf(editing?.warrantyUntil ?: "") }
        var systemId by remember { mutableStateOf(editing?.systemId ?: "") }
        var status by remember { mutableStateOf(editing?.status ?: "active") }
        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Thêm tài sản" else "Sửa tài sản") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Tên thiết bị / tài sản *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(code, { code = it }, label = { Text("Mã tài sản") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(location, { location = it }, label = { Text("Vị trí lắp đặt") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(model, { model = it }, label = { Text("Hãng / Model") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(serial, { serial = it }, label = { Text("Số Serial") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(vendor, { vendor = it }, label = { Text("Nhà cung cấp / Bảo trì") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(warranty, { warranty = it }, label = { Text("Bảo hành đến (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                    if (systems.isNotEmpty()) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = systemId.isBlank(), onClick = { systemId = "" }, label = { Text("Không gắn hệ thống") })
                            systems.forEach { s -> FilterChip(selected = systemId == s.id, onClick = { systemId = s.id }, label = { Text(s.name) }) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("active" to "Hoạt động", "under_maintenance" to "Bảo trì", "inactive" to "Ngưng").forEach { (k, lbl) ->
                            FilterChip(selected = status == k, onClick = { status = k }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    onSave(
                        editing,
                        JSONObject().put("name", name.trim()).put("status", status)
                            .put("asset_code", code.trim().ifBlank { JSONObject.NULL })
                            .put("location", location.trim().ifBlank { JSONObject.NULL })
                            .put("manufacturer_model", model.trim().ifBlank { JSONObject.NULL })
                            .put("serial_number", serial.trim().ifBlank { JSONObject.NULL })
                            .put("vendor", vendor.trim().ifBlank { JSONObject.NULL })
                            .put("warranty_until", warranty.trim().ifBlank { JSONObject.NULL })
                            .put("system_id", systemId.ifBlank { JSONObject.NULL }),
                    )
                    showCreate = false; editing = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun MaintenanceOpsSection(
    records: List<MaintenanceRecord>,
    assets: List<AssetItem>,
    systems: List<TechnicalSystem>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (MaintenanceRecord) -> Unit,
    onSave: (MaintenanceRecord?, JSONObject) -> Unit,
    onDelete: (MaintenanceRecord) -> Unit,
) {
    var editing by remember { mutableStateOf<MaintenanceRecord?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Lịch & Nhật ký bảo trì (${records.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreate = true }) { Text("+ Bảo trì") }
        }
    }
    Spacer(Modifier.height(8.dp))
    records.forEach { rec ->
        val assetName = assets.firstOrNull { it.id == rec.assetId }?.name
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(rec.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    StatusPill(maintenanceStatusLabel(rec.status), BrandSurfaceVariant, BrandMutedText)
                }
                val sub = listOfNotNull(rec.scheduledAt.takeIf { it.isNotBlank() }, assetName, rec.vendor.takeIf { it.isNotBlank() }, rec.recurrence.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                rec.cost?.let { Text("Chi phí: ${formatVnd(it)}", style = MaterialTheme.typography.bodySmall, color = BrandPrimary) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canUpdate) TextButton(enabled = !saving, onClick = { editing = rec }) { Text("Sửa") }
                    TextButton(onClick = { onAttachments(rec) }) { Text("Biên bản") }
                    if (canDelete) TextButton(enabled = !saving, onClick = { onDelete(rec) }) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        var title by remember { mutableStateOf(editing?.title ?: "") }
        var scheduled by remember { mutableStateOf(editing?.scheduledAt ?: "") }
        var vendor by remember { mutableStateOf(editing?.vendor ?: "") }
        var cost by remember { mutableStateOf(editing?.cost?.toString() ?: "") }
        var recurrence by remember { mutableStateOf(editing?.recurrence ?: "") }
        var status by remember { mutableStateOf(editing?.status ?: "planned") }
        var assetId by remember { mutableStateOf(editing?.assetId ?: "") }
        var notes by remember { mutableStateOf(editing?.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            title = { Text(if (editing == null) "Tạo lịch bảo trì" else "Cập nhật bảo trì") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Nội dung bảo trì *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(scheduled, { scheduled = it }, label = { Text("Ngày dự kiến (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(vendor, { vendor = it }, label = { Text("Đơn vị thực hiện") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(cost, { cost = it.filter(Char::isDigit) }, label = { Text("Chi phí dự kiến / thực tế (VND)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("none" to "1 lần", "monthly" to "Tháng", "quarterly" to "Quý", "yearly" to "Năm").forEach { (k, lbl) ->
                            FilterChip(selected = recurrence == k, onClick = { recurrence = k }, label = { Text(lbl) })
                        }
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("planned", "in_progress", "completed", "cancelled").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(maintenanceStatusLabel(st)) })
                        }
                    }
                    if (assets.isNotEmpty()) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = assetId.isBlank(), onClick = { assetId = "" }, label = { Text("Không gắn tài sản") })
                            assets.take(8).forEach { a -> FilterChip(selected = assetId == a.id, onClick = { assetId = a.id }, label = { Text(a.name) }) }
                        }
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("Ghi chú") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    onSave(
                        editing,
                        JSONObject().put("title", title.trim()).put("status", status)
                            .put("scheduled_at", scheduled.trim().ifBlank { JSONObject.NULL })
                            .put("vendor", vendor.trim().ifBlank { JSONObject.NULL })
                            .put("cost", cost.toLongOrNull() ?: JSONObject.NULL)
                            .put("recurrence", recurrence.ifBlank { JSONObject.NULL })
                            .put("asset_id", assetId.ifBlank { JSONObject.NULL })
                            .put("notes", notes.trim().ifBlank { JSONObject.NULL }),
                    )
                    showCreate = false; editing = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Hủy") } },
        )
    }
}
