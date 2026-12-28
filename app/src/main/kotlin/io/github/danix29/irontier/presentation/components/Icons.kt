package io.github.danix29.irontier.presentation.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The few icons the app needs, drawn as 24 x 24 strokes. An icon library would weigh far more. */
object IronIcons {
    val Body = icon("Body", "M12,3 a2.2,2.2 0 1,0 0.01,0 M7,20 L9,13 L8,9.5 L16,9.5 L15,13 L17,20 M8,9.5 L5,14 M16,9.5 L19,14 M12,15 L12,16")
    val Train = icon("Train", "M9,12 L15,12 M8,6.5 L8,17.5 M16,6.5 L16,17.5 M4.5,9 L4.5,15 M19.5,9 L19.5,15")
    val Nutrition = icon("Nutrition", "M12,7.5 C9,5.5 5,7 5,12 C5,16.5 8,20.5 10,20.5 C11,20.5 11.3,20 12,20 C12.7,20 13,20.5 14,20.5 C16,20.5 19,16.5 19,12 C19,7 15,5.5 12,7.5 Z M12,7.5 C12,5.5 13,4 15,3.5")
    val Circle = icon("Circle", "M9,5 a3,3 0 1,0 0.01,0 M3.5,19 C3.5,15.5 6,13.5 9,13.5 C12,13.5 14.5,15.5 14.5,19 M16.5,6.5 a2.3,2.3 0 1,0 0.01,0 M17,13.5 C19.3,13.8 20.8,15.6 20.8,18")
    val Sync = icon("Sync", "M4.5,12 C4.5,7.9 7.9,4.5 12,4.5 C14.8,4.5 17.2,6 18.5,8.2 M19,4 L19,8.5 L14.5,8.5 M19.5,12 C19.5,16.1 16.1,19.5 12,19.5 C9.2,19.5 6.8,18 5.5,15.8 M5,20 L5,15.5 L9.5,15.5")
    val Settings = icon("Settings", "M4,7 L13,7 M18,7 L20,7 M4,17 L6,17 M11,17 L20,17 M15.5,4.5 a2.5,2.5 0 1,0 0.01,0 M8.5,14.5 a2.5,2.5 0 1,0 0.01,0")
    val Back = icon("Back", "M15,5 L8,12 L15,19")
    val Forward = icon("Forward", "M9,5 L16,12 L9,19")
    val Up = icon("Up", "M5,15 L12,8 L19,15")
    val Down = icon("Down", "M5,9 L12,16 L19,9")
    val Add = icon("Add", "M12,5 L12,19 M5,12 L19,12")
    val Remove = icon("Remove", "M5,12 L19,12")
    val Close = icon("Close", "M6,6 L18,18 M18,6 L6,18")
    val Check = icon("Check", "M5,12.5 L10,17.5 L19,7")
    val Undo = icon("Undo", "M8,5 L4,9 L8,13 M4,9 L14,9 C17.5,9 20,11.5 20,14.5 C20,17.5 17.5,19.5 14.5,19.5 L10,19.5")
    val FlipCamera = icon("FlipCamera", "M4,11 C4.5,7 8,4.5 12,4.5 C15,4.5 17.5,6 19,8.5 M19,4 L19,8.5 L14.5,8.5 M20,13 C19.5,17 16,19.5 12,19.5 C9,19.5 6.5,18 5,15.5 M5,20 L5,15.5 L9.5,15.5")

    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}
