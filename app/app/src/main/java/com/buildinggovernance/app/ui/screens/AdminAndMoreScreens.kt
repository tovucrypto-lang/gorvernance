package com.buildinggovernance.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.data.LocalTestBackend
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MoreScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val ws = uiState.activeWorkspace
    val isAdmin = ws?.isAdmin == true
    var info by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Tiện ích & Quản trị", style = MaterialTheme.typography.headlineSmall)
        InfoBanner(info) { info = null }

        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(ws?.name ?: "Workspace", style = MaterialTheme.typography.titleMedium)
                Text("Tài khoản: ${uiState.me?.user?.email.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                Text("Vai trò hiện tại: ${roleLabel(ws?.role.orEmpty())} · Múi giờ ${ws?.timezone ?: "Asia/Ho_Chi_Minh"}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            }
        }

        SectionHeader("Nghiệp vụ mở rộng")
        MoreActionCard("Công việc (Tasks)", "Xem tất cả công việc, bộ lọc quá hạn, giao việc và tệp đính kèm") {
            viewModel.openOverlay(OverlayDestination.Tasks)
        }
        MoreActionCard("Ghi nhanh & Nháp", "Tạo nhanh công việc, sự cố, thu chi, kiểm tra và quản lý bản nháp") {
            viewModel.openOverlay(OverlayDestination.QuickCapture("task"))
        }
        if (viewModel.can("attachments", "view")) {
            MoreActionCard("Tài liệu & Tệp dùng chung", "Kho tệp đính kèm riêng tư của workspace trên R2") {
                viewModel.openOverlay(OverlayDestination.Attachments())
            }
        }

        if (isAdmin) {
            SectionHeader("Quản trị Workspace (Owner / Admin)")
            MoreActionCard("Thành viên, Lời mời & Phân quyền", "Quản lý danh sách thành viên, tạo mã mời và ma trận quyền Editor/Viewer") {
                viewModel.openOverlay(OverlayDestination.AdminMembers)
            }
            MoreActionCard("Danh mục & Mẫu kiểm tra", "Cấu hình danh mục công việc, hệ thống, tài chính và template checklist") {
                viewModel.openOverlay(OverlayDestination.AdminCatalogs)
            }
            MoreActionCard("Nhật ký hoạt động (Audit Log)", "Theo dõi lịch sử thay đổi thành viên, phân quyền và dữ liệu nghiệp vụ") {
                viewModel.openOverlay(OverlayDestination.AdminAudit)
            }
            MoreActionCard("Sao lưu & Khôi phục", "Tạo snapshot Supabase + R2, tải JSON và khôi phục an toàn") {
                viewModel.openOverlay(OverlayDestination.AdminBackup)
            }
        }

        if (uiState.isInAppSandbox) {
            SectionHeader("Công cụ Test Cục bộ")
            OutlinedButton(
                onClick = {
                    LocalTestBackend.resetDemoData()
                    viewModel.signOut()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Reset dữ liệu test cục bộ & Đăng xuất")
            }
        }

        Spacer(Modifier.height(6.dp))
        Button(
            onClick = { viewModel.signOut() },
            colors = ButtonDefaults.buttonColors(containerColor = BrandError),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Đăng xuất") }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun MoreActionCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = BrandPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        }
    }
}

