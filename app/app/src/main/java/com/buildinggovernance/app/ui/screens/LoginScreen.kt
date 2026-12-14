package com.buildinggovernance.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.data.LocalTestBackend
import com.buildinggovernance.app.model.AuthSession
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.components.AppIcons
import com.buildinggovernance.app.ui.components.ErrorBanner
import com.buildinggovernance.app.ui.components.checkBiometricAvailability
import com.buildinggovernance.app.ui.components.launchBiometricPrompt
import com.buildinggovernance.app.ui.designsystem.components.BqtCard
import com.buildinggovernance.app.ui.designsystem.components.BqtFilterChip
import com.buildinggovernance.app.ui.designsystem.components.BqtPrimaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtSecondaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtTextField
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LoginScreen(viewModel: AppViewModel) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val biometricCred = uiState.biometricCredential
    val biometricAvailability = remember(context) { checkBiometricAvailability(context) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var invitationCode by remember { mutableStateOf("") }
    var creatingAccount by remember { mutableStateOf(false) }
    var useInAppSandbox by remember { mutableStateOf(BuildConfig.ALLOW_LOCAL_TEST && !BuildConfig.HAS_CLOUD_SECRETS) }
    var isSubmitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun executeLogin() {
        val cleanEmail = email.trim()
        isSubmitting = true
        error = null
        val api = viewModel.backendFor(useInAppSandbox)
        scope.launch {
            try {
                if (!creatingAccount) {
                    val session: AuthSession = withContext(Dispatchers.IO) { api.signIn(cleanEmail, password) }
                    viewModel.onAuthenticated(session, loginEmail = cleanEmail, loginPassword = password)
                } else {
                    val created = withContext(Dispatchers.IO) { api.createAccount(cleanEmail, password) }
                    if (created == null) {
                        error = "Tài khoản đã được tạo. Hãy xác nhận email, đăng nhập rồi nhập mã mời."
                    } else {
                        withContext(Dispatchers.IO) { api.acceptInvitation(created.accessToken, invitationCode) }
                        viewModel.onAuthenticated(created, loginEmail = cleanEmail, loginPassword = password)
                    }
                }
            } catch (failure: Exception) {
                error = failure.message ?: "Không thể hoàn thành đăng nhập."
            } finally {
                isSubmitting = false
            }
        }
    }

    fun executeBiometricLogin() {
        val cred = biometricCred ?: return
        launchBiometricPrompt(
            context = context,
            title = "Đăng nhập Building Governance",
            subtitle = cred.displayName.ifBlank { cred.email },
            onSuccess = {
                isSubmitting = true
                error = null
                val api = viewModel.backendFor(cred.useInAppSandbox)
                scope.launch {
                    try {
                        val session = withContext(Dispatchers.IO) { api.signIn(cred.email, cred.password) }
                        viewModel.onAuthenticated(session, loginEmail = cred.email, loginPassword = cred.password)
                    } catch (failure: Exception) {
                        error = failure.message ?: "Đăng nhập bằng TouchID/FaceID thất bại. Vui lòng dùng mật khẩu."
                    } finally {
                        isSubmitting = false
                    }
                }
            },
            onError = { error = it },
        )
    }

    var pendingAction by remember { mutableStateOf("password") }
    val localNetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (pendingAction == "biometric") executeBiometricLogin() else executeLogin()
        } else {
            error = "Cần cấp quyền Mạng cục bộ (Local Network) trên Android 17 để kết nối tới Local Test Server."
        }
    }

    fun submitAuth() {
        val needsLocalNetPerm = BuildConfig.ALLOW_LOCAL_TEST &&
            !useInAppSandbox &&
            Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        if (needsLocalNetPerm) {
            pendingAction = "password"
            localNetLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            executeLogin()
        }
    }

    val colors = BqtTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(BqtTheme.spacing.space6),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Building Governance", style = BqtTheme.typography.headingPage, color = colors.text.primary)
        Spacer(Modifier.height(BqtTheme.spacing.space2))
        Text(
            "Đăng nhập để truy cập workspace Ban Quản trị dùng chung.",
            style = BqtTheme.typography.bodyLg,
            color = colors.text.secondary,
        )
        Spacer(Modifier.height(BqtTheme.spacing.space5))

        if (BuildConfig.ALLOW_LOCAL_TEST) {
            BqtCard(modifier = Modifier.padding(bottom = BqtTheme.spacing.space4)) {
                Text("Môi trường Test Local (Chưa deploy)", style = BqtTheme.typography.titleGroup, color = colors.text.primary)
                Text(
                    if (useInAppSandbox) {
                        "Đang chọn: Dữ liệu test cục bộ trên máy (không cần bật server)."
                    } else {
                        "Đang chọn: Kết nối HTTP tới ${BuildConfig.API_BASE_URL} (bật Local Server hoặc Cloud)."
                    },
                    style = BqtTheme.typography.bodySm,
                    color = colors.text.secondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text("Dùng dữ liệu test trên máy", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
                    Switch(checked = useInAppSandbox, onCheckedChange = { useInAppSandbox = it; error = null })
                }
                Text(
                    "Điền nhanh tài khoản test (${LocalTestBackend.TEST_PASSWORD}):",
                    style = BqtTheme.typography.labelBadge,
                    color = colors.text.secondary,
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Admin (Trưởng ban)" to "owner@bqt.local",
                        "Phó ban" to "admin@bqt.local",
                        "Thành viên (Kỹ thuật)" to "editor@bqt.local",
                        "Thành viên (Xem)" to "viewer@bqt.local",
                        "Chưa vào WS" to "outsider@bqt.local",
                    ).forEach { (label, mail) ->
                        BqtFilterChip(
                            label = label,
                            selected = !creatingAccount &&
                                email.trim().equals(mail, ignoreCase = true) &&
                                password == LocalTestBackend.TEST_PASSWORD,
                            onClick = {
                                email = mail
                                password = LocalTestBackend.TEST_PASSWORD
                                creatingAccount = false
                                error = null
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                        )
                    }
                }
            }
        }

        val canSubmitForm = !isSubmitting && email.isNotBlank() && password.isNotBlank() && (!creatingAccount || invitationCode.isNotBlank())
        BqtTextField(
            value = email,
            onValueChange = { email = it; error = null },
            label = "Email",
            placeholder = "example@bqt.vn",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        )
        Spacer(Modifier.height(BqtTheme.spacing.space3))
        BqtTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = "Mật khẩu",
            placeholder = "Nhập mật khẩu",
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(
                    onClick = { showPassword = !showPassword },
                    modifier = Modifier.bqtMinTouchTarget(),
                ) {
                    Icon(
                        imageVector = if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                        contentDescription = if (showPassword) "Ẩn mật khẩu" else "Hiện mật khẩu",
                        tint = colors.text.tertiary,
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = if (creatingAccount) ImeAction.Next else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    if (canSubmitForm) submitAuth()
                },
            ),
        )
        if (creatingAccount) {
            Spacer(Modifier.height(BqtTheme.spacing.space3))
            BqtTextField(
                value = invitationCode,
                onValueChange = { invitationCode = it.trim(); error = null },
                label = "Mã mời từ Owner/Admin",
                placeholder = "Nhập mã mời",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (canSubmitForm) submitAuth()
                    },
                ),
            )
        }

        Spacer(Modifier.height(BqtTheme.spacing.space4))
        ErrorBanner(error) { error = null }

        BqtPrimaryButton(
            text = if (creatingAccount) "Tạo tài khoản và tham gia" else "Đăng nhập",
            enabled = canSubmitForm,
            loading = isSubmitting,
            onClick = {
                focusManager.clearFocus()
                keyboardController?.hide()
                submitAuth()
            },
        )
        if (!creatingAccount && biometricCred != null && biometricAvailability.canAuthenticate) {
            Spacer(Modifier.height(BqtTheme.spacing.space2))
            BqtSecondaryButton(
                text = "TouchID/FaceID · ${biometricCred.displayName.ifBlank { biometricCred.email }}",
                enabled = !isSubmitting,
                leadingIcon = AppIcons.Fingerprint,
                fullWidth = true,
                onClick = {
                    val needsLocalNetPerm = BuildConfig.ALLOW_LOCAL_TEST &&
                        !biometricCred.useInAppSandbox &&
                        Build.VERSION.SDK_INT >= 37 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
                    if (needsLocalNetPerm) {
                        pendingAction = "biometric"
                        localNetLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    } else {
                        executeBiometricLogin()
                    }
                },
            )
        }
        Spacer(Modifier.height(BqtTheme.spacing.space2))
        TextButton(onClick = { creatingAccount = !creatingAccount; error = null }) {
            Text(
                if (creatingAccount) "Đã có tài khoản? Đăng nhập" else "Tạo tài khoản mới bằng mã mời",
                style = BqtTheme.typography.labelBtn,
                color = colors.brand.primary,
            )
        }
        Spacer(Modifier.height(BqtTheme.spacing.space2))
        Text(
            "Mọi nghiệp vụ đều yêu cầu đăng nhập. Ứng dụng không hỗ trợ chế độ khách hay sửa dữ liệu ngoại tuyến.",
            style = BqtTheme.typography.bodySm,
            color = colors.text.secondary,
        )
    }
}

