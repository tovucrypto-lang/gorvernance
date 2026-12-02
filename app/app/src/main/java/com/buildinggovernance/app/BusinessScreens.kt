package com.buildinggovernance.app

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

@Composable
internal fun DashboardPanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
) {
    var dashboard by remember(workspaceId) { mutableStateOf(JSONObject()) }
    var loading by remember(workspaceId) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    LaunchedEffect(session.accessToken, workspaceId, reloadKey) {
        loading = true
        try { dashboard = withContext(Dispatchers.IO) { backendClient.dashboard(session.accessToken, workspaceId) } }
        catch (failure: Exception) { error = failure.message ?: "Không thể tải tổng quan." }
        finally { loading = false }
    }
    val building = dashboard.optJSONObject("building") ?: JSONObject()
    val tasks = dashboard.optJSONObject("tasks") ?: JSONObject()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Tổng quan", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Căn hộ", style = MaterialTheme.typography.titleMedium)
                Text("Tổng ${building.optInt("apartments")} · chưa xác định ${building.optInt("unknown")}")
                Text("Chủ sử dụng ${building.optInt("ownerOccupied")} · cho thuê ${building.optInt("rented")}")
                Text("Trống ${building.optInt("vacant")} · chưa bàn giao ${building.optInt("notHandedOver")}")
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Công việc", style = MaterialTheme.typography.titleMedium)
                Text("Đang mở ${tasks.optInt("open")} · quá hạn ${tasks.optInt("overdue")} · hoàn thành ${tasks.optInt("completed")}")
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Sự cố đang mở", style = MaterialTheme.typography.titleMedium)
                Text(dashboard.optInt("openIssues").toString())
            }
        }
        TextButton(onClick = { reloadKey += 1 }) { Text("Làm mới") }
    }
}

