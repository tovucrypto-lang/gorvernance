package com.buildinggovernance.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import java.util.Locale
import kotlin.math.roundToInt

private data class DonutSlice(
    val label: String,
    val amount: Long,
    val color: Color,
)

private enum class TimeFilterPreset(val label: String) {
    All("Tất cả"),
    ThisMonth("Tháng này"),
    LastMonth("Tháng trước"),
    ThisYear("Năm nay"),
    Custom("Tùy chỉnh"),
}

private data class FundFilterCriteria(
    val timePreset: TimeFilterPreset = TimeFilterPreset.All,
    val customStartDate: String = LocalDate.now().withDayOfMonth(1).toString(),
    val customEndDate: String = LocalDate.now().toString(),
    val transactionType: String? = null,
) {
    val activeCount: Int
        get() = listOfNotNull(
            timePreset.takeIf { it != TimeFilterPreset.All },
            transactionType,
        ).size
}

private const val FINANCE_SEARCH_HISTORY_PREFS = "finance_search_history"

private fun calcPercent(part: Long, total: Long): Double {
    if (total <= 0L || part <= 0L) return 0.0
    return ((part * 1000.0) / total).roundToInt() / 10.0
}

private fun formatPercentVi(pct: Double): String {
    val normalized = if (pct % 1.0 == 0.0) {
        pct.toLong().toString()
    } else {
        String.format(Locale.forLanguageTag("vi-VN"), "%.1f", pct)
    }
    return "$normalized%"
}

/**
 * Màn hình Tài chính tổng quan gồm 3 section độc lập cho 3 quỹ (không dùng tab menu).
 */
@Composable
fun FinanceScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("finance", "create")

    var year by remember { mutableStateOf(LocalDate.now().year) }
    var summary by remember(wsId) { mutableStateOf<FinanceSummary?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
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

    LaunchedEffect(wsId, year, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            summary = viewModel.runAuthed { t, a -> a.financeSummary(t, wsId, year) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải số liệu tài chính."
        } finally {
            loading = false
        }
    }

    val opFund = summary?.funds?.firstOrNull { it.kind == "operation" }
    val boardFund = summary?.funds?.firstOrNull { it.kind == "board" }
    val maintenance = summary?.maintenance

    Column(Modifier.fillMaxSize()) {
        FinanceTopBar(title = "Tài chính")
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            OperationFundOverviewCard(
                fund = opFund,
                canCreate = canCreate && opFund != null,
                onOpenDetail = { viewModel.openOverlay(OverlayDestination.FinanceFundDetail("operation")) },
                onAddTransaction = { if (opFund != null) viewModel.openOverlay(OverlayDestination.FundTransactionCreate(opFund)) },
            )

            MaintenanceFundOverviewCard(
                year = year,
                maintenance = maintenance,
                onOpenDetail = { viewModel.openOverlay(OverlayDestination.FinanceMaintenanceDetail) },
            )

            BoardFundOverviewCard(
                fund = boardFund,
                canCreate = canCreate && boardFund != null,
                onOpenDetail = { viewModel.openOverlay(OverlayDestination.FinanceFundDetail("board")) },
                onAddTransaction = { if (boardFund != null) viewModel.openOverlay(OverlayDestination.FundTransactionCreate(boardFund)) },
            )

            Surface(
                color = BrandSurfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Ghi chú: Số liệu tài chính do thành viên ghi nhận trong workspace; nhấn vào từng quỹ để xem biểu đồ chi tiết và lịch sử.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun OperationFundOverviewCard(
    fund: FundItem?,
    canCreate: Boolean,
    onOpenDetail: () -> Unit,
    onAddTransaction: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FundCardHeader(
                title = "Quỹ Hoạt động",
                subtitle = "Thu phí quản lý & chi vận hành định kỳ",
                iconBg = BrandPrimaryContainer,
                iconTint = BrandPrimary,
                onClick = onOpenDetail,
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Số dư hiện tại", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                Text(
                    text = formatVnd(fund?.currentBalance ?: 0L),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if ((fund?.currentBalance ?: 0L) < 0L) BrandError else BrandPrimary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricSummaryBox(
                    label = "Tổng thu",
                    value = formatVnd(fund?.totalIncome ?: 0L),
                    valueColor = BrandSuccess,
                    bgColor = BrandSuccessContainer.copy(alpha = 0.45f),
                    modifier = Modifier.weight(1f),
                )
                MetricSummaryBox(
                    label = "Tổng chi",
                    value = formatVnd(fund?.totalExpense ?: 0L),
                    valueColor = BrandError,
                    bgColor = BrandErrorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.weight(1f),
                )
            }

            LatestTransactionBox(latest = fund?.latestTransaction)

            if (canCreate) {
                OutlinedButton(
                    onClick = onAddTransaction,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm giao dịch")
                }
            }
        }
    }
}

@Composable
private fun MaintenanceFundOverviewCard(
    year: Int,
    maintenance: MaintenanceSummary?,
    onOpenDetail: () -> Unit,
) {
    val limit = maintenance?.annualLimit ?: 0L
    val spent = maintenance?.actualSpent ?: 0L
    val remaining = maintenance?.remainingLimit ?: (limit - spent)
    val usagePct = maintenance?.usagePercent ?: calcPercent(spent, limit)
    val spentColor = if (remaining < 0L) BrandError else BrandSecondary
    val slices = buildList {
        if (spent > 0L) add(DonutSlice("Đã chi", spent, spentColor))
        if (remaining > 0L) add(DonutSlice("Còn lại", remaining, BrandPrimary))
    }

    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FundCardHeader(
                title = "Quỹ bảo trì",
                subtitle = "Kế hoạch chi năm $year",
                iconBg = BrandSecondaryContainer,
                iconTint = BrandSecondary,
                onClick = onOpenDetail,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FinanceDonutChart(
                    slices = slices,
                    centerTopText = formatPercentVi(usagePct),
                    centerBottomText = "Đã chi",
                    size = 108.dp,
                    strokeWidth = 16.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MaintenanceLegendMetric(
                        dotColor = BrandMutedText,
                        label = "Hạn mức kế hoạch năm",
                        value = formatVnd(limit),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                    )
                    MaintenanceLegendMetric(
                        dotColor = spentColor,
                        label = "Đã chi (${formatPercentVi(usagePct)})",
                        value = formatVnd(spent),
                        valueColor = spentColor,
                    )
                    MaintenanceLegendMetric(
                        dotColor = if (remaining < 0L) BrandError else BrandPrimary,
                        label = "Còn lại",
                        value = formatVnd(remaining),
                        valueColor = if (remaining < 0L) BrandError else BrandPrimary,
                    )
                }
            }

            LatestMaintenanceSpendingBox(latest = maintenance?.latestSpending, year = year)
        }
    }
}

@Composable
private fun BoardFundOverviewCard(
    fund: FundItem?,
    canCreate: Boolean,
    onOpenDetail: () -> Unit,
    onAddTransaction: () -> Unit,
) {
    val balance = fund?.currentBalance ?: 0L
    val spent = fund?.totalExpense ?: 0L
    val pending = fund?.pendingExpense ?: 0L
    val remaining = balance - pending
    val totalPool = ((fund?.openingBalance ?: 0L) + (fund?.totalIncome ?: 0L)).coerceAtLeast(spent + balance)
    val spentPct = calcPercent(spent, totalPool)
    val progressRatio = if (totalPool > 0L) (spent.toFloat() / totalPool.toFloat()).coerceIn(0f, 1f) else 0f
    val progressColor = if (spentPct >= 90.0) BrandError else BrandSecondary

    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FundCardHeader(
                title = "Quỹ Ban quản trị",
                subtitle = "Ngân sách hoạt động & phụ cấp BQT",
                iconBg = BrandWarningContainer,
                iconTint = BrandWarning,
                onClick = onOpenDetail,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Số dư hiện tại", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    Text(
                        text = formatVnd(balance),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (balance < 0L) BrandError else BrandPrimary,
                    )
                }
                Text(
                    text = "Đã chi ${formatPercentVi(spentPct)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = progressColor,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Thanh progress thống kê đã chi vs còn lại
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(BrandPrimaryContainer),
                ) {
                    if (progressRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressRatio)
                                .clip(RoundedCornerShape(6.dp))
                                .background(progressColor),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            "Đã chi (${formatPercentVi(spentPct)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                        )
                        Text(
                            formatVnd(spent),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = progressColor,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            if (pending > 0L) "Còn lại (sau chờ duyệt)" else "Còn lại",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                        )
                        Text(
                            formatVnd(remaining),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (remaining < 0L) BrandError else BrandPrimary,
                        )
                    }
                }
            }

            LatestTransactionBox(latest = fund?.latestTransaction)

            if (canCreate) {
                OutlinedButton(
                    onClick = onAddTransaction,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm giao dịch")
                }
            }
        }
    }
}

/**
 * Màn hình chi tiết Quỹ Hoạt động hoặc Quỹ Ban quản trị.
 */