@Composable
fun AdminMembersScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val actorRole = uiState.activeWorkspace?.role.orEmpty()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var members by remember(wsId) { mutableStateOf<List<WorkspaceMember>>(emptyList()) }
    var invitations by remember(wsId) { mutableStateOf<List<WorkspaceInvite>>(emptyList()) }
    var permissions by remember(wsId) { mutableStateOf<List<PermissionRule>>(emptyList()) }
    var selectedRole by remember { mutableStateOf("editor") }
    var inviteRole by remember { mutableStateOf("editor") }
    var issuedToken by remember { mutableStateOf<String?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            members = viewModel.runAuthed { t, a -> a.members(t, wsId) }
            permissions = viewModel.runAuthed { t, a -> a.permissions(t, wsId) }
            invitations = viewModel.runAuthed { t, a -> a.invitations(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải cấu hình quản trị."
        } finally { loading = false }
    }

    val moduleNames = mapOf(
        "building" to "Tòa nhà & Căn hộ",
        "finance" to "Tài chính",
        "tasks" to "Công việc",
        "operations" to "Vận hành",
        "inspection" to "Kiểm tra / Nghiệm thu",
        "dashboard" to "Tổng quan",
        "attachments" to "Tệp đính kèm",
        "backups" to "Sao lưu",
    )
    val actionNames = mapOf("view" to "Xem", "create" to "Tạo", "update" to "Sửa", "delete" to "Xóa", "export" to "Xuất")

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Thành viên & Quyền", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            SectionHeader("Thành viên (${members.size})")
            members.forEach { member ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(member.label, style = MaterialTheme.typography.titleMedium)
                                if (member.email.isNotBlank()) Text(member.email, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            }
                            StatusPill(
                                "${roleLabel(member.role)} · ${if (member.status == "active") "Hoạt động" else "Tạm khóa"}",
                                if (member.status == "active") BrandPrimaryContainer else BrandErrorContainer,
                                if (member.status == "active") BrandPrimary else BrandError,
                            )
                        }
                        if (member.role != "owner") {
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("editor", "viewer").forEach { nextRole ->
                                    TextButton(
                                        enabled = !saving && member.role != nextRole && (member.role != "admin" || actorRole == "owner"),
                                        onClick = {
                                            scope.launch {
                                                saving = true; error = null
                                                try {
                                                    viewModel.runAuthed { t, a -> a.updateMember(t, wsId, member.userId, role = nextRole) }
                                                    info = "Đã đổi vai trò thành ${roleLabel(nextRole)}."
                                                    reloadKey += 1
                                                } catch (e: Exception) { error = e.message } finally { saving = false }
                                            }
                                        },
                                    ) { Text("Đặt ${roleLabel(nextRole)}") }
                                }
                                if (actorRole == "owner") {
                                    TextButton(
                                        enabled = !saving && member.role != "admin",
                                        onClick = {
                                            scope.launch {
                                                saving = true; error = null
                                                try {
                                                    viewModel.runAuthed { t, a -> a.updateMember(t, wsId, member.userId, role = "admin") }
                                                    info = "Đã gán Admin."
                                                    reloadKey += 1
                                                } catch (e: Exception) { error = e.message } finally { saving = false }
                                            }
                                        },
                                    ) { Text("Đặt Admin") }
                                }
                                TextButton(
                                    enabled = !saving && (member.role != "admin" || actorRole == "owner"),
                                    onClick = {
                                        val nextSt = if (member.status == "active") "suspended" else "active"
                                        scope.launch {
                                            saving = true; error = null
                                            try {
                                                viewModel.runAuthed { t, a -> a.updateMember(t, wsId, member.userId, status = nextSt) }
                                                info = if (nextSt == "suspended") "Đã tạm khóa thành viên." else "Đã mở lại quyền thành viên."
                                                reloadKey += 1
                                            } catch (e: Exception) { error = e.message } finally { saving = false }
                                        }
                                    },
                                ) { Text(if (member.status == "active") "Tạm khóa" else "Mở lại", color = BrandError) }
                            }
                        }
                    }
                }
            }

            SectionHeader("Mời thành viên mới")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = inviteRole == "editor", onClick = { inviteRole = "editor" }, label = { Text("Editor") })
                FilterChip(selected = inviteRole == "viewer", onClick = { inviteRole = "viewer" }, label = { Text("Viewer") })
                if (actorRole == "owner") FilterChip(selected = inviteRole == "admin", onClick = { inviteRole = "admin" }, label = { Text("Admin") })
            }
            Button(enabled = !saving, onClick = {
                scope.launch {
                    saving = true; error = null
                    try {
                        issuedToken = viewModel.runAuthed { t, a -> a.createInvitation(t, wsId, inviteRole) }
                        info = "Đã tạo mã mời 7 ngày."
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
            }) { Text("Tạo mã mời 7 ngày") }

            issuedToken?.let { token ->
                OutlinedTextField(value = token, onValueChange = {}, readOnly = true, label = { Text("Mã mời dùng 1 lần") }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Mã mời", token))
                    info = "Đã sao chép mã mời vào bộ nhớ tạm."
                }) { Text("Sao chép mã mời") }
            }

            invitations.filter { it.status == "pending" }.forEach { inv ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${roleLabel(inv.role)} · Hết hạn ${inv.expiresAt.take(10)}", style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !saving, onClick = {
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.revokeInvitation(t, wsId, inv.id) }
                                info = "Đã thu hồi lời mời."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    }) { Text("Thu hồi", color = BrandError) }
                }
            }

            SectionHeader("Ma trận quyền theo module")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedRole == "editor", onClick = { selectedRole = "editor" }, label = { Text("Editor") })
                FilterChip(selected = selectedRole == "viewer", onClick = { selectedRole = "viewer" }, label = { Text("Viewer") })
            }
            permissions.filter { it.role == selectedRole }.groupBy { it.module }.forEach { (module, rules) ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(moduleNames[module] ?: module, style = MaterialTheme.typography.titleMedium)
                        rules.sortedBy { it.action }.forEach { rule ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(actionNames[rule.action] ?: rule.action)
                                Switch(
                                    checked = rule.allowed,
                                    enabled = !saving,
                                    onCheckedChange = { allowed ->
                                        val updated = permissions.map { cur ->
                                            if (cur.role == rule.role && cur.module == rule.module && cur.action == rule.action) cur.copy(allowed = allowed) else cur
                                        }
                                        scope.launch {
                                            saving = true; error = null
                                            try {
                                                viewModel.runAuthed { t, a -> a.savePermissions(t, wsId, updated) }
                                                permissions = updated
                                                viewModel.loadProfile()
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
fun AdminCatalogsScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    var kindFilter by remember { mutableStateOf("task_category") }
    var catalogs by remember(wsId) { mutableStateOf(uiState.catalogs) }
    var showAdd by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val kinds = listOf(
        "task_category" to "Danh mục công việc",
        "system_category" to "Hệ thống kỹ thuật",
        "finance_expense_category" to "Danh mục Chi",
        "finance_income_category" to "Danh mục Thu",
        "maintenance_category" to "Danh mục Bảo trì",
        "inspection_template" to "Mẫu kiểm tra",
    )

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        runCatching { viewModel.runAuthed { t, a -> a.catalogs(t, wsId) } }
            .onSuccess { catalogs = it }
            .onFailure { error = it.message }
    }

    val filtered = catalogs.filter { it.catalogKind == kindFilter }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Danh mục & Mẫu kiểm tra", onBack) {
            Button(onClick = { showAdd = true }) { Text("+ Thêm") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                kinds.forEach { (k, lbl) -> FilterChip(selected = kindFilter == k, onClick = { kindFilter = k }, label = { Text(lbl) }) }
            }
            filtered.forEach { cat ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.name, style = MaterialTheme.typography.titleMedium)
                            TextButton(enabled = !saving, onClick = {
                                scope.launch {
                                    saving = true; error = null
                                    try {
                                        viewModel.runAuthed { t, a -> a.deleteCatalog(t, wsId, cat.id, cat.updatedAt) }
                                        info = "Đã xóa danh mục."
                                        reloadKey += 1
                                        viewModel.refreshCatalogs()
                                    } catch (e: Exception) { error = e.message } finally { saving = false }
                                }
                            }) { Text("Xóa", color = BrandError) }
                        }
                        if (cat.items.isNotEmpty()) {
                            Text("${cat.items.size} mục checklist: ${cat.items.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var checklistText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Thêm ${kinds.firstOrNull { it.first == kindFilter }?.second ?: "danh mục"}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Tên *") }, modifier = Modifier.fillMaxWidth())
                    if (kindFilter == "inspection_template") {
                        OutlinedTextField(checklistText, { checklistText = it }, label = { Text("Danh sách mục kiểm tra (mỗi dòng 1 mục)") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    val items = checklistText.lines().map { it.trim() }.filter { it.isNotBlank() }
                    scope.launch {
                        saving = true; error = null
                        try {
                            viewModel.runAuthed { t, a -> a.createCatalog(t, wsId, kindFilter, name, items) }
                            info = "Đã thêm danh mục mới."
                            reloadKey += 1
                            viewModel.refreshCatalogs()
                        } catch (e: Exception) { error = e.message } finally { saving = false }
                    }
                    showAdd = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Hủy") } },
        )
    }
}

@Composable
fun AdminAuditScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    var events by remember(wsId) { mutableStateOf<List<AuditEvent>>(emptyList()) }
    var targetFilter by remember { mutableStateOf<String?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId, targetFilter) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            events = viewModel.runAuthed { t, a -> a.audit(t, wsId, targetFilter) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải nhật ký."
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Nhật ký hệ thống (Audit)", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ErrorBanner(error) { error = null }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(null to "Tất cả", "workspace_members" to "Thành viên", "role_permissions" to "Quyền", "fund_transactions" to "Giao dịch", "backup_job" to "Sao lưu").forEach { (k, lbl) ->
                    FilterChip(selected = targetFilter == k, onClick = { targetFilter = k }, label = { Text(lbl) })
                }
            }
            events.forEach { ev ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(ev.eventType, style = MaterialTheme.typography.titleMedium)
                        Text("${ev.actorEmail.ifBlank { ev.actorId.take(8) }} · ${ev.createdAt.replace('T', ' ').take(19)}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        if (ev.targetId.isNotBlank()) Text("${ev.targetType}: ${ev.targetId}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminBackupScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var backups by remember(wsId) { mutableStateOf<List<BackupJob>>(emptyList()) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var confirmRestoreId by remember { mutableStateOf<String?>(null) }
    var pendingDownloadId by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val downloadPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = pendingDownloadId
        pendingDownloadId = null
        if (uri != null && id != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.downloadBackup(t, wsId, id) }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã tải bản sao lưu JSON về thiết bị."
                } catch (e: Exception) { error = e.message }
            }
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            backups = viewModel.runAuthed { t, a -> a.backups(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải lịch sử sao lưu."
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Sao lưu & Khôi phục", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Bản sao lưu được backend tạo từ Supabase Postgres và các tệp đính kèm R2 (lưu giữ 30 ngày). Khôi phục luôn tạo bản dự phòng trước khi ghi đè.",
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
            )
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            Button(enabled = !saving, onClick = {
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        val b = viewModel.runAuthed { t, a -> a.createBackup(t, wsId) }
                        info = "Đã tạo bản sao lưu ${b.id.take(8)}…"
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
            }) { Text(if (saving) "Đang sao lưu…" else "Tạo bản sao lưu ngay") }

            if (backups.isEmpty() && !loading) {
                EmptyStateCard("Chưa có bản sao lưu", "Bấm nút ở trên để tạo snapshot dữ liệu workspace đầu tiên.")
            } else {
                backups.forEach { b ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(b.createdAt.replace('T', ' ').take(16), style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    when (b.status) { "completed" -> "Hoàn tất"; "running" -> "Đang chạy"; else -> "Thất bại" },
                                    when (b.status) { "completed" -> BrandSuccessContainer; "running" -> BrandWarningContainer; else -> BrandErrorContainer },
                                    when (b.status) { "completed" -> BrandSuccess; "running" -> BrandWarning; else -> BrandError },
                                )
                            }
                            if (b.status == "completed") {
                                Text("v${b.schemaVersion} · ${formatBytes(b.sizeBytes)} · SHA-256 ${b.checksumSha256.take(12)}…", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(enabled = !saving, onClick = {
                                        pendingDownloadId = b.id
                                        downloadPicker.launch("workspace-backup-${b.createdAt.take(10)}.json")
                                    }) { Text("Tải JSON") }
                                    TextButton(enabled = !saving, onClick = { confirmRestoreId = b.id }) { Text("Khôi phục bản này", color = BrandError) }
                                }
                            } else if (b.errorCode.isNotBlank()) {
                                Text("Mã lỗi: ${b.errorCode}", color = BrandError, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRestoreId?.let { id ->
        ConfirmDialog(
            title = "Xác nhận khôi phục workspace?",
            message = "Dữ liệu nghiệp vụ hiện tại sẽ được thay bằng bản sao lưu này. Backend tự động tạo một bản sao lưu dự phòng trước khi áp dụng.",
            confirmText = "Khôi phục",
            onConfirm = {
                confirmRestoreId = null
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        val res = viewModel.runAuthed { t, a -> a.restoreBackup(t, wsId, id) }
                        info = "Đã khôi phục thành công. Bản dự phòng: ${res.optString("preRestoreBackupId").take(8)}…"
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
            },
            onDismiss = { confirmRestoreId = null },
        )
    }
}
