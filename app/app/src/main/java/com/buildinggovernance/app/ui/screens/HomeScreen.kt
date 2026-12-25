package com.buildinggovernance.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import com.buildinggovernance.app.ui.designsystem.components.BqtButton
import com.buildinggovernance.app.ui.designsystem.components.BqtButtonVariant
import com.buildinggovernance.app.ui.designsystem.components.BqtCard
import com.buildinggovernance.app.ui.designsystem.components.BqtDivider
import com.buildinggovernance.app.ui.designsystem.components.BqtFilterChip
import com.buildinggovernance.app.ui.designsystem.components.BqtPrimaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtSecondaryButton
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.components.BqtStatusPill
import com.buildinggovernance.app.ui.designsystem.components.BqtTextField
import com.buildinggovernance.app.ui.designsystem.components.BqtTone
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.tokens.tabular
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun HomeScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    val canViewDashboard = viewModel.can("dashboard", "view")
    val canViewBuilding = viewModel.can("building", "view")
    val canViewOps = viewModel.can("operations", "view")
    val canViewFinance = viewModel.can("finance", "view")
    val canCreateIssue = viewModel.can("operations", "create")
    val canCreateMaintenance = viewModel.can("operations", "create")

    var data by remember(wsId) { mutableStateOf<DashboardData?>(null) }
    var buildingProfile by remember(wsId) { mutableStateOf<BuildingProfile?>(null) }
    var towers by remember(wsId) { mutableStateOf<List<Tower>>(emptyList()) }
    var allIssues by remember(wsId) { mutableStateOf<List<IssueItem>>(emptyList()) }
    var maintenanceRecords by remember(wsId) { mutableStateOf<List<MaintenanceRecord>>(emptyList()) }
    var systems by remember(wsId) { mutableStateOf<List<TechnicalSystem>>(emptyList()) }
    var assets by remember(wsId) { mutableStateOf<List<AssetItem>>(emptyList()) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var savingIssue by remember { mutableStateOf(false) }
    var respondingTransfer by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var showReportIssue by remember { mutableStateOf(false) }
    var showWorkspaceSwitcher by remember { mutableStateOf(false) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        viewModel.refreshPendingTransfer()
        try {
            coroutineScope {
                val dashDef = if (canViewDashboard) async { runCatching { viewModel.runAuthed { token, api -> api.dashboard(token, wsId) } }.getOrNull() } else null
                val profDef = if (canViewBuilding) async { runCatching { viewModel.runAuthed { token, api -> api.building(token, wsId) } }.getOrNull() } else null
                val towersDef = if (canViewBuilding) async { runCatching { viewModel.runAuthed { token, api -> api.towers(token, wsId) } }.getOrElse { emptyList() } } else null
                val issuesDef = if (canViewOps) async { runCatching { viewModel.runAuthed { token, api -> api.issues(token, wsId) } }.getOrElse { emptyList() } } else null
                val maintDef = if (canViewOps) async { runCatching { viewModel.runAuthed { token, api -> api.maintenanceRecords(token, wsId) } }.getOrElse { emptyList() } } else null
                val sysDef = if (canViewOps) async { runCatching { viewModel.runAuthed { token, api -> api.systems(token, wsId) } }.getOrElse { emptyList() } } else null
                val assetsDef = if (canViewOps) async { runCatching { viewModel.runAuthed { token, api -> api.assets(token, wsId) } }.getOrElse { emptyList() } } else null

                val loadedDash = dashDef?.await()
                val loadedProfile = profDef?.await()
                val loadedTowers = towersDef?.await().orEmpty()
                val loadedIssues = issuesDef?.await().orEmpty()
                val loadedMaint = maintDef?.await().orEmpty()
                val loadedSystems = sysDef?.await().orEmpty()
                val loadedAssets = assetsDef?.await().orEmpty()

                data = loadedDash
                buildingProfile = loadedProfile
                towers = loadedTowers
                allIssues = loadedIssues
                maintenanceRecords = loadedMaint
                systems = loadedSystems
                assets = loadedAssets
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
    val isSystemAdmin = (ws?.isAdmin ?: false) || (currentMember?.isSystemAdmin == true)
    val greeting = timeGreeting(ws?.timezone.orEmpty())

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val headerSpacer = (maxHeight / 3f - 64.dp).coerceAtLeast(140.dp)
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

            val pendingTransfer = ws?.pendingAdminTransfer?.takeIf {
                it.status == "pending" && it.toUserId == user?.id
            }
            if (pendingTransfer != null) {
                AdminTransferConfirmationToast(
                    transfer = pendingTransfer,
                    processing = respondingTransfer,
                    onRespond = { accept ->
                        scope.launch {
                            respondingTransfer = true
                            error = null
                            try {
                                viewModel.runAuthed { token, api ->
                                    api.respondAdminTransfer(token, wsId, pendingTransfer.id, accept)
                                }
                                viewModel.loadProfile()
                                reloadKey += 1
                                AppToastController.show(
                                    if (accept) "Bạn đã tiếp nhận toàn bộ quyền Admin hệ thống."
                                    else "Đã từ chối chuyển giao quyền Admin.",
                                )
                            } catch (failure: Exception) {
                                AppToastController.showError(failure.message ?: "Không thể xử lý xác nhận chuyển quyền.")
                            } finally {
                                respondingTransfer = false
                            }
                        }
                    },
                )
            }

            Spacer(Modifier.height(if (pendingTransfer != null) BqtTheme.spacing.space2 else headerSpacer))

            val allWorkspaces = uiState.me?.workspaces.orEmpty()

            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = BqtTheme.colors.status.warning.solid,
                    trackColor = Color.White.copy(alpha = 0.28f),
                )
            }
            ErrorBanner(error) { error = null }
            InfoBanner(infoMessage) { infoMessage = null }

            if (!canViewDashboard) {
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        Text("Tổng quan theo phân quyền", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                        Text(
                            "Tài khoản của bạn được phân quyền theo nhóm $boardPosition. Các mục được phép truy cập hiển thị ở thanh điều hướng phía dưới.",
                            style = BqtTheme.typography.bodySm,
                            color = BqtTheme.colors.text.secondary,
                        )
                    }
                }
            }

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

                if (canViewBuilding) {
                    BuildingOverviewSection(
                        buildingName = buildingTitle,
                        buildingAddress = buildingProfile?.address.orEmpty(),
                        buildingProfile = buildingProfile,
                        overview = d.building,
                        towers = towers,
                        onViewBuilding = { viewModel.selectTab(MainTab.Building) },
                        onSwitchWorkspace = if (isSystemAdmin && allWorkspaces.size > 1 && ws != null) {
                            { showWorkspaceSwitcher = true }
                        } else {
                            null
                        },
                    )
                }

                // 3. SỰ CỐ CẦN THEO DÕI: Box riêng, Xem hết, nút Thông báo sự cố
                if (canViewOps) {
                    IssuesOverviewSection(
                        openIssues = openIssuesPool,
                        totalOpenIssuesCount = d.openIssues,
                        canCreateIssue = canCreateIssue,
                        onViewAllIssues = { viewModel.openOverlay(OverlayDestination.OperationsIssues) },
                        onReportIssue = { showReportIssue = true },
                    )
                }

                // 4. BẢO TRÌ SỬA CHỮA: hiển thị 1 lịch được tạo gần nhất + nút Thêm lịch bảo trì sửa chữa
                if (canViewOps) {
                    MaintenanceOverviewSection(
                        records = maintenanceRecords,
                        systems = systems,
                        assets = assets,
                        canCreateMaintenance = canCreateMaintenance,
                        onViewAllMaintenance = { viewModel.openOverlay(OverlayDestination.Tasks(includeMaintenance = true)) },
                        onAddMaintenance = { viewModel.openOverlay(OverlayDestination.MaintenanceCreate()) },
                    )
                }

                // 5. TÀI CHÍNH: Biểu đồ thống kê 3 quỹ + 3 item chi tiết bên dưới
                if (canViewFinance) {
                    d.finance?.let { fin ->
                        FinanceOverviewChartSection(
                            finance = fin,
                            onOpenFinance = { viewModel.selectTab(MainTab.Finance) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showWorkspaceSwitcher) {
        WorkspaceSwitcherBottomSheet(
            workspaces = uiState.me?.workspaces.orEmpty(),
            selectedId = wsId,
            onSelect = { chosen ->
                showWorkspaceSwitcher = false
                viewModel.selectWorkspace(chosen.id)
                AppToastController.show("Đã chuyển sang ${chosen.name}.")
            },
            onManageAll = {
                showWorkspaceSwitcher = false
                viewModel.openOverlay(OverlayDestination.AdminBuildingInfo)
            },
            onDismiss = { showWorkspaceSwitcher = false },
        )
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
                if (isSystemAdmin && boardPosition != "Admin chung") {
                    BqtStatusPill(
                        text = "Admin",
                        tone = BqtTone.Warning,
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
    onSwitchWorkspace: (() -> Unit)? = null,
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

    val colors = BqtTheme.colors
    Surface(
        onClick = onViewBuilding,
        modifier = Modifier.fillMaxWidth(),
        shape = BqtTheme.radius.xlShape,
        color = colors.surface.surface.copy(alpha = 0.98f),
        shadowElevation = BqtTheme.elevation.raised,
        border = androidx.compose.foundation.BorderStroke(BqtTheme.strokes.card, colors.brand.primary.copy(alpha = 0.16f)),
    ) {
        Column(
            modifier = Modifier.padding(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = if (onSwitchWorkspace != null) 0.dp else 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(BqtTheme.radius.mdShape)
                        .background(
                            Brush.linearGradient(listOf(colors.brand.primaryHover, colors.brand.primary)),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        BqtIcons.Building.line,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        buildingName,
                        style = BqtTheme.typography.titleCard,
                        color = colors.text.primary,
                    )
                    if (buildingAddress.isNotBlank()) {
                        Text(
                            buildingAddress,
                            style = BqtTheme.typography.bodySm,
                            color = colors.text.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.brand.primarySubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        BqtIcons.ChevronRight.line,
                        contentDescription = "Xem chi tiết tòa nhà",
                        tint = colors.brand.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Highlighted architectural banner panel inside hero card (Electric Blue Design System)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BqtTheme.radius.lgShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0442A6), colors.brand.primary, colors.action.primaryGradientRight),
                        ),
                    )
                    .clickable(onClick = onViewBuilding)
                    .padding(16.dp),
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
                                style = BqtTheme.typography.titleGroup,
                                color = Color.White,
                            )
                            Text(
                                text = floorSummary,
                                style = BqtTheme.typography.bodySm,
                                color = Color(0xFFDCEBFF),
                            )
                        }
                        Surface(
                            shape = BqtTheme.radius.fullShape,
                            color = Color.White.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = "${overview.apartments} căn hộ",
                                style = BqtTheme.typography.labelBadge.tabular(),
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Tổng diện tích ở",
                                style = BqtTheme.typography.bodySm,
                                color = Color(0xFFDCEBFF),
                            )
                            Text(
                                "${formatSqm(totalResidentialArea)} m²",
                                style = BqtTheme.typography.titleCard.tabular(),
                                color = Color.White,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(30.dp)
                                .background(Color.White.copy(alpha = 0.24f)),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Tổng diện tích dịch vụ",
                                style = BqtTheme.typography.bodySm,
                                color = Color(0xFFDCEBFF),
                            )
                            Text(
                                "${formatSqm(totalServiceArea)} m²",
                                style = BqtTheme.typography.titleCard.tabular(),
                                color = colors.status.warning.solid,
                            )
                        }
                    }
                }
            }

            // 3 trạng thái hiển thị tại Trang chính: Chủ ở, Cho thuê, Chưa bàn giao
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BqtStatusPill("Chủ ở: ${overview.ownerOccupied}", BqtTone.Success)
                BqtStatusPill("Cho thuê: ${overview.rented}", BqtTone.Brand)
                BqtStatusPill("Chưa bàn giao: ${overview.notHandedOver}", BqtTone.Warning)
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
                            style = BqtTheme.typography.bodyMd,
                            color = colors.text.primary,
                        )
                    }
                    if (hotline.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Hotline: $hotline",
                                style = BqtTheme.typography.bodyMd.tabular(),
                                color = colors.text.primary,
                            )
                            InlineCallButton(
                                phone = hotline,
                                onCall = { dialPhoneNumber(context, hotline) },
                            )
                        }
                    }
                }
            }

            if (onSwitchWorkspace != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BqtDivider()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(BqtTheme.radius.smShape)
                            .clickable(onClick = onSwitchWorkspace)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Xem chung cư khác",
                            style = BqtTheme.typography.labelBtn,
                            color = colors.brand.primary,
                        )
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
    val colors = BqtTheme.colors
    val displayIssues = openIssues.take(2)
    BqtCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Sự cố cần theo dõi ($totalOpenIssuesCount)",
                style = BqtTheme.typography.titleCard,
                color = colors.text.primary,
            )
            TextButton(onClick = onViewAllIssues, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("Xem hết", style = BqtTheme.typography.labelBtn, color = colors.brand.primary)
                Spacer(Modifier.width(2.dp))
                Icon(BqtIcons.ChevronRight.line, contentDescription = null, tint = colors.brand.primary, modifier = Modifier.size(18.dp))
            }
        }

        if (displayIssues.isEmpty()) {
            Text(
                "Không có sự cố đang mở cần theo dõi.",
                style = BqtTheme.typography.bodySm,
                color = colors.text.secondary,
            )
        } else {
            displayIssues.forEachIndexed { index, issue ->
                val dotColor = when (issue.priority) {
                    "high" -> colors.status.danger.solid
                    "low" -> colors.text.tertiary
                    else -> colors.status.warning.solid
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BqtTheme.radius.smShape)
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
                            style = BqtTheme.typography.bodyMd,
                            fontWeight = FontWeight.Medium,
                            color = colors.text.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOf(issueStatusLabel(issue.status), issue.location)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        Text(meta, style = BqtTheme.typography.bodySm, color = colors.text.secondary)
                        PriorityPill(issue.priority)
                    }
                }
                if (index < displayIssues.lastIndex) {
                    BqtDivider()
                }
            }
        }

        if (canCreateIssue) {
            BqtSecondaryButton(
                text = "Thông báo sự cố",
                onClick = onReportIssue,
                leadingIcon = BqtIcons.Alert.line,
                fullWidth = true,
            )
        }
    }
}

