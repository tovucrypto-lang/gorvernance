package com.buildinggovernance.app.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.model.AttachmentItem
import com.buildinggovernance.app.ui.AppUiState
import com.buildinggovernance.app.ui.AppViewModel
import com.buildinggovernance.app.ui.components.*
import com.buildinggovernance.app.ui.designsystem.components.BqtCard
import com.buildinggovernance.app.ui.designsystem.components.BqtDashedZone
import com.buildinggovernance.app.ui.designsystem.components.BqtProgressBar
import com.buildinggovernance.app.ui.designsystem.components.BqtSmallActionButton
import com.buildinggovernance.app.ui.designsystem.components.BqtTone
import com.buildinggovernance.app.ui.designsystem.components.BqtTopOverlayBar
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.tokens.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

private const val maxAttachmentBytes = 10 * 1024 * 1024
private val supportedAttachmentTypes = setOf("image/jpeg", "image/png", "image/webp", "application/pdf")

@Composable
fun AttachmentsScreen(
    uiState: AppUiState,
    viewModel: AppViewModel,
    relatedEntityType: String? = null,
    relatedEntityId: String? = null,
    relatedEntityLabel: String? = null,
    onBack: () -> Unit,
) {
    val wsId = uiState.workspaceId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canCreate = viewModel.can("attachments", "create")
    val canDelete = viewModel.can("attachments", "delete")

    var attachments by remember(wsId) { mutableStateOf<List<AttachmentItem>>(emptyList()) }
    var loading by remember(wsId) { mutableStateOf(true) }
    var uploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var downloadId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var pendingDownload by remember { mutableStateOf<AttachmentItem?>(null) }
    var deleteTarget by remember { mutableStateOf<AttachmentItem?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(wsId, relatedEntityType, relatedEntityId, reloadKey) {
        if (wsId.isBlank()) return@LaunchedEffect
        loading = true; error = null
        try {
            attachments = viewModel.runAuthed { t, a -> a.attachments(t, wsId, relatedEntityType, relatedEntityId) }
        } catch (e: Exception) {
            error = e.message ?: "Không thể tải danh sách tệp."
        } finally { loading = false }
    }

    val downloadPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { destination ->
        val item = pendingDownload
        pendingDownload = null
        if (destination != null && item != null) {
            scope.launch {
                downloadId = item.id; downloadProgress = 0f; error = null; info = null
                try {
                    val bytes = viewModel.runAuthed { t, a ->
                        a.downloadAttachment(t, wsId, item.id, item.sizeBytes) { received, total ->
                            scope.launch {
                                downloadProgress = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else 0f
                            }
                        }
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(destination)?.use { it.write(bytes) }
                            ?: throw IOException("Không thể ghi tệp vào vị trí đã chọn.")
                    }
                    downloadProgress = 1f
                    info = "Đã tải ${item.fileName} xuống thiết bị."
                } catch (e: Exception) {
                    error = e.message ?: "Không thể tải tệp xuống."
                } finally { downloadId = null }
            }
        }
    }

    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                uploading = true; uploadProgress = 0f; error = null; info = null
                try {
                    val details = withContext(Dispatchers.IO) { readPickedAttachment(context, uri) }
                    viewModel.runAuthed { t, a ->
                        a.uploadAttachment(t, wsId, details.fileName, details.contentType, details.bytes, relatedEntityType, relatedEntityId) { sent, total ->
                            scope.launch {
                                uploadProgress = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
                            }
                        }
                    }
                    info = "Đã tải ${details.fileName} lên workspace."
                    reloadKey += 1
                } catch (e: Exception) {
                    error = e.message ?: "Không thể tải tệp lên."
                } finally { uploading = false }
            }
        }
    }

    val colors = BqtTheme.colors
    Column(Modifier.fillMaxSize()) {
        BqtTopOverlayBar(
            title = relatedEntityLabel?.let { "Tệp · $it" } ?: "Tài liệu & Tệp dùng chung",
            onBack = onBack,
        )
        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = colors.brand.primary,
                trackColor = colors.chart.track,
            )
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(BqtTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
        ) {
            Text(
                "Tệp được lưu riêng tư trên Cloudflare R2 và kiểm tra quyền qua backend Worker (tối đa 10 MB; hỗ trợ JPEG, PNG, WebP, PDF).",
                style = BqtTheme.typography.bodySm,
                color = colors.text.secondary,
            )
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            if (canCreate) {
                BqtDashedZone(
                    title = if (uploading) "Đang tải tệp lên (${(uploadProgress * 100).toInt()}%)..." else "Tải lên chứng từ / Tài liệu",
                    subtitle = "Hỗ trợ JPG, PNG, WebP, PDF (tối đa 10 MB)",
                    onClick = if (!uploading && downloadId == null) {
                        { uploadPicker.launch(supportedAttachmentTypes.toTypedArray()) }
                    } else null,
                )
            }
            if (uploading) {
                BqtProgressBar(
                    progress = uploadProgress,
                    tone = BqtTone.Brand,
                    labelLeft = "Đang tải tệp lên",
                    labelRight = "${(uploadProgress * 100).toInt()}%",
                )
            }

            if (!loading && attachments.isEmpty()) {
                EmptyStateCard("Chưa có tệp đính kèm", "Chọn ảnh hoặc PDF để tải lên và chia sẻ với các thành viên có quyền.")
            } else {
                attachments.forEach { item ->
                    BqtCard {
                        Text(item.fileName, style = BqtTheme.typography.titleGroup, color = colors.text.primary)
                        Text(
                            "${item.contentType} · ${formatBytes(item.sizeBytes)} · ${formatDateTime(item.createdAt)}",
                            style = BqtTheme.typography.bodySm.tabular(),
                            color = colors.text.secondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2)) {
                            BqtSmallActionButton(
                                text = if (downloadId == item.id) "Đang tải…" else "Tải xuống",
                                leadingIcon = AppIcons.Export,
                                enabled = downloadId == null && !uploading,
                                onClick = {
                                    pendingDownload = item
                                    downloadPicker.launch(item.fileName.ifBlank { "attachment" })
                                },
                            )
                            if (canDelete) {
                                BqtSmallActionButton(
                                    text = "Xóa",
                                    leadingIcon = BqtIcons.Delete.line,
                                    tone = BqtTone.Danger,
                                    enabled = downloadId == null && !uploading,
                                    onClick = { deleteTarget = item },
                                )
                            }
                        }
                        if (downloadId == item.id) {
                            BqtProgressBar(
                                progress = downloadProgress,
                                tone = BqtTone.Brand,
                                labelLeft = "Đang tải xuống",
                                labelRight = "${(downloadProgress * 100).toInt()}%",
                            )
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Xóa tệp ${target.fileName}?",
            message = "Tệp sẽ bị gỡ khỏi danh sách hiển thị (xóa mềm theo chính sách kiểm toán).",
            confirmText = "Xóa",
            onConfirm = {
                scope.launch {
                    try {
                        viewModel.runAuthed { t, a -> a.deleteAttachment(t, wsId, target.id, target.updatedAt) }
                        info = "Đã xóa mềm tệp."
                        reloadKey += 1
                    } catch (e: Exception) { error = e.message }
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

private data class PickedAttachment(val fileName: String, val contentType: String, val bytes: ByteArray)

private fun readPickedAttachment(context: Context, uri: Uri): PickedAttachment {
    val resolver = context.contentResolver
    var fileName = ""
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) fileName = cursor.getString(0).orEmpty()
    }
    if (fileName.isBlank()) fileName = "attachment"
    val contentType = resolver.getType(uri)?.substringBefore(';')?.lowercase()
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
        ?: throw IOException("Không xác định được định dạng tệp.")
    if (contentType !in supportedAttachmentTypes) throw IOException("Chỉ hỗ trợ ảnh JPEG, PNG, WebP và PDF.")
    val output = ByteArrayOutputStream()
    resolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > maxAttachmentBytes) throw IOException("Tệp đính kèm tối đa 10 MB.")
            output.write(buffer, 0, count)
        }
    } ?: throw IOException("Không thể đọc tệp đã chọn.")
    if (output.size() == 0) throw IOException("Tệp đang trống.")
    return PickedAttachment(fileName, contentType, output.toByteArray())
}
