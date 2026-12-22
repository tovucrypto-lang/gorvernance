package com.buildinggovernance.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import com.buildinggovernance.app.ui.designsystem.components.NOVAT_X_LOGO_CANVAS_SIZE
import com.buildinggovernance.app.ui.designsystem.components.NOVAT_X_LOGO_OFFSET_X
import com.buildinggovernance.app.ui.designsystem.components.NOVAT_X_LOGO_OFFSET_Y
import com.buildinggovernance.app.ui.designsystem.components.NovatXLogoPaths
import com.buildinggovernance.app.ui.designsystem.components.rememberNovatXLogoPaths
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class HomeWallpaperPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val skyStops: List<Pair<Float, Color>>,
    val topGlowColor: Color,
    val sideGlowColor: Color,
    val waveColors: List<Color>,
    val accentArcColor: Color,
    val previewSwatchColor: Color,
    val headerAvatarContainer: Color,
    val headerPillBg: Color,
    val headerPillFg: Color,
    val litWindows: Boolean = false,
) {
    TRUST_BLUE(
        id = "trust_blue",
        title = "Xanh NOVAT-X",
        subtitle = "Mặc định · Logo 2.5D mờ trên #076AF5",
        skyStops = listOf(
            0.00f to Color(0xFF0442A6),
            0.30f to Color(0xFF076AF5),
            0.46f to Color(0xFF2882FE),
            0.60f to Color(0xFFD6E6FF),
            0.75f to Color(0xFFEBF2FF),
            1.00f to Color(0xFFF6F7F9),
        ),
        topGlowColor = Color(0xFF93C5FD),
        sideGlowColor = Color(0xFF60A5FA),
        waveColors = listOf(Color(0xFFFFFFFF).copy(alpha = 0.36f), Color(0xFFF6F7F9).copy(alpha = 0.82f)),
        accentArcColor = Color(0xFF076AF5),
        previewSwatchColor = Color(0xFF076AF5),
        headerAvatarContainer = Color(0xFF0556CE),
        headerPillBg = Color.White.copy(alpha = 0.22f),
        headerPillFg = Color(0xFFFFFFFF),
    ),
    DEFAULT_EMERALD(
        id = "default_emerald",
        title = "Ngọc lục bảo",
        subtitle = "Kiến trúc xanh ngọc cổ điển",
        skyStops = listOf(
            0.00f to Color(0xFF0E3932),
            0.30f to Color(0xFF174F44),
            0.44f to Color(0xFF2B6F60),
            0.58f to Color(0xFFCFE2DC),
            0.72f to Color(0xFFE9F2EE),
            1.00f to Color(0xFFF3F7F5),
        ),
        topGlowColor = Color(0xFFE7B36E),
        sideGlowColor = Color(0xFF6CD1B8),
        waveColors = listOf(Color(0xFFFFFFFF).copy(alpha = 0.36f), Color(0xFFF3F7F5).copy(alpha = 0.72f)),
        accentArcColor = Color(0xFF1B4D44),
        previewSwatchColor = Color(0xFF174F44),
        headerAvatarContainer = Color(0xFF236658),
        headerPillBg = Color.White.copy(alpha = 0.18f),
        headerPillFg = Color(0xFFE7F7F2),
    ),
    SUNSET_TERRACOTTA(
        id = "sunset_terracotta",
        title = "Hoàng hôn ấm",
        subtitle = "Gam nâu đồng & nắng chiều",
        skyStops = listOf(
            0.00f to Color(0xFF3E2219),
            0.30f to Color(0xFF7A4128),
            0.45f to Color(0xFFB36B1E),
            0.60f to Color(0xFFF2DFC7),
            0.75f to Color(0xFFF9F1E7),
            1.00f to Color(0xFFFAF7F2),
        ),
        topGlowColor = Color(0xFFFCD34D),
        sideGlowColor = Color(0xFFFB923C),
        waveColors = listOf(Color(0xFFFFFFFF).copy(alpha = 0.34f), Color(0xFFFAF7F2).copy(alpha = 0.78f)),
        accentArcColor = Color(0xFF8C4A1E),
        previewSwatchColor = Color(0xFFB36B1E),
        headerAvatarContainer = Color(0xFF8D4E26),
        headerPillBg = Color.White.copy(alpha = 0.20f),
        headerPillFg = Color(0xFFFFF4E5),
    ),
    MIDNIGHT_SLATE(
        id = "midnight_slate",
        title = "Đêm đô thị",
        subtitle = "Than chì trầm · Ánh đèn căn hộ",
        skyStops = listOf(
            0.00f to Color(0xFF0B1120),
            0.30f to Color(0xFF1E293B),
            0.46f to Color(0xFF334155),
            0.60f to Color(0xFFD5DCE6),
            0.76f to Color(0xFFECEFF4),
            1.00f to Color(0xFFF8FAFC),
        ),
        topGlowColor = Color(0xFFFBBF24),
        sideGlowColor = Color(0xFF38BDF8),
        waveColors = listOf(Color(0xFFFFFFFF).copy(alpha = 0.32f), Color(0xFFF8FAFC).copy(alpha = 0.80f)),
        accentArcColor = Color(0xFF1E293B),
        previewSwatchColor = Color(0xFF1E293B),
        headerAvatarContainer = Color(0xFF334155),
        headerPillBg = Color.White.copy(alpha = 0.18f),
        headerPillFg = Color(0xFFF1F5F9),
        litWindows = true,
    ),
    MORNING_MIST(
        id = "morning_mist",
        title = "Sương mai",
        subtitle = "Xanh rêu dịu · Tối giản thanh lịch",
        skyStops = listOf(
            0.00f to Color(0xFF1C3A42),
            0.30f to Color(0xFF2E5C61),
            0.45f to Color(0xFF5A8A83),
            0.60f to Color(0xFFDDEAE6),
            0.75f to Color(0xFFEEF5F3),
            1.00f to Color(0xFFF5F8F7),
        ),
        topGlowColor = Color(0xFFE0F2FE),
        sideGlowColor = Color(0xFFA7F3D0),
        waveColors = listOf(Color(0xFFFFFFFF).copy(alpha = 0.36f), Color(0xFFF5F8F7).copy(alpha = 0.78f)),
        accentArcColor = Color(0xFF2E5C61),
        previewSwatchColor = Color(0xFF2E5C61),
        headerAvatarContainer = Color(0xFF3A6F74),
        headerPillBg = Color.White.copy(alpha = 0.20f),
        headerPillFg = Color(0xFFECFDF5),
    ),
    ;

    companion object {
        fun fromId(id: String?): HomeWallpaperPreset =
            entries.firstOrNull { it.id == id } ?: TRUST_BLUE
    }
}

