package com.buildinggovernance.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.buildinggovernance.app.BuildConfig
import com.buildinggovernance.app.ui.designsystem.components.NOVAT_X_LOGO_CANVAS_SIZE
import com.buildinggovernance.app.ui.designsystem.components.NOVAT_X_LOGO_OFFSET_X
import com.buildinggovernance.app.ui.designsystem.components.NOVAT_X_LOGO_OFFSET_Y
import com.buildinggovernance.app.ui.designsystem.components.drawNovatX25DPiece
import com.buildinggovernance.app.ui.designsystem.components.rememberNovatXLogoPaths
import com.buildinggovernance.app.ui.designsystem.components.rememberNovatXShadowPaint
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashBackOutEasing = CubicBezierEasing(0.22f, 1.16f, 0.36f, 1f)

/**
 * Màn hình Splash theo Design System:
 * - Logo 2.5D (drop shadow mềm + khối độ dày nổi + gradient Trust Blue + viền sáng vát cạnh), bỏ khung vuông.
 * - Animation lắp ghép 3 khối + vệt sáng lướt qua diễn ra trong 2 giây, sau đó giữ toàn màn hình thêm 1 giây (tổng 3 giây).
 * - Không hiển thị thanh progress bên dưới.
 */
@Composable
fun AnimatedSplashScreen(
    onFinished: () -> Unit,
) {
    val colors = BqtTheme.colors
    val typography = BqtTheme.typography
    val radius = BqtTheme.radius
    val spacing = BqtTheme.spacing
    val brand = BqtTheme.brand

    val leftWingProgress = remember { Animatable(0f) }
    val centerTowerProgress = remember { Animatable(0f) }
    val rightWingProgress = remember { Animatable(0f) }
    val ringPulse = remember { Animatable(0f) }
    val emblemBreath = remember { Animatable(1f) }
    val sheenProgress = remember { Animatable(0f) }
    val textReveal = remember { Animatable(0f) }

    val logoPaths = rememberNovatXLogoPaths()
    val leftPath = logoPaths.leftShield
    val rightPath = logoPaths.rightWing
    val centerPath = logoPaths.centerTower
    val shadowPaint = remember { rememberNovatXShadowPaint() }

    LaunchedEffect(Unit) {
        // Animation lắp ghép hoàn tất trong ~2000ms
        launch {
            ringPulse.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1750, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(80)
            leftWingProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = SplashBackOutEasing),
            )
        }
        launch {
            delay(340)
            centerTowerProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 780, easing = SplashBackOutEasing),
            )
        }
        launch {
            delay(600)
            rightWingProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = SplashBackOutEasing),
            )
        }
        launch {
            delay(950)
            textReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(1280)
            sheenProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
            )
        }
        launch {
            delay(1400)
            emblemBreath.animateTo(
                targetValue = 1.045f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            )
            emblemBreath.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            )
        }
        // Chờ hết 2 giây animation rồi giữ màn hình splash thêm 1 giây trước khi chuyển màn
        delay(3000)
        onFinished()
    }

    val ringP = ringPulse.value
    val leftP = leftWingProgress.value
    val centerP = centerTowerProgress.value
    val rightP = rightWingProgress.value
    val sheenP = sheenProgress.value
    val textP = textReveal.value

    val deepNavy = Color(0xFF032D75)
    val darkBrand = Color(0xFF0556CE)
    val primaryBrand = colors.brand.primary // #076AF5
    val brightBrand = colors.action.primaryGradientRight // #2882FE
    val topHighlightBrand = Color(0xFF63AAFF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to colors.surface.canvas,
                        0.52f to colors.surface.surface,
                        1.0f to colors.brand.primarySubtle,
                    ),
                ),
            ),
    ) {
        // Nền hào quang dịu chuẩn Design System
        Canvas(modifier = Modifier.fillMaxSize()) {
            val haloCenter = Offset(size.width * 0.5f, size.height * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryBrand.copy(alpha = 0.14f),
                        colors.brand.primarySubtle.copy(alpha = 0.25f),
                        Color.Transparent,
                    ),
                    center = haloCenter,
                    radius = size.minDimension * 0.52f,
                ),
                center = haloCenter,
                radius = size.minDimension * 0.52f,
            )
            drawCircle(
                color = darkBrand.copy(alpha = 0.04f),
                radius = size.minDimension * 0.52f,
                center = Offset(size.width * 0.92f, size.height * 0.12f),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = primaryBrand.copy(alpha = 0.05f),
                radius = size.minDimension * 0.44f,
                center = Offset(size.width * 0.08f, size.height * 0.88f),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = spacing.space6, vertical = spacing.space8),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Logo 2.5D trực tiếp trên nền, không khung vuông
            Box(
                modifier = Modifier.size(204.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = emblemBreath.value
                            scaleY = emblemBreath.value
                        },
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Vòng hào quang lan tỏa trong giai đoạn đầu animation
                    if (ringP in 0.01f..0.99f) {
                        val r1 = size.minDimension * (0.26f + 0.24f * ringP)
                        val a1 = ((1f - ringP) * 0.24f).coerceIn(0f, 1f)
                        drawCircle(
                            color = primaryBrand.copy(alpha = a1),
                            radius = r1,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        val delayedRing = ((ringP - 0.18f) / 0.82f).coerceIn(0f, 1f)
                        if (delayedRing > 0f && delayedRing < 1f) {
                            drawCircle(
                                color = darkBrand.copy(alpha = (1f - delayedRing) * 0.16f),
                                radius = size.minDimension * (0.22f + 0.23f * delayedRing),
                                center = center,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }

                    val s = size.width / NOVAT_X_LOGO_CANVAS_SIZE
                    withTransform({
                        scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
                        translate(left = NOVAT_X_LOGO_OFFSET_X, top = NOVAT_X_LOGO_OFFSET_Y)
                    }) {
                        // Bóng đổ tiếp xúc nền phía dưới mũi khiên tạo chiều sâu 2.5D
                        val groundAlpha = (leftP * 0.20f).coerceIn(0f, 0.20f)
                        if (groundAlpha > 0f) {
                            drawOval(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        deepNavy.copy(alpha = groundAlpha),
                                        deepNavy.copy(alpha = groundAlpha * 0.35f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(566f, 1218f),
                                    radius = 270f,
                                ),
                                topLeft = Offset(300f, 1172f),
                                size = Size(532f, 92f),
                            )
                        }

                        // 1. Khối khiên & cánh trái 2.5D (Deep Navy -> Brand Primary gradient)
                        val leftAlpha = leftP.coerceIn(0f, 1f)
                        if (leftAlpha > 0f) {
                            val leftScale = 0.84f + 0.16f * leftP
                            val leftFaceBrush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0A439F).copy(alpha = leftAlpha),
                                    darkBrand.copy(alpha = leftAlpha),
                                    primaryBrand.copy(alpha = leftAlpha),
                                ),
                                start = Offset(164f, 254f),
                                end = Offset(780f, 1168f),
                            )
                            withTransform({
                                translate(top = (1f - leftP) * 90f)
                                scale(
                                    scaleX = leftScale,
                                    scaleY = leftScale,
                                    pivot = Offset(520f, 760f),
                                )
                            }) {
                                drawNovatX25DPiece(
                                    path = leftPath,
                                    faceBrush = leftFaceBrush,
                                    extrusionColor = deepNavy.copy(alpha = leftAlpha),
                                    shadowColor = deepNavy.copy(alpha = 0.26f * leftAlpha),
                                    highlightColor = Color.White.copy(alpha = 0.28f * leftAlpha),
                                    shadowPaint = shadowPaint,
                                    shadowOffset = Offset(14f, 28f),
                                    extrudeOffset = Offset(-6f, 12f),
                                )
                            }
                        }

                        // 2. Tháp trung tâm 2.5D
                        val centerAlpha = centerP.coerceIn(0f, 1f)
                        if (centerAlpha > 0f) {
                            val centerFaceBrush = Brush.linearGradient(
                                colors = listOf(
                                    topHighlightBrand.copy(alpha = centerAlpha),
                                    brightBrand.copy(alpha = centerAlpha),
                                    primaryBrand.copy(alpha = centerAlpha),
                                    darkBrand.copy(alpha = centerAlpha),
                                ),
                                start = Offset(435f, 445f),
                                end = Offset(629f, 859f),
                            )
                            withTransform({
                                translate(top = (1f - centerP) * 115f)
                                scale(
                                    scaleX = 0.88f + 0.12f * centerP,
                                    scaleY = 0.68f + 0.32f * centerP,
                                    pivot = Offset(532f, 820f),
                                )
                            }) {
                                drawNovatX25DPiece(
                                    path = centerPath,
                                    faceBrush = centerFaceBrush,
                                    extrusionColor = Color(0xFF0444AC).copy(alpha = centerAlpha),
                                    shadowColor = deepNavy.copy(alpha = 0.22f * centerAlpha),
                                    highlightColor = Color.White.copy(alpha = 0.38f * centerAlpha),
                                    shadowPaint = shadowPaint,
                                    shadowOffset = Offset(10f, 22f),
                                    extrudeOffset = Offset(-5f, 10f),
                                )
                            }
                        }

                        // 3. Cánh tháp phải 2.5D
                        val rightAlpha = rightP.coerceIn(0f, 1f)
                        if (rightAlpha > 0f) {
                            val rightScale = 0.82f + 0.18f * rightP
                            val rightFaceBrush = Brush.linearGradient(
                                colors = listOf(
                                    topHighlightBrand.copy(alpha = rightAlpha),
                                    brightBrand.copy(alpha = rightAlpha),
                                    primaryBrand.copy(alpha = rightAlpha),
                                ),
                                start = Offset(968f, 166f),
                                end = Offset(637f, 895f),
                            )
                            withTransform({
                                translate(
                                    left = (1f - rightP) * 85f,
                                    top = (1f - rightP) * -65f,
                                )
                                rotate(
                                    degrees = (1f - rightP) * -8f,
                                    pivot = Offset(780f, 520f),
                                )
                                scale(
                                    scaleX = rightScale,
                                    scaleY = rightScale,
                                    pivot = Offset(780f, 520f),
                                )
                            }) {
                                drawNovatX25DPiece(
                                    path = rightPath,
                                    faceBrush = rightFaceBrush,
                                    extrusionColor = Color(0xFF0444AC).copy(alpha = rightAlpha),
                                    shadowColor = deepNavy.copy(alpha = 0.24f * rightAlpha),
                                    highlightColor = Color.White.copy(alpha = 0.40f * rightAlpha),
                                    shadowPaint = shadowPaint,
                                    shadowOffset = Offset(12f, 26f),
                                    extrudeOffset = Offset(-5f, 11f),
                                )
                            }
                        }

                        // 4. Vệt sáng lướt chéo qua logo khi đã lắp ghép xong
                        if (sheenP in 0.01f..0.99f) {
                            val combinedLogo = Path().apply {
                                addPath(leftPath)
                                addPath(centerPath)
                                addPath(rightPath)
                            }
                            clipPath(combinedLogo) {
                                val sweepStart = -200f + sheenP * 1450f
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.44f),
                                            Color.Transparent,
                                        ),
                                        start = Offset(sweepStart, 120f),
                                        end = Offset(sweepStart + 260f, 1180f),
                                    ),
                                    topLeft = Offset(140f, 140f),
                                    size = Size(860f, 1060f),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space5))

            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = textP
                    translationY = (1f - textP) * 20.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.space2),
            ) {
                Text(
                    text = brand.appName,
                    style = typography.headingPage.copy(letterSpacing = 1.6.sp),
                    color = colors.text.primary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = brand.appTagline,
                    style = typography.bodyMd,
                    color = colors.text.secondary,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.weight(1.15f))

            Surface(
                color = colors.surface.surface.copy(alpha = 0.88f),
                shape = radius.fullShape,
                border = BorderStroke(1.dp, colors.border.default),
                modifier = Modifier.graphicsLayer { alpha = (0.35f + 0.65f * textP).coerceIn(0f, 1f) },
            ) {
                Text(
                    text = "Phiên bản ${BuildConfig.VERSION_NAME}",
                    style = typography.captionNav,
                    color = colors.text.secondary,
                    modifier = Modifier.padding(horizontal = spacing.space3, vertical = spacing.space1),
                )
            }
        }
    }
}
