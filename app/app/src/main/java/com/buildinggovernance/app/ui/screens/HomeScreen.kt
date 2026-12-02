package com.buildinggovernance.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.model.DashboardData
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.MainTab
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    var data by remember(wsId) { mutableStateOf<DashboardData?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            data = viewModel.runAuthed { token, api -> api.dashboard(token, wsId) }
        } catch (failure: Exception) {
            error = failure.message ?: "Không thể tải tổng quan."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(uiState.activeWorkspace?.name ?: "Tổng quan", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${uiState.me?.user?.email.orEmpty()} · Vai trò ${roleLabel(uiState.activeWorkspace?.role.orEmpty())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                )
            }
            IconButton(onClick = { reloadKey += 1 }) {
                Icon(AppIcons.Refresh, contentDescription = "Làm mới")
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.openOverlay(OverlayDestination.QuickCapture("task")) },
                modifier = Modifier.weight(1f),
            ) {
                Icon(AppIcons.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ghi nhanh")
            }
            OutlinedButton(
                onClick = { viewModel.openOverlay(OverlayDestination.Tasks) },
                modifier = Modifier.weight(1f),
            ) {
                Text("Công việc")
            }
        }

        if (loading) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        ErrorBanner(error) { error = null }

        data?.let { d ->
            // 1. Building Overview
            SectionHeader("Tổng quan tòa nhà", "Chi tiết") { viewModel.selectTab(MainTab.Building) }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${d.building.towers} tháp", style = MaterialTheme.typography.titleMedium)
                        Text("${d.building.apartments} căn hộ", style = MaterialTheme.typography.titleMedium, color = BrandPrimary)
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("Chủ ở: ${d.building.ownerOccupied}", BrandSuccessContainer, BrandSuccess)
                        StatusPill("Cho thuê: ${d.building.rented}", BrandPrimaryContainer, BrandPrimary)
                        StatusPill("Trống: ${d.building.vacant}", BrandSurfaceVariant, BrandMutedText)
                        StatusPill("Chưa bàn giao: ${d.building.notHandedOver}", BrandWarningContainer, BrandWarning)
                        StatusPill("Chưa rõ: ${d.building.unknown}", BrandSurfaceVariant, BrandMutedText)
                    }
                }
            }

            // 2. My Tasks widget
            SectionHeader("Công việc ưu tiên", "Xem tất cả") { viewModel.openOverlay(OverlayDestination.Tasks) }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("Cần làm: ${d.tasks.todo}", BrandSurfaceVariant, BrandMutedText)
                        StatusPill("Đang làm: ${d.tasks.inProgress}", BrandPrimaryContainer, BrandPrimary)
                        StatusPill("Quá hạn: ${d.tasks.overdue}", BrandErrorContainer, BrandError)
                    }
                    if (d.priorityTasks.isEmpty()) {
                        Text("Không có công việc đang mở.", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    } else {
                        d.priorityTasks.forEach { task ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.bodyMedium)
                                    val sub = buildString {
                                        append(taskStatusLabel(task.status))
                                        if (task.dueDate.isNotBlank()) append(" · Hạn ${task.dueDate}")
                                    }
                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                }
                                when {
                                    task.isOverdue -> StatusPill("Quá hạn", BrandErrorContainer, BrandError)
                                    task.isDueToday -> StatusPill("Hôm nay", BrandWarningContainer, BrandWarning)
                                    else -> PriorityPill(task.priority)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                    TextButton(onClick = { viewModel.openOverlay(OverlayDestination.QuickCapture("task")) }) {
                        Text("+ Thêm nhanh công việc")
                    }
                }
            }

            // 3. Priority Issues
            SectionHeader("Sự cố cần theo dõi (${d.openIssues})", "Vận hành") { viewModel.selectTab(MainTab.Operations) }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (d.priorityIssues.isEmpty()) {
                        Text("Chưa có sự cố đang mở.", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    } else {
                        d.priorityIssues.forEach { issue ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(issue.title, style = MaterialTheme.typography.bodyMedium)
                                    val loc = listOf(issueStatusLabel(issue.status), issue.location).filter { it.isNotBlank() }.joinToString(" · ")
                                    Text(loc, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                }
                                PriorityPill(issue.priority)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }

            // 4. Finance Snapshot (3 separate funds — Maintenance limit never added to cash balances)
            d.finance?.let { fin ->
                SectionHeader("Tài chính (${fin.year})", "Quản lý quỹ") { viewModel.selectTab(MainTab.Finance) }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Quỹ bảo trì (${fin.year})", style = MaterialTheme.typography.titleMedium)
                        Text("Hạn mức: ${formatVnd(fin.maintenance.annualLimit)} · Đã chi: ${formatVnd(fin.maintenance.actualSpent)}")
                        Text(
                            "Còn lại: ${formatVnd(fin.maintenance.remainingLimit)} (${fin.maintenance.usagePercent}%)",
                            color = BrandPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                fin.funds.forEach { fund ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(fundKindLabel(fund.kind), style = MaterialTheme.typography.titleMedium)
                                Text(formatVnd(fund.currentBalance), style = MaterialTheme.typography.titleMedium, color = BrandPrimary)
                            }
                            fund.latestTransaction?.let { lt ->
                                val kind = if (lt.transactionType == "income") "Thu" else "Chi"
                                Text(
                                    "Gần nhất ($kind): ${lt.sourceOrPurpose} · ${formatVnd(lt.amount)} (${lt.transactionDate})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandMutedText,
                                )
                            }
                        }
                    }
                }
            }

            // 5. Recent Activity
            if (d.recentActivity.isNotEmpty()) {
                SectionHeader("Hoạt động gần đây")
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        d.recentActivity.take(5).forEach { act ->
                            Text(
                                "${act.createdAt.replace('T', ' ').take(16)} · ${act.eventType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}
