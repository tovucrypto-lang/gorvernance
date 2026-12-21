package com.buildinggovernance.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.model.AuthSession
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.components.AppIcons
import com.buildinggovernance.app.ui.components.AppToastController
import com.buildinggovernance.app.ui.components.ErrorBanner
import com.buildinggovernance.app.ui.components.HomeWallpaperCanvas
import com.buildinggovernance.app.ui.components.HomeWallpaperPreset
import com.buildinggovernance.app.ui.components.InfoBanner
import com.buildinggovernance.app.ui.components.checkBiometricAvailability
import com.buildinggovernance.app.ui.components.launchBiometricPrompt
import com.buildinggovernance.app.ui.components.timeGreeting
import com.buildinggovernance.app.ui.designsystem.components.BqtCard
import com.buildinggovernance.app.ui.designsystem.components.BqtPrimaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtSecondaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtTextField
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val BQT_LOGO_VIEWBOX_SIZE = 221f
private const val BQT_LOGO_MARK_PATH =
    "M92.2663 119.752L48.9863 76.4628H28.374L81.9601 130.059L92.2663 119.752ZM" +
        "138.3 76.4628H158.912L121.129 114.255L158.912 152.048H138.3L110.823 124.561L" +
        "83.3368 152.048H62.7245L100.517 114.255L62.7245 76.4628H83.3368L110.823 103.949L" +
        "138.3 76.4628ZM193.263 76.4628L139.677 130.059L129.37 119.752L172.65 76.4628H" +
        "193.263ZM116.311 132.802L126.617 143.109L121.129 148.606L110.823 158.912L" +
        "95.0198 143.109L105.326 132.802L110.823 138.3L116.311 132.802Z"

/**
 * Vector logo rendered from the brand SVG badge; circle ring and emblem follow [accentColor].
 */
