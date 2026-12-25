package de.amon.trainsammler.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Schlankes, eigenständiges Vektor-Icon-Set (24×24 dp) für Navigation und Designsystem.
 * Vermeidet bewusst die schwere Abhängigkeit `material-icons-extended`.
 */
object TrainSammlerIcons {

    val Spotting: ImageVector by lazy {
        vectorIcon("Spotting") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 2f)
                lineTo(4.5f, 13.5f)
                horizontalLineTo(11f)
                lineTo(10f, 22f)
                lineTo(19.5f, 10.5f)
                horizontalLineTo(13f)
                close()
            }
        }
    }

    val TrainDex: ImageVector by lazy {
        vectorIcon("TrainDex") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Karosserie
                moveTo(6f, 15.5f)
                verticalLineTo(7f)
                curveTo(6f, 4.8f, 8.2f, 3.5f, 12f, 3.5f)
                reflectiveCurveTo(18f, 4.8f, 18f, 7f)
                verticalLineTo(15.5f)
                curveTo(18f, 17f, 16.8f, 18f, 15.3f, 18f)
                horizontalLineTo(8.7f)
                curveTo(7.2f, 18f, 6f, 17f, 6f, 15.5f)
                close()
                // Frontscheibe
                moveTo(6.5f, 10.5f)
                horizontalLineTo(17.5f)
                // Scheinwerfer
                moveTo(9f, 14.5f)
                horizontalLineTo(9.4f)
                moveTo(14.6f, 14.5f)
                horizontalLineTo(15f)
                // Schienen / Gleisfüße
                moveTo(8.5f, 18f)
                lineTo(6.5f, 21f)
                moveTo(15.5f, 18f)
                lineTo(17.5f, 21f)
                moveTo(7.5f, 19.7f)
                horizontalLineTo(16.5f)
            }
        }
    }

    val Bingo: ImageVector by lazy {
        vectorIcon("Bingo") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 4f)
                horizontalLineTo(19f)
                curveTo(19.6f, 4f, 20f, 4.4f, 20f, 5f)
                verticalLineTo(19f)
                curveTo(20f, 19.6f, 19.6f, 20f, 19f, 20f)
                horizontalLineTo(5f)
                curveTo(4.4f, 20f, 4f, 19.6f, 4f, 19f)
                verticalLineTo(5f)
                curveTo(4f, 4.4f, 4.4f, 4f, 5f, 4f)
                close()
                moveTo(9.3f, 4f)
                verticalLineTo(20f)
                moveTo(14.7f, 4f)
                verticalLineTo(20f)
                moveTo(4f, 9.3f)
                horizontalLineTo(20f)
                moveTo(4f, 14.7f)
                horizontalLineTo(20f)
            }
        }
    }

    val Logbook: ImageVector by lazy {
        vectorIcon("Logbook") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Kreisbogen mit Pfeilspitze
                moveTo(4.5f, 12f)
                curveTo(4.5f, 7.86f, 7.86f, 4.5f, 12f, 4.5f)
                curveTo(16.14f, 4.5f, 19.5f, 7.86f, 19.5f, 12f)
                curveTo(19.5f, 16.14f, 16.14f, 19.5f, 12f, 19.5f)
                curveTo(9.3f, 19.5f, 6.95f, 18.08f, 5.62f, 15.95f)
                moveTo(4.5f, 8f)
                verticalLineTo(12f)
                horizontalLineTo(8.5f)
                // Zeiger
                moveTo(12f, 8f)
                verticalLineTo(12.2f)
                lineTo(14.8f, 13.8f)
            }
        }
    }

    val Statistics: ImageVector by lazy {
        vectorIcon("Statistics") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 19.5f)
                horizontalLineTo(20f)
                moveTo(7.5f, 16.5f)
                verticalLineTo(11f)
                moveTo(12f, 16.5f)
                verticalLineTo(6f)
                moveTo(16.5f, 16.5f)
                verticalLineTo(13f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        vectorIcon("Settings") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 15f)
                curveTo(13.66f, 15f, 15f, 13.66f, 15f, 12f)
                reflectiveCurveTo(13.66f, 9f, 12f, 9f)
                reflectiveCurveTo(9f, 10.34f, 9f, 12f)
                reflectiveCurveTo(10.34f, 15f, 12f, 15f)
                close()
                moveTo(19.4f, 15f)
                lineTo(21f, 16.2f)
                lineTo(19.2f, 19.2f)
                lineTo(17.3f, 18.4f)
                lineTo(15.6f, 19.4f)
                lineTo(15.2f, 21.4f)
                horizontalLineTo(11.6f)
                lineTo(11.2f, 19.4f)
                lineTo(9.5f, 18.4f)
                lineTo(7.6f, 19.2f)
                lineTo(5.8f, 16.2f)
                lineTo(7.4f, 15f)
                verticalLineTo(13f)
                lineTo(5.8f, 11.8f)
                lineTo(7.6f, 8.8f)
                lineTo(9.5f, 9.6f)
                lineTo(11.2f, 8.6f)
                lineTo(11.6f, 6.6f)
                horizontalLineTo(15.2f)
                lineTo(15.6f, 8.6f)
                lineTo(17.3f, 9.6f)
                lineTo(19.2f, 8.8f)
                lineTo(21f, 11.8f)
                lineTo(19.4f, 13f)
                close()
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        vectorIcon("ArrowBack") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
        }
    }

    val Crown: ImageVector by lazy {
        vectorIcon("Crown") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 17f)
                lineTo(4.5f, 7f)
                lineTo(9.5f, 11.5f)
                lineTo(12f, 5.5f)
                lineTo(14.5f, 11.5f)
                lineTo(19.5f, 7f)
                lineTo(21f, 17f)
                close()
                moveTo(4f, 18.5f)
                horizontalLineTo(20f)
                verticalLineTo(20f)
                horizontalLineTo(4f)
                close()
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        vectorIcon("Sparkles") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                lineTo(13.9f, 9.1f)
                lineTo(20f, 11f)
                lineTo(13.9f, 12.9f)
                lineTo(12f, 19f)
                lineTo(10.1f, 12.9f)
                lineTo(4f, 11f)
                lineTo(10.1f, 9.1f)
                close()
            }
        }
    }

    val Shield: ImageVector by lazy {
        vectorIcon("Shield") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                lineTo(19f, 6f)
                verticalLineTo(11.5f)
                curveTo(19f, 16.1f, 16f, 19.7f, 12f, 21f)
                curveTo(8f, 19.7f, 5f, 16.1f, 5f, 11.5f)
                verticalLineTo(6f)
                close()
            }
        }
    }

    val CircleDot: ImageVector by lazy {
        vectorIcon("CircleDot") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 6f)
                curveTo(15.31f, 6f, 18f, 8.69f, 18f, 12f)
                reflectiveCurveTo(15.31f, 18f, 12f, 18f)
                reflectiveCurveTo(6f, 15.31f, 6f, 12f)
                reflectiveCurveTo(8.69f, 6f, 12f, 6f)
                close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        vectorIcon("Lock") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 11f)
                horizontalLineTo(17.5f)
                curveTo(18.3f, 11f, 19f, 11.7f, 19f, 12.5f)
                verticalLineTo(19f)
                curveTo(19f, 19.8f, 18.3f, 20.5f, 17.5f, 20.5f)
                horizontalLineTo(6.5f)
                curveTo(5.7f, 20.5f, 5f, 19.8f, 5f, 19f)
                verticalLineTo(12.5f)
                curveTo(5f, 11.7f, 5.7f, 11f, 6.5f, 11f)
                close()
                moveTo(8.5f, 11f)
                verticalLineTo(8f)
                curveTo(8.5f, 6.07f, 10.07f, 4.5f, 12f, 4.5f)
                reflectiveCurveTo(15.5f, 6.07f, 15.5f, 8f)
                verticalLineTo(11f)
            }
        }
    }

    val Info: ImageVector by lazy {
        vectorIcon("Info") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4f)
                curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
                reflectiveCurveTo(16.42f, 20f, 12f, 20f)
                reflectiveCurveTo(4f, 16.42f, 4f, 12f)
                reflectiveCurveTo(7.58f, 4f, 12f, 4f)
                close()
                moveTo(12f, 11f)
                verticalLineTo(16f)
                moveTo(12f, 8f)
                horizontalLineTo(12.02f)
            }
        }
    }

    private fun vectorIcon(
        name: String,
        build: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(build).build()
}
