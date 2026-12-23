package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtDashedBorder
import com.buildinggovernance.app.ui.designsystem.tokens.tabular

/**
 * Standard BQT card (`#FFFFFF`, `1dp #E5E7EB` stroke, `radius-lg = 16dp`, subtle shadow).
 */
@Composable
fun BqtCard(
    modifier: Modifier = Modifier,
    isHero: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = BqtTheme.colors
    val spacing = BqtTheme.spacing
    val shape = if (isHero) BqtTheme.radius.xlShape else BqtTheme.radius.lgShape
    val pad = contentPadding ?: PaddingValues(if (isHero) spacing.space5 else spacing.space4)

    Surface(
        color = colors.surface.surface,
        shape = shape,
        shadowElevation = BqtTheme.elevation.card,
        border = BorderStroke(BqtTheme.strokes.card, colors.border.default),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        Column(
            modifier = Modifier.padding(pad),
            verticalArrangement = Arrangement.spacedBy(spacing.space3),
            content = content,
        )
    }
}

/**
 * Nested subtle summary box (`#F9FAFB`, `radius-md = 12dp`) placed inside cards or bottom sheets.
 */
@Composable
fun BqtSubtleBox(
    modifier: Modifier = Modifier,
    padding: Dp = BqtTheme.spacing.space3,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = BqtTheme.colors.surface.surfaceSubtle,
        shape = BqtTheme.radius.mdShape,
        border = BorderStroke(BqtTheme.strokes.card, BqtTheme.colors.border.default),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space3),
            content = content,
        )
    }
}

/**
 * Aligned key-value line using tabular lining figures (`tnum, lnum`) for numbers, money, codes, and dates.
 */
@Composable
fun BqtKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueTone: BqtTone? = null,
) {
    val valueColor = valueTone?.statusColor()?.onSubtle ?: BqtTheme.colors.text.primary
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = BqtTheme.typography.bodySm,
            color = BqtTheme.colors.text.secondary,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(BqtTheme.spacing.space3))
        Text(
            text = value,
            style = BqtTheme.typography.bodyMd.tabular(),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BqtDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = BqtTheme.strokes.divider,
        color = BqtTheme.colors.border.default,
    )
}

/**
 * Dashed upload / empty placeholder zone (`1.5dp dashed #CBD5E1`, `radius-lg = 16dp`)
 * displaying an Architectural Soft 3D-Lite illustration on the left and centered copy on the right,
 * with the combined pair centered inside the dashed container.
 */
@Composable
fun BqtDashedZone(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    illustration: @Composable () -> Unit = { BqtUploadZoneIllustration() },
) {
    val spacing = BqtTheme.spacing
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(BqtTheme.radius.lgShape)
            .bqtDashedBorder()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = spacing.space5, vertical = spacing.space4),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.space4, Alignment.CenterHorizontally),
        ) {
            illustration()
            Column(
                modifier = Modifier.weight(1f, fill = false),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.space1),
            ) {
                Text(
                    text = title,
                    style = BqtTheme.typography.titleGroup,
                    color = BqtTheme.colors.text.primary,
                    textAlign = TextAlign.Center,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = BqtTheme.typography.bodySm,
                        color = BqtTheme.colors.text.secondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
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

        // 0. Diffused ground shadow cast by Top-Left studio lighting (rgba(15, 76, 129, 0.14))
        withTransform({
            translate(left = 51f * u, top = 78.5f * u)
            scale(scaleX = 1f, scaleY = 5.5f / 27f, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF0F4C81).copy(alpha = 0.14f),
                        0.6f to Color(0xFF0F4C81).copy(alpha = 0.06f),
                        1.0f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 27f * u,
                ),
                radius = 27f * u,
                center = Offset.Zero,
            )
        }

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

        // 2c. Primary Foreground Crisp Paper sheet (+12 deg tilt per BQT guideline)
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

            // Architectural paper header bar (#076AF5 subtle brand anchor)
            drawRoundRect(
                color = Color(0xFF076AF5).copy(alpha = 0.88f),
                topLeft = Offset(-11.5f * u, -15.5f * u),
                size = Size(12f * u, 2.8f * u),
                cornerRadius = CornerRadius(1.4f * u, 1.4f * u),
            )

            // Subtle 10% semantic status seal (#15803D verified checkmark)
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

            // Clean light-blue document ruled lines (#EBF3FA / #DCE8F6)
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

        // 2d. Front Matte Clay folder pocket lip tucking the bottom of the paper sheets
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

        // 3. Frosted Glass Upload Action Badge (front-right corner, 20% #076AF5 action focus)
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

        // Matte Clay Electric Blue (#076AF5) Upload arrow + architectural tray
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

const val DEFAULT_EMPTY_STATE_MESSAGE = "Chưa có nội dung. Hãy bổ sung nội dung hoặc thay đổi bộ lọc."

/**
 * Standard Empty State pattern for screens/sections without data:
 * renders the Architectural Soft 3D-Lite open empty box illustration (`#F2C354`)
 * paired with `bodyMd` message in `text.secondary`.
 */
@Composable
fun BqtEmptyState(
    message: String = DEFAULT_EMPTY_STATE_MESSAGE,
    modifier: Modifier = Modifier,
    illustrationSize: Dp = 128.dp,
) {
    val spacing = BqtTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.space5, vertical = spacing.space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.space3),
    ) {
        BqtEmptyStateIllustration(size = illustrationSize)
        Text(
            text = message,
            style = BqtTheme.typography.bodyMd,
            color = BqtTheme.colors.text.secondary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Architectural Soft 3D-Lite & Layered Paper illustration of an open, empty box
 * (`128dp` default, `>= 15%` safe area, top-left studio lighting, `#F2C354` primary matte clay).
 */
@Composable
fun BqtEmptyStateIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f

        // 0. Soft Top-Left studio diffused shadow below the box
        withTransform({
            translate(left = 51f * u, top = 80.5f * u)
            scale(scaleX = 1f, scaleY = 5.5f / 28f, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF0F4C81).copy(alpha = 0.13f),
                        0.6f to Color(0xFF0F4C81).copy(alpha = 0.05f),
                        1.0f to Color.Transparent,
                    ),
                    center = Offset.Zero,
                    radius = 28f * u,
                ),
                radius = 28f * u,
                center = Offset.Zero,
            )
        }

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

        // Subtle interior vertical corner seam showing depth & empty floor
        drawLine(
            color = Color(0xFF6B4402).copy(alpha = 0.34f),
            start = Offset(52f * u, 27.5f * u),
            end = Offset(52f * u, 46.5f * u),
            strokeWidth = 0.9f * u,
            cap = StrokeCap.Round,
        )

        // 2. Back Open Flaps (folded up & outward)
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

        // 3. Exterior Box Body (Front-Left sunlit face & Front-Right shaded face)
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

        // Subtle Crisp White Paper empty label tag on lower Front-Left panel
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

        // Ambient cast shadow beneath folded front flaps on the exterior walls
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

        // Crisp center corner highlight
        drawLine(
            color = Color(0xFFFFF7DC).copy(alpha = 0.55f),
            start = Offset(48f * u, 54f * u),
            end = Offset(48f * u, 74.8f * u),
            strokeWidth = 0.9f * u,
            cap = StrokeCap.Round,
        )

        // 4. Front Open Flaps (flared outward & downward, leaving interior wide open)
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