@Composable
fun JoinWorkspaceScreen(uiState: AppUiState, viewModel: AppViewModel) {
    var invitationCode by remember { mutableStateOf("") }
    var accepting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val colors = BqtTheme.colors

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(BqtTheme.spacing.space6),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Chờ tham gia Workspace", style = BqtTheme.typography.headingPage, color = colors.text.primary)
        Spacer(Modifier.height(BqtTheme.spacing.space2))
        Text("Đã đăng nhập: ${uiState.me?.user?.email.orEmpty()}", style = BqtTheme.typography.bodyMd, color = colors.text.primary)
        Spacer(Modifier.height(BqtTheme.spacing.space3))
        Text(
            "Tài khoản của bạn chưa thuộc workspace tòa nhà nào. Nhập mã mời một lần do Owner/Admin cấp.",
            style = BqtTheme.typography.bodyLg,
            color = colors.text.secondary,
        )
        Spacer(Modifier.height(BqtTheme.spacing.space4))
        BqtTextField(
            value = invitationCode,
            onValueChange = { invitationCode = it.trim(); error = null },
            label = "Mã mời (64 ký tự)",
            placeholder = "Dán mã mời tại đây",
        )
        Spacer(Modifier.height(BqtTheme.spacing.space3))
        ErrorBanner(error) { error = null }
        BqtPrimaryButton(
            text = if (accepting) "Đang xử lý…" else "Tham gia workspace",
            enabled = invitationCode.isNotBlank() && !accepting,
            loading = accepting,
            onClick = {
                accepting = true
                error = null
                scope.launch {
                    try {
                        viewModel.runAuthed { token, api -> api.acceptInvitation(token, invitationCode) }
                        invitationCode = ""
                        viewModel.loadProfile()
                    } catch (failure: Exception) {
                        error = failure.message ?: "Không thể chấp nhận mã mời."
                    } finally {
                        accepting = false
                    }
                }
            },
        )
        Spacer(Modifier.height(BqtTheme.spacing.space3))
        BqtSecondaryButton(
            text = "Đăng xuất",
            onClick = { viewModel.signOut() },
            fullWidth = true,
        )
    }
}
