package com.buildinggovernance.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.data.LocalTestBackend
import com.buildinggovernance.app.model.*
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.OverlayDestination
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class AdminSystemItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconBg: Color,
    val iconTint: Color,
    val destination: OverlayDestination,
)

/**
 * Màn hình Admin ("Quản lý hệ thống") dành riêng cho tài khoản có role admin.
 */
@Composable
fun AdminSystemScreen(uiState: AppUiState, viewModel: AppViewModel) {
    val sections = listOf(
        AdminSystemItem(
            title = "Thông tin chung cư & Vận hành",
            subtitle = "Cập nhật tên tòa nhà, đơn vị vận hành, hotline và quy mô chung cư",
            icon = AppIcons.Building,
            iconBg = BrandPrimaryContainer,
            iconTint = BrandPrimary,
            destination = OverlayDestination.AdminBuildingInfo,
        ),
        AdminSystemItem(
            title = "Cài đặt hệ thống",
            subtitle = "Ngày tháng (${uiState.formatSettings.dateFormatLabel()}), tiền tệ (${formatVnd(18_000_000L)})",
            icon = AppIcons.Settings,
            iconBg = BrandPrimaryContainer,
            iconTint = BrandPrimary,
            destination = OverlayDestination.AdminSystemFormat,
        ),
        AdminSystemItem(
            title = "Thành viên & Quyền",
            subtitle = "Danh sách thành viên, thêm thành viên mới và ma trận phân quyền",
            icon = AppIcons.People,
            iconBg = BrandPrimaryContainer,
            iconTint = BrandPrimary,
            destination = OverlayDestination.AdminMembers,
        ),
        AdminSystemItem(
            title = "Danh mục & Mẫu kiểm tra",
            subtitle = "Cấu hình danh mục công việc, hệ thống, tài chính và template checklist",
            icon = AppIcons.Category,
            iconBg = BrandSecondaryContainer,
            iconTint = BrandSecondary,
            destination = OverlayDestination.AdminCatalogs,
        ),
        AdminSystemItem(
            title = "Nhật ký hoạt động (Audit Log)",
            subtitle = "Theo dõi lịch sử thay đổi thành viên, phân quyền và dữ liệu nghiệp vụ",
            icon = AppIcons.History,
            iconBg = BrandWarningContainer,
            iconTint = BrandWarning,
            destination = OverlayDestination.AdminAudit,
        ),
        AdminSystemItem(
            title = "Sao lưu & Khôi phục",
            subtitle = "Tạo snapshot Supabase + R2, tải JSON và khôi phục an toàn",
            icon = AppIcons.Backup,
            iconBg = BrandSuccessContainer,
            iconTint = BrandSuccess,
            destination = OverlayDestination.AdminBackup,
        ),
    )

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quản lý hệ thống",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            sections.forEach { item ->
                AdminSystemSectionCard(
                    item = item,
                    onClick = { viewModel.openOverlay(item.destination) },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AdminSystemSectionCard(item: AdminSystemItem, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(item.iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(item.icon, contentDescription = null, tint = item.iconTint, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
            }
            Icon(AppIcons.ChevronRight, contentDescription = "Mở ${item.title}", tint = BrandMutedText, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Màn hình Cài đặt cá nhân mở từ Avatar trên Trang chính:
 * Avatar có thể thay đổi, tên thành viên, vai trò BQT, email/SĐT/tòa nhà,
 * đổi mật khẩu, đăng nhập TouchID/FaceID, phiên bản căn giữa và Đăng xuất.
 */
@Composable
fun AccountSettingsScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("account_settings", Context.MODE_PRIVATE) }
    val ws = uiState.activeWorkspace
    val user = uiState.me?.user
    val email = user?.email.orEmpty()
    val currentMember = uiState.assignees.firstOrNull { it.userId == user?.id }
    val rawName = user?.displayName?.ifBlank { null }
        ?: currentMember?.displayName?.ifBlank { null }
        ?: email.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Thành viên" }
    val cleanName = rawName.substringBefore(" (").trim().ifBlank { rawName }
    val phone = user?.phone?.ifBlank { null } ?: currentMember?.phone.orEmpty()
    val avatarUrl = user?.avatarUrl?.ifBlank { null } ?: currentMember?.avatarUrl.orEmpty()
    val role = ws?.role.orEmpty()
    val boardPosition = ws?.resolvedBoardPosition?.ifBlank { null }
        ?: currentMember?.resolvedBoardPosition?.ifBlank { null }
        ?: roleLabel(role)
    val isSystemAdmin = ws?.isSystemAdmin ?: currentMember?.isSystemAdmin ?: false

    val (roleBg, roleFg) = when (boardPosition) {
        "Trưởng ban" -> BrandPrimaryContainer to BrandPrimary
        "Phó ban" -> BrandSecondaryContainer to BrandSecondary
        else -> BrandSurfaceVariant to BrandMutedText
    }

    val biometricAvailability = remember(context) { checkBiometricAvailability(context) }
    val biometricEnabled = viewModel.isBiometricEnabledForCurrentUser()

    var highIssueAlert by remember { mutableStateOf(prefs.getBoolean("alert_high_issue", true)) }
    var dueTaskReminder by remember { mutableStateOf(prefs.getBoolean("reminder_due_task", true)) }
    var updatingProfile by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackInfo by remember { mutableStateOf<String?>(null) }
    var showAvatarOptions by remember { mutableStateOf(false) }
    var showConfirmPasswordForBio by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            updatingProfile = true
            feedbackError = null
            feedbackInfo = null
            try {
                val encoded = withContext(Dispatchers.IO) { encodeResizedAvatarDataUrl(context, uri) }
                    ?: throw IllegalStateException("Không đọc được tệp ảnh đã chọn.")
                viewModel.updateMyProfile(avatarUrl = encoded)
                feedbackInfo = "Đã cập nhật ảnh đại diện."
            } catch (e: Exception) {
                feedbackError = e.message ?: "Không thể cập nhật ảnh đại diện."
            } finally {
                updatingProfile = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Cài đặt cá nhân", onBack)
        if (updatingProfile) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(feedbackError) { feedbackError = null }
            InfoBanner(feedbackInfo ?: uiState.transientNotice) {
                feedbackInfo = null
                viewModel.clearNotice()
            }

            // 1. Thông tin cá nhân: Avatar (thay đổi được) + Tên thành viên + Role; bên dưới là Vai trò, Tòa nhà, Email, Số điện thoại
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clickable(enabled = !updatingProfile) {
                                    if (avatarUrl.isNotBlank()) showAvatarOptions = true else avatarPicker.launch("image/*")
                                },
                        ) {
                            MemberAvatar(
                                avatarUrl = avatarUrl,
                                displayName = cleanName,
                                email = email,
                                size = 66.dp,
                                borderColor = BrandPrimaryContainer,
                                containerColor = BrandPrimary,
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(BrandPrimary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    AppIcons.Camera,
                                    contentDescription = "Thay đổi ảnh đại diện",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }

                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(cleanName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                StatusPill(boardPosition, roleBg, roleFg)
                                if (isSystemAdmin) {
                                    StatusPill("Admin", Color(0xFFFDE6BE), Color(0xFF7A4400))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BrandSurfaceVariant)

                    AccountInfoRow("Vai trò", boardRoleSummary(boardPosition, isSystemAdmin, role))
                    AccountInfoRow("Tòa nhà", ws?.name ?: "—")
                    AccountInfoRow("Email", email.ifBlank { "—" })
                    AccountInfoRow("Số điện thoại", phone.ifBlank { "Chưa cập nhật" })
                }
            }

            // 2. Cài đặt tài khoản (Đổi mật khẩu, TouchID/FaceID, cảnh báo) — ẩn Ngôn ngữ, Định dạng tiền tệ, Môi trường dữ liệu
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cài đặt tài khoản", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.openOverlay(OverlayDestination.ChangePassword) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BrandPrimaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Lock, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Đổi mật khẩu", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Cập nhật mật khẩu đăng nhập tài khoản", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = BrandMutedText)
                    }

                    HorizontalDivider(color = BrandSurfaceVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.openOverlay(OverlayDestination.HomeWallpaperSettings) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BrandPrimaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Wallpaper, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Thay đổi hình nền", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Trang chính: ${uiState.homeWallpaper.summaryLabel()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrandMutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = BrandMutedText)
                    }

                    HorizontalDivider(color = BrandSurfaceVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BrandSecondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AppIcons.Fingerprint, contentDescription = null, tint = BrandSecondary, modifier = Modifier.size(20.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Đăng nhập bằng TouchID/FaceID", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(biometricAvailability.statusText, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            }
                        }
                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = { wantEnable ->
                                feedbackError = null
                                feedbackInfo = null
                                if (!wantEnable) {
                                    viewModel.disableBiometricLogin()
                                    feedbackInfo = "Đã tắt đăng nhập bằng TouchID/FaceID."
                                } else if (!biometricAvailability.canAuthenticate) {
                                    feedbackError = biometricAvailability.statusText
                                } else if (viewModel.needsPasswordForBiometric()) {
                                    showConfirmPasswordForBio = true
                                } else {
                                    launchBiometricPrompt(
                                        context = context,
                                        title = "Bật TouchID / FaceID",
                                        subtitle = "Xác thực để liên kết đăng nhập nhanh cho $email",
                                        onSuccess = {
                                            scope.launch {
                                                runCatching { viewModel.enableBiometricLogin() }
                                                    .onSuccess { feedbackInfo = "Đã bật đăng nhập bằng TouchID/FaceID." }
                                                    .onFailure { feedbackError = it.message }
                                            }
                                        },
                                        onError = { feedbackError = it },
                                    )
                                }
                            },
                        )
                    }

                    HorizontalDivider(color = BrandSurfaceVariant)

                    AccountToggleRow(
                        title = "Cảnh báo sự cố khẩn cấp",
                        subtitle = "Ưu tiên nổi bật sự cố mức độ Cao tại trang chính",
                        checked = highIssueAlert,
                        onCheckedChange = {
                            highIssueAlert = it
                            prefs.edit().putBoolean("alert_high_issue", it).apply()
                        },
                    )
                    HorizontalDivider(color = BrandSurfaceVariant)
                    AccountToggleRow(
                        title = "Nhắc công việc đến hạn",
                        subtitle = "Đánh dấu công việc hôm nay & quá hạn trong danh sách",
                        checked = dueTaskReminder,
                        onCheckedChange = {
                            dueTaskReminder = it
                            prefs.edit().putBoolean("reminder_due_task", it).apply()
                        },
                    )
                }
            }

            // 3. Thông tin phiên bản căn giữa ngay dưới box Cài đặt tài khoản
            Text(
                text = "Phiên bản v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )

            // 4. Đăng xuất
            Button(
                onClick = { showLogoutConfirm = true },
                colors = ButtonDefaults.buttonColors(containerColor = BrandError),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Đăng xuất", fontWeight = FontWeight.SemiBold)
            }

            if (uiState.isInAppSandbox) {
                OutlinedButton(
                    onClick = {
                        LocalTestBackend.resetDemoData()
                        viewModel.signOut()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reset dữ liệu test cục bộ & Đăng xuất")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAvatarOptions) {
        AlertDialog(
            onDismissRequest = { showAvatarOptions = false },
            title = { Text("Ảnh đại diện") },
            text = { Text("Bạn muốn chọn ảnh đại diện mới từ thư viện hay gỡ ảnh hiện tại?") },
            confirmButton = {
                Button(onClick = {
                    showAvatarOptions = false
                    avatarPicker.launch("image/*")
                }) { Text("Chọn ảnh mới") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showAvatarOptions = false }) { Text("Đóng") }
                    TextButton(onClick = {
                        showAvatarOptions = false
                        scope.launch {
                            updatingProfile = true
                            feedbackError = null
                            try {
                                viewModel.updateMyProfile(clearAvatar = true)
                                feedbackInfo = "Đã gỡ ảnh đại diện."
                            } catch (e: Exception) {
                                feedbackError = e.message ?: "Không thể gỡ ảnh đại diện."
                            } finally {
                                updatingProfile = false
                            }
                        }
                    }) { Text("Gỡ ảnh", color = BrandError) }
                }
            },
        )
    }

    if (showConfirmPasswordForBio) {
        ConfirmPasswordForBiometricDialog(
            email = email,
            onDismiss = { showConfirmPasswordForBio = false },
            onVerified = { verifiedPassword ->
                showConfirmPasswordForBio = false
                launchBiometricPrompt(
                    context = context,
                    title = "Bật TouchID / FaceID",
                    subtitle = "Xác thực sinh trắc học để hoàn tất liên kết",
                    onSuccess = {
                        scope.launch {
                            runCatching { viewModel.enableBiometricLogin(confirmedPassword = verifiedPassword) }
                                .onSuccess { feedbackInfo = "Đã bật đăng nhập bằng TouchID/FaceID." }
                                .onFailure { feedbackError = it.message }
                        }
                    },
                    onError = { feedbackError = it },
                )
            },
        )
    }

    if (showLogoutConfirm) {
        ConfirmDialog(
            title = "Đăng xuất khỏi tài khoản?",
            message = "Bạn sẽ quay về màn hình đăng nhập và cần xác thực lại để truy cập workspace.",
            confirmText = "Đăng xuất",
            onConfirm = {
                showLogoutConfirm = false
                viewModel.signOut()
            },
            onDismiss = { showLogoutConfirm = false },
        )
    }
}

/**
 * Màn hình Thay đổi hình nền trang chính mở từ Cài đặt tài khoản.
 * Cho phép chọn các bộ hình nền kiến trúc có sẵn hoặc ảnh từ thư viện máy,
 * kèm xem trước trực tiếp header & card trên trang chính.
 */
@Composable
fun HomeWallpaperSettingsScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = uiState.homeWallpaper
    var draft by remember(saved) { mutableStateOf(saved) }
    var processingImage by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val ws = uiState.activeWorkspace
    val user = uiState.me?.user
    val email = user?.email.orEmpty()
    val currentMember = uiState.assignees.firstOrNull { it.userId == user?.id }
    val rawName = user?.displayName?.ifBlank { null }
        ?: currentMember?.displayName?.ifBlank { null }
        ?: email.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Thành viên" }
    val cleanName = rawName.substringBefore(" (").trim().ifBlank { rawName }
    val boardPosition = ws?.resolvedBoardPosition?.ifBlank { null }
        ?: currentMember?.resolvedBoardPosition?.ifBlank { null }
        ?: roleLabel(ws?.role.orEmpty())
    val buildingName = ws?.name?.ifBlank { null } ?: "Chung cư BQT"

    DisposableEffect(Unit) {
        onDispose {
            val active = viewModel.uiState.value.homeWallpaper
            cleanupUnusedWallpaperFiles(
                context = context,
                keepPaths = if (active.isCustomPhoto) setOf(active.customImagePath) else emptySet(),
            )
        }
    }

    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            processingImage = true
            errorMessage = null
            try {
                val savedPath = withContext(Dispatchers.IO) { saveCustomWallpaperFile(context, uri) }
                    ?: throw IllegalStateException("Không thể đọc hoặc xử lý ảnh đã chọn.")
                draft = draft.copy(
                    mode = HomeWallpaperSettings.MODE_CUSTOM,
                    customImagePath = savedPath,
                )
            } catch (e: Exception) {
                errorMessage = e.message ?: "Không thể tải ảnh hình nền."
            } finally {
                processingImage = false
            }
        }
    }

    val hasPendingChanges = draft != saved

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Thay đổi hình nền", onBack)
        if (processingImage) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(errorMessage) { errorMessage = null }

            // 1. Xem trước trực tiếp bố cục Trang chính
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Xem trước trang chính", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            text = if (hasPendingChanges) "Chưa lưu" else "Đang áp dụng",
                            bg = if (hasPendingChanges) BrandSecondaryContainer else BrandPrimaryContainer,
                            fg = if (hasPendingChanges) BrandSecondary else BrandPrimary,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    ) {
                        HomeWallpaperCanvas(
                            settings = draft,
                            modifier = Modifier.matchParentSize(),
                        )
                        val previewPreset = draft.resolvedPreset
                        val previewAvatarBg = if (draft.isCustomPhoto) Color.White.copy(alpha = 0.24f) else previewPreset.headerAvatarContainer
                        val previewPillBg = if (draft.isCustomPhoto) Color.White.copy(alpha = 0.22f) else previewPreset.headerPillBg
                        val previewPillFg = if (draft.isCustomPhoto) Color.White else previewPreset.headerPillFg

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(previewAvatarBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = userInitials(cleanName, email),
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "Xin chào, $cleanName",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    StatusPill(text = boardPosition, bg = previewPillBg, fg = previewPillFg)
                                }
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.96f),
                                shadowElevation = 3.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(BrandPrimaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(AppIcons.Building, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = buildingName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = BrandPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Tổng quan tòa nhà & vận hành",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrandMutedText,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Bộ hình nền kiến trúc có sẵn
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Hình nền có sẵn", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Bộ màu kiến trúc được tối ưu độ tương phản cho chữ trắng đầu trang và thẻ thông tin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HomeWallpaperPreset.entries.forEach { preset ->
                            val selected = !draft.isCustomPhoto && draft.resolvedPreset == preset
                            Surface(
                                onClick = {
                                    draft = draft.copy(
                                        mode = HomeWallpaperSettings.MODE_PRESET,
                                        presetId = preset.id,
                                    )
                                },
                                modifier = Modifier.width(114.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) BrandPrimaryContainer.copy(alpha = 0.45f) else BrandBackground,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) BrandPrimary else BrandSurfaceVariant,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(104.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    ) {
                                        PresetArchitecturalCanvas(
                                            preset = preset,
                                            modifier = Modifier.matchParentSize(),
                                        )
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(BrandPrimary),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    AppIcons.Check,
                                                    contentDescription = "Đã chọn",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = preset.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = preset.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = BrandMutedText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Ảnh tùy chỉnh từ thư viện thiết bị
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ảnh từ thư viện thiết bị", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tải ảnh tòa nhà chung cư hoặc phong cảnh yêu thích làm nền Trang chính.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    OutlinedButton(
                        onClick = { wallpaperPicker.launch("image/*") },
                        enabled = !processingImage,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(AppIcons.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (draft.isCustomPhoto) "Đổi ảnh khác từ thư viện" else "Chọn ảnh từ thư viện")
                    }

                    if (draft.isCustomPhoto) {
                        Text(
                            "Độ phủ tối làm nổi chữ đầu trang",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandMutedText,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WallpaperOverlayLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = draft.customOverlayLevel == level,
                                    onClick = { draft = draft.copy(customOverlayLevel = level) },
                                    label = { Text(level.label) },
                                )
                            }
                        }

                        TextButton(
                            onClick = {
                                draft = draft.copy(
                                    mode = HomeWallpaperSettings.MODE_PRESET,
                                    customImagePath = "",
                                )
                            },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text("Gỡ ảnh tùy chỉnh", color = BrandError)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.resetHomeWallpaper()
                        draft = HomeWallpaperSettings()
                        AppToastController.show("Đã khôi phục hình nền mặc định.")
                    },
                    enabled = !processingImage,
                    modifier = Modifier.weight(0.9f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Mặc định", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        viewModel.updateHomeWallpaper(draft)
                        AppToastController.show("Đã cập nhật hình nền trang chính.")
                    },
                    enabled = !processingImage && hasPendingChanges,
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Áp dụng hình nền", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Màn hình Đổi mật khẩu riêng (không dùng popup).
 */
@Composable
fun ChangePasswordScreen(viewModel: AppViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Đổi mật khẩu", onBack)
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Mật khẩu mới cần dài tối thiểu 6 ký tự và nên khác mật khẩu hiện tại.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it; error = null },
                        label = { Text("Mật khẩu hiện tại") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it; error = null },
                        label = { Text("Mật khẩu mới (tối thiểu 6 ký tự)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it; error = null },
                        label = { Text("Nhập lại mật khẩu mới") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Button(
                enabled = !saving && currentPw.isNotBlank() && newPw.length >= 6 && confirmPw.isNotBlank(),
                onClick = {
                    if (newPw != confirmPw) {
                        error = "Mật khẩu mới và xác nhận không khớp."
                        return@Button
                    }
                    scope.launch {
                        saving = true
                        error = null
                        try {
                            viewModel.changePassword(currentPw, newPw)
                            viewModel.postNotice("Đã đổi mật khẩu thành công.")
                            onBack()
                        } catch (e: Exception) {
                            error = e.message ?: "Không thể đổi mật khẩu."
                        } finally {
                            saving = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (saving) "Đang lưu..." else "Cập nhật mật khẩu", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private data class TowerInfoDraft(
    val localKey: String,
    val existingId: String? = null,
    val updatedAt: String = "",
    val code: String = "",
    val serviceFloors: String = "",
    val apartmentFloors: String = "",
    val basementFloors: String = "",
    val apartmentsPerFloor: String = "",
)

/**
 * Màn hình Admin quản lý Thông tin chung chung cư, Đơn vị vận hành, Hotline và thông tin các tòa.
 */
@Composable
fun AdminBuildingInfoScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()

    var currentProfile by remember(wsId) { mutableStateOf<BuildingProfile?>(null) }
    var name by remember(wsId) { mutableStateOf("") }
    var address by remember(wsId) { mutableStateOf("") }
    var operatorCompany by remember(wsId) { mutableStateOf("") }
    var hotline by remember(wsId) { mutableStateOf("") }
    var notes by remember(wsId) { mutableStateOf("") }
    var towerDrafts by remember(wsId) { mutableStateOf<List<TowerInfoDraft>>(emptyList()) }
    var removedTowers by remember(wsId) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var nextDraftSeq by remember(wsId) { mutableStateOf(1) }

    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val buildingDef = async { viewModel.runAuthed { t, a -> a.building(t, wsId) } }
                val towersDef = async { viewModel.runAuthed { t, a -> a.towers(t, wsId) } }
                val stacksDef = async { runCatching { viewModel.runAuthed { t, a -> a.stacks(t, wsId) } }.getOrDefault(emptyList()) }
                val loaded = buildingDef.await()
                val loadedTowers = towersDef.await()
                val stacksByTower = stacksDef.await().groupBy { it.towerId }

                currentProfile = loaded
                name = loaded?.name ?: uiState.activeWorkspace?.name.orEmpty()
                address = loaded?.address.orEmpty()
                operatorCompany = loaded?.operatorCompany
                    ?.replace(Regex("\\s*\\(BQL\\)$", RegexOption.IGNORE_CASE), "")
                    ?.trim()
                    .orEmpty()
                hotline = loaded?.hotline.orEmpty()
                notes = loaded?.notes.orEmpty()

                towerDrafts = if (loadedTowers.isNotEmpty()) {
                    loadedTowers.map { t ->
                        val fallbackPerFloor = stacksByTower[t.id]?.size?.takeIf { it > 0 }
                        TowerInfoDraft(
                            localKey = t.id,
                            existingId = t.id,
                            updatedAt = t.updatedAt,
                            code = t.code,
                            serviceFloors = t.serviceFloors?.toString().orEmpty(),
                            apartmentFloors = t.apartmentFloors?.toString().orEmpty(),
                            basementFloors = t.basementFloors.toString(),
                            apartmentsPerFloor = (t.apartmentsPerFloor ?: fallbackPerFloor)?.toString().orEmpty(),
                        )
                    }
                } else {
                    listOf(
                        TowerInfoDraft(localKey = "draft_1", code = "B1"),
                        TowerInfoDraft(localKey = "draft_2", code = "B2"),
                    )
                }
                removedTowers = emptyList()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải thông tin chung cư."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Thông tin chung cư & Vận hành", onBack)
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Đơn vị vận hành & Liên hệ", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = operatorCompany,
                        onValueChange = { operatorCompany = it; error = null },
                        label = { Text("Đơn vị vận hành") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = hotline,
                        onValueChange = { hotline = it; error = null },
                        label = { Text("Hotline") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Thông tin chung tòa nhà", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = { Text("Tên chung cư") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it; error = null },
                        label = { Text("Địa chỉ") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Ghi chú") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Thông tin các tòa (${towerDrafts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FilledTonalButton(
                    enabled = !loading && !saving,
                    onClick = {
                        val seq = nextDraftSeq++
                        towerDrafts = towerDrafts + TowerInfoDraft(localKey = "new_$seq")
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm tòa", fontSize = 13.sp)
                }
            }

            towerDrafts.forEachIndexed { idx, draft ->
                key(draft.localKey) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Tòa ${idx + 1}", style = MaterialTheme.typography.titleMedium)
                                if (towerDrafts.size > 1) {
                                    TextButton(
                                        enabled = !saving,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        colors = ButtonDefaults.textButtonColors(contentColor = BrandError),
                                        onClick = {
                                            if (draft.existingId != null && draft.updatedAt.isNotBlank()) {
                                                removedTowers = removedTowers + (draft.existingId to draft.updatedAt)
                                            }
                                            towerDrafts = towerDrafts.filterNot { it.localKey == draft.localKey }
                                            error = null
                                        },
                                    ) {
                                        Icon(
                                            AppIcons.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Xóa tòa", fontSize = 13.sp)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = draft.code,
                                onValueChange = { v ->
                                    towerDrafts = towerDrafts.map { cur ->
                                        if (cur.localKey == draft.localKey) cur.copy(code = v) else cur
                                    }
                                    error = null
                                },
                                label = { Text("Tên tòa *") },
                                placeholder = { Text("Ví dụ: B1, B2, Tháp A") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = draft.serviceFloors,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(serviceFloors = digits) else cur
                                        }
                                    },
                                    label = { Text("Số tầng dịch vụ") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = draft.apartmentFloors,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(apartmentFloors = digits) else cur
                                        }
                                    },
                                    label = { Text("Số tầng căn hộ") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = draft.basementFloors,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(basementFloors = digits) else cur
                                        }
                                    },
                                    label = { Text("Số tầng hầm") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = draft.apartmentsPerFloor,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(apartmentsPerFloor = digits) else cur
                                        }
                                    },
                                    label = { Text("Số căn hộ mỗi tầng") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            val srvFloorsVal = draft.serviceFloors.toIntOrNull() ?: 0
                            val aptFloorsVal = draft.apartmentFloors.toIntOrNull()
                            val perFloorVal = draft.apartmentsPerFloor.toIntOrNull()
                            if (aptFloorsVal != null && aptFloorsVal > 0) {
                                val startFloor = (srvFloorsVal + 1).coerceAtLeast(1)
                                val endFloor = startFloor + aptFloorsVal - 1
                                val summaryText = if (perFloorVal != null && perFloorVal > 0) {
                                    "Tầng ở: T$startFloor–T$endFloor · ${aptFloorsVal * perFloorVal} căn ($aptFloorsVal tầng × $perFloorVal trục/tầng)"
                                } else {
                                    "Mã số tầng ở: Tầng $startFloor – Tầng $endFloor ($aptFloorsVal tầng)"
                                }
                                Text(
                                    summaryText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrandPrimary,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                enabled = !loading && !saving && name.isNotBlank(),
                onClick = {
                    val trimmedCodes = towerDrafts.map { it.code.trim() }
                    if (trimmedCodes.any { it.isBlank() }) {
                        error = "Vui lòng nhập tên tòa cho tất cả các tòa."
                        return@Button
                    }
                    if (trimmedCodes.map { it.lowercase() }.distinct().size != trimmedCodes.size) {
                        error = "Tên các tòa không được trùng nhau."
                        return@Button
                    }
                    scope.launch {
                        saving = true
                        error = null
                        info = null
                        try {
                            val maxAptFloors = towerDrafts.mapNotNull { it.apartmentFloors.toIntOrNull() }.maxOrNull()
                            val maxBasementFloors = towerDrafts.mapNotNull { it.basementFloors.toIntOrNull() }.maxOrNull()
                            val payload = JSONObject()
                                .put("name", name.trim())
                                .put("address", address.trim())
                                .put("operator_company", operatorCompany.trim())
                                .put("hotline", hotline.trim())
                                .put("notes", notes.trim())
                            maxAptFloors?.let { payload.put("total_floors", it) }
                            maxBasementFloors?.let { payload.put("basement_floors", it) }

                            viewModel.runAuthed { t, a ->
                                val updatedBuilding = a.updateBuilding(t, wsId, currentProfile?.updatedAt, payload)
                                currentProfile = updatedBuilding
                                removedTowers.forEach { (id, updatedAt) ->
                                    a.deleteTower(t, wsId, id, updatedAt)
                                }
                                towerDrafts.forEach { draft ->
                                    val srv = draft.serviceFloors.toIntOrNull() ?: 0
                                    val apt = draft.apartmentFloors.toIntOrNull() ?: 0
                                    val bas = draft.basementFloors.toIntOrNull() ?: 0
                                    val perFloor = draft.apartmentsPerFloor.toIntOrNull() ?: 0
                                    val tot = (srv + apt).coerceAtLeast(1)
                                    val tPayload = JSONObject()
                                        .put("code", draft.code.trim())
                                        .put("service_floors", srv)
                                        .put("apartment_floors", apt)
                                        .put("basement_floors", bas)
                                        .put("apartments_per_floor", perFloor)
                                        .put("total_floors", tot)
                                    if (draft.existingId != null) {
                                        a.updateTower(t, wsId, draft.existingId, draft.updatedAt, tPayload)
                                    } else {
                                        a.createTower(t, wsId, tPayload)
                                    }
                                }
                            }
                            info = "Đã lưu thông tin chung cư và vận hành."
                            reloadKey += 1
                        } catch (e: Exception) {
                            error = e.message ?: "Không thể lưu thông tin chung cư."
                        } finally {
                            saving = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (saving) "Đang lưu..." else "Lưu thông tin", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ConfirmPasswordForBiometricDialog(
    email: String,
    onDismiss: () -> Unit,
    onVerified: (String) -> Unit,
) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xác nhận mật khẩu") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Nhập mật khẩu hiện tại của $email để liên kết TouchID/FaceID.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandMutedText,
                )
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("Mật khẩu") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(enabled = pw.isNotBlank(), onClick = { onVerified(pw) }) { Text("Tiếp tục") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

@Composable
private fun AccountInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText, modifier = Modifier.padding(end = 12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AccountToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminMembersScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val wsId = uiState.workspaceId
    val actorRole = uiState.activeWorkspace?.role.orEmpty()
    val isActorAdmin = actorRole == "owner" || uiState.activeWorkspace?.isSystemAdmin == true
    val scope = rememberCoroutineScope()

    var members by remember(wsId) { mutableStateOf<List<WorkspaceMember>>(emptyList()) }
    var apartmentCodes by remember(wsId) { mutableStateOf<List<String>>(emptyList()) }
    var roleOptions by remember(wsId) { mutableStateOf(DEFAULT_PERMISSION_ROLES) }
    var editingMember by remember { mutableStateOf<WorkspaceMember?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val memDef = async { viewModel.runAuthed { t, a -> a.members(t, wsId) } }
                val aptDef = async {
                    runCatching { viewModel.runAuthed { t, a -> a.apartments(t, wsId) } }
                        .getOrDefault(emptyList())
                        .map { it.apartmentCode }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                }
                val permDef = async {
                    runCatching { viewModel.runAuthed { t, a -> a.permissions(t, wsId) } }
                        .map { extractAvailablePermissionRoles(it) }
                        .getOrDefault(DEFAULT_PERMISSION_ROLES)
                }
                members = memDef.await()
                apartmentCodes = aptDef.await()
                roleOptions = permDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách thành viên."
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(AppIcons.Back, contentDescription = "Quay lại")
                }
                Text(
                    "Thành viên & Quyền",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { viewModel.openOverlay(OverlayDestination.AdminMemberAdd) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm thành viên", fontSize = 13.sp, maxLines = 1)
                }
            }
        }
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ErrorBanner(error) { error = null }

            FilledTonalButton(
                onClick = { viewModel.openOverlay(OverlayDestination.AdminPermissionsMatrix) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(AppIcons.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Ma trận phân quyền",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }

            SectionHeader("Danh sách thành viên (${members.size})")
            members.forEach { member ->
                val canEditMember = isActorAdmin || (member.role != "owner" && (member.role != "admin" || actorRole == "owner"))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MemberAvatar(
                                avatarUrl = member.avatarUrl,
                                displayName = member.displayName,
                                email = member.email,
                                size = 48.dp,
                                borderColor = BrandPrimaryContainer,
                                containerColor = BrandPrimary,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = member.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    StatusPill(
                                        member.resolvedBoardPosition,
                                        if (member.status == "active") BrandPrimaryContainer else BrandErrorContainer,
                                        if (member.status == "active") BrandPrimary else BrandError,
                                    )
                                    if (member.isSystemAdmin) {
                                        StatusPill("Admin", Color(0xFFFDE6BE), Color(0xFF7A4400))
                                    }
                                    val accessBadge = when (member.role) {
                                        "admin" -> "Quản trị"
                                        "editor" -> "Chỉnh sửa"
                                        "viewer" -> "Chỉ xem"
                                        else -> null
                                    }
                                    if (accessBadge != null) {
                                        StatusPill(
                                            accessBadge,
                                            BrandSurfaceVariant,
                                            MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (member.status != "active") {
                                        StatusPill("Tạm khóa", BrandErrorContainer, BrandError)
                                    }
                                }
                            }
                            if (canEditMember) {
                                FilledTonalIconButton(
                                    enabled = !saving,
                                    onClick = { editingMember = member },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = BrandPrimaryContainer,
                                        contentColor = BrandPrimary,
                                    ),
                                ) {
                                    Icon(AppIcons.Edit, contentDescription = "Cập nhật thành viên")
                                }
                            }
                        }

                        Surface(
                            color = BrandBackground,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MemberContactRow("Số điện thoại", member.phone.ifBlank { "Chưa cập nhật" })
                                MemberContactRow("Email", member.email.ifBlank { "Chưa cập nhật" })
                                MemberContactRow("Mã căn hộ", member.apartmentCode.ifBlank { "Chưa gắn căn hộ" })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    editingMember?.let { target ->
        MemberEditBottomSheet(
            member = target,
            actorRole = actorRole,
            isActorAdmin = isActorAdmin,
            roleOptions = roleOptions,
            apartmentSuggestions = apartmentCodes,
            saving = saving,
            onDismiss = { editingMember = null },
            onSave = { nextRole, nextStatus, nextPos, makeAdmin, nextApt, nextPhone ->
                editingMember = null
                scope.launch {
                    saving = true
                    error = null
                    try {
                        viewModel.runAuthed { t, a ->
                            a.updateMember(
                                accessToken = t,
                                workspaceId = wsId,
                                userId = target.userId,
                                role = nextRole.takeIf { it != target.role },
                                status = nextStatus.takeIf { it != target.status },
                                boardPosition = nextPos.takeIf { it != target.resolvedBoardPosition },
                                isSystemAdmin = if (makeAdmin && !target.isSystemAdmin) true else null,
                                apartmentCode = nextApt.takeIf { it != target.apartmentCode },
                                phone = nextPhone.takeIf { it != target.phone },
                            )
                        }
                        if ((makeAdmin && !target.isSystemAdmin) || (target.userId == uiState.me?.user?.id && nextPhone != target.phone)) {
                            viewModel.loadProfile()
                        }
                        info = "Đã cập nhật thông tin ${target.label}."
                        reloadKey += 1
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể cập nhật thành viên."
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }
}

@Composable
private fun MemberContactRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MemberEditBottomSheet(
    member: WorkspaceMember,
    actorRole: String,
    isActorAdmin: Boolean,
    roleOptions: List<String>,
    apartmentSuggestions: List<String>,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (role: String, status: String, boardPosition: String, makeAdmin: Boolean, apartmentCode: String, phone: String) -> Unit,
) {
    var role by remember(member.userId) { mutableStateOf(member.role) }
    var status by remember(member.userId) { mutableStateOf(member.status) }
    var boardPosition by remember(member.userId) { mutableStateOf(member.resolvedBoardPosition) }
    var transferAdmin by remember(member.userId) { mutableStateOf(false) }
    var apartmentCode by remember(member.userId) { mutableStateOf(member.apartmentCode) }
    var phone by remember(member.userId) { mutableStateOf(member.phone) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MemberAvatar(
                        avatarUrl = member.avatarUrl,
                        displayName = member.displayName,
                        email = member.email,
                        size = 42.dp,
                        borderColor = BrandPrimaryContainer,
                        containerColor = BrandPrimary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(member.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            StatusPill(
                                member.resolvedBoardPosition,
                                if (member.status == "active") BrandPrimaryContainer else BrandErrorContainer,
                                if (member.status == "active") BrandPrimary else BrandError,
                            )
                            if (member.isSystemAdmin) {
                                StatusPill("Admin", Color(0xFFFDE6BE), Color(0xFF7A4400))
                            }
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            OutlinedTextField(
                value = member.email.ifBlank { "Chưa cập nhật" },
                onValueChange = {},
                label = { Text("Email (chỉ xem)") },
                readOnly = true,
                enabled = false,
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    disabledLabelColor = BrandMutedText,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Số điện thoại") },
                placeholder = { Text("Nhập số điện thoại") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            AutocompleteTextField(
                value = apartmentCode,
                onValueChange = { apartmentCode = it },
                suggestions = apartmentSuggestions,
                label = "Mã căn hộ",
                placeholder = "Nhập hoặc chọn mã căn hộ (vd: 1205-B1)",
                newItemPrefix = "Dùng mã căn hộ",
                clearContentDescription = "Xóa mã căn hộ",
            )

            if (isActorAdmin) {
                Text("Chức danh Ban Quản trị", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                val allPositionOptions = remember(roleOptions, boardPosition) {
                    (roleOptions + listOf(boardPosition).filter { it.isNotBlank() }).distinct()
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allPositionOptions.forEach { pos ->
                        FilterChip(
                            selected = boardPosition == pos,
                            onClick = { boardPosition = pos },
                            label = { Text(pos) },
                        )
                    }
                }

                if (!member.isSystemAdmin && member.status == "active") {
                    Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Chuyển quyền Admin hệ thống", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Chỉ áp dụng cho 1 tài khoản duy nhất", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            }
                            Switch(checked = transferAdmin, onCheckedChange = { transferAdmin = it })
                        }
                    }
                }
            }

            if (member.role != "owner" && (member.role != "admin" || actorRole == "owner")) {
                Text("Vai trò thao tác", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("editor" to "Quyền chỉnh sửa", "viewer" to "Quyền xem").forEach { (r, lbl) ->
                        FilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = { Text(lbl) },
                        )
                    }
                }

                Text("Trạng thái thành viên", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = status == "active",
                        onClick = { status = "active" },
                        label = { Text("Đang hoạt động") },
                    )
                    FilterChip(
                        selected = status == "suspended",
                        onClick = { status = "suspended" },
                        label = { Text("Tạm khóa") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = !saving,
                    onClick = { onSave(role, status, boardPosition, transferAdmin, apartmentCode.trim(), phone.trim()) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (saving) "Đang lưu…" else "Cập nhật")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminMemberAddScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val wsId = uiState.workspaceId
    val actorRole = uiState.activeWorkspace?.role.orEmpty()
    val isActorSystemAdmin = actorRole == "owner" || uiState.activeWorkspace?.isSystemAdmin == true
    val scope = rememberCoroutineScope()

    var invitations by remember(wsId) { mutableStateOf<List<WorkspaceInvite>>(emptyList()) }
    var apartmentCodes by remember(wsId) { mutableStateOf<List<String>>(emptyList()) }
    var roleOptions by remember(wsId) { mutableStateOf(DEFAULT_PERMISSION_ROLES) }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var apartmentCode by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf("Thành viên") }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val invDef = async { viewModel.runAuthed { t, a -> a.invitations(t, wsId) } }
                val aptDef = async {
                    runCatching { viewModel.runAuthed { t, a -> a.apartments(t, wsId) } }
                        .getOrDefault(emptyList())
                        .map { it.apartmentCode }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                }
                val permDef = async {
                    runCatching { viewModel.runAuthed { t, a -> a.permissions(t, wsId) } }
                        .map { extractAvailablePermissionRoles(it) }
                        .getOrDefault(DEFAULT_PERMISSION_ROLES)
                }
                invitations = invDef.await()
                apartmentCodes = aptDef.await()
                roleOptions = permDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải dữ liệu lời mời."
        } finally {
            loading = false
        }
    }

    val sentInvitations = remember(invitations) {
        invitations.filter { it.status == "pending" || it.status == "expired" }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Thêm thành viên", onBack)
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tạo lời mời", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; error = null },
                        label = { Text("Email *") },
                        placeholder = { Text("ten@example.com") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; error = null },
                        label = { Text("Số điện thoại") },
                        placeholder = { Text("09xxxxxxxx") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AutocompleteTextField(
                        value = apartmentCode,
                        onValueChange = { apartmentCode = it; error = null },
                        suggestions = apartmentCodes,
                        label = "Chọn căn hộ",
                        placeholder = "Nhập hoặc chọn mã căn hộ (vd: 1205-B1)",
                        newItemPrefix = "Dùng mã căn hộ",
                        clearContentDescription = "Xóa mã căn hộ",
                    )

                    Text("Nhóm quyền", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                    val selectableInviteRoles = remember(roleOptions, isActorSystemAdmin) {
                        roleOptions.filter { it != "Trưởng ban" || isActorSystemAdmin }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selectableInviteRoles.forEach { roleName ->
                            FilterChip(
                                selected = inviteRole == roleName,
                                onClick = { inviteRole = roleName },
                                label = { Text(roleName) },
                            )
                        }
                    }

                    Text(
                        "Lời mời sẽ gửi qua email với tên đăng nhập là email, mật khẩu mặc định tự sinh (hiệu lực 3 ngày).",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )

                    Button(
                        enabled = !saving && email.trim().isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        onClick = {
                            val cleanEmail = email.trim().lowercase()
                            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
                                error = "Vui lòng nhập địa chỉ email hợp lệ."
                                return@Button
                            }
                            scope.launch {
                                saving = true
                                error = null
                                try {
                                    viewModel.runAuthed { t, a ->
                                        a.createInvitation(
                                            accessToken = t,
                                            workspaceId = wsId,
                                            role = inviteRole,
                                            expiresInDays = 3,
                                            email = cleanEmail,
                                            phone = phone.trim(),
                                            apartmentCode = apartmentCode.trim(),
                                        )
                                    }
                                    email = ""
                                    phone = ""
                                    apartmentCode = ""
                                    info = "Đã gửi lời mời đến $cleanEmail (hạn 3 ngày)."
                                    reloadKey += 1
                                } catch (e: Exception) {
                                    error = e.message ?: "Không thể gửi lời mời."
                                } finally {
                                    saving = false
                                }
                            }
                        },
                    ) {
                        Text(if (saving) "Đang gửi..." else "Gửi lời mời", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            SectionHeader("Lời mời đã gửi (${sentInvitations.size})")
            if (sentInvitations.isEmpty() && !loading) {
                EmptyStateCard(
                    "Chưa có lời mời nào",
                    "Nhập thông tin phía trên và bấm Gửi lời mời để thêm thành viên mới.",
                )
            } else {
                sentInvitations.forEach { inv ->
                    val isPending = inv.status == "pending"
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = inv.email.ifBlank { roleLabel(inv.role) },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusPill(
                                    text = if (isPending) "Chờ xác nhận" else "Hết hạn",
                                    bg = if (isPending) BrandWarningContainer else BrandSurfaceVariant,
                                    fg = if (isPending) BrandWarning else BrandMutedText,
                                )
                            }

                            Surface(color = BrandBackground, shape = RoundedCornerShape(12.dp)) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    MemberContactRow("Số điện thoại", inv.phone.ifBlank { "Chưa cập nhật" })
                                    MemberContactRow("Căn hộ", inv.apartmentCode.ifBlank { "Chưa chọn" })
                                    MemberContactRow(
                                        "Nhóm quyền",
                                        normalizePermissionRole(inv.role).ifBlank { roleLabel(inv.role) },
                                    )
                                    MemberContactRow("Hạn xác nhận", formatDate(inv.expiresAt))
                                }
                            }

                            if (isPending) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        enabled = !saving,
                                        onClick = {
                                            scope.launch {
                                                saving = true
                                                error = null
                                                try {
                                                    viewModel.runAuthed { t, a -> a.revokeInvitation(t, wsId, inv.id) }
                                                    info = "Đã thu hồi lời mời."
                                                    reloadKey += 1
                                                } catch (e: Exception) {
                                                    error = e.message ?: "Không thể thu hồi lời mời."
                                                } finally {
                                                    saving = false
                                                }
                                            }
                                        },
                                    ) {
                                        Text("Thu hồi", color = BrandError, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

internal fun extractAvailablePermissionRoles(rules: List<PermissionRule>): List<String> {
    val legacyInternalKeys = setOf("owner", "admin", "editor", "viewer")
    val customRoles = rules
        .map { it.role.trim() }
        .filter { it.isNotBlank() && it !in DEFAULT_PERMISSION_ROLES && it.lowercase() !in legacyInternalKeys }
        .distinct()
    return DEFAULT_PERMISSION_ROLES + customRoles
}

private fun rulesForMatrixRole(rules: List<PermissionRule>, selectedRole: String): List<PermissionRule> {
    val legacyAliases = when (selectedRole) {
        "Trưởng ban" -> listOf("Trưởng ban", "owner")
        "Phó ban" -> listOf("Phó ban", "admin")
        "Thành viên" -> listOf("Thành viên", "editor", "viewer")
        else -> listOf(selectedRole)
    }
    return PERMISSION_MODULES.flatMap { mod ->
        PERMISSION_ACTIONS.map { act ->
            val matched = rules.firstOrNull { it.role == selectedRole && it.module == mod && it.action == act }
                ?: rules.firstOrNull { it.role in legacyAliases && it.module == mod && it.action == act }
            PermissionRule(
                role = selectedRole,
                module = mod,
                action = act,
                allowed = matched?.allowed ?: defaultAllowedForRole(selectedRole, act),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPermissionsMatrixScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()

    var permissions by remember(wsId) { mutableStateOf<List<PermissionRule>>(emptyList()) }
    var selectedRole by remember(wsId) { mutableStateOf(DEFAULT_PERMISSION_ROLES.first()) }
    var showAddRoleSheet by remember { mutableStateOf(false) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            permissions = viewModel.runAuthed { t, a -> a.permissions(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải ma trận phân quyền."
        } finally {
            loading = false
        }
    }

    val availableRoles = remember(permissions) {
        extractAvailablePermissionRoles(permissions)
    }
    val roleRules = remember(permissions, selectedRole) {
        rulesForMatrixRole(permissions, selectedRole)
    }

    val moduleNames = mapOf(
        "building" to "Tòa nhà & Căn hộ",
        "finance" to "Tài chính",
        "tasks" to "Công việc",
        "operations" to "Quản trị",
        "inspection" to "Kiểm tra / Nghiệm thu",
        "dashboard" to "Tổng quan",
        "attachments" to "Tệp đính kèm",
        "backups" to "Sao lưu",
    )
    val actionNames = mapOf("view" to "Xem", "create" to "Tạo", "update" to "Sửa", "delete" to "Xóa", "export" to "Xuất")

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(AppIcons.Back, contentDescription = "Quay lại")
                }
                Text(
                    "Ma trận phân quyền",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { showAddRoleSheet = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm nhóm quyền mới", fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        InfoBanner(info) { info = null }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ErrorBanner(error) { error = null }

            Text("Nhóm quyền (${availableRoles.size})", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                availableRoles.forEach { roleName ->
                    FilterChip(
                        selected = selectedRole == roleName,
                        onClick = { selectedRole = roleName },
                        label = { Text(roleName) },
                    )
                }
            }

            roleRules.groupBy { it.module }.forEach { (module, rules) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(moduleNames[module] ?: module, style = MaterialTheme.typography.titleMedium)
                        rules.sortedBy { PERMISSION_ACTIONS.indexOf(it.action).let { idx -> if (idx >= 0) idx else Int.MAX_VALUE } }.forEach { rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(actionNames[rule.action] ?: rule.action)
                                Switch(
                                    checked = rule.allowed,
                                    enabled = !saving,
                                    onCheckedChange = { allowed ->
                                        val changedRule = rule.copy(allowed = allowed)
                                        val withoutRule = permissions.filterNot {
                                            it.role == changedRule.role && it.module == changedRule.module && it.action == changedRule.action
                                        }
                                        val updated = withoutRule + changedRule
                                        scope.launch {
                                            saving = true; error = null
                                            try {
                                                viewModel.runAuthed { t, a -> a.savePermissions(t, wsId, listOf(changedRule)) }
                                                permissions = updated
                                                viewModel.loadProfile()
                                            } catch (e: Exception) {
                                                error = e.message
                                            } finally {
                                                saving = false
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showAddRoleSheet) {
        AddPermissionRoleBottomSheet(
            existingRoles = availableRoles,
            saving = saving,
            onDismiss = { showAddRoleSheet = false },
            onCreate = { newRoleName, preset ->
                val newRules = PERMISSION_MODULES.flatMap { mod ->
                    PERMISSION_ACTIONS.map { act ->
                        PermissionRule(
                            role = newRoleName,
                            module = mod,
                            action = act,
                            allowed = when (preset) {
                                "Chỉ xem" -> act == "view"
                                "Thành viên" -> act in listOf("view", "create", "update")
                                "Phó ban" -> true
                                else -> false
                            },
                        )
                    }
                }
                scope.launch {
                    saving = true
                    error = null
                    try {
                        viewModel.runAuthed { t, a -> a.savePermissions(t, wsId, newRules) }
                        permissions = permissions.filterNot { it.role.equals(newRoleName, ignoreCase = true) } + newRules
                        selectedRole = newRoleName
                        showAddRoleSheet = false
                        info = "Đã thêm nhóm quyền $newRoleName."
                        viewModel.loadProfile()
                    } catch (e: Exception) {
                        error = e.message ?: "Không thể tạo nhóm quyền mới."
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddPermissionRoleBottomSheet(
    existingRoles: List<String>,
    saving: Boolean,
    onDismiss: () -> Unit,
    onCreate: (roleName: String, preset: String) -> Unit,
) {
    var roleName by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf("Thành viên") }
    var localError by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presetOptions = listOf("Thành viên", "Chỉ xem", "Phó ban", "Tắt tất cả")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Thêm nhóm quyền mới", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(AppIcons.Close, contentDescription = "Đóng")
                }
            }

            OutlinedTextField(
                value = roleName,
                onValueChange = { roleName = it; localError = null },
                label = { Text("Tên nhóm quyền *") },
                placeholder = { Text("Ví dụ: Kế toán, Thư ký, Kỹ thuật") },
                isError = localError != null,
                supportingText = localError?.let { msg -> { Text(msg, color = BrandError) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Khởi tạo quyền mặc định", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                presetOptions.forEach { option ->
                    FilterChip(
                        selected = preset == option,
                        onClick = { preset = option },
                        label = { Text(option) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Hủy")
                }
                Button(
                    enabled = !saving,
                    onClick = {
                        val clean = roleName.trim()
                        if (clean.isBlank()) {
                            localError = "Vui lòng nhập tên nhóm quyền."
                            return@Button
                        }
                        if (existingRoles.any { it.equals(clean, ignoreCase = true) }) {
                            localError = "Nhóm quyền \"$clean\" đã tồn tại."
                            return@Button
                        }
                        onCreate(clean, preset)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (saving) "Đang tạo..." else "Tạo nhóm quyền")
                }
            }
        }
    }
}

@Composable
fun AdminCatalogsScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val scope = rememberCoroutineScope()
    var kindFilter by remember { mutableStateOf("task_category") }
    var catalogs by remember(wsId) { mutableStateOf(uiState.catalogs) }
    var showAdd by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val kinds = listOf(
        "task_category" to "Danh mục công việc",
        "system_category" to "Hệ thống kỹ thuật",
        "finance_expense_category" to "Danh mục Chi",
        "finance_income_category" to "Danh mục Thu",
        "maintenance_category" to "Danh mục Bảo trì",
        "inspection_template" to "Mẫu kiểm tra",
    )

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        runCatching { viewModel.runAuthed { t, a -> a.catalogs(t, wsId) } }
            .onSuccess { catalogs = it }
            .onFailure { error = it.message }
    }

    val filtered = catalogs.filter { it.catalogKind == kindFilter }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Danh mục & Mẫu kiểm tra", onBack) {
            Button(onClick = { showAdd = true }) { Text("+ Thêm") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                kinds.forEach { (k, lbl) -> FilterChip(selected = kindFilter == k, onClick = { kindFilter = k }, label = { Text(lbl) }) }
            }
            filtered.forEach { cat ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.name, style = MaterialTheme.typography.titleMedium)
                            TextButton(enabled = !saving, onClick = {
                                scope.launch {
                                    saving = true; error = null
                                    try {
                                        viewModel.runAuthed { t, a -> a.deleteCatalog(t, wsId, cat.id, cat.updatedAt) }
                                        info = "Đã xóa danh mục."
                                        reloadKey += 1
                                        viewModel.refreshCatalogs()
                                    } catch (e: Exception) { error = e.message } finally { saving = false }
                                }
                            }) { Text("Xóa", color = BrandError) }
                        }
                        if (cat.items.isNotEmpty()) {
                            Text("${cat.items.size} mục checklist: ${cat.items.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var checklistText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Thêm ${kinds.firstOrNull { it.first == kindFilter }?.second ?: "danh mục"}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Tên *") }, modifier = Modifier.fillMaxWidth())
                    if (kindFilter == "inspection_template") {
                        OutlinedTextField(checklistText, { checklistText = it }, label = { Text("Danh sách mục kiểm tra (mỗi dòng 1 mục)") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    val items = checklistText.lines().map { it.trim() }.filter { it.isNotBlank() }
                    scope.launch {
                        saving = true; error = null
                        try {
                            viewModel.runAuthed { t, a -> a.createCatalog(t, wsId, kindFilter, name, items) }
                            info = "Đã thêm danh mục mới."
                            reloadKey += 1
                            viewModel.refreshCatalogs()
                        } catch (e: Exception) { error = e.message } finally { saving = false }
                    }
                    showAdd = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Hủy") } },
        )
    }
}

@Composable
fun AdminAuditScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    var events by remember(wsId) { mutableStateOf<List<AuditEvent>>(emptyList()) }
    var targetFilter by remember { mutableStateOf<String?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(wsId, targetFilter) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            events = viewModel.runAuthed { t, a -> a.audit(t, wsId, targetFilter) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải nhật ký."
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Nhật ký hệ thống (Audit)", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ErrorBanner(error) { error = null }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(null to "Tất cả", "workspace_members" to "Thành viên", "role_permissions" to "Quyền", "fund_transactions" to "Giao dịch", "backup_job" to "Sao lưu").forEach { (k, lbl) ->
                    FilterChip(selected = targetFilter == k, onClick = { targetFilter = k }, label = { Text(lbl) })
                }
            }
            events.forEach { ev ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(ev.eventType, style = MaterialTheme.typography.titleMedium)
                        Text("${ev.actorEmail.ifBlank { ev.actorId.take(8) }} · ${formatDateTime(ev.createdAt, includeSeconds = true)}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                        if (ev.targetId.isNotBlank()) Text("${ev.targetType}: ${ev.targetId}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminBackupScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var backups by remember(wsId) { mutableStateOf<List<BackupJob>>(emptyList()) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var confirmRestoreId by remember { mutableStateOf<String?>(null) }
    var pendingDownloadId by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val downloadPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = pendingDownloadId
        pendingDownloadId = null
        if (uri != null && id != null) {
            scope.launch {
                try {
                    val bytes = viewModel.runAuthed { t, a -> a.downloadBackup(t, wsId, id) }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    }
                    info = "Đã tải bản sao lưu JSON về thiết bị."
                } catch (e: Exception) { error = e.message }
            }
        }
    }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            backups = viewModel.runAuthed { t, a -> a.backups(t, wsId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải lịch sử sao lưu."
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Sao lưu & Khôi phục", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Bản sao lưu được backend tạo từ Supabase Postgres và các tệp đính kèm R2 (lưu giữ 30 ngày). Khôi phục luôn tạo bản dự phòng trước khi ghi đè.",
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
            )
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            Button(enabled = !saving, onClick = {
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        val b = viewModel.runAuthed { t, a -> a.createBackup(t, wsId) }
                        info = "Đã tạo bản sao lưu ${b.id.take(8)}…"
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
            }) { Text(if (saving) "Đang sao lưu…" else "Tạo bản sao lưu ngay") }

            if (backups.isEmpty() && !loading) {
                EmptyStateCard("Chưa có bản sao lưu", "Bấm nút ở trên để tạo snapshot dữ liệu workspace đầu tiên.")
            } else {
                backups.forEach { b ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(formatDateTime(b.createdAt), style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    when (b.status) { "completed" -> "Hoàn tất"; "running" -> "Đang chạy"; else -> "Thất bại" },
                                    when (b.status) { "completed" -> BrandSuccessContainer; "running" -> BrandWarningContainer; else -> BrandErrorContainer },
                                    when (b.status) { "completed" -> BrandSuccess; "running" -> BrandWarning; else -> BrandError },
                                )
                            }
                            if (b.status == "completed") {
                                Text("v${b.schemaVersion} · ${formatBytes(b.sizeBytes)} · SHA-256 ${b.checksumSha256.take(12)}…", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(enabled = !saving, onClick = {
                                        pendingDownloadId = b.id
                                        downloadPicker.launch("workspace-backup-${b.createdAt.take(10)}.json")
                                    }) { Text("Tải JSON") }
                                    TextButton(enabled = !saving, onClick = { confirmRestoreId = b.id }) { Text("Khôi phục bản này", color = BrandError) }
                                }
                            } else if (b.errorCode.isNotBlank()) {
                                Text("Mã lỗi: ${b.errorCode}", color = BrandError, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRestoreId?.let { id ->
        ConfirmDialog(
            title = "Xác nhận khôi phục workspace?",
            message = "Dữ liệu nghiệp vụ hiện tại sẽ được thay bằng bản sao lưu này. Backend tự động tạo một bản sao lưu dự phòng trước khi áp dụng.",
            confirmText = "Khôi phục",
            onConfirm = {
                confirmRestoreId = null
                scope.launch {
                    saving = true; error = null; info = null
                    try {
                        val res = viewModel.runAuthed { t, a -> a.restoreBackup(t, wsId, id) }
                        info = "Đã khôi phục thành công. Bản dự phòng: ${res.optString("preRestoreBackupId").take(8)}…"
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message } finally { saving = false }
                }
            },
            onDismiss = { confirmRestoreId = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSystemFormatScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    val cur = uiState.formatSettings
    var selectedDateFormat by remember(cur) { mutableStateOf(cur.dateFormat) }
    var currencyUnit by remember(cur) { mutableStateOf(cur.currencyUnit) }
    var decimalPlaces by remember(cur) { mutableStateOf(cur.decimalPlaces) }
    var info by remember { mutableStateOf<String?>(null) }

    val sampleDate = remember { java.time.LocalDate.now().toString() }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Cài đặt hệ thống", onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoBanner(info) { info = null }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Định dạng ngày tháng", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Áp dụng cho ngày hiển thị và nhập liệu trên toàn hệ thống (mặc định: dd/mm/yyyy).",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SystemDateFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = selectedDateFormat == fmt.pattern,
                                onClick = { selectedDateFormat = fmt.pattern; info = null },
                                label = { Text(fmt.label) },
                            )
                        }
                    }
                    Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "Hiển thị mẫu: ${formatDate(sampleDate, pattern = selectedDateFormat)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = BrandPrimary,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Định dạng số tiền & Đơn vị mặc định", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Số tiền hiển thị theo nhóm 3 chữ số (dấu phẩy) và thập phân (dấu chấm). Mặc định: 18,000,000.00 VND.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandMutedText,
                    )
                    Text("Đơn vị tiền tệ", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("VND", "USD", "₫").forEach { unit ->
                            FilterChip(
                                selected = currencyUnit.trim() == unit,
                                onClick = { currencyUnit = unit; info = null },
                                label = { Text(unit) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = currencyUnit,
                        onValueChange = { currencyUnit = it.take(12); info = null },
                        label = { Text("Đơn vị mặc định") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("Số chữ số thập phân", style = MaterialTheme.typography.labelMedium, color = BrandMutedText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = decimalPlaces == 2,
                            onClick = { decimalPlaces = 2; info = null },
                            label = { Text("2 số (.00)") },
                        )
                        FilterChip(
                            selected = decimalPlaces == 0,
                            onClick = { decimalPlaces = 0; info = null },
                            label = { Text("Số nguyên") },
                        )
                    }

                    Surface(color = BrandBackground, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "Hiển thị mẫu: ${formatMoney(18_000_000L, currencyUnit = currencyUnit, decimalPlaces = decimalPlaces)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandPrimary,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val defaults = SystemFormatSettings()
                        selectedDateFormat = defaults.dateFormat
                        currencyUnit = defaults.currencyUnit
                        decimalPlaces = defaults.decimalPlaces
                        viewModel.updateFormatSettings(defaults)
                        info = "Đã khôi phục cài đặt mặc định (dd/mm/yyyy · 18,000,000.00 VND)."
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Khôi phục mặc định")
                }
                Button(
                    onClick = {
                        viewModel.updateFormatSettings(
                            SystemFormatSettings(
                                dateFormat = selectedDateFormat,
                                currencyUnit = currencyUnit.trim().ifBlank { "VND" },
                                decimalPlaces = decimalPlaces,
                            ),
                        )
                        info = "Đã lưu cài đặt định dạng cho toàn hệ thống."
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Lưu cài đặt", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
