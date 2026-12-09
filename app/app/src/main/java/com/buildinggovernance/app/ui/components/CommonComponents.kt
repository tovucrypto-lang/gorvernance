package com.buildinggovernance.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.buildinggovernance.app.model.MaintenanceRecord
import com.buildinggovernance.app.model.TaskItem
import com.buildinggovernance.app.ui.theme.*
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class SystemDateFormat(val pattern: String, val label: String, val example: String) {
    DD_MM_YYYY("dd/MM/yyyy", "dd/mm/yyyy", "06/12/2026"),
    DD_MM_YYYY_DASH("dd-MM-yyyy", "dd-mm-yyyy", "06-12-2026"),
    YYYY_MM_DD("yyyy-MM-dd", "yyyy-mm-dd", "2026-12-06"),
}

data class SystemFormatSettings(
    val dateFormat: String = SystemDateFormat.DD_MM_YYYY.pattern,
    val currencyUnit: String = "VND",
    val decimalPlaces: Int = 2,
) {
    fun dateFormatLabel(): String =
        SystemDateFormat.entries.firstOrNull { it.pattern == dateFormat }?.label ?: "dd/mm/yyyy"
}

object SystemFormatRegistry {
    var current by mutableStateOf(SystemFormatSettings())
        private set

    fun update(settings: SystemFormatSettings) {
        current = settings.copy(
            dateFormat = settings.dateFormat.ifBlank { SystemDateFormat.DD_MM_YYYY.pattern },
            currencyUnit = settings.currencyUnit.trim().ifBlank { "VND" },
            decimalPlaces = settings.decimalPlaces.coerceIn(0, 2),
        )
    }
}

fun systemCurrencyUnit(): String = SystemFormatRegistry.current.currencyUnit.ifBlank { "VND" }

fun systemDatePattern(): String = SystemFormatRegistry.current.dateFormat.ifBlank { SystemDateFormat.DD_MM_YYYY.pattern }

fun systemDateLabel(): String = SystemFormatRegistry.current.dateFormatLabel()

fun formatMoney(
    value: Long,
    currencyUnit: String = SystemFormatRegistry.current.currencyUnit,
    decimalPlaces: Int = SystemFormatRegistry.current.decimalPlaces,
): String {
    val symbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }
    val pattern = if (decimalPlaces > 0) {
        "#,##0." + "0".repeat(decimalPlaces)
    } else {
        "#,##0"
    }
    val numberStr = DecimalFormat(pattern, symbols).format(value.toDouble())
    val unit = currencyUnit.trim().ifBlank { "VND" }
    return "$numberStr $unit"
}

fun formatVnd(value: Long): String = formatMoney(value)

fun formatVndCompact(value: Long): String {
    val abs = kotlin.math.abs(value)
    val sign = if (value < 0) "-" else ""
    return when {
        abs >= 1_000_000_000L -> {
            val v = abs / 1_000_000_000.0
            sign + (if (v % 1.0 == 0.0) "${v.toLong()}" else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')) + " Tỷ"
        }
        abs >= 1_000_000L -> {
            val v = abs / 1_000_000.0
            sign + (if (v % 1.0 == 0.0) "${v.toLong()}" else String.format(Locale.US, "%.1f", v).trimEnd('0').trimEnd('.')) + " Tr"
        }
        abs >= 1_000L -> "$sign${abs / 1_000L}K"
        else -> "$sign$abs"
    }
}

private fun parseLocalDateFlexible(raw: String): LocalDate? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(trimmed)?.let { m ->
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val d = m.groupValues[3].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, mo, d) }.getOrNull()
    }
    Regex("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})$").matchEntire(trimmed)?.let { m ->
        val d = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val y = m.groupValues[3].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, mo, d) }.getOrNull()
    }
    return null
}

fun formatDate(
    raw: String,
    pattern: String = systemDatePattern(),
    fallback: String = "",
): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return fallback
    val date = parseLocalDateFlexible(trimmed) ?: return trimmed
    return runCatching { date.format(DateTimeFormatter.ofPattern(pattern)) }.getOrElse { trimmed }
}