@Composable
private fun MaintenanceOverviewSection(
    records: List<MaintenanceRecord>,
    systems: List<TechnicalSystem>,
    assets: List<AssetItem>,
    canCreateMaintenance: Boolean,
    onViewAllMaintenance: () -> Unit,
    onAddMaintenance: () -> Unit,
) {
    val colors = BqtTheme.colors
    val openRecords = records.filter { it.status in listOf("planned", "in_progress") }
    val overdueCount = openRecords.count { isMaintenanceOverdue(it) }
    val latestRecord = records.firstOrNull()

    BqtCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Bảo trì sửa chữa", style = BqtTheme.typography.titleCard, color = colors.text.primary)
                Text(
                    "Đang mở: ${openRecords.size} · Quá hạn: $overdueCount",
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = if (overdueCount > 0) colors.status.danger.onSubtle else colors.text.secondary,
                )
            }
            TextButton(onClick = onViewAllMaintenance, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("Xem hết", style = BqtTheme.typography.labelBtn, color = colors.brand.primary)
                Spacer(Modifier.width(2.dp))
                Icon(BqtIcons.ChevronRight.line, contentDescription = null, tint = colors.brand.primary, modifier = Modifier.size(18.dp))
            }
        }

        if (latestRecord == null) {
            Text(
                "Chưa có lịch bảo trì, sửa chữa nào.",
                style = BqtTheme.typography.bodySm,
                color = colors.text.secondary,
            )
        } else {
            MaintenanceFollowUpSummaryRow(
                record = latestRecord,
                systemName = resolveSystemName(latestRecord.systemId, latestRecord.assetId, systems, assets),
                showChevron = true,
                showOriginBadge = false,
                onClick = onViewAllMaintenance,
            )
        }

        if (canCreateMaintenance) {
            BqtSecondaryButton(
                text = "Thêm lịch bảo trì sửa chữa",
                onClick = onAddMaintenance,
                leadingIcon = BqtIcons.PlusCircle.line,
                fullWidth = true,
            )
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

    val colors = BqtTheme.colors
    BqtCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tài chính ${finance.year}", style = BqtTheme.typography.titleCard, color = colors.text.primary)
                Text(
                    "Thống kê tổng quan 3 quỹ",
                    style = BqtTheme.typography.bodySm,
                    color = colors.text.secondary,
                )
            }
            TextButton(onClick = onOpenFinance, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("Chi tiết", style = BqtTheme.typography.labelBtn, color = colors.brand.primary)
                Spacer(Modifier.width(2.dp))
                Icon(BqtIcons.ChevronRight.line, contentDescription = null, tint = colors.brand.primary, modifier = Modifier.size(18.dp))
            }
        }

        // Legend (Primary #076AF5 + Expense #F37021)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDotLabel("Số dư", colors.chart.fundPrimary)
            LegendDotLabel("Đã chi", colors.chart.expense)
        }

        // Biểu đồ cột thống kê 3 quỹ (không dùng stroke, corner >= 8dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BqtTheme.radius.mdShape)
                .background(colors.surface.canvas)
                .clickable(onClick = onOpenFinance)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                entries.forEach { item ->
                    Text(
                        text = formatVndCompact(item.availableOrRemaining),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = BqtTheme.typography.labelBadge.tabular(),
                        color = colors.chart.fundPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
            ) {
                val gridColor = colors.border.default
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
                val minNonZeroPx = 8.dp.toPx()
                val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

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
                            color = colors.chart.fundPrimary,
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
                            color = colors.chart.expense,
                            topLeft = Offset(rightBarX, size.height - spentHeight),
                            size = Size(barWidth, spentHeight),
                            cornerRadius = corner,
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth()) {
                entries.forEach { item ->
                    Text(
                        text = item.shortLabel,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = BqtTheme.typography.captionNav,
                        color = colors.text.secondary,
                        maxLines = 1,
                    )
                }
            }
        }

        // Chi tiết 3 quỹ bên dưới biểu đồ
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
                    Text(item.fullName, style = BqtTheme.typography.bodyMd, fontWeight = FontWeight.Medium, color = colors.text.primary)
                    Text(item.baseLabel, style = BqtTheme.typography.bodySm.tabular(), color = colors.text.secondary)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val spentSignedText = if (item.spentOrExpense > 0L) "-${formatVnd(item.spentOrExpense)}" else formatVnd(0L)
                    Text(
                        text = spentSignedText,
                        style = BqtTheme.typography.bodyMd.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.spentOrExpense > 0L) colors.status.danger.onSubtle else colors.text.secondary,
                    )
                    Text(
                        text = "${item.spentRatioText} ${item.ratioBaseNote}",
                        style = BqtTheme.typography.bodySm.tabular(),
                        color = colors.text.secondary,
                    )
                }
            }
            if (index < entries.lastIndex) {
                BqtDivider()
            }
        }
    }
}

