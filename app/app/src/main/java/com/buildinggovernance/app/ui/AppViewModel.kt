package com.buildinggovernance.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.data.AppBackend
import com.buildinggovernance.app.data.BackendFailure
import com.buildinggovernance.app.data.BiometricCredential
import com.buildinggovernance.app.data.HttpAppBackend
import com.buildinggovernance.app.data.LocalTestBackend
import com.buildinggovernance.app.data.SessionStore
import com.buildinggovernance.app.model.AuthSession
import com.buildinggovernance.app.model.CatalogItem
import com.buildinggovernance.app.model.FundItem
import com.buildinggovernance.app.model.FundTransaction
import com.buildinggovernance.app.model.IssueItem
import com.buildinggovernance.app.model.MaintenanceRecord
import com.buildinggovernance.app.model.MaintenanceSpending
import com.buildinggovernance.app.model.MeResponse
import com.buildinggovernance.app.model.TaskItem
import com.buildinggovernance.app.model.TechnicalSystem
import com.buildinggovernance.app.model.UserProfile
import com.buildinggovernance.app.model.WorkspaceInfo
import com.buildinggovernance.app.model.WorkspaceMember
import com.buildinggovernance.app.ui.components.HomeWallpaperSettings
import com.buildinggovernance.app.ui.components.SystemFormatRegistry
import com.buildinggovernance.app.ui.components.SystemFormatSettings
import com.buildinggovernance.app.ui.components.cleanupUnusedWallpaperFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab { Home, Building, Finance, Operations, Admin }

sealed class OverlayDestination {
    data object None : OverlayDestination()
    data class FloorApartments(
        val towerId: String,
        val towerCode: String,
        val floorId: String,
        val floorNumber: Int,
    ) : OverlayDestination()
    data class TowerDetail(val towerId: String) : OverlayDestination()
    data class ApartmentForm(
        val apartmentId: String? = null,
        val towerId: String = "",
        val floorId: String? = null,
    ) : OverlayDestination()
    data class Tasks(val includeMaintenance: Boolean = false) : OverlayDestination()
    data object TaskCreate : OverlayDestination()
    data class TaskEdit(val task: TaskItem) : OverlayDestination()
    data object AccountSettings : OverlayDestination()
    data object HomeWallpaperSettings : OverlayDestination()
    data object ChangePassword : OverlayDestination()
    data object AdminBuildingInfo : OverlayDestination()
    data class AdminBuildingDetail(val workspaceId: String) : OverlayDestination()
    data class AdminBuildingEdit(val workspaceId: String) : OverlayDestination()
    data object AdminSystemFormat : OverlayDestination()
    data class FinanceFundDetail(val fundKind: String) : OverlayDestination()
    data class FundTransactionCreate(val fund: FundItem) : OverlayDestination()
    data class FundTransactionEdit(val fund: FundItem, val transaction: FundTransaction) : OverlayDestination()
    data object FinanceMaintenanceDetail : OverlayDestination()
    data class MaintenanceSpendingList(val year: Int) : OverlayDestination()
    data class MaintenanceSpendingCreate(val year: Int) : OverlayDestination()
    data class MaintenanceSpendingEdit(val year: Int, val spending: MaintenanceSpending) : OverlayDestination()
    data object OperationsSystems : OverlayDestination()
    data object SystemCreate : OverlayDestination()
    data class SystemEdit(val system: TechnicalSystem) : OverlayDestination()
    data object OperationsMaintenance : OverlayDestination()
    data class MaintenanceCreate(val defaultSystemId: String = "") : OverlayDestination()
    data class MaintenanceEdit(val record: MaintenanceRecord) : OverlayDestination()
    data object OperationsIssues : OverlayDestination()
    data object IssueCreate : OverlayDestination()
    data class IssueEdit(val issue: IssueItem) : OverlayDestination()
    data class QuickCapture(val initialType: String = "task") : OverlayDestination()
    data class Attachments(val entityType: String? = null, val entityId: String? = null, val label: String? = null) : OverlayDestination()
    data object AdminMembers : OverlayDestination()
    data object AdminTransfer : OverlayDestination()
    data class AdminMemberAdd(val workspaceId: String = "") : OverlayDestination()
    data object AdminPermissionsMatrix : OverlayDestination()
    data object AdminCatalogs : OverlayDestination()
    data object AdminAudit : OverlayDestination()
    data object AdminBackup : OverlayDestination()
}