@Composable
fun FinanceFundDetailScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    fundKind: String,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val historyKey = if (wsId.isBlank()) "" else "history_${wsId}_$fundKind"
    val canCreate = viewModel.can("finance", "create")
    val canUpdate = viewModel.can("finance", "update")
    val canDelete = viewModel.can("finance", "delete")
    val canExport = viewModel.can("finance", "export")

    var summary by remember(wsId) { mutableStateOf<FinanceSummary?>(null) }
    var transactions by remember(wsId) { mutableStateOf<List<FundTransaction>>(emptyList()) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var searchQuery by remember(wsId, fundKind) { mutableStateOf("") }
    var isSearchMode by remember(wsId, fundKind) { mutableStateOf(false) }
    var searchHistory by remember(wsId, fundKind) {
        mutableStateOf(readScopedSearchHistory(context, FINANCE_SEARCH_HISTORY_PREFS, historyKey))
    }
    var filterCriteria by remember(wsId, fundKind) { mutableStateOf(FundFilterCriteria()) }
    var showFilterSheet by remember { mutableStateOf(false) }

    var showOpeningDialog by remember { mutableStateOf(false) }
    var detailTx by remember { mutableStateOf<FundTransaction?>(null) }
    var deleteTx by remember { mutableStateOf<FundTransaction?>(null) }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
        }
    }

    BackHandler(enabled = isSearchMode) {
        searchQuery = ""
        isSearchMode = false
        focusManager.clearFocus()
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, "transactions") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất tệp CSV giao dịch quỹ."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể xuất CSV."
                }
            }
        }
    }

    LaunchedEffect(wsId, fundKind, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val sumDef = async { viewModel.runAuthed { t, a -> a.financeSummary(t, wsId, LocalDate.now().year) } }
                val txDef = async { viewModel.runAuthed { t, a -> a.transactions(t, wsId) } }
                summary = sumDef.await()
                transactions = txDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải chi tiết quỹ."
        } finally {
            loading = false
        }
    }

    val fund = summary?.funds?.firstOrNull { it.kind == fundKind }
    val fundTransactions = remember(transactions, fund) {
        if (fund == null) emptyList()
        else transactions
            .filter { it.fundId == fund.id }
            .sortedWith(compareByDescending<FundTransaction> { it.transactionDate.take(10) }.thenByDescending { it.updatedAt })
    }

    val today = remember { LocalDate.now() }
    val (rangeStart, rangeEnd) = remember(filterCriteria, today) {
        when (filterCriteria.timePreset) {
            TimeFilterPreset.All -> "" to ""
            TimeFilterPreset.ThisMonth -> today.withDayOfMonth(1).toString() to today.withDayOfMonth(today.lengthOfMonth()).toString()
            TimeFilterPreset.LastMonth -> {
                val prev = today.minusMonths(1)
                prev.withDayOfMonth(1).toString() to prev.withDayOfMonth(prev.lengthOfMonth()).toString()
            }
            TimeFilterPreset.ThisYear -> "${today.year}-01-01" to "${today.year}-12-31"
            TimeFilterPreset.Custom -> filterCriteria.customStartDate to filterCriteria.customEndDate
        }
    }

    val filteredTransactions = remember(fundTransactions, searchQuery, rangeStart, rangeEnd, filterCriteria.transactionType) {
        val needle = searchQuery.trim()
        val typeFilter = filterCriteria.transactionType
        fundTransactions.filter { tx ->
            val matchSearch = needle.isBlank() ||
                tx.counterparty.contains(needle, ignoreCase = true) ||
                tx.sourceOrPurpose.contains(needle, ignoreCase = true) ||
                tx.category.contains(needle, ignoreCase = true) ||
                tx.description.contains(needle, ignoreCase = true) ||
                tx.notes.contains(needle, ignoreCase = true)
            val matchType = typeFilter == null || tx.transactionType == typeFilter
            val txDate = tx.transactionDate.take(10)
            val matchStart = rangeStart.isBlank() || txDate >= rangeStart
            val matchEnd = rangeEnd.isBlank() || txDate <= rangeEnd
            matchSearch && matchType && matchStart && matchEnd
        }
    }

    Column(Modifier.fillMaxSize()) {
        FinanceTopBar(
            title = fundKindLabel(fundKind),
            onBack = onBack,
            actions = {
                if (canExport) {
                    TextButton(onClick = { exportPicker.launch("giao-dich-$fundKind.csv") }) { Text("CSV") }
                }
                if (canCreate && fund != null) {
                    Button(
                        onClick = { viewModel.openOverlay(OverlayDestination.FundTransactionCreate(fund)) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text("+ Giao dịch")
                    }
                }
            },
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isSearchMode) Modifier.imePadding() else Modifier),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            // Biểu đồ tròn thống kê Số dư hiện tại, Tổng chi, Còn lại (ẩn tạm khi đang mở chế độ tìm kiếm để nhường không gian)
            if (!isSearchMode) {
                item {
                    val balance = fund?.currentBalance ?: 0L
                    val totalExpense = fund?.totalExpense ?: 0L
                    val pendingExpense = fund?.pendingExpense ?: 0L
                    val remaining = balance - pendingExpense
                    val totalPool = ((fund?.openingBalance ?: 0L) + (fund?.totalIncome ?: 0L)).coerceAtLeast(totalExpense + balance)
                    val expensePct = calcPercent(totalExpense, totalPool)
                    val remainPct = calcPercent(remaining.coerceAtLeast(0L), totalPool)
                    val slices = buildList {
                        if (totalExpense > 0L) add(DonutSlice("Tổng chi", totalExpense, BrandSecondary))
                        if (pendingExpense > 0L) add(DonutSlice("Chờ duyệt", pendingExpense, BrandWarning))
                        if (remaining > 0L) add(DonutSlice("Còn lại", remaining, BrandPrimary))
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FinanceDonutChart(
                                    slices = slices,
                                    centerTopText = formatPercentVi(remainPct),
                                    centerBottomText = "Còn lại",
                                    size = 114.dp,
                                    strokeWidth = 17.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MaintenanceLegendMetric(
                                        dotColor = BrandPrimary,
                                        label = "Số dư hiện tại",
                                        value = formatVnd(balance),
                                        valueColor = if (balance < 0L) BrandError else BrandPrimary,
                                    )
                                    MaintenanceLegendMetric(
                                        dotColor = BrandSecondary,
                                        label = "Tổng chi (${formatPercentVi(expensePct)})",
                                        value = formatVnd(totalExpense),
                                        valueColor = BrandSecondary,
                                    )
                                    MaintenanceLegendMetric(
                                        dotColor = if (remaining < 0L) BrandError else BrandSuccess,
                                        label = if (pendingExpense > 0L) "Còn lại khả dụng" else "Còn lại",
                                        value = formatVnd(remaining),
                                        valueColor = if (remaining < 0L) BrandError else BrandSuccess,
                                    )
                                }
                            }

                            HorizontalDivider(color = BrandSurfaceVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Đầu kỳ (${formatDate(fund?.openingBalanceDate.orEmpty())}): ${formatVnd(fund?.openingBalance ?: 0L)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrandMutedText,
                                    )
                                    Text(
                                        "Tổng thu trong kỳ: ${formatVnd(fund?.totalIncome ?: 0L)}" +
                                            (if (pendingExpense > 0L) " · Chờ duyệt: ${formatVnd(pendingExpense)}" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrandMutedText,
                                    )
                                }
                                if (canUpdate && fund != null) {
                                    TextButton(onClick = { showOpeningDialog = true }) { Text("Sửa đầu kỳ") }
                                }
                            }
                        }
                    }
                }
            }

            // Tiêu đề + Tìm kiếm & Lọc nằm trong Lịch sử giao dịch (tương tự màn hình Tòa nhà)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Lịch sử giao dịch thu chi (${filteredTransactions.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    "Tìm người nhận, nội dung...",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(AppIcons.Close, contentDescription = "Xóa tìm kiếm")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    val q = searchQuery.trim()
                                    if (q.isNotBlank()) {
                                        searchHistory = saveScopedSearchHistoryTerm(
                                            context,
                                            FINANCE_SEARCH_HISTORY_PREFS,
                                            historyKey,
                                            q,
                                        )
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
                            color = if (filterCriteria.activeCount > 0) BrandPrimaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (filterCriteria.activeCount > 0) BrandPrimary else BrandSurfaceVariant,
                            ),
                        ) {
                            FilterIconButtonWithBadge(
                                activeCount = filterCriteria.activeCount,
                                contentDescription = "Lọc giao dịch",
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

                    if (filterCriteria.activeCount > 0) {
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
                                    onClick = { filterCriteria = FundFilterCriteria() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Xóa lọc")
                                }
                            }
                        }
                    }
                }
            }

            if (isSearchMode && searchQuery.isBlank()) {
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
                                    searchHistory = clearScopedSearchHistory(
                                        context,
                                        FINANCE_SEARCH_HISTORY_PREFS,
                                        historyKey,
                                    )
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
                            "Chưa có lịch sử tìm kiếm. Nhập tên người nhận/gửi hoặc nội dung giao dịch để tra cứu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                        )
                    }
                } else {
                    items(searchHistory, key = { "tx_hist_$it" }) { term ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    searchQuery = term
                                    searchHistory = saveScopedSearchHistoryTerm(
                                        context,
                                        FINANCE_SEARCH_HISTORY_PREFS,
                                        historyKey,
                                        term,
                                    )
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
                                        searchHistory = removeScopedSearchHistoryTerm(
                                            context,
                                            FINANCE_SEARCH_HISTORY_PREFS,
                                            historyKey,
                                            term,
                                        )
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
            } else if (filteredTransactions.isEmpty()) {
                item {
                    EmptyStateCard(
                        "Chưa có giao dịch phù hợp",
                        "Thử thay đổi bộ lọc, từ khóa tìm kiếm hoặc ghi nhận giao dịch mới.",
                    )
                }
            } else {
                items(filteredTransactions, key = { it.id }) { tx ->
                    FundTransactionHistoryCard(
                        tx = tx,
                        onClick = {
                            if (searchQuery.isNotBlank()) {
                                searchHistory = saveScopedSearchHistoryTerm(
                                    context,
                                    FINANCE_SEARCH_HISTORY_PREFS,
                                    historyKey,
                                    searchQuery,
                                )
                            }
                            detailTx = tx
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showFilterSheet) {
        FundTransactionFilterBottomSheet(
            current = filterCriteria,
            onApply = { applied ->
                filterCriteria = applied
                showFilterSheet = false
            },
            onReset = {
                filterCriteria = FundFilterCriteria()
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showOpeningDialog && fund != null) {
        OpeningBalanceDialog(
            title = "Số dư đầu kỳ · ${fundKindLabel(fund.kind)}",
            initialBalance = fund.openingBalance,
            initialDate = fund.openingBalanceDate,
            onDismiss = { showOpeningDialog = false },
            onSave = { newBal, newDate ->
                showOpeningDialog = false
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        viewModel.runAuthed { t, a ->
                            a.updateFund(
                                t, wsId, fund.id, fund.updatedAt,
                                JSONObject().put("opening_balance", newBal).put("opening_balance_date", newDate),
                            )
                        }
                        info = "Đã cập nhật số dư đầu kỳ."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể cập nhật số dư đầu kỳ."
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }

    detailTx?.let { tx ->
        TransactionDetailBottomSheet(
            tx = tx,
            fundLabel = fundKindLabel(fundKind),
            canUpdate = canUpdate,
            canDelete = canDelete,
            saving = saving,
            onAttachments = {
                detailTx = null
                viewModel.openOverlay(OverlayDestination.Attachments("transaction", tx.id, tx.sourceOrPurpose))
            },
            onEdit = {
                detailTx = null
                if (fund != null) {
                    viewModel.openOverlay(OverlayDestination.FundTransactionEdit(fund, tx))
                }
            },
            onDelete = {
                detailTx = null
                deleteTx = tx
            },
            onDismiss = { detailTx = null },
        )
    }

    deleteTx?.let { target ->
        ConfirmDialog(
            title = "Xóa giao dịch này?",
            message = "Giao dịch \"${target.sourceOrPurpose}\" (${formatVnd(target.amount)}) sẽ bị xóa mềm và tính lại số dư quỹ.",
            confirmText = "Xóa",
            onConfirm = {
                deleteTx = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteTransaction(t, wsId, target.id, target.updatedAt) }
                        info = "Đã xóa mềm giao dịch."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa giao dịch."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { deleteTx = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FundTransactionFilterBottomSheet(
    current: FundFilterCriteria,
    onApply: (FundFilterCriteria) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(current) { mutableStateOf(current) }
    var startInput by remember(current) { mutableStateOf(formatDate(current.customStartDate)) }
    var endInput by remember(current) { mutableStateOf(formatDate(current.customEndDate)) }
    var rangeError by remember(current) { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tiêu chí lọc giao dịch", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            ErrorBanner(rangeError) { rangeError = null }

            Text("Thời gian", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TimeFilterPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = draft.timePreset == preset,
                        onClick = {
                            draft = draft.copy(timePreset = preset)
                            rangeError = null
                        },
                        label = { Text(preset.label) },
                    )
                }
            }

            if (draft.timePreset == TimeFilterPreset.Custom) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DateInputField(
                        value = startInput,
                        onValueChange = { startInput = it; rangeError = null },
                        label = "Từ (${systemDateLabel()})",
                        sheetTitle = "Từ ngày",
                        modifier = Modifier.weight(1f),
                    )
                    DateInputField(
                        value = endInput,
                        onValueChange = { endInput = it; rangeError = null },
                        label = "Đến (${systemDateLabel()})",
                        sheetTitle = "Đến ngày",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Text("Loại giao dịch", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = draft.transactionType == null,
                    onClick = { draft = draft.copy(transactionType = null) },
                    label = { Text("Tất cả") },
                )
                FilterChip(
                    selected = draft.transactionType == "income",
                    onClick = { draft = draft.copy(transactionType = if (draft.transactionType == "income") null else "income") },
                    label = { Text("Chỉ Thu") },
                )
                FilterChip(
                    selected = draft.transactionType == "expense",
                    onClick = { draft = draft.copy(transactionType = if (draft.transactionType == "expense") null else "expense") },
                    label = { Text("Chỉ Chi") },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Đặt lại")
                }
                Button(
                    onClick = {
                        if (draft.timePreset == TimeFilterPreset.Custom) {
                            val isoStart = parseDateInputToIso(startInput)
                            val isoEnd = parseDateInputToIso(endInput)
                            if (isoStart.isNullOrBlank() || isoEnd.isNullOrBlank()) {
                                rangeError = "Ngày không hợp lệ. Định dạng: ${systemDateLabel()}."
                                return@Button
                            }
                            if (isoStart > isoEnd) {
                                rangeError = "Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc."
                                return@Button
                            }
                            onApply(draft.copy(customStartDate = isoStart, customEndDate = isoEnd))
                        } else {
                            onApply(draft)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Áp dụng")
                }
            }
        }
    }
}

/**
 * Màn hình chi tiết Quỹ bảo trì: AppBar có Export (CSV) & Thêm khoản chi, Số dư hiện tại,
 * Biểu đồ tròn kế hoạch theo năm và Danh sách khoản chi theo năm.
 */
@Composable
fun FinanceMaintenanceDetailScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("finance", "create")
    val canUpdate = viewModel.can("finance", "update")
    val canDelete = viewModel.can("finance", "delete")
    val canExport = viewModel.can("finance", "export")

    var year by remember { mutableStateOf(LocalDate.now().year) }
    var summary by remember(wsId) { mutableStateOf<FinanceSummary?>(null) }
    var limits by remember(wsId) { mutableStateOf<List<MaintenanceLimit>>(emptyList()) }
    var limitHistory by remember(wsId) { mutableStateOf<List<MaintenanceLimitHistoryEntry>>(emptyList()) }
    var balanceHistory by remember(wsId) { mutableStateOf<List<MaintenanceBalanceHistoryEntry>>(emptyList()) }
    var spendingList by remember(wsId) { mutableStateOf<List<MaintenanceSpending>>(emptyList()) }
    var statusFilter by remember { mutableStateOf("") }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var showLimitSheet by remember { mutableStateOf(false) }
    var showLimitHistorySheet by remember { mutableStateOf(false) }
    var showFundBalanceSheet by remember { mutableStateOf(false) }
    var showBalanceHistorySheet by remember { mutableStateOf(false) }
    var detailSpending by remember { mutableStateOf<MaintenanceSpending?>(null) }
    var deleteTarget by remember { mutableStateOf<MaintenanceSpending?>(null) }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
            reloadKey += 1
        }
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.exportCsv(t, wsId, "maintenance-spending") }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã xuất tệp CSV Quỹ bảo trì năm $year."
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
            coroutineScope {
                val sumDef = async { viewModel.runAuthed { t, a -> a.financeSummary(t, wsId, year) } }
                val limDef = async { viewModel.runAuthed { t, a -> a.maintenanceLimits(t, wsId) } }
                val limHistDef = async {
                    runCatching { viewModel.runAuthed { t, a -> a.maintenanceLimitHistory(t, wsId, year) } }
                        .getOrDefault(emptyList())
                }
                val balHistDef = async {
                    runCatching { viewModel.runAuthed { t, a -> a.maintenanceBalanceHistory(t, wsId) } }
                        .getOrDefault(emptyList())
                }
                val spDef = async { viewModel.runAuthed { t, a -> a.maintenanceSpending(t, wsId) } }
                summary = sumDef.await()
                limits = limDef.await()
                limitHistory = limHistDef.await()
                balanceHistory = balHistDef.await()
                spendingList = spDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải dữ liệu Quỹ bảo trì."
        } finally {
            loading = false
        }
    }

    val maint = summary?.maintenance
    val yearLimit = limits.firstOrNull { it.year == year }
    val yearBalanceHistory = remember(balanceHistory, year) {
        val prefix = "$year-"
        balanceHistory.filter {
            it.recordedDate.startsWith(prefix) ||
                (it.recordedDate.isBlank() && it.updatedAt.startsWith(prefix))
        }
    }
    val yearSpending = remember(spendingList, year) {
        spendingList
            .filter { it.spendingDate.startsWith("$year-") }
            .sortedWith(compareByDescending<MaintenanceSpending> { it.spendingDate }.thenByDescending { it.updatedAt })
    }
    val filteredSpending = remember(yearSpending, statusFilter) {
        if (statusFilter.isBlank()) yearSpending else yearSpending.filter { it.status == statusFilter }
    }

    Column(Modifier.fillMaxSize()) {
        // Appbar có button Export (CSV) và Thêm khoản chi
        FinanceTopBar(
            title = "Quỹ bảo trì",
            onBack = onBack,
            actions = {
                if (canExport) {
                    TextButton(onClick = { exportPicker.launch("chi-bao-tri-$year.csv") }) {
                        Icon(AppIcons.Export, contentDescription = "Xuất CSV", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                }
                if (canCreate) {
                    Button(
                        onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceSpendingCreate(year)) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text("+ Khoản chi")
                    }
                }
            },
        )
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

            // Thông tin Số dư hiện tại
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Số dư hiện tại", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                Text(
                                    formatVnd(maint?.currentBalance ?: 0L),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = if ((maint?.currentBalance ?: 0L) < 0L) BrandError else BrandPrimary,
                                )
                                Text(
                                    "Ngày cập nhật: ${formatDate(maint?.openingBalanceDate.orEmpty(), fallback = "Chưa cập nhật")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                )
                            }
                            if (canUpdate && !maint?.fundId.isNullOrBlank()) {
                                FilledTonalIconButton(
                                    enabled = !saving,
                                    onClick = { showFundBalanceSheet = true },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = BrandPrimaryContainer,
                                        contentColor = BrandPrimary,
                                    ),
                                ) {
                                    Icon(AppIcons.Edit, contentDescription = "Cập nhật số dư")
                                }
                            }
                        }

                        HorizontalDivider(color = BrandSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showBalanceHistorySheet = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lịch sử cập nhật (${yearBalanceHistory.size})",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Biểu đồ cột so sánh Hạn mức, Đã chi, Còn lại theo năm
            item {
                val limit = maint?.annualLimit ?: 0L
                val spent = maint?.actualSpent ?: 0L
                val remaining = maint?.remainingLimit ?: (limit - spent)
                val usagePct = maint?.usagePercent ?: calcPercent(spent, limit)
                val spentColor = if (remaining < 0L) BrandError else BrandSecondary
                val remainColor = if (remaining < 0L) BrandError else BrandPrimary

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Kế hoạch năm $year", style = MaterialTheme.typography.titleLarge)
                            if ((yearLimit == null && canCreate) || (yearLimit != null && canUpdate)) {
                                FilledTonalIconButton(
                                    enabled = !saving,
                                    onClick = { showLimitSheet = true },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = BrandPrimaryContainer,
                                        contentColor = BrandPrimary,
                                    ),
                                ) {
                                    Icon(
                                        AppIcons.Edit,
                                        contentDescription = if (yearLimit == null) "Thiết lập hạn mức năm $year" else "Sửa hạn mức năm $year",
                                    )
                                }
                            }
                        }

                        MaintenanceAnnualPlanChart(
                            limit = limit,
                            spent = spent,
                            remaining = remaining,
                            usagePct = usagePct,
                            spentColor = spentColor,
                            remainColor = remainColor,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MaintenancePlanSummaryRow(
                                dotColor = Color(0xFF60746C),
                                label = "Hạn mức năm $year",
                                value = formatVnd(limit),
                                valueColor = MaterialTheme.colorScheme.onSurface,
                            )
                            MaintenancePlanSummaryRow(
                                dotColor = spentColor,
                                label = "Đã chi năm $year (${formatPercentVi(usagePct)})",
                                value = formatVnd(spent),
                                valueColor = spentColor,
                            )
                            MaintenancePlanSummaryRow(
                                dotColor = remainColor,
                                label = "Còn lại năm $year",
                                value = formatVnd(remaining),
                                valueColor = remainColor,
                            )
                        }

                        HorizontalDivider(color = BrandSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showLimitHistorySheet = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lịch sử cập nhật (${limitHistory.size})",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Tiêu đề + Xem thêm + lọc trạng thái khoản chi
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Danh sách khoản chi",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TextButton(
                            onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceSpendingList(year)) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("Xem thêm")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = statusFilter.isBlank(),
                            onClick = { statusFilter = "" },
                            label = { Text("Tất cả (${yearSpending.size})") },
                        )
                        FilterChip(
                            selected = statusFilter == "spent",
                            onClick = { statusFilter = if (statusFilter == "spent") "" else "spent" },
                            label = { Text("Đã chi (${yearSpending.count { it.status == "spent" }})") },
                        )
                        FilterChip(
                            selected = statusFilter == "planned",
                            onClick = { statusFilter = if (statusFilter == "planned") "" else "planned" },
                            label = { Text("Dự kiến (${yearSpending.count { it.status == "planned" }})") },
                        )
                    }
                }
            }

            if (filteredSpending.isEmpty()) {
                item {
                    EmptyStateCard(
                        "Chưa có khoản chi bảo trì năm $year",
                        "Nhấn '+ Khoản chi' ở góc trên để thêm hạng mục chi bảo trì mới.",
                    )
                }
            } else {
                items(filteredSpending, key = { it.id }) { sp ->
                    MaintenanceSpendingRowCard(
                        sp = sp,
                        onDetail = { detailSpending = sp },
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showFundBalanceSheet && maint != null && maint.fundId.isNotBlank()) {
        MaintenanceBalanceBottomSheet(
            maint = maint,
            saving = saving,
            onDismiss = { showFundBalanceSheet = false },
            onSave = { newBal, newDate, notesInput ->
                showFundBalanceSheet = false
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        viewModel.runAuthed { t, a ->
                            val payload = JSONObject()
                                .put("opening_balance", newBal)
                                .put("opening_balance_date", newDate)
                            if (notesInput.isNotBlank()) {
                                payload.put("notes", notesInput)
                            }
                            a.updateFund(t, wsId, maint.fundId, maint.fundUpdatedAt, payload)
                        }
                        info = "Đã cập nhật số dư Quỹ bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể cập nhật số dư Quỹ bảo trì."
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }

    if (showBalanceHistorySheet) {
        MaintenanceBalanceHistoryBottomSheet(
            year = year,
            history = yearBalanceHistory,
            onDismiss = { showBalanceHistorySheet = false },
        )
    }

    if (showLimitSheet) {
        MaintenanceLimitBottomSheet(
            year = year,
            existingLimit = yearLimit,
            saving = saving,
            onDismiss = { showLimitSheet = false },
            onSave = { parsedAmount, notesInput ->
                showLimitSheet = false
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        if (yearLimit == null) {
                            viewModel.runAuthed { t, a -> a.createMaintenanceLimit(t, wsId, year, parsedAmount, notesInput) }
                        } else {
                            viewModel.runAuthed { t, a ->
                                a.updateMaintenanceLimit(t, wsId, yearLimit.id, yearLimit.updatedAt, parsedAmount, notesInput)
                            }
                        }
                        info = "Đã lưu hạn mức Quỹ bảo trì năm $year."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể lưu hạn mức."
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }

    if (showLimitHistorySheet) {
        MaintenanceLimitHistoryBottomSheet(
            year = year,
            history = limitHistory,
            onDismiss = { showLimitHistorySheet = false },
        )
    }

    detailSpending?.let { sp ->
        MaintenanceSpendingDetailBottomSheet(
            sp = sp,
            canUpdate = canUpdate,
            canDelete = canDelete,
            saving = saving,
            onAttachments = {
                detailSpending = null
                viewModel.openOverlay(OverlayDestination.Attachments("maintenance_spending", sp.id, sp.title))
            },
            onEdit = {
                detailSpending = null
                viewModel.openOverlay(OverlayDestination.MaintenanceSpendingEdit(year, sp))
            },
            onDelete = {
                detailSpending = null
                deleteTarget = sp
            },
            onDismiss = { detailSpending = null },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa khoản chi bảo trì?",
            message = "Xóa mềm \"${target.title}\" (${formatVnd(target.amount)}) khỏi Quỹ bảo trì.",
            confirmText = "Xóa",
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteMaintenanceSpending(t, wsId, target.id, target.updatedAt) }
                        info = "Đã xóa mềm khoản chi bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa khoản chi."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun FinanceTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = if (onBack == null) 16.dp else 4.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(AppIcons.Back, contentDescription = "Quay lại")
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            actions()
        }
    }
}

@Composable
private fun FundCardHeader(
    title: String,
    subtitle: String,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Finance, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            }
        }
        Row(
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Chi tiết", style = MaterialTheme.typography.labelMedium, color = BrandPrimary, fontWeight = FontWeight.SemiBold)
            Icon(AppIcons.ChevronRight, contentDescription = "Xem chi tiết $title", tint = BrandPrimary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MetricSummaryBox(
    label: String,
    value: String,
    valueColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(color = bgColor, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LatestTransactionBox(latest: LatestTransactionSummary?) {
    Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Giao dịch gần nhất", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                if (latest != null) {
                    val (sBg, sFg) = fundTransactionStatusColors(latest.status)
                    StatusPill(fundTransactionStatusLabel(latest.status), sBg, sFg)
                }
            }
            if (latest == null) {
                Text("Chưa có giao dịch phát sinh.", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            } else {
                val isIncome = latest.transactionType == "income"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        latest.sourceOrPurpose,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        (if (isIncome) "+" else "-") + formatVnd(latest.amount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isIncome) BrandSuccess else BrandError,
                    )
                }
                val partnerPrefix = if (isIncome) "Từ" else "Đến"
                val meta = buildString {
                    append(formatDate(latest.transactionDate))
                    if (latest.counterparty.isNotBlank()) append(" · $partnerPrefix: ${latest.counterparty}")
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = BrandMutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LatestMaintenanceSpendingBox(latest: LatestMaintenanceSpendingSummary?, year: Int) {
    Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Khoản chi gần nhất", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                if (latest != null) {
                    val isSpent = latest.status == "spent"
                    StatusPill(
                        if (isSpent) "Đã chi" else "Dự kiến",
                        if (isSpent) BrandErrorContainer else BrandWarningContainer,
                        if (isSpent) BrandError else BrandWarning,
                    )
                }
            }
            if (latest == null) {
                Text("Chưa có khoản chi bảo trì năm $year.", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        latest.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatVnd(latest.amount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = BrandSecondary,
                    )
                }
                val meta = buildString {
                    append(formatDate(latest.spendingDate))
                    if (latest.vendor.isNotBlank()) append(" · ${latest.vendor}")
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = BrandMutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FinanceDonutChart(
    slices: List<DonutSlice>,
    centerTopText: String,
    centerBottomText: String,
    size: Dp = 112.dp,
    strokeWidth: Dp = 16.dp,
) {
    val total = slices.sumOf { it.amount.coerceAtLeast(0L) }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(strokeWidth / 2)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Butt)
            drawArc(
                color = Color(0xFFE1E8E5),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            if (total > 0L) {
                var startAngle = -90f
                slices.filter { it.amount > 0L }.forEach { slice ->
                    val sweep = (slice.amount.toFloat() / total.toFloat()) * 360f
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke,
                    )
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTopText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(centerBottomText, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        }
    }
}

@Composable
private fun MaintenanceAnnualPlanChart(
    limit: Long,
    spent: Long,
    remaining: Long,
    usagePct: Double,
    spentColor: Color,
    remainColor: Color,
) {
    val limitBarColor = Color(0xFF60746C)
    val bars = listOf(
        Triple("Hạn mức", limit.coerceAtLeast(0L), limitBarColor),
        Triple("Đã chi", spent.coerceAtLeast(0L), spentColor),
        Triple("Còn lại", remaining.coerceAtLeast(0L), remainColor),
    )
    val maxVal = bars.maxOf { it.second }.coerceAtLeast(1L)
    val fillRatio = if (limit > 0L) (spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BrandBackground)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Tiến độ sử dụng hạn mức",
                style = MaterialTheme.typography.labelMedium,
                color = BrandMutedText,
            )
            StatusPill(
                text = "${formatPercentVi(usagePct)} đã chi",
                bg = if (remaining < 0L) BrandErrorContainer else BrandSecondaryContainer,
                fg = spentColor,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFE1E8E5)),
        ) {
            if (fillRatio > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fillRatio)
                        .clip(RoundedCornerShape(4.dp))
                        .background(spentColor),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth()) {
                bars.forEach { (_, amount, color) ->
                    Text(
                        text = formatVndCompact(amount),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
            ) {
                val gridColor = Color(0xFFD5DDD9)
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                listOf(0f, 0.5f, 1f).forEach { ratio ->
                    val y = size.height * (1f - ratio)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (ratio == 0f) 2.5f else 1.5f,
                        pathEffect = if (ratio == 0f) null else dash,
                    )
                }

                val groupWidth = size.width / bars.size
                val barWidth = (groupWidth * 0.42f).coerceAtMost(46.dp.toPx())
                val minNonZeroPx = 8.dp.toPx()
                val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

                bars.forEachIndexed { idx, (_, amount, color) ->
                    if (amount > 0L) {
                        val centerX = groupWidth * idx + groupWidth / 2f
                        val barHeight = ((amount.toFloat() / maxVal.toFloat()) * (size.height - 8.dp.toPx()))
                            .coerceAtLeast(minNonZeroPx)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(color, color.copy(alpha = 0.72f)),
                                startY = size.height - barHeight,
                                endY = size.height,
                            ),
                            topLeft = Offset(centerX - barWidth / 2f, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner,
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth()) {
                bars.forEach { (label, _, _) ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MaintenancePlanSummaryRow(
    dotColor: Color,
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
            Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        }
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
private fun MaintenanceLegendMetric(
    dotColor: Color,
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
        Column {
            Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = valueColor)
        }
    }
}

@Composable
private fun FundTransactionHistoryCard(
    tx: FundTransaction,
    onClick: () -> Unit,
) {
    val isIncome = tx.transactionType == "income"
    val (statusBg, statusFg) = fundTransactionStatusColors(tx.status)
    val partyLabel = if (isIncome) "Nhận từ" else "Gửi đến"
    val counterparty = tx.counterparty.ifBlank { "Chưa ghi nhận" }

    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = tx.sourceOrPurpose,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = (if (isIncome) "+" else "-") + formatVnd(tx.amount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isIncome) BrandSuccess else BrandError,
                )
            }
            Text(
                text = "$partyLabel: $counterparty",
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDate(tx.transactionDate) + (if (tx.category.isNotBlank()) " · ${tx.category}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                )
                StatusPill(fundTransactionStatusLabel(tx.status), statusBg, statusFg)
            }
        }
    }
}

@Composable
private fun MaintenanceSpendingRowCard(
    sp: MaintenanceSpending,
    onDetail: () -> Unit,
) {
    val isSpent = sp.status == "spent"
    val vendorText = sp.vendor.ifBlank { "Chưa ghi nhận" }
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onDetail),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = sp.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "-" + formatVnd(sp.amount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isSpent) BrandError else BrandWarning,
                )
            }
            Text(
                text = "Nhà cung cấp: $vendorText",
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDate(sp.spendingDate) + (if (sp.category.isNotBlank()) " · ${sp.category}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    if (isSpent) "Đã chi" else "Dự kiến",
                    if (isSpent) BrandErrorContainer else BrandWarningContainer,
                    if (isSpent) BrandError else BrandWarning,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDetailBottomSheet(
    tx: FundTransaction,
    fundLabel: String,
    canUpdate: Boolean,
    canDelete: Boolean,
    saving: Boolean,
    onAttachments: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isIncome = tx.transactionType == "income"
    val (statusBg, statusFg) = fundTransactionStatusColors(tx.status)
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
                Text(tx.sourceOrPurpose, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "Đóng") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(if (isIncome) "Khoản thu" else "Khoản chi", if (isIncome) BrandSuccessContainer else BrandErrorContainer, if (isIncome) BrandSuccess else BrandError)
                StatusPill(fundTransactionStatusLabel(tx.status), statusBg, statusFg)
            }
            Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinanceDetailRow("Quỹ", fundLabel)
                    FinanceDetailRow("Số tiền", (if (isIncome) "+" else "-") + formatVnd(tx.amount))
                    FinanceDetailRow(if (isIncome) "Nhận từ" else "Gửi đến", tx.counterparty.ifBlank { "Chưa ghi nhận" })
                    FinanceDetailRow("Ngày giao dịch", formatDate(tx.transactionDate))
                    if (tx.category.isNotBlank()) FinanceDetailRow("Danh mục", tx.category)
                    if (tx.description.isNotBlank()) FinanceDetailRow("Mô tả", tx.description)
                    if (tx.notes.isNotBlank()) FinanceDetailRow("Ghi chú", tx.notes)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onAttachments, modifier = Modifier.weight(1f)) { Text("Chứng từ") }
                if (canUpdate) {
                    Button(enabled = !saving, onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Sửa") }
                }
                if (canDelete) {
                    TextButton(enabled = !saving, onClick = onDelete) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaintenanceBalanceBottomSheet(
    maint: MaintenanceSummary,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, String, String) -> Unit,
) {
    val todayDisplay = remember { formatDate(LocalDate.now().toString()) }
    var bal by remember(maint.fundId, maint.fundUpdatedAt) {
        mutableStateOf(maint.currentBalance.toString())
    }
    var dt by remember(maint.fundId, maint.fundUpdatedAt) {
        mutableStateOf(todayDisplay)
    }
    var notes by remember(maint.fundId, maint.fundUpdatedAt) {
        mutableStateOf("")
    }
    var sheetError by remember { mutableStateOf<String?>(null) }
    val parsedBal = bal.toLongOrNull()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật số dư Quỹ bảo trì",
                    style = MaterialTheme.typography.titleLarge,
                    color = BrandPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            ErrorBanner(sheetError) { sheetError = null }

            OutlinedTextField(
                value = bal,
                onValueChange = { bal = it.filter { ch -> ch.isDigit() || ch == '-' }; sheetError = null },
                label = { Text("Số dư hiện tại (${systemCurrencyUnit()}) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (parsedBal != null) {
                Text(
                    text = "= ${formatVnd(parsedBal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
            DateInputField(
                value = dt,
                onValueChange = { dt = it; sheetError = null },
                label = "Ngày cập nhật (${systemDateLabel()}) *",
                sheetTitle = "Ngày cập nhật số dư",
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Ghi chú / Lý do cập nhật") },
                placeholder = { Text("Ví dụ: Đối soát sao kê ngân hàng...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = parsedBal != null && dt.isNotBlank() && !saving,
                    onClick = {
                        val iso = parseDateInputToIso(dt)
                        if (iso.isNullOrBlank()) {
                            sheetError = "Ngày cập nhật không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@Button
                        }
                        parsedBal?.let { onSave(it, iso, notes.trim()) }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (saving) "Đang lưu…" else "Lưu số dư")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaintenanceLimitBottomSheet(
    year: Int,
    existingLimit: MaintenanceLimit?,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit,
) {
    var amt by remember(existingLimit?.id, existingLimit?.updatedAt) {
        mutableStateOf(existingLimit?.annualLimit?.toString() ?: "")
    }
    var notes by remember(existingLimit?.id, existingLimit?.updatedAt) {
        mutableStateOf(existingLimit?.sourceNotes ?: "")
    }
    val parsedAmount = amt.toLongOrNull()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật hạn mức năm $year",
                    style = MaterialTheme.typography.titleLarge,
                    color = BrandPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            OutlinedTextField(
                value = amt,
                onValueChange = { amt = it.filter(Char::isDigit) },
                label = { Text("Hạn mức (${systemCurrencyUnit()}) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (parsedAmount != null) {
                Text(
                    text = "= ${formatVnd(parsedAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Căn cứ / Nghị quyết") },
                placeholder = { Text("Ví dụ: Nghị quyết HNNCC $year...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = parsedAmount != null && !saving,
                    onClick = { parsedAmount?.let { onSave(it, notes.trim()) } },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (saving) "Đang lưu…" else "Lưu hạn mức")
                }
            }
        }
    }
}

private data class HistoryDisplayRow(
    val id: String,
    val title: String,
    val details: List<String>,
    val footer: String,
)

@Composable
private fun MaintenanceBalanceHistoryBottomSheet(
    year: Int,
    history: List<MaintenanceBalanceHistoryEntry>,
    onDismiss: () -> Unit,
) {
    val rows = remember(history) {
        history.map { entry ->
            val changeLabel = when {
                entry.previousBalance != null ->
                    "${formatVnd(entry.previousBalance)} → ${formatVnd(entry.newBalance)}"
                entry.newBalance != 0L ->
                    "Thiết lập: ${formatVnd(entry.newBalance)}"
                else -> "Cập nhật số dư Quỹ bảo trì"
            }
            val details = buildList {
                if (entry.recordedDate.isNotBlank()) add("Ngày áp dụng: ${formatDate(entry.recordedDate)}")
                if (entry.notes.isNotBlank()) add("Ghi chú: ${entry.notes}")
            }
            HistoryDisplayRow(
                id = entry.id,
                title = changeLabel,
                details = details,
                footer = "${entry.actorName.ifBlank { "Ban Quản trị" }} · ${formatDateTime(entry.updatedAt)}",
            )
        }
    }
    MaintenanceHistoryBottomSheet(
        title = "Lịch sử cập nhật số dư · Năm $year",
        emptyText = "Chưa có lịch sử cập nhật số dư trong năm $year.",
        rows = rows,
        onDismiss = onDismiss,
    )
}

@Composable
private fun MaintenanceLimitHistoryBottomSheet(
    year: Int,
    history: List<MaintenanceLimitHistoryEntry>,
    onDismiss: () -> Unit,
) {
    val rows = remember(history) {
        history.map { entry ->
            val changeLabel = when {
                entry.previousLimit != null ->
                    "${formatVnd(entry.previousLimit)} → ${formatVnd(entry.newLimit)}"
                entry.newLimit > 0L ->
                    "Thiết lập: ${formatVnd(entry.newLimit)}"
                else -> "Cập nhật hạn mức"
            }
            val details = buildList {
                if (entry.sourceNotes.isNotBlank()) add("Căn cứ: ${entry.sourceNotes}")
            }
            HistoryDisplayRow(
                id = entry.id,
                title = changeLabel,
                details = details,
                footer = "${entry.actorName.ifBlank { "Ban Quản trị" }} · ${formatDateTime(entry.updatedAt)}",
            )
        }
    }
    MaintenanceHistoryBottomSheet(
        title = "Lịch sử cập nhật hạn mức · Năm $year",
        emptyText = "Chưa có lịch sử cập nhật hạn mức trong năm $year.",
        rows = rows,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaintenanceHistoryBottomSheet(
    title: String,
    emptyText: String,
    rows: List<HistoryDisplayRow>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = BrandPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            if (rows.isEmpty()) {
                Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                    Text(
                        emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                    )
                }
            } else {
                rows.forEach { row ->
                    Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandPrimary,
                            )
                            row.details.forEach { detail ->
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = row.footer,
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaintenanceSpendingDetailBottomSheet(
    sp: MaintenanceSpending,
    canUpdate: Boolean,
    canDelete: Boolean,
    saving: Boolean,
    onAttachments: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isSpent = sp.status == "spent"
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
                Text(sp.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(AppIcons.Close, contentDescription = "Đóng") }
            }
            StatusPill(
                if (isSpent) "Đã chi" else "Dự kiến",
                if (isSpent) BrandErrorContainer else BrandWarningContainer,
                if (isSpent) BrandError else BrandWarning,
            )
            if (sp.purpose.isNotBlank()) {
                Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                    Text(sp.purpose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(12.dp))
                }
            }
            Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinanceDetailRow("Số tiền", formatVnd(sp.amount))
                    FinanceDetailRow("Ngày ghi nhận", formatDate(sp.spendingDate))
                    if (sp.category.isNotBlank()) FinanceDetailRow("Danh mục", sp.category)
                    if (sp.vendor.isNotBlank()) FinanceDetailRow("Nhà cung cấp", sp.vendor)
                    if (sp.notes.isNotBlank()) FinanceDetailRow("Ghi chú", sp.notes)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onAttachments, modifier = Modifier.weight(1f)) { Text("Chứng từ") }
                if (canUpdate) {
                    Button(enabled = !saving, onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Cập nhật") }
                }
                if (canDelete) {
                    TextButton(enabled = !saving, onClick = onDelete) { Text("Xóa", color = BrandError) }
                }
            }
        }
    }
}

@Composable
private fun FinanceDetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText, modifier = Modifier.padding(end = 12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OpeningBalanceDialog(
    title: String,
    initialBalance: Long,
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit,
) {
    var bal by remember { mutableStateOf(initialBalance.toString()) }
    var dt by remember { mutableStateOf(formatDate(initialDate.ifBlank { LocalDate.now().toString() })) }
    var dateError by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ErrorBanner(dateError) { dateError = null }
                OutlinedTextField(
                    value = bal,
                    onValueChange = { bal = it.filter { ch -> ch.isDigit() || ch == '-' } },
                    label = { Text("Số tiền (${systemCurrencyUnit()})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                DateInputField(
                    value = dt,
                    onValueChange = { dt = it; dateError = null },
                    label = "Ngày ghi nhận (${systemDateLabel()})",
                    sheetTitle = "Ngày ghi nhận",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = bal.toLongOrNull() != null && dt.isNotBlank(),
                onClick = {
                    val iso = parseDateInputToIso(dt)
                    if (iso.isNullOrBlank()) {
                        dateError = "Ngày ghi nhận không hợp lệ. Định dạng: ${systemDateLabel()}."
                        return@Button
                    }
                    onSave(bal.toLong(), iso)
                },
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

/**
 * Màn hình mới: Thêm hoặc cập nhật giao dịch Quỹ Hoạt động / Quỹ Ban quản trị.
 * Khi thêm mới: ẩn Trạng thái và mặc định Chờ duyệt ("pending").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FundTransactionFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    fixedFund: FundItem,
    existing: FundTransaction? = null,
    onBack: () -> Unit,
) {
    val isEdit = existing != null
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()

    var txType by remember(existing?.id) { mutableStateOf(existing?.transactionType ?: "expense") }
    var status by remember(existing?.id) { mutableStateOf(existing?.status?.ifBlank { "pending" } ?: "pending") }
    var amount by remember(existing?.id) { mutableStateOf(existing?.amount?.toString() ?: "") }
    var sourceOrPurpose by remember(existing?.id) { mutableStateOf(existing?.sourceOrPurpose ?: "") }
    var counterparty by remember(existing?.id) { mutableStateOf(existing?.counterparty ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "") }
    var txDate by remember(existing?.id) { mutableStateOf(formatDate(existing?.transactionDate ?: LocalDate.now().toString())) }
    var desc by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }

    var existingTransactions by remember(wsId) { mutableStateOf<List<FundTransaction>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        runCatching { viewModel.runAuthed { t, a -> a.transactions(t, wsId) } }
            .onSuccess { existingTransactions = it }
    }

    val categorySuggestions = remember(uiState.catalogs, existingTransactions, txType) {
        val kind = if (txType == "income") "finance_income_category" else "finance_expense_category"
        val builtin = if (txType == "income") {
            listOf("Phí quản lý / Đóng góp")
        } else {
            listOf("Sửa chữa kỹ thuật", "Vệ sinh & Cảnh quan", "Phụ cấp & Hoạt động BQT")
        }
        val fromCatalog = uiState.catalogs
            .filter { it.catalogKind == kind && it.active }
            .map { it.name }
        val fromHistory = existingTransactions
            .filter { it.transactionType == txType }
            .map { it.category }
        (builtin + fromCatalog + fromHistory)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(
            title = if (isEdit) "Cập nhật giao dịch" else "Thêm giao dịch · ${fundKindLabel(fixedFund.kind)}",
            onBack = onBack,
        )
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())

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
                    if (!isEdit) {
                        Text("Loại giao dịch:", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = txType == "expense", onClick = { txType = "expense" }, label = { Text("Khoản Chi") })
                            FilterChip(selected = txType == "income", onClick = { txType = "income" }, label = { Text("Khoản Thu") })
                        }
                    }

                    if (isEdit) {
                        Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = status == "completed", onClick = { status = "completed" }, label = { Text("Hoàn tất") })
                            FilterChip(selected = status == "pending", onClick = { status = "pending" }, label = { Text("Chờ duyệt") })
                            FilterChip(selected = status == "cancelled", onClick = { status = "cancelled" }, label = { Text("Đã hủy") })
                        }
                    }

                    OutlinedTextField(
                        value = sourceOrPurpose,
                        onValueChange = { sourceOrPurpose = it; error = null },
                        label = { Text("Nội dung thu / chi *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = counterparty,
                        onValueChange = { counterparty = it },
                        label = { Text("Gửi đến/Nhận từ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit); error = null },
                        label = { Text("Số tiền (${systemCurrencyUnit()}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DateInputField(
                        value = txDate,
                        onValueChange = { txDate = it; error = null },
                        label = "Ngày (${systemDateLabel()}) *",
                        sheetTitle = "Ngày giao dịch",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AutocompleteTextField(
                        value = category,
                        onValueChange = { category = it },
                        suggestions = categorySuggestions,
                        label = "Danh mục",
                        placeholder = "Nhập ký tự để xem gợi ý hoặc nhập mới...",
                        newItemPrefix = "Danh mục mới",
                        clearContentDescription = "Xóa danh mục",
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Chi tiết giao dịch") },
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
                    enabled = !saving && (amount.toLongOrNull() ?: 0L) > 0L && sourceOrPurpose.isNotBlank() && txDate.isNotBlank(),
                    onClick = {
                        val isoDate = parseDateInputToIso(txDate)
                        if (isoDate.isNullOrBlank()) {
                            error = "Ngày giao dịch không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@Button
                        }
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val editingRecord = existing
                                val payload = JSONObject()
                                    .put("amount", amount.toLong())
                                    .put("source_or_purpose", sourceOrPurpose.trim())
                                    .put("counterparty", counterparty.trim().ifBlank { JSONObject.NULL })
                                    .put("status", if (isEdit) status else "pending")
                                    .put("transaction_date", isoDate)
                                    .put("category", category.trim().ifBlank { JSONObject.NULL })
                                    .put("description", desc.trim().ifBlank { JSONObject.NULL })
                                if (editingRecord == null) {
                                    payload.put("fund_id", fixedFund.id).put("transaction_type", txType)
                                    viewModel.runAuthed { t, a -> a.createTransaction(t, wsId, payload) }
                                    viewModel.postNotice("Đã thêm giao dịch cho ${fundKindLabel(fixedFund.kind)}.")
                                } else {
                                    viewModel.runAuthed { t, a ->
                                        a.updateTransaction(t, wsId, editingRecord.id, editingRecord.updatedAt, payload)
                                    }
                                    viewModel.postNotice("Đã cập nhật giao dịch.")
                                }
                                onBack()
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu giao dịch."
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
                            else -> "Thêm giao dịch"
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
 * Màn hình mới: Thêm hoặc cập nhật khoản chi Quỹ bảo trì.
 */
@Composable
fun MaintenanceSpendingFormScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    year: Int,
    existing: MaintenanceSpending? = null,
    onBack: () -> Unit,
) {
    val isEdit = existing != null
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val defaultDate = "$year-${LocalDate.now().monthValue.toString().padStart(2, '0')}-${LocalDate.now().dayOfMonth.toString().padStart(2, '0')}"

    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var amount by remember(existing?.id) { mutableStateOf(existing?.amount?.toString() ?: "") }
    var date by remember(existing?.id) { mutableStateOf(formatDate(existing?.spendingDate ?: defaultDate)) }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "spent") }
    var vendor by remember(existing?.id) { mutableStateOf(existing?.vendor ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "") }
    var purpose by remember(existing?.id) { mutableStateOf(existing?.purpose ?: "") }

    var existingSpendings by remember(wsId) { mutableStateOf<List<MaintenanceSpending>>(emptyList()) }
    var maintenanceVendors by remember(wsId) { mutableStateOf<List<String>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        coroutineScope {
            val spDef = async { runCatching { viewModel.runAuthed { t, a -> a.maintenanceSpending(t, wsId) } }.getOrDefault(emptyList()) }
            val mDef = async { runCatching { viewModel.runAuthed { t, a -> a.maintenanceRecords(t, wsId) } }.getOrDefault(emptyList()) }
            existingSpendings = spDef.await()
            maintenanceVendors = mDef.await().map { it.vendor }
        }
    }

    val vendorSuggestions = remember(existingSpendings, maintenanceVendors) {
        (existingSpendings.map { it.vendor } + maintenanceVendors)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    val categorySuggestions = remember(uiState.catalogs, existingSpendings) {
        val fromCatalog = uiState.catalogs
            .filter { it.catalogKind == "maintenance_category" && it.active }
            .map { it.name }
        val builtin = listOf("Bảo trì định kỳ", "Sửa chữa lớn", "Thay thế thiết bị")
        val fromHistory = existingSpendings.map { it.category }
        (fromCatalog + builtin + fromHistory)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(
            title = if (isEdit) "Cập nhật khoản chi bảo trì" else "Thêm khoản chi Quỹ bảo trì",
            onBack = onBack,
        )
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())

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
                    Text("Trạng thái:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = status == "spent", onClick = { status = "spent" }, label = { Text("Đã chi") })
                        FilterChip(selected = status == "planned", onClick = { status = "planned" }, label = { Text("Dự kiến") })
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text("Nội dung chi *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit); error = null },
                        label = { Text("Số tiền (${systemCurrencyUnit()}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DateInputField(
                        value = date,
                        onValueChange = { date = it; error = null },
                        label = "Ngày (${systemDateLabel()}) *",
                        sheetTitle = "Ngày chi",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AutocompleteTextField(
                        value = vendor,
                        onValueChange = { vendor = it },
                        suggestions = vendorSuggestions,
                        label = "Nhà cung cấp",
                        placeholder = "Nhập ký tự để xem gợi ý hoặc nhập mới...",
                        newItemPrefix = "Nhà cung cấp mới",
                        clearContentDescription = "Xóa nhà cung cấp",
                    )
                    AutocompleteTextField(
                        value = category,
                        onValueChange = { category = it },
                        suggestions = categorySuggestions,
                        label = "Danh mục",
                        placeholder = "Nhập ký tự để xem gợi ý hoặc nhập mới...",
                        newItemPrefix = "Danh mục mới",
                        clearContentDescription = "Xóa danh mục",
                    )
                    OutlinedTextField(
                        value = purpose,
                        onValueChange = { purpose = it },
                        label = { Text("Chi tiết hạng mục") },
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
                    enabled = !saving && title.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0L && date.isNotBlank(),
                    onClick = {
                        val isoDate = parseDateInputToIso(date)
                        if (isoDate.isNullOrBlank()) {
                            error = "Ngày ghi nhận không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@Button
                        }
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                val editingRecord = existing
                                val payload = JSONObject()
                                    .put("title", title.trim())
                                    .put("amount", amount.toLong())
                                    .put("spending_date", isoDate)
                                    .put("status", status)
                                    .put("vendor", vendor.trim().ifBlank { JSONObject.NULL })
                                    .put("category", category.trim().ifBlank { JSONObject.NULL })
                                    .put("purpose", purpose.trim().ifBlank { JSONObject.NULL })
                                if (editingRecord == null) {
                                    viewModel.runAuthed { t, a -> a.createMaintenanceSpending(t, wsId, payload) }
                                    viewModel.postNotice("Đã thêm khoản chi Quỹ bảo trì.")
                                } else {
                                    viewModel.runAuthed { t, a ->
                                        a.updateMaintenanceSpending(t, wsId, editingRecord.id, editingRecord.updatedAt, payload)
                                    }
                                    viewModel.postNotice("Đã cập nhật khoản chi bảo trì.")
                                }
                                onBack()
                            } catch (e: Exception) {
                                error = e.message ?: "Không thể lưu khoản chi."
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
                            else -> "Thêm khoản chi"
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
 * Màn hình mới (mở từ CTA "Xem thêm" trong Quỹ bảo trì): Toàn bộ danh sách khoản chi,
 * hỗ trợ tìm kiếm và lọc theo năm, trạng thái, khoảng thời gian.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MaintenanceSpendingListScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    year: Int,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val wsId = uiState.workspaceId
    val canCreate = viewModel.can("finance", "create")
    val canUpdate = viewModel.can("finance", "update")
    val canDelete = viewModel.can("finance", "delete")
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var spendingList by remember(wsId) { mutableStateOf<List<MaintenanceSpending>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedYear by remember(year) { mutableStateOf<Int?>(year) }
    var statusFilter by remember { mutableStateOf("") }
    var customStartDate by remember { mutableStateOf("") }
    var customEndDate by remember { mutableStateOf("") }
    var showFilterSheet by remember { mutableStateOf(false) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var detailSpending by remember { mutableStateOf<MaintenanceSpending?>(null) }
    var deleteTarget by remember { mutableStateOf<MaintenanceSpending?>(null) }

    LaunchedEffect(uiState.transientNotice) {
        val notice = uiState.transientNotice
        if (!notice.isNullOrBlank()) {
            info = notice
            viewModel.clearNotice()
            reloadKey += 1
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            spendingList = viewModel.runAuthed { t, a -> a.maintenanceSpending(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách khoản chi."
        } finally {
            loading = false
        }
    }

    val availableYears = remember(spendingList, year) {
        (spendingList.mapNotNull { it.spendingDate.take(4).toIntOrNull() } + listOf(year))
            .distinct()
            .sortedDescending()
    }

    val activeFilterCount = remember(selectedYear, statusFilter, customStartDate, customEndDate) {
        var count = 0
        if (selectedYear != null) count++
        if (statusFilter.isNotBlank()) count++
        if (customStartDate.isNotBlank() || customEndDate.isNotBlank()) count++
        count
    }

    val filteredSpending = remember(spendingList, searchQuery, selectedYear, statusFilter, customStartDate, customEndDate) {
        val q = searchQuery.trim().lowercase()
        spendingList
            .filter { sp ->
                val matchesYear = selectedYear == null || sp.spendingDate.startsWith("${selectedYear}-")
                val matchesStatus = statusFilter.isBlank() || sp.status == statusFilter
                val matchesStart = customStartDate.isBlank() || sp.spendingDate >= customStartDate
                val matchesEnd = customEndDate.isBlank() || sp.spendingDate <= customEndDate
                val matchesQuery = q.isBlank() ||
                    sp.title.lowercase().contains(q) ||
                    sp.vendor.lowercase().contains(q) ||
                    sp.category.lowercase().contains(q) ||
                    sp.purpose.lowercase().contains(q) ||
                    sp.notes.lowercase().contains(q)
                matchesYear && matchesStatus && matchesStart && matchesEnd && matchesQuery
            }
            .sortedWith(compareByDescending<MaintenanceSpending> { it.spendingDate }.thenByDescending { it.updatedAt })
    }

    Column(Modifier.fillMaxSize()) {
        FinanceTopBar(
            title = "Danh sách khoản chi",
            onBack = onBack,
            actions = {
                if (canCreate) {
                    Button(
                        onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceSpendingCreate(selectedYear ?: year)) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Khoản chi")
                    }
                }
            },
        )
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = BrandMutedText) },
                            placeholder = {
                                Text(
                                    "Tìm nội dung, nhà cung cấp...",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(AppIcons.Close, contentDescription = "Xóa tìm kiếm")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (activeFilterCount > 0) BrandPrimaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (activeFilterCount > 0) BrandPrimary else BrandSurfaceVariant,
                            ),
                        ) {
                            FilterIconButtonWithBadge(
                                activeCount = activeFilterCount,
                                contentDescription = "Lọc khoản chi",
                                modifier = Modifier.size(52.dp),
                                onClick = { showFilterSheet = true },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = statusFilter.isBlank(),
                            onClick = { statusFilter = "" },
                            label = { Text("Tất cả") },
                        )
                        FilterChip(
                            selected = statusFilter == "spent",
                            onClick = { statusFilter = if (statusFilter == "spent") "" else "spent" },
                            label = { Text("Đã chi") },
                        )
                        FilterChip(
                            selected = statusFilter == "planned",
                            onClick = { statusFilter = if (statusFilter == "planned") "" else "planned" },
                            label = { Text("Dự kiến") },
                        )
                    }

                    val filterParts = buildList {
                        if (selectedYear != null) add("Năm $selectedYear")
                        if (customStartDate.isNotBlank() || customEndDate.isNotBlank()) {
                            add("${formatDate(customStartDate, fallback = "...")} - ${formatDate(customEndDate, fallback = "...")}")
                        }
                    }
                    if (filterParts.isNotEmpty()) {
                        Surface(color = BrandPrimaryContainer, shape = RoundedCornerShape(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${filterParts.joinToString(" · ")} (${filteredSpending.size})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandPrimary,
                                    fontWeight = FontWeight.Medium,
                                )
                                TextButton(
                                    onClick = {
                                        selectedYear = null
                                        statusFilter = ""
                                        customStartDate = ""
                                        customEndDate = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Xem tất cả")
                                }
                            }
                        }
                    }
                }
            }

            if (filteredSpending.isEmpty() && !loading) {
                item {
                    EmptyStateCard(
                        "Không tìm thấy khoản chi phù hợp",
                        "Thử thay đổi từ khóa tìm kiếm hoặc điều kiện lọc.",
                    )
                }
            } else {
                items(filteredSpending, key = { it.id }) { sp ->
                    MaintenanceSpendingRowCard(
                        sp = sp,
                        onDetail = { detailSpending = sp },
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showFilterSheet) {
        MaintenanceSpendingFilterSheet(
            availableYears = availableYears,
            initialYear = selectedYear,
            initialStatus = statusFilter,
            initialStartIso = customStartDate,
            initialEndIso = customEndDate,
            onDismiss = { showFilterSheet = false },
            onReset = {
                selectedYear = year
                statusFilter = ""
                customStartDate = ""
                customEndDate = ""
                showFilterSheet = false
            },
            onApply = { yr, st, startIso, endIso ->
                selectedYear = yr
                statusFilter = st
                customStartDate = startIso
                customEndDate = endIso
                showFilterSheet = false
            },
        )
    }

    detailSpending?.let { sp ->
        MaintenanceSpendingDetailBottomSheet(
            sp = sp,
            canUpdate = canUpdate,
            canDelete = canDelete,
            saving = saving,
            onAttachments = {
                detailSpending = null
                viewModel.openOverlay(OverlayDestination.Attachments("maintenance_spending", sp.id, sp.title))
            },
            onEdit = {
                detailSpending = null
                viewModel.openOverlay(OverlayDestination.MaintenanceSpendingEdit(year, sp))
            },
            onDelete = {
                detailSpending = null
                deleteTarget = sp
            },
            onDismiss = { detailSpending = null },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa khoản chi bảo trì?",
            message = "Xóa mềm \"${target.title}\" (${formatVnd(target.amount)}) khỏi Quỹ bảo trì.",
            confirmText = "Xóa",
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    saving = true; error = null
                    try {
                        viewModel.runAuthed { t, a -> a.deleteMaintenanceSpending(t, wsId, target.id, target.updatedAt) }
                        info = "Đã xóa mềm khoản chi bảo trì."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể xóa khoản chi."
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MaintenanceSpendingFilterSheet(
    availableYears: List<Int>,
    initialYear: Int?,
    initialStatus: String,
    initialStartIso: String,
    initialEndIso: String,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onApply: (Int?, String, String, String) -> Unit,
) {
    var yr by remember { mutableStateOf(initialYear) }
    var st by remember { mutableStateOf(initialStatus) }
    var startInput by remember { mutableStateOf(formatDate(initialStartIso)) }
    var endInput by remember { mutableStateOf(formatDate(initialEndIso)) }
    var rangeError by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Lọc khoản chi Quỹ bảo trì", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            ErrorBanner(rangeError) { rangeError = null }

            Text("Năm", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = yr == null,
                    onClick = { yr = null },
                    label = { Text("Tất cả") },
                )
                availableYears.forEach { y ->
                    FilterChip(
                        selected = yr == y,
                        onClick = { yr = y },
                        label = { Text("Năm $y") },
                    )
                }
            }

            Text("Trạng thái", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = st.isBlank(), onClick = { st = "" }, label = { Text("Tất cả") })
                FilterChip(selected = st == "spent", onClick = { st = "spent" }, label = { Text("Đã chi") })
                FilterChip(selected = st == "planned", onClick = { st = "planned" }, label = { Text("Dự kiến") })
            }

            Text("Khoảng ngày (tùy chọn)", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateInputField(
                    value = startInput,
                    onValueChange = { startInput = it; rangeError = null },
                    label = "Từ (${systemDateLabel()})",
                    sheetTitle = "Từ ngày",
                    modifier = Modifier.weight(1f),
                )
                DateInputField(
                    value = endInput,
                    onValueChange = { endInput = it; rangeError = null },
                    label = "Đến (${systemDateLabel()})",
                    sheetTitle = "Đến ngày",
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Đặt lại")
                }
                Button(
                    onClick = {
                        val isoStart = if (startInput.isBlank()) "" else parseDateInputToIso(startInput)
                        val isoEnd = if (endInput.isBlank()) "" else parseDateInputToIso(endInput)
                        if (isoStart == null || isoEnd == null) {
                            rangeError = "Ngày không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@Button
                        }
                        if (isoStart.isNotBlank() && isoEnd.isNotBlank() && isoStart > isoEnd) {
                            rangeError = "Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc."
                            return@Button
                        }
                        onApply(yr, st, isoStart, isoEnd)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Áp dụng")
                }
            }
        }
    }
}
