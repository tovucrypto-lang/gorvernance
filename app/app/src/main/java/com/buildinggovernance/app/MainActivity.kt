package com.buildinggovernance.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private data class PermissionRule(
    val role: String,
    val module: String,
    val action: String,
    val allowed: Boolean,
)

private data class WorkspaceMember(
    val userId: String,
    val role: String,
    val status: String,
)

private data class WorkspaceInvite(
    val id: String,
    val role: String,
    val status: String,
    val expiresAt: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BuildingGovernanceApp() }
    }
}

@Composable
private fun BuildingGovernanceApp() {
    val context = LocalContext.current
    val sessionStore = remember { SessionStore(context.applicationContext) }
    val backendClient = remember { BackendClient() }
    var session by remember { mutableStateOf(sessionStore.read()) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (session == null) {
                LoginScreen(backendClient = backendClient) { authenticated ->
                    sessionStore.save(authenticated)
                    session = authenticated
                }
            } else {
                WorkspaceScreen(
                    session = session!!,
                    backendClient = backendClient,
                    onSessionUpdated = { updated ->
                        sessionStore.save(updated)
                        session = updated
                    },
                    onSignOut = {
                        sessionStore.clear()
                        session = null
                    },
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(backendClient: BackendClient, onAuthenticated: (AuthSession) -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var invitationCode by remember { mutableStateOf("") }
    var creatingAccount by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text("Building Governance", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Đăng nhập để truy cập dữ liệu workspace được chia sẻ.", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it; error = null },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = { Text("Mật khẩu") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        if (creatingAccount) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = invitationCode,
                onValueChange = { invitationCode = it.trim(); error = null },
                label = { Text("Mã mời từ Owner/Admin") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !isSubmitting && email.isNotBlank() && password.isNotBlank() && (!creatingAccount || invitationCode.isNotBlank()),
            onClick = {
                isSubmitting = true
                error = null
                scope.launch {
                    try {
                        if (!creatingAccount) {
                            val authenticated = withContext(Dispatchers.IO) { backendClient.signIn(email, password) }
                            onAuthenticated(authenticated)
                        } else {
                            val created = withContext(Dispatchers.IO) { backendClient.createAccount(email, password) }
                            if (created == null) {
                                error = "Tài khoản đã được tạo. Xác nhận email, đăng nhập rồi nhập mã mời để tham gia workspace."
                            } else {
                                withContext(Dispatchers.IO) { backendClient.acceptInvitation(created.accessToken, invitationCode) }
                                onAuthenticated(created)
                            }
                        }
                    } catch (failure: Exception) {
                        error = failure.message ?: "Không thể hoàn thành yêu cầu."
                    } finally {
                        isSubmitting = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSubmitting) CircularProgressIndicator() else Text(if (creatingAccount) "Tạo tài khoản và tham gia" else "Đăng nhập")
        }
        TextButton(onClick = {
            creatingAccount = !creatingAccount
            error = null
        }) {
            Text(if (creatingAccount) "Đã có tài khoản? Đăng nhập" else "Tạo tài khoản bằng mã mời")
        }
        Text("Mọi dữ liệu nghiệp vụ cần đăng nhập và tải từ backend; app không có chế độ khách hoặc local.", style = MaterialTheme.typography.bodySmall)
        error?.let {
            Spacer(Modifier.height(16.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WorkspaceScreen(
    session: AuthSession,
    backendClient: BackendClient,
    onSessionUpdated: (AuthSession) -> Unit,
    onSignOut: () -> Unit,
) {
    var profile by remember(session.accessToken) { mutableStateOf<JSONObject?>(null) }
    var error by remember(session.accessToken) { mutableStateOf<String?>(null) }
    var loading by remember(session.accessToken) { mutableStateOf(true) }
    var invitationCode by remember(session.accessToken) { mutableStateOf("") }
    var acceptingInvite by remember { mutableStateOf(false) }
    var retryKey by remember { mutableStateOf(0) }
    var showAdmin by remember { mutableStateOf(false) }
    var selectedModule by remember { mutableStateOf<String?>(null) }
    var attachmentContext by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(session.accessToken, retryKey) {
        loading = true
        error = null
        try {
            val activeSession = withContext(Dispatchers.IO) {
                if (session.expiresAt <= System.currentTimeMillis() / 1000 + 60) backendClient.refresh(session) else session
            }
            if (activeSession.accessToken != session.accessToken) onSessionUpdated(activeSession)
            profile = withContext(Dispatchers.IO) { backendClient.me(activeSession.accessToken) }
        } catch (failure: Exception) {
            if (failure is BackendFailure && failure.status == 401) onSignOut()
            else error = failure.message ?: "Không thể tải workspace."
        } finally {
            loading = false
        }
    }

    val workspaces = profile?.optJSONArray("workspaces")
    val workspace = workspaces?.optJSONObject(0)
    val role = workspace?.optString("role").orEmpty()
    val workspaceId = workspace?.optString("id").orEmpty()
    val isAdmin = role == "owner" || role == "admin"

    if (showAdmin && isAdmin && workspaceId.isNotBlank()) {
        AdminPanel(
            session = session,
            workspaceId = workspaceId,
            actorRole = role,
            backendClient = backendClient,
            onBack = { showAdmin = false },
        )
        return
    }
    if (workspaceId.isNotBlank()) {
        when (selectedModule) {
            "quick-capture" -> {
                QuickCapturePanel(session, workspaceId, backendClient) { selectedModule = null }
                return
            }
            "dashboard" -> {
                DashboardPanel(session, workspaceId, backendClient) { selectedModule = null }
                return
            }
            "building" -> {
                BuildingPanel(session, workspaceId, backendClient) { selectedModule = null }
                return
            }
            "tasks" -> {
                TasksPanel(session, workspaceId, backendClient, onAttachments = { type, id, label ->
                    attachmentContext = Triple(type, id, label)
                    selectedModule = "attachments"
                }) { selectedModule = null }
                return
            }
            "finance" -> {
                FinancePanel(session, workspaceId, backendClient) { selectedModule = null }
                return
            }
            "operations" -> {
                OperationsPanel(session, workspaceId, backendClient, onAttachments = { type, id, label ->
                    attachmentContext = Triple(type, id, label)
                    selectedModule = "attachments"
                }) { selectedModule = null }
                return
            }
            "attachments" -> {
                val target = attachmentContext
                AttachmentsPanel(
                    session,
                    workspaceId,
                    backendClient,
                    onBack = { selectedModule = null; attachmentContext = null },
                    relatedEntityType = target?.first,
                    relatedEntityId = target?.second,
                    relatedEntityLabel = target?.third,
                )
                return
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text("Workspace", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        when {
            loading -> CircularProgressIndicator()
            error != null -> {
                Text(error!!, color = MaterialTheme.colorScheme.error)
                Button(onClick = { retryKey += 1 }) { Text("Thử lại") }
            }
            profile != null -> {
                val user = profile!!.optJSONObject("user")
                Text("Đã đăng nhập: ${user?.optString("email", "tài khoản")}")
                Spacer(Modifier.height(16.dp))
                if (workspace == null) {
                    Text("Tài khoản chưa thuộc workspace. Nhập mã mời do Owner/Admin chia sẻ để tham gia.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = invitationCode,
                        onValueChange = { invitationCode = it.trim(); error = null },
                        label = { Text("Mã mời") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = invitationCode.isNotBlank() && !acceptingInvite,
                        onClick = {
                            acceptingInvite = true
                            error = null
                            val currentToken = session.accessToken
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { backendClient.acceptInvitation(currentToken, invitationCode) }
                                    invitationCode = ""
                                    retryKey += 1
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Không thể tham gia workspace."
                                } finally {
                                    acceptingInvite = false
                                }
                            }
                        },
                    ) { Text(if (acceptingInvite) "Đang tham gia…" else "Tham gia workspace") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                } else {
                    Text(workspace.optString("name"), style = MaterialTheme.typography.titleLarge)
                    Text("Vai trò: $role")
                    Spacer(Modifier.height(12.dp))
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Dữ liệu dùng chung", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text("Các nghiệp vụ được tải từ backend; quyền hiện tại của workspace quyết định thao tác bạn có thể dùng.")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Nghiệp vụ", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { selectedModule = "quick-capture" }, modifier = Modifier.fillMaxWidth()) { Text("Ghi nhanh") }
                    Button(onClick = { selectedModule = "dashboard" }, modifier = Modifier.fillMaxWidth()) { Text("Tổng quan") }
                    Button(onClick = { selectedModule = "building" }, modifier = Modifier.fillMaxWidth()) { Text("Tòa nhà và căn hộ") }
                    Button(onClick = { selectedModule = "tasks" }, modifier = Modifier.fillMaxWidth()) { Text("Công việc") }
                    Button(onClick = { selectedModule = "finance" }, modifier = Modifier.fillMaxWidth()) { Text("Tài chính") }
                    Button(onClick = { selectedModule = "operations" }, modifier = Modifier.fillMaxWidth()) { Text("Vận hành và sự cố") }
                    Button(onClick = { attachmentContext = null; selectedModule = "attachments" }, modifier = Modifier.fillMaxWidth()) { Text("Tệp dùng chung") }
                    if (isAdmin) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { showAdmin = true }) { Text("Quản trị thành viên và quyền") }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onSignOut) { Text("Đăng xuất") }
    }
}

@Composable
private fun AdminPanel(
    session: AuthSession,
    workspaceId: String,
    actorRole: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showingBackups by remember(workspaceId) { mutableStateOf(false) }
    var members by remember(workspaceId) { mutableStateOf<List<WorkspaceMember>>(emptyList()) }
    var invitations by remember(workspaceId) { mutableStateOf<List<WorkspaceInvite>>(emptyList()) }
    var permissions by remember(workspaceId) { mutableStateOf<List<PermissionRule>>(emptyList()) }
    var selectedRole by remember { mutableStateOf("editor") }
    var inviteRole by remember { mutableStateOf("editor") }
    var issuedToken by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    if (showingBackups) {
        BackupPanel(session, workspaceId, backendClient) { showingBackups = false }
        return
    }

    LaunchedEffect(session.accessToken, workspaceId, reloadKey) {
        loading = true
        error = null
        try {
            val data = withContext(Dispatchers.IO) {
                Triple(
                    backendClient.members(session.accessToken, workspaceId),
                    backendClient.permissions(session.accessToken, workspaceId),
                    backendClient.invitations(session.accessToken, workspaceId),
                )
            }
            members = parseMembers(data.first)
            permissions = parsePermissions(data.second)
            invitations = parseInvitations(data.third)
        } catch (failure: Exception) {
            error = failure.message ?: "Không thể tải cấu hình workspace."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Thành viên và quyền", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { showingBackups = true }, enabled = !saving) { Text("Sao lưu và khôi phục dữ liệu") }
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Text("Thành viên", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        members.forEach { member ->
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(member.userId.take(8) + "…", style = MaterialTheme.typography.titleMedium)
                    Text("${member.role} · ${member.status}")
                    if (member.role != "owner") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                enabled = !saving && member.role != "editor" && (member.role != "admin" || actorRole == "owner"),
                                onClick = { updateMemberRole(scope, backendClient, session, workspaceId, member, "editor", { saving = it }, { error = it; reloadKey += 1 }) },
                            ) { Text("Editor") }
                            TextButton(
                                enabled = !saving && member.role != "viewer" && (member.role != "admin" || actorRole == "owner"),
                                onClick = { updateMemberRole(scope, backendClient, session, workspaceId, member, "viewer", { saving = it }, { error = it; reloadKey += 1 }) },
                            ) { Text("Viewer") }
                            if (actorRole == "owner") {
                                TextButton(
                                    enabled = !saving && member.role != "admin",
                                    onClick = { updateMemberRole(scope, backendClient, session, workspaceId, member, "admin", { saving = it }, { error = it; reloadKey += 1 }) },
                                ) { Text("Admin") }
                            }
                            TextButton(
                                enabled = !saving,
                                onClick = {
                                    val status = if (member.status == "active") "suspended" else "active"
                                    scope.launch {
                                        saving = true
                                        try {
                                            withContext(Dispatchers.IO) { backendClient.updateMember(session.accessToken, workspaceId, member.userId, status = status) }
                                            reloadKey += 1
                                        } catch (failure: Exception) {
                                            error = failure.message
                                        } finally { saving = false }
                                    }
                                },
                            ) { Text(if (member.status == "active") "Tạm khóa" else "Mở lại") }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Mời thành viên", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = inviteRole == "editor", onClick = { inviteRole = "editor" }, label = { Text("Editor") })
            FilterChip(selected = inviteRole == "viewer", onClick = { inviteRole = "viewer" }, label = { Text("Viewer") })
            if (actorRole == "owner") {
                FilterChip(selected = inviteRole == "admin", onClick = { inviteRole = "admin" }, label = { Text("Admin") })
            }
        }
        Button(
            enabled = !saving,
            onClick = {
                scope.launch {
                    saving = true
                    error = null
                    try {
                        val invite = withContext(Dispatchers.IO) { backendClient.createInvitation(session.accessToken, workspaceId, inviteRole) }
                        issuedToken = invite.optString("token")
                        reloadKey += 1
                    } catch (failure: Exception) { error = failure.message }
                    finally { saving = false }
                }
            },
        ) { Text("Tạo mã mời 7 ngày") }
        issuedToken?.let { token ->
            OutlinedTextField(value = token, onValueChange = {}, readOnly = true, label = { Text("Mã chỉ hiển thị lần này") }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Mã mời workspace", token))
            }) { Text("Sao chép mã mời") }
        }
        invitations.filter { it.status == "pending" }.forEach { invite ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("${invite.role} · hết hạn ${invite.expiresAt.take(10)}")
                TextButton(enabled = !saving, onClick = {
                    scope.launch {
                        saving = true
                        try {
                            withContext(Dispatchers.IO) { backendClient.revokeInvitation(session.accessToken, workspaceId, invite.id) }
                            reloadKey += 1
                        } catch (failure: Exception) { error = failure.message }
                        finally { saving = false }
                    }
                }) { Text("Thu hồi") }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Quyền theo module", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedRole == "editor", onClick = { selectedRole = "editor" }, label = { Text("Editor") })
            FilterChip(selected = selectedRole == "viewer", onClick = { selectedRole = "viewer" }, label = { Text("Viewer") })
        }
        val moduleNames = mapOf(
            "building" to "Tòa nhà",
            "finance" to "Tài chính",
            "tasks" to "Công việc",
            "operations" to "Vận hành",
            "inspection" to "Nghiệm thu",
            "dashboard" to "Tổng quan",
            "attachments" to "Tệp đính kèm",
            "backups" to "Sao lưu",
        )
        val actionNames = mapOf("view" to "Xem", "create" to "Tạo", "update" to "Sửa", "delete" to "Xóa", "export" to "Xuất")
        permissions.filter { it.role == selectedRole }.groupBy { it.module }.forEach { (module, rules) ->
            Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(moduleNames[module] ?: module, style = MaterialTheme.typography.titleMedium)
                    rules.sortedBy { it.action }.forEach { rule ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(actionNames[rule.action] ?: rule.action)
                            Switch(
                                checked = rule.allowed,
                                enabled = !saving,
                                onCheckedChange = { allowed ->
                                    val updated = permissions.map { current ->
                                        if (current.role == rule.role && current.module == rule.module && current.action == rule.action) current.copy(allowed = allowed) else current
                                    }
                                    scope.launch {
                                        saving = true
                                        error = null
                                        try {
                                            withContext(Dispatchers.IO) { backendClient.savePermissions(session.accessToken, workspaceId, permissionsJson(updated)) }
                                            permissions = updated
                                        } catch (failure: Exception) { error = failure.message }
                                        finally { saving = false }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        if (saving) Text("Đang lưu thay đổi…", modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(24.dp))
    }
}

private fun updateMemberRole(
    scope: kotlinx.coroutines.CoroutineScope,
    backendClient: BackendClient,
    session: AuthSession,
    workspaceId: String,
    member: WorkspaceMember,
    role: String,
    setSaving: (Boolean) -> Unit,
    setError: (String?) -> Unit,
) {
    scope.launch {
        setSaving(true)
        try {
            withContext(Dispatchers.IO) { backendClient.updateMember(session.accessToken, workspaceId, member.userId, role = role) }
            setError(null)
        } catch (failure: Exception) {
            setError(failure.message)
        } finally {
            setSaving(false)
        }
    }
}

private fun parseMembers(values: JSONArray): List<WorkspaceMember> = buildList {
    for (index in 0 until values.length()) {
        values.optJSONObject(index)?.let { value ->
            add(WorkspaceMember(value.optString("user_id"), value.optString("role"), value.optString("status")))
        }
    }
}

private fun parsePermissions(values: JSONArray): List<PermissionRule> = buildList {
    for (index in 0 until values.length()) {
        values.optJSONObject(index)?.let { value ->
            add(PermissionRule(value.optString("role"), value.optString("module"), value.optString("action"), value.optBoolean("allowed")))
        }
    }
}

private fun parseInvitations(values: JSONArray): List<WorkspaceInvite> = buildList {
    for (index in 0 until values.length()) {
        values.optJSONObject(index)?.let { value ->
            add(WorkspaceInvite(value.optString("id"), value.optString("role"), value.optString("status"), value.optString("expires_at")))
        }
    }
}

private fun permissionsJson(values: List<PermissionRule>): JSONArray = JSONArray().apply {
    values.forEach { value ->
        put(JSONObject()
            .put("role", value.role)
            .put("module", value.module)
            .put("action", value.action)
            .put("allowed", value.allowed))
    }
}

