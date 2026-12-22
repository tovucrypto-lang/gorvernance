package com.buildinggovernance.app.ui.designsystem.components

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme

internal const val NOVAT_X_SVG_PATH_LEFT_SHIELD =
    "M185.01,750.307C171.244,712.922 164,673.059 164,632.443L164,283.663C164,274.434 168.532,265.794 176.125,260.548C183.718,255.302 193.402,254.119 202.035,257.383L333.386,307.054C374.68,322.669 402,362.209 402,406.356L402,620C402.032,726.726 460.507,894.035 627,928C793.493,961.965 900.789,837.917 912.017,817.527C883.719,897.494 685.358,1168 567,1168C452.205,1168 253.648,947.665 185.01,750.307Z"

internal const val NOVAT_X_SVG_PATH_RIGHT_WING =
    "M929.653,166.275C938.275,162.841 948.038,163.903 955.719,169.112C963.4,174.32 968,182.997 968,192.277C968,296.872 968,566.812 968,606C968,790.947 788.617,900.994 637,861C763.556,768.108 735.794,538.557 728.457,322.773C727.246,277.397 754.464,236.081 796.635,219.283C839.929,202.016 893.966,180.491 929.653,166.275Z"

internal const val NOVAT_X_SVG_PATH_CENTER_TOWER =
    "M435,510.376C435,499.129 441.403,488.864 451.502,483.917C472.498,473.633 507.991,456.249 524.314,448.255C529.788,445.573 536.199,445.6 541.651,448.326C558.484,456.742 595.739,475.369 615.722,485.361C623.859,489.43 628.999,497.747 628.998,506.845C628.988,568.701 628.955,805.231 629,859C609.366,857.438 435,794.058 435,600L435,510.376Z"

const val NOVAT_X_LOGO_CANVAS_SIZE = 1120f
const val NOVAT_X_LOGO_OFFSET_X = -6f
const val NOVAT_X_LOGO_OFFSET_Y = -105.4f

@Immutable
data class NovatXLogoPaths(
    val leftShield: Path,
    val centerTower: Path,
    val rightWing: Path,
)

@Composable
fun rememberNovatXLogoPaths(): NovatXLogoPaths = remember {
    NovatXLogoPaths(
        leftShield = PathParser().parsePathString(NOVAT_X_SVG_PATH_LEFT_SHIELD).toPath().apply {
            fillType = PathFillType.EvenOdd
        },
        centerTower = PathParser().parsePathString(NOVAT_X_SVG_PATH_CENTER_TOWER).toPath().apply {
            fillType = PathFillType.EvenOdd
        },
        rightWing = PathParser().parsePathString(NOVAT_X_SVG_PATH_RIGHT_WING).toPath().apply {
            fillType = PathFillType.EvenOdd
        },
    )
}

fun rememberNovatXShadowPaint(): android.graphics.Paint = android.graphics.Paint().apply {
    isAntiAlias = true
    style = android.graphics.Paint.Style.FILL
    maskFilter = BlurMaskFilter(30f, BlurMaskFilter.Blur.NORMAL)
}

/**
 * Draws one sculpted 2.5D NOVAT-X emblem piece (drop shadow, extrusion thickness, Trust Blue gradient face, bevel rim).
 */
fun DrawScope.drawNovatX25DPiece(
    path: Path,
    faceBrush: Brush,
    extrusionColor: Color,
    shadowColor: Color,
    highlightColor: Color,
    shadowPaint: android.graphics.Paint?,
    shadowOffset: Offset,
    extrudeOffset: Offset,
) {
    if (shadowPaint != null) {
        withTransform({
            translate(left = shadowOffset.x, top = shadowOffset.y)
        }) {
            drawIntoCanvas { canvas ->
                shadowPaint.color = shadowColor.toArgb()
                canvas.nativeCanvas.drawPath(path.asAndroidPath(), shadowPaint)
            }
        }
    }

    withTransform({
        translate(left = extrudeOffset.x, top = extrudeOffset.y)
    }) {
        drawPath(path = path, color = extrusionColor)
    }

    drawPath(path = path, brush = faceBrush)

    clipPath(path) {
        withTransform({
            translate(left = 2f, top = 2f)
        }) {
            drawPath(
                path = path,
                color = highlightColor,
                style = Stroke(width = 7f),
            )
        }
    }
}

