package com.buildinggovernance.app.ui.designsystem.illustrations

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Empty state semantic variants mapped to dedicated BQT Architectural Soft 3D-Lite illustrations
 * and standardized copy (`BqtTheme.typography.bodyMd` / `BqtTheme.colors.text.secondary`).
 */
enum class BqtEmptyStateVariant(val defaultMessage: String) {
    Default("Chưa có nội dung. Hãy bổ sung nội dung hoặc thay đổi bộ lọc."),
    Search("Không có kết quả tìm kiếm phù hợp"),
    Expense("Quỹ chưa có khoản chi nào"),
    Transactions("Chưa có giao dịch thu chi"),
    BuildingSystems("Chưa có hệ thống phù hợp"),
}

/**
 * Registry of NOVAT-X Design System illustrations (Architectural Soft 3D-Lite & Layered Paper).
 */
object BqtIllustrations {
    @Composable
    fun UploadZone(modifier: Modifier = Modifier, size: Dp = 88.dp) {
        BqtUploadZoneIllustration(modifier = modifier, size = size)
    }

    @Composable
    fun EmptyBox(modifier: Modifier = Modifier, size: Dp = 128.dp) {
        BqtEmptyBoxIllustration(modifier = modifier, size = size)
    }

    @Composable
    fun EmptySearch(modifier: Modifier = Modifier, size: Dp = 128.dp) {
        BqtEmptySearchIllustration(modifier = modifier, size = size)
    }

    @Composable
    fun EmptyExpense(modifier: Modifier = Modifier, size: Dp = 128.dp) {
        BqtEmptyExpenseIllustration(modifier = modifier, size = size)
    }

    @Composable
    fun EmptySystems(modifier: Modifier = Modifier, size: Dp = 128.dp) {
        BqtEmptySystemsIllustration(modifier = modifier, size = size)
    }
}

private fun DrawScope.drawStudioGroundShadow(
    u: Float,
    centerX: Float = 51f,
    centerY: Float = 80.5f,
    radiusX: Float = 27f,
    radiusY: Float = 5.4f,
) {
    withTransform({
        translate(left = centerX * u, top = centerY * u)
        scale(scaleX = 1f, scaleY = radiusY / radiusX, pivot = Offset.Zero)
    }) {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF0F4C81).copy(alpha = 0.13f),
                    0.6f to Color(0xFF0F4C81).copy(alpha = 0.05f),
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = radiusX * u,
            ),
            radius = radiusX * u,
            center = Offset.Zero,
        )
    }
}

/**
 * Architectural Soft 3D-Lite & Layered Paper illustration (`88dp`, `>= 15%` safe area,
 * top-left studio lighting, 70% light neutrals / 20% `#076AF5` upload anchor / 10% `#15803D` seal).
 */
