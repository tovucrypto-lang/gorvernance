package com.buildinggovernance.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.theme.*
import java.text.NumberFormat
import java.util.Locale

fun formatVnd(value: Long): String =
    NumberFormat.getIntegerInstance(Locale("vi", "VN")).format(value) + " ₫"

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun apartmentStatusLabel(status: String): String = when (status) {
    "not_handed_over" -> "Chưa bàn giao"
    "owner_occupied" -> "Chủ sở hữu sử dụng"
    "rented" -> "Cho thuê"
    "vacant" -> "Để trống"
    else -> "Chưa xác định"
}

fun taskStatusLabel(status: String): String = when (status) {
    "todo" -> "Cần làm"
    "in_progress" -> "Đang thực hiện"
    "waiting" -> "Đang chờ"
    "completed" -> "Hoàn thành"
    "cancelled" -> "Đã hủy"
    else -> status
}

fun priorityLabel(priority: String): String = when (priority) {
    "high" -> "Cao"
    "low" -> "Thấp"
    else -> "Trung bình"
}

fun fundKindLabel(kind: String): String = when (kind) {
    "operation" -> "Quỹ hoạt động"
    "board" -> "Quỹ BQT"
    else -> "Quỹ bảo trì"
}

fun issueStatusLabel(status: String): String = when (status) {
    "open" -> "Đã ghi nhận"
    "in_progress" -> "Đang xử lý"
    "waiting" -> "Đang theo dõi"
    "resolved" -> "Đã khắc phục"
    "closed" -> "Hoàn tất"
    else -> status
}

fun issueSourceLabel(source: String): String = when (source) {
    "personal_observation" -> "Quan sát cá nhân"
    "resident_feedback" -> "Phản ánh cư dân"
    "bql_report" -> "Báo cáo BQL"
    "inspection" -> "Kiểm tra"
    "technical_incident" -> "Sự cố kỹ thuật"
    "vendor_report" -> "Nhà cung cấp"
    else -> "Khác"
}

fun maintenanceStatusLabel(status: String): String = when (status) {
    "planned" -> "Dự kiến"
    "in_progress" -> "Đang thực hiện"
    "completed" -> "Hoàn tất"
    "cancelled" -> "Đã hủy"
    else -> status
}

fun inspectionResultLabel(result: String): String = when (result) {
    "passed" -> "Đạt"
    "failed" -> "Không đạt"
    "follow_up" -> "Theo dõi"
    else -> "N/A"
}

fun roleLabel(role: String): String = when (role) {
    "owner" -> "Owner"
    "admin" -> "Admin"
    "editor" -> "Editor"
    else -> "Viewer"
}

@Composable
fun StatusPill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PriorityPill(priority: String) {
    val (bg, fg) = when (priority) {
        "high" -> BrandErrorContainer to BrandError
        "low" -> BrandSurfaceVariant to BrandMutedText
        else -> BrandWarningContainer to BrandWarning
    }
    StatusPill(priorityLabel(priority), bg, fg)
}

@Composable
fun ErrorBanner(message: String?, onDismiss: (() -> Unit)? = null) {
    if (message.isNullOrBlank()) return
    Surface(
        color = BrandErrorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(message, color = BrandError, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        }
    }
}

@Composable
fun InfoBanner(message: String?, onDismiss: (() -> Unit)? = null) {
    if (message.isNullOrBlank()) return
    Surface(
        color = BrandSuccessContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(message, color = BrandSuccess, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text("OK") }
            }
        }
    }
}

@Composable
fun LocalTestModeBanner(isSandbox: Boolean) {
    Surface(
        color = BrandWarningContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = if (isSandbox) {
                "MÔI TRƯỜNG TEST LOCAL (Dữ liệu trên thiết bị · Không phải máy chủ thật)"
            } else {
                "CHẾ ĐỘ DEBUG · Kết nối Local Backend Test Server"
            },
            color = BrandWarning,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun EmptyStateCard(title: String, hint: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(hint, style = MaterialTheme.typography.bodySmall, color = BrandMutedText)
        }
    }
}

@Composable
fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "Xác nhận",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = BrandError),
            ) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}
