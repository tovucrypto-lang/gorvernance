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
import com.buildinggovernance.app.ui.designsystem.components.*
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.tokens.tabular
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
    val colors = BqtTheme.colors
    val sections = listOf(
        AdminSystemItem(
            title = "Thông tin chung cư & Vận hành",
            subtitle = "Cập nhật tên tòa nhà, đơn vị vận hành, hotline và quy mô chung cư",
            icon = AppIcons.Building,
            iconBg = colors.brand.primarySubtle,
            iconTint = colors.brand.primary,
            destination = OverlayDestination.AdminBuildingInfo,
        ),
        AdminSystemItem(
            title = "Cài đặt hệ thống",
            subtitle = "Ngày tháng (${uiState.formatSettings.dateFormatLabel()}), tiền tệ (${formatVnd(18_000_000L)})",
            icon = AppIcons.Settings,
            iconBg = colors.brand.primarySubtle,
            iconTint = colors.brand.primary,
            destination = OverlayDestination.AdminSystemFormat,
        ),
        AdminSystemItem(
            title = "Thành viên & Quyền",
            subtitle = "Danh sách thành viên, thêm thành viên mới và ma trận phân quyền",
            icon = AppIcons.People,
            iconBg = colors.brand.primarySubtle,
            iconTint = colors.brand.primary,
            destination = OverlayDestination.AdminMembers,
        ),
        AdminSystemItem(
            title = "Chuyển giao quyền Admin",
            subtitle = "Chuyển toàn bộ quyền quản trị hệ thống cho tài khoản khác (cần xác nhận)",
            icon = AppIcons.Admin,
            iconBg = colors.status.warning.subtle,
            iconTint = colors.status.warning.onSubtle,
            destination = OverlayDestination.AdminTransfer,
        ),
        AdminSystemItem(
            title = "Danh mục & Mẫu kiểm tra",
            subtitle = "Cấu hình danh mục công việc, hệ thống, tài chính và template checklist",
            icon = AppIcons.Category,
            iconBg = colors.status.info.subtle,
            iconTint = colors.status.info.onSubtle,
            destination = OverlayDestination.AdminCatalogs,
        ),
        AdminSystemItem(
            title = "Nhật ký hoạt động (Audit Log)",
            subtitle = "Theo dõi lịch sử thay đổi thành viên, phân quyền và dữ liệu nghiệp vụ",
            icon = AppIcons.History,
            iconBg = colors.status.warning.subtle,
            iconTint = colors.status.warning.onSubtle,
            destination = OverlayDestination.AdminAudit,
        ),
        AdminSystemItem(
            title = "Sao lưu & Khôi phục",
            subtitle = "Tạo snapshot Supabase + R2, tải JSON và khôi phục an toàn",
            icon = AppIcons.Backup,
            iconBg = colors.status.success.subtle,
            iconTint = colors.status.success.onSubtle,
            destination = OverlayDestination.AdminBackup,
        ),
    )

    Column(Modifier.fillMaxSize()) {
        Surface(color = colors.surface.surface, shadowElevation = BqtTheme.elevation.card) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = BqtTheme.spacing.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quản lý hệ thống",
                    style = BqtTheme.typography.headingPage,
                    color = colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            sections.forEach { item ->
                AdminSystemSectionCard(
                    item = item,
                    onClick = { viewModel.openOverlay(item.destination) },
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminTransferScreen(uiState: AppUiState, viewModel: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val wsId = uiState.workspaceId
    val currentUserId = uiState.me?.user?.id.orEmpty()
    val scope = rememberCoroutineScope()

    var members by remember(wsId) { mutableStateOf<List<WorkspaceMember>>(emptyList()) }
    var pendingTransfer by remember(wsId) { mutableStateOf(uiState.activeWorkspace?.pendingAdminTransfer) }
    var selectedMember by remember(wsId) { mutableStateOf<WorkspaceMember?>(null) }
    var confirmTransferMember by remember { mutableStateOf<WorkspaceMember?>(null) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            coroutineScope {
                val membersDef = async { viewModel.runAuthed { t, a -> a.members(t, wsId) } }
                val transferDef = async { runCatching { viewModel.runAuthed { t, a -> a.adminTransferStatus(t, wsId) } }.getOrNull() }
                members = membersDef.await()
                pendingTransfer = transferDef.await()
            }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách thành viên."
        } finally {
            loading = false
        }
    }

    val candidates = remember(members, currentUserId) {
        members.filter { it.status == "active" && it.userId != currentUserId }
    }

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar("Chuyển giao quyền Admin", onBack)
        if (loading || saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(BqtTheme.radius.mdShape)
                                .background(BqtTheme.colors.status.warning.subtle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Admin, contentDescription = null, tint = BqtTheme.colors.status.warning.onSubtle, modifier = Modifier.size(20.dp))
                        }
                        Text("Quy tắc chuyển giao", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    }
                    Text(
                        "Sau khi bạn gửi yêu cầu, tài khoản được chọn sẽ nhận thông báo xác nhận tại Trang chính. Khi họ bấm Đồng ý, toàn bộ quyền Admin cao nhất sẽ được chuyển sang tài khoản đó và tài khoản hiện tại sẽ trở thành Thành viên.",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                }
            }

            pendingTransfer?.takeIf { it.status == "pending" }?.let { activeReq ->
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Yêu cầu đang chờ xác nhận", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                            BqtStatusPill("Chờ xác nhận", BqtTone.Warning)
                        }
                        Text(
                            "Đang chờ ${activeReq.toUserName} bấm Đồng ý tại màn hình Trang chính.",
                            style = BqtTheme.typography.bodyMd,
                            color = BqtTheme.colors.text.secondary,
                        )
                        BqtSecondaryButton(
                            text = "Thu hồi yêu cầu chuyển giao",
                            enabled = !saving,
                            fullWidth = true,
                            onClick = {
                                scope.launch {
                                    saving = true
                                    error = null
                                    try {
                                        viewModel.runAuthed { t, a -> a.cancelAdminTransfer(t, wsId, activeReq.id) }
                                        viewModel.refreshPendingTransfer()
                                        reloadKey += 1
                                        AppToastController.show("Đã thu hồi yêu cầu chuyển giao quyền Admin.")
                                    } catch (e: Exception) {
                                        AppToastController.showError(e.message ?: "Không thể thu hồi yêu cầu.")
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                        )
                    }
                }
            }

            SectionHeader("Chọn tài khoản nhận quyền Admin (${candidates.size})")
            if (!loading && candidates.isEmpty()) {
                EmptyStateCard(
                    "Chưa có thành viên khả dụng",
                    "Hãy mời và kích hoạt ít nhất một thành viên khác trong workspace trước khi chuyển giao quyền Admin.",
                )
            } else {
                candidates.forEach { member ->
                    val isSelected = selectedMember?.userId == member.userId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(BqtTheme.radius.lgShape)
                            .clickable(enabled = !saving) { selectedMember = member },
                        shape = BqtTheme.radius.lgShape,
                        color = if (isSelected) BqtTheme.colors.brand.primarySubtle else BqtTheme.colors.surface.surface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else BqtTheme.strokes.card,
                            color = if (isSelected) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                        ),
                        shadowElevation = BqtTheme.elevation.card,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(BqtTheme.spacing.space3),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                        ) {
                            MemberAvatar(
                                avatarUrl = member.avatarUrl,
                                displayName = member.displayName,
                                email = member.email,
                                size = 44.dp,
                                borderColor = BqtTheme.colors.brand.primarySubtle,
                                containerColor = BqtTheme.colors.brand.primary,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                                Text(member.label, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                                ) {
                                    BqtStatusPill(member.resolvedBoardPosition, BqtTone.Brand)
                                    if (member.apartmentCode.isNotBlank()) {
                                        BqtStatusPill("Căn ${member.apartmentCode}", BqtTone.Neutral)
                                    }
                                }
                                if (member.email.isNotBlank()) {
                                    Text(member.email, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
                                }
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = { if (!saving) selectedMember = member },
                            )
                        }
                    }
                }
            }

            if (candidates.isNotEmpty()) {
                Spacer(Modifier.height(BqtTheme.spacing.space1))
                BqtPrimaryButton(
                    text = "Gửi yêu cầu chuyển giao",
                    enabled = !saving && selectedMember != null,
                    loading = saving,
                    onClick = { confirmTransferMember = selectedMember },
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }

    confirmTransferMember?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!saving) confirmTransferMember = null },
            title = { Text("Xác nhận chuyển quyền Admin") },
            text = {
                Text(
                    "Gửi yêu cầu chuyển toàn bộ quyền Admin cho ${target.label}?\n\nNgười nhận cần bấm Đồng ý tại Trang chính để hoàn tất chuyển giao.",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        confirmTransferMember = null
                        scope.launch {
                            saving = true
                            error = null
                            try {
                                viewModel.runAuthed { t, a -> a.requestAdminTransfer(t, wsId, target.userId) }
                                viewModel.refreshPendingTransfer()
                                reloadKey += 1
                                AppToastController.show("Đã gửi yêu cầu chuyển quyền Admin tới ${target.label}.")
                            } catch (e: Exception) {
                                AppToastController.showError(e.message ?: "Không thể gửi yêu cầu chuyển quyền Admin.")
                            } finally {
                                saving = false
                            }
                        }
                    },
                ) { Text("Gửi yêu cầu") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { confirmTransferMember = null }) { Text("Hủy") }
            },
        )
    }
}