@Composable
fun BqtBrandLogo(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val markPath = remember {
        PathParser().parsePathString(BQT_LOGO_MARK_PATH).toPath().apply {
            fillType = PathFillType.EvenOdd
        }
    }
    Canvas(
        modifier = modifier.aspectRatio(1f),
    ) {
        withTransform({
            scale(
                scaleX = size.width / BQT_LOGO_VIEWBOX_SIZE,
                scaleY = size.height / BQT_LOGO_VIEWBOX_SIZE,
                pivot = Offset.Zero,
            )
        }) {
            drawCircle(
                color = Color.White,
                radius = 110.379f,
                center = Offset(110.379f, 110.379f),
            )
            drawCircle(
                color = accentColor,
                radius = 100.138f,
                center = Offset(110.379f, 110.379f),
                style = Stroke(width = 8f),
            )
            drawPath(
                path = markPath,
                color = accentColor,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    val useInAppSandbox = BuildConfig.ALLOW_LOCAL_TEST && !BuildConfig.HAS_CLOUD_SECRETS
    var isSubmitting by remember { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showForgotPassword by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val colors = BqtTheme.colors
    val wallpaper = uiState.homeWallpaper
    val logoAccentColor = if (
        wallpaper.isCustomPhoto || wallpaper.resolvedPreset == HomeWallpaperPreset.TRUST_BLUE
    ) {
        colors.brand.primary
    } else {
        wallpaper.resolvedPreset.previewSwatchColor
    }
    val greetingPrefix = remember { timeGreeting("Asia/Ho_Chi_Minh") }
    val savedName = biometricCred?.displayName?.trim().orEmpty()
    val greetingTitle = if (savedName.isNotEmpty()) "$greetingPrefix, $savedName" else "$greetingPrefix!"

    fun executeLogin() {
        val cleanEmail = email.trim()
        isSubmitting = true
        infoMessage = null
        AppToastController.dismiss()
        val api = viewModel.backendFor(useInAppSandbox)
        scope.launch {
            try {
                val session: AuthSession = withContext(Dispatchers.IO) { api.signIn(cleanEmail, password) }
                viewModel.onAuthenticated(session, loginEmail = cleanEmail, loginPassword = password)
            } catch (failure: Exception) {
                AppToastController.showError(failure.message ?: "Tên đăng nhập hoặc mật khẩu không đúng.")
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
                infoMessage = null
                AppToastController.dismiss()
                val api = viewModel.backendFor(cred.useInAppSandbox)
                scope.launch {
                    try {
                        val session = withContext(Dispatchers.IO) { api.signIn(cred.email, cred.password) }
                        viewModel.onAuthenticated(session, loginEmail = cred.email, loginPassword = cred.password)
                    } catch (failure: Exception) {
                        AppToastController.showError(
                            failure.message ?: "Đăng nhập bằng vân tay / khuôn mặt thất bại. Vui lòng dùng mật khẩu.",
                        )
                    } finally {
                        isSubmitting = false
                    }
                }
            },
            onError = { AppToastController.showError(it) },
        )
    }

    var pendingAction by remember { mutableStateOf("password") }
    val localNetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (pendingAction == "biometric") executeBiometricLogin() else executeLogin()
        } else if (BuildConfig.ALLOW_LOCAL_TEST) {
            AppToastController.showError("Cần cấp quyền Mạng cục bộ (Local Network) trên Android 17 để kết nối tới Local Test Server.")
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

    fun triggerBiometricAction() {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (!biometricAvailability.canAuthenticate) {
            AppToastController.showError(biometricAvailability.statusText)
            return
        }
        val cred = biometricCred
        if (cred == null) {
            infoMessage = "Thiết bị hỗ trợ sinh trắc học. Đăng nhập bằng mật khẩu trước rồi bật TouchID / FaceID tại mục Tài khoản."
            return
        }
        val needsLocalNetPerm = BuildConfig.ALLOW_LOCAL_TEST &&
            !cred.useInAppSandbox &&
            Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        if (needsLocalNetPerm) {
            pendingAction = "biometric"
            localNetLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            executeBiometricLogin()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val topHeaderSpacing = (screenHeight * 0.20f - statusBarTop).coerceAtLeast(BqtTheme.spacing.space4)

        HomeWallpaperCanvas(
            settings = wallpaper,
            modifier = Modifier.matchParentSize(),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            val minViewportHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minViewportHeight)
                        .padding(horizontal = BqtTheme.spacing.space4)
                        .padding(bottom = BqtTheme.spacing.space4),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space4),
                ) {
                    // Lời chào đầu trang cách mép trên đúng 20% chiều cao màn hình
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topHeaderSpacing, bottom = BqtTheme.spacing.space1),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        Text(
                            text = greetingTitle,
                            style = BqtTheme.typography.headingPage,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Đăng nhập để quản trị chung cư và theo dõi minh bạch vận hành · tài chính.",
                            style = BqtTheme.typography.bodyMd,
                            color = Color.White.copy(alpha = 0.90f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = BqtTheme.spacing.space2),
                        )
                    }

                    // Form đăng nhập chính
                    BqtCard(isHero = true) {
                        val canSubmitForm = !isSubmitting && email.isNotBlank() && password.isNotBlank()
                        BqtTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = "Tên đăng nhập / Email",
                            placeholder = "example@bqt.vn",
                            leadingIcon = {
                                Icon(
                                    imageVector = BqtIcons.User.line,
                                    contentDescription = null,
                                    tint = colors.text.tertiary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        )

                        BqtTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Mật khẩu",
                            placeholder = "Nhập mật khẩu",
                            leadingIcon = {
                                Icon(
                                    imageVector = BqtIcons.Lock.line,
                                    contentDescription = null,
                                    tint = colors.text.tertiary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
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
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    if (canSubmitForm) submitAuth()
                                },
                            ),
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            TextButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    showForgotPassword = true
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                modifier = Modifier.align(Alignment.CenterStart),
                            ) {
                                Text(
                                    text = "Bạn quên mật khẩu?",
                                    style = BqtTheme.typography.labelBtn,
                                    color = colors.brand.primary,
                                )
                            }
                        }

                        InfoBanner(infoMessage) { infoMessage = null }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BqtPrimaryButton(
                                text = "Đăng nhập",
                                enabled = canSubmitForm,
                                loading = isSubmitting,
                                fullWidth = true,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    submitAuth()
                                },
                            )
                            OutlinedIconButton(
                                onClick = { triggerBiometricAction() },
                                enabled = !isSubmitting,
                                shape = BqtTheme.radius.fullShape,
                                border = BorderStroke(
                                    width = BqtTheme.strokes.focus,
                                    color = if (!isSubmitting) colors.brand.primary else colors.border.default,
                                ),
                                colors = IconButtonDefaults.outlinedIconButtonColors(
                                    containerColor = colors.surface.surface,
                                    contentColor = colors.brand.primary,
                                    disabledContentColor = colors.text.disabled,
                                ),
                                modifier = Modifier.size(BqtTheme.sizes.ctaHeight),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Fingerprint,
                                    contentDescription = "Đăng nhập bằng vân tay / khuôn mặt",
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Cụm Logo (kích thước bằng cụm phiên bản) + Phiên bản ở cuối màn hình
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        modifier = Modifier.padding(bottom = BqtTheme.spacing.space2),
                    ) {
                        BqtBrandLogo(
                            accentColor = logoAccentColor,
                            modifier = Modifier.size(28.dp),
                        )
                        Surface(
                            color = colors.surface.surface.copy(alpha = 0.88f),
                            shape = BqtTheme.radius.fullShape,
                            border = BorderStroke(1.dp, colors.border.default),
                        ) {
                            Text(
                                text = "Phiên bản ${BuildConfig.VERSION_NAME}",
                                style = BqtTheme.typography.captionNav,
                                color = colors.text.secondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showForgotPassword) {
        ForgotPasswordBottomSheet(
            initialEmail = email.trim(),
            onDismiss = { showForgotPassword = false },
            onSubmit = { targetEmail ->
                val msg = withContext(Dispatchers.IO) {
                    viewModel.backendFor(useInAppSandbox).requestPasswordReset(targetEmail)
                }
                showForgotPassword = false
                infoMessage = msg
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForgotPasswordBottomSheet(
    initialEmail: String,
    onDismiss: () -> Unit,
    onSubmit: suspend (String) -> Unit,
) {
    val colors = BqtTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var resetEmail by remember(initialEmail) { mutableStateOf(initialEmail) }
    var submitting by remember { mutableStateOf(false) }
    var sheetError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!submitting) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.surface.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = BqtTheme.spacing.space5)
                .padding(bottom = BqtTheme.spacing.space5),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Text(
                text = "Quên mật khẩu",
                style = BqtTheme.typography.headingSection,
                color = colors.text.primary,
            )
            Text(
                text = "Nhập địa chỉ email đăng nhập của bạn để nhận hướng dẫn đặt lại mật khẩu, hoặc liên hệ Admin Ban Quản Trị để được hỗ trợ cấp lại quyền.",
                style = BqtTheme.typography.bodyMd,
                color = colors.text.secondary,
            )

            BqtTextField(
                value = resetEmail,
                onValueChange = { resetEmail = it; sheetError = null },
                label = "Email tài khoản",
                placeholder = "example@bqt.vn",
                leadingIcon = {
                    Icon(
                        imageVector = BqtIcons.User.line,
                        contentDescription = null,
                        tint = colors.text.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            )

            ErrorBanner(sheetError) { sheetError = null }

            val canSend = !submitting && resetEmail.trim().contains("@")
            BqtPrimaryButton(
                text = "Gửi yêu cầu khôi phục",
                enabled = canSend,
                loading = submitting,
                onClick = {
                    submitting = true
                    sheetError = null
                    scope.launch {
                        try {
                            onSubmit(resetEmail.trim())
                        } catch (e: Exception) {
                            sheetError = e.message ?: "Không thể gửi yêu cầu khôi phục mật khẩu."
                        } finally {
                            submitting = false
                        }
                    }
                },
            )
            BqtSecondaryButton(
                text = "Đóng",
                enabled = !submitting,
                fullWidth = true,
                onClick = onDismiss,
            )
        }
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