@Composable
fun BqtUploadZoneIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f

        drawStudioGroundShadow(u = u, centerX = 51f, centerY = 78.5f, radiusX = 27f, radiusY = 5.5f)

        // 1. Matte Clay architectural folder tray (back wall + integrated top-left tab)
        val folderBackPath = Path().apply {
            moveTo(24.5f * u, 21.5f * u)
            lineTo(33.5f * u, 21.5f * u)
            quadraticTo(37.2f * u, 21.5f * u, 39.2f * u, 24.4f * u)
            lineTo(40.8f * u, 26.8f * u)
            lineTo(61.5f * u, 26.8f * u)
            quadraticTo(68f * u, 26.8f * u, 68f * u, 33.3f * u)
            lineTo(68f * u, 68.5f * u)
            quadraticTo(68f * u, 75f * u, 61.5f * u, 75f * u)
            lineTo(24.5f * u, 75f * u)
            quadraticTo(18f * u, 75f * u, 18f * u, 68.5f * u)
            lineTo(18f * u, 28f * u)
            quadraticTo(18f * u, 21.5f * u, 24.5f * u, 21.5f * u)
            close()
        }
        drawPath(
            path = folderBackPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFEBF3FA), Color(0xFFCBD5E1)),
                start = Offset(18f * u, 21.5f * u),
                end = Offset(68f * u, 75f * u),
            ),
        )
        drawPath(
            path = folderBackPath,
            color = Color.White.copy(alpha = 0.85f),
            style = Stroke(width = 0.9f * u),
        )

        // 2a. Secondary Crisp Paper sheet behind (-5 deg tilt)
        withTransform({
            translate(left = 43f * u, top = 44f * u)
            rotate(degrees = -5f, pivot = Offset.Zero)
        }) {
            val backRadius = CornerRadius(4.5f * u, 4.5f * u)
            drawRoundRect(
                color = Color(0xFFF6F7F9),
                topLeft = Offset(-15f * u, -20f * u),
                size = Size(30f * u, 40f * u),
                cornerRadius = backRadius,
            )
            drawRoundRect(
                color = Color(0xFFCBD5E1).copy(alpha = 0.85f),
                topLeft = Offset(-15f * u, -20f * u),
                size = Size(30f * u, 40f * u),
                cornerRadius = backRadius,
                style = Stroke(width = 0.75f * u),
            )
        }

        // 2b. Soft Top-Left cast shadow underneath primary Crisp Paper sheet
        withTransform({
            translate(left = 50.2f * u, top = 47.3f * u)
            rotate(degrees = 12f, pivot = Offset.Zero)
        }) {
            drawRoundRect(
                color = Color(0xFF0F4C81).copy(alpha = 0.09f),
                topLeft = Offset(-16.5f * u, -21.5f * u),
                size = Size(33f * u, 43f * u),
                cornerRadius = CornerRadius(5f * u, 5f * u),
            )
        }

        // 2c. Primary Foreground Crisp Paper sheet (+12 deg tilt)
        withTransform({
            translate(left = 48f * u, top = 44.5f * u)
            rotate(degrees = 12f, pivot = Offset.Zero)
        }) {
            val sheetW = 33f * u
            val sheetH = 43f * u
            val sheetLeft = -16.5f * u
            val sheetTop = -21.5f * u
            val sheetRadius = CornerRadius(5f * u, 5f * u)

            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F7F9)),
                    start = Offset(sheetLeft, sheetTop),
                    end = Offset(sheetLeft + sheetW, sheetTop + sheetH),
                ),
                topLeft = Offset(sheetLeft, sheetTop),
                size = Size(sheetW, sheetH),
                cornerRadius = sheetRadius,
            )
            drawRoundRect(
                color = Color(0xFFDCE6F2),
                topLeft = Offset(sheetLeft, sheetTop),
                size = Size(sheetW, sheetH),
                cornerRadius = sheetRadius,
                style = Stroke(width = 0.85f * u),
            )

            drawRoundRect(
                color = Color(0xFF076AF5).copy(alpha = 0.88f),
                topLeft = Offset(-11.5f * u, -15.5f * u),
                size = Size(12f * u, 2.8f * u),
                cornerRadius = CornerRadius(1.4f * u, 1.4f * u),
            )

            drawCircle(
                color = Color(0xFFDCFCE7),
                radius = 3.6f * u,
                center = Offset(9.5f * u, -14.1f * u),
            )
            val tickPath = Path().apply {
                moveTo(7.8f * u, -14.1f * u)
                lineTo(9.0f * u, -12.9f * u)
                lineTo(11.4f * u, -15.3f * u)
            }
            drawPath(
                path = tickPath,
                color = Color(0xFF15803D),
                style = Stroke(
                    width = 1.35f * u,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            drawRoundRect(
                color = Color(0xFFEBF3FA),
                topLeft = Offset(-11.5f * u, -9.2f * u),
                size = Size(23f * u, 2.4f * u),
                cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
            )
            drawRoundRect(
                color = Color(0xFFDCE8F6),
                topLeft = Offset(-11.5f * u, -3.8f * u),
                size = Size(18f * u, 2.4f * u),
                cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
            )
            drawRoundRect(
                color = Color(0xFFEBF3FA),
                topLeft = Offset(-11.5f * u, 1.6f * u),
                size = Size(14f * u, 2.4f * u),
                cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
            )
        }

        // 2d. Front Matte Clay folder pocket lip
        val folderLipPath = Path().apply {
            moveTo(18f * u, 54f * u)
            quadraticTo(18f * u, 49.5f * u, 22.5f * u, 49.5f * u)
            lineTo(33.5f * u, 49.5f * u)
            cubicTo(36.5f * u, 49.5f * u, 37.5f * u, 53.5f * u, 43f * u, 53.5f * u)
            cubicTo(48.5f * u, 53.5f * u, 49.5f * u, 49.5f * u, 52.5f * u, 49.5f * u)
            lineTo(63.5f * u, 49.5f * u)
            quadraticTo(68f * u, 49.5f * u, 68f * u, 54f * u)
            lineTo(68f * u, 68.5f * u)
            quadraticTo(68f * u, 75f * u, 61.5f * u, 75f * u)
            lineTo(24.5f * u, 75f * u)
            quadraticTo(18f * u, 75f * u, 18f * u, 68.5f * u)
            close()
        }
        drawPath(
            path = folderLipPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF6F7F9), Color(0xFFEBF3FA), Color(0xFFCBD5E1)),
                start = Offset(18f * u, 49.5f * u),
                end = Offset(68f * u, 75f * u),
            ),
        )
        val folderLipRimPath = Path().apply {
            moveTo(18.7f * u, 54f * u)
            quadraticTo(18.7f * u, 50.2f * u, 22.5f * u, 50.2f * u)
            lineTo(33.5f * u, 50.2f * u)
            cubicTo(36.5f * u, 50.2f * u, 37.5f * u, 54.2f * u, 43f * u, 54.2f * u)
            cubicTo(48.5f * u, 54.2f * u, 49.5f * u, 50.2f * u, 52.5f * u, 50.2f * u)
            lineTo(63.5f * u, 50.2f * u)
            quadraticTo(67.3f * u, 50.2f * u, 67.3f * u, 54f * u)
        }
        drawPath(
            path = folderLipRimPath,
            color = Color.White.copy(alpha = 0.92f),
            style = Stroke(width = 1.0f * u, cap = StrokeCap.Round),
        )

        // 3. Frosted Glass Upload Action Badge
        val badgeRadius = CornerRadius(9f * u, 9f * u)
        drawRoundRect(
            color = Color(0xFF0F4C81).copy(alpha = 0.14f),
            topLeft = Offset(57f * u, 50.5f * u),
            size = Size(28f * u, 28f * u),
            cornerRadius = badgeRadius,
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.88f),
                    Color(0xFFEBF3FA).copy(alpha = 0.76f),
                ),
                start = Offset(55f * u, 48f * u),
                end = Offset(83f * u, 76f * u),
            ),
            topLeft = Offset(55f * u, 48f * u),
            size = Size(28f * u, 28f * u),
            cornerRadius = badgeRadius,
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.98f),
                    Color(0xFFCBD5E1).copy(alpha = 0.72f),
                ),
                start = Offset(55f * u, 48f * u),
                end = Offset(83f * u, 76f * u),
            ),
            topLeft = Offset(55f * u, 48f * u),
            size = Size(28f * u, 28f * u),
            cornerRadius = badgeRadius,
            style = Stroke(width = 1.15f * u),
        )

        val actionBlue = Color(0xFF076AF5)
        val uploadArrowPath = Path().apply {
            moveTo(69f * u, 64.2f * u)
            lineTo(69f * u, 56.2f * u)
            moveTo(65.2f * u, 59.8f * u)
            lineTo(69f * u, 56.0f * u)
            lineTo(72.8f * u, 59.8f * u)
        }
        drawPath(
            path = uploadArrowPath,
            color = actionBlue,
            style = Stroke(
                width = 2.4f * u,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        val uploadTrayPath = Path().apply {
            moveTo(63f * u, 64.5f * u)
            lineTo(63f * u, 66.2f * u)
            quadraticTo(63f * u, 67.8f * u, 64.6f * u, 67.8f * u)
            lineTo(73.4f * u, 67.8f * u)
            quadraticTo(75f * u, 67.8f * u, 75f * u, 66.2f * u)
            lineTo(75f * u, 64.5f * u)
        }
        drawPath(
            path = uploadTrayPath,
            color = actionBlue,
            style = Stroke(
                width = 2.3f * u,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

/**
 * Architectural Soft 3D-Lite & Layered Paper illustration of an open, empty box
 * (`128dp`, primary `#F2C354` matte clay, `>= 15%` safe area, top-left studio lighting).
 */
@Composable
fun BqtEmptyBoxIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f

        drawStudioGroundShadow(u = u, centerX = 51f, centerY = 80.5f, radiusX = 28f, radiusY = 5.5f)

        // 1. Hollow Box Interior (walls + empty bottom floor)
        val innerLeftWall = Path().apply {
            moveTo(52f * u, 27f * u)
            lineTo(24f * u, 40f * u)
            lineTo(24f * u, 57f * u)
            lineTo(52f * u, 50f * u)
            close()
        }
        drawPath(
            path = innerLeftWall,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFC9901A), Color(0xFFAD760E)),
                start = Offset(24f * u, 32f * u),
                end = Offset(52f * u, 50f * u),
            ),
        )

        val innerRightWall = Path().apply {
            moveTo(52f * u, 27f * u)
            lineTo(76f * u, 38f * u)
            lineTo(76f * u, 55f * u)
            lineTo(52f * u, 50f * u)
            close()
        }
        drawPath(
            path = innerRightWall,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFA8710B), Color(0xFF875605)),
                start = Offset(52f * u, 27f * u),
                end = Offset(76f * u, 52f * u),
            ),
        )

        val innerFloor = Path().apply {
            moveTo(26f * u, 50f * u)
            lineTo(52f * u, 46.5f * u)
            lineTo(74f * u, 49f * u)
            lineTo(48f * u, 58f * u)
            close()
        }
        drawPath(
            path = innerFloor,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF966207), Color(0xFFBD8718)),
                start = Offset(48f * u, 46f * u),
                end = Offset(48f * u, 58f * u),
            ),
        )

        drawLine(
            color = Color(0xFF6B4402).copy(alpha = 0.34f),
            start = Offset(52f * u, 27.5f * u),
            end = Offset(52f * u, 46.5f * u),
            strokeWidth = 0.9f * u,
            cap = StrokeCap.Round,
        )

        // 2. Back Open Flaps
        val backLeftFlap = Path().apply {
            moveTo(24f * u, 40f * u)
            lineTo(18.8f * u, 29.8f * u)
            quadraticTo(17.7f * u, 27.5f * u, 20.0f * u, 26.5f * u)
            lineTo(43.5f * u, 16.0f * u)
            quadraticTo(45.8f * u, 15.0f * u, 47.0f * u, 17.2f * u)
            lineTo(52f * u, 27f * u)
            close()
        }
        drawPath(
            path = backLeftFlap,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFCE6A6), Color(0xFFF2C354)),
                start = Offset(18f * u, 20f * u),
                end = Offset(52f * u, 36f * u),
            ),
        )
        drawPath(
            path = backLeftFlap,
            color = Color(0xFFFFFBEB).copy(alpha = 0.85f),
            style = Stroke(width = 0.85f * u, join = StrokeJoin.Round),
        )

        val backRightFlap = Path().apply {
            moveTo(52f * u, 27f * u)
            lineTo(57.2f * u, 17.4f * u)
            quadraticTo(58.4f * u, 15.2f * u, 60.7f * u, 16.2f * u)
            lineTo(80.8f * u, 25.4f * u)
            quadraticTo(83.0f * u, 26.4f * u, 81.9f * u, 28.6f * u)
            lineTo(76f * u, 38f * u)
            close()
        }
        drawPath(
            path = backRightFlap,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF7D16A), Color(0xFFE3AF36)),
                start = Offset(52f * u, 16f * u),
                end = Offset(82f * u, 38f * u),
            ),
        )
        drawPath(
            path = backRightFlap,
            color = Color(0xFFFFFBEB).copy(alpha = 0.65f),
            style = Stroke(width = 0.8f * u, join = StrokeJoin.Round),
        )

        // 3. Exterior Box Body
        val frontLeftFace = Path().apply {
            moveTo(24f * u, 40f * u)
            lineTo(48f * u, 54f * u)
            lineTo(48f * u, 74.2f * u)
            quadraticTo(48f * u, 76.2f * u, 46.2f * u, 75.1f * u)
            lineTo(26.5f * u, 63.7f * u)
            quadraticTo(24.5f * u, 62.5f * u, 24.5f * u, 60.2f * u)
            close()
        }
        drawPath(
            path = frontLeftFace,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF8D470), Color(0xFFF2C354)),
                start = Offset(24f * u, 42f * u),
                end = Offset(48f * u, 75f * u),
            ),
        )

        val frontRightFace = Path().apply {
            moveTo(48f * u, 54f * u)
            lineTo(76f * u, 38f * u)
            lineTo(75.5f * u, 58.2f * u)
            quadraticTo(75.5f * u, 60.5f * u, 73.5f * u, 61.6f * u)
            lineTo(49.8f * u, 75.2f * u)
            quadraticTo(48f * u, 76.2f * u, 48f * u, 74.2f * u)
            close()
        }
        drawPath(
            path = frontRightFace,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFE6B33B), Color(0xFFD29B1E)),
                start = Offset(48f * u, 54f * u),
                end = Offset(76f * u, 75f * u),
            ),
        )

        val labelTag = Path().apply {
            moveTo(28.5f * u, 56.2f * u)
            lineTo(40.5f * u, 63.1f * u)
            lineTo(40.5f * u, 68.3f * u)
            lineTo(28.5f * u, 61.4f * u)
            close()
        }
        drawPath(path = labelTag, color = Color.White.copy(alpha = 0.94f))
        drawPath(
            path = labelTag,
            color = Color(0xFFEBF3FA),
            style = Stroke(width = 0.65f * u, join = StrokeJoin.Round),
        )
        drawLine(
            color = Color(0xFFD5E3F3),
            start = Offset(30.6f * u, 59.5f * u),
            end = Offset(37.6f * u, 63.6f * u),
            strokeWidth = 1.1f * u,
            cap = StrokeCap.Round,
        )

        val leftUnderShadow = Path().apply {
            moveTo(24f * u, 40f * u)
            lineTo(48f * u, 54f * u)
            lineTo(44f * u, 61f * u)
            lineTo(24.3f * u, 49.5f * u)
            close()
        }
        drawPath(path = leftUnderShadow, color = Color(0xFF8C5B05).copy(alpha = 0.14f))

        val rightUnderShadow = Path().apply {
            moveTo(48f * u, 54f * u)
            lineTo(76f * u, 38f * u)
            lineTo(75.7f * u, 47.5f * u)
            lineTo(52f * u, 61f * u)
            close()
        }
        drawPath(path = rightUnderShadow, color = Color(0xFF704602).copy(alpha = 0.16f))

        drawLine(
            color = Color(0xFFFFF7DC).copy(alpha = 0.55f),
            start = Offset(48f * u, 54f * u),
            end = Offset(48f * u, 74.8f * u),
            strokeWidth = 0.9f * u,
            cap = StrokeCap.Round,
        )

        // 4. Front Open Flaps
        val frontLeftFlap = Path().apply {
            moveTo(24f * u, 40f * u)
            lineTo(48f * u, 54f * u)
            lineTo(40.8f * u, 61.5f * u)
            quadraticTo(39.1f * u, 63.2f * u, 37.0f * u, 62.0f * u)
            lineTo(16.2f * u, 49.8f * u)
            quadraticTo(14.3f * u, 48.7f * u, 15.8f * u, 47.2f * u)
            close()
        }
        drawPath(
            path = frontLeftFlap,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFDE49B), Color(0xFFF2C354)),
                start = Offset(16f * u, 45f * u),
                end = Offset(44f * u, 62f * u),
            ),
        )
        drawPath(
            path = frontLeftFlap,
            color = Color(0xFFFFFBEB).copy(alpha = 0.90f),
            style = Stroke(width = 0.85f * u, join = StrokeJoin.Round),
        )

        val frontRightFlap = Path().apply {
            moveTo(48f * u, 54f * u)
            lineTo(76f * u, 38f * u)
            lineTo(83.8f * u, 44.8f * u)
            quadraticTo(85.4f * u, 46.2f * u, 83.5f * u, 47.3f * u)
            lineTo(59.2f * u, 61.6f * u)
            quadraticTo(57.2f * u, 62.8f * u, 55.4f * u, 61.1f * u)
            close()
        }
        drawPath(
            path = frontRightFlap,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF6CC60), Color(0xFFE4AF38)),
                start = Offset(48f * u, 44f * u),
                end = Offset(82f * u, 58f * u),
            ),
        )
        drawPath(
            path = frontRightFlap,
            color = Color(0xFFFFFBEB).copy(alpha = 0.72f),
            style = Stroke(width = 0.85f * u, join = StrokeJoin.Round),
        )

        // 5. Light-neutral floating empty-space accents cleanly above the open box
        drawCircle(
            color = Color(0xFFEBF3FA),
            radius = 2.4f * u,
            center = Offset(54.5f * u, 11.8f * u),
        )
        drawCircle(
            color = Color(0xFFCBD5E1),
            radius = 2.4f * u,
            center = Offset(54.5f * u, 11.8f * u),
            style = Stroke(width = 0.8f * u),
        )
        drawCircle(
            color = Color(0xFFF2C354).copy(alpha = 0.65f),
            radius = 1.6f * u,
            center = Offset(40.5f * u, 13.2f * u),
        )
    }
}

