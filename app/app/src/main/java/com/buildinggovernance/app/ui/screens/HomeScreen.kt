package com.buildinggovernance.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.MainTab
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun HomeScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val canViewBuilding = viewModel.can("building", "view")
    val canViewOps = viewModel.can("operations", "view")
    val canCreateIssue = viewModel.can("operations", "create")
    val canCreateTask = viewModel.can("tasks", "create")

    var data by remember(wsId) { mutableStateOf<DashboardData?>(null) }
    var buildingProfile by remember(wsId) { mutableStateOf<BuildingProfile?>(null) }
    var towers by remember(wsId) { mutableStateOf<List<Tower>>(emptyList()) }
    var allIssues by remember(wsId) { mutableStateOf<List<IssueItem>>(emptyList()) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var savingIssue by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var showReportIssue by remember { mutableStateOf(false) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val dashDef = async { viewModel.runAuthed { token, api -> api.dashboard(token, wsId) } }
                val profDef = if (canViewBuilding) async { runCatching { viewModel.runAuthed { token, api -> api.building(token, wsId) } }.getOrNull() } else null
                val towersDef = if (canViewBuilding) async { runCatching { viewModel.runAuthed { token, api -> api.towers(token, wsId) } }.getOrElse { emptyList() } } else null
                val issuesDef = if (canViewOps) async { runCatching { viewModel.runAuthed { token, api -> api.issues(token, wsId) } }.getOrElse { emptyList() } } else null

                val loadedDash = dashDef.await()
                val loadedProfile = profDef?.await()
                val loadedTowers = towersDef?.await().orEmpty()
                val loadedIssues = issuesDef?.await().orEmpty()

                data = loadedDash
                buildingProfile = loadedProfile
                towers = loadedTowers
                allIssues = loadedIssues
            }
        } catch (failure: Exception) {
            error = failure.message ?: "Không thể tải trang chính."
        } finally {
            loading = false
        }
    }

    val currentMember = uiState.assignees.firstOrNull { it.userId == uiState.me?.user?.id }
    val user = uiState.me?.user
    val ws = uiState.activeWorkspace
    val email = user?.email.orEmpty()
    val rawDisplayName = user?.displayName?.ifBlank { null }
        ?: currentMember?.displayName?.ifBlank { null }
        ?: email.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Thành viên" }
    val displayName = rawDisplayName.substringBefore(" (").trim().ifBlank { rawDisplayName }
    val avatarUrl = user?.avatarUrl?.ifBlank { null } ?: currentMember?.avatarUrl.orEmpty()
    val role = ws?.role.orEmpty()
    val boardPosition = ws?.resolvedBoardPosition?.ifBlank { null }
        ?: currentMember?.resolvedBoardPosition?.ifBlank { null }
        ?: roleLabel(role)
    val isSystemAdmin = ws?.isSystemAdmin ?: currentMember?.isSystemAdmin ?: false
    val greeting = timeGreeting(ws?.timezone.orEmpty())

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val headerSpacer = ((maxHeight * 0.25f - 24.dp).coerceAtLeast(110.dp)) * 2f / 3f
        HomeScreenBackdrop(
            settings = uiState.homeWallpaper,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. HEADER: Avatar (mở Cài đặt cá nhân) + Lời chào + Vai trò BQT (Trưởng/Phó/Thành viên + Admin kiêm nhiệm)
            HomeHeaderSection(
                greeting = greeting,
                displayName = displayName,
                email = email,
                avatarUrl = avatarUrl,
                boardPosition = boardPosition,
                isSystemAdmin = isSystemAdmin,
                wallpaperSettings = uiState.homeWallpaper,
                onAvatarClick = { viewModel.openOverlay(OverlayDestination.AccountSettings) },
            )

            Spacer(Modifier.height(headerSpacer))

            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF3C677),
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            }
            ErrorBanner(error) { error = null }
            InfoBanner(infoMessage) { infoMessage = null }

            data?.let { d ->
                // 2. THÔNG TIN CHUNG CHUNG CƯ: Thiết kế nổi bật trên nền background chung cư toàn màn hình
                val buildingTitle = buildingProfile?.name?.ifBlank { null }
                    ?: ws?.name
                    ?: "Tòa nhà"
                val openIssuesPool = if (allIssues.isNotEmpty()) {
                    allIssues.filter { it.status in listOf("open", "in_progress", "waiting") }
                } else {
                    d.priorityIssues
                }

                BuildingOverviewSection(
                    buildingName = buildingTitle,
                    buildingAddress = buildingProfile?.address.orEmpty(),
                    buildingProfile = buildingProfile,
                    overview = d.building,
                    towers = towers,
                    onViewBuilding = { viewModel.selectTab(MainTab.Building) },
                )

                // 3. SỰ CỐ CẦN THEO DÕI: Box riêng, Xem tất cả, nút Thông báo sự cố
                IssuesOverviewSection(
                    openIssues = openIssuesPool,
                    totalOpenIssuesCount = d.openIssues,
                    canCreateIssue = canCreateIssue,
                    onViewAllIssues = { viewModel.openOverlay(OverlayDestination.OperationsIssues) },
                    onReportIssue = { showReportIssue = true },
                )

                // 4. CÔNG VIỆC ƯU TIÊN: 2 công việc + nút Thêm công việc ở phía dưới
                PriorityTasksSection(
                    summary = d.tasks,
                    tasks = d.priorityTasks.take(2),
                    canCreateTask = canCreateTask,
                    onOpenAllTasks = { viewModel.openOverlay(OverlayDestination.Tasks()) },
                    onQuickAddTask = { viewModel.openOverlay(OverlayDestination.QuickCapture("task")) },
                )

                // 5. TÀI CHÍNH: Biểu đồ thống kê 3 quỹ + 3 item chi tiết bên dưới
                d.finance?.let { fin ->
                    FinanceOverviewChartSection(
                        finance = fin,
                        onOpenFinance = { viewModel.selectTab(MainTab.Finance) },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showReportIssue) {
        val defaultLocation = if (towers.size == 1) "Tòa ${towers.first().code}" else ""
        ReportIssueFromHomeDialog(
            defaultLocation = defaultLocation,
            saving = savingIssue,
            onDismiss = { showReportIssue = false },
            onSubmit = { payload ->
                scope.launch {
                    savingIssue = true
                    error = null
                    try {
                        viewModel.runAuthed { token, api -> api.createIssue(token, wsId, payload) }
                        showReportIssue = false
                        infoMessage = "Đã gửi thông báo sự cố mới."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể gửi thông báo sự cố."
                    } finally {
                        savingIssue = false
                    }
                }
            },
        )
    }
}

@Composable
private fun HomeScreenBackdrop(
    settings: HomeWallpaperSettings,
    modifier: Modifier = Modifier,
) {
    HomeWallpaperCanvas(settings = settings, modifier = modifier)
}

@Composable
private fun HomeHeaderSection(
    greeting: String,
    displayName: String,
    email: String,
    avatarUrl: String,
    boardPosition: String,
    isSystemAdmin: Boolean,
    wallpaperSettings: HomeWallpaperSettings,
    onAvatarClick: () -> Unit,
) {
    val preset = wallpaperSettings.resolvedPreset
    val avatarContainerColor = if (wallpaperSettings.isCustomPhoto) {
        Color.White.copy(alpha = 0.24f)
    } else {
        preset.headerAvatarContainer
    }
    val pillBgColor = if (wallpaperSettings.isCustomPhoto) {
        Color.White.copy(alpha = 0.22f)
    } else {
        preset.headerPillBg
    }
    val pillFgColor = if (wallpaperSettings.isCustomPhoto) {
        Color.White
    } else {
        preset.headerPillFg
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(
            avatarUrl = avatarUrl,
            displayName = displayName,
            email = email,
            size = 50.dp,
            borderColor = Color.White.copy(alpha = 0.65f),
            containerColor = avatarContainerColor,
            modifier = Modifier
                .semantics { contentDescription = "Mở cài đặt cá nhân" }
                .clickable(role = Role.Button, onClick = onAvatarClick),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = "$greeting, $displayName",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = boardPosition,
                    bg = pillBgColor,
                    fg = pillFgColor,
                )
                if (isSystemAdmin) {
                    StatusPill(
                        text = "Admin",
                        bg = Color(0xFFFDE6BE),
                        fg = Color(0xFF7A4400),
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildingOverviewSection(
    buildingName: String,
    buildingAddress: String,
    buildingProfile: BuildingProfile?,
    overview: DashboardBuildingOverview,
    towers: List<Tower>,
    onViewBuilding: () -> Unit,
) {
    val totalResidentialArea = if (towers.isNotEmpty()) {
        towers.sumOf { it.residentialAreaSqm ?: 0.0 }
    } else {
        overview.residentialAreaSqm
    }
    val totalServiceArea = if (towers.isNotEmpty()) {
        towers.sumOf { it.serviceAreaSqm ?: 0.0 }
    } else {
        overview.serviceAreaSqm
    }
    val towerCodes = towers.joinToString(", ") { it.displayTitle }
    val distinctAptFloors = towers.mapNotNull { it.apartmentFloors ?: it.totalFloors.takeIf { f -> f > 0 } }.distinct()
    val floorsCount = distinctAptFloors.maxOrNull() ?: buildingProfile?.totalFloors
    val basementCount = towers.maxOfOrNull { it.basementFloors } ?: buildingProfile?.basementFloors
    val floorPart = when {
        distinctAptFloors.size > 1 -> "${distinctAptFloors.min()}–${distinctAptFloors.max()} tầng ở"
        floorsCount != null && (overview.towers > 1 || towers.size > 1) -> "Mỗi tòa $floorsCount tầng ở"
        floorsCount != null -> "$floorsCount tầng ở"
        else -> ""
    }
    val basementPart = basementCount?.takeIf { it > 0 }?.let { " · $it hầm" }.orEmpty()
    val scaleLabel = buildString {
        append("${overview.towers} tòa")
        if (towerCodes.isNotBlank()) append(" ($towerCodes)")
    }
    val context = LocalContext.current
    val floorSummary = if (floorPart.isNotBlank()) "$floorPart$basementPart" else "Tòa nhà chung cư"

    Surface(
        onClick = onViewBuilding,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.97f),
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBFDAD1)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF164A40), Color(0xFF287363))),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Building,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        buildingName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0E2C26),
                    )
                    if (buildingAddress.isNotBlank()) {
                        Text(
                            buildingAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(BrandPrimaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.ChevronRight,
                        contentDescription = "Xem chi tiết tòa nhà",
                        tint = BrandPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Highlighted architectural banner panel inside hero card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF14473D), Color(0xFF1F6355), Color(0xFF256D5E)),
                        ),
                    )
                    .clickable(onClick = onViewBuilding)
                    .padding(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = scaleLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = floorSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCDE7DF),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "${overview.apartments} căn hộ",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFBE6B8),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Tổng diện tích ở",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCDE7DF),
                            )
                            Text(
                                "${formatSqm(totalResidentialArea)} m²",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(30.dp)
                                .background(Color.White.copy(alpha = 0.2f)),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Tổng diện tích dịch vụ",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCDE7DF),
                            )
                            Text(
                                "${formatSqm(totalServiceArea)} m²",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFFBE6B8),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // 3 trạng thái hiển thị tại Trang chính: Chủ ở, Cho thuê, Chưa bàn giao (bỏ thanh progress & ẩn Trống)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill("Chủ ở: ${overview.ownerOccupied}", BrandSuccessContainer, BrandSuccess)
                StatusPill("Cho thuê: ${overview.rented}", BrandPrimaryContainer, BrandPrimary)
                StatusPill("Chưa bàn giao: ${overview.notHandedOver}", BrandWarningContainer, BrandWarning)
            }

            val cleanOperator = buildingProfile?.operatorCompany
                ?.replace(Regex("\\s*\\(BQL\\)$", RegexOption.IGNORE_CASE), "")
                ?.trim()
                .orEmpty()
            val hotline = buildingProfile?.hotline?.trim().orEmpty()
            if (cleanOperator.isNotBlank() || hotline.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (cleanOperator.isNotBlank()) {
                        Text(
                            text = "Vận hành: $cleanOperator",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (hotline.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Hotline: $hotline",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            InlineCallButton(
                                phone = hotline,
                                onCall = { dialPhoneNumber(context, hotline) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IssuesOverviewSection(
    openIssues: List<IssueItem>,
    totalOpenIssuesCount: Int,
    canCreateIssue: Boolean,
    onViewAllIssues: () -> Unit,
    onReportIssue: () -> Unit,
) {
    val displayIssues = openIssues.take(2)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sự cố cần theo dõi ($totalOpenIssuesCount)", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onViewAllIssues, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Xem tất cả")
                    Spacer(Modifier.width(2.dp))
                    Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            if (displayIssues.isEmpty()) {
                Text(
                    "Không có sự cố đang mở cần theo dõi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                )
            } else {
                displayIssues.forEachIndexed { index, issue ->
                    val dotColor = when (issue.priority) {
                        "high" -> BrandError
                        "low" -> BrandMutedText
                        else -> BrandWarning
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onViewAllIssues)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                issue.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOf(issueStatusLabel(issue.status), issue.location)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            PriorityPill(issue.priority)
                        }
                    }
                    if (index < displayIssues.lastIndex) {
                        HorizontalDivider(color = BrandSurfaceVariant)
                    }
                }
            }

            if (canCreateIssue) {
                Button(
                    onClick = onReportIssue,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandSecondaryContainer,
                        contentColor = BrandWarning,
                    ),
                ) {
                    Icon(AppIcons.Alert, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Thông báo sự cố", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PriorityTasksSection(
    summary: DashboardTasksSummary,
    tasks: List<TaskItem>,
    canCreateTask: Boolean,
    onOpenAllTasks: () -> Unit,
    onQuickAddTask: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Công việc ưu tiên", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Đang mở: ${summary.open} · Quá hạn: ${summary.overdue}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (summary.overdue > 0) BrandError else BrandMutedText,
                    )
                }
                TextButton(onClick = onOpenAllTasks, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Xem tất cả")
                    Spacer(Modifier.width(2.dp))
                    Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            if (tasks.isEmpty()) {
                Text(
                    "Hiện không có công việc nào cần thực hiện.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                )
            } else {
                tasks.forEachIndexed { index, task ->
                    TaskPrioritySummaryRow(task = task, onClick = onOpenAllTasks)
                    if (index < tasks.lastIndex) {
                        HorizontalDivider(color = BrandSurfaceVariant)
                    }
                }
            }

            if (canCreateTask) {
                Button(
                    onClick = onQuickAddTask,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimaryContainer,
                        contentColor = BrandPrimary,
                    ),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Thêm công việc", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private data class FundChartEntry(
    val shortLabel: String,
    val fullName: String,
    val availableOrRemaining: Long,
    val spentOrExpense: Long,
    val baseLabel: String,
    val spentRatioText: String,
    val ratioBaseNote: String,
)

private fun formatHomeFundRatio(spent: Long, base: Long): String {
    if (base <= 0L || spent <= 0L) return "0%"
    val pct = kotlin.math.round((spent * 1000.0) / base) / 10.0
    val formatted = if (pct % 1.0 == 0.0) {
        pct.toLong().toString()
    } else {
        java.lang.String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f", pct)
    }
    return "$formatted%"
}

@Composable
private fun FinanceOverviewChartSection(
    finance: FinanceSummary,
    onOpenFinance: () -> Unit,
) {
    val opFund = finance.funds.firstOrNull { it.kind == "operation" }
    val boardFund = finance.funds.firstOrNull { it.kind == "board" }

    val maintLimit = finance.maintenance.annualLimit.coerceAtLeast(0L)
    val maintSpent = finance.maintenance.actualSpent.coerceAtLeast(0L)
    val maintRemaining = finance.maintenance.remainingLimit.coerceAtLeast(0L)
    val opBalance = (opFund?.currentBalance ?: 0L).coerceAtLeast(0L)
    val opSpent = (opFund?.totalExpense ?: 0L).coerceAtLeast(0L)
    val boardBalance = (boardFund?.currentBalance ?: 0L).coerceAtLeast(0L)
    val boardSpent = (boardFund?.totalExpense ?: 0L).coerceAtLeast(0L)

    val entries = listOf(
        FundChartEntry(
            shortLabel = "Bảo trì",
            fullName = "Quỹ bảo trì",
            availableOrRemaining = maintRemaining,
            spentOrExpense = maintSpent,
            baseLabel = "Còn lại: ${formatVnd(maintRemaining)}",
            spentRatioText = formatHomeFundRatio(maintSpent, maintLimit),
            ratioBaseNote = "hạn mức",
        ),
        FundChartEntry(
            shortLabel = "Hoạt động",
            fullName = "Quỹ Hoạt động",
            availableOrRemaining = opBalance,
            spentOrExpense = opSpent,
            baseLabel = "Còn lại: ${formatVnd(opBalance)}",
            spentRatioText = formatHomeFundRatio(opSpent, opBalance),
            ratioBaseNote = "số dư",
        ),
        FundChartEntry(
            shortLabel = "BQT",
            fullName = "Quỹ Ban quản trị",
            availableOrRemaining = boardBalance,
            spentOrExpense = boardSpent,
            baseLabel = "Còn lại: ${formatVnd(boardBalance)}",
            spentRatioText = formatHomeFundRatio(boardSpent, boardBalance),
            ratioBaseNote = "số dư",
        ),
    )

    val maxVal = maxOf(
        entries.maxOf { maxOf(it.availableOrRemaining, it.spentOrExpense) },
        1L,
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Tài chính ${finance.year}", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Thống kê tổng quan 3 quỹ",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                }
                TextButton(onClick = onOpenFinance, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Chi tiết")
                    Spacer(Modifier.width(2.dp))
                    Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            // Legend
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDotLabel("Số dư", BrandPrimary)
                LegendDotLabel("Đã chi", BrandSecondary)
            }

            // Biểu đồ cột thống kê 3 quỹ
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandBackground)
                    .clickable(onClick = onOpenFinance)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Nhãn giá trị phía trên mỗi cặp cột
                Row(Modifier.fillMaxWidth()) {
                    entries.forEach { item ->
                        Text(
                            text = formatVndCompact(item.availableOrRemaining),
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Canvas vẽ cột đối xứng + lưới tham chiếu
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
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

                    val groupWidth = size.width / entries.size
                    val barWidth = (groupWidth * 0.24f).coerceAtMost(28.dp.toPx())
                    val gap = (groupWidth * 0.06f).coerceAtMost(8.dp.toPx())
                    val minNonZeroPx = 7.dp.toPx()
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                    entries.forEachIndexed { idx, entry ->
                        val centerX = groupWidth * idx + groupWidth / 2f
                        val leftBarX = centerX - gap / 2f - barWidth
                        val rightBarX = centerX + gap / 2f

                        val availHeight = if (entry.availableOrRemaining > 0L) {
                            ((entry.availableOrRemaining.toFloat() / maxVal.toFloat()) * (size.height - 8.dp.toPx()))
                                .coerceAtLeast(minNonZeroPx)
                        } else 0f
                        if (availHeight > 0f) {
                            drawRoundRect(
                                color = BrandPrimary,
                                topLeft = Offset(leftBarX, size.height - availHeight),
                                size = Size(barWidth, availHeight),
                                cornerRadius = corner,
                            )
                        }

                        val spentHeight = if (entry.spentOrExpense > 0L) {
                            ((entry.spentOrExpense.toFloat() / maxVal.toFloat()) * (size.height - 8.dp.toPx()))
                                .coerceAtLeast(minNonZeroPx)
                        } else 0f
                        if (spentHeight > 0f) {
                            drawRoundRect(
                                color = BrandSecondary,
                                topLeft = Offset(rightBarX, size.height - spentHeight),
                                size = Size(barWidth, spentHeight),
                                cornerRadius = corner,
                            )
                        }
                    }
                }

                // Nhãn trục X (3 quỹ)
                Row(Modifier.fillMaxWidth()) {
                    entries.forEach { item ->
                        Text(
                            text = item.shortLabel,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Chi tiết 3 quỹ bên dưới biểu đồ: trái = Tên quỹ + Hạn mức / Số dư hiện tại; phải = Đã chi + %
            entries.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(item.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(item.baseLabel, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val spentSignedText = if (item.spentOrExpense > 0L) "-${formatVnd(item.spentOrExpense)}" else formatVnd(0L)
                        Text(
                            text = spentSignedText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (item.spentOrExpense > 0L) BrandError else BrandMutedText,
                        )
                        Text(
                            text = "${item.spentRatioText} ${item.ratioBaseNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                        )
                    }
                }
                if (index < entries.lastIndex) {
                    HorizontalDivider(color = BrandSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun LegendDotLabel(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
    }
}

@Composable
private fun ReportIssueFromHomeDialog(
    defaultLocation: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (JSONObject) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var location by remember(defaultLocation) { mutableStateOf(defaultLocation) }
    var priority by remember { mutableStateOf("medium") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Thông báo sự cố") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tiêu đề sự cố *") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Vị trí (Tháp / Tầng / Khu vực)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Mức độ ưu tiên:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("low", "medium", "high").forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(priorityLabel(p)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Mô tả chi tiết") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && title.isNotBlank(),
                onClick = {
                    val payload = JSONObject()
                        .put("title", title.trim())
                        .put("location", location.trim().ifBlank { JSONObject.NULL })
                        .put("priority", priority)
                        .put("status", "open")
                        .put("source", "personal_observation")
                        .put("description", description.trim().ifBlank { JSONObject.NULL })
                    onSubmit(payload)
                },
            ) {
                Text(if (saving) "Đang gửi..." else "Gửi thông báo")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text("Hủy") }
        },
    )
}
