package com.buildinggovernance.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buildinggovernance.app.ui.*
import com.buildinggovernance.app.ui.components.AppToastOverlay
import com.buildinggovernance.app.ui.components.ErrorBanner
import com.buildinggovernance.app.ui.components.LocalTestModeBanner
import com.buildinggovernance.app.ui.designsystem.components.BqtFloatingBottomNavBar
import com.buildinggovernance.app.ui.designsystem.components.BqtNavDestination
import com.buildinggovernance.app.ui.designsystem.components.BqtPrimaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtSecondaryButton
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtDesignSystemTheme
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.screens.*

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<AppViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BqtDesignSystemTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var showSplash by rememberSaveable { mutableStateOf(true) }
                Box(Modifier.fillMaxSize()) {
                    BuildingGovernanceRoot(uiState = uiState, viewModel = viewModel)
                    AnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 320)),
                    ) {
                        AnimatedSplashScreen(
                            onFinished = { showSplash = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildingGovernanceRoot(uiState: AppUiState, viewModel: AppViewModel) {
    Surface(modifier = Modifier.fillMaxSize(), color = BqtTheme.colors.surface.canvas) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (BuildConfig.ALLOW_LOCAL_TEST && uiState.session != null) {
                LocalTestModeBanner(isSandbox = uiState.isInAppSandbox)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.session == null -> LoginScreen(viewModel)
                    uiState.loadingProfile && uiState.me == null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BqtTheme.colors.brand.primary)
                        }
                    }
                    uiState.profileError != null && uiState.me == null -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(BqtTheme.spacing.space6),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                "Không thể kết nối Workspace",
                                style = BqtTheme.typography.headingPage,
                                color = BqtTheme.colors.text.primary,
                            )
                            Spacer(Modifier.height(BqtTheme.spacing.space2))
                            ErrorBanner(uiState.profileError)
                            Spacer(Modifier.height(BqtTheme.spacing.space4))
                            BqtPrimaryButton(
                                text = "Thử lại",
                                onClick = { viewModel.loadProfile() },
                            )
                            Spacer(Modifier.height(BqtTheme.spacing.space2))
                            BqtSecondaryButton(
                                text = "Đăng xuất",
                                onClick = { viewModel.signOut() },
                                fullWidth = true,
                            )
                        }
                    }
                    uiState.activeWorkspace == null -> JoinWorkspaceScreen(uiState, viewModel)
                    else -> WorkspaceMainShell(uiState, viewModel)
                }
                AppToastOverlay(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 104.dp),
                )
            }
        }
    }
}