/**
 * Architectural Soft 3D-Lite & Layered Paper illustration for empty search results:
 * Matte Clay magnifying glass (`#E5E7EB`) over a blank Crisp Paper sheet.
 */
@Composable
fun BqtEmptySearchIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f

        drawStudioGroundShadow(u = u, centerX = 50f, centerY = 80.5f, radiusX = 26f, radiusY = 5.2f)

        // 1. Crisp Paper backdrop card (-10 deg tilt) representing un-matched record list
        withTransform({
            translate(left = 41f * u, top = 46f * u)
            rotate(degrees = -10f, pivot = Offset.Zero)
        }) {
            val r = CornerRadius(5f * u, 5f * u)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F7F9)),
                    start = Offset(-18f * u, -23f * u),
                    end = Offset(18f * u, 23f * u),
                ),
                topLeft = Offset(-18f * u, -23f * u),
                size = Size(36f * u, 46f * u),
                cornerRadius = r,
            )
            drawRoundRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(-18f * u, -23f * u),
                size = Size(36f * u, 46f * u),
                cornerRadius = r,
                style = Stroke(width = 1.0f * u),
            )
            // Muted #E5E7EB blank record lines
            drawRoundRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(-12f * u, -15f * u),
                size = Size(16f * u, 2.8f * u),
                cornerRadius = CornerRadius(1.4f * u, 1.4f * u),
            )
            drawRoundRect(
                color = Color(0xFFF1F3F5),
                topLeft = Offset(-12f * u, -8.5f * u),
                size = Size(24f * u, 2.5f * u),
                cornerRadius = CornerRadius(1.25f * u, 1.25f * u),
            )
            drawRoundRect(
                color = Color(0xFFF1F3F5),
                topLeft = Offset(-12f * u, -2.5f * u),
                size = Size(20f * u, 2.5f * u),
                cornerRadius = CornerRadius(1.25f * u, 1.25f * u),
            )
        }

        // 2. Soft Top-Left cast shadow from magnifying glass onto card
        drawCircle(
            color = Color(0xFF0F4C81).copy(alpha = 0.09f),
            radius = 20.5f * u,
            center = Offset(48.5f * u, 46f * u),
        )

        // 3. Matte Clay Handle (#E5E7EB) rotated 45 deg down-right
        withTransform({
            translate(left = 59.5f * u, top = 56.5f * u)
            rotate(degrees = 45f, pivot = Offset.Zero)
        }) {
            // Handle shadow
            drawRoundRect(
                color = Color(0xFF0F4C81).copy(alpha = 0.11f),
                topLeft = Offset(1.5f * u, -2.5f * u),
                size = Size(24f * u, 8.2f * u),
                cornerRadius = CornerRadius(4.1f * u, 4.1f * u),
            )
            // Collar connector
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF3F4F6), Color(0xFFD1D5DB)),
                    startY = -3.4f * u,
                    endY = 3.4f * u,
                ),
                topLeft = Offset(-1.5f * u, -3.4f * u),
                size = Size(6.5f * u, 6.8f * u),
                cornerRadius = CornerRadius(2f * u, 2f * u),
            )
            // Main Matte Clay Handle
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFF9FAFB), Color(0xFFE5E7EB), Color(0xFFD1D5DB)),
                    startY = -4.2f * u,
                    endY = 4.2f * u,
                ),
                topLeft = Offset(3.5f * u, -4.2f * u),
                size = Size(22.5f * u, 8.4f * u),
                cornerRadius = CornerRadius(4.2f * u, 4.2f * u),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(3.5f * u, -4.2f * u),
                size = Size(22.5f * u, 8.4f * u),
                cornerRadius = CornerRadius(4.2f * u, 4.2f * u),
                style = Stroke(width = 0.8f * u),
            )
        }

        // 4. Frosted Glass empty lens interior
        val lensCenter = Offset(46f * u, 43.5f * u)
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.80f),
                    Color(0xFFEBF3FA).copy(alpha = 0.62f),
                ),
                start = Offset(31f * u, 28f * u),
                end = Offset(61f * u, 59f * u),
            ),
            radius = 15.2f * u,
            center = lensCenter,
        )

        // Subtle empty horizontal indicator inside frosted glass lens
        drawLine(
            color = Color(0xFF9CA3AF).copy(alpha = 0.45f),
            start = Offset(41f * u, 43.5f * u),
            end = Offset(51f * u, 43.5f * u),
            strokeWidth = 2.0f * u,
            cap = StrokeCap.Round,
        )

        // Studio glass reflection arc (Top-Left)
        drawArc(
            color = Color.White.copy(alpha = 0.90f),
            startAngle = 200f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(34.5f * u, 32f * u),
            size = Size(23f * u, 23f * u),
            style = Stroke(width = 2.1f * u, cap = StrokeCap.Round),
        )

        // 5. Matte Clay #E5E7EB Bezel Ring
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF9FAFB), Color(0xFFE5E7EB), Color(0xFFD1D5DB)),
                start = Offset(26f * u, 24f * u),
                end = Offset(66f * u, 64f * u),
            ),
            radius = 18.0f * u,
            center = lensCenter,
            style = Stroke(width = 6.2f * u),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = 20.8f * u,
            center = lensCenter,
            style = Stroke(width = 0.85f * u),
        )
        drawCircle(
            color = Color(0xFFD1D5DB).copy(alpha = 0.85f),
            radius = 15.0f * u,
            center = lensCenter,
            style = Stroke(width = 0.85f * u),
        )
    }
}