/**
 * NOVAT-X 2.5D Emblem from the Design System (no container box, used cleanly across auth, headers, and specs).
 */
@Composable
fun NovatXLogo25D(
    modifier: Modifier = Modifier.size(64.dp),
    withGroundShadow: Boolean = true,
    withDropShadow: Boolean = true,
) {
    val colors = BqtTheme.colors
    val paths = rememberNovatXLogoPaths()
    val shadowPaint = remember(withDropShadow) {
        if (withDropShadow) rememberNovatXShadowPaint() else null
    }

    val primaryBrand = colors.brand.primary
    val darkBrand = colors.brand.primaryHover
    val brightBrand = colors.action.primaryGradientRight
    val topHighlightBrand = Color(0xFF63AAFF)
    val deepNavy = Color(0xFF032D75)

    Canvas(modifier = modifier) {
        val s = size.minDimension / NOVAT_X_LOGO_CANVAS_SIZE
        val dx = (size.width - size.minDimension) / 2f
        val dy = (size.height - size.minDimension) / 2f
        withTransform({
            translate(left = dx, top = dy)
            scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
            translate(left = NOVAT_X_LOGO_OFFSET_X, top = NOVAT_X_LOGO_OFFSET_Y)
        }) {
            if (withGroundShadow) {
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            deepNavy.copy(alpha = 0.20f),
                            deepNavy.copy(alpha = 0.06f),
                            Color.Transparent,
                        ),
                        center = Offset(566f, 1218f),
                        radius = 270f,
                    ),
                    topLeft = Offset(300f, 1172f),
                    size = Size(532f, 92f),
                )
            }

            drawNovatX25DPiece(
                path = paths.leftShield,
                faceBrush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0A439F), darkBrand, primaryBrand),
                    start = Offset(164f, 254f),
                    end = Offset(780f, 1168f),
                ),
                extrusionColor = deepNavy,
                shadowColor = deepNavy.copy(alpha = 0.26f),
                highlightColor = Color.White.copy(alpha = 0.28f),
                shadowPaint = shadowPaint,
                shadowOffset = Offset(14f, 28f),
                extrudeOffset = Offset(-6f, 12f),
            )

            drawNovatX25DPiece(
                path = paths.centerTower,
                faceBrush = Brush.linearGradient(
                    colors = listOf(topHighlightBrand, brightBrand, primaryBrand, darkBrand),
                    start = Offset(435f, 445f),
                    end = Offset(629f, 859f),
                ),
                extrusionColor = Color(0xFF0444AC),
                shadowColor = deepNavy.copy(alpha = 0.22f),
                highlightColor = Color.White.copy(alpha = 0.38f),
                shadowPaint = shadowPaint,
                shadowOffset = Offset(10f, 22f),
                extrudeOffset = Offset(-5f, 10f),
            )

            drawNovatX25DPiece(
                path = paths.rightWing,
                faceBrush = Brush.linearGradient(
                    colors = listOf(topHighlightBrand, brightBrand, primaryBrand),
                    start = Offset(968f, 166f),
                    end = Offset(637f, 895f),
                ),
                extrusionColor = Color(0xFF0444AC),
                shadowColor = deepNavy.copy(alpha = 0.24f),
                highlightColor = Color.White.copy(alpha = 0.40f),
                shadowPaint = shadowPaint,
                shadowOffset = Offset(12f, 26f),
                extrudeOffset = Offset(-5f, 11f),
            )
        }
    }
}

/**
 * Framed NOVAT-X App Icon badge matching the generated Android/iOS launcher artwork.
 */
@Composable
fun NovatXAppIconBadge(
    modifier: Modifier = Modifier.size(44.dp),
    cornerRadius: Dp = BqtTheme.radius.md,
) {
    val colors = BqtTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = Color.Transparent,
        border = BorderStroke(1.dp, colors.border.default),
        shadowElevation = BqtTheme.elevation.card,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFF8FAFF),
                            Color(0xFFFFFFFF),
                            colors.brand.primarySubtle,
                        ),
                    ),
                )
                .padding(6.dp),
            contentAlignment = Alignment.Center,
        ) {
            NovatXLogo25D(
                modifier = Modifier.fillMaxSize(),
                withGroundShadow = false,
            )
        }
    }
}