fun formatDateTime(
    raw: String,
    includeSeconds: Boolean = false,
    pattern: String = systemDatePattern(),
): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val timeFmt = if (includeSeconds) "HH:mm:ss" else "HH:mm"
    val fullFmt = DateTimeFormatter.ofPattern("$pattern $timeFmt")
    val zone = ZoneId.systemDefault()
    runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDateTime() }.getOrNull()?.let {
        return it.format(fullFmt)
    }
    runCatching { Instant.parse(trimmed).atZone(zone).toLocalDateTime() }.getOrNull()?.let {
        return it.format(fullFmt)
    }
    Regex("^(\\d{4})-(\\d{2})-(\\d{2})[T ](\\d{2}):(\\d{2})(?::(\\d{2}))?").find(trimmed)?.let { m ->
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        val d = m.groupValues[3].toInt()
        val hh = m.groupValues[4].toInt()
        val mm = m.groupValues[5].toInt()
        val ss = m.groupValues[6].toIntOrNull() ?: 0
        runCatching { LocalDateTime.of(y, mo, d, hh, mm, ss).format(fullFmt) }.getOrNull()?.let { return it }
    }
    return formatDate(trimmed, pattern, trimmed)
}

fun formatMonthYear(raw: String, pattern: String = systemDatePattern()): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    val sep = if (pattern.contains('-')) "-" else "/"
    Regex("^(\\d{4})[/-](\\d{1,2})$").matchEntire(trimmed)?.let { m ->
        val yyyy = m.groupValues[1]
        val mm = m.groupValues[2].padStart(2, '0')
        return if (pattern.startsWith("yyyy")) "$yyyy$sep$mm" else "$mm$sep$yyyy"
    }
    Regex("^(\\d{1,2})[/-](\\d{4})$").matchEntire(trimmed)?.let { m ->
        val mm = m.groupValues[1].padStart(2, '0')
        val yyyy = m.groupValues[2]
        return if (pattern.startsWith("yyyy")) "$yyyy$sep$mm" else "$mm$sep$yyyy"
    }
    return trimmed
}

fun parseDateInputToIso(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return ""
    return parseLocalDateFlexible(trimmed)?.toString()
}

fun parseMonthYearInputToIso(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return ""
    Regex("^(\\d{4})[/-](\\d{1,2})$").matchEntire(trimmed)?.let { m ->
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        if (mo !in 1..12 || y !in 1900..2200) return null
        return "${y.toString().padStart(4, '0')}-${mo.toString().padStart(2, '0')}"
    }
    Regex("^(\\d{1,2})[/-](\\d{4})$").matchEntire(trimmed)?.let { m ->
        val mo = m.groupValues[1].toIntOrNull() ?: return null
        val y = m.groupValues[2].toIntOrNull() ?: return null
        if (mo !in 1..12 || y !in 1900..2200) return null
        return "${y.toString().padStart(4, '0')}-${mo.toString().padStart(2, '0')}"
    }
    return null
}

fun timeGreeting(timezone: String): String {
    val hour = runCatching {
        ZonedDateTime.now(ZoneId.of(timezone.ifBlank { "Asia/Ho_Chi_Minh" })).hour
    }.getOrElse { ZonedDateTime.now().hour }
    return when (hour) {
        in 5..11 -> "Chào buổi sáng"
        in 12..13 -> "Chào buổi trưa"
        in 14..17 -> "Chào buổi chiều"
        else -> "Chào buổi tối"
    }
}

fun userInitials(displayName: String, email: String): String {
    val cleaned = displayName.substringBefore("(").trim()
    val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.size >= 2) {
        return "${words.first().first().uppercaseChar()}${words.last().first().uppercaseChar()}"
    }
    if (words.size == 1 && words[0].length >= 2) {
        return words[0].take(2).uppercase()
    }
    return email.substringBefore("@").take(2).uppercase().ifBlank { "BG" }
}