@Composable
private fun WorkspaceMainShell(uiState: AppUiState, viewModel: AppViewModel) {
    val overlay = uiState.overlay
    val showAdminTab = uiState.activeWorkspace?.isAdmin == true
    val showBuildingTab = viewModel.can("building", "view")
    val showOperationsTab = viewModel.can("operations", "view") ||
        viewModel.can("tasks", "view") ||
        viewModel.can("inspection", "view")
    val showFinanceTab = viewModel.can("finance", "view")

    LaunchedEffect(showAdminTab, showBuildingTab, showOperationsTab, showFinanceTab, uiState.currentTab) {
        val tabAllowed = when (uiState.currentTab) {
            MainTab.Home -> true
            MainTab.Building -> showBuildingTab
            MainTab.Operations -> showOperationsTab
            MainTab.Finance -> showFinanceTab
            MainTab.Admin -> showAdminTab
        }
        if (!tabAllowed) {
            viewModel.selectTab(MainTab.Home)
        }
    }

    BackHandler(enabled = overlay != OverlayDestination.None || uiState.currentTab != MainTab.Home) {
        if (overlay != OverlayDestination.None) {
            viewModel.closeOverlay()
        } else if (uiState.currentTab != MainTab.Home) {
            viewModel.selectTab(MainTab.Home)
        }
    }

    when (overlay) {
        is OverlayDestination.FloorApartments -> {
            FloorApartmentsScreen(
                uiState = uiState,
                viewModel = viewModel,
                towerId = overlay.towerId,
                towerCode = overlay.towerCode,
                floorId = overlay.floorId,
                floorNumber = overlay.floorNumber,
            ) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.TowerDetail -> {
            TowerDetailScreen(
                uiState = uiState,
                viewModel = viewModel,
                towerId = overlay.towerId,
            ) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.ApartmentForm -> {
            ApartmentFormScreen(
                uiState = uiState,
                viewModel = viewModel,
                apartmentId = overlay.apartmentId,
                defaultTowerId = overlay.towerId,
                defaultFloorId = overlay.floorId,
            ) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.Tasks -> {
            TasksScreen(uiState, viewModel, includeMaintenance = overlay.includeMaintenance) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.TaskCreate -> {
            TaskFormScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.TaskEdit -> {
            TaskFormScreen(uiState, viewModel, existing = overlay.task) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AccountSettings -> {
            AccountSettingsScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.HomeWallpaperSettings -> {
            HomeWallpaperSettingsScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.ChangePassword -> {
            ChangePasswordScreen(viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminBuildingInfo -> {
            AdminBuildingInfoScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminSystemFormat -> {
            AdminSystemFormatScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.FinanceFundDetail -> {
            FinanceFundDetailScreen(uiState, viewModel, overlay.fundKind) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.FundTransactionCreate -> {
            FundTransactionFormScreen(uiState, viewModel, fixedFund = overlay.fund) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.FundTransactionEdit -> {
            FundTransactionFormScreen(uiState, viewModel, fixedFund = overlay.fund, existing = overlay.transaction) {
                viewModel.closeOverlay()
            }
            return
        }
        OverlayDestination.FinanceMaintenanceDetail -> {
            FinanceMaintenanceDetailScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.MaintenanceSpendingList -> {
            MaintenanceSpendingListScreen(uiState, viewModel, year = overlay.year) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.MaintenanceSpendingCreate -> {
            MaintenanceSpendingFormScreen(uiState, viewModel, year = overlay.year) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.MaintenanceSpendingEdit -> {
            MaintenanceSpendingFormScreen(uiState, viewModel, year = overlay.year, existing = overlay.spending) {
                viewModel.closeOverlay()
            }
            return
        }
        OverlayDestination.OperationsSystems -> {
            OperationsSystemsScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.SystemCreate -> {
            SystemFormScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.SystemEdit -> {
            SystemFormScreen(uiState, viewModel, existing = overlay.system) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.OperationsMaintenance -> {
            OperationsMaintenanceScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.MaintenanceCreate -> {
            MaintenanceFormScreen(uiState, viewModel, defaultSystemId = overlay.defaultSystemId) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.MaintenanceEdit -> {
            MaintenanceFormScreen(uiState, viewModel, existing = overlay.record) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.OperationsIssues -> {
            OperationsIssuesScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.IssueCreate -> {
            IssueFormScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.IssueEdit -> {
            IssueFormScreen(uiState, viewModel, existing = overlay.issue) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.QuickCapture -> {
            QuickCaptureScreen(uiState, viewModel, overlay.initialType) { viewModel.closeOverlay() }
            return
        }
        is OverlayDestination.Attachments -> {
            AttachmentsScreen(
                uiState = uiState,
                viewModel = viewModel,
                relatedEntityType = overlay.entityType,
                relatedEntityId = overlay.entityId,
                relatedEntityLabel = overlay.label,
            ) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminMembers -> {
            AdminMembersScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminTransfer -> {
            AdminTransferScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminMemberAdd -> {
            AdminMemberAddScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminPermissionsMatrix -> {
            AdminPermissionsMatrixScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminCatalogs -> {
            AdminCatalogsScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminAudit -> {
            AdminAuditScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.AdminBackup -> {
            AdminBackupScreen(uiState, viewModel) { viewModel.closeOverlay() }
            return
        }
        OverlayDestination.None -> Unit
    }

    val destinations = buildList {
        add(BqtNavDestination(MainTab.Home.name, "Trang chính", BqtIcons.Home))
        if (showBuildingTab) {
            add(BqtNavDestination(MainTab.Building.name, "Tòa nhà", BqtIcons.Building))
        }
        if (showOperationsTab) {
            add(BqtNavDestination(MainTab.Operations.name, "Quản trị", BqtIcons.Operations))
        }
        if (showFinanceTab) {
            add(BqtNavDestination(MainTab.Finance.name, "Tài chính", BqtIcons.Finance))
        }
        if (showAdminTab) {
            add(BqtNavDestination(MainTab.Admin.name, "Admin", BqtIcons.AdminShield))
        }
    }
    val allowedIds = destinations.map { it.id }.toSet()
    val selectedTab = if (uiState.currentTab.name !in allowedIds) MainTab.Home else uiState.currentTab

    Scaffold(
        containerColor = BqtTheme.colors.surface.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BqtFloatingBottomNavBar(
                destinations = destinations,
                selectedId = selectedTab.name,
                onSelect = { id ->
                    val target = MainTab.entries.firstOrNull { it.name == id } ?: MainTab.Home
                    viewModel.selectTab(target)
                },
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                MainTab.Home -> HomeScreen(uiState, viewModel)
                MainTab.Building -> BuildingScreen(uiState, viewModel)
                MainTab.Finance -> FinanceScreen(uiState, viewModel)
                MainTab.Operations -> OperationsScreen(uiState, viewModel)
                MainTab.Admin -> if (showAdminTab) AdminSystemScreen(uiState, viewModel) else HomeScreen(uiState, viewModel)
            }
        }
    }
}
