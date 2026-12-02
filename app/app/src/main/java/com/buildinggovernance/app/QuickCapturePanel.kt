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
import java.time.LocalDate

@Composable
internal fun QuickCapturePanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var captureType by remember { mutableStateOf("task") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("medium") }
    var transactionType by remember { mutableStateOf("expense") }
    var amount by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var summary by remember(workspaceId) { mutableStateOf(JSONObject()) }
    var selectedFundId by remember { mutableStateOf("") }
    var loadingFunds by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(session.accessToken, workspaceId, captureType) {
        if (captureType == "transaction") {
            loadingFunds = true
            error = null
            try {
                summary = withContext(Dispatchers.IO) {
                    backendClient.financeSummary(session.accessToken, workspaceId, LocalDate.now().year)
                }
                val funds = summary.optJSONArray("funds").toObjects()
                if (selectedFundId.isBlank() || funds.none { it.optString("id") == selectedFundId }) {
                    selectedFundId = funds.firstOrNull()?.optString("id").orEmpty()
                }
            } catch (failure: Exception) {
                error = failure.message ?: "Không thể tải danh sách quỹ."
            } finally {
                loadingFunds = false
            }
        }
    }

    val funds = summary.optJSONArray("funds").toObjects()
    val canSubmit = when (captureType) {
        "transaction" -> !saving && !loadingFunds && selectedFundId.isNotBlank() && amount.toLongOrNull()?.let { it > 0 } == true && purpose.isNotBlank()
        else -> !saving && title.isNotBlank()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text("Ghi nhanh", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Tạo bản ghi nghiệp vụ dùng chung. Backend xác thực quyền và lưu vào đúng module.")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("task" to "Công việc", "issue" to "Sự cố", "transaction" to "Giao dịch").forEach { (value, label) ->
                FilterChip(
                    selected = captureType == value,
                    onClick = { captureType = value; error = null; info = null },
                    label = { Text(label) },
                )
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (captureType == "transaction") {
            Text("Loại giao dịch")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = transactionType == "expense", onClick = { transactionType = "expense" }, label = { Text("Chi") })
                FilterChip(selected = transactionType == "income", onClick = { transactionType = "income" }, label = { Text("Thu") })
            }
            if (loadingFunds) CircularProgressIndicator()
            if (funds.isEmpty() && !loadingFunds && error == null) Text("Workspace chưa có quỹ để ghi nhận giao dịch.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                funds.forEach { fund ->
                    FilterChip(
                        selected = selectedFundId == fund.optString("id"),
                        onClick = { selectedFundId = fund.optString("id") },
                        label = { Text(fundLabel(fund.optString("kind"))) },
                    )
                }
            }
            OutlinedTextField(
                value = purpose,
                onValueChange = { purpose = it; error = null },
                label = { Text(if (transactionType == "income") "Nguồn thu" else "Khoản chi / mục đích") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter(Char::isDigit); error = null },
                label = { Text("Số tiền (VND)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Ngày giao dịch: ${LocalDate.now()}")
        } else {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text(if (captureType == "task") "Tên công việc" else "Tiêu đề sự cố") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (captureType == "task") {
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it; error = null },
                    label = { Text("Hạn (YYYY-MM-DD, tùy chọn)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low", "medium", "high").forEach { value ->
                        FilterChip(selected = priority == value, onClick = { priority = value }, label = { Text(priorityLabel(value)) })
                    }
                }
            } else {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; error = null },
                    label = { Text("Mô tả") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Button(enabled = canSubmit, onClick = {
            val data = when (captureType) {
                "task" -> JSONObject().put("title", title.trim()).put("priority", priority).apply {
                    if (dueDate.isNotBlank()) put("due_date", dueDate.trim())
                }
                "issue" -> JSONObject().put("title", title.trim()).put("description", description.trim()).put("priority", priority)
                else -> JSONObject()
                    .put("fund_id", selectedFundId)
                    .put("transaction_type", transactionType)
                    .put("amount", amount.toLong())
                    .put("transaction_date", LocalDate.now().toString())
                    .put("source_or_purpose", purpose.trim())
            }
            scope.launch {
                saving = true
                error = null
                info = null
                try {
                    val record = withContext(Dispatchers.IO) {
                        backendClient.quickCapture(session.accessToken, workspaceId, captureType, data)
                    }
                    info = "Đã tạo ${when (captureType) { "task" -> "công việc"; "issue" -> "sự cố"; else -> "giao dịch" }}${record.optString("id").takeIf { it.isNotBlank() }?.let { " · ${it.take(8)}…" }.orEmpty()}"
                    title = ""
                    description = ""
                    dueDate = ""
                    amount = ""
                    purpose = ""
                } catch (failure: Exception) {
                    error = failure.message ?: "Không thể tạo bản ghi."
                } finally {
                    saving = false
                }
            }
        }) { Text(if (saving) "Đang lưu…" else "Tạo bản ghi") }
        Spacer(Modifier.height(24.dp))
    }
}

private fun fundLabel(kind: String): String = when (kind) { "operation" -> "Quỹ hoạt động"; "board" -> "Quỹ BQT"; else -> "Quỹ bảo trì" }
private fun priorityLabel(priority: String): String = when (priority) { "low" -> "Thấp"; "high" -> "Cao"; else -> "Vừa" }

private fun JSONArray?.toObjects(): List<JSONObject> {
    val array = this ?: return emptyList()
    return buildList { for (index in 0 until array.length()) array.optJSONObject(index)?.let(::add) }
}
