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

private enum class FinanceSubTab(val label: String) {
    Ledger("Quỹ Hoạt động & BQT"),
    Maintenance("Quỹ Bảo trì"),
}

@Composable
fun FinanceScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("finance", "create")
    val canUpdate = viewModel.can("finance", "update")
    val canDelete = viewModel.can("finance", "delete")
    val canExport = viewModel.can("finance", "export")

    var subTab by remember { mutableStateOf(FinanceSubTab.Ledger) }
    var year by remember { mutableStateOf(LocalDate.now().year) }
    var summary by remember(wsId) { mutableStateOf<FinanceSummary?>(null) }
    var transactions by remember(wsId) { mutableStateOf<List<FundTransaction>>(emptyList()) }
    var limits by remember(wsId) { mutableStateOf<List<MaintenanceLimit>>(emptyList()) }
    var spendingList by remember(wsId) { mutableStateOf<List<MaintenanceSpending>>(emptyList()) }

    var fundFilter by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("") }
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
                    info = "Đã xuất tệp CSV tài chính."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(wsId, year, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            summary = viewModel.runAuthed { t, a -> a.financeSummary(t, wsId, year) }
            transactions = viewModel.runAuthed { t, a -> a.transactions(t, wsId) }
            limits = viewModel.runAuthed { t, a -> a.maintenanceLimits(t, wsId) }
            spendingList = viewModel.runAuthed { t, a -> a.maintenanceSpending(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải số liệu tài chính."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab.ordinal) {
            FinanceSubTab.entries.forEach { tab ->
                Tab(selected = subTab == tab, onClick = { subTab = tab }, text = { Text(tab.label) })
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Surface(color = BrandSurfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Text(
                    "Ghi chú: Số liệu tài chính do thành viên ghi nhận thủ công trong workspace, không phải sổ kế toán xác thực độc lập.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                    modifier = Modifier.padding(10.dp),
                )
            }
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            when (subTab) {
                FinanceSubTab.Ledger -> LedgerFinanceTab(
                    summary = summary,
                    transactions = transactions,
                    catalogs = uiState.catalogs,
                    fundFilter = fundFilter,
                    onFundFilter = { fundFilter = it },
                    typeFilter = typeFilter,
                    onTypeFilter = { typeFilter = it },
                    canCreate = canCreate,
                    canUpdate = canUpdate,
                    canDelete = canDelete,
                    canExport = canExport,
                    saving = saving,
                    onExport = { pendingExport = "transactions"; exportPicker.launch("giao-dich-quy.csv") },
                    onAttachments = { tx -> viewModel.openOverlay(OverlayDestination.Attachments("transaction", tx.id, tx.sourceOrPurpose)) },
                    onUpdateOpeningBalance = { fund, newBalance, newDate ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                viewModel.runAuthed { t, a ->
                                    a.updateFund(
                                        t, wsId, fund.id, fund.updatedAt,
                                        JSONObject().put("opening_balance", newBalance).put("opening_balance_date", newDate),
                                    )
                                }
                                info = "Đã cập nhật số dư đầu kỳ ${fundKindLabel(fund.kind)}."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onSaveTransaction = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    viewModel.runAuthed { t, a -> a.createTransaction(t, wsId, payload) }
                                    info = "Đã ghi nhận giao dịch mới."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateTransaction(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật giao dịch."
                                }
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onDeleteTransaction = { tx ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteTransaction(t, wsId, tx.id, tx.updatedAt) }
                                info = "Đã xóa mềm giao dịch và cập nhật lại số dư."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                )

                FinanceSubTab.Maintenance -> MaintenanceFinanceTab(
                    year = year,
                    onYearChange = { year = it },
                    summary = summary?.maintenance,
                    limits = limits,
                    spendingList = spendingList,
                    catalogs = uiState.catalogs,
                    canCreate = canCreate,
                    canUpdate = canUpdate,
                    canDelete = canDelete,
                    canExport = canExport,
                    saving = saving,
                    onExport = { pendingExport = "maintenance-spending"; exportPicker.launch("chi-bao-tri-$year.csv") },
                    onAttachments = { sp -> viewModel.openOverlay(OverlayDestination.Attachments("maintenance_spending", sp.id, sp.title)) },
                    onSaveLimit = { existingLimit, amount, notes ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existingLimit == null) {
                                    viewModel.runAuthed { t, a -> a.createMaintenanceLimit(t, wsId, year, amount, notes) }
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateMaintenanceLimit(t, wsId, existingLimit.id, existingLimit.updatedAt, amount, notes) }
                                }
                                info = "Đã lưu hạn mức Quỹ bảo trì năm $year."
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onSaveSpending = { existing, payload ->
                        scope.launch {
                            saving = true; error = null; info = null
                            try {
                                if (existing == null) {
                                    viewModel.runAuthed { t, a -> a.createMaintenanceSpending(t, wsId, payload) }
                                    info = "Đã thêm khoản chi Quỹ bảo trì."
                                } else {
                                    viewModel.runAuthed { t, a -> a.updateMaintenanceSpending(t, wsId, existing.id, existing.updatedAt, payload) }
                                    info = "Đã cập nhật khoản chi bảo trì."
                                }
                                reloadKey += 1
                            } catch (e: Exception) { error = e.message } finally { saving = false }
                        }
                    },
                    onDeleteSpending = { sp ->
                        scope.launch {
                            saving = true; error = null
                            try {
                                viewModel.runAuthed { t, a -> a.deleteMaintenanceSpending(t, wsId, sp.id, sp.updatedAt) }
                                info = "Đã xóa mềm khoản chi bảo trì."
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
private fun LedgerFinanceTab(
    summary: FinanceSummary?,
    transactions: List<FundTransaction>,
    catalogs: List<CatalogItem>,
    fundFilter: String,
    onFundFilter: (String) -> Unit,
    typeFilter: String,
    onTypeFilter: (String) -> Unit,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (FundTransaction) -> Unit,
    onUpdateOpeningBalance: (FundItem, Long, String) -> Unit,
    onSaveTransaction: (FundTransaction?, JSONObject) -> Unit,
    onDeleteTransaction: (FundTransaction) -> Unit,
) {
    val funds = summary?.funds.orEmpty()
    var editFund by remember { mutableStateOf<FundItem?>(null) }
    var showCreateTx by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<FundTransaction?>(null) }
    var deleteTx by remember { mutableStateOf<FundTransaction?>(null) }

    funds.forEach { fund ->
        Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(fundKindLabel(fund.kind), style = MaterialTheme.typography.titleMedium)
                    Text(formatVnd(fund.currentBalance), style = MaterialTheme.typography.titleLarge, color = BrandPrimary)
                }
                Text("Số dư đầu kỳ (${fund.openingBalanceDate}): ${formatVnd(fund.openingBalance)}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                Text("Tổng Thu: ${formatVnd(fund.totalIncome)} · Tổng Chi: ${formatVnd(fund.totalExpense)}", style = MaterialTheme.typography.bodyMedium)
                fund.latestTransaction?.let { lt ->
                    val kind = if (lt.transactionType == "income") "Thu" else "Chi"
                    Text("Giao dịch gần nhất: $kind · ${lt.sourceOrPurpose} · ${formatVnd(lt.amount)} (${lt.transactionDate})", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                }
                if (canUpdate) {
                    TextButton(enabled = !saving, onClick = { editFund = fund }) { Text("Sửa số dư đầu kỳ") }
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Lịch sử Thu / Chi", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate && funds.isNotEmpty()) Button(onClick = { showCreateTx = true }) { Text("+ Thu / Chi") }
        }
    }
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = fundFilter.isBlank(), onClick = { onFundFilter("") }, label = { Text("Tất cả quỹ") })
        funds.forEach { f ->
            FilterChip(selected = fundFilter == f.id, onClick = { onFundFilter(f.id) }, label = { Text(fundKindLabel(f.kind)) })
        }
        FilterChip(selected = typeFilter == "income", onClick = { onTypeFilter(if (typeFilter == "income") "" else "income") }, label = { Text("Chỉ Thu") })
        FilterChip(selected = typeFilter == "expense", onClick = { onTypeFilter(if (typeFilter == "expense") "" else "expense") }, label = { Text("Chỉ Chi") })
    }

    val filtered = transactions.filter { (fundFilter.isBlank() || it.fundId == fundFilter) && (typeFilter.isBlank() || it.transactionType == typeFilter) }
    Spacer(Modifier.height(6.dp))
    if (filtered.isEmpty()) {
        EmptyStateCard("Chưa có giao dịch", "Ghi nhận khoản Thu hoặc Chi cho Quỹ hoạt động và Quỹ BQT.")
    } else {
        filtered.forEach { tx ->
            val isIncome = tx.transactionType == "income"
            val fundLabel = funds.firstOrNull { it.id == tx.fundId }?.let { fundKindLabel(it.kind) } ?: "Quỹ"
            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tx.sourceOrPurpose, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text((if (isIncome) "+" else "-") + formatVnd(tx.amount), color = if (isIncome) BrandSuccess else BrandError, style = MaterialTheme.typography.titleMedium)
                    }
                    Text("${tx.transactionDate} · $fundLabel" + (if (tx.category.isNotBlank()) " · ${tx.category}" else ""), style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    if (tx.description.isNotBlank()) Text(tx.description, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canUpdate) TextButton(enabled = !saving, onClick = { editingTx = tx }) { Text("Sửa") }
                        TextButton(onClick = { onAttachments(tx) }) { Text("Chứng từ") }
                        if (canDelete) TextButton(enabled = !saving, onClick = { deleteTx = tx }) { Text("Xóa", color = BrandError) }
                    }
                }
            }
        }
    }

    editFund?.let { f ->
        var bal by remember { mutableStateOf(f.openingBalance.toString()) }
        var dt by remember { mutableStateOf(f.openingBalanceDate.ifBlank { LocalDate.now().toString() }) }
        AlertDialog(
            onDismissRequest = { editFund = null },
            title = { Text("Số dư đầu kỳ · ${fundKindLabel(f.kind)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(bal, { bal = it.filter { ch -> ch.isDigit() || ch == '-' } }, label = { Text("Số tiền (VND)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(dt, { dt = it }, label = { Text("Ngày ghi nhận (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = bal.toLongOrNull() != null && dt.isNotBlank(), onClick = {
                    onUpdateOpeningBalance(f, bal.toLong(), dt.trim())
                    editFund = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { editFund = null }) { Text("Hủy") } },
        )
    }

    if (showCreateTx || editingTx != null) {
        var selFund by remember { mutableStateOf(editingTx?.fundId ?: funds.firstOrNull()?.id.orEmpty()) }
        var txType by remember { mutableStateOf(editingTx?.transactionType ?: "expense") }
        var amount by remember { mutableStateOf(editingTx?.amount?.toString() ?: "") }
        var sourceOrPurpose by remember { mutableStateOf(editingTx?.sourceOrPurpose ?: "") }
        var category by remember { mutableStateOf(editingTx?.category ?: "") }
        var txDate by remember { mutableStateOf(editingTx?.transactionDate ?: LocalDate.now().toString()) }
        var desc by remember { mutableStateOf(editingTx?.description ?: "") }
        val catSuggestions = catalogs.filter {
            it.catalogKind == (if (txType == "income") "finance_income_category" else "finance_expense_category") && it.active
        }
        AlertDialog(
            onDismissRequest = { showCreateTx = false; editingTx = null },
            title = { Text(if (editingTx == null) "Ghi nhận Thu / Chi" else "Sửa giao dịch") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editingTx == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = txType == "expense", onClick = { txType = "expense" }, label = { Text("Khoản Chi") })
                            FilterChip(selected = txType == "income", onClick = { txType = "income" }, label = { Text("Khoản Thu") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            funds.forEach { f ->
                                FilterChip(selected = selFund == f.id, onClick = { selFund = f.id }, label = { Text(fundKindLabel(f.kind)) })
                            }
                        }
                    }
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Số tiền (VND) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sourceOrPurpose, { sourceOrPurpose = it }, label = { Text(if (txType == "income") "Nguồn thu *" else "Mục đích chi *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(txDate, { txDate = it }, label = { Text("Ngày (YYYY-MM-DD) *") }, modifier = Modifier.fillMaxWidth())
                    if (catSuggestions.isNotEmpty()) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            catSuggestions.forEach { c ->
                                FilterChip(selected = category == c.name, onClick = { category = c.name }, label = { Text(c.name) })
                            }
                        }
                    }
                    OutlinedTextField(category, { category = it }, label = { Text("Danh mục (chọn hoặc tự nhập)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("Mô tả chi tiết") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = selFund.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0 && sourceOrPurpose.isNotBlank() && txDate.isNotBlank(),
                    onClick = {
                        val p = JSONObject()
                            .put("amount", amount.toLong())
                            .put("source_or_purpose", sourceOrPurpose.trim())
                            .put("transaction_date", txDate.trim())
                            .put("category", category.trim().ifBlank { JSONObject.NULL })
                            .put("description", desc.trim().ifBlank { JSONObject.NULL })
                        if (editingTx == null) {
                            p.put("fund_id", selFund).put("transaction_type", txType)
                        }
                        onSaveTransaction(editingTx, p)
                        showCreateTx = false; editingTx = null
                    },
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreateTx = false; editingTx = null }) { Text("Hủy") } },
        )
    }

    deleteTx?.let { target ->
        ConfirmDialog(
            title = "Xóa giao dịch này?",
            message = "Giao dịch \"${target.sourceOrPurpose}\" (${formatVnd(target.amount)}) sẽ được xóa mềm và số dư quỹ được tính lại tự động.",
            confirmText = "Xóa",
            onConfirm = { onDeleteTransaction(target); deleteTx = null },
            onDismiss = { deleteTx = null },
        )
    }
}

@Composable
private fun MaintenanceFinanceTab(
    year: Int,
    onYearChange: (Int) -> Unit,
    summary: MaintenanceSummary?,
    limits: List<MaintenanceLimit>,
    spendingList: List<MaintenanceSpending>,
    catalogs: List<CatalogItem>,
    canCreate: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    canExport: Boolean,
    saving: Boolean,
    onExport: () -> Unit,
    onAttachments: (MaintenanceSpending) -> Unit,
    onSaveLimit: (MaintenanceLimit?, Long, String) -> Unit,
    onSaveSpending: (MaintenanceSpending?, JSONObject) -> Unit,
    onDeleteSpending: (MaintenanceSpending) -> Unit,
) {
    var showLimitDialog by remember { mutableStateOf(false) }
    var showCreateSpending by remember { mutableStateOf(false) }
    var editingSpending by remember { mutableStateOf<MaintenanceSpending?>(null) }
    var deleteTarget by remember { mutableStateOf<MaintenanceSpending?>(null) }

    val yearLimit = limits.firstOrNull { it.year == year }
    val yearSpending = spendingList.filter { it.spendingDate.startsWith("$year-") }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Năm $year", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { onYearChange(year - 1) }) { Text("◀ ${year - 1}") }
            OutlinedButton(onClick = { onYearChange(year + 1) }) { Text("${year + 1} ▶") }
        }
    }
    Spacer(Modifier.height(8.dp))

    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Quỹ bảo trì năm $year", style = MaterialTheme.typography.titleMedium)
            val limit = summary?.annualLimit ?: 0L
            val spent = summary?.actualSpent ?: 0L
            val planned = summary?.planned ?: 0L
            val remaining = summary?.remainingLimit ?: (limit - spent)
            val pct = summary?.usagePercent ?: 0.0
            Text("Hạn mức năm: ${formatVnd(limit)}")
            Text("Đã chi thực tế: ${formatVnd(spent)} ($pct%)", color = BrandPrimary)
            Text("Dự kiến (chưa trừ hạn mức): ${formatVnd(planned)}", color = BrandMutedText, style = MaterialTheme.typography.bodySmall)
            Text("Hạn mức còn lại: ${formatVnd(remaining)}", style = MaterialTheme.typography.titleMedium, color = if (remaining < 0) BrandError else BrandSuccess)
            if (limit > 0) {
                LinearProgressIndicator(progress = { (spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
            if ((yearLimit == null && canCreate) || (yearLimit != null && canUpdate)) {
                TextButton(enabled = !saving, onClick = { showLimitDialog = true }) {
                    Text(if (yearLimit == null) "Thiết lập hạn mức $year" else "Sửa hạn mức $year")
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Khoản chi bảo trì (${yearSpending.size})", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (canExport) OutlinedButton(onClick = onExport) { Text("CSV") }
            if (canCreate) Button(onClick = { showCreateSpending = true }) { Text("+ Khoản chi") }
        }
    }
    Spacer(Modifier.height(8.dp))

    if (yearSpending.isEmpty()) {
        EmptyStateCard("Chưa có khoản chi bảo trì năm $year", "Các khoản 'Dự kiến' được theo dõi riêng và không làm giảm hạn mức còn lại.")
    } else {
        yearSpending.forEach { sp ->
            val isSpent = sp.status == "spent"
            Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(sp.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill(
                            if (isSpent) "Đã chi" else "Dự kiến",
                            if (isSpent) BrandErrorContainer else BrandWarningContainer,
                            if (isSpent) BrandError else BrandWarning,
                        )
                    }
                    Text("${formatVnd(sp.amount)} · ${sp.spendingDate}" + (if (sp.vendor.isNotBlank()) " · ${sp.vendor}" else ""), style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    if (sp.purpose.isNotBlank()) Text(sp.purpose, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canUpdate) TextButton(enabled = !saving, onClick = { editingSpending = sp }) { Text("Sửa") }
                        TextButton(onClick = { onAttachments(sp) }) { Text("Chứng từ") }
                        if (canDelete) TextButton(enabled = !saving, onClick = { deleteTarget = sp }) { Text("Xóa", color = BrandError) }
                    }
                }
            }
        }
    }

    if (showLimitDialog) {
        var amt by remember { mutableStateOf(yearLimit?.annualLimit?.toString() ?: "") }
        var notes by remember { mutableStateOf(yearLimit?.sourceNotes ?: "") }
        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            title = { Text("Hạn mức Quỹ bảo trì năm $year") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(amt, { amt = it.filter(Char::isDigit) }, label = { Text("Hạn mức (VND) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("Căn cứ / Nghị quyết") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = amt.toLongOrNull() != null, onClick = {
                    onSaveLimit(yearLimit, amt.toLong(), notes)
                    showLimitDialog = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showLimitDialog = false }) { Text("Hủy") } },
        )
    }

    if (showCreateSpending || editingSpending != null) {
        var title by remember { mutableStateOf(editingSpending?.title ?: "") }
        var amount by remember { mutableStateOf(editingSpending?.amount?.toString() ?: "") }
        var date by remember { mutableStateOf(editingSpending?.spendingDate ?: "$year-${LocalDate.now().monthValue.toString().padStart(2, '0')}-${LocalDate.now().dayOfMonth.toString().padStart(2, '0')}") }
        var status by remember { mutableStateOf(editingSpending?.status ?: "planned") }
        var vendor by remember { mutableStateOf(editingSpending?.vendor ?: "") }
        var category by remember { mutableStateOf(editingSpending?.category ?: "") }
        var purpose by remember { mutableStateOf(editingSpending?.purpose ?: "") }
        val cats = catalogs.filter { it.catalogKind == "maintenance_category" && it.active }
        AlertDialog(
            onDismissRequest = { showCreateSpending = false; editingSpending = null },
            title = { Text(if (editingSpending == null) "Khoản chi Quỹ bảo trì" else "Sửa khoản chi bảo trì") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = status == "planned", onClick = { status = "planned" }, label = { Text("Dự kiến") })
                        FilterChip(selected = status == "spent", onClick = { status = "spent" }, label = { Text("Đã chi") })
                    }
                    OutlinedTextField(title, { title = it }, label = { Text("Hạng mục chi *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Số tiền (VND) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(date, { date = it }, label = { Text("Ngày (YYYY-MM-DD) *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(vendor, { vendor = it }, label = { Text("Nhà cung cấp") }, modifier = Modifier.fillMaxWidth())
                    if (cats.isNotEmpty()) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            cats.forEach { c -> FilterChip(selected = category == c.name, onClick = { category = c.name }, label = { Text(c.name) }) }
                        }
                    }
                    OutlinedTextField(category, { category = it }, label = { Text("Danh mục") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(purpose, { purpose = it }, label = { Text("Mục đích / Chi tiết") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0 && date.isNotBlank(),
                    onClick = {
                        val p = JSONObject()
                            .put("title", title.trim())
                            .put("amount", amount.toLong())
                            .put("spending_date", date.trim())
                            .put("status", status)
                            .put("vendor", vendor.trim().ifBlank { JSONObject.NULL })
                            .put("category", category.trim().ifBlank { JSONObject.NULL })
                            .put("purpose", purpose.trim().ifBlank { JSONObject.NULL })
                        onSaveSpending(editingSpending, p)
                        showCreateSpending = false; editingSpending = null
                    },
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showCreateSpending = false; editingSpending = null }) { Text("Hủy") } },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa khoản chi bảo trì?",
            message = "Xóa mềm \"${target.title}\" khỏi Quỹ bảo trì.",
            confirmText = "Xóa",
            onConfirm = { onDeleteSpending(target); deleteTarget = null },
            onDismiss = { deleteTarget = null },
        )
    }
}
