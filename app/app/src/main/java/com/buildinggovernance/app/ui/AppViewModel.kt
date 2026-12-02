package com.buildinggovernance.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.data.AppBackend
import com.buildinggovernance.app.data.BackendFailure
import com.buildinggovernance.app.data.HttpAppBackend
import com.buildinggovernance.app.data.LocalTestBackend
import com.buildinggovernance.app.data.SessionStore
import com.buildinggovernance.app.model.AuthSession
import com.buildinggovernance.app.model.CatalogItem
import com.buildinggovernance.app.model.MeResponse
import com.buildinggovernance.app.model.WorkspaceInfo
import com.buildinggovernance.app.model.WorkspaceMember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab { Home, Building, Finance, Operations, More }

sealed class OverlayDestination {
    data object None : OverlayDestination()
    data object Tasks : OverlayDestination()
    data class QuickCapture(val initialType: String = "task") : OverlayDestination()
    data class Attachments(val entityType: String? = null, val entityId: String? = null, val label: String? = null) : OverlayDestination()
    data object AdminMembers : OverlayDestination()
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
    val catalogs: List<CatalogItem> = emptyList(),
    val assignees: List<WorkspaceMember> = emptyList(),
) {
    val activeWorkspace: WorkspaceInfo? get() = me?.workspaces?.firstOrNull()
    val workspaceId: String get() = activeWorkspace?.id.orEmpty()
    val isInAppSandbox: Boolean get() = BuildConfig.ALLOW_LOCAL_TEST && session?.useInAppSandbox == true
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val sessionStore = SessionStore(application.applicationContext)
    private val httpBackend = HttpAppBackend()

    private val _uiState = MutableStateFlow(AppUiState(session = sessionStore.read()))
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

    fun onAuthenticated(newSession: AuthSession) {
        sessionStore.save(newSession)
        _uiState.value = AppUiState(session = newSession, loadingProfile = true)
        loadProfile()
    }

    fun signOut() {
        sessionStore.clear()
        _uiState.value = AppUiState(session = null)
    }

    fun selectTab(tab: MainTab) {
        _uiState.value = _uiState.value.copy(currentTab = tab, overlay = OverlayDestination.None)
    }

    fun openOverlay(destination: OverlayDestination) {
        _uiState.value = _uiState.value.copy(overlay = destination)
    }

    fun closeOverlay() {
        _uiState.value = _uiState.value.copy(overlay = OverlayDestination.None)
    }

    fun can(module: String, action: String): Boolean =
        _uiState.value.activeWorkspace?.can(module, action) ?: false

    fun loadProfile() {
        val currentSession = _uiState.value.session ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadingProfile = true, profileError = null)
            try {
                val me = runAuthed { token, api -> api.me(token) }
                val wsId = me.workspaces.firstOrNull()?.id.orEmpty()
                val catalogs = if (wsId.isNotBlank()) runAuthed { token, api -> api.catalogs(token, wsId) } else emptyList()
                val assignees = if (wsId.isNotBlank()) runAuthed { token, api -> api.assignees(token, wsId) } else emptyList()
                _uiState.value = _uiState.value.copy(
                    me = me,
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
