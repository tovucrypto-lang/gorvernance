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

    val Bell: ImageVector by lazy {
        vector("Bell") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 22f)
                curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
                horizontalLineTo(10f)
                curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
                close()
                moveTo(18f, 16f); verticalLineTo(11f)
                curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
                verticalLineTo(4f)
                curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
                reflectiveCurveTo(10.5f, 3.17f, 10.5f, 4f)
                verticalLineTo(4.68f)
                curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f)
                verticalLineTo(16f); lineTo(4f, 18f); verticalLineTo(19f)
                horizontalLineTo(20f); verticalLineTo(18f); lineTo(18f, 16f); close()
            }
        }
    }

    val Alert: ImageVector by lazy {
        vector("Alert") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f); lineTo(1f, 21f); horizontalLineTo(23f); close()
                moveTo(13f, 18f); horizontalLineTo(11f); verticalLineTo(16f); horizontalLineTo(13f); close()
                moveTo(13f, 14f); horizontalLineTo(11f); verticalLineTo(10f); horizontalLineTo(13f); close()
            }
        }
    }

    val Task: ImageVector by lazy {
        vector("Task") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 3f); horizontalLineTo(14.82f)
                curveTo(14.4f, 1.84f, 13.3f, 1f, 12f, 1f)
                reflectiveCurveTo(9.6f, 1.84f, 9.18f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f); close()
                moveTo(12f, 3f)
                curveTo(12.55f, 3f, 13f, 3.45f, 13f, 4f)
                reflectiveCurveTo(12.55f, 5f, 12f, 5f)
                reflectiveCurveTo(11f, 4.55f, 11f, 4f)
                reflectiveCurveTo(11.45f, 3f, 12f, 3f); close()
                moveTo(10f, 17f); lineTo(6f, 13f); lineTo(7.41f, 11.59f)
                lineTo(10f, 14.17f); lineTo(16.59f, 7.58f); lineTo(18f, 9f); close()
            }
        }
    }

    val Export: ImageVector by lazy {
        vector("Export") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 9f); horizontalLineTo(15f); verticalLineTo(3f); horizontalLineTo(9f)
                verticalLineTo(9f); horizontalLineTo(5f); lineTo(12f, 16f); close()
                moveTo(5f, 18f); verticalLineTo(20f); horizontalLineTo(19f); verticalLineTo(18f); close()
            }
        }
    }

    val Search: ImageVector by lazy {
        vector("Search") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.5f, 14f); horizontalLineTo(14.71f); lineTo(14.43f, 13.73f)
                curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
                curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
                reflectiveCurveTo(3f, 5.91f, 3f, 9.5f)
                reflectiveCurveTo(5.91f, 16f, 9.5f, 16f)
                curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
                lineTo(14f, 14.71f); verticalLineTo(15.5f)
                lineTo(19f, 20.49f); lineTo(20.49f, 19f); close()
                moveTo(9.5f, 14f)
                curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
                reflectiveCurveTo(7.01f, 5f, 9.5f, 5f)
                reflectiveCurveTo(14f, 7.01f, 14f, 9.5f)
                reflectiveCurveTo(11.99f, 14f, 9.5f, 14f); close()
            }
        }
    }

    val Filter: ImageVector by lazy {
        vector("Filter") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 18f); horizontalLineTo(14f); verticalLineTo(16f); horizontalLineTo(10f); close()
                moveTo(3f, 6f); verticalLineTo(8f); horizontalLineTo(21f); verticalLineTo(6f); close()
                moveTo(6f, 13f); horizontalLineTo(18f); verticalLineTo(11f); horizontalLineTo(6f); close()
            }
        }
    }

    val Close: ImageVector by lazy {
        vector("Close") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f)
                lineTo(5f, 6.41f); lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f)
                lineTo(12f, 13.41f); lineTo(17.59f, 19f); lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        vector("ChevronRight") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 6f); lineTo(8.59f, 7.41f); lineTo(13.17f, 12f)
                lineTo(8.59f, 16.59f); lineTo(10f, 18f); lineTo(16f, 12f); close()
            }
        }
    }

    val Document: ImageVector by lazy {
        vector("Document") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(14f, 2f); horizontalLineTo(6f)
                curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
                lineTo(4f, 20f)
                curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
                horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                verticalLineTo(8f); lineTo(14f, 2f); close()
                moveTo(16f, 18f); horizontalLineTo(8f); verticalLineTo(16f); horizontalLineTo(16f); close()
                moveTo(16f, 14f); horizontalLineTo(8f); verticalLineTo(12f); horizontalLineTo(16f); close()
                moveTo(13f, 9f); verticalLineTo(3.5f); lineTo(18.5f, 9f); close()
            }
        }
    }

    val Calendar: ImageVector by lazy {
        vector("Calendar") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 4f); horizontalLineTo(18f); verticalLineTo(2f); horizontalLineTo(16f); verticalLineTo(4f)
                horizontalLineTo(8f); verticalLineTo(2f); horizontalLineTo(6f); verticalLineTo(4f); horizontalLineTo(5f)
                curveTo(3.89f, 4f, 3f, 4.9f, 3f, 6f); verticalLineTo(20f)
                curveTo(3f, 21.1f, 3.89f, 22f, 5f, 22f); horizontalLineTo(19f)
                curveTo(20.1f, 22f, 21f, 21.1f, 21f, 20f); verticalLineTo(6f)
                curveTo(21f, 4.9f, 20.1f, 4f, 19f, 4f); close()
                moveTo(19f, 20f); horizontalLineTo(5f); verticalLineTo(9f); horizontalLineTo(19f); close()
                moveTo(7f, 11f); horizontalLineTo(12f); verticalLineTo(16f); horizontalLineTo(7f); close()
            }
        }
    }

    val SystemChip: ImageVector by lazy {
        vector("SystemChip") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 3f); verticalLineTo(5f); horizontalLineTo(11f); verticalLineTo(3f); close()
                moveTo(13f, 3f); verticalLineTo(5f); horizontalLineTo(15f); verticalLineTo(3f); close()
                moveTo(9f, 19f); verticalLineTo(21f); horizontalLineTo(11f); verticalLineTo(19f); close()
                moveTo(13f, 19f); verticalLineTo(21f); horizontalLineTo(15f); verticalLineTo(19f); close()
                moveTo(3f, 9f); horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(3f); close()
                moveTo(3f, 13f); horizontalLineTo(5f); verticalLineTo(15f); horizontalLineTo(3f); close()
                moveTo(19f, 9f); horizontalLineTo(21f); verticalLineTo(11f); horizontalLineTo(19f); close()
                moveTo(19f, 13f); horizontalLineTo(21f); verticalLineTo(15f); horizontalLineTo(19f); close()
                moveTo(7f, 5f); horizontalLineTo(17f); curveTo(18.1f, 5f, 19f, 5.9f, 19f, 7f)
                verticalLineTo(17f); curveTo(19f, 18.1f, 18.1f, 19f, 17f, 19f)
                horizontalLineTo(7f); curveTo(5.9f, 19f, 5f, 18.1f, 5f, 17f)
                verticalLineTo(7f); curveTo(5f, 5.9f, 5.9f, 5f, 7f, 5f); close()
                moveTo(9f, 9f); verticalLineTo(15f); horizontalLineTo(15f); verticalLineTo(9f); close()
            }
        }
    }

    val Elevator: ImageVector by lazy {
        vector("Elevator") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 3f); horizontalLineTo(5f); curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f); curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f); curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f); curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f); close()
                moveTo(8f, 10f); lineTo(10.5f, 7f); lineTo(13f, 10f); horizontalLineTo(8f); close()
                moveTo(10.5f, 17f); lineTo(8f, 14f); horizontalLineTo(13f); close()
                moveTo(15f, 7f); horizontalLineTo(17f); verticalLineTo(17f); horizontalLineTo(15f); close()
            }
        }
    }

    val WaterDrop: ImageVector by lazy {
        vector("WaterDrop") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2.5f)
                curveTo(12f, 2.5f, 6f, 9.5f, 6f, 14f)
                curveTo(6f, 17.31f, 8.69f, 20f, 12f, 20f)
                reflectiveCurveTo(18f, 17.31f, 18f, 14f)
                curveTo(18f, 9.5f, 12f, 2.5f, 12f, 2.5f); close()
            }
        }
    }

    val FireSafety: ImageVector by lazy {
        vector("FireSafety") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13.5f, 2f)
                curveTo(13.5f, 2f, 14.2f, 5.2f, 11.7f, 7.8f)
                curveTo(9.8f, 9.8f, 9f, 11.2f, 9f, 13f)
                curveTo(9f, 14.1f, 9.5f, 15.1f, 10.2f, 15.7f)
                curveTo(9.8f, 14.3f, 10.6f, 12.7f, 12.1f, 11.7f)
                curveTo(12.1f, 11.7f, 12.1f, 13.7f, 13.6f, 14.9f)
                curveTo(14.6f, 15.7f, 15f, 16.8f, 14.5f, 18f)
                curveTo(16.6f, 17.1f, 18f, 15f, 18f, 12.6f)
                curveTo(18f, 8.5f, 15.5f, 4.7f, 13.5f, 2f); close()
                moveTo(12f, 22f)
                curveTo(8.13f, 22f, 5f, 18.87f, 5f, 15f)
                curveTo(5f, 11.7f, 7.2f, 8.4f, 10.2f, 6.2f)
                curveTo(8.6f, 8.8f, 8f, 11f, 8f, 13f)
                curveTo(8f, 16.5f, 10.4f, 19.6f, 13.7f, 20.4f)
                curveTo(13.1f, 21.4f, 12.6f, 22f, 12f, 22f); close()
            }
        }
    }

    val Admin: ImageVector by lazy {
        vector("Admin") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 1f); lineTo(3f, 5f); verticalLineTo(11f)
                curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
                curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
                verticalLineTo(5f); lineTo(12f, 1f); close()
                moveTo(12f, 6f)
                curveTo(13.66f, 6f, 15f, 7.34f, 15f, 9f)
                reflectiveCurveTo(13.66f, 12f, 12f, 12f)
                reflectiveCurveTo(9f, 10.66f, 9f, 9f)
                reflectiveCurveTo(10.34f, 6f, 12f, 6f); close()
                moveTo(12f, 18.2f)
                curveTo(9.5f, 18.2f, 7.29f, 16.92f, 6f, 14.98f)
                curveTo(6.03f, 12.99f, 10f, 11.9f, 12f, 11.9f)
                curveTo(13.99f, 11.9f, 17.97f, 12.99f, 18f, 14.98f)
                curveTo(16.71f, 16.92f, 14.5f, 18.2f, 12f, 18.2f); close()
            }
        }
    }

    val People: ImageVector by lazy {
        vector("People") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 11f); curveTo(17.66f, 11f, 18.99f, 9.66f, 18.99f, 8f)
                reflectiveCurveTo(17.66f, 5f, 16f, 5f); reflectiveCurveTo(13f, 6.34f, 13f, 8f)
                reflectiveCurveTo(14.34f, 11f, 16f, 11f); close()
                moveTo(8f, 11f); curveTo(9.66f, 11f, 10.99f, 9.66f, 10.99f, 8f)
                reflectiveCurveTo(9.66f, 5f, 8f, 5f); reflectiveCurveTo(5f, 6.34f, 5f, 8f)
                reflectiveCurveTo(6.34f, 11f, 8f, 11f); close()
                moveTo(8f, 13f); curveTo(5.67f, 13f, 1f, 14.17f, 1f, 16.5f)
                verticalLineTo(19f); horizontalLineTo(15f); verticalLineTo(16.5f)
                curveTo(15f, 14.17f, 10.33f, 13f, 8f, 13f); close()
                moveTo(16f, 13f); curveTo(15.71f, 13f, 15.38f, 13.02f, 15.03f, 13.05f)
                curveTo(16.19f, 13.89f, 17f, 15.02f, 17f, 16.5f)
                verticalLineTo(19f); horizontalLineTo(23f); verticalLineTo(16.5f)
                curveTo(23f, 14.17f, 18.33f, 13f, 16f, 13f); close()
            }
        }
    }

    val Category: ImageVector by lazy {
        vector("Category") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f); lineTo(6.5f, 11f); horizontalLineTo(17.5f); close()
                moveTo(17.5f, 13f); curveTo(15.01f, 13f, 13f, 15.01f, 13f, 17.5f)
                reflectiveCurveTo(15.01f, 22f, 17.5f, 22f); reflectiveCurveTo(22f, 19.99f, 22f, 17.5f)
                reflectiveCurveTo(19.99f, 13f, 17.5f, 13f); close()
                moveTo(3f, 21.5f); horizontalLineTo(11f); verticalLineTo(13.5f); horizontalLineTo(3f); close()
            }
        }
    }

    val History: ImageVector by lazy {
        vector("History") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 3f); curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
                horizontalLineTo(1f); lineTo(4.89f, 15.89f); lineTo(4.96f, 16.03f); lineTo(9f, 12f)
                horizontalLineTo(6f); curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
                reflectiveCurveTo(20f, 8.13f, 20f, 12f); reflectiveCurveTo(16.87f, 19f, 13f, 19f)
                curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
                lineTo(6.64f, 18.36f); curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
                curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f); reflectiveCurveTo(17.97f, 3f, 13f, 3f); close()
                moveTo(12f, 8f); verticalLineTo(13f); lineTo(16.28f, 15.54f)
                lineTo(17f, 14.33f); lineTo(13.5f, 12.25f); verticalLineTo(8f); close()
            }
        }
    }

    val Backup: ImageVector by lazy {
        vector("Backup") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
                curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
                curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
                horizontalLineTo(19f)
                curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
                curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f); close()
                moveTo(14f, 13f); verticalLineTo(17f); horizontalLineTo(10f); verticalLineTo(13f)
                horizontalLineTo(7f); lineTo(12f, 8f); lineTo(17f, 13f); close()
            }
        }
    }

    val Camera: ImageVector by lazy {
        vector("Camera") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 2f); lineTo(7.17f, 4f); horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f); verticalLineTo(18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); verticalLineTo(6f)
                curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f); horizontalLineTo(16.83f)
                lineTo(15f, 2f); close()
                moveTo(12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                reflectiveCurveTo(9.24f, 7f, 12f, 7f)
                reflectiveCurveTo(17f, 9.24f, 17f, 12f)
                reflectiveCurveTo(14.76f, 17f, 12f, 17f); close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        vector("Lock") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18f, 8f); horizontalLineTo(17f); verticalLineTo(6f)
                curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                reflectiveCurveTo(7f, 3.24f, 7f, 6f); verticalLineTo(8f); horizontalLineTo(6f)
                curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(10f)
                curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
                moveTo(12f, 17f)
                curveTo(10.9f, 17f, 10f, 16.1f, 10f, 15f)
                reflectiveCurveTo(10.9f, 13f, 12f, 13f)
                reflectiveCurveTo(14f, 13.9f, 14f, 15f)
                reflectiveCurveTo(13.1f, 17f, 12f, 17f); close()
                moveTo(15.1f, 8f); horizontalLineTo(8.9f); verticalLineTo(6f)
                curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
                reflectiveCurveTo(15.1f, 4.29f, 15.1f, 6f); verticalLineTo(8f); close()
            }
        }
    }

    val Fingerprint: ImageVector by lazy {
        vector("Fingerprint") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 11f); verticalLineTo(15f)
                moveTo(8.5f, 16.5f); curveTo(8.5f, 13.5f, 8.5f, 11f, 12f, 11f)
                moveTo(15.5f, 15.5f); curveTo(15.5f, 12.2f, 14.3f, 8f, 12f, 8f)
                curveTo(9.2f, 8f, 6.5f, 10f, 6.5f, 13.8f)
                moveTo(18.5f, 13.5f); curveTo(18.5f, 8.5f, 15.5f, 5f, 12f, 5f)
                curveTo(8f, 5f, 4.5f, 8.2f, 4.5f, 13.2f)
                moveTo(12f, 19f); curveTo(13.8f, 19f, 15.8f, 18.1f, 16.5f, 16.8f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        vector("Edit") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 17.25f); verticalLineTo(21f); horizontalLineTo(6.75f)
                lineTo(17.81f, 9.94f); lineTo(14.06f, 6.19f); close()
                moveTo(20.71f, 7.04f)
                curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
                lineTo(18.37f, 3.29f)
                curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
                lineTo(15.13f, 5.12f); lineTo(18.88f, 8.87f); close()
            }
        }
    }

    val Phone: ImageVector by lazy {
        vector("Phone") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.62f, 10.79f)
                curveTo(8.06f, 13.62f, 10.38f, 15.93f, 13.21f, 17.38f)
                lineTo(15.41f, 15.18f)
                curveTo(15.68f, 14.91f, 16.08f, 14.82f, 16.43f, 14.94f)
                curveTo(17.55f, 15.31f, 18.76f, 15.51f, 20f, 15.51f)
                curveTo(20.55f, 15.51f, 21f, 15.96f, 21f, 16.51f)
                verticalLineTo(20f)
                curveTo(21f, 20.55f, 20.55f, 21f, 20f, 21f)
                curveTo(10.61f, 21f, 3f, 13.39f, 3f, 4f)
                curveTo(3f, 3.45f, 3.45f, 3f, 4f, 3f)
                horizontalLineTo(7.5f)
                curveTo(8.05f, 3f, 8.5f, 3.45f, 8.5f, 4f)
                curveTo(8.5f, 5.25f, 8.7f, 6.45f, 9.07f, 7.57f)
                curveTo(9.18f, 7.92f, 9.1f, 8.31f, 8.82f, 8.59f)
                lineTo(6.62f, 10.79f); close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        vector("Settings") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19.14f, 12.94f)
                curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
                curveTo(19.2f, 11.67f, 19.18f, 11.36f, 19.13f, 11.06f)
                lineTo(21.16f, 9.48f)
                curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.86f)
                lineTo(19.36f, 5.54f)
                curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
                lineTo(16.38f, 6.29f)
                curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
                lineTo(14.4f, 2.81f)
                curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
                horizontalLineTo(10.08f)
                curveTo(9.84f, 2.4f, 9.64f, 2.57f, 9.6f, 2.81f)
                lineTo(9.24f, 5.35f)
                curveTo(8.65f, 5.59f, 8.12f, 5.91f, 7.62f, 6.29f)
                lineTo(5.23f, 5.33f)
                curveTo(5.01f, 5.25f, 4.76f, 5.33f, 4.64f, 5.54f)
                lineTo(2.72f, 8.86f)
                curveTo(2.6f, 9.07f, 2.65f, 9.34f, 2.84f, 9.48f)
                lineTo(4.87f, 11.06f)
                curveTo(4.82f, 11.36f, 4.8f, 11.68f, 4.8f, 12f)
                curveTo(4.8f, 12.32f, 4.82f, 12.64f, 4.87f, 12.94f)
                lineTo(2.84f, 14.52f)
                curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.14f)
                lineTo(4.64f, 18.46f)
                curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
                lineTo(7.62f, 17.71f)
                curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
                lineTo(9.6f, 21.19f)
                curveTo(9.64f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
                horizontalLineTo(13.92f)
                curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.4f, 21.19f)
                lineTo(14.76f, 18.65f)
                curveTo(15.35f, 18.41f, 15.88f, 18.09f, 16.38f, 17.71f)
                lineTo(18.77f, 18.67f)
                curveTo(18.99f, 18.75f, 19.24f, 18.67f, 19.36f, 18.46f)
                lineTo(21.28f, 15.14f)
                curveTo(21.4f, 14.93f, 21.35f, 14.66f, 21.16f, 14.52f)
                lineTo(19.14f, 12.94f); close()
                moveTo(12f, 15.6f)
                curveTo(10.01f, 15.6f, 8.4f, 13.99f, 8.4f, 12f)
                curveTo(8.4f, 10.01f, 10.01f, 8.4f, 12f, 8.4f)
                curveTo(13.99f, 8.4f, 15.6f, 10.01f, 15.6f, 12f)
                curveTo(15.6f, 13.99f, 13.99f, 15.6f, 12f, 15.6f); close()
            }
        }
    }

    val Check: ImageVector by lazy {
        vector("Check") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 16.17f); lineTo(4.83f, 12f); lineTo(3.41f, 13.41f)
                lineTo(9f, 19f); lineTo(21f, 7f); lineTo(19.59f, 5.59f); close()
            }
        }
    }

    val Wallpaper: ImageVector by lazy {
        vector("Wallpaper") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 19f); verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); close()
                moveTo(8.5f, 13.5f); lineTo(11f, 16.51f); lineTo(14.5f, 12f); lineTo(19f, 18f)
                horizontalLineTo(5f); close()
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