@Composable
private fun AdminSystemSectionCard(item: AdminSystemItem, onClick: () -> Unit) {
    BqtCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(BqtTheme.radius.mdShape)
                    .background(item.iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(item.icon, contentDescription = null, tint = item.iconTint, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                Text(item.title, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                Text(item.subtitle, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
            }
            Icon(AppIcons.ChevronRight, contentDescription = "Mở ${item.title}", tint = BqtTheme.colors.text.tertiary, modifier = Modifier.size(20.dp))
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
    val isSystemAdmin = (ws?.isAdmin ?: false) || (currentMember?.isSystemAdmin == true) || role == "owner" || role == "admin"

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
    var showEditMyProfile by remember { mutableStateOf(false) }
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

            // 1. Thông tin cá nhân
            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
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
                                borderColor = BqtTheme.colors.brand.primarySubtle,
                                containerColor = BqtTheme.colors.brand.primary,
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(BqtTheme.colors.brand.primary),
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

                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            Text(cleanName, style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                            ) {
                                StatusPill(boardPosition, roleBg, roleFg)
                                if (isSystemAdmin) {
                                    BqtStatusPill("Admin", BqtTone.Warning)
                                }
                            }
                        }

                        Surface(
                            color = BqtTheme.colors.brand.primarySubtle,
                            shape = BqtTheme.radius.mdShape,
                            border = BorderStroke(BqtTheme.strokes.card, BqtTheme.colors.brand.primary.copy(alpha = 0.25f)),
                        ) {
                            IconButton(
                                enabled = !updatingProfile,
                                onClick = { showEditMyProfile = true },
                                modifier = Modifier.bqtMinTouchTarget(),
                            ) {
                                Icon(
                                    AppIcons.Edit,
                                    contentDescription = "Cập nhật thông tin cá nhân",
                                    tint = BqtTheme.colors.brand.primary,
                                )
                            }
                        }
                    }

                    BqtDivider()

                    AccountInfoRow("Vai trò", boardRoleSummary(boardPosition, isSystemAdmin, role))
                    AccountInfoRow("Tòa nhà", ws?.name ?: "—")
                    AccountInfoRow("Email", email.ifBlank { "—" })
                    AccountInfoRow("Số điện thoại", phone.ifBlank { "Chưa cập nhật" })
                }
            }

            // 2. Cài đặt tài khoản
            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Cài đặt tài khoản", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(BqtTheme.radius.mdShape)
                            .clickable { viewModel.openOverlay(OverlayDestination.ChangePassword) }
                            .padding(vertical = BqtTheme.spacing.space2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(BqtTheme.radius.mdShape)
                                .background(BqtTheme.colors.brand.primarySubtle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Lock, contentDescription = null, tint = BqtTheme.colors.brand.primary, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Đổi mật khẩu", style = BqtTheme.typography.bodyMd, fontWeight = FontWeight.SemiBold, color = BqtTheme.colors.text.primary)
                            Text("Cập nhật mật khẩu đăng nhập tài khoản", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = BqtTheme.colors.text.tertiary)
                    }

                    BqtDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(BqtTheme.radius.mdShape)
                            .clickable { viewModel.openOverlay(OverlayDestination.HomeWallpaperSettings) }
                            .padding(vertical = BqtTheme.spacing.space2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(BqtTheme.radius.mdShape)
                                .background(BqtTheme.colors.brand.primarySubtle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Wallpaper, contentDescription = null, tint = BqtTheme.colors.brand.primary, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Thay đổi hình nền", style = BqtTheme.typography.bodyMd, fontWeight = FontWeight.SemiBold, color = BqtTheme.colors.text.primary)
                            Text(
                                "Trang chính: ${uiState.homeWallpaper.summaryLabel()}",
                                style = BqtTheme.typography.bodySm,
                                color = BqtTheme.colors.text.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = BqtTheme.colors.text.tertiary)
                    }

                    BqtDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = BqtTheme.spacing.space3),
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(BqtTheme.radius.mdShape)
                                    .background(BqtTheme.colors.status.info.subtle),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(AppIcons.Fingerprint, contentDescription = null, tint = BqtTheme.colors.status.info.onSubtle, modifier = Modifier.size(20.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Đăng nhập bằng TouchID/FaceID", style = BqtTheme.typography.bodyMd, fontWeight = FontWeight.SemiBold, color = BqtTheme.colors.text.primary)
                                Text(biometricAvailability.statusText, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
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

                    BqtDivider()

                    AccountToggleRow(
                        title = "Cảnh báo sự cố khẩn cấp",
                        subtitle = "Ưu tiên nổi bật sự cố mức độ Cao tại trang chính",
                        checked = highIssueAlert,
                        onCheckedChange = {
                            highIssueAlert = it
                            prefs.edit().putBoolean("alert_high_issue", it).apply()
                        },
                    )
                    BqtDivider()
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
                style = BqtTheme.typography.bodySm.tabular(),
                color = BqtTheme.colors.text.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = BqtTheme.spacing.space1),
            )

            // 4. Đăng xuất
            BqtButton(
                text = "Đăng xuất",
                variant = BqtButtonVariant.Destructive,
                onClick = { showLogoutConfirm = true },
                fullWidth = true,
            )

            if (uiState.isInAppSandbox) {
                BqtSecondaryButton(
                    text = "Reset dữ liệu test cục bộ & Đăng xuất",
                    onClick = {
                        LocalTestBackend.resetDemoData()
                        viewModel.signOut()
                    },
                    fullWidth = true,
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }

    if (showAvatarOptions) {
        AlertDialog(
            onDismissRequest = { showAvatarOptions = false },
            shape = BqtTheme.radius.xlShape,
            containerColor = BqtTheme.colors.surface.surface,
            title = { Text("Ảnh đại diện", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary) },
            text = { Text("Bạn muốn chọn ảnh đại diện mới từ thư viện hay gỡ ảnh hiện tại?", style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.secondary) },
            confirmButton = {
                BqtButton(
                    text = "Chọn ảnh mới",
                    variant = BqtButtonVariant.Primary,
                    onClick = {
                        showAvatarOptions = false
                        avatarPicker.launch("image/*")
                    },
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    TextButton(onClick = { showAvatarOptions = false }) { Text("Đóng", color = BqtTheme.colors.text.secondary) }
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
                    }) { Text("Gỡ ảnh", color = BqtTheme.colors.status.danger.onSubtle) }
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

    if (showEditMyProfile) {
        EditMyProfileBottomSheet(
            initialName = cleanName,
            initialPhone = phone,
            email = email,
            saving = updatingProfile,
            onDismiss = { if (!updatingProfile) showEditMyProfile = false },
            onSave = { nextName, nextPhone ->
                scope.launch {
                    updatingProfile = true
                    feedbackError = null
                    feedbackInfo = null
                    try {
                        viewModel.updateMyProfile(
                            displayName = nextName.trim(),
                            phone = nextPhone.trim(),
                        )
                        showEditMyProfile = false
                        AppToastController.show("Đã cập nhật thông tin cá nhân.")
                    } catch (e: Exception) {
                        val msg = e.message ?: "Không thể cập nhật thông tin cá nhân."
                        feedbackError = msg
                        AppToastController.showError(msg)
                    } finally {
                        updatingProfile = false
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditMyProfileBottomSheet(
    initialName: String,
    initialPhone: String,
    email: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String) -> Unit,
) {
    var fullName by remember(initialName) { mutableStateOf(initialName) }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Cập nhật thông tin cá nhân",
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                )
                IconButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            BqtTextField(
                value = email.ifBlank { "—" },
                onValueChange = {},
                label = "Email (chỉ xem)",
                readOnly = true,
                enabled = false,
                showClearIcon = false,
                singleLine = true,
            )

            BqtTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = "Họ tên *",
                placeholder = "Nhập họ và tên",
                singleLine = true,
            )

            BqtTextField(
                value = phone,
                onValueChange = { phone = it },
                label = "Số điện thoại",
                placeholder = "09xxxxxxxx",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                tabularText = true,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = BqtTheme.spacing.space2, bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onDismiss,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Lưu",
                    enabled = !saving && fullName.trim().isNotEmpty(),
                    loading = saving,
                    onClick = { onSave(fullName.trim(), phone.trim()) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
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
    val buildingName = ws?.name?.ifBlank { null } ?: BqtTheme.brand.defaultBuildingLabel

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
            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Xem trước trang chính", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                        BqtStatusPill(
                            text = if (hasPendingChanges) "Chưa lưu" else "Đang áp dụng",
                            tone = if (hasPendingChanges) BqtTone.Warning else BqtTone.Brand,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(BqtTheme.radius.lgShape),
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
                                .padding(BqtTheme.spacing.space3),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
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
                                        style = BqtTheme.typography.bodySm,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                                    Text(
                                        text = "Xin chào, $cleanName",
                                        color = Color.White,
                                        style = BqtTheme.typography.titleGroup,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    StatusPill(text = boardPosition, bg = previewPillBg, fg = previewPillFg)
                                }
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = BqtTheme.radius.mdShape,
                                color = Color.White.copy(alpha = 0.96f),
                                shadowElevation = BqtTheme.elevation.card,
                            ) {
                                Row(
                                    modifier = Modifier.padding(BqtTheme.spacing.space3),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(BqtTheme.radius.smShape)
                                            .background(BqtTheme.colors.brand.primarySubtle),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(AppIcons.Building, contentDescription = null, tint = BqtTheme.colors.brand.primary, modifier = Modifier.size(18.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = buildingName,
                                            style = BqtTheme.typography.titleGroup,
                                            color = BqtTheme.colors.brand.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Tổng quan tòa nhà & vận hành",
                                            style = BqtTheme.typography.bodySm,
                                            color = BqtTheme.colors.text.secondary,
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
            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Hình nền có sẵn", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    Text(
                        "Bộ màu kiến trúc được tối ưu độ tương phản cho chữ trắng đầu trang và thẻ thông tin.",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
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
                                shape = BqtTheme.radius.mdShape,
                                color = if (selected) BqtTheme.colors.brand.primarySubtle.copy(alpha = 0.6f) else BqtTheme.colors.surface.surfaceSubtle,
                                border = BorderStroke(
                                    width = if (selected) BqtTheme.strokes.focus else BqtTheme.strokes.card,
                                    color = if (selected) BqtTheme.colors.brand.primary else BqtTheme.colors.border.default,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(BqtTheme.spacing.space2),
                                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(104.dp)
                                            .clip(BqtTheme.radius.smShape),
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
                                                    .background(BqtTheme.colors.brand.primary),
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
                                        style = BqtTheme.typography.titleGroup,
                                        color = BqtTheme.colors.text.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = preset.subtitle,
                                        style = BqtTheme.typography.labelBadge,
                                        color = BqtTheme.colors.text.secondary,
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
            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Ảnh từ thư viện thiết bị", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    Text(
                        "Tải ảnh tòa nhà chung cư hoặc phong cảnh yêu thích làm nền Trang chính.",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                    BqtSecondaryButton(
                        text = if (draft.isCustomPhoto) "Đổi ảnh khác từ thư viện" else "Chọn ảnh từ thư viện",
                        leadingIcon = AppIcons.Wallpaper,
                        onClick = { wallpaperPicker.launch("image/*") },
                        enabled = !processingImage,
                        fullWidth = true,
                    )

                    if (draft.isCustomPhoto) {
                        Text(
                            "Độ phủ tối làm nổi chữ đầu trang",
                            style = BqtTheme.typography.labelBadge,
                            color = BqtTheme.colors.text.secondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        ) {
                            WallpaperOverlayLevel.entries.forEach { level ->
                                BqtFilterChip(
                                    selected = draft.customOverlayLevel == level,
                                    onClick = { draft = draft.copy(customOverlayLevel = level) },
                                    label = level.label,
                                )
                            }
                        }

                        BqtSmallActionButton(
                            text = "Gỡ ảnh tùy chỉnh",
                            leadingIcon = AppIcons.Delete,
                            tone = BqtTone.Danger,
                            onClick = {
                                draft = draft.copy(
                                    mode = HomeWallpaperSettings.MODE_PRESET,
                                    customImagePath = "",
                                )
                            },
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                }
            }
            Spacer(Modifier.height(BqtTheme.spacing.space2))
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = BqtTheme.colors.surface.surface,
            shadowElevation = BqtTheme.elevation.floating,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = BqtTheme.spacing.space4, vertical = BqtTheme.spacing.space3),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Mặc định",
                    onClick = {
                        viewModel.resetHomeWallpaper()
                        draft = HomeWallpaperSettings()
                        AppToastController.show("Đã khôi phục hình nền mặc định.")
                    },
                    enabled = !processingImage,
                    fullWidth = true,
                    modifier = Modifier.weight(0.9f),
                )
                BqtPrimaryButton(
                    text = "Áp dụng hình nền",
                    onClick = {
                        viewModel.updateHomeWallpaper(draft)
                        AppToastController.show("Đã cập nhật hình nền trang chính.")
                    },
                    enabled = !processingImage && hasPendingChanges,
                    modifier = Modifier.weight(1.3f),
                )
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
        if (saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text(
                        "Mật khẩu mới cần dài tối thiểu 6 ký tự và nên khác mật khẩu hiện tại.",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                    BqtTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it; error = null },
                        label = "Mật khẩu hiện tại",
                        placeholder = "Nhập mật khẩu hiện tại...",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    BqtTextField(
                        value = newPw,
                        onValueChange = { newPw = it; error = null },
                        label = "Mật khẩu mới (tối thiểu 6 ký tự)",
                        placeholder = "Nhập mật khẩu mới...",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    BqtTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it; error = null },
                        label = "Nhập lại mật khẩu mới",
                        placeholder = "Nhập lại mật khẩu mới...",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            }

            BqtPrimaryButton(
                text = "Cập nhật mật khẩu",
                enabled = !saving && currentPw.isNotBlank() && newPw.length >= 6 && confirmPw.isNotBlank(),
                loading = saving,
                onClick = {
                    if (newPw != confirmPw) {
                        error = "Mật khẩu mới và xác nhận không khớp."
                        return@BqtPrimaryButton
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
            )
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

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Đơn vị vận hành & Liên hệ", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    BqtTextField(
                        value = operatorCompany,
                        onValueChange = { operatorCompany = it; error = null },
                        label = "Đơn vị vận hành",
                        placeholder = "Nhập tên đơn vị quản lý vận hành...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = hotline,
                        onValueChange = { hotline = it; error = null },
                        label = "Hotline",
                        placeholder = "1900...",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        tabularText = true,
                    )
                }
            }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Thông tin chung tòa nhà", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    BqtTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = "Tên chung cư",
                        placeholder = "Nhập tên chung cư...",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = address,
                        onValueChange = { address = it; error = null },
                        label = "Địa chỉ",
                        placeholder = "Số nhà, đường, quận/huyện...",
                        singleLine = false,
                        minLines = 2,
                    )
                    BqtTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "Ghi chú",
                        placeholder = "Ghi chú thêm...",
                        singleLine = false,
                        minLines = 2,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = BqtTheme.spacing.space1),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Thông tin các tòa (${towerDrafts.size})",
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                )
                BqtSmallActionButton(
                    text = "+ Thêm tòa",
                    enabled = !loading && !saving,
                    tone = BqtTone.Brand,
                    onClick = {
                        val seq = nextDraftSeq++
                        towerDrafts = towerDrafts + TowerInfoDraft(localKey = "new_$seq")
                    },
                )
            }

            towerDrafts.forEachIndexed { idx, draft ->
                key(draft.localKey) {
                    BqtCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Tòa ${idx + 1}", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                                if (towerDrafts.size > 1) {
                                    BqtSmallActionButton(
                                        text = "Xóa tòa",
                                        leadingIcon = AppIcons.Delete,
                                        enabled = !saving,
                                        tone = BqtTone.Danger,
                                        onClick = {
                                            if (draft.existingId != null && draft.updatedAt.isNotBlank()) {
                                                removedTowers = removedTowers + (draft.existingId to draft.updatedAt)
                                            }
                                            towerDrafts = towerDrafts.filterNot { it.localKey == draft.localKey }
                                            error = null
                                        },
                                    )
                                }
                            }

                            BqtTextField(
                                value = draft.code,
                                onValueChange = { v ->
                                    towerDrafts = towerDrafts.map { cur ->
                                        if (cur.localKey == draft.localKey) cur.copy(code = v) else cur
                                    }
                                    error = null
                                },
                                label = "Tên tòa *",
                                placeholder = "Ví dụ: B1, B2, Tháp A",
                                singleLine = true,
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                                BqtTextField(
                                    value = draft.serviceFloors,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(serviceFloors = digits) else cur
                                        }
                                    },
                                    label = "Số tầng dịch vụ",
                                    placeholder = "0",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    tabularText = true,
                                    modifier = Modifier.weight(1f),
                                )
                                BqtTextField(
                                    value = draft.apartmentFloors,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(apartmentFloors = digits) else cur
                                        }
                                    },
                                    label = "Số tầng căn hộ",
                                    placeholder = "0",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    tabularText = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                                BqtTextField(
                                    value = draft.basementFloors,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(basementFloors = digits) else cur
                                        }
                                    },
                                    label = "Số tầng hầm",
                                    placeholder = "0",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    tabularText = true,
                                    modifier = Modifier.weight(1f),
                                )
                                BqtTextField(
                                    value = draft.apartmentsPerFloor,
                                    onValueChange = { v ->
                                        val digits = v.filter(Char::isDigit)
                                        towerDrafts = towerDrafts.map { cur ->
                                            if (cur.localKey == draft.localKey) cur.copy(apartmentsPerFloor = digits) else cur
                                        }
                                    },
                                    label = "Số căn hộ mỗi tầng",
                                    placeholder = "0",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    tabularText = true,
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
                                    style = BqtTheme.typography.bodySm.tabular(),
                                    color = BqtTheme.colors.brand.primary,
                                )
                            }
                        }
                    }
                }
            }

            BqtPrimaryButton(
                text = "Lưu thông tin",
                enabled = !loading && !saving && name.isNotBlank(),
                loading = saving,
                onClick = {
                    val trimmedCodes = towerDrafts.map { it.code.trim() }
                    if (trimmedCodes.any { it.isBlank() }) {
                        val msg = "Vui lòng nhập tên tòa cho tất cả các tòa."
                        error = msg
                        AppToastController.showError(msg)
                        return@BqtPrimaryButton
                    }
                    if (trimmedCodes.any { it.length > 40 }) {
                        val msg = "Tên tòa tối đa 40 ký tự."
                        error = msg
                        AppToastController.showError(msg)
                        return@BqtPrimaryButton
                    }
                    if (trimmedCodes.map { it.lowercase() }.distinct().size != trimmedCodes.size) {
                        val msg = "Tên các tòa không được trùng nhau."
                        error = msg
                        AppToastController.showError(msg)
                        return@BqtPrimaryButton
                    }
                    scope.launch {
                        saving = true
                        error = null
                        info = null
                        try {
                            val maxAptFloors = towerDrafts.mapNotNull { it.apartmentFloors.toIntOrNull() }.maxOrNull()?.coerceIn(0, 99)
                            val maxBasementFloors = towerDrafts.mapNotNull { it.basementFloors.toIntOrNull() }.maxOrNull()?.coerceIn(0, 20)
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
                                val remainingRemovals = removedTowers.toMutableList()
                                removedTowers.forEach { (id, updatedAt) ->
                                    a.deleteTower(t, wsId, id, updatedAt)
                                    remainingRemovals.removeAll { it.first == id }
                                    removedTowers = remainingRemovals.toList()
                                }
                                towerDrafts.forEach { draft ->
                                    val srv = (draft.serviceFloors.toIntOrNull() ?: 0).coerceIn(0, 99)
                                    val apt = (draft.apartmentFloors.toIntOrNull() ?: 0).coerceIn(0, 99)
                                    val bas = (draft.basementFloors.toIntOrNull() ?: 0).coerceIn(0, 20)
                                    val perFloor = (draft.apartmentsPerFloor.toIntOrNull() ?: 0).coerceIn(0, 99)
                                    val tot = (srv + apt).coerceIn(1, 99)
                                    val tPayload = JSONObject()
                                        .put("code", draft.code.trim())
                                        .put("service_floors", srv)
                                        .put("apartment_floors", apt)
                                        .put("basement_floors", bas)
                                        .put("apartments_per_floor", perFloor)
                                        .put("total_floors", tot)
                                    val savedTower = if (draft.existingId != null) {
                                        a.updateTower(t, wsId, draft.existingId, draft.updatedAt, tPayload)
                                    } else {
                                        a.createTower(t, wsId, tPayload)
                                    }
                                    towerDrafts = towerDrafts.map { cur ->
                                        if (cur.localKey == draft.localKey) {
                                            cur.copy(
                                                existingId = savedTower.id,
                                                updatedAt = savedTower.updatedAt,
                                                code = savedTower.code,
                                            )
                                        } else {
                                            cur
                                        }
                                    }
                                }
                            }
                            info = "Đã lưu thông tin chung cư và vận hành."
                            reloadKey += 1
                        } catch (e: Exception) {
                            val msg = e.message ?: "Không thể lưu thông tin chung cư."
                            error = msg
                            AppToastController.showError(msg)
                        } finally {
                            saving = false
                        }
                    }
                },
            )
            Spacer(Modifier.height(BqtTheme.spacing.space6))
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
        shape = BqtTheme.radius.xlShape,
        containerColor = BqtTheme.colors.surface.surface,
        title = { Text("Xác nhận mật khẩu", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                Text(
                    "Nhập mật khẩu hiện tại của $email để liên kết TouchID/FaceID.",
                    style = BqtTheme.typography.bodySm,
                    color = BqtTheme.colors.text.secondary,
                )
                BqtTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = "Mật khẩu",
                    placeholder = "Nhập mật khẩu...",
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            BqtButton(
                text = "Tiếp tục",
                variant = BqtButtonVariant.Primary,
                enabled = pw.isNotBlank(),
                onClick = { onVerified(pw) },
            )
        },
        dismissButton = { BqtSecondaryButton(text = "Hủy", onClick = onDismiss) },
    )
}

