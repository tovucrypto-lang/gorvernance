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
import com.buildinggovernance.app.ui.theme.BrandError
import com.buildinggovernance.app.ui.theme.BrandMutedText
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

    Column(Modifier.fillMaxSize()) {
        TopOverlayBar(relatedEntityLabel?.let { "Tệp · $it" } ?: "Tài liệu & Tệp dùng chung", onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Tệp được lưu riêng tư trên Cloudflare R2 và kiểm tra quyền qua backend Worker (tối đa 10 MB; hỗ trợ JPEG, PNG, WebP, PDF).",
                style = MaterialTheme.typography.bodySmall,
                color = BrandMutedText,
            )
            ErrorBanner(error) { error = null }
            InfoBanner(info) { info = null }

            if (canCreate) {
                Button(
                    enabled = !uploading && downloadId == null,
                    onClick = { uploadPicker.launch(supportedAttachmentTypes.toTypedArray()) },
                ) { Text(if (uploading) "Đang tải lên…" else "+ Chọn ảnh hoặc PDF") }
            }
            if (uploading) {
                LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
                Text("Đang tải lên ${(uploadProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            }

            if (!loading && attachments.isEmpty()) {
                EmptyStateCard("Chưa có tệp đính kèm", "Chọn ảnh hoặc PDF để tải lên và chia sẻ với các thành viên có quyền.")
            } else {
                attachments.forEach { item ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.fileName, style = MaterialTheme.typography.titleMedium)
                            Text("${item.contentType} · ${formatBytes(item.sizeBytes)} · ${item.createdAt.replace('T', ' ').take(16)}", style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    enabled = downloadId == null && !uploading,
                                    onClick = {
                                        pendingDownload = item
                                        downloadPicker.launch(item.fileName.ifBlank { "attachment" })
                                    },
                                ) { Text(if (downloadId == item.id) "Đang tải…" else "Tải xuống") }
                                if (canDelete) {
                                    TextButton(enabled = downloadId == null && !uploading, onClick = { deleteTarget = item }) {
                                        Text("Xóa", color = BrandError)
                                    }
                                }
                            }
                            if (downloadId == item.id) {
                                LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                                Text("Đang tải xuống ${(downloadProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                            }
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