/**
 * Architectural Soft 3D-Lite & Layered Paper illustration for empty expense / spending list:
 * Empty serrated bill / receipt (`#E5E7EB` Matte Clay + Crisp White Paper) with Frosted Glass empty coin badge.
 */
@Composable
fun BqtEmptyExpenseIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f

        drawStudioGroundShadow(u = u, centerX = 50f, centerY = 81f, radiusX = 26f, radiusY = 5.2f)

        // 1. Matte Clay #E5E7EB backing card tilted -7 deg
        withTransform({
            translate(left = 44f * u, top = 47f * u)
            rotate(degrees = -7f, pivot = Offset.Zero)
        }) {
            val r = CornerRadius(5f * u, 5f * u)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFF3F4F6), Color(0xFFE5E7EB), Color(0xFFD1D5DB)),
                    start = Offset(-18f * u, -25f * u),
                    end = Offset(18f * u, 25f * u),
                ),
                topLeft = Offset(-18f * u, -25f * u),
                size = Size(36f * u, 50f * u),
                cornerRadius = r,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(-18f * u, -25f * u),
                size = Size(36f * u, 50f * u),
                cornerRadius = r,
                style = Stroke(width = 0.85f * u),
            )
        }

        // 2. Main Receipt / Bill (+7 deg tilt, serrated bottom edge)
        fun buildReceiptPath(): Path = Path().apply {
            moveTo(-14.5f * u, -26.5f * u)
            lineTo(14.5f * u, -26.5f * u)
            quadraticTo(18.5f * u, -26.5f * u, 18.5f * u, -22.5f * u)
            lineTo(18.5f * u, 24.5f * u)
            // 5 soft serrated bill teeth along bottom edge
            lineTo(13.8f * u, 21.5f * u)
            lineTo(9.2f * u, 25.0f * u)
            lineTo(4.6f * u, 21.5f * u)
            lineTo(0f * u, 25.0f * u)
            lineTo(-4.6f * u, 21.5f * u)
            lineTo(-9.2f * u, 25.0f * u)
            lineTo(-13.8f * u, 21.5f * u)
            lineTo(-18.5f * u, 24.5f * u)
            lineTo(-18.5f * u, -22.5f * u)
            quadraticTo(-18.5f * u, -26.5f * u, -14.5f * u, -26.5f * u)
            close()
        }

        // Soft cast shadow beneath bill
        withTransform({
            translate(left = 51.5f * u, top = 48.5f * u)
            rotate(degrees = 7f, pivot = Offset.Zero)
        }) {
            drawPath(path = buildReceiptPath(), color = Color(0xFF0F4C81).copy(alpha = 0.09f))
        }

        // Foreground Crisp Paper + #E5E7EB Receipt
        withTransform({
            translate(left = 49.5f * u, top = 46f * u)
            rotate(degrees = 7f, pivot = Offset.Zero)
        }) {
            val receiptPath = buildReceiptPath()
            drawPath(
                path = receiptPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F7F9)),
                    start = Offset(-18.5f * u, -26.5f * u),
                    end = Offset(18.5f * u, 25f * u),
                ),
            )
            drawPath(
                path = receiptPath,
                color = Color(0xFFE5E7EB),
                style = Stroke(width = 1.15f * u, join = StrokeJoin.Round),
            )

            // Header strip & empty stamp outline
            drawRoundRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(-12.5f * u, -19.5f * u),
                size = Size(16f * u, 3.2f * u),
                cornerRadius = CornerRadius(1.6f * u, 1.6f * u),
            )
            drawCircle(
                color = Color(0xFFE5E7EB),
                radius = 3.2f * u,
                center = Offset(10.5f * u, -17.9f * u),
                style = Stroke(width = 1.2f * u),
            )

            // Blank dashed expense rows (conveying empty bill)
            listOf(-9.5f, -2.5f, 4.5f).forEachIndexed { idx, yPos ->
                val wLeft = if (idx == 1) 14f else 17f
                drawRoundRect(
                    color = Color(0xFFE5E7EB),
                    topLeft = Offset(-12.5f * u, yPos * u),
                    size = Size(wLeft * u, 2.4f * u),
                    cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
                )
                drawRoundRect(
                    color = Color(0xFFF1F3F5),
                    topLeft = Offset(7.5f * u, yPos * u),
                    size = Size(5.5f * u, 2.4f * u),
                    cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
                )
            }

            // Divider & empty total row
            drawLine(
                color = Color(0xFFE5E7EB),
                start = Offset(-12.5f * u, 11.2f * u),
                end = Offset(13f * u, 11.2f * u),
                strokeWidth = 1.0f * u,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.4f * u, 2.0f * u)),
            )
            drawRoundRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(3f * u, 14.2f * u),
                size = Size(10f * u, 3.0f * u),
                cornerRadius = CornerRadius(1.5f * u, 1.5f * u),
            )
        }

        // 3. Front-right Frosted Glass empty expense badge (#E5E7EB)
        val badgeCenter = Offset(69f * u, 62.5f * u)
        drawCircle(
            color = Color(0xFF0F4C81).copy(alpha = 0.13f),
            radius = 12.8f * u,
            center = Offset(70.5f * u, 64.5f * u),
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.90f), Color(0xFFE5E7EB).copy(alpha = 0.88f)),
                start = Offset(57f * u, 50f * u),
                end = Offset(81f * u, 75f * u),
            ),
            radius = 12.8f * u,
            center = badgeCenter,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.95f),
            radius = 12.8f * u,
            center = badgeCenter,
            style = Stroke(width = 1.15f * u),
        )
        drawCircle(
            color = Color(0xFF9CA3AF).copy(alpha = 0.65f),
            radius = 6.2f * u,
            center = badgeCenter,
            style = Stroke(width = 1.5f * u),
        )
        drawLine(
            color = Color(0xFF9CA3AF).copy(alpha = 0.75f),
            start = Offset(66.2f * u, 62.5f * u),
            end = Offset(71.8f * u, 62.5f * u),
            strokeWidth = 1.8f * u,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Architectural Soft 3D-Lite & Layered Paper illustration for empty building systems:
 * Design blueprint dossier (`#E5E7EB` Matte Clay + Crisp Paper technical sheet) paired with
 * Frosted Glass Settings Gear badge (`#E5E7EB`).
 */
@Composable
fun BqtEmptySystemsIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f

        drawStudioGroundShadow(u = u, centerX = 51f, centerY = 80f, radiusX = 27f, radiusY = 5.4f)

        // 1. Matte Clay #E5E7EB dossier folder back wall
        val folderBack = Path().apply {
            moveTo(24.5f * u, 21f * u)
            lineTo(34f * u, 21f * u)
            quadraticTo(37.5f * u, 21f * u, 39.5f * u, 24f * u)
            lineTo(41.2f * u, 26.5f * u)
            lineTo(61.5f * u, 26.5f * u)
            quadraticTo(68f * u, 26.5f * u, 68f * u, 33f * u)
            lineTo(68f * u, 68.5f * u)
            quadraticTo(68f * u, 75f * u, 61.5f * u, 75f * u)
            lineTo(24.5f * u, 75f * u)
            quadraticTo(18f * u, 75f * u, 18f * u, 68.5f * u)
            lineTo(18f * u, 27.5f * u)
            quadraticTo(18f * u, 21f * u, 24.5f * u, 21f * u)
            close()
        }
        drawPath(
            path = folderBack,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF3F4F6), Color(0xFFE5E7EB), Color(0xFFD1D5DB)),
                start = Offset(18f * u, 21f * u),
                end = Offset(68f * u, 75f * u),
            ),
        )
        drawPath(
            path = folderBack,
            color = Color.White.copy(alpha = 0.88f),
            style = Stroke(width = 0.9f * u),
        )

        // 2. Design Blueprint / Technical Specification Sheet (+9 deg tilt)
        withTransform({
            translate(left = 47f * u, top = 44.5f * u)
            rotate(degrees = 9f, pivot = Offset.Zero)
        }) {
            val r = CornerRadius(4.8f * u, 4.8f * u)
            // Soft cast shadow
            drawRoundRect(
                color = Color(0xFF0F4C81).copy(alpha = 0.08f),
                topLeft = Offset(-15f * u, -20.5f * u),
                size = Size(33f * u, 43f * u),
                cornerRadius = r,
            )
            // Crisp Paper technical design sheet
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F7F9)),
                    start = Offset(-16.5f * u, -22f * u),
                    end = Offset(16.5f * u, 21f * u),
                ),
                topLeft = Offset(-16.5f * u, -22f * u),
                size = Size(33f * u, 43f * u),
                cornerRadius = r,
            )
            drawRoundRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(-16.5f * u, -22f * u),
                size = Size(33f * u, 43f * u),
                cornerRadius = r,
                style = Stroke(width = 0.95f * u),
            )

            // Architectural technical blueprint frame & floorplan lines inside sheet
            drawRoundRect(
                color = Color(0xFFD1D5DB),
                topLeft = Offset(-11.5f * u, -16.5f * u),
                size = Size(23f * u, 16.5f * u),
                cornerRadius = CornerRadius(2f * u, 2f * u),
                style = Stroke(width = 1.0f * u),
            )
            // Internal design cross-partition & technical circle
            drawLine(
                color = Color(0xFFE5E7EB),
                start = Offset(-11.5f * u, -8.2f * u),
                end = Offset(11.5f * u, -8.2f * u),
                strokeWidth = 0.9f * u,
            )
            drawLine(
                color = Color(0xFFE5E7EB),
                start = Offset(0f * u, -16.5f * u),
                end = Offset(0f * u, 0f * u),
                strokeWidth = 0.9f * u,
            )
            drawCircle(
                color = Color(0xFFD1D5DB),
                radius = 2.6f * u,
                center = Offset(5.8f * u, -12.3f * u),
                style = Stroke(width = 0.9f * u),
            )
            // Dimension spec lines below diagram
            drawRoundRect(
                color = Color(0xFFE5E7EB),
                topLeft = Offset(-11.5f * u, 3.8f * u),
                size = Size(18f * u, 2.4f * u),
                cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
            )
            drawRoundRect(
                color = Color(0xFFF1F3F5),
                topLeft = Offset(-11.5f * u, 8.8f * u),
                size = Size(13f * u, 2.4f * u),
                cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
            )
        }

        // 3. Front Matte Clay #E5E7EB folder pocket lip
        val folderLip = Path().apply {
            moveTo(18f * u, 54f * u)
            quadraticTo(18f * u, 49.5f * u, 22.5f * u, 49.5f * u)
            lineTo(33.5f * u, 49.5f * u)
            cubicTo(36.5f * u, 49.5f * u, 37.5f * u, 53.5f * u, 43f * u, 53.5f * u)
            cubicTo(48.5f * u, 53.5f * u, 49.5f * u, 49.5f * u, 52.5f * u, 49.5f * u)
            lineTo(63.5f * u, 49.5f * u)
            quadraticTo(68f * u, 49.5f * u, 68f * u, 54f * u)
            lineTo(68f * u, 68.5f * u)
            quadraticTo(68f * u, 75f * u, 61.5f * u, 75f * u)
            lineTo(24.5f * u, 75f * u)
            quadraticTo(18f * u, 75f * u, 18f * u, 68.5f * u)
            close()
        }
        drawPath(
            path = folderLip,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF9FAFB), Color(0xFFE5E7EB), Color(0xFFD1D5DB)),
                start = Offset(18f * u, 49.5f * u),
                end = Offset(68f * u, 75f * u),
            ),
        )
        val folderLipRim = Path().apply {
            moveTo(18.7f * u, 54f * u)
            quadraticTo(18.7f * u, 50.2f * u, 22.5f * u, 50.2f * u)
            lineTo(33.5f * u, 50.2f * u)
            cubicTo(36.5f * u, 50.2f * u, 37.5f * u, 54.2f * u, 43f * u, 54.2f * u)
            cubicTo(48.5f * u, 54.2f * u, 49.5f * u, 50.2f * u, 52.5f * u, 50.2f * u)
            lineTo(63.5f * u, 50.2f * u)
            quadraticTo(67.3f * u, 50.2f * u, 67.3f * u, 54f * u)
        }
        drawPath(
            path = folderLipRim,
            color = Color.White.copy(alpha = 0.94f),
            style = Stroke(width = 1.0f * u, cap = StrokeCap.Round),
        )

        // 4. Frosted Glass Setting Gear Badge (front-right)
        val badgeRadius = CornerRadius(9f * u, 9f * u)
        drawRoundRect(
            color = Color(0xFF0F4C81).copy(alpha = 0.13f),
            topLeft = Offset(57f * u, 50.5f * u),
            size = Size(28f * u, 28f * u),
            cornerRadius = badgeRadius,
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.90f), Color(0xFFE5E7EB).copy(alpha = 0.85f)),
                start = Offset(55f * u, 48f * u),
                end = Offset(83f * u, 76f * u),
            ),
            topLeft = Offset(55f * u, 48f * u),
            size = Size(28f * u, 28f * u),
            cornerRadius = badgeRadius,
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.96f),
            topLeft = Offset(55f * u, 48f * u),
            size = Size(28f * u, 28f * u),
            cornerRadius = badgeRadius,
            style = Stroke(width = 1.15f * u),
        )

        // 8-tooth Matte Clay Setting Gear centered at (69, 62)
        val gx = 69f * u
        val gy = 62f * u
        val rOut = 8.4f * u
        val rIn = 6.1f * u
        val teeth = 8
        val gearPath = Path()
        for (i in 0 until teeth) {
            val baseAngle = (i * 2.0 * PI / teeth)
            val a1 = baseAngle - 0.19
            val a2 = baseAngle - 0.11
            val a3 = baseAngle + 0.11
            val a4 = baseAngle + 0.19
            val a5 = baseAngle + (2.0 * PI / teeth) - 0.19
            if (i == 0) {
                gearPath.moveTo(gx + (rIn * cos(a1)).toFloat(), gy + (rIn * sin(a1)).toFloat())
            } else {
                gearPath.lineTo(gx + (rIn * cos(a1)).toFloat(), gy + (rIn * sin(a1)).toFloat())
            }
            gearPath.lineTo(gx + (rOut * cos(a2)).toFloat(), gy + (rOut * sin(a2)).toFloat())
            gearPath.lineTo(gx + (rOut * cos(a3)).toFloat(), gy + (rOut * sin(a3)).toFloat())
            gearPath.lineTo(gx + (rIn * cos(a4)).toFloat(), gy + (rIn * sin(a4)).toFloat())
            gearPath.lineTo(gx + (rIn * cos(a5)).toFloat(), gy + (rIn * sin(a5)).toFloat())
        }
        gearPath.close()

        drawPath(
            path = gearPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFCBD5E1), Color(0xFF9CA3AF)),
                start = Offset(61f * u, 54f * u),
                end = Offset(77f * u, 70f * u),
            ),
        )
        drawPath(
            path = gearPath,
            color = Color.White.copy(alpha = 0.70f),
            style = Stroke(width = 0.65f * u, join = StrokeJoin.Round),
        )
        drawCircle(
            color = Color(0xFFF6F7F9),
            radius = 2.8f * u,
            center = Offset(gx, gy),
        )
        drawCircle(
            color = Color(0xFF9CA3AF).copy(alpha = 0.8f),
            radius = 2.8f * u,
            center = Offset(gx, gy),
            style = Stroke(width = 0.7f * u),
        )
    }
}