@Composable
private fun LegendDotLabel(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
    }
}

@Composable
private fun AdminTransferConfirmationToast(
    transfer: AdminTransferRequest,
    processing: Boolean,
    onRespond: (Boolean) -> Unit,
) {
    val colors = BqtTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = BqtTheme.radius.lgShape,
        color = colors.surface.surface,
        shadowElevation = BqtTheme.elevation.floating,
        border = BorderStroke(BqtTheme.strokes.card, colors.status.warning.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(BqtTheme.spacing.space3),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(BqtTheme.radius.mdShape)
                        .background(colors.status.warning.subtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Admin,
                        contentDescription = null,
                        tint = colors.status.warning.onSubtle,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "Bạn chấp nhận chuyển giao quyền Admin từ ${transfer.fromUserName}",
                    style = BqtTheme.typography.bodyMd,
                    fontWeight = FontWeight.Medium,
                    color = colors.text.primary,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                BqtSecondaryButton(
                    text = "Từ chối",
                    enabled = !processing,
                    fullWidth = true,
                    onClick = { onRespond(false) },
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Đồng ý",
                    enabled = !processing,
                    loading = processing,
                    onClick = { onRespond(true) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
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
    val colors = BqtTheme.colors

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = BqtTheme.radius.lgShape,
        containerColor = colors.surface.surface,
        title = { Text("Thông báo sự cố", style = BqtTheme.typography.headingSection, color = colors.text.primary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BqtTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Tiêu đề sự cố *",
                    placeholder = "Mô tả ngắn gọn sự cố",
                )
                BqtTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = "Vị trí (Tháp / Tầng / Khu vực)",
                    placeholder = "Ví dụ: Tòa B1 - Tầng 12",
                )
                Text("Mức độ ưu tiên:", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("low", "medium", "high").forEach { p ->
                        BqtFilterChip(
                            label = priorityLabel(p),
                            selected = priority == p,
                            onClick = { priority = p },
                        )
                    }
                }
                BqtTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "Mô tả chi tiết",
                    placeholder = "Nhập thông tin bổ sung...",
                    singleLine = false,
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            BqtPrimaryButton(
                text = if (saving) "Đang gửi..." else "Gửi thông báo",
                enabled = !saving && title.isNotBlank(),
                loading = saving,
                fullWidth = false,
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
            )
        },
        dismissButton = {
            BqtSecondaryButton(
                text = "Hủy",
                enabled = !saving,
                onClick = onDismiss,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspaceSwitcherBottomSheet(
    workspaces: List<WorkspaceInfo>,
    selectedId: String,
    onSelect: (WorkspaceInfo) -> Unit,
    onManageAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(
                    start = BqtTheme.spacing.space5,
                    end = BqtTheme.spacing.space5,
                    top = BqtTheme.spacing.space2,
                    bottom = BqtTheme.spacing.space5,
                ),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Chọn chung cư (${workspaces.size})",
                    style = BqtTheme.typography.headingSection,
                    color = BqtTheme.colors.text.primary,
                )
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }
            workspaces.forEach { item ->
                val isSelected = item.id == selectedId
                Surface(
                    onClick = { onSelect(item) },
                    shape = BqtTheme.radius.lgShape,
                    color = if (isSelected) BqtTheme.colors.brand.primarySubtle else BqtTheme.colors.surface.surfaceSubtle,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else BqtTheme.strokes.card,
                        color = if (isSelected) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(BqtTheme.spacing.space3),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                    ) {
                        Icon(
                            imageVector = BqtIcons.Building.solid,
                            contentDescription = null,
                            tint = if (isSelected) BqtTheme.colors.brand.primary else BqtTheme.colors.text.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.name,
                                style = BqtTheme.typography.titleCard,
                                color = BqtTheme.colors.text.primary,
                            )
                            Text(
                                text = if (item.resolvedBoardPosition == "Admin chung") {
                                    "Truy cập với quyền Admin chung"
                                } else {
                                    "Vai trò BQT: ${item.resolvedBoardPosition}"
                                },
                                style = BqtTheme.typography.bodySm,
                                color = BqtTheme.colors.text.secondary,
                            )
                        }
                        if (isSelected) {
                            BqtStatusPill("Đang chọn", BqtTone.Brand)
                        }
                    }
                }
            }
            BqtSecondaryButton(
                text = "Quản lý chung cư & Tạo mới",
                onClick = onManageAll,
                fullWidth = true,
            )
        }
    }
}