fun auditEventLabel(eventType: String): String = when {
    eventType.startsWith("tasks.insert") -> "Tạo công việc mới"
    eventType.startsWith("tasks.update") -> "Cập nhật công việc"
    eventType.startsWith("tasks.delete") -> "Xóa công việc"
    eventType.startsWith("issues.insert") -> "Ghi nhận sự cố mới"
    eventType.startsWith("issues.update") -> "Cập nhật sự cố"
    eventType.startsWith("transactions.insert") -> "Ghi nhận thu/chi quỹ"
    eventType.startsWith("maintenance_spending.insert") -> "Ghi nhận chi bảo trì"
    eventType.startsWith("maintenance_records.") -> "Cập nhật bảo trì định kỳ"
    eventType.startsWith("inspections.") -> "Kiểm tra hiện trường"
    eventType.startsWith("apartments.") -> "Cập nhật căn hộ"
    eventType == "backup.completed" -> "Hoàn tất sao lưu dữ liệu"
    eventType == "backup.running" -> "Đang tạo bản sao lưu"
    eventType == "backup.failed" -> "Sao lưu dữ liệu thất bại"
    eventType == "backup.restored" -> "Khôi phục từ bản sao lưu"
    eventType.startsWith("backup.") || eventType.startsWith("backups.") -> "Sao lưu / Khôi phục dữ liệu"
    eventType.startsWith("invitations.") -> "Quản lý lời mời thành viên"
    eventType == "workspace.owner_bootstrapped" -> "Khởi tạo workspace"
    else -> eventType
}

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun formatApartmentTypeLabel(rawType: String): String {
    val trimmed = rawType.trim()
    if (trimmed.isBlank()) return ""
    val brMatch = Regex("^(\\d+)\\s*BR$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
    return if (brMatch != null) {
        "${brMatch.groupValues[1]} phòng ngủ"
    } else {
        trimmed.replace(Regex("\\b(\\d+)\\s*BR\\b", RegexOption.IGNORE_CASE), "$1 phòng ngủ")
    }
}

fun apartmentStatusLabel(status: String): String = when (status) {
    "not_handed_over" -> "Chưa bàn giao"
    "owner_occupied" -> "Chủ sở hữu sử dụng"
    "rented" -> "Cho thuê"
    "vacant" -> "Để trống"
    else -> "Chưa xác định"
}

fun isApartmentHandedOver(apt: com.buildinggovernance.app.model.Apartment): Boolean =
    apt.status in listOf("owner_occupied", "rented", "vacant") ||
        (apt.status != "not_handed_over" && apt.handoverDate.isNotBlank())

fun communityRoomStatusLabel(status: String): String = when (status) {
    "rented" -> "Cho thuê"
    "scheduled" -> "Có lịch"
    else -> "Rảnh"
}

fun formatSqm(value: Double?): String {
    if (value == null) return "0"
    return if (value % 1.0 == 0.0) {
        NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(value.toLong())
    } else {
        String.format(Locale.forLanguageTag("vi-VN"), "%.1f", value).trimEnd('0').trimEnd(',')
    }
}

fun taskStatusLabel(status: String): String = when (status) {
    "todo" -> "Cần làm"
    "in_progress" -> "Đang thực hiện"
    "waiting" -> "Đang chờ"
    "completed" -> "Hoàn thành"
    "cancelled" -> "Đã hủy"
    else -> status
}

fun taskStatusColors(status: String): Pair<Color, Color> = when (status) {
    "in_progress" -> BrandPrimaryContainer to BrandPrimary
    "waiting" -> BrandWarningContainer to BrandWarning
    "completed" -> BrandSuccessContainer to BrandSuccess
    "cancelled" -> BrandErrorContainer to BrandError
    else -> BrandSurfaceVariant to BrandMutedText
}

fun priorityLabel(priority: String): String = when (priority) {
    "high" -> "Cao"
    "low" -> "Thấp"
    else -> "Trung bình"
}

fun fundKindLabel(kind: String): String = when (kind) {
    "operation" -> "Quỹ Hoạt động"
    "board" -> "Quỹ Ban quản trị"
    else -> "Quỹ bảo trì"
}

fun fundTransactionStatusLabel(status: String): String = when (status) {
    "pending" -> "Chờ duyệt"
    "cancelled" -> "Đã hủy"
    else -> "Hoàn tất"
}

fun fundTransactionStatusColors(status: String): Pair<Color, Color> = when (status) {
    "pending" -> BrandWarningContainer to BrandWarning
    "cancelled" -> BrandSurfaceVariant to BrandMutedText
    else -> BrandSuccessContainer to BrandSuccess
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

fun maintenanceStatusColors(status: String): Pair<Color, Color> = when (status) {
    "completed" -> BrandSuccessContainer to BrandSuccess
    "in_progress" -> BrandWarningContainer to BrandWarning
    "planned" -> BrandPrimaryContainer to BrandPrimary
    else -> BrandSurfaceVariant to BrandMutedText
}

fun systemStatusLabel(status: String): String = when (status) {
    "active" -> "Hoạt động"
    "under_maintenance" -> "Đang bảo trì"
    "inactive" -> "Ngưng hoạt động"
    "disposed" -> "Đã thanh lý"
    else -> status
}

fun systemStatusColors(status: String): Pair<Color, Color> = when (status) {
    "active" -> BrandSuccessContainer to BrandSuccess
    "under_maintenance" -> BrandWarningContainer to BrandWarning
    "inactive", "disposed" -> BrandErrorContainer to BrandError
    else -> BrandSurfaceVariant to BrandMutedText
}

fun systemCategoryIcon(category: String): ImageVector = when {
    category.contains("Thang máy", ignoreCase = true) -> AppIcons.Elevator
    category.contains("nước", ignoreCase = true) || category.contains("bơm", ignoreCase = true) -> AppIcons.WaterDrop
    category.contains("PCCC", ignoreCase = true) || category.contains("cháy", ignoreCase = true) -> AppIcons.FireSafety
    category.contains("điện", ignoreCase = true) || category.contains("phát", ignoreCase = true) -> AppIcons.Bolt
    else -> AppIcons.SystemChip
}

fun dialPhoneNumber(context: Context, rawPhone: String) {
    val clean = rawPhone.filter { it.isDigit() || it == '+' }
    if (clean.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

@Composable
fun InlineCallButton(
    phone: String,
    onCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (phone.isBlank()) return
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(BrandPrimaryContainer)
            .clickable(onClick = onCall),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Phone,
            contentDescription = "Gọi $phone",
            tint = BrandPrimary,
            modifier = Modifier.size(15.dp),
        )
    }
}

fun isMaintenanceOverdue(record: MaintenanceRecord, today: LocalDate = LocalDate.now()): Boolean {
    if (record.status !in listOf("planned", "in_progress")) return false
    val d = runCatching { LocalDate.parse(record.scheduledAt.take(10)) }.getOrNull() ?: return false
    return d.isBefore(today)
}

fun isMaintenanceDueToday(record: MaintenanceRecord, today: LocalDate = LocalDate.now()): Boolean {
    if (record.status !in listOf("planned", "in_progress")) return false
    val d = runCatching { LocalDate.parse(record.scheduledAt.take(10)) }.getOrNull() ?: return false
    return d.isEqual(today)
}

@Composable
fun TaskPrioritySummaryRow(
    task: TaskItem,
    showChevron: Boolean = false,
    originBadge: String? = null,
    onClick: () -> Unit,
) {
    val (thumbBg, thumbFg) = when {
        task.isOverdue -> BrandErrorContainer to BrandError
        task.isDueToday || task.priority == "high" -> BrandWarningContainer to BrandWarning
        else -> BrandPrimaryContainer to BrandPrimary
    }
    val thumbIcon = when {
        task.category.contains("Tài chính", ignoreCase = true) -> AppIcons.Finance
        task.category.contains("Kỹ thuật", ignoreCase = true) ||
            task.category.contains("Vận hành", ignoreCase = true) ||
            task.category.contains("Quản trị", ignoreCase = true) -> AppIcons.Operations
        task.category.contains("PCCC", ignoreCase = true) ||
            task.category.contains("Kiểm tra", ignoreCase = true) -> AppIcons.Alert
        task.category.contains("Cư dân", ignoreCase = true) -> AppIcons.Building
        else -> AppIcons.Task
    }
    val (statusBg, statusFg) = taskStatusColors(task.status)
    val dueText = buildString {
        append("Hạn: ")
        append(formatDate(task.dueDate, fallback = "Chưa đặt"))
        if (task.isOverdue) append(" · Quá hạn")
        else if (task.isDueToday) append(" · Hôm nay")
    }
    val dueColor = when {
        task.isOverdue -> BrandError
        task.isDueToday -> BrandWarning
        else -> BrandMutedText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(thumbBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                thumbIcon,
                contentDescription = task.category.ifBlank { "Công việc" },
                tint = thumbFg,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dueText,
                style = MaterialTheme.typography.bodySmall,
                color = dueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(taskStatusLabel(task.status), statusBg, statusFg)
                if (!originBadge.isNullOrBlank()) {
                    StatusPill(originBadge, BrandSurfaceVariant, BrandMutedText)
                }
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                AppIcons.ChevronRight,
                contentDescription = null,
                tint = BrandMutedText,
                modifier = Modifier.padding(top = 12.dp).size(18.dp),
            )
        }
    }
}

@Composable
fun MaintenanceFollowUpSummaryRow(
    record: MaintenanceRecord,
    systemName: String,
    showChevron: Boolean = false,
    showOriginBadge: Boolean = true,
    onClick: () -> Unit,
) {
    val overdue = isMaintenanceOverdue(record)
    val dueToday = isMaintenanceDueToday(record)
    val (thumbBg, thumbFg) = when {
        overdue -> BrandErrorContainer to BrandError
        dueToday || record.status == "in_progress" -> BrandWarningContainer to BrandWarning
        else -> BrandPrimaryContainer to BrandPrimary
    }
    val (stBg, stFg) = maintenanceStatusColors(record.status)
    val dateStr = record.scheduledAt.ifBlank { record.completedAt }.take(10)
    val scheduleText = buildString {
        append("Lịch: ")
        append(formatDate(dateStr, fallback = "Chưa ấn định"))
        if (overdue) append(" · Quá hạn")
        else if (dueToday) append(" · Hôm nay")
        if (systemName.isNotBlank()) append(" · $systemName")
    }
    val dateColor = when {
        overdue -> BrandError
        dueToday -> BrandWarning
        else -> BrandMutedText
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(thumbBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Calendar,
                contentDescription = "Lịch bảo trì, sửa chữa",
                tint = thumbFg,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = record.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = scheduleText,
                style = MaterialTheme.typography.bodySmall,
                color = dateColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(maintenanceStatusLabel(record.status), stBg, stFg)
                if (showOriginBadge) {
                    StatusPill("Bảo trì, sửa chữa", BrandSecondaryContainer, BrandSecondary)
                }
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                AppIcons.ChevronRight,
                contentDescription = null,
                tint = BrandMutedText,
                modifier = Modifier.padding(top = 12.dp).size(18.dp),
            )
        }
    }
}

