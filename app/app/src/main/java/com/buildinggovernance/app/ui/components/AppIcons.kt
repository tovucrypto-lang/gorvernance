package com.buildinggovernance.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object AppIcons {
    val Home: ImageVector by lazy {
        vector("Home") {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
                moveTo(10f, 20f); verticalLineTo(14f); horizontalLineTo(14f); verticalLineTo(20f)
                horizontalLineTo(19f); verticalLineTo(12f); horizontalLineTo(22f)
                lineTo(12f, 3f); lineTo(2f, 12f); horizontalLineTo(5f); verticalLineTo(20f); close()
            }
        }
    }

    val Building: ImageVector by lazy {
        vector("Building") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15f, 11f); verticalLineTo(5f); lineTo(12f, 2f); lineTo(9f, 5f); verticalLineTo(7f)
                horizontalLineTo(3f); verticalLineTo(21f); horizontalLineTo(21f); verticalLineTo(11f); close()
                moveTo(7f, 19f); horizontalLineTo(5f); verticalLineTo(17f); horizontalLineTo(7f); close()
                moveTo(7f, 15f); horizontalLineTo(5f); verticalLineTo(13f); horizontalLineTo(7f); close()
                moveTo(7f, 11f); horizontalLineTo(5f); verticalLineTo(9f); horizontalLineTo(7f); close()
                moveTo(13f, 19f); horizontalLineTo(11f); verticalLineTo(17f); horizontalLineTo(13f); close()
                moveTo(13f, 15f); horizontalLineTo(11f); verticalLineTo(13f); horizontalLineTo(13f); close()
                moveTo(13f, 11f); horizontalLineTo(11f); verticalLineTo(9f); horizontalLineTo(13f); close()
                moveTo(13f, 7f); horizontalLineTo(11f); verticalLineTo(5f); horizontalLineTo(13f); close()
                moveTo(19f, 19f); horizontalLineTo(17f); verticalLineTo(17f); horizontalLineTo(19f); close()
                moveTo(19f, 15f); horizontalLineTo(17f); verticalLineTo(13f); horizontalLineTo(19f); close()
            }
        }
    }

    val Finance: ImageVector by lazy {
        vector("Finance") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 7f); verticalLineTo(5f); horizontalLineTo(3f); verticalLineTo(19f); horizontalLineTo(21f)
                verticalLineTo(17f); horizontalLineTo(14f); verticalLineTo(7f); close()
                moveTo(5f, 7f); horizontalLineTo(12f); verticalLineTo(17f); horizontalLineTo(5f); close()
                moveTo(16f, 11f); horizontalLineTo(22f); verticalLineTo(13f); horizontalLineTo(16f); close()
            }
        }
    }

    val Operations: ImageVector by lazy {
        vector("Operations") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(22.7f, 19f); lineTo(13.6f, 9.9f)
                curveTo(14.5f, 7.6f, 14f, 4.9f, 12.1f, 3f)
                curveTo(10.1f, 1f, 7.1f, 0.6f, 4.7f, 1.7f)
                lineTo(9f, 6f); lineTo(6f, 9f); lineTo(1.6f, 4.7f)
                curveTo(0.4f, 7.1f, 0.9f, 10.1f, 2.9f, 12.1f)
                curveTo(4.8f, 14f, 7.5f, 14.5f, 9.8f, 13.6f)
                lineTo(18.9f, 22.7f); lineTo(22.7f, 19f); close()
            }
        }
    }

    val More: ImageVector by lazy {
        vector("More") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 6f); horizontalLineTo(21f); verticalLineTo(8f); horizontalLineTo(3f); close()
                moveTo(3f, 11f); horizontalLineTo(21f); verticalLineTo(13f); horizontalLineTo(3f); close()
                moveTo(3f, 16f); horizontalLineTo(21f); verticalLineTo(18f); horizontalLineTo(3f); close()
            }
        }
    }

    val Add: ImageVector by lazy {
        vector("Add") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 13f); horizontalLineTo(13f); verticalLineTo(19f); horizontalLineTo(11f)
                verticalLineTo(13f); horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(11f)
                verticalLineTo(5f); horizontalLineTo(13f); verticalLineTo(11f); horizontalLineTo(19f); close()
            }
        }
    }

    val Back: ImageVector by lazy {
        vector("Back") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 11f); horizontalLineTo(7.83f); lineTo(13.42f, 5.41f); lineTo(12f, 4f)
                lineTo(4f, 12f); lineTo(12f, 20f); lineTo(13.41f, 18.59f); lineTo(7.83f, 13f)
                horizontalLineTo(20f); close()
            }
        }
    }

    val Refresh: ImageVector by lazy {
        vector("Refresh") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, true, true, 17.6f, 6.3f)
                moveTo(20f, 4f); verticalLineTo(8f); horizontalLineTo(16f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        vector("Bolt") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 21f); horizontalLineTo(10f); lineTo(11f, 14f); horizontalLineTo(6f)
                lineTo(13f, 3f); horizontalLineTo(14f); lineTo(13f, 10f); horizontalLineTo(18f); close()
            }
        }
    }

    private fun vector(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()
}
