package com.buildinggovernance.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.buildinggovernance.app.ui.theme.BrandMutedText
import com.buildinggovernance.app.ui.theme.BrandPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LoginScreen(viewModel: AppViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val biometricCred = uiState.biometricCredential
    val biometricAvailability = remember(context) { checkBiometricAvailability(context) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var invitationCode by remember { mutableStateOf("") }
    var creatingAccount by remember { mutableStateOf(false) }
    var useInAppSandbox by remember { mutableStateOf(BuildConfig.ALLOW_LOCAL_TEST && !BuildConfig.HAS_CLOUD_SECRETS) }
    var isSubmitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun executeLogin() {
        isSubmitting = true
        error = null
        val api = viewModel.backendFor(useInAppSandbox)
        scope.launch {
            try {
                if (!creatingAccount) {
                    val session: AuthSession = withContext(Dispatchers.IO) { api.signIn(email, password) }
                    viewModel.onAuthenticated(session, loginEmail = email, loginPassword = password)
                } else {
                    val created = withContext(Dispatchers.IO) { api.createAccount(email, password) }
                    if (created == null) {
                        error = "Tài khoản đã được tạo. Hãy xác nhận email, đăng nhập rồi nhập mã mời."
                    } else {
                        withContext(Dispatchers.IO) { api.acceptInvitation(created.accessToken, invitationCode) }
                        viewModel.onAuthenticated(created, loginEmail = email, loginPassword = password)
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

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Building Governance", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text("Đăng nhập để truy cập workspace Ban Quản trị dùng chung.", style = MaterialTheme.typography.bodyLarge, color = BrandMutedText)
        Spacer(Modifier.height(20.dp))

        if (BuildConfig.ALLOW_LOCAL_TEST) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Môi trường Test Local (Chưa deploy)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (useInAppSandbox) {
                            "Đang chọn: Dữ liệu test cục bộ trên máy (không cần bật server)."
                        } else {
                            "Đang chọn: Kết nối HTTP tới ${BuildConfig.API_BASE_URL} (bật Local Server hoặc Cloud)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text("Dùng dữ liệu test trên máy", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useInAppSandbox, onCheckedChange = { useInAppSandbox = it; error = null })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Điền nhanh tài khoản test (${LocalTestBackend.TEST_PASSWORD}):", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "Admin (Trưởng ban)" to "owner@bqt.local",
                            "Phó ban" to "admin@bqt.local",
                            "Thành viên (Kỹ thuật)" to "editor@bqt.local",
                            "Thành viên (Xem)" to "viewer@bqt.local",
                            "Chưa vào WS" to "outsider@bqt.local",
                        ).forEach { (label, mail) ->
                            AssistChip(
                                onClick = {
                                    email = mail
                                    password = LocalTestBackend.TEST_PASSWORD
                                    creatingAccount = false
                                    error = null
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it; error = null },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = { Text("Mật khẩu") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        if (creatingAccount) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = invitationCode,
                onValueChange = { invitationCode = it.trim(); error = null },
                label = { Text("Mã mời từ Owner/Admin") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(14.dp))
        ErrorBanner(error) { error = null }

        Button(
            enabled = !isSubmitting && email.isNotBlank() && password.isNotBlank() && (!creatingAccount || invitationCode.isNotBlank()),
            onClick = {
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
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text(if (creatingAccount) "Tạo tài khoản và tham gia" else "Đăng nhập")
            }
        }
        if (!creatingAccount && biometricCred != null && biometricAvailability.canAuthenticate) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = !isSubmitting,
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
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    AppIcons.Fingerprint,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("TouchID/FaceID · ${biometricCred.displayName.ifBlank { biometricCred.email }}")
            }
        }
        TextButton(onClick = { creatingAccount = !creatingAccount; error = null }) {
            Text(if (creatingAccount) "Đã có tài khoản? Đăng nhập" else "Tạo tài khoản mới bằng mã mời")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Mọi nghiệp vụ đều yêu cầu đăng nhập. Ứng dụng không hỗ trợ chế độ khách hay sửa dữ liệu ngoại tuyến.",
            style = MaterialTheme.typography.bodySmall,
            color = BrandMutedText,
        )
    }
}

@Composable
fun JoinWorkspaceScreen(uiState: AppUiState, viewModel: AppViewModel) {
    var invitationCode by remember { mutableStateOf("") }
    var accepting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Chờ tham gia Workspace", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Đã đăng nhập: ${uiState.me?.user?.email.orEmpty()}", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            "Tài khoản của bạn chưa thuộc workspace tòa nhà nào. Nhập mã mời một lần do Owner/Admin cấp.",
            style = MaterialTheme.typography.bodyLarge,
            color = BrandMutedText,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = invitationCode,
            onValueChange = { invitationCode = it.trim(); error = null },
            label = { Text("Mã mời (64 ký tự)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        ErrorBanner(error) { error = null }
        Button(
            enabled = invitationCode.isNotBlank() && !accepting,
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
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (accepting) "Đang xử lý…" else "Tham gia workspace")
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { viewModel.signOut() }) { Text("Đăng xuất") }
    }
}