data class AppUiState(
    val session: AuthSession? = null,
    val me: MeResponse? = null,
    val loadingProfile: Boolean = false,
    val profileError: String? = null,
    val currentTab: MainTab = MainTab.Home,
    val overlay: OverlayDestination = OverlayDestination.None,
    val overlayBackStack: List<OverlayDestination> = emptyList(),
    val selectedWorkspaceId: String = "",
    val selectedBuildingTowerId: String = "",
    val transientNotice: String? = null,
    val catalogs: List<CatalogItem> = emptyList(),
    val assignees: List<WorkspaceMember> = emptyList(),
    val biometricCredential: BiometricCredential? = null,
    val formatSettings: SystemFormatSettings = SystemFormatSettings(),
    val homeWallpaper: HomeWallpaperSettings = HomeWallpaperSettings(),
) {
    val activeWorkspace: WorkspaceInfo?
        get() = me?.workspaces?.firstOrNull { it.id == selectedWorkspaceId } ?: me?.workspaces?.firstOrNull()
    val workspaceId: String get() = activeWorkspace?.id.orEmpty()
    val isInAppSandbox: Boolean get() = BuildConfig.ALLOW_LOCAL_TEST && session?.useInAppSandbox == true
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val sessionStore = SessionStore(application.applicationContext)
    private val httpBackend = HttpAppBackend()
    private var inMemoryPassword: String? = null

    private val _uiState = MutableStateFlow(
        run {
            val savedFormat = sessionStore.readFormatSettings()
            SystemFormatRegistry.update(savedFormat)
            AppUiState(
                session = sessionStore.read(),
                biometricCredential = sessionStore.readBiometricCredential(),
                formatSettings = savedFormat,
                homeWallpaper = sessionStore.readHomeWallpaperSettings(),
            )
        },
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val backend: AppBackend
        get() = if (_uiState.value.isInAppSandbox) LocalTestBackend else httpBackend

    fun backendFor(useInAppSandbox: Boolean): AppBackend =
        if (BuildConfig.ALLOW_LOCAL_TEST && useInAppSandbox) LocalTestBackend else httpBackend

    init {
        if (_uiState.value.session != null) {
            loadProfile()
        }
    }

    fun onAuthenticated(newSession: AuthSession, loginEmail: String? = null, loginPassword: String? = null) {
        inMemoryPassword = loginPassword
        sessionStore.save(newSession)
        val existingBio = sessionStore.readBiometricCredential()
        val updatedBio = if (
            existingBio != null &&
            loginEmail != null &&
            loginPassword != null &&
            existingBio.email.equals(loginEmail.trim(), ignoreCase = true)
        ) {
            existingBio.copy(password = loginPassword, useInAppSandbox = newSession.useInAppSandbox).also {
                sessionStore.saveBiometricCredential(it)
            }
        } else {
            existingBio
        }
        _uiState.value = AppUiState(
            session = newSession,
            loadingProfile = true,
            biometricCredential = updatedBio,
            formatSettings = _uiState.value.formatSettings,
            homeWallpaper = _uiState.value.homeWallpaper,
        )
        loadProfile()
    }

    fun signOut() {
        inMemoryPassword = null
        sessionStore.clear()
        _uiState.value = AppUiState(
            session = null,
            biometricCredential = sessionStore.readBiometricCredential(),
            formatSettings = _uiState.value.formatSettings,
            homeWallpaper = _uiState.value.homeWallpaper,
        )
    }

    fun updateFormatSettings(settings: SystemFormatSettings) {
        val normalized = settings.copy(
            dateFormat = settings.dateFormat.ifBlank { com.buildinggovernance.app.ui.components.SystemDateFormat.DD_MM_YYYY.pattern },
            currencyUnit = settings.currencyUnit.trim().ifBlank { "VND" },
            decimalPlaces = settings.decimalPlaces.coerceIn(0, 2),
        )
        sessionStore.saveFormatSettings(normalized)
        SystemFormatRegistry.update(normalized)
        _uiState.value = _uiState.value.copy(formatSettings = normalized)
    }

    fun updateHomeWallpaper(settings: HomeWallpaperSettings) {
        sessionStore.saveHomeWallpaperSettings(settings)
        val normalized = sessionStore.readHomeWallpaperSettings()
        val keep = if (normalized.isCustomPhoto) setOf(normalized.customImagePath) else emptySet()
        cleanupUnusedWallpaperFiles(getApplication(), keepPaths = keep)
        _uiState.value = _uiState.value.copy(homeWallpaper = normalized)
    }

    fun resetHomeWallpaper() {
        val defaults = HomeWallpaperSettings()
        sessionStore.saveHomeWallpaperSettings(defaults)
        cleanupUnusedWallpaperFiles(getApplication(), keepPaths = emptySet())
        _uiState.value = _uiState.value.copy(homeWallpaper = defaults)
    }

    fun needsPasswordForBiometric(): Boolean = inMemoryPassword.isNullOrBlank()

    fun isBiometricEnabledForCurrentUser(): Boolean {
        val bio = _uiState.value.biometricCredential ?: return false
        val email = _uiState.value.me?.user?.email.orEmpty()
        return email.isNotBlank() &&
            bio.email.equals(email, ignoreCase = true) &&
            bio.useInAppSandbox == _uiState.value.isInAppSandbox
    }

    suspend fun enableBiometricLogin(confirmedPassword: String? = null) {
        val state = _uiState.value
        val email = state.me?.user?.email.orEmpty()
        if (email.isBlank()) throw BackendFailure(400, "Không xác định được tài khoản đang đăng nhập.")
        val passwordToUse = confirmedPassword?.ifBlank { null } ?: inMemoryPassword
            ?: throw BackendFailure(400, "Cần nhập mật khẩu để liên kết TouchID/FaceID.")
        val useSandbox = state.isInAppSandbox
        if (!confirmedPassword.isNullOrBlank()) {
            withContext(Dispatchers.IO) { backendFor(useSandbox).signIn(email, passwordToUse) }
        }
        inMemoryPassword = passwordToUse
        val displayName = state.me?.user?.displayName?.ifBlank { null }
            ?: state.assignees.firstOrNull { it.userId == state.me?.user?.id }?.displayName.orEmpty()
        val cred = BiometricCredential(
            email = email,
            password = passwordToUse,
            displayName = displayName,
            useInAppSandbox = useSandbox,
        )
        sessionStore.saveBiometricCredential(cred)
        _uiState.value = _uiState.value.copy(biometricCredential = cred)
    }

    fun disableBiometricLogin() {
        sessionStore.clearBiometricCredential()
        _uiState.value = _uiState.value.copy(biometricCredential = null)
    }

    suspend fun updateMyProfile(
        displayName: String? = null,
        phone: String? = null,
        avatarUrl: String? = null,
        clearAvatar: Boolean = false,
    ): UserProfile {
        val updated = runAuthed { token, api ->
            api.updateMyProfile(token, displayName = displayName, phone = phone, avatarUrl = avatarUrl, clearAvatar = clearAvatar)
        }
        val currentMe = _uiState.value.me
        if (currentMe != null) {
            _uiState.value = _uiState.value.copy(
                me = currentMe.copy(
                    user = updated.copy(
                        email = updated.email.ifBlank { currentMe.user.email },
                        displayName = updated.displayName.ifBlank { currentMe.user.displayName },
                        phone = if (phone != null) updated.phone else updated.phone.ifBlank { currentMe.user.phone },
                        avatarUrl = if (clearAvatar) "" else updated.avatarUrl.ifBlank { currentMe.user.avatarUrl },
                    ),
                ),
            )
        }
        val bio = sessionStore.readBiometricCredential()
        if (bio != null && bio.email.equals(updated.email, ignoreCase = true) && updated.displayName.isNotBlank()) {
            val nextBio = bio.copy(displayName = updated.displayName)
            sessionStore.saveBiometricCredential(nextBio)
            _uiState.value = _uiState.value.copy(biometricCredential = nextBio)
        }
        refreshAssignees()
        return updated
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        runAuthed { token, api -> api.changePassword(token, currentPassword, newPassword) }
        inMemoryPassword = newPassword
        val email = _uiState.value.me?.user?.email.orEmpty()
        val bio = sessionStore.readBiometricCredential()
        if (bio != null && email.isNotBlank() && bio.email.equals(email, ignoreCase = true)) {
            val updatedBio = bio.copy(password = newPassword)
            sessionStore.saveBiometricCredential(updatedBio)
            _uiState.value = _uiState.value.copy(biometricCredential = updatedBio)
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.value = _uiState.value.copy(
            currentTab = tab,
            overlay = OverlayDestination.None,
            overlayBackStack = emptyList(),
        )
    }

    fun selectBuildingTower(towerId: String) {
        _uiState.value = _uiState.value.copy(selectedBuildingTowerId = towerId)
    }

    fun postNotice(message: String) {
        _uiState.value = _uiState.value.copy(transientNotice = message)
    }

    fun clearNotice() {
        if (_uiState.value.transientNotice != null) {
            _uiState.value = _uiState.value.copy(transientNotice = null)
        }
    }

    fun openOverlay(destination: OverlayDestination) {
        val current = _uiState.value.overlay
        val nextStack = if (current != OverlayDestination.None && current != destination) {
            _uiState.value.overlayBackStack + current
        } else {
            _uiState.value.overlayBackStack
        }
        _uiState.value = _uiState.value.copy(overlay = destination, overlayBackStack = nextStack)
    }

    fun closeOverlay() {
        val stack = _uiState.value.overlayBackStack
        if (stack.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(
                overlay = stack.last(),
                overlayBackStack = stack.dropLast(1),
            )
        } else {
            _uiState.value = _uiState.value.copy(overlay = OverlayDestination.None)
        }
    }

    fun can(module: String, action: String): Boolean =
        _uiState.value.activeWorkspace?.can(module, action) ?: false

    fun canAssignTasks(): Boolean =
        _uiState.value.activeWorkspace?.canAssignTasks ?: false

    fun selectWorkspace(workspaceId: String, clearOverlay: Boolean = true) {
        val target = _uiState.value.me?.workspaces?.firstOrNull { it.id == workspaceId } ?: return
        if (target.id == _uiState.value.workspaceId) {
            if (clearOverlay) {
                _uiState.value = _uiState.value.copy(
                    overlay = OverlayDestination.None,
                    overlayBackStack = emptyList(),
                )
            }
            return
        }
        _uiState.value = _uiState.value.copy(
            selectedWorkspaceId = target.id,
            selectedBuildingTowerId = "",
            overlay = if (clearOverlay) OverlayDestination.None else _uiState.value.overlay,
            overlayBackStack = if (clearOverlay) emptyList() else _uiState.value.overlayBackStack,
            catalogs = emptyList(),
            assignees = emptyList(),
        )
        refreshCatalogs()
        refreshAssignees()
    }

    fun loadProfile() {
        val currentSession = _uiState.value.session ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadingProfile = true, profileError = null)
            try {
                val me = runAuthed { token, api -> api.me(token) }
                val preferredId = _uiState.value.selectedWorkspaceId
                val resolvedWs = me.workspaces.firstOrNull { it.id == preferredId } ?: me.workspaces.firstOrNull()
                val wsId = resolvedWs?.id.orEmpty()
                val catalogs = if (wsId.isNotBlank()) runAuthed { token, api -> api.catalogs(token, wsId) } else emptyList()
                val assignees = if (wsId.isNotBlank()) runAuthed { token, api -> api.assignees(token, wsId) } else emptyList()
                _uiState.value = _uiState.value.copy(
                    me = me,
                    selectedWorkspaceId = wsId,
                    catalogs = catalogs,
                    assignees = assignees,
                    loadingProfile = false,
                    profileError = null,
                )
            } catch (failure: Exception) {
                if (failure is BackendFailure && failure.status == 401) {
                    signOut()
                } else {
                    _uiState.value = _uiState.value.copy(
                        loadingProfile = false,
                        profileError = failure.message ?: "Không thể tải thông tin workspace.",
                    )
                }
            }
        }
    }

    fun refreshCatalogs() {
        val wsId = _uiState.value.workspaceId
        if (wsId.isBlank()) return
        viewModelScope.launch {
            runCatching { runAuthed { token, api -> api.catalogs(token, wsId) } }
                .onSuccess { list -> _uiState.value = _uiState.value.copy(catalogs = list) }
        }
    }

    fun refreshAssignees() {
        val wsId = _uiState.value.workspaceId
        if (wsId.isBlank()) return
        viewModelScope.launch {
            runCatching { runAuthed { token, api -> api.assignees(token, wsId) } }
                .onSuccess { list -> _uiState.value = _uiState.value.copy(assignees = list) }
        }
    }

    fun refreshPendingTransfer() {
        val wsId = _uiState.value.workspaceId
        val currentMe = _uiState.value.me ?: return
        if (wsId.isBlank()) return
        viewModelScope.launch {
            runCatching { runAuthed { token, api -> api.adminTransferStatus(token, wsId) } }
                .onSuccess { req ->
                    val latestMe = _uiState.value.me ?: currentMe
                    val nextWorkspaces = latestMe.workspaces.map { ws ->
                        if (ws.id == wsId) ws.copy(pendingAdminTransfer = req) else ws
                    }
                    _uiState.value = _uiState.value.copy(me = latestMe.copy(workspaces = nextWorkspaces))
                }
        }
    }

    suspend fun <T> runAuthed(block: (accessToken: String, api: AppBackend) -> T): T {
        val current = _uiState.value.session ?: throw BackendFailure(401, "Vui lòng đăng nhập.")
        val api = backendFor(current.useInAppSandbox)
        val activeSession = withContext(Dispatchers.IO) {
            if (current.expiresAt <= System.currentTimeMillis() / 1000 + 60) {
                val refreshed = api.refresh(current)
                sessionStore.save(refreshed)
                _uiState.value = _uiState.value.copy(session = refreshed)
                refreshed
            } else {
                current
            }
        }
        return try {
            withContext(Dispatchers.IO) { block(activeSession.accessToken, api) }
        } catch (err: BackendFailure) {
            if (err.status == 401) {
                val retried = try {
                    withContext(Dispatchers.IO) {
                        val refreshed = api.refresh(activeSession)
                        sessionStore.save(refreshed)
                        _uiState.value = _uiState.value.copy(session = refreshed)
                        block(refreshed.accessToken, api)
                    }
                } catch (_: Exception) {
                    signOut()
                    throw BackendFailure(401, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
                }
                retried
            } else {
                throw err
            }
        }
    }
}