enum class WallpaperOverlayLevel(
    val id: String,
    val label: String,
    val topAlpha: Float,
    val midAlpha: Float,
) {
    LIGHT("light", "Phủ nhẹ", topAlpha = 0.30f, midAlpha = 0.12f),
    MEDIUM("medium", "Phủ vừa", topAlpha = 0.48f, midAlpha = 0.24f),
    STRONG("strong", "Phủ đậm", topAlpha = 0.68f, midAlpha = 0.40f),
    ;

    companion object {
        fun fromId(id: String?): WallpaperOverlayLevel =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

data class HomeWallpaperSettings(
    val mode: String = MODE_PRESET,
    val presetId: String = HomeWallpaperPreset.TRUST_BLUE.id,
    val customImagePath: String = "",
    val customOverlayLevel: WallpaperOverlayLevel = WallpaperOverlayLevel.MEDIUM,
) {
    val resolvedPreset: HomeWallpaperPreset
        get() = HomeWallpaperPreset.fromId(presetId)

    val isCustomPhoto: Boolean
        get() = mode == MODE_CUSTOM && customImagePath.isNotBlank() && File(customImagePath).exists()

    fun summaryLabel(): String =
        if (isCustomPhoto) {
            "Ảnh từ thư viện (${customOverlayLevel.label})"
        } else {
            val preset = resolvedPreset
            if (preset == HomeWallpaperPreset.TRUST_BLUE) {
                "Mặc định · ${preset.title}"
            } else {
                preset.title
            }
        }

    companion object {
        const val MODE_PRESET = "preset"
        const val MODE_CUSTOM = "custom"
    }
}

private const val WALLPAPER_DIR_NAME = "home_wallpapers"
private const val MAX_WALLPAPER_DIMENSION = 1440

fun decodeWallpaperImageBitmap(path: String): ImageBitmap? {
    val clean = path.trim()
    if (clean.isBlank()) return null
    val file = File(clean)
    if (!file.exists()) return null
    return runCatching {
        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
    }.getOrNull()
}

fun saveCustomWallpaperFile(context: Context, uri: Uri): String? = runCatching {
    val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val maxDim = max(info.size.width, info.size.height)
            if (maxDim > MAX_WALLPAPER_DIMENSION) {
                val ratio = MAX_WALLPAPER_DIMENSION.toFloat() / maxDim.toFloat()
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
        if (maxDim > MAX_WALLPAPER_DIMENSION) {
            val ratio = MAX_WALLPAPER_DIMENSION.toFloat() / maxDim.toFloat()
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

    val dir = File(context.filesDir, WALLPAPER_DIR_NAME).apply { mkdirs() }
    val outFile = File(dir, "wallpaper_${System.currentTimeMillis()}.jpg")
    FileOutputStream(outFile).use { stream ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)
    }
    outFile.absolutePath
}.getOrNull()

fun cleanupUnusedWallpaperFiles(context: Context, keepPaths: Set<String> = emptySet()) {
    val dir = File(context.filesDir, WALLPAPER_DIR_NAME)
    if (!dir.exists() || !dir.isDirectory) return
    dir.listFiles()?.forEach { file ->
        if (file.isFile && file.absolutePath !in keepPaths) {
            runCatching { file.delete() }
        }
    }
}

@Composable
fun HomeWallpaperCanvas(
    settings: HomeWallpaperSettings,
    modifier: Modifier = Modifier,
) {
    val customBitmap = remember(settings.mode, settings.customImagePath) {
        if (settings.mode == HomeWallpaperSettings.MODE_CUSTOM && settings.customImagePath.isNotBlank()) {
            decodeWallpaperImageBitmap(settings.customImagePath)
        } else {
            null
        }
    }

    if (customBitmap != null) {
        val overlay = settings.customOverlayLevel
        Box(modifier = modifier) {
            Image(
                bitmap = customBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Đảm bảo độ tương phản cao cho Header trắng phía trên và phần thẻ nội dung phía dưới
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color(0xFF09111E).copy(alpha = overlay.topAlpha),
                            0.36f to Color(0xFF09111E).copy(alpha = overlay.midAlpha),
                            0.68f to Color(0xFFF6F7F9).copy(alpha = 0.62f),
                            1.00f to Color(0xFFF6F7F9).copy(alpha = 0.94f),
                        ),
                    ),
            )
        }
    } else {
        PresetArchitecturalCanvas(
            preset = settings.resolvedPreset,
            modifier = modifier,
        )
    }
}

@Composable
fun PresetArchitecturalCanvas(
    preset: HomeWallpaperPreset,
    modifier: Modifier = Modifier,
) {
    val logoPaths = rememberNovatXLogoPaths()
    val blurPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            style = android.graphics.Paint.Style.FILL
            maskFilter = BlurMaskFilter(44f, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val softGlowPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            style = android.graphics.Paint.Style.FILL
            maskFilter = BlurMaskFilter(68f, BlurMaskFilter.Blur.NORMAL)
        }
    }

    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = preset.skyStops.toTypedArray(),
            ),
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(preset.topGlowColor.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(size.width * 0.90f, size.height * 0.08f),
                radius = size.width * 0.65f,
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * 0.90f, size.height * 0.08f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(preset.sideGlowColor.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.28f),
                radius = size.width * 0.55f,
            ),
            radius = size.width * 0.55f,
            center = Offset(size.width * 0.14f, size.height * 0.28f),
        )

        if (preset == HomeWallpaperPreset.TRUST_BLUE) {
            // Hero logo 2.5D làm mờ trên vùng bầu trời xanh #0442A6 -> #2882FE
            drawBlurredNovatXLogo25D(
                paths = logoPaths,
                blurPaint = blurPaint,
                ambientPaint = softGlowPaint,
                center = Offset(size.width * 0.77f, size.height * 0.21f),
                emblemSize = size.minDimension * 0.68f,
                rotationDeg = -10f,
                extrusionColor = Color(0xFF022359).copy(alpha = 0.28f),
                leftFaceColor = preset.topGlowColor.copy(alpha = 0.22f),
                centerFaceColor = Color.White.copy(alpha = 0.26f),
                rightFaceColor = Color(0xFFDBEAFE).copy(alpha = 0.26f),
                ambientColor = Color.White.copy(alpha = 0.10f),
            )
        } else {
            val skyBaseY = size.height * 0.43f
            val tower1Left = size.width * 0.64f
            val tower1W = size.width * 0.14f
            val tower1Top = size.height * 0.09f
            val tower2Left = size.width * 0.81f
            val tower2W = size.width * 0.14f
            val tower2Top = size.height * 0.13f
            val silhouetteColor = Color.White.copy(alpha = 0.10f)

            drawRoundRect(
                color = silhouetteColor,
                topLeft = Offset(tower1Left, tower1Top),
                size = Size(tower1W, (skyBaseY - tower1Top).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(12f, 12f),
            )
            drawRoundRect(
                color = silhouetteColor,
                topLeft = Offset(tower2Left, tower2Top),
                size = Size(tower2W, (skyBaseY - tower2Top).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(12f, 12f),
            )

            val windowColor = if (preset.litWindows) {
                Color(0xFFFDE68A).copy(alpha = 0.24f)
            } else {
                Color.White.copy(alpha = 0.12f)
            }
            val windowStep = (size.height * 0.03f).coerceAtLeast(8f)
            val strokeWidth = (size.height * 0.004f).coerceAtLeast(1.5f)
            val insetX = (size.width * 0.02f).coerceAtLeast(4f)
            for (row in 0..11) {
                val wy = tower1Top + windowStep + row * windowStep
                if (wy < skyBaseY - windowStep * 0.5f) {
                    drawLine(
                        color = windowColor,
                        start = Offset(tower1Left + insetX, wy),
                        end = Offset(tower1Left + tower1W - insetX, wy),
                        strokeWidth = strokeWidth,
                    )
                }
                val wy2 = tower2Top + windowStep + row * windowStep
                if (wy2 < skyBaseY - windowStep * 0.5f) {
                    drawLine(
                        color = windowColor,
                        start = Offset(tower2Left + insetX, wy2),
                        end = Offset(tower2Left + tower2W - insetX, wy2),
                        strokeWidth = strokeWidth,
                    )
                }
            }
        }

        val wavePath = Path().apply {
            moveTo(0f, size.height * 0.50f)
            cubicTo(
                size.width * 0.32f, size.height * 0.45f,
                size.width * 0.68f, size.height * 0.56f,
                size.width, size.height * 0.49f,
            )
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(
            path = wavePath,
            brush = Brush.verticalGradient(
                colors = preset.waveColors,
                startY = size.height * 0.46f,
                endY = size.height,
            ),
        )

        if (preset == HomeWallpaperPreset.TRUST_BLUE) {
            // Watermark logo 2.5D làm mờ nhẹ trên nền sáng #D6E6FF -> #F6F7F9 phía dưới
            drawBlurredNovatXLogo25D(
                paths = logoPaths,
                blurPaint = blurPaint,
                ambientPaint = softGlowPaint,
                center = Offset(size.width * 0.22f, size.height * 0.77f),
                emblemSize = size.minDimension * 0.60f,
                rotationDeg = 12f,
                extrusionColor = Color(0xFF0442A6).copy(alpha = 0.08f),
                leftFaceColor = preset.accentArcColor.copy(alpha = 0.08f),
                centerFaceColor = Color(0xFF2882FE).copy(alpha = 0.09f),
                rightFaceColor = Color(0xFF60A5FA).copy(alpha = 0.10f),
                ambientColor = preset.accentArcColor.copy(alpha = 0.04f),
            )
        } else {
            drawArc(
                color = preset.accentArcColor.copy(alpha = 0.06f),
                startAngle = 190f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(-size.width * 0.35f, size.height * 0.62f),
                size = Size(size.width * 1.15f, size.height * 0.48f),
                style = Stroke(width = (size.width * 0.06f).coerceAtLeast(8f)),
            )
        }
    }
}

private fun DrawScope.drawBlurredNovatXLogo25D(
    paths: NovatXLogoPaths,
    blurPaint: android.graphics.Paint,
    ambientPaint: android.graphics.Paint,
    center: Offset,
    emblemSize: Float,
    rotationDeg: Float,
    extrusionColor: Color,
    leftFaceColor: Color,
    centerFaceColor: Color,
    rightFaceColor: Color,
    ambientColor: Color,
) {
    val s = emblemSize / NOVAT_X_LOGO_CANVAS_SIZE
    val originX = center.x - emblemSize / 2f
    val originY = center.y - emblemSize / 2f

    withTransform({
        rotate(degrees = rotationDeg, pivot = center)
        translate(left = originX, top = originY)
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
        translate(left = NOVAT_X_LOGO_OFFSET_X, top = NOVAT_X_LOGO_OFFSET_Y)
    }) {
        // Lớp quầng sáng mềm tạo chiều sâu hậu cảnh
        drawIntoCanvas { canvas ->
            ambientPaint.color = ambientColor.toArgb()
            canvas.nativeCanvas.drawPath(paths.leftShield.asAndroidPath(), ambientPaint)
            canvas.nativeCanvas.drawPath(paths.rightWing.asAndroidPath(), ambientPaint)
        }

        val pieces = listOf(
            Triple(paths.leftShield, leftFaceColor, Offset(-12f, 20f)),
            Triple(paths.centerTower, centerFaceColor, Offset(-9f, 16f)),
            Triple(paths.rightWing, rightFaceColor, Offset(-10f, 18f)),
        )
        pieces.forEach { (piecePath, faceColor, extrudeOffset) ->
            val nativePath = piecePath.asAndroidPath()
            withTransform({
                translate(left = extrudeOffset.x, top = extrudeOffset.y)
            }) {
                drawIntoCanvas { canvas ->
                    blurPaint.color = extrusionColor.toArgb()
                    canvas.nativeCanvas.drawPath(nativePath, blurPaint)
                }
            }
            drawIntoCanvas { canvas ->
                blurPaint.color = faceColor.toArgb()
                canvas.nativeCanvas.drawPath(nativePath, blurPaint)
            }
        }
    }
}