@Composable
internal fun BuildingPanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var profile by remember(workspaceId) { mutableStateOf(JSONObject()) }
    var towers by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var floors by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var apartments by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var selectedTowerId by remember(workspaceId) { mutableStateOf("") }
    var towerCode by remember { mutableStateOf("") }
    var totalFloors by remember { mutableStateOf("") }
    var floorNumber by remember { mutableStateOf("") }
    var apartmentNumber by remember { mutableStateOf("") }
    var apartmentStatus by remember { mutableStateOf("unknown") }
    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var loading by remember(workspaceId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.accessToken, workspaceId, reloadKey, selectedTowerId) {
        loading = true
        error = null
        try {
            val data = withContext(Dispatchers.IO) {
                Triple(
                    backendClient.building(session.accessToken, workspaceId),
                    backendClient.towers(session.accessToken, workspaceId),
                    backendClient.apartments(session.accessToken, workspaceId),
                )
            }
            profile = data.first
            towers = data.second.toObjects()
            apartments = data.third.toObjects()
            if (selectedTowerId.isBlank() || towers.none { it.optString("id") == selectedTowerId }) {
                selectedTowerId = towers.firstOrNull()?.optString("id").orEmpty()
            }
            floors = if (selectedTowerId.isNotBlank()) {
                withContext(Dispatchers.IO) { backendClient.floors(session.accessToken, workspaceId, selectedTowerId) }.toObjects()
            } else emptyList()
        } catch (failure: Exception) {
            error = failure.message ?: "Không thể tải dữ liệu tòa nhà."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Tòa nhà", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(10.dp))
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(profile.optString("name", "Workspace"), style = MaterialTheme.typography.titleLarge)
                Text(profile.optString("address").ifBlank { "Chưa cập nhật địa chỉ" })
                Text("${towers.size} tháp · ${apartments.size} căn hộ")
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Tháp", style = MaterialTheme.typography.titleLarge)
        towers.forEach { tower ->
            val id = tower.optString("id")
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Tháp ${tower.optString("code")}", style = MaterialTheme.typography.titleMedium)
                    Text("${tower.optInt("total_floors")} tầng · ${apartments.count { it.optString("tower_id") == id }} căn hộ")
                    if (tower.optDouble("residential_area_sqm", -1.0) >= 0) Text("Diện tích ở: ${tower.optDouble("residential_area_sqm")} m²")
                    TextButton(onClick = { selectedTowerId = id }) { Text(if (selectedTowerId == id) "Đang chọn" else "Chọn tháp") }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Thêm tháp", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(towerCode, { towerCode = it.uppercase(); error = null }, label = { Text("Mã tháp") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(totalFloors, { totalFloors = it.filter(Char::isDigit); error = null }, label = { Text("Số tầng") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }
        Button(
            enabled = !saving && towerCode.isNotBlank() && totalFloors.toIntOrNull() != null,
            onClick = {
                scope.launch {
                    saving = true
                    error = null
                    try {
                        val created = withContext(Dispatchers.IO) { backendClient.createTower(session.accessToken, workspaceId, towerCode, totalFloors.toInt()) }
                        selectedTowerId = created.optString("id")
                        towerCode = ""
                        totalFloors = ""
                        reloadKey += 1
                    } catch (failure: Exception) { error = failure.message ?: "Không thể tạo tháp." }
                    finally { saving = false }
                }
            },
        ) { Text(if (saving) "Đang lưu…" else "Tạo tháp và tầng") }

        Spacer(Modifier.height(18.dp))
        Text("Thêm căn hộ", style = MaterialTheme.typography.titleLarge)
        if (towers.isEmpty()) Text("Tạo tháp trước để nhập căn hộ.") else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                towers.forEach { tower ->
                    FilterChip(
                        selected = selectedTowerId == tower.optString("id"),
                        onClick = { selectedTowerId = tower.optString("id"); floorNumber = "" },
                        label = { Text("Tháp ${tower.optString("code")}") },
                    )
                }
            }
            val floor = floorNumber.toIntOrNull()?.let { number -> floors.firstOrNull { it.optInt("floor_number") == number } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(floorNumber, { floorNumber = it.filter(Char::isDigit); error = null }, label = { Text("Tầng") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                OutlinedTextField(apartmentNumber, { apartmentNumber = it.filter(Char::isDigit); error = null }, label = { Text("Số căn 1–99") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            Column {
                listOf("unknown", "not_handed_over", "owner_occupied", "rented", "vacant").forEach { value ->
                    FilterChip(selected = apartmentStatus == value, onClick = { apartmentStatus = value }, label = { Text(statusLabel(value)) })
                }
            }
            if (apartmentStatus == "owner_occupied" || apartmentStatus == "rented") {
                OutlinedTextField(contactName, { contactName = it; error = null }, label = { Text("Tên người liên hệ") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(contactPhone, { contactPhone = it; error = null }, label = { Text("Số điện thoại") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            }
            Button(
                enabled = !saving && floor != null && apartmentNumber.toIntOrNull()?.let { it in 1..99 } == true &&
                    (apartmentStatus !in setOf("owner_occupied", "rented") || (contactName.isNotBlank() && contactPhone.isNotBlank())),
                onClick = {
                    scope.launch {
                        saving = true
                        error = null
                        try {
                            withContext(Dispatchers.IO) {
                                backendClient.createApartment(session.accessToken, workspaceId, selectedTowerId, floor!!.optString("id"), apartmentNumber.toInt(), apartmentStatus, contactName, contactPhone)
                            }
                            apartmentNumber = ""
                            contactName = ""
                            contactPhone = ""
                            apartmentStatus = "unknown"
                            reloadKey += 1
                        } catch (failure: Exception) { error = failure.message ?: "Không thể tạo căn hộ." }
                        finally { saving = false }
                    }
                },
            ) { Text("Tạo mã căn hộ tự động") }
        }
        apartments.forEach { apartment ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(apartment.optString("apartment_code"), style = MaterialTheme.typography.titleMedium)
                    Text(statusLabel(apartment.optString("status")))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun TasksPanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onAttachments: (entityType: String, entityId: String, label: String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tasks by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var title by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("medium") }
    var loading by remember(workspaceId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.accessToken, workspaceId, reloadKey) {
        loading = true
        try { tasks = withContext(Dispatchers.IO) { backendClient.tasks(session.accessToken, workspaceId) }.toObjects() }
        catch (failure: Exception) { error = failure.message ?: "Không thể tải công việc." }
        finally { loading = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Công việc", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(title, { title = it; error = null }, label = { Text("Tên công việc") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(dueDate, { dueDate = it; error = null }, label = { Text("Hạn (YYYY-MM-DD, tùy chọn)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("low", "medium", "high").forEach { value ->
                FilterChip(selected = priority == value, onClick = { priority = value }, label = { Text(priorityLabel(value)) })
            }
        }
        Button(enabled = !saving && title.isNotBlank(), onClick = {
            scope.launch {
                saving = true
                error = null
                try {
                    withContext(Dispatchers.IO) { backendClient.createTask(session.accessToken, workspaceId, title, dueDate, priority) }
                    title = ""
                    dueDate = ""
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể tạo công việc." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang lưu…" else "Tạo công việc") }
        Spacer(Modifier.height(14.dp))
        tasks.forEach { task ->
            val id = task.optString("id")
            val updatedAt = task.optString("updated_at")
            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(task.optString("title"), style = MaterialTheme.typography.titleMedium)
                    Text("${priorityLabel(task.optString("priority"))} · ${taskStatusLabel(task.optString("status"))} · ${task.optString("due_date").takeUnless { it == "null" }.orEmpty().ifBlank { "Chưa đặt hạn" }}")
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("todo", "in_progress", "waiting", "completed", "cancelled").forEach { nextStatus ->
                            TextButton(enabled = !saving && task.optString("status") != nextStatus, onClick = {
                                scope.launch {
                                    saving = true
                                    error = null
                                    try {
                                        withContext(Dispatchers.IO) { backendClient.updateTaskStatus(session.accessToken, workspaceId, id, updatedAt, nextStatus) }
                                        reloadKey += 1
                                    } catch (failure: Exception) { error = failure.message ?: "Công việc đã được cập nhật ở nơi khác." }
                                    finally { saving = false }
                                }
                            }) { Text(taskStatusLabel(nextStatus)) }
                        }
                    }
                    TextButton(onClick = { onAttachments("task", id, task.optString("title")) }) { Text("Tệp đính kèm") }
                }
            }
        }
    }
}

@Composable
internal fun FinancePanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val year = LocalDate.now().year
    var summary by remember(workspaceId, year) { mutableStateOf(JSONObject()) }
    var transactions by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var selectedFundId by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var loading by remember(workspaceId, year) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.accessToken, workspaceId, year, reloadKey) {
        loading = true
        try {
            val data = withContext(Dispatchers.IO) {
                Pair(
                    backendClient.financeSummary(session.accessToken, workspaceId, year),
                    backendClient.transactions(session.accessToken, workspaceId),
                )
            }
            summary = data.first
            transactions = data.second.toObjects()
            val funds = summary.optJSONArray("funds").toObjects()
            if (selectedFundId.isBlank() || funds.none { it.optString("id") == selectedFundId }) selectedFundId = funds.firstOrNull()?.optString("id").orEmpty()
        } catch (failure: Exception) { error = failure.message ?: "Không thể tải số liệu tài chính." }
        finally { loading = false }
    }
    val funds = summary.optJSONArray("funds").toObjects()
    val maintenance = summary.optJSONObject("maintenance") ?: JSONObject()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Tài chính · $year", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Quỹ bảo trì", style = MaterialTheme.typography.titleMedium)
                Text("Hạn mức: ${vnd(maintenance.optLong("annualLimit"))}")
                Text("Đã chi: ${vnd(maintenance.optLong("actualSpent"))}")
                Text("Dự kiến: ${vnd(maintenance.optLong("planned"))}")
                Text("Còn lại: ${vnd(maintenance.optLong("annualLimit") - maintenance.optLong("actualSpent"))}")
            }
        }
        funds.forEach { fund ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(fundLabel(fund.optString("kind")), style = MaterialTheme.typography.titleMedium)
                    Text("Số dư: ${vnd(fund.optLong("currentBalance"))}")
                    Text("Thu ${vnd(fund.optLong("totalIncome"))} · Chi ${vnd(fund.optLong("totalExpense"))}")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Ghi nhận khoản chi", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            funds.forEach { fund ->
                FilterChip(selected = selectedFundId == fund.optString("id"), onClick = { selectedFundId = fund.optString("id") }, label = { Text(fundLabel(fund.optString("kind"))) })
            }
        }
        OutlinedTextField(amount, { amount = it.filter(Char::isDigit); error = null }, label = { Text("Số tiền (VND)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(purpose, { purpose = it; error = null }, label = { Text("Khoản chi / mục đích") }, modifier = Modifier.fillMaxWidth())
        Button(enabled = !saving && selectedFundId.isNotBlank() && amount.toLongOrNull()?.let { it > 0 } == true && purpose.isNotBlank(), onClick = {
            scope.launch {
                saving = true
                error = null
                try {
                    withContext(Dispatchers.IO) {
                        backendClient.createFundTransaction(session.accessToken, workspaceId, selectedFundId, amount.toLong(), LocalDate.now().toString(), purpose)
                    }
                    amount = ""
                    purpose = ""
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể ghi nhận khoản chi." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang lưu…" else "Ghi nhận chi") }
        Spacer(Modifier.height(20.dp))
        Text("Lịch sử giao dịch", style = MaterialTheme.typography.titleLarge)
        if (transactions.isEmpty() && !loading) Text("Chưa có giao dịch thu/chi.")
        transactions.forEach { transaction ->
            val isIncome = transaction.optString("transaction_type") == "income"
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(transaction.optString("source_or_purpose"), style = MaterialTheme.typography.titleMedium)
                    Text("${transaction.optString("transaction_date")} · ${if (isIncome) "Thu" else "Chi"} · ${vnd(transaction.optLong("amount"))}")
                    Text(funds.firstOrNull { it.optString("id") == transaction.optString("fund_id") }?.let { fundLabel(it.optString("kind")) } ?: "Quỹ")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun OperationsPanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onAttachments: (entityType: String, entityId: String, label: String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var systems by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var issues by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var assets by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var maintenanceRecords by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var systemName by remember { mutableStateOf("") }
    var systemCategory by remember { mutableStateOf("") }
    var assetName by remember { mutableStateOf("") }
    var assetCode by remember { mutableStateOf("") }
    var assetLocation by remember { mutableStateOf("") }
    var selectedSystemId by remember { mutableStateOf("") }
    var issueTitle by remember { mutableStateOf("") }
    var issueDescription by remember { mutableStateOf("") }
    var maintenanceTitle by remember { mutableStateOf("") }
    var maintenanceDate by remember { mutableStateOf("") }
    var maintenanceVendor by remember { mutableStateOf("") }
    var maintenanceCost by remember { mutableStateOf("") }
    var maintenanceStatus by remember { mutableStateOf("planned") }
    var selectedAssetId by remember { mutableStateOf("") }
    var loading by remember(workspaceId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.accessToken, workspaceId, reloadKey) {
        loading = true
        try {
            val data = withContext(Dispatchers.IO) {
                listOf("systems", "assets", "issues", "maintenance").map { resource ->
                    backendClient.operationsList(session.accessToken, workspaceId, resource).toObjects()
                }
            }
            systems = data[0]
            assets = data[1]
            issues = data[2]
            maintenanceRecords = data[3]
            if (selectedSystemId.isNotBlank() && systems.none { it.optString("id") == selectedSystemId }) selectedSystemId = ""
            if (selectedAssetId.isNotBlank() && assets.none { it.optString("id") == selectedAssetId }) selectedAssetId = ""
        } catch (failure: Exception) { error = failure.message ?: "Không thể tải dữ liệu vận hành." }
        finally { loading = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Vận hành", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("Hệ thống kỹ thuật", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(systemName, { systemName = it; error = null }, label = { Text("Tên hệ thống") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(systemCategory, { systemCategory = it; error = null }, label = { Text("Danh mục") }, modifier = Modifier.fillMaxWidth())
        Button(enabled = !saving && systemName.isNotBlank() && systemCategory.isNotBlank(), onClick = {
            scope.launch {
                saving = true
                error = null
                try {
                    withContext(Dispatchers.IO) { backendClient.createSystem(session.accessToken, workspaceId, systemName, systemCategory, "") }
                    systemName = ""
                    systemCategory = ""
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể lưu hệ thống." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang lưu…" else "Thêm hệ thống") }
        systems.forEach { system ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(system.optString("name"), style = MaterialTheme.typography.titleMedium)
                    Text("${system.optString("category")} · ${system.optString("status")}")
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Tài sản", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(assetName, { assetName = it; error = null }, label = { Text("Tên tài sản") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(assetCode, { assetCode = it; error = null }, label = { Text("Mã tài sản (tùy chọn)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(assetLocation, { assetLocation = it; error = null }, label = { Text("Vị trí (tùy chọn)") }, modifier = Modifier.fillMaxWidth())
        if (systems.isNotEmpty()) {
            Text("Hệ thống liên kết (tùy chọn)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedSystemId.isBlank(), onClick = { selectedSystemId = "" }, label = { Text("Không liên kết") })
                systems.forEach { system ->
                    FilterChip(selected = selectedSystemId == system.optString("id"), onClick = { selectedSystemId = system.optString("id") }, label = { Text(system.optString("name")) })
                }
            }
        }
        Button(enabled = !saving && assetName.isNotBlank(), onClick = {
            scope.launch {
                saving = true
                error = null
                try {
                    withContext(Dispatchers.IO) {
                        backendClient.createAsset(session.accessToken, workspaceId, assetName, assetCode, assetLocation, selectedSystemId)
                    }
                    assetName = ""
                    assetCode = ""
                    assetLocation = ""
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể lưu tài sản." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang lưu…" else "Thêm tài sản") }
        assets.forEach { asset ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(asset.optString("name"), style = MaterialTheme.typography.titleMedium)
                    Text(listOf(asset.optString("asset_code"), asset.optString("location"), asset.optString("status"))
                        .filter { it.isNotBlank() && it != "null" }.joinToString(" · "))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Ghi nhận sự cố", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(issueTitle, { issueTitle = it; error = null }, label = { Text("Tiêu đề sự cố") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(issueDescription, { issueDescription = it; error = null }, label = { Text("Mô tả") }, modifier = Modifier.fillMaxWidth())
        Button(enabled = !saving && issueTitle.isNotBlank(), onClick = {
            scope.launch {
                saving = true
                error = null
                try {
                    withContext(Dispatchers.IO) { backendClient.createIssue(session.accessToken, workspaceId, issueTitle, issueDescription, "medium") }
                    issueTitle = ""
                    issueDescription = ""
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể ghi nhận sự cố." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang lưu…" else "Ghi nhận sự cố") }
        issues.forEach { issue ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(issue.optString("title"), style = MaterialTheme.typography.titleMedium)
                    Text("${issue.optString("status")} · ${priorityLabel(issue.optString("priority"))}")
                    Text(issue.optString("description").takeUnless { it == "null" }.orEmpty())
                    TextButton(onClick = { onAttachments("issue", issue.optString("id"), issue.optString("title")) }) { Text("Tệp đính kèm") }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Bảo trì", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(maintenanceTitle, { maintenanceTitle = it; error = null }, label = { Text("Nội dung bảo trì") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(maintenanceDate, { maintenanceDate = it; error = null }, label = { Text("Ngày dự kiến (YYYY-MM-DD, tùy chọn)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(maintenanceVendor, { maintenanceVendor = it; error = null }, label = { Text("Đơn vị thực hiện (tùy chọn)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(maintenanceCost, { maintenanceCost = it.filter(Char::isDigit); error = null }, label = { Text("Chi phí VND (tùy chọn)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("planned" to "Dự kiến", "in_progress" to "Đang làm", "completed" to "Hoàn tất", "cancelled" to "Đã hủy").forEach { (value, label) ->
                FilterChip(selected = maintenanceStatus == value, onClick = { maintenanceStatus = value }, label = { Text(label) })
            }
        }
        if (assets.isNotEmpty()) {
            Text("Tài sản liên kết (tùy chọn)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedAssetId.isBlank(), onClick = { selectedAssetId = "" }, label = { Text("Không liên kết") })
                assets.forEach { asset ->
                    FilterChip(selected = selectedAssetId == asset.optString("id"), onClick = { selectedAssetId = asset.optString("id") }, label = { Text(asset.optString("name")) })
                }
            }
        }
        Button(enabled = !saving && maintenanceTitle.isNotBlank() && (maintenanceCost.isBlank() || maintenanceCost.toLongOrNull() != null), onClick = {
            scope.launch {
                saving = true
                error = null
                try {
                    withContext(Dispatchers.IO) {
                        backendClient.createMaintenanceRecord(
                            session.accessToken, workspaceId, maintenanceTitle, maintenanceDate, maintenanceVendor,
                            maintenanceCost.toLongOrNull(), maintenanceStatus, selectedAssetId,
                        )
                    }
                    maintenanceTitle = ""
                    maintenanceDate = ""
                    maintenanceVendor = ""
                    maintenanceCost = ""
                    maintenanceStatus = "planned"
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể lưu lịch bảo trì." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang lưu…" else "Tạo lịch bảo trì") }
        maintenanceRecords.forEach { record ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(record.optString("title"), style = MaterialTheme.typography.titleMedium)
                    Text(listOf(record.optString("scheduled_at"), record.optString("status"), record.optString("vendor"))
                        .filter { it.isNotBlank() && it != "null" }.joinToString(" · "))
                    if (record.optLong("cost") > 0) Text("Chi phí: ${vnd(record.optLong("cost"))}")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun BackupPanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var backups by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var loading by remember(workspaceId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var confirmRestoreId by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.accessToken, workspaceId, reloadKey) {
        loading = true
        try { backups = withContext(Dispatchers.IO) { backendClient.backups(session.accessToken, workspaceId) }.toObjects() }
        catch (failure: Exception) { error = failure.message ?: "Không thể tải lịch sử sao lưu." }
        finally { loading = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Quản trị") }
        Text("Sao lưu workspace", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Bản sao lưu được tạo từ dữ liệu Supabase và tệp R2 ở backend. Khôi phục sẽ lưu bản hiện tại trước khi thay dữ liệu.")
        Spacer(Modifier.height(12.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Button(enabled = !saving, onClick = {
            scope.launch {
                saving = true
                error = null
                info = null
                try {
                    val backup = withContext(Dispatchers.IO) { backendClient.createBackup(session.accessToken, workspaceId) }
                    info = "Đã tạo bản sao lưu ${backup.optString("id").take(8)}…"
                    reloadKey += 1
                } catch (failure: Exception) { error = failure.message ?: "Không thể tạo bản sao lưu." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Đang sao lưu…" else "Tạo bản sao lưu ngay") }
        if (loading) CircularProgressIndicator()
        backups.forEach { backup ->
            val id = backup.optString("id")
            val status = backup.optString("status")
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${backup.optString("created_at").replace('T', ' ').take(16)} · ${backupStatusLabel(status)}", style = MaterialTheme.typography.titleMedium)
                    if (status == "completed") {
                        Text("${formatBytes(backup.optLong("size_bytes"))} · SHA-256 ${backup.optString("checksum_sha256").take(12)}…")
                        if (confirmRestoreId == id) {
                            Text("Khôi phục sẽ thay dữ liệu nghiệp vụ đang có. Backend sẽ tạo bản sao lưu dự phòng trước khi áp dụng.", color = MaterialTheme.colorScheme.error)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = !saving, onClick = {
                                    scope.launch {
                                        saving = true
                                        error = null
                                        info = null
                                        try {
                                            val result = withContext(Dispatchers.IO) { backendClient.restoreBackup(session.accessToken, workspaceId, id) }
                                            info = "Đã khôi phục. Bản dự phòng: ${result.optString("preRestoreBackupId").take(8)}…"
                                            confirmRestoreId = null
                                            reloadKey += 1
                                        } catch (failure: Exception) { error = failure.message ?: "Không thể khôi phục bản sao lưu." }
                                        finally { saving = false }
                                    }
                                }) { Text("Xác nhận khôi phục") }
                                TextButton(onClick = { confirmRestoreId = null }) { Text("Hủy") }
                            }
                        } else {
                            TextButton(enabled = !saving, onClick = { confirmRestoreId = id }) { Text("Khôi phục bản này") }
                        }
                    } else if (backup.optString("error_code").isNotBlank() && backup.optString("error_code") != "null") {
                        Text("Mã lỗi: ${backup.optString("error_code")}", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun backupStatusLabel(status: String): String = when (status) { "completed" -> "Hoàn tất"; "running" -> "Đang chạy"; else -> "Thất bại" }
private fun formatBytes(bytes: Long): String = if (bytes < 1024 * 1024) "${bytes / 1024} KB" else "${bytes / (1024 * 1024)} MB"

private fun JSONArray?.toObjects(): List<JSONObject> {
    val array = this ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) array.optJSONObject(index)?.let(::add)
    }
}

private fun statusLabel(status: String): String = when (status) {
    "owner_occupied" -> "Chủ sở hữu sử dụng"
    "rented" -> "Cho thuê"
    "vacant" -> "Để trống"
    "not_handed_over" -> "Chưa bàn giao"
    else -> "Chưa xác định"
}

private fun priorityLabel(priority: String): String = when (priority) { "low" -> "Thấp"; "high" -> "Cao"; else -> "Vừa" }
private fun taskStatusLabel(status: String): String = when (status) {
    "in_progress" -> "Đang làm"; "waiting" -> "Đang chờ"; "completed" -> "Hoàn thành"; "cancelled" -> "Đã hủy"; else -> "Cần làm"
}
private fun fundLabel(kind: String): String = when (kind) { "operation" -> "Quỹ hoạt động"; "board" -> "Quỹ BQT"; else -> "Quỹ bảo trì" }
private fun vnd(value: Long): String = NumberFormat.getIntegerInstance(Locale("vi", "VN")).format(value) + " ₫"
