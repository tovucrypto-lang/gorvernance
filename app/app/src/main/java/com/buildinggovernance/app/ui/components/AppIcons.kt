package com.buildinggovernance.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons

/**
 * Legacy AppIcons facade backed 1:1 by the Basil / Iconicool 24dp Design System icon set (`BqtIcons`)
 * plus matching 1.5dp rounded stroke utility icons for uniform visual consistency across all screens.
 */
object AppIcons {
    val Home: ImageVector get() = BqtIcons.Home.line
    val Building: ImageVector get() = BqtIcons.Building.line
    val Finance: ImageVector get() = BqtIcons.Finance.line
    val Operations: ImageVector get() = BqtIcons.Operations.line
    val Admin: ImageVector get() = BqtIcons.AdminShield.line

    val Add: ImageVector get() = BqtIcons.PlusCircle.line
    val Back: ImageVector get() = BqtIcons.ArrowBack.line
    val Bolt: ImageVector get() = BqtIcons.Electrical.line
    val Bell: ImageVector get() = BqtIcons.Bell.line
    val Alert: ImageVector get() = BqtIcons.Alert.line
    val Task: ImageVector get() = BqtIcons.Task.line
    val Search: ImageVector get() = BqtIcons.Search.line
    val Filter: ImageVector get() = BqtIcons.Filter.line
    val Close: ImageVector get() = BqtIcons.Close.line
    val ChevronRight: ImageVector get() = BqtIcons.ChevronRight.line
    val Document: ImageVector get() = BqtIcons.Document.line
    val Calendar: ImageVector get() = BqtIcons.Calendar.line
    val SystemChip: ImageVector get() = BqtIcons.Operations.line
    val Elevator: ImageVector get() = BqtIcons.Elevator.line
    val WaterDrop: ImageVector get() = BqtIcons.WaterSupply.line
    val FireSafety: ImageVector get() = BqtIcons.FireSafety.line
    val People: ImageVector get() = BqtIcons.People.line
    val Camera: ImageVector get() = BqtIcons.CameraSecurity.line
    val Lock: ImageVector get() = BqtIcons.Lock.line
    val Edit: ImageVector get() = BqtIcons.Edit.line
    val Delete: ImageVector get() = BqtIcons.Delete.line
    val Settings: ImageVector get() = BqtIcons.Operations.line
    val CheckCircle: ImageVector get() = BqtIcons.CheckCircle.line
    val Wallpaper: ImageVector get() = BqtIcons.Image.line

    val More: ImageVector by lazy {
        basilStrokeVector(
            "More",
            "M 4.5 7 H 19.5",
            "M 4.5 12 H 19.5",
            "M 4.5 17 H 19.5",
        )
    }

    val Refresh: ImageVector by lazy {
        basilStrokeVector(
            "Refresh",
            "M 19.5 12 A 7.5 7.5 0 1 1 17.2 6.6",
            "M 19.5 4.2 V 8.2 H 15.5",
        )
    }

    val Export: ImageVector by lazy {
        basilStrokeVector(
            "Export",
            "M 12 4.2 V 14.8",
            "M 8.2 11.2 L 12 15.0 L 15.8 11.2",
            "M 4.8 15.8 V 17.4 Q 4.8 19.6 7 19.6 H 17 Q 19.2 19.6 19.2 17.4 V 15.8",
        )
    }

    val Category: ImageVector by lazy {
        basilStrokeVector(
            "Category",
            "M 5.5 4 H 8.5 Q 10 4 10 5.5 V 8.5 Q 10 10 8.5 10 H 5.5 Q 4 10 4 8.5 V 5.5 Q 4 4 5.5 4 Z",
            "M 15.5 4 H 18.5 Q 20 4 20 5.5 V 8.5 Q 20 10 18.5 10 H 15.5 Q 14 10 14 8.5 V 5.5 Q 14 4 15.5 4 Z",
            "M 5.5 14 H 8.5 Q 10 14 10 15.5 V 18.5 Q 10 20 8.5 20 H 5.5 Q 4 20 4 18.5 V 15.5 Q 4 14 5.5 14 Z",
            "M 17 13.8 A 3.2 3.2 0 1 0 17 20.2 A 3.2 3.2 0 1 0 17 13.8 Z",
        )
    }

