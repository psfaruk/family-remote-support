package com.family.remote.support.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp custom Material-style vector icons tailored to the reference screens,
 * avoiding bloated icon-extended dependencies while keeping APK size tiny.
 */
object AppIcons {

    val ShieldCheck: ImageVector by lazy {
        icon("ShieldCheck") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                lineTo(4f, 5.5f)
                verticalLineTo(11.1f)
                curveTo(4f, 16.4f, 7.4f, 21.2f, 12f, 22.5f)
                curveTo(16.6f, 21.2f, 20f, 16.4f, 20f, 11.1f)
                verticalLineTo(5.5f)
                lineTo(12f, 2f)
                close()
                moveTo(10.6f, 16.2f)
                lineTo(7.1f, 12.7f)
                lineTo(8.5f, 11.3f)
                lineTo(10.6f, 13.4f)
                lineTo(15.5f, 8.5f)
                lineTo(16.9f, 9.9f)
                lineTo(10.6f, 16.2f)
                close()
            }
        }
    }

    val FamilyGroup: ImageVector by lazy {
        icon("FamilyGroup") {
            path(fill = SolidColor(Color.Black)) {
                // Primary person
                moveTo(9.5f, 11.5f)
                curveTo(11.43f, 11.5f, 13f, 9.93f, 13f, 8f)
                curveTo(13f, 6.07f, 11.43f, 4.5f, 9.5f, 4.5f)
                curveTo(7.57f, 4.5f, 6f, 6.07f, 6f, 8f)
                curveTo(6f, 9.93f, 7.57f, 11.5f, 9.5f, 11.5f)
                close()
                moveTo(9.5f, 13.5f)
                curveTo(6.67f, 13.5f, 2.5f, 14.92f, 2.5f, 17.75f)
                verticalLineTo(19.5f)
                horizontalLineTo(16.5f)
                verticalLineTo(17.75f)
                curveTo(16.5f, 14.92f, 12.33f, 13.5f, 9.5f, 13.5f)
                close()
                // Secondary person
                moveTo(16.5f, 11.5f)
                curveTo(17.88f, 11.5f, 19f, 10.38f, 19f, 9f)
                curveTo(19f, 7.62f, 17.88f, 6.5f, 16.5f, 6.5f)
                curveTo(15.12f, 6.5f, 14f, 7.62f, 14f, 9f)
                curveTo(14f, 10.38f, 15.12f, 11.5f, 16.5f, 11.5f)
                close()
                moveTo(17.2f, 13.7f)
                curveTo(18.6f, 14.3f, 21.5f, 15.4f, 21.5f, 17.75f)
                verticalLineTo(19.5f)
                horizontalLineTo(18.2f)
                verticalLineTo(17.6f)
                curveTo(18.2f, 16.1f, 17.7f, 14.7f, 17.2f, 13.7f)
                close()
            }
        }
    }

    val Headset: ImageVector by lazy {
        icon("Headset") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                verticalLineTo(16.5f)
                curveTo(3f, 17.88f, 4.12f, 19f, 5.5f, 19f)
                horizontalLineTo(8f)
                verticalLineTo(12.5f)
                horizontalLineTo(5f)
                verticalLineTo(12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
                verticalLineTo(12.5f)
                horizontalLineTo(16f)
                verticalLineTo(19f)
                horizontalLineTo(17f)
                verticalLineTo(20f)
                horizontalLineTo(12f)
                verticalLineTo(22f)
                horizontalLineTo(18f)
                curveTo(19.66f, 22f, 21f, 20.66f, 21f, 19f)
                verticalLineTo(12f)
                curveTo(21f, 7.03f, 16.97f, 3f, 12f, 3f)
                close()
            }
        }
    }

    val QrScan: ImageVector by lazy {
        icon("QrScan") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8f); verticalLineTo(5.5f); curveTo(4f, 4.67f, 4.67f, 4f, 5.5f, 4f); horizontalLineTo(8f)
                moveTo(16f, 4f); horizontalLineTo(18.5f); curveTo(19.33f, 4f, 20f, 4.67f, 20f, 5.5f); verticalLineTo(8f)
                moveTo(4f, 16f); verticalLineTo(18.5f); curveTo(4f, 19.33f, 4.67f, 20f, 5.5f, 20f); horizontalLineTo(8f)
                moveTo(16f, 20f); horizontalLineTo(18.5f); curveTo(19.33f, 20f, 20f, 19.33f, 20f, 18.5f); verticalLineTo(16f)
                moveTo(7f, 12f); horizontalLineTo(17f)
            }
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("Keyboard") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 5f)
                horizontalLineTo(4f)
                curveTo(2.9f, 5f, 2f, 5.9f, 2f, 7f)
                verticalLineTo(17f)
                curveTo(2f, 18.1f, 2.9f, 19f, 4f, 19f)
                horizontalLineTo(20f)
                curveTo(21.1f, 19f, 22f, 18.1f, 22f, 17f)
                verticalLineTo(7f)
                curveTo(22f, 5.9f, 21.1f, 5f, 20f, 5f)
                close()
                moveTo(11f, 8f); horizontalLineTo(13f); verticalLineTo(10f); horizontalLineTo(11f); close()
                moveTo(11f, 11f); horizontalLineTo(13f); verticalLineTo(13f); horizontalLineTo(11f); close()
                moveTo(8f, 8f); horizontalLineTo(10f); verticalLineTo(10f); horizontalLineTo(8f); close()
                moveTo(8f, 11f); horizontalLineTo(10f); verticalLineTo(13f); horizontalLineTo(8f); close()
                moveTo(5f, 8f); horizontalLineTo(7f); verticalLineTo(10f); horizontalLineTo(5f); close()
                moveTo(5f, 11f); horizontalLineTo(7f); verticalLineTo(13f); horizontalLineTo(5f); close()
                moveTo(8f, 14f); horizontalLineTo(16f); verticalLineTo(16f); horizontalLineTo(8f); close()
                moveTo(14f, 11f); horizontalLineTo(16f); verticalLineTo(13f); horizontalLineTo(14f); close()
                moveTo(14f, 8f); horizontalLineTo(16f); verticalLineTo(10f); horizontalLineTo(14f); close()
                moveTo(17f, 11f); horizontalLineTo(19f); verticalLineTo(13f); horizontalLineTo(17f); close()
                moveTo(17f, 8f); horizontalLineTo(19f); verticalLineTo(10f); horizontalLineTo(17f); close()
            }
        }
    }

    val Camera: ImageVector by lazy {
        icon("Camera") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 3f)
                lineTo(7.17f, 5f)
                horizontalLineTo(4f)
                curveTo(2.9f, 5f, 2f, 5.9f, 2f, 7f)
                verticalLineTo(19f)
                curveTo(2f, 20.1f, 2.9f, 21f, 4f, 21f)
                horizontalLineTo(20f)
                curveTo(21.1f, 21f, 22f, 20.1f, 22f, 19f)
                verticalLineTo(7f)
                curveTo(22f, 5.9f, 21.1f, 5f, 20f, 5f)
                horizontalLineTo(16.83f)
                lineTo(15f, 3f)
                horizontalLineTo(9f)
                close()
                moveTo(12f, 18f)
                curveTo(9.24f, 18f, 7f, 15.76f, 7f, 13f)
                curveTo(7f, 10.24f, 9.24f, 8f, 12f, 8f)
                curveTo(14.76f, 8f, 17f, 10.24f, 17f, 13f)
                curveTo(17f, 15.76f, 14.76f, 18f, 12f, 18f)
                close()
            }
        }
    }

    val Accessibility: ImageVector by lazy {
        icon("Accessibility") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(13.1f, 2f, 14f, 2.9f, 14f, 4f)
                curveTo(14f, 5.1f, 13.1f, 6f, 12f, 6f)
                curveTo(10.9f, 6f, 10f, 5.1f, 10f, 4f)
                curveTo(10f, 2.9f, 10.9f, 2f, 12f, 2f)
                close()
                moveTo(20f, 9f)
                horizontalLineTo(15f)
                verticalLineTo(21f)
                horizontalLineTo(13f)
                verticalLineTo(15f)
                horizontalLineTo(11f)
                verticalLineTo(21f)
                horizontalLineTo(9f)
                verticalLineTo(9f)
                horizontalLineTo(4f)
                verticalLineTo(7f)
                horizontalLineTo(20f)
                verticalLineTo(9f)
                close()
            }
        }
    }

    val Globe: ImageVector by lazy {
        icon("Globe") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Outer circle
                moveTo(12f, 2.5f)
                curveTo(17.25f, 2.5f, 21.5f, 6.75f, 21.5f, 12f)
                curveTo(21.5f, 17.25f, 17.25f, 21.5f, 12f, 21.5f)
                curveTo(6.75f, 21.5f, 2.5f, 17.25f, 2.5f, 12f)
                curveTo(2.5f, 6.75f, 6.75f, 2.5f, 12f, 2.5f)
                close()
                moveTo(2.8f, 12f); horizontalLineTo(21.2f)
                moveTo(12f, 2.5f); curveTo(14.5f, 5.5f, 15.5f, 8.8f, 15.5f, 12f); curveTo(15.5f, 15.2f, 14.5f, 18.5f, 12f, 21.5f)
                moveTo(12f, 2.5f); curveTo(9.5f, 5.5f, 8.5f, 8.8f, 8.5f, 12f); curveTo(8.5f, 15.2f, 9.5f, 18.5f, 12f, 21.5f)
            }
        }
    }

    val Palette: ImageVector by lazy {
        icon("Palette") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 6.8f, 3f, 11.5f)
                curveTo(3f, 14.5f, 5.2f, 16.5f, 7.5f, 16.5f)
                horizontalLineTo(9.2f)
                curveTo(9.9f, 16.5f, 10.4f, 17.1f, 10.3f, 17.8f)
                curveTo(10.1f, 19.3f, 11.3f, 20.5f, 12.8f, 20.5f)
                curveTo(17.4f, 20.5f, 21f, 16.8f, 21f, 12.1f)
                curveTo(21f, 7.05f, 16.97f, 3f, 12f, 3f)
                close()
                moveTo(7.5f, 11.5f); curveTo(6.67f, 11.5f, 6f, 10.83f, 6f, 10f); curveTo(6f, 9.17f, 6.67f, 8.5f, 7.5f, 8.5f); curveTo(8.33f, 8.5f, 9f, 9.17f, 9f, 10f); curveTo(9f, 10.83f, 8.33f, 11.5f, 7.5f, 11.5f); close()
                moveTo(10.5f, 7.5f); curveTo(9.67f, 7.5f, 9f, 6.83f, 9f, 6f); curveTo(9f, 5.17f, 9.67f, 4.5f, 10.5f, 4.5f); curveTo(11.33f, 4.5f, 12f, 5.17f, 12f, 6f); curveTo(12f, 6.83f, 11.33f, 7.5f, 10.5f, 7.5f); close()
                moveTo(15.5f, 8.5f); curveTo(14.67f, 8.5f, 14f, 7.83f, 14f, 7f); curveTo(14f, 6.17f, 14.67f, 5.5f, 15.5f, 5.5f); curveTo(16.33f, 5.5f, 17f, 6.17f, 17f, 7f); curveTo(17f, 7.83f, 16.33f, 8.5f, 15.5f, 8.5f); close()
            }
        }
    }

    val HelpCircle: ImageVector by lazy {
        icon("HelpCircle") {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
                curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
                close()
                moveTo(13f, 19f); horizontalLineTo(11f); verticalLineTo(17f); horizontalLineTo(13f); verticalLineTo(19f); close()
                moveTo(15.07f, 11.25f)
                lineTo(14.17f, 12.17f)
                curveTo(13.45f, 12.9f, 13f, 13.5f, 13f, 15f)
                horizontalLineTo(11f)
                verticalLineTo(14.5f)
                curveTo(11f, 13.4f, 11.45f, 12.4f, 12.17f, 11.67f)
                lineTo(13.41f, 10.41f)
                curveTo(13.78f, 10.05f, 14f, 9.55f, 14f, 9f)
                curveTo(14f, 7.9f, 13.1f, 7f, 12f, 7f)
                curveTo(10.9f, 7f, 10f, 7.9f, 10f, 9f)
                horizontalLineTo(8f)
                curveTo(8f, 6.79f, 9.79f, 5f, 12f, 5f)
                curveTo(14.21f, 5f, 16f, 6.79f, 16f, 9f)
                curveTo(16f, 9.88f, 15.64f, 10.68f, 15.07f, 11.25f)
                close()
            }
        }
    }

    val Logout: ImageVector by lazy {
        icon("Logout") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10f, 17f); lineTo(15f, 12f); lineTo(10f, 7f)
                moveTo(15f, 12f); horizontalLineTo(3f)
                moveTo(15f, 4f); horizontalLineTo(19f); curveTo(20.1f, 4f, 21f, 4.9f, 21f, 6f); verticalLineTo(18f); curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f); horizontalLineTo(15f)
            }
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 12f)
                curveTo(3.5f, 16.69f, 7.31f, 20.5f, 12f, 20.5f)
                curveTo(16.69f, 20.5f, 20.5f, 16.69f, 20.5f, 12f)
                curveTo(20.5f, 7.31f, 16.69f, 3.5f, 12f, 3.5f)
                curveTo(8.7f, 3.5f, 5.8f, 5.4f, 4.4f, 8.2f)
                moveTo(3.5f, 4.5f); verticalLineTo(8.5f); horizontalLineTo(7.5f)
                moveTo(12f, 7.5f); verticalLineTo(12.2f); lineTo(15.2f, 14f)
            }
        }
    }

    val Crosshair: ImageVector by lazy {
        icon("Crosshair") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 5f)
                curveTo(15.87f, 5f, 19f, 8.13f, 19f, 12f)
                curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
                curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                close()
                moveTo(12f, 2f); verticalLineTo(5f)
                moveTo(12f, 19f); verticalLineTo(22f)
                moveTo(2f, 12f); horizontalLineTo(5f)
                moveTo(19f, 12f); horizontalLineTo(22f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 9.5f)
                curveTo(13.38f, 9.5f, 14.5f, 10.62f, 14.5f, 12f)
                curveTo(14.5f, 13.38f, 13.38f, 14.5f, 12f, 14.5f)
                curveTo(10.62f, 14.5f, 9.5f, 13.38f, 9.5f, 12f)
                curveTo(9.5f, 10.62f, 10.62f, 9.5f, 12f, 9.5f)
                close()
            }
        }
    }

    val Smartphone: ImageVector by lazy {
        icon("Smartphone") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 3f); horizontalLineTo(17f)
                curveTo(18.1f, 3f, 19f, 3.9f, 19f, 5f)
                verticalLineTo(19f)
                curveTo(19f, 20.1f, 18.1f, 21f, 17f, 21f)
                horizontalLineTo(7f)
                curveTo(5.9f, 21f, 5f, 20.1f, 5f, 19f)
                verticalLineTo(5f)
                curveTo(5f, 3.9f, 5.9f, 3f, 7f, 3f)
                close()
                moveTo(10.5f, 18f); horizontalLineTo(13.5f)
            }
        }
    }

    val BatteryBolt: ImageVector by lazy {
        icon("BatteryBolt") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 2f)
                lineTo(4f, 14f)
                horizontalLineTo(11f)
                lineTo(10f, 22f)
                lineTo(20f, 10f)
                horizontalLineTo(13f)
                lineTo(13f, 2f)
                close()
            }
        }
    }

    val FamilyHouseEmblem: ImageVector by lazy {
        icon("FamilyHouseEmblem") {
            path(fill = SolidColor(Color.Black)) {
                // Roof & house outline
                moveTo(12f, 2.5f)
                lineTo(2.5f, 10f)
                horizontalLineTo(5f)
                verticalLineTo(20f)
                horizontalLineTo(8f)
                verticalLineTo(11.5f)
                lineTo(12f, 8.2f)
                lineTo(16f, 11.5f)
                verticalLineTo(20f)
                horizontalLineTo(19f)
                verticalLineTo(10f)
                horizontalLineTo(21.5f)
                lineTo(12f, 2.5f)
                close()
                // Center figure
                moveTo(12f, 10.2f)
                curveTo(12.83f, 10.2f, 13.5f, 10.87f, 13.5f, 11.7f)
                curveTo(13.5f, 12.53f, 12.83f, 13.2f, 12f, 13.2f)
                curveTo(11.17f, 13.2f, 10.5f, 12.53f, 10.5f, 11.7f)
                curveTo(10.5f, 10.87f, 11.17f, 10.2f, 12f, 10.2f)
                close()
                moveTo(10f, 14.2f)
                horizontalLineTo(14f)
                verticalLineTo(20f)
                horizontalLineTo(10f)
                close()
            }
        }
    }

    val BellRing: ImageVector by lazy {
        icon("BellRing") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 22f)
                curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
                horizontalLineTo(10f)
                curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
                close()
                moveTo(18f, 16f)
                verticalLineTo(11f)
                curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
                verticalLineTo(4f)
                curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
                curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
                verticalLineTo(4.68f)
                curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f)
                verticalLineTo(16f)
                lineTo(4f, 18f)
                verticalLineTo(19f)
                horizontalLineTo(20f)
                verticalLineTo(18f)
                lineTo(18f, 16f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5.6f, 4.6f)
                curveTo(4.1f, 5.9f, 3.1f, 7.7f, 2.8f, 9.8f)
                moveTo(18.4f, 4.6f)
                curveTo(19.9f, 5.9f, 20.9f, 7.7f, 21.2f, 9.8f)
            }
        }
    }

    private inline fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()
}