fun inspectionResultLabel(result: String): String = when (result) {
    "passed" -> "Đạt"
    "failed" -> "Không đạt"
    "follow_up" -> "Theo dõi"
    else -> "N/A"
}

fun roleLabel(role: String): String = when (role) {
    "owner" -> "Trưởng ban"
    "admin" -> "Phó ban"
    "editor", "viewer" -> "Thành viên"
    else -> role.ifBlank { "Thành viên" }
}

fun boardRoleTitle(boardPosition: String, fallbackRole: String): String =
    boardPosition.ifBlank { roleLabel(fallbackRole) }

fun boardRoleSummary(boardPosition: String, isSystemAdmin: Boolean, fallbackRole: String): String {
    val base = boardRoleTitle(boardPosition, fallbackRole)
    return if (isSystemAdmin) "$base · Kiêm Admin" else base
}

fun decodeAvatarBitmap(avatarUrl: String): ImageBitmap? {
    val clean = avatarUrl.trim()
    if (!clean.startsWith("data:image")) return null
    val commaIdx = clean.indexOf(',')
    if (commaIdx <= 0 || commaIdx >= clean.lastIndex) return null
    return runCatching {
        val raw = Base64.decode(clean.substring(commaIdx + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(raw, 0, raw.size)?.asImageBitmap()
    }.getOrNull()
}

fun encodeResizedAvatarDataUrl(context: Context, uri: Uri): String? = runCatching {
    val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val maxDim = max(info.size.width, info.size.height)
            if (maxDim > 256) {
                val ratio = 256f / maxDim.toFloat()
                decoder.setTargetSize(
                    max(1, (info.size.width * ratio).roundToInt()),
                    max(1, (info.size.height * ratio).roundToInt()),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return@runCatching null
        val maxDim = max(decoded.width, decoded.height)
        if (maxDim > 256) {
            val ratio = 256f / maxDim.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                max(1, (decoded.width * ratio).roundToInt()),
                max(1, (decoded.height * ratio).roundToInt()),
                true,
            )
        } else {
            decoded
        }
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    "data:image/jpeg;base64,$b64"
}.getOrNull()

@Composable
fun MemberAvatar(
    avatarUrl: String,
    displayName: String,
    email: String,
    size: Dp,
    borderColor: Color = BrandPrimaryContainer,
    containerColor: Color = BrandPrimary,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(avatarUrl) { decodeAvatarBitmap(avatarUrl) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(2.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Ảnh đại diện",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Text(
                text = userInitials(displayName, email),
                color = Color.White,
                fontSize = if (size >= 58.dp) 20.sp else 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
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
fun AttachmentCtaButton(
    label: String,
    icon: ImageVector = AppIcons.Document,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = BrandPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = BrandPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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

object AppToastController {
    private var seq by mutableStateOf(0L)
    var currentMessage by mutableStateOf<String?>(null)
        private set
    var currentId by mutableStateOf(0L)
        private set

    fun show(message: String) {
        val clean = message.trim()
        if (clean.isBlank()) return
        seq += 1L
        currentId = seq
        currentMessage = clean
    }

    fun dismiss() {
        currentMessage = null
    }
}

@Composable
fun AppToastOverlay(modifier: Modifier = Modifier) {
    val msg = AppToastController.currentMessage
    val toastId = AppToastController.currentId

    LaunchedEffect(toastId) {
        if (AppToastController.currentMessage != null) {
            delay(3000L)
            if (AppToastController.currentId == toastId) {
                AppToastController.dismiss()
            }
        }
    }

    AnimatedVisibility(
        visible = !msg.isNullOrBlank(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            color = Color(0xFF1E2925),
            contentColor = Color.White,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = Color(0xFF6EE7B7),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = msg.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
fun InfoBanner(message: String?, onDismiss: (() -> Unit)? = null) {
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            AppToastController.show(message)
            onDismiss?.invoke()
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

@Composable
fun FilterIconButtonWithBadge(
    activeCount: Int,
    contentDescription: String = "Lọc",
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    BadgedBox(
        badge = {
            if (activeCount > 0) {
                Badge(containerColor = BrandPrimary, contentColor = Color.White) {
                    Text("$activeCount", fontSize = 10.sp)
                }
            }
        },
    ) {
        IconButton(onClick = onClick, modifier = modifier) {
            Icon(AppIcons.Filter, contentDescription = contentDescription, tint = BrandPrimary)
        }
    }
}

private const val MAX_SHARED_SEARCH_HISTORY = 10

fun readScopedSearchHistory(context: Context, prefsName: String, key: String): List<String> {
    if (key.isBlank()) return emptyList()
    val raw = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        .getString(key, null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) add(item)
            }
        }
    }.getOrDefault(emptyList())
}

private fun writeScopedSearchHistory(context: Context, prefsName: String, key: String, items: List<String>) {
    if (key.isBlank()) return
    val arr = JSONArray()
    items.take(MAX_SHARED_SEARCH_HISTORY).forEach { arr.put(it) }
    context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        .edit()
        .putString(key, arr.toString())
        .apply()
}

fun saveScopedSearchHistoryTerm(context: Context, prefsName: String, key: String, term: String): List<String> {
    val trimmed = term.trim()
    if (trimmed.isBlank()) return readScopedSearchHistory(context, prefsName, key)
    val updated = (listOf(trimmed) + readScopedSearchHistory(context, prefsName, key).filterNot { it.equals(trimmed, ignoreCase = true) })
        .take(MAX_SHARED_SEARCH_HISTORY)
    writeScopedSearchHistory(context, prefsName, key, updated)
    return updated
}

fun removeScopedSearchHistoryTerm(context: Context, prefsName: String, key: String, term: String): List<String> {
    val updated = readScopedSearchHistory(context, prefsName, key).filterNot { it == term }
    writeScopedSearchHistory(context, prefsName, key, updated)
    return updated
}

fun clearScopedSearchHistory(context: Context, prefsName: String, key: String): List<String> {
    writeScopedSearchHistory(context, prefsName, key, emptyList())
    return emptyList()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SearchableDropdownField(
    items: List<T>,
    selectedId: String,
    itemId: (T) -> String,
    itemTitle: (T) -> String,
    itemSubtitle: (T) -> String = { "" },
    label: String,
    placeholder: String,
    noneLabel: String,
    emptyResultLabel: String = "Không tìm thấy kết quả phù hợp",
    clearContentDescription: String = "Xóa lựa chọn",
    onSelectId: (String) -> Unit,
) {
    val selectedItem = remember(items, selectedId) {
        items.firstOrNull { itemId(it) == selectedId }
    }
    val selectedTitle = selectedItem?.let(itemTitle).orEmpty()
    var queryText by remember(selectedId, selectedTitle) {
        mutableStateOf(selectedTitle)
    }
    var isFiltering by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var fieldWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    val filteredItems = remember(items, queryText, isFiltering) {
        val needle = queryText.trim()
        if (!isFiltering || needle.isBlank()) {
            items
        } else {
            items.filter {
                itemTitle(it).contains(needle, ignoreCase = true) ||
                    itemSubtitle(it).contains(needle, ignoreCase = true)
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = queryText,
            onValueChange = { incoming ->
                queryText = incoming
                isFiltering = true
                expanded = true
                val exactMatch = items.firstOrNull { itemTitle(it).equals(incoming.trim(), ignoreCase = true) }
                onSelectId(exactMatch?.let(itemId).orEmpty())
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (queryText.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                queryText = ""
                                isFiltering = true
                                expanded = true
                                onSelectId("")
                            },
                        ) {
                            Icon(AppIcons.Close, contentDescription = clearContentDescription)
                        }
                    }
                    IconButton(onClick = {
                        isFiltering = false
                        expanded = !expanded
                    }) {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords -> fieldWidthPx = coords.size.width }
                .onFocusChanged { fs ->
                    if (fs.isFocused) {
                        expanded = true
                    }
                },
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                isFiltering = false
                queryText = items.firstOrNull { itemId(it) == selectedId }?.let(itemTitle).orEmpty()
            },
            properties = PopupProperties(focusable = false),
            shadowElevation = 6.dp,
            modifier = Modifier
                .then(
                    if (fieldWidthPx > 0) Modifier.width(with(density) { fieldWidthPx.toDp() }) else Modifier,
                )
                .heightIn(max = 260.dp),
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        noneLabel,
                        color = if (selectedId.isBlank()) BrandPrimary else BrandMutedText,
                        fontWeight = if (selectedId.isBlank()) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                onClick = {
                    onSelectId("")
                    queryText = ""
                    isFiltering = false
                    expanded = false
                },
            )
            if (filteredItems.isEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            emptyResultLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandMutedText,
                        )
                    },
                    enabled = false,
                    onClick = {},
                )
            } else {
                filteredItems.forEach { entry ->
                    val id = itemId(entry)
                    val title = itemTitle(entry)
                    val subtitle = itemSubtitle(entry)
                    val isSelected = id == selectedId
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = title,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) BrandPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrandMutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            onSelectId(id)
                            queryText = title
                            isFiltering = false
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutocompleteTextField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    label: String,
    placeholder: String,
    newItemPrefix: String = "Dùng mới",
    clearContentDescription: String = "Xóa nội dung",
) {
    var expanded by remember { mutableStateOf(false) }
    var isFiltering by remember { mutableStateOf(false) }
    var fieldWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    val cleanSuggestions = remember(suggestions) {
        suggestions.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    }
    val needle = value.trim()
    val filtered = remember(cleanSuggestions, needle, isFiltering) {
        if (!isFiltering || needle.isBlank()) {
            cleanSuggestions
        } else {
            cleanSuggestions.filter { it.contains(needle, ignoreCase = true) }
        }
    }
    val hasExactMatch = remember(cleanSuggestions, needle) {
        needle.isNotBlank() && cleanSuggestions.any { it.equals(needle, ignoreCase = true) }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { incoming ->
                onValueChange(incoming)
                isFiltering = true
                expanded = true
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (value.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onValueChange("")
                                isFiltering = true
                                expanded = true
                            },
                        ) {
                            Icon(AppIcons.Close, contentDescription = clearContentDescription)
                        }
                    }
                    IconButton(onClick = {
                        isFiltering = false
                        expanded = !expanded
                    }) {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords -> fieldWidthPx = coords.size.width }
                .onFocusChanged { fs ->
                    if (fs.isFocused) {
                        expanded = true
                    }
                },
        )

        val shouldShowMenu = expanded && (filtered.isNotEmpty() || (needle.isNotBlank() && !hasExactMatch))
        DropdownMenu(
            expanded = shouldShowMenu,
            onDismissRequest = {
                expanded = false
                isFiltering = false
            },
            properties = PopupProperties(focusable = false),
            shadowElevation = 6.dp,
            modifier = Modifier
                .then(
                    if (fieldWidthPx > 0) Modifier.width(with(density) { fieldWidthPx.toDp() }) else Modifier,
                )
                .heightIn(max = 260.dp),
        ) {
            filtered.forEach { option ->
                val isSelected = option.equals(needle, ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) BrandPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        onValueChange(option)
                        isFiltering = false
                        expanded = false
                    },
                )
            }
            if (needle.isNotBlank() && !hasExactMatch) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "$newItemPrefix: \"$needle\"",
                            color = BrandPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        onValueChange(needle)
                        isFiltering = false
                        expanded = false
                    },
                )
            }
        }
    }
}

