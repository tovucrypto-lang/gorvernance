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
import com.buildinggovernance.app.ui.designsystem.components.*
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.tokens.tabular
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
        if (loading) {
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
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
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

            BqtSubtleBox {
                Text(
                    "Ghi chú: Số liệu tài chính do thành viên ghi nhận trong workspace; nhấn vào từng quỹ để xem biểu đồ chi tiết và lịch sử.",
                    style = BqtTheme.typography.bodySm,
                    color = BqtTheme.colors.text.secondary,
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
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
    val colors = BqtTheme.colors
    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenDetail,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
            FundCardHeader(
                title = "Quỹ Hoạt động",
                subtitle = "Thu phí quản lý & chi vận hành định kỳ",
                iconBg = colors.brand.primarySubtle,
                iconTint = colors.brand.primary,
                onClick = onOpenDetail,
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Số dư hiện tại", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
                Text(
                    text = formatVnd(fund?.currentBalance ?: 0L),
                    style = BqtTheme.typography.headingPage.tabular(),
                    color = if ((fund?.currentBalance ?: 0L) < 0L) colors.status.danger.onSubtle else colors.brand.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                MetricSummaryBox(
                    label = "Tổng thu",
                    value = formatVnd(fund?.totalIncome ?: 0L),
                    valueColor = colors.status.success.onSubtle,
                    bgColor = colors.status.success.subtle,
                    borderColor = colors.status.success.border,
                    modifier = Modifier.weight(1f),
                )
                MetricSummaryBox(
                    label = "Tổng chi",
                    value = formatVnd(fund?.totalExpense ?: 0L),
                    valueColor = colors.status.danger.onSubtle,
                    bgColor = colors.status.danger.subtle,
                    borderColor = colors.status.danger.border,
                    modifier = Modifier.weight(1f),
                )
            }

            LatestTransactionBox(latest = fund?.latestTransaction)

            if (canCreate) {
                BqtSecondaryButton(
                    text = "Thêm giao dịch",
                    leadingIcon = AppIcons.Add,
                    onClick = onAddTransaction,
                    fullWidth = true,
                )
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
    val colors = BqtTheme.colors
    val limit = maintenance?.annualLimit ?: 0L
    val spent = maintenance?.actualSpent ?: 0L
    val remaining = maintenance?.remainingLimit ?: (limit - spent)
    val usagePct = maintenance?.usagePercent ?: calcPercent(spent, limit)
    val spentColor = if (remaining < 0L) colors.status.danger.solid else colors.chart.expense
    val spentTextColor = if (remaining < 0L) colors.status.danger.onSubtle else colors.chart.expense
    val remainColor = if (remaining < 0L) colors.status.danger.solid else colors.chart.fundPrimary
    val remainTextColor = if (remaining < 0L) colors.status.danger.onSubtle else colors.brand.primary
    val slices = buildList {
        if (spent > 0L) add(DonutSlice("Đã chi", spent, spentColor))
        if (remaining > 0L) add(DonutSlice("Còn lại", remaining, colors.chart.fundPrimary))
    }

    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenDetail,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
            FundCardHeader(
                title = "Quỹ bảo trì",
                subtitle = "Kế hoạch chi năm $year",
                iconBg = colors.chart.expense.copy(alpha = 0.12f),
                iconTint = colors.chart.expense,
                onClick = onOpenDetail,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FinanceDonutChart(
                    slices = slices,
                    centerTopText = formatPercentVi(usagePct),
                    centerBottomText = "Đã chi",
                    size = 108.dp,
                    strokeWidth = 16.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    MaintenanceLegendMetric(
                        dotColor = colors.text.tertiary,
                        label = "Hạn mức kế hoạch năm",
                        value = formatVnd(limit),
                        valueColor = colors.text.primary,
                    )
                    MaintenanceLegendMetric(
                        dotColor = spentColor,
                        label = "Đã chi (${formatPercentVi(usagePct)})",
                        value = formatVnd(spent),
                        valueColor = spentTextColor,
                    )
                    MaintenanceLegendMetric(
                        dotColor = remainColor,
                        label = "Còn lại",
                        value = formatVnd(remaining),
                        valueColor = remainTextColor,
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
    val colors = BqtTheme.colors
    val balance = fund?.currentBalance ?: 0L
    val spent = fund?.totalExpense ?: 0L
    val pending = fund?.pendingExpense ?: 0L
    val remaining = balance - pending
    val totalPool = ((fund?.openingBalance ?: 0L) + (fund?.totalIncome ?: 0L)).coerceAtLeast(spent + balance)
    val spentPct = calcPercent(spent, totalPool)
    val progressRatio = if (totalPool > 0L) (spent.toFloat() / totalPool.toFloat()).coerceIn(0f, 1f) else 0f
    val progressColor = if (spentPct >= 90.0) colors.status.danger.solid else colors.chart.expense
    val progressTextColor = if (spentPct >= 90.0) colors.status.danger.onSubtle else colors.chart.expense

    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenDetail,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
            FundCardHeader(
                title = "Quỹ Ban quản trị",
                subtitle = "Ngân sách hoạt động & phụ cấp BQT",
                iconBg = colors.status.warning.subtle,
                iconTint = colors.status.warning.onSubtle,
                onClick = onOpenDetail,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Số dư hiện tại", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
                    Text(
                        text = formatVnd(balance),
                        style = BqtTheme.typography.headingPage.tabular(),
                        color = if (balance < 0L) colors.status.danger.onSubtle else colors.brand.primary,
                    )
                }
                Text(
                    text = "Đã chi ${formatPercentVi(spentPct)}",
                    style = BqtTheme.typography.labelBadge.tabular(),
                    color = progressTextColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Thanh progress thống kê đã chi vs còn lại
            Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(BqtTheme.radius.fullShape)
                        .background(colors.chart.track),
                ) {
                    if (progressRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressRatio)
                                .clip(BqtTheme.radius.fullShape)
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
                            style = BqtTheme.typography.bodySm,
                            color = colors.text.secondary,
                        )
                        Text(
                            formatVnd(spent),
                            style = BqtTheme.typography.bodyMd.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = progressTextColor,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            if (pending > 0L) "Còn lại (sau chờ duyệt)" else "Còn lại",
                            style = BqtTheme.typography.bodySm,
                            color = colors.text.secondary,
                        )
                        Text(
                            formatVnd(remaining),
                            style = BqtTheme.typography.bodyMd.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = if (remaining < 0L) colors.status.danger.onSubtle else colors.brand.primary,
                        )
                    }
                }
            }

            LatestTransactionBox(latest = fund?.latestTransaction)

            if (canCreate) {
                BqtSecondaryButton(
                    text = "Thêm giao dịch",
                    leadingIcon = AppIcons.Add,
                    onClick = onAddTransaction,
                    fullWidth = true,
                )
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
                    BqtSmallActionButton(
                        text = "CSV",
                        onClick = { exportPicker.launch("giao-dich-$fundKind.csv") },
                        tone = BqtTone.Neutral,
                    )
                }
                if (canCreate && fund != null) {
                    if (canExport) Spacer(Modifier.width(BqtTheme.spacing.space2))
                    BqtSmallActionButton(
                        text = "+ Giao dịch",
                        onClick = { viewModel.openOverlay(OverlayDestination.FundTransactionCreate(fund)) },
                        tone = BqtTone.Brand,
                    )
                }
            },
        )
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isSearchMode) Modifier.imePadding() else Modifier),
            contentPadding = PaddingValues(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            // Biểu đồ tròn thống kê Số dư hiện tại, Tổng chi, Còn lại (ẩn tạm khi đang mở chế độ tìm kiếm để nhường không gian)
            if (!isSearchMode) {
                item {
                    val colors = BqtTheme.colors
                    val balance = fund?.currentBalance ?: 0L
                    val totalExpense = fund?.totalExpense ?: 0L
                    val pendingExpense = fund?.pendingExpense ?: 0L
                    val remaining = balance - pendingExpense
                    val totalPool = ((fund?.openingBalance ?: 0L) + (fund?.totalIncome ?: 0L)).coerceAtLeast(totalExpense + balance)
                    val expensePct = calcPercent(totalExpense, totalPool)
                    val remainPct = calcPercent(remaining.coerceAtLeast(0L), totalPool)
                    val slices = buildList {
                        if (totalExpense > 0L) add(DonutSlice("Tổng chi", totalExpense, colors.chart.expense))
                        if (pendingExpense > 0L) add(DonutSlice("Chờ duyệt", pendingExpense, colors.status.warning.solid))
                        if (remaining > 0L) add(DonutSlice("Còn lại", remaining, colors.chart.fundPrimary))
                    }

                    BqtCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FinanceDonutChart(
                                    slices = slices,
                                    centerTopText = formatPercentVi(remainPct),
                                    centerBottomText = "Còn lại",
                                    size = 114.dp,
                                    strokeWidth = 17.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                                    MaintenanceLegendMetric(
                                        dotColor = colors.chart.fundPrimary,
                                        label = "Số dư hiện tại",
                                        value = formatVnd(balance),
                                        valueColor = if (balance < 0L) colors.status.danger.onSubtle else colors.brand.primary,
                                    )
                                    MaintenanceLegendMetric(
                                        dotColor = colors.chart.expense,
                                        label = "Tổng chi (${formatPercentVi(expensePct)})",
                                        value = formatVnd(totalExpense),
                                        valueColor = colors.chart.expense,
                                    )
                                    MaintenanceLegendMetric(
                                        dotColor = if (remaining < 0L) colors.status.danger.solid else colors.chart.income,
                                        label = if (pendingExpense > 0L) "Còn lại khả dụng" else "Còn lại",
                                        value = formatVnd(remaining),
                                        valueColor = if (remaining < 0L) colors.status.danger.onSubtle else colors.status.success.onSubtle,
                                    )
                                }
                            }

                            BqtDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Đầu kỳ (${formatDate(fund?.openingBalanceDate.orEmpty())}): ${formatVnd(fund?.openingBalance ?: 0L)}",
                                        style = BqtTheme.typography.bodySm.tabular(),
                                        color = colors.text.secondary,
                                    )
                                    Text(
                                        "Tổng thu trong kỳ: ${formatVnd(fund?.totalIncome ?: 0L)}" +
                                            (if (pendingExpense > 0L) " · Chờ duyệt: ${formatVnd(pendingExpense)}" else ""),
                                        style = BqtTheme.typography.bodySm.tabular(),
                                        color = colors.text.secondary,
                                    )
                                }
                                if (canUpdate && fund != null) {
                                    Spacer(Modifier.width(BqtTheme.spacing.space2))
                                    BqtSmallActionButton(
                                        text = "Sửa đầu kỳ",
                                        onClick = { showOpeningDialog = true },
                                        tone = BqtTone.Brand,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tiêu đề + Tìm kiếm & Lọc nằm trong Lịch sử giao dịch
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                ) {
                    Text(
                        "Lịch sử giao dịch thu chi (${filteredTransactions.size})",
                        style = BqtTheme.typography.titleCard,
                        color = BqtTheme.colors.text.primary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        BqtTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "",
                            placeholder = "Tìm người nhận, nội dung...",
                            leadingIcon = {
                                Icon(AppIcons.Search, contentDescription = null, tint = BqtTheme.colors.text.tertiary)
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
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        isSearchMode = true
                                    }
                                },
                        )
                        Surface(
                            shape = BqtTheme.radius.mdShape,
                            color = if (filterCriteria.activeCount > 0) BqtTheme.colors.brand.primarySubtle else BqtTheme.colors.surface.surface,
                            border = BorderStroke(
                                BqtTheme.strokes.card,
                                if (filterCriteria.activeCount > 0) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                            ),
                        ) {
                            FilterIconButtonWithBadge(
                                activeCount = filterCriteria.activeCount,
                                contentDescription = "Lọc giao dịch",
                                modifier = Modifier.size(BqtTheme.sizes.inputHeight),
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
                                contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2),
                            ) {
                                Text("Đóng", style = BqtTheme.typography.labelBtn, color = BqtTheme.colors.brand.primary)
                            }
                        }
                    }

                    if (filterCriteria.activeCount > 0) {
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
                                    onClick = { filterCriteria = FundFilterCriteria() },
                                    contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 0.dp),
                                ) {
                                    Text("Xóa lọc", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.brand.primary)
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
                            style = BqtTheme.typography.titleCard,
                            color = BqtTheme.colors.text.primary,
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
                            "Chưa có lịch sử tìm kiếm. Nhập tên người nhận/gửi hoặc nội dung giao dịch để tra cứu.",
                            style = BqtTheme.typography.bodySm,
                            color = BqtTheme.colors.text.secondary,
                        )
                    }
                } else {
                    items(searchHistory, key = { "tx_hist_$it" }) { term ->
                        BqtCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                searchQuery = term
                                searchHistory = saveScopedSearchHistoryTerm(
                                    context,
                                    FINANCE_SEARCH_HISTORY_PREFS,
                                    historyKey,
                                    term,
                                )
                            },
                            contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space3, vertical = BqtTheme.spacing.space3),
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
                                        searchHistory = removeScopedSearchHistoryTerm(
                                            context,
                                            FINANCE_SEARCH_HISTORY_PREFS,
                                            historyKey,
                                            term,
                                        )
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

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tiêu chí lọc giao dịch", style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            ErrorBanner(rangeError) { rangeError = null }

            Text("Thời gian", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                TimeFilterPreset.entries.forEach { preset ->
                    BqtFilterChip(
                        selected = draft.timePreset == preset,
                        onClick = {
                            draft = draft.copy(timePreset = preset)
                            rangeError = null
                        },
                        label = preset.label,
                    )
                }
            }

            if (draft.timePreset == TimeFilterPreset.Custom) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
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

            Text("Loại giao dịch", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                BqtFilterChip(
                    selected = draft.transactionType == null,
                    onClick = { draft = draft.copy(transactionType = null) },
                    label = "Tất cả",
                )
                BqtFilterChip(
                    selected = draft.transactionType == "income",
                    onClick = { draft = draft.copy(transactionType = if (draft.transactionType == "income") null else "income") },
                    label = "Chỉ Thu",
                )
                BqtFilterChip(
                    selected = draft.transactionType == "expense",
                    onClick = { draft = draft.copy(transactionType = if (draft.transactionType == "expense") null else "expense") },
                    label = "Chỉ Chi",
                )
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
                    onClick = {
                        if (draft.timePreset == TimeFilterPreset.Custom) {
                            val isoStart = parseDateInputToIso(startInput)
                            val isoEnd = parseDateInputToIso(endInput)
                            if (isoStart.isNullOrBlank() || isoEnd.isNullOrBlank()) {
                                rangeError = "Ngày không hợp lệ. Định dạng: ${systemDateLabel()}."
                                return@BqtPrimaryButton
                            }
                            if (isoStart > isoEnd) {
                                rangeError = "Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc."
                                return@BqtPrimaryButton
                            }
                            onApply(draft.copy(customStartDate = isoStart, customEndDate = isoEnd))
                        } else {
                            onApply(draft)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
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
                    BqtSmallActionButton(
                        text = "CSV",
                        leadingIcon = AppIcons.Export,
                        onClick = { exportPicker.launch("chi-bao-tri-$year.csv") },
                        tone = BqtTone.Neutral,
                    )
                }
                if (canCreate) {
                    if (canExport) Spacer(Modifier.width(BqtTheme.spacing.space2))
                    BqtSmallActionButton(
                        text = "+ Khoản chi",
                        onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceSpendingCreate(year)) },
                        tone = BqtTone.Brand,
                    )
                }
            },
        )
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            // Thông tin Số dư hiện tại
            item {
                val colors = BqtTheme.colors
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Số dư hiện tại", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
                                Text(
                                    formatVnd(maint?.currentBalance ?: 0L),
                                    style = BqtTheme.typography.headingPage.tabular(),
                                    color = if ((maint?.currentBalance ?: 0L) < 0L) colors.status.danger.onSubtle else colors.brand.primary,
                                )
                                Text(
                                    "Ngày cập nhật: ${formatDate(maint?.openingBalanceDate.orEmpty(), fallback = "Chưa cập nhật")}",
                                    style = BqtTheme.typography.bodySm.tabular(),
                                    color = colors.text.secondary,
                                )
                            }
                            if (canUpdate && !maint?.fundId.isNullOrBlank()) {
                                Surface(
                                    color = colors.brand.primarySubtle,
                                    shape = BqtTheme.radius.mdShape,
                                    border = BorderStroke(BqtTheme.strokes.card, colors.brand.primary.copy(alpha = 0.25f)),
                                ) {
                                    IconButton(
                                        enabled = !saving,
                                        onClick = { showFundBalanceSheet = true },
                                        modifier = Modifier.bqtMinTouchTarget(),
                                    ) {
                                        Icon(AppIcons.Edit, contentDescription = "Cập nhật số dư", tint = colors.brand.primary)
                                    }
                                }
                            }
                        }

                        BqtDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(BqtTheme.radius.smShape)
                                .clickable { showBalanceHistorySheet = true }
                                .padding(vertical = BqtTheme.spacing.space1),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lịch sử cập nhật (${yearBalanceHistory.size})",
                                style = BqtTheme.typography.bodySm,
                                color = colors.brand.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Biểu đồ cột so sánh Hạn mức, Đã chi, Còn lại theo năm
            item {
                val colors = BqtTheme.colors
                val limit = maint?.annualLimit ?: 0L
                val spent = maint?.actualSpent ?: 0L
                val remaining = maint?.remainingLimit ?: (limit - spent)
                val usagePct = maint?.usagePercent ?: calcPercent(spent, limit)
                val spentColor = if (remaining < 0L) colors.status.danger.solid else colors.chart.expense
                val spentTextColor = if (remaining < 0L) colors.status.danger.onSubtle else colors.chart.expense
                val remainColor = if (remaining < 0L) colors.status.danger.solid else colors.chart.fundPrimary
                val remainTextColor = if (remaining < 0L) colors.status.danger.onSubtle else colors.brand.primary

                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Kế hoạch năm $year", style = BqtTheme.typography.headingSection, color = colors.text.primary)
                            if ((yearLimit == null && canCreate) || (yearLimit != null && canUpdate)) {
                                Surface(
                                    color = colors.brand.primarySubtle,
                                    shape = BqtTheme.radius.mdShape,
                                    border = BorderStroke(BqtTheme.strokes.card, colors.brand.primary.copy(alpha = 0.25f)),
                                ) {
                                    IconButton(
                                        enabled = !saving,
                                        onClick = { showLimitSheet = true },
                                        modifier = Modifier.bqtMinTouchTarget(),
                                    ) {
                                        Icon(
                                            AppIcons.Edit,
                                            contentDescription = if (yearLimit == null) "Thiết lập hạn mức năm $year" else "Sửa hạn mức năm $year",
                                            tint = colors.brand.primary,
                                        )
                                    }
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

                        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            MaintenancePlanSummaryRow(
                                dotColor = colors.text.tertiary,
                                label = "Hạn mức năm $year",
                                value = formatVnd(limit),
                                valueColor = colors.text.primary,
                            )
                            MaintenancePlanSummaryRow(
                                dotColor = spentColor,
                                label = "Đã chi năm $year (${formatPercentVi(usagePct)})",
                                value = formatVnd(spent),
                                valueColor = spentTextColor,
                            )
                            MaintenancePlanSummaryRow(
                                dotColor = remainColor,
                                label = "Còn lại năm $year",
                                value = formatVnd(remaining),
                                valueColor = remainTextColor,
                            )
                        }

                        BqtDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(BqtTheme.radius.smShape)
                                .clickable { showLimitHistorySheet = true }
                                .padding(vertical = BqtTheme.spacing.space1),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Lịch sử cập nhật (${limitHistory.size})",
                                style = BqtTheme.typography.bodySm,
                                color = colors.brand.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Tiêu đề + Xem thêm + lọc trạng thái khoản chi
            item {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Danh sách khoản chi",
                            style = BqtTheme.typography.titleCard,
                            color = BqtTheme.colors.text.primary,
                        )
                        TextButton(
                            onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceSpendingList(year)) },
                            contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 2.dp),
                        ) {
                            Text("Xem thêm", style = BqtTheme.typography.labelBtn, color = BqtTheme.colors.brand.primary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        BqtFilterChip(
                            selected = statusFilter.isBlank(),
                            onClick = { statusFilter = "" },
                            label = "Tất cả (${yearSpending.size})",
                        )
                        BqtFilterChip(
                            selected = statusFilter == "spent",
                            onClick = { statusFilter = if (statusFilter == "spent") "" else "spent" },
                            label = "Đã chi (${yearSpending.count { it.status == "spent" }})",
                        )
                        BqtFilterChip(
                            selected = statusFilter == "planned",
                            onClick = { statusFilter = if (statusFilter == "planned") "" else "planned" },
                            label = "Dự kiến (${yearSpending.count { it.status == "planned" }})",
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
    if (onBack != null) {
        BqtTopOverlayBar(title = title, onBack = onBack, actions = actions)
    } else {
        Surface(color = BqtTheme.colors.surface.surface, shadowElevation = BqtTheme.elevation.card) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = BqtTheme.spacing.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = BqtTheme.typography.headingPage,
                    color = BqtTheme.colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                actions()
            }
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
            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(BqtTheme.radius.mdShape).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Finance, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                Text(subtitle, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
            }
        }
        Row(
            modifier = Modifier
                .clip(BqtTheme.radius.smShape)
                .clickable(onClick = onClick)
                .padding(horizontal = BqtTheme.spacing.space2, vertical = BqtTheme.spacing.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Chi tiết", style = BqtTheme.typography.labelBtn, color = BqtTheme.colors.brand.primary)
            Icon(AppIcons.ChevronRight, contentDescription = "Xem chi tiết $title", tint = BqtTheme.colors.brand.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MetricSummaryBox(
    label: String,
    value: String,
    valueColor: Color,
    bgColor: Color,
    borderColor: Color = BqtTheme.colors.border.default,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = bgColor,
        shape = BqtTheme.radius.mdShape,
        border = BorderStroke(BqtTheme.strokes.card, borderColor),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(horizontal = BqtTheme.spacing.space3, vertical = BqtTheme.spacing.space3),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
        ) {
            Text(label, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
            Text(
                value,
                style = BqtTheme.typography.bodyMd.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LatestTransactionBox(latest: LatestTransactionSummary?) {
    val colors = BqtTheme.colors
    BqtSubtleBox {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Giao dịch gần nhất", style = BqtTheme.typography.labelBadge, color = colors.text.secondary)
                if (latest != null) {
                    val (sBg, sFg) = fundTransactionStatusColors(latest.status)
                    StatusPill(fundTransactionStatusLabel(latest.status), sBg, sFg)
                }
            }
            if (latest == null) {
                Text("Chưa có giao dịch phát sinh.", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
            } else {
                val isIncome = latest.transactionType == "income"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        latest.sourceOrPurpose,
                        style = BqtTheme.typography.bodyMd,
                        color = colors.text.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(BqtTheme.spacing.space2))
                    Text(
                        (if (isIncome) "+" else "-") + formatVnd(latest.amount),
                        style = BqtTheme.typography.bodyMd.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isIncome) colors.status.success.onSubtle else colors.status.danger.onSubtle,
                    )
                }
                val partnerPrefix = if (isIncome) "Từ" else "Đến"
                val meta = buildString {
                    append(formatDate(latest.transactionDate))
                    if (latest.counterparty.isNotBlank()) append(" · $partnerPrefix: ${latest.counterparty}")
                }
                Text(
                    meta,
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = colors.text.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LatestMaintenanceSpendingBox(latest: LatestMaintenanceSpendingSummary?, year: Int) {
    val colors = BqtTheme.colors
    BqtSubtleBox {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Khoản chi gần nhất", style = BqtTheme.typography.labelBadge, color = colors.text.secondary)
                if (latest != null) {
                    val isSpent = latest.status == "spent"
                    BqtStatusPill(
                        text = if (isSpent) "Đã chi" else "Dự kiến",
                        tone = if (isSpent) BqtTone.Danger else BqtTone.Warning,
                    )
                }
            }
            if (latest == null) {
                Text("Chưa có khoản chi bảo trì năm $year.", style = BqtTheme.typography.bodySm, color = colors.text.secondary)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        latest.title,
                        style = BqtTheme.typography.bodyMd,
                        color = colors.text.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(BqtTheme.spacing.space2))
                    Text(
                        formatVnd(latest.amount),
                        style = BqtTheme.typography.bodyMd.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.chart.expense,
                    )
                }
                val meta = buildString {
                    append(formatDate(latest.spendingDate))
                    if (latest.vendor.isNotBlank()) append(" · ${latest.vendor}")
                }
                Text(
                    meta,
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = colors.text.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
    val trackColor = BqtTheme.colors.chart.track
    val total = slices.sumOf { it.amount.coerceAtLeast(0L) }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(strokeWidth / 2)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Butt)
            drawArc(
                color = trackColor,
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
            Text(
                centerTopText,
                style = BqtTheme.typography.titleCard.tabular(),
                color = BqtTheme.colors.text.primary,
            )
            Text(
                centerBottomText,
                style = BqtTheme.typography.bodySm,
                color = BqtTheme.colors.text.secondary,
            )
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
    val colors = BqtTheme.colors
    val limitBarColor = colors.text.tertiary
    val gridColor = colors.border.default
    val trackColor = colors.chart.track
    val bars = listOf(
        Triple("Hạn mức", limit.coerceAtLeast(0L), limitBarColor),
        Triple("Đã chi", spent.coerceAtLeast(0L), spentColor),
        Triple("Còn lại", remaining.coerceAtLeast(0L), remainColor),
    )
    val maxVal = bars.maxOf { it.second }.coerceAtLeast(1L)
    val fillRatio = if (limit > 0L) (spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f

    BqtSubtleBox {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Tiến độ sử dụng hạn mức",
                    style = BqtTheme.typography.labelBadge,
                    color = colors.text.secondary,
                )
                BqtStatusPill(
                    text = "${formatPercentVi(usagePct)} đã chi",
                    tone = if (remaining < 0L) BqtTone.Danger else BqtTone.Warning,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(BqtTheme.radius.fullShape)
                    .background(trackColor),
            ) {
                if (fillRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fillRatio)
                            .clip(BqtTheme.radius.fullShape)
                            .background(spentColor),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                Row(Modifier.fillMaxWidth()) {
                    bars.forEach { (_, amount, color) ->
                        Text(
                            text = formatVndCompact(amount),
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = BqtTheme.typography.labelBadge.tabular(),
                            color = color,
                            fontWeight = FontWeight.SemiBold,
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
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    listOf(0f, 0.5f, 1f).forEach { ratio ->
                        val y = size.height * (1f - ratio)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = if (ratio == 0f) 2f else 1.5f,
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
                                    colors = listOf(color, color.copy(alpha = 0.78f)),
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
                            style = BqtTheme.typography.bodySm,
                            color = colors.text.secondary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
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
            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
            Text(label, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
        }
        Spacer(Modifier.width(BqtTheme.spacing.space2))
        Text(value, style = BqtTheme.typography.bodyMd.tabular(), fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
private fun MaintenanceLegendMetric(
    dotColor: Color,
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
        Column {
            Text(label, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
            Text(value, style = BqtTheme.typography.bodyMd.tabular(), fontWeight = FontWeight.SemiBold, color = valueColor)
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

    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = tx.sourceOrPurpose,
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(BqtTheme.spacing.space3))
                Text(
                    text = (if (isIncome) "+" else "-") + formatVnd(tx.amount),
                    style = BqtTheme.typography.titleCard.tabular(),
                    color = if (isIncome) BqtTheme.colors.status.success.onSubtle else BqtTheme.colors.status.danger.onSubtle,
                )
            }
            Text(
                text = "$partyLabel: $counterparty",
                style = BqtTheme.typography.bodySm,
                color = BqtTheme.colors.text.secondary,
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
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = BqtTheme.colors.text.secondary,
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
    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onDetail,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = sp.title,
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(BqtTheme.spacing.space3))
                Text(
                    text = "-" + formatVnd(sp.amount),
                    style = BqtTheme.typography.titleCard.tabular(),
                    color = if (isSpent) BqtTheme.colors.status.danger.onSubtle else BqtTheme.colors.status.warning.onSubtle,
                )
            }
            Text(
                text = "Nhà cung cấp: $vendorText",
                style = BqtTheme.typography.bodySm,
                color = BqtTheme.colors.text.secondary,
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
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = BqtTheme.colors.text.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(BqtTheme.spacing.space2))
                BqtStatusPill(
                    text = if (isSpent) "Đã chi" else "Dự kiến",
                    tone = if (isSpent) BqtTone.Danger else BqtTone.Warning,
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
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tx.sourceOrPurpose, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalAlignment = Alignment.CenterVertically) {
                BqtStatusPill(if (isIncome) "Khoản thu" else "Khoản chi", if (isIncome) BqtTone.Success else BqtTone.Danger)
                StatusPill(fundTransactionStatusLabel(tx.status), statusBg, statusFg)
            }
            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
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
                modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BqtSecondaryButton(
                    text = "Chứng từ",
                    onClick = onAttachments,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                if (canUpdate) {
                    BqtPrimaryButton(
                        text = "Sửa",
                        enabled = !saving,
                        onClick = onEdit,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (canDelete) {
                    BqtButton(
                        text = "Xóa",
                        variant = BqtButtonVariant.DangerTonal,
                        enabled = !saving,
                        leadingIcon = AppIcons.Delete,
                        onClick = onDelete,
                    )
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

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật số dư Quỹ bảo trì",
                    style = BqtTheme.typography.headingSection,
                    color = BqtTheme.colors.text.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            ErrorBanner(sheetError) { sheetError = null }

            BqtTextField(
                value = bal,
                onValueChange = { bal = it.filter { ch -> ch.isDigit() || ch == '-' }; sheetError = null },
                label = "Số dư hiện tại (${systemCurrencyUnit()}) *",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                tabularText = true,
            )
            if (parsedBal != null) {
                Text(
                    text = "= ${formatVnd(parsedBal)}",
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = BqtTheme.colors.brand.primary,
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
            BqtTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Ghi chú / Lý do cập nhật",
                placeholder = "Ví dụ: Đối soát sao kê ngân hàng...",
                singleLine = false,
                minLines = 2,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onDismiss,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Lưu số dư",
                    enabled = parsedBal != null && dt.isNotBlank() && !saving,
                    loading = saving,
                    onClick = {
                        val iso = parseDateInputToIso(dt)
                        if (iso.isNullOrBlank()) {
                            sheetError = "Ngày cập nhật không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                        parsedBal?.let { onSave(it, iso, notes.trim()) }
                    },
                    modifier = Modifier.weight(1f),
                )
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

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật hạn mức năm $year",
                    style = BqtTheme.typography.headingSection,
                    color = BqtTheme.colors.text.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            BqtTextField(
                value = amt,
                onValueChange = { amt = it.filter(Char::isDigit) },
                label = "Hạn mức (${systemCurrencyUnit()}) *",
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                tabularText = true,
            )
            if (parsedAmount != null) {
                Text(
                    text = "= ${formatVnd(parsedAmount)}",
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = BqtTheme.colors.brand.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
            BqtTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Căn cứ / Nghị quyết",
                placeholder = "Ví dụ: Nghị quyết HNNCC $year...",
                singleLine = false,
                minLines = 2,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onDismiss,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Lưu hạn mức",
                    enabled = parsedAmount != null && !saving,
                    loading = saving,
                    onClick = { parsedAmount?.let { onSave(it, notes.trim()) } },
                    modifier = Modifier.weight(1f),
                )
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
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = BqtTheme.typography.headingSection,
                    color = BqtTheme.colors.text.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            if (rows.isEmpty()) {
                BqtSubtleBox {
                    Text(
                        emptyText,
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                }
            } else {
                rows.forEach { row ->
                    BqtSubtleBox {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                        ) {
                            Text(
                                text = row.title,
                                style = BqtTheme.typography.bodyMd.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = BqtTheme.colors.brand.primary,
                            )
                            row.details.forEach { detail ->
                                Text(
                                    text = detail,
                                    style = BqtTheme.typography.bodySm.tabular(),
                                    color = BqtTheme.colors.text.primary,
                                )
                            }
                            Text(
                                text = row.footer,
                                style = BqtTheme.typography.bodySm.tabular(),
                                color = BqtTheme.colors.text.secondary,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(BqtTheme.spacing.space3))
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
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(sp.title, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }
            BqtStatusPill(
                text = if (isSpent) "Đã chi" else "Dự kiến",
                tone = if (isSpent) BqtTone.Danger else BqtTone.Warning,
            )
            if (sp.purpose.isNotBlank()) {
                BqtSubtleBox {
                    Text(sp.purpose, style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                }
            }
            BqtSubtleBox {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    FinanceDetailRow("Số tiền", formatVnd(sp.amount))
                    FinanceDetailRow("Ngày ghi nhận", formatDate(sp.spendingDate))
                    if (sp.category.isNotBlank()) FinanceDetailRow("Danh mục", sp.category)
                    if (sp.vendor.isNotBlank()) FinanceDetailRow("Nhà cung cấp", sp.vendor)
                    if (sp.notes.isNotBlank()) FinanceDetailRow("Ghi chú", sp.notes)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BqtSecondaryButton(
                    text = "Chứng từ",
                    onClick = onAttachments,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                if (canUpdate) {
                    BqtPrimaryButton(
                        text = "Cập nhật",
                        enabled = !saving,
                        onClick = onEdit,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (canDelete) {
                    BqtButton(
                        text = "Xóa",
                        variant = BqtButtonVariant.DangerTonal,
                        enabled = !saving,
                        leadingIcon = AppIcons.Delete,
                        onClick = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun FinanceDetailRow(label: String, value: String) {
    BqtKeyValueRow(label = label, value = value)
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
        shape = BqtTheme.radius.xlShape,
        containerColor = BqtTheme.colors.surface.surface,
        title = { Text(title, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                ErrorBanner(dateError) { dateError = null }
                BqtTextField(
                    value = bal,
                    onValueChange = { bal = it.filter { ch -> ch.isDigit() || ch == '-' } },
                    label = "Số tiền (${systemCurrencyUnit()})",
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    tabularText = true,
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
            BqtButton(
                text = "Lưu",
                variant = BqtButtonVariant.Primary,
                enabled = bal.toLongOrNull() != null && dt.isNotBlank(),
                onClick = {
                    val iso = parseDateInputToIso(dt)
                    if (iso.isNullOrBlank()) {
                        dateError = "Ngày ghi nhận không hợp lệ. Định dạng: ${systemDateLabel()}."
                        return@BqtButton
                    }
                    onSave(bal.toLong(), iso)
                },
            )
        },
        dismissButton = { BqtSecondaryButton(text = "Hủy", onClick = onDismiss) },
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

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    if (!isEdit) {
                        Text("Loại giao dịch:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            BqtFilterChip(selected = txType == "expense", onClick = { txType = "expense" }, label = "Khoản Chi")
                            BqtFilterChip(selected = txType == "income", onClick = { txType = "income" }, label = "Khoản Thu")
                        }
                    }

                    if (isEdit) {
                        Text("Trạng thái:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            BqtFilterChip(selected = status == "completed", onClick = { status = "completed" }, label = "Hoàn tất")
                            BqtFilterChip(selected = status == "pending", onClick = { status = "pending" }, label = "Chờ duyệt")
                            BqtFilterChip(selected = status == "cancelled", onClick = { status = "cancelled" }, label = "Đã hủy")
                        }
                    }

                    BqtTextField(
                        value = sourceOrPurpose,
                        onValueChange = { sourceOrPurpose = it; error = null },
                        label = "Nội dung thu / chi *",
                        placeholder = "VD: Thu phí quản lý tháng...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = counterparty,
                        onValueChange = { counterparty = it },
                        label = "Gửi đến/Nhận từ",
                        placeholder = "Tên đối tác hoặc cư dân...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit); error = null },
                        label = "Số tiền (${systemCurrencyUnit()}) *",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        tabularText = true,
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
                    BqtTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = "Chi tiết giao dịch",
                        placeholder = "Ghi chú thêm về giao dịch...",
                        singleLine = false,
                        minLines = 3,
                    )
                }
            }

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
                    text = if (isEdit) "Cập nhật" else "Thêm giao dịch",
                    enabled = !saving && (amount.toLongOrNull() ?: 0L) > 0L && sourceOrPurpose.isNotBlank() && txDate.isNotBlank(),
                    loading = saving,
                    onClick = {
                        val isoDate = parseDateInputToIso(txDate)
                        if (isoDate.isNullOrBlank()) {
                            error = "Ngày giao dịch không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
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
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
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

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Trạng thái:", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        BqtFilterChip(selected = status == "spent", onClick = { status = "spent" }, label = "Đã chi")
                        BqtFilterChip(selected = status == "planned", onClick = { status = "planned" }, label = "Dự kiến")
                    }
                    BqtTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = "Nội dung chi *",
                        placeholder = "VD: Sửa chữa máy bơm tăng áp...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit); error = null },
                        label = "Số tiền (${systemCurrencyUnit()}) *",
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        tabularText = true,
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
                    BqtTextField(
                        value = purpose,
                        onValueChange = { purpose = it },
                        label = "Chi tiết hạng mục",
                        placeholder = "Mô tả chi tiết hạng mục...",
                        singleLine = false,
                        minLines = 3,
                    )
                }
            }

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
                    text = if (isEdit) "Cập nhật" else "Thêm khoản chi",
                    enabled = !saving && title.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0L && date.isNotBlank(),
                    loading = saving,
                    onClick = {
                        val isoDate = parseDateInputToIso(date)
                        if (isoDate.isNullOrBlank()) {
                            error = "Ngày ghi nhận không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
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
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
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
                    BqtSmallActionButton(
                        text = "+ Khoản chi",
                        onClick = { viewModel.openOverlay(OverlayDestination.MaintenanceSpendingCreate(selectedYear ?: year)) },
                        tone = BqtTone.Brand,
                    )
                }
            },
        )
        if (loading || saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            item {
                ErrorBanner(error) { error = null }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        BqtTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "",
                            placeholder = "Tìm nội dung, nhà cung cấp...",
                            leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = BqtTheme.colors.text.tertiary) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = BqtTheme.radius.mdShape,
                            color = if (activeFilterCount > 0) BqtTheme.colors.brand.primarySubtle else BqtTheme.colors.surface.surface,
                            border = BorderStroke(
                                BqtTheme.strokes.card,
                                if (activeFilterCount > 0) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                            ),
                        ) {
                            FilterIconButtonWithBadge(
                                activeCount = activeFilterCount,
                                contentDescription = "Lọc khoản chi",
                                modifier = Modifier.size(BqtTheme.sizes.inputHeight),
                                onClick = { showFilterSheet = true },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        BqtFilterChip(
                            selected = statusFilter.isBlank(),
                            onClick = { statusFilter = "" },
                            label = "Tất cả",
                        )
                        BqtFilterChip(
                            selected = statusFilter == "spent",
                            onClick = { statusFilter = if (statusFilter == "spent") "" else "spent" },
                            label = "Đã chi",
                        )
                        BqtFilterChip(
                            selected = statusFilter == "planned",
                            onClick = { statusFilter = if (statusFilter == "planned") "" else "planned" },
                            label = "Dự kiến",
                        )
                    }

                    val filterParts = buildList {
                        if (selectedYear != null) add("Năm $selectedYear")
                        if (customStartDate.isNotBlank() || customEndDate.isNotBlank()) {
                            add("${formatDate(customStartDate, fallback = "...")} - ${formatDate(customEndDate, fallback = "...")}")
                        }
                    }
                    if (filterParts.isNotEmpty()) {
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
                                    "${filterParts.joinToString(" · ")} (${filteredSpending.size})",
                                    style = BqtTheme.typography.bodySm.tabular(),
                                    color = BqtTheme.colors.brand.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                                TextButton(
                                    onClick = {
                                        selectedYear = null
                                        statusFilter = ""
                                        customStartDate = ""
                                        customEndDate = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space2, vertical = 0.dp),
                                ) {
                                    Text("Xem tất cả", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.brand.primary)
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

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Lọc khoản chi Quỹ bảo trì", style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            ErrorBanner(rangeError) { rangeError = null }

            Text("Năm", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                BqtFilterChip(
                    selected = yr == null,
                    onClick = { yr = null },
                    label = "Tất cả",
                )
                availableYears.forEach { y ->
                    BqtFilterChip(
                        selected = yr == y,
                        onClick = { yr = y },
                        label = "Năm $y",
                    )
                }
            }

            Text("Trạng thái", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                BqtFilterChip(selected = st.isBlank(), onClick = { st = "" }, label = "Tất cả")
                BqtFilterChip(selected = st == "spent", onClick = { st = "spent" }, label = "Đã chi")
                BqtFilterChip(selected = st == "planned", onClick = { st = "planned" }, label = "Dự kiến")
            }

            Text("Khoảng ngày (tùy chọn)", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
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
                    onClick = {
                        val isoStart = if (startInput.isBlank()) "" else parseDateInputToIso(startInput)
                        val isoEnd = if (endInput.isBlank()) "" else parseDateInputToIso(endInput)
                        if (isoStart == null || isoEnd == null) {
                            rangeError = "Ngày không hợp lệ. Định dạng: ${systemDateLabel()}."
                            return@BqtPrimaryButton
                        }
                        if (isoStart.isNotBlank() && isoEnd.isNotBlank() && isoStart > isoEnd) {
                            rangeError = "Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc."
                            return@BqtPrimaryButton
                        }
                        onApply(yr, st, isoStart, isoEnd)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