@Composable
private fun AccountInfoRow(label: String, value: String) {
    BqtKeyValueRow(label = label, value = value)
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
        Column(Modifier.weight(1f).padding(end = BqtTheme.spacing.space3), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = BqtTheme.typography.bodyMd, fontWeight = FontWeight.Medium, color = BqtTheme.colors.text.primary)
            Text(subtitle, style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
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
    val isActorAdmin = uiState.activeWorkspace?.isAdmin == true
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
        TopOverlayBar("Thành viên & Quyền", onBack) {
            BqtSmallActionButton(
                text = "+ Thêm thành viên",
                onClick = { viewModel.openOverlay(OverlayDestination.AdminMemberAdd) },
                tone = BqtTone.Brand,
            )
        }
        if (loading || saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }

            BqtCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.openOverlay(OverlayDestination.AdminPermissionsMatrix) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(BqtTheme.radius.mdShape)
                            .background(BqtTheme.colors.brand.primarySubtle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Lock, contentDescription = null, tint = BqtTheme.colors.brand.primary, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Ma trận phân quyền",
                            style = BqtTheme.typography.titleCard,
                            color = BqtTheme.colors.text.primary,
                        )
                        Text(
                            "Cấu hình quyền thao tác theo từng nhóm quyền",
                            style = BqtTheme.typography.bodySm,
                            color = BqtTheme.colors.text.secondary,
                        )
                    }
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = BqtTheme.colors.text.tertiary, modifier = Modifier.size(20.dp))
                }
            }

            SectionHeader("Danh sách thành viên (${members.size})")
            members.forEach { member ->
                val canEditMember = isActorAdmin
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                        ) {
                            MemberAvatar(
                                avatarUrl = member.avatarUrl,
                                displayName = member.displayName,
                                email = member.email,
                                size = 48.dp,
                                borderColor = BqtTheme.colors.brand.primarySubtle,
                                containerColor = BqtTheme.colors.brand.primary,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                                Text(
                                    text = member.label,
                                    style = BqtTheme.typography.titleCard,
                                    color = BqtTheme.colors.text.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                                ) {
                                    BqtStatusPill(
                                        text = member.resolvedBoardPosition,
                                        tone = if (member.status == "active") BqtTone.Brand else BqtTone.Danger,
                                    )
                                    if (member.isSystemAdmin || member.role == "owner" || member.role == "admin") {
                                        BqtStatusPill("Admin", BqtTone.Warning)
                                    }
                                    val accessBadge = when (member.role) {
                                        "admin" -> "Quản trị"
                                        "editor" -> "Chỉnh sửa"
                                        "viewer" -> "Chỉ xem"
                                        else -> null
                                    }
                                    if (accessBadge != null) {
                                        BqtStatusPill(accessBadge, BqtTone.Neutral)
                                    }
                                    if (member.status != "active") {
                                        BqtStatusPill("Tạm khóa", BqtTone.Danger)
                                    }
                                }
                            }
                            if (canEditMember) {
                                Surface(
                                    color = BqtTheme.colors.brand.primarySubtle,
                                    shape = BqtTheme.radius.mdShape,
                                    border = BorderStroke(BqtTheme.strokes.card, BqtTheme.colors.brand.primary.copy(alpha = 0.25f)),
                                ) {
                                    IconButton(
                                        enabled = !saving,
                                        onClick = { editingMember = member },
                                        modifier = Modifier.bqtMinTouchTarget(),
                                    ) {
                                        Icon(AppIcons.Edit, contentDescription = "Cập nhật thành viên", tint = BqtTheme.colors.brand.primary)
                                    }
                                }
                            }
                        }

                        BqtSubtleBox {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                            ) {
                                MemberContactRow("Số điện thoại", member.phone.ifBlank { "Chưa cập nhật" })
                                MemberContactRow("Email", member.email.ifBlank { "Chưa cập nhật" })
                                MemberContactRow("Mã căn hộ", member.apartmentCode.ifBlank { "Chưa gắn căn hộ" })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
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
            onSave = { nextRole, nextStatus, nextPos, makeAdmin, nextApt, nextPhone, nextFullName ->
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
                                fullName = nextFullName.takeIf { it.isNotBlank() && it != target.displayName },
                            )
                        }
                        if ((makeAdmin && !target.isSystemAdmin) ||
                            (target.userId == uiState.me?.user?.id && (nextPhone != target.phone || nextFullName != target.displayName))
                        ) {
                            viewModel.loadProfile()
                        }
                        info = "Đã cập nhật thông tin ${nextFullName.ifBlank { target.label }}."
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
    onSave: (role: String, status: String, boardPosition: String, makeAdmin: Boolean, apartmentCode: String, phone: String, fullName: String) -> Unit,
) {
    var fullName by remember(member.userId) { mutableStateOf(member.displayName) }
    var role by remember(member.userId) { mutableStateOf(member.role) }
    var status by remember(member.userId) { mutableStateOf(member.status) }
    var boardPosition by remember(member.userId) { mutableStateOf(member.resolvedBoardPosition) }
    var transferAdmin by remember(member.userId) { mutableStateOf(false) }
    var apartmentCode by remember(member.userId) { mutableStateOf(member.apartmentCode) }
    var phone by remember(member.userId) { mutableStateOf(member.phone) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
                ) {
                    MemberAvatar(
                        avatarUrl = member.avatarUrl,
                        displayName = member.displayName,
                        email = member.email,
                        size = 42.dp,
                        borderColor = BqtTheme.colors.brand.primarySubtle,
                        containerColor = BqtTheme.colors.brand.primary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                        Text(member.label, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
                        ) {
                            BqtStatusPill(
                                text = member.resolvedBoardPosition,
                                tone = if (member.status == "active") BqtTone.Brand else BqtTone.Danger,
                            )
                            if (member.isSystemAdmin || member.role == "owner" || member.role == "admin") {
                                BqtStatusPill("Admin", BqtTone.Warning)
                            }
                        }
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            if (isActorAdmin) {
                BqtTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = "Họ tên",
                    placeholder = "Nhập họ và tên thành viên",
                    singleLine = true,
                )
            }

            BqtTextField(
                value = member.email.ifBlank { "Chưa cập nhật" },
                onValueChange = {},
                label = "Email (chỉ xem)",
                readOnly = true,
                enabled = false,
                showClearIcon = false,
                singleLine = true,
            )

            BqtTextField(
                value = phone,
                onValueChange = { phone = it },
                label = "Số điện thoại",
                placeholder = "Nhập số điện thoại",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                tabularText = true,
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
                Text("Chức danh Ban Quản trị", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                val allPositionOptions = remember(roleOptions, boardPosition) {
                    (roleOptions + listOf(boardPosition).filter { it.isNotBlank() }).distinct()
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    allPositionOptions.forEach { pos ->
                        BqtFilterChip(
                            selected = boardPosition == pos,
                            onClick = { boardPosition = pos },
                            label = pos,
                        )
                    }
                }
            }

            if (member.role != "owner" && isActorAdmin) {
                Text("Vai trò thao tác", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    listOf("admin" to "Quản trị (Toàn quyền)", "editor" to "Quyền chỉnh sửa", "viewer" to "Quyền xem").forEach { (r, lbl) ->
                        BqtFilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = lbl,
                        )
                    }
                }

                Text("Trạng thái thành viên", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                    BqtFilterChip(
                        selected = status == "active",
                        onClick = { status = "active" },
                        label = "Đang hoạt động",
                    )
                    BqtFilterChip(
                        selected = status == "suspended",
                        onClick = { status = "suspended" },
                        label = "Tạm khóa",
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = BqtTheme.spacing.space2, bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onDismiss,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Cập nhật",
                    enabled = !saving,
                    loading = saving,
                    onClick = { onSave(role, status, boardPosition, transferAdmin, apartmentCode.trim(), phone.trim(), fullName.trim()) },
                    modifier = Modifier.weight(1f),
                )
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
    val isActorSystemAdmin = uiState.activeWorkspace?.isAdmin == true
    val scope = rememberCoroutineScope()

    var invitations by remember(wsId) { mutableStateOf<List<WorkspaceInvite>>(emptyList()) }
    var apartmentCodes by remember(wsId) { mutableStateOf<List<String>>(emptyList()) }
    var roleOptions by remember(wsId) { mutableStateOf(DEFAULT_PERMISSION_ROLES) }
    var fullName by remember { mutableStateOf("") }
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

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Tạo lời mời", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    BqtTextField(
                        value = fullName,
                        onValueChange = { fullName = it; error = null },
                        label = "Họ tên",
                        placeholder = "Nguyễn Văn A",
                        singleLine = true,
                    )
                    BqtTextField(
                        value = email,
                        onValueChange = { email = it; error = null },
                        label = "Email *",
                        placeholder = "ten@example.com",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                    )
                    BqtTextField(
                        value = phone,
                        onValueChange = { phone = it; error = null },
                        label = "Số điện thoại",
                        placeholder = "09xxxxxxxx",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        tabularText = true,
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

                    Text("Nhóm quyền", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                    val selectableInviteRoles = remember(roleOptions, isActorSystemAdmin) {
                        roleOptions.filter { it != "Trưởng ban" || isActorSystemAdmin }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        selectableInviteRoles.forEach { roleName ->
                            BqtFilterChip(
                                selected = inviteRole == roleName,
                                onClick = { inviteRole = roleName },
                                label = roleName,
                            )
                        }
                    }

                    Text(
                        "Lời mời sẽ gửi qua email với tên đăng nhập là email, mật khẩu mặc định tự sinh (hiệu lực 3 ngày).",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )

                    BqtPrimaryButton(
                        text = "Gửi lời mời",
                        enabled = !saving && email.trim().isNotEmpty(),
                        loading = saving,
                        onClick = {
                            val cleanEmail = email.trim().lowercase()
                            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
                                error = "Vui lòng nhập địa chỉ email hợp lệ."
                                return@BqtPrimaryButton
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
                                            fullName = fullName.trim(),
                                        )
                                    }
                                    fullName = ""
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
                    )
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
                    BqtCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = inv.fullName.ifBlank { inv.email.ifBlank { roleLabel(inv.role) } },
                                    style = BqtTheme.typography.titleCard,
                                    color = BqtTheme.colors.text.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(BqtTheme.spacing.space2))
                                BqtStatusPill(
                                    text = if (isPending) "Chờ xác nhận" else "Hết hạn",
                                    tone = if (isPending) BqtTone.Warning else BqtTone.Neutral,
                                )
                            }

                            BqtSubtleBox {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                                ) {
                                    if (inv.fullName.isNotBlank() && inv.email.isNotBlank()) {
                                        MemberContactRow("Email", inv.email)
                                    }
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
                                    BqtSmallActionButton(
                                        text = "Thu hồi",
                                        enabled = !saving,
                                        tone = BqtTone.Danger,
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
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(BqtTheme.spacing.space8))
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
        TopOverlayBar("Ma trận phân quyền", onBack) {
            BqtSmallActionButton(
                text = "+ Nhóm quyền mới",
                onClick = { showAddRoleSheet = true },
                tone = BqtTone.Brand,
            )
        }
        if (loading || saving) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        InfoBanner(info) { info = null }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }

            Text("Nhóm quyền (${availableRoles.size})", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                availableRoles.forEach { roleName ->
                    BqtFilterChip(
                        selected = selectedRole == roleName,
                        onClick = { selectedRole = roleName },
                        label = roleName,
                    )
                }
            }

            roleRules.groupBy { it.module }.forEach { (module, rules) ->
                BqtCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                        Text(moduleNames[module] ?: module, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                        rules.sortedBy { PERMISSION_ACTIONS.indexOf(it.action).let { idx -> if (idx >= 0) idx else Int.MAX_VALUE } }.forEach { rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(actionNames[rule.action] ?: rule.action, style = BqtTheme.typography.bodyMd, color = BqtTheme.colors.text.primary)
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

    BqtModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = BqtTheme.spacing.space5, vertical = BqtTheme.spacing.space2),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Thêm nhóm quyền mới", style = BqtTheme.typography.headingSection, color = BqtTheme.colors.text.primary)
                IconButton(onClick = onDismiss, modifier = Modifier.bqtMinTouchTarget()) {
                    Icon(AppIcons.Close, contentDescription = "Đóng", tint = BqtTheme.colors.text.secondary)
                }
            }

            BqtTextField(
                value = roleName,
                onValueChange = { roleName = it; localError = null },
                label = "Tên nhóm quyền *",
                placeholder = "Ví dụ: Kế toán, Thư ký, Kỹ thuật",
                supportingError = localError,
                singleLine = true,
            )

            Text("Khởi tạo quyền mặc định", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                presetOptions.forEach { option ->
                    BqtFilterChip(
                        selected = preset == option,
                        onClick = { preset = option },
                        label = option,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = BqtTheme.spacing.space2, bottom = BqtTheme.spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Hủy",
                    enabled = !saving,
                    onClick = onDismiss,
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Tạo nhóm quyền",
                    enabled = !saving,
                    loading = saving,
                    onClick = {
                        val clean = roleName.trim()
                        if (clean.isBlank()) {
                            localError = "Vui lòng nhập tên nhóm quyền."
                            return@BqtPrimaryButton
                        }
                        if (existingRoles.any { it.equals(clean, ignoreCase = true) }) {
                            localError = "Nhóm quyền \"$clean\" đã tồn tại."
                            return@BqtPrimaryButton
                        }
                        onCreate(clean, preset)
                    },
                    modifier = Modifier.weight(1f),
                )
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
            BqtSmallActionButton(text = "+ Thêm", onClick = { showAdd = true }, tone = BqtTone.Brand)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                kinds.forEach { (k, lbl) ->
                    BqtFilterChip(selected = kindFilter == k, onClick = { kindFilter = k }, label = lbl)
                }
            }
            filtered.forEach { cat ->
                BqtCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(cat.name, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(BqtTheme.spacing.space2))
                            BqtSmallActionButton(
                                text = "Xóa",
                                leadingIcon = AppIcons.Delete,
                                enabled = !saving,
                                tone = BqtTone.Danger,
                                onClick = {
                                    scope.launch {
                                        saving = true; error = null
                                        try {
                                            viewModel.runAuthed { t, a -> a.deleteCatalog(t, wsId, cat.id, cat.updatedAt) }
                                            info = "Đã xóa danh mục."
                                            reloadKey += 1
                                            viewModel.refreshCatalogs()
                                        } catch (e: Exception) { error = e.message } finally { saving = false }
                                    }
                                },
                            )
                        }
                        if (cat.items.isNotEmpty()) {
                            Text("${cat.items.size} mục checklist: ${cat.items.joinToString(", ")}", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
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
            shape = BqtTheme.radius.xlShape,
            containerColor = BqtTheme.colors.surface.surface,
            title = {
                Text(
                    "Thêm ${kinds.firstOrNull { it.first == kindFilter }?.second ?: "danh mục"}",
                    style = BqtTheme.typography.titleCard,
                    color = BqtTheme.colors.text.primary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    BqtTextField(value = name, onValueChange = { name = it }, label = "Tên *", placeholder = "Nhập tên danh mục...")
                    if (kindFilter == "inspection_template") {
                        BqtTextField(
                            value = checklistText,
                            onValueChange = { checklistText = it },
                            label = "Danh sách mục kiểm tra (mỗi dòng 1 mục)",
                            placeholder = "Mỗi dòng 1 mục kiểm tra...",
                            singleLine = false,
                            minLines = 4,
                        )
                    }
                }
            },
            confirmButton = {
                BqtButton(
                    text = "Lưu",
                    variant = BqtButtonVariant.Primary,
                    enabled = name.isNotBlank(),
                    onClick = {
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
                    },
                )
            },
            dismissButton = { BqtSecondaryButton(text = "Hủy", onClick = { showAdd = false }) },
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
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            ErrorBanner(error) { error = null }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            ) {
                listOf(null to "Tất cả", "workspace_members" to "Thành viên", "role_permissions" to "Quyền", "fund_transactions" to "Giao dịch", "backup_job" to "Sao lưu").forEach { (k, lbl) ->
                    BqtFilterChip(selected = targetFilter == k, onClick = { targetFilter = k }, label = lbl)
                }
            }
            events.forEach { ev ->
                BqtCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1)) {
                        Text(ev.eventType, style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                        Text(
                            "${ev.actorEmail.ifBlank { ev.actorId.take(8) }} · ${formatDateTime(ev.createdAt, includeSeconds = true)}",
                            style = BqtTheme.typography.bodySm.tabular(),
                            color = BqtTheme.colors.text.secondary,
                        )
                        if (ev.targetId.isNotBlank()) {
                            Text("${ev.targetType}: ${ev.targetId}", style = BqtTheme.typography.bodySm, color = BqtTheme.colors.text.secondary)
                        }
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
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = BqtTheme.colors.brand.primary,
                trackColor = BqtTheme.colors.border.default,
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Text(
                "Bản sao lưu được backend tạo từ Supabase Postgres và các tệp đính kèm R2 (lưu giữ 30 ngày). Khôi phục luôn tạo bản dự phòng trước khi ghi đè.",
                style = BqtTheme.typography.bodySm,
                color = BqtTheme.colors.text.secondary,
            )
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            BqtPrimaryButton(
                text = "Tạo bản sao lưu ngay",
                enabled = !saving,
                loading = saving,
                onClick = {
                    scope.launch {
                        saving = true; error = null; info = null
                        try {
                            val b = viewModel.runAuthed { t, a -> a.createBackup(t, wsId) }
                            info = "Đã tạo bản sao lưu ${b.id.take(8)}…"
                            reloadKey += 1
                        } catch (e: Exception) { error = e.message } finally { saving = false }
                    }
                },
            )

            if (backups.isEmpty() && !loading) {
                EmptyStateCard("Chưa có bản sao lưu", "Bấm nút ở trên để tạo snapshot dữ liệu workspace đầu tiên.")
            } else {
                backups.forEach { b ->
                    BqtCard(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    formatDateTime(b.createdAt),
                                    style = BqtTheme.typography.titleCard.tabular(),
                                    color = BqtTheme.colors.text.primary,
                                )
                                BqtStatusPill(
                                    text = when (b.status) { "completed" -> "Hoàn tất"; "running" -> "Đang chạy"; else -> "Thất bại" },
                                    tone = when (b.status) { "completed" -> BqtTone.Success; "running" -> BqtTone.Warning; else -> BqtTone.Danger },
                                )
                            }
                            if (b.status == "completed") {
                                Text(
                                    "v${b.schemaVersion} · ${formatBytes(b.sizeBytes)} · SHA-256 ${b.checksumSha256.take(12)}…",
                                    style = BqtTheme.typography.bodySm.tabular(),
                                    color = BqtTheme.colors.text.secondary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                                    BqtSmallActionButton(
                                        text = "Tải JSON",
                                        enabled = !saving,
                                        tone = BqtTone.Brand,
                                        onClick = {
                                            pendingDownloadId = b.id
                                            downloadPicker.launch("workspace-backup-${b.createdAt.take(10)}.json")
                                        },
                                    )
                                    BqtSmallActionButton(
                                        text = "Khôi phục bản này",
                                        enabled = !saving,
                                        tone = BqtTone.Danger,
                                        onClick = { confirmRestoreId = b.id },
                                    )
                                }
                            } else if (b.errorCode.isNotBlank()) {
                                Text("Mã lỗi: ${b.errorCode}", color = BqtTheme.colors.status.danger.onSubtle, style = BqtTheme.typography.bodySm)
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
                .imePadding()
                .padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            InfoBanner(info) { info = null }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Định dạng ngày tháng", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    Text(
                        "Áp dụng cho ngày hiển thị và nhập liệu trên toàn hệ thống (mặc định: dd/mm/yyyy).",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        SystemDateFormat.entries.forEach { fmt ->
                            BqtFilterChip(
                                selected = selectedDateFormat == fmt.pattern,
                                onClick = { selectedDateFormat = fmt.pattern; info = null },
                                label = fmt.label,
                            )
                        }
                    }
                    BqtSubtleBox {
                        Text(
                            text = "Hiển thị mẫu: ${formatDate(sampleDate, pattern = selectedDateFormat)}",
                            style = BqtTheme.typography.bodyMd.tabular(),
                            fontWeight = FontWeight.Medium,
                            color = BqtTheme.colors.brand.primary,
                        )
                    }
                }
            }

            BqtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3)) {
                    Text("Định dạng số tiền & Đơn vị mặc định", style = BqtTheme.typography.titleCard, color = BqtTheme.colors.text.primary)
                    Text(
                        "Số tiền hiển thị theo nhóm 3 chữ số (dấu phẩy) và thập phân (dấu chấm). Mặc định: 18,000,000.00 VND.",
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                    )
                    Text("Đơn vị tiền tệ", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
                    ) {
                        listOf("VND", "USD", "₫").forEach { unit ->
                            BqtFilterChip(
                                selected = currencyUnit.trim() == unit,
                                onClick = { currencyUnit = unit; info = null },
                                label = unit,
                            )
                        }
                    }
                    BqtTextField(
                        value = currencyUnit,
                        onValueChange = { currencyUnit = it.take(12); info = null },
                        label = "Đơn vị mặc định",
                        placeholder = "VD: VND",
                        singleLine = true,
                    )

                    Text("Số chữ số thập phân", style = BqtTheme.typography.titleGroup, color = BqtTheme.colors.text.secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                        BqtFilterChip(
                            selected = decimalPlaces == 2,
                            onClick = { decimalPlaces = 2; info = null },
                            label = "2 số (.00)",
                        )
                        BqtFilterChip(
                            selected = decimalPlaces == 0,
                            onClick = { decimalPlaces = 0; info = null },
                            label = "Số nguyên",
                        )
                    }

                    BqtSubtleBox {
                        Text(
                            text = "Hiển thị mẫu: ${formatMoney(18_000_000L, currencyUnit = currencyUnit, decimalPlaces = decimalPlaces)}",
                            style = BqtTheme.typography.bodyMd.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = BqtTheme.colors.brand.primary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = "Khôi phục mặc định",
                    onClick = {
                        val defaults = SystemFormatSettings()
                        selectedDateFormat = defaults.dateFormat
                        currencyUnit = defaults.currencyUnit
                        decimalPlaces = defaults.decimalPlaces
                        viewModel.updateFormatSettings(defaults)
                        info = "Đã khôi phục cài đặt mặc định (dd/mm/yyyy · 18,000,000.00 VND)."
                    },
                    fullWidth = true,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = "Lưu cài đặt",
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
                )
            }
            Spacer(Modifier.height(BqtTheme.spacing.space6))
        }
    }
}