fun formatDateTypingInput(raw: String, previous: String): String {
    val trimmedRaw = raw.trim()
    if (trimmedRaw.length - previous.length > 2) {
        val parsed = parseLocalDateFlexible(trimmedRaw)
        if (parsed != null) {
            return formatDate(parsed.toString())
        }
    }

    if (trimmedRaw.contains('-')) {
        return trimmedRaw.filter { it.isDigit() || it == '-' }.take(10)
    }

    val cleaned = raw.filter { it.isDigit() || it == '/' }
    if (cleaned.length < previous.length) return cleaned.take(10)

    if (!cleaned.contains('/')) {
        val digits = cleaned.take(8)
        return when {
            digits.length <= 2 -> digits
            digits.length <= 4 -> "${digits.take(2)}/${digits.drop(2)}"
            else -> "${digits.take(2)}/${digits.substring(2, 4)}/${digits.drop(4)}"
        }
    }

    val parts = cleaned.split('/')
    var day = parts.getOrNull(0).orEmpty().filter(Char::isDigit).take(2)
    if (parts.size >= 2 && day.length == 1 && day != "0") {
        day = "0$day"
    }
    if (parts.size == 1) return day

    val rawMonth = parts.getOrNull(1).orEmpty().filter(Char::isDigit)
    var spillYear = ""
    val month = when {
        parts.size >= 3 && rawMonth.length == 1 && rawMonth != "0" -> "0$rawMonth"
        rawMonth.length <= 2 -> rawMonth
        else -> {
            spillYear = rawMonth.drop(2)
            rawMonth.take(2)
        }
    }

    val explicitYear = parts.drop(2).joinToString("").filter(Char::isDigit)
    val year = (spillYear + explicitYear).take(4)

    return when {
        parts.size >= 3 || year.isNotEmpty() -> "$day/$month/$year"
        else -> "$day/$month"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = systemDateLabel(),
    sheetTitle: String = label.removeSuffix("*").trim(),
    enabled: Boolean = true,
    isError: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    var showCalendarSheet by remember { mutableStateOf(false) }
    var textFieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (textFieldValue.text != value) {
        textFieldValue = TextFieldValue(value, TextRange(value.length))
    }

    OutlinedTextField(
        value = textFieldValue,
        onValueChange = { incoming ->
            val prevText = textFieldValue.text
            val formatted = formatDateTypingInput(incoming.text, prevText)
            val newCursor = when {
                formatted.length == incoming.text.length -> incoming.selection.start.coerceIn(0, formatted.length)
                else -> formatted.length
            }
            textFieldValue = TextFieldValue(formatted, TextRange(newCursor))
            onValueChange(formatted)
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = {
            IconButton(
                enabled = enabled,
                onClick = {
                    focusManager.clearFocus()
                    showCalendarSheet = true
                },
            ) {
                Icon(
                    AppIcons.Calendar,
                    contentDescription = "Chọn ngày trên lịch",
                    tint = if (enabled) BrandPrimary else BrandMutedText,
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        enabled = enabled,
        isError = isError,
        modifier = modifier,
    )

    if (showCalendarSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val initialMillis = remember(value) {
            val iso = parseDateInputToIso(value)
            runCatching {
                val ld = if (!iso.isNullOrBlank()) LocalDate.parse(iso) else LocalDate.now()
                ld.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
            }.getOrNull()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        ModalBottomSheet(
            onDismissRequest = { showCalendarSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sheetTitle.ifBlank { "Chọn ngày" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(
                        onClick = {
                            val todayMillis = LocalDate.now()
                                .atStartOfDay(ZoneId.of("UTC"))
                                .toInstant()
                                .toEpochMilli()
                            datePickerState.selectedDateMillis = todayMillis
                            datePickerState.displayedMonthMillis = todayMillis
                        },
                    ) {
                        Text("Hôm nay")
                    }
                    IconButton(onClick = { showCalendarSheet = false }) {
                        Icon(AppIcons.Close, contentDescription = "Đóng lịch")
                    }
                }

                DatePicker(
                    state = datePickerState,
                    title = null,
                    showModeToggle = false,
                    colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showCalendarSheet = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Hủy")
                    }
                    Button(
                        onClick = {
                            val millis = datePickerState.selectedDateMillis
                            if (millis != null) {
                                val selectedDate = Instant.ofEpochMilli(millis)
                                    .atZone(ZoneId.of("UTC"))
                                    .toLocalDate()
                                val formatted = formatDate(selectedDate.toString())
                                onValueChange(formatted)
                            }
                            showCalendarSheet = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Chọn ngày")
                    }
                }
            }
        }
    }
}