    val History: ImageVector by lazy {
        basilStrokeVector(
            "History",
            "M 4.5 11.8 A 7.8 7.8 0 1 1 6.7 17.5",
            "M 4 7.8 V 11.8 H 8",
            "M 12.2 8.2 V 12.4 L 15.4 14.4",
        )
    }

    val Backup: ImageVector by lazy {
        basilStrokeVector(
            "Backup",
            "M 7.2 18.5 H 17.4 A 3.8 3.8 0 0 0 18.4 11.1 A 5.6 5.6 0 0 0 7.7 9.6 A 4.4 4.4 0 0 0 7.2 18.5 Z",
            "M 12 16.2 V 11.2 M 9.5 13.5 L 12 11.0 L 14.5 13.5",
        )
    }

    val Fingerprint: ImageVector by lazy {
        basilStrokeVector(
            "Fingerprint",
            "M 12 11 V 15",
            "M 8.5 16.5 C 8.5 13.5 8.5 11 12 11",
            "M 15.5 15.5 C 15.5 12.2 14.3 8 12 8 C 9.2 8 6.5 10 6.5 13.8",
            "M 18.5 13.5 C 18.5 8.5 15.5 5 12 5 C 8 5 4.5 8.2 4.5 13.2",
            "M 12 19 C 13.8 19 15.8 18.1 16.5 16.8",
        )
    }

    val Phone: ImageVector by lazy {
        basilStrokeVector(
            "Phone",
            "M 6.5 4.2 H 8.9 Q 9.9 4.2 10.2 5.2 L 10.9 7.6 Q 11.1 8.5 10.4 9.1 L 9.1 10.2 C 10.3 12.3 11.7 13.7 13.8 14.9 L 14.9 13.6 Q 15.5 12.9 16.4 13.1 L 18.8 13.8 Q 19.8 14.1 19.8 15.1 V 17.5 Q 19.8 19.6 17.6 19.6 C 10.4 19.4 4.6 13.6 4.4 6.4 Q 4.4 4.2 6.5 4.2 Z",
        )
    }

    val Check: ImageVector by lazy {
        basilStrokeVector(
            "Check",
            "M 5.5 12.5 L 10 17 L 18.5 7.5",
        )
    }

    val Visibility: ImageVector by lazy {
        basilStrokeVector(
            "Visibility",
            "M 2.5 12 C 4.8 7.5 8.1 5.5 12 5.5 C 15.9 5.5 19.2 7.5 21.5 12 C 19.2 16.5 15.9 18.5 12 18.5 C 8.1 18.5 4.8 16.5 2.5 12 Z",
            "M 9 12 A 3 3 0 1 0 15 12 A 3 3 0 1 0 9 12 Z",
        )
    }

    val VisibilityOff: ImageVector by lazy {
        basilStrokeVector(
            "VisibilityOff",
            "M 4 4 L 20 20",
            "M 9.9 5.8 C 10.6 5.6 11.3 5.5 12 5.5 C 15.9 5.5 19.2 7.5 21.5 12 C 20.6 13.7 19.5 15.1 18.2 16.1",
            "M 15.4 17.8 C 14.3 18.2 13.2 18.5 12 18.5 C 8.1 18.5 4.8 16.5 2.5 12 C 3.7 9.7 5.3 7.9 7.2 6.8",
            "M 10.2 10.2 A 2.6 2.6 0 0 0 13.8 13.8",
        )
    }

    private fun basilStrokeVector(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { data ->
                addPath(
                    pathData = addPathNodes(data),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.5f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
