package com.buildinggovernance.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

private const val maxAttachmentBytes = 10 * 1024 * 1024
private val supportedAttachmentTypes = setOf("image/jpeg", "image/png", "image/webp", "application/pdf")

@Composable
internal fun AttachmentsPanel(
    session: AuthSession,
    workspaceId: String,
    backendClient: BackendClient,
    onBack: () -> Unit,
    relatedEntityType: String? = null,
    relatedEntityId: String? = null,
    relatedEntityLabel: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attachments by remember(workspaceId) { mutableStateOf(emptyList<JSONObject>()) }
    var loading by remember(workspaceId) { mutableStateOf(true) }
    var uploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var downloadId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var pendingDownload by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(session.accessToken, workspaceId, relatedEntityType, relatedEntityId, reloadKey) {
        loading = true
        error = null
        try {
            attachments = withContext(Dispatchers.IO) {
                backendClient.attachments(session.accessToken, workspaceId, relatedEntityType, relatedEntityId).toObjects()
            }
        } catch (failure: Exception) {
            error = failure.message ?: "Không thể tải danh sách tệp."
        } finally {
            loading = false
        }
    }

    val downloadPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { destination ->
        val attachment = pendingDownload
        pendingDownload = null
        if (destination != null && attachment != null) {
            scope.launch {
                val id = attachment.optString("id")
                downloadId = id
                downloadProgress = 0f
                error = null
                info = null
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        backendClient.downloadAttachment(
                            session.accessToken,
                            workspaceId,
                            id,
                            attachment.optLong("size_bytes"),
                        ) { received, total ->
                            scope.launch {
                                downloadProgress = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else 0f
                            }
                        }
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(destination)?.use { output -> output.write(bytes) }
                            ?: throw IOException("Không thể ghi tệp vào vị trí đã chọn.")
                    }
                    downloadProgress = 1f
                    info = "Đã tải ${attachment.optString("file_name")} xuống thiết bị."
                } catch (failure: Exception) {
                    error = failure.message ?: "Không thể tải tệp xuống."
                } finally {
                    downloadId = null
                }
            }
        }
    }

    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                uploading = true
                uploadProgress = 0f
                error = null
                info = null
                try {
                    val details = withContext(Dispatchers.IO) { readPickedAttachment(context, uri) }
                    withContext(Dispatchers.IO) {
                        backendClient.uploadAttachment(
                            session.accessToken,
                            workspaceId,
                            details.fileName,
                            details.contentType,
                            details.bytes,
                            relatedEntityType,
                            relatedEntityId,
                        ) { sent, total ->
                            scope.launch {
                                uploadProgress = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
                            }
                        }
                    }
                    info = "Đã tải ${details.fileName} lên workspace."
                    reloadKey += 1
                } catch (failure: Exception) {
                    error = failure.message ?: "Không thể tải tệp lên."
                } finally {
                    uploading = false
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Workspace") }
        Text(relatedEntityLabel?.let { "Tệp đính kèm · $it" } ?: "Tệp dùng chung", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(if (relatedEntityId.isNullOrBlank()) "Tệp được lưu riêng tư trên R2. Workspace và quyền thành viên do backend kiểm tra." else "Tệp được liên kết với bản ghi này và chỉ thành viên có quyền mới truy cập được.")
        Spacer(Modifier.height(12.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Button(
            enabled = !uploading && downloadId == null,
            onClick = { uploadPicker.launch(supportedAttachmentTypes.toTypedArray()) },
        ) { Text(if (uploading) "Đang tải lên…" else "Chọn ảnh hoặc PDF") }
        if (uploading) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { uploadProgress }, modifier = Modifier.fillMaxWidth())
            Text("Đã tải lên ${(uploadProgress * 100).toInt()}% · tối đa 10 MB")
        }
        if (loading) CircularProgressIndicator()
        if (!loading && attachments.isEmpty()) Text("Chưa có tệp được chia sẻ trong workspace.")
        attachments.forEach { attachment ->
            val id = attachment.optString("id")
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(attachment.optString("file_name"), style = MaterialTheme.typography.titleMedium)
                    Text("${attachment.optString("content_type")} · ${formatAttachmentSize(attachment.optLong("size_bytes"))}")
                    Text("Tải lên ${attachment.optString("created_at").replace('T', ' ').take(16)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            enabled = downloadId == null && !uploading,
                            onClick = {
                                pendingDownload = attachment
                                downloadPicker.launch(attachment.optString("file_name", "attachment"))
                            },
                        ) { Text(if (downloadId == id) "Đang tải…" else "Tải xuống") }
                        TextButton(
                            enabled = !loading && !uploading && downloadId == null,
                            onClick = { reloadKey += 1 },
                        ) { Text("Làm mới") }
                    }
                    if (downloadId == id) {
                        LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                        Text("Đang tải xuống ${(downloadProgress * 100).toInt()}%")
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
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

private fun formatAttachmentSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${bytes / (1024 * 1024)} MB"
}

private fun org.json.JSONArray.toObjects(): List<JSONObject> = buildList {
    for (index in 0 until length()) optJSONObject(index)?.let(::add)
}
