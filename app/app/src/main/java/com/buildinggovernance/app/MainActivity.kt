package com.buildinggovernance.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buildinggovernance.app.ui.*
import com.buildinggovernance.app.ui.components.AppIcons
import com.buildinggovernance.app.ui.components.ErrorBanner
import com.buildinggovernance.app.ui.components.LocalTestModeBanner
import com.buildinggovernance.app.ui.screens.*
import com.buildinggovernance.app.ui.theme.BuildingGovernanceTheme

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<AppViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BuildingGovernanceTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                BuildingGovernanceRoot(uiState = uiState, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun BuildingGovernanceRoot(uiState: AppUiState, viewModel: AppViewModel) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (BuildConfig.ALLOW_LOCAL_TEST && uiState.session != null) {
                LocalTestModeBanner(isSandbox = uiState.isInAppSandbox)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.session == null -> LoginScreen(viewModel)
                    uiState.loadingProfile && uiState.me == null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    uiState.profileError != null && uiState.me == null -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("Không thể kết nối Workspace", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(8.dp))
                            ErrorBanner(uiState.profileError)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { viewModel.loadProfile() }) { Text("Thử lại") }
                            TextButton(onClick = { viewModel.signOut() }) { Text("Đăng xuất") }
                        }
                    }
                    uiState.activeWorkspace == null -> JoinWorkspaceScreen(uiState, viewModel)
                    else -> WorkspaceMainShell(uiState, viewModel)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceMainShell(uiState: AppUiState, viewModel: AppViewModel) {
    val overlay = uiState.overlay

    BackHandler(enabled = overlay != OverlayDestination.None || uiState.currentTab != MainTab.Home) {
        if (overlay != OverlayDestination.None) {
            viewModel.closeOverlay()
        } else if (uiState.currentTab != MainTab.Home) {
            viewModel.selectTab(MainTab.Home)
        }
    }

    when (overlay) {
        OverlayDestination.Tasks -> {
            TasksScreen(uiState, viewModel) { viewModel.closeOverlay() }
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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.openOverlay(OverlayDestination.QuickCapture("task")) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(AppIcons.Add, contentDescription = "Ghi nhanh")
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = uiState.currentTab == MainTab.Home,
                    onClick = { viewModel.selectTab(MainTab.Home) },
                    icon = { Icon(AppIcons.Home, contentDescription = "Home") },
                    label = { Text("Home") },
                )
                NavigationBarItem(
                    selected = uiState.currentTab == MainTab.Building,
                    onClick = { viewModel.selectTab(MainTab.Building) },
                    icon = { Icon(AppIcons.Building, contentDescription = "Tòa nhà") },
                    label = { Text("Tòa nhà") },
                )
                NavigationBarItem(
                    selected = uiState.currentTab == MainTab.Finance,
                    onClick = { viewModel.selectTab(MainTab.Finance) },
                    icon = { Icon(AppIcons.Finance, contentDescription = "Tài chính") },
                    label = { Text("Tài chính") },
                )
                NavigationBarItem(
                    selected = uiState.currentTab == MainTab.Operations,
                    onClick = { viewModel.selectTab(MainTab.Operations) },
                    icon = { Icon(AppIcons.Operations, contentDescription = "Vận hành") },
                    label = { Text("Vận hành") },
                )
                NavigationBarItem(
                    selected = uiState.currentTab == MainTab.More,
                    onClick = { viewModel.selectTab(MainTab.More) },
                    icon = { Icon(AppIcons.More, contentDescription = "Khác") },
                    label = { Text("Khác") },
                )
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (uiState.currentTab) {
                MainTab.Home -> HomeScreen(uiState, viewModel)
                MainTab.Building -> BuildingScreen(uiState, viewModel)
                MainTab.Finance -> FinanceScreen(uiState, viewModel)
                MainTab.Operations -> OperationsScreen(uiState, viewModel)
                MainTab.More -> MoreScreen(uiState, viewModel)
            }
        }
    }
}
