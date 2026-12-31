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

    val Search: ImageVector by lazy {
        vectorIcon("Search") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11f, 4.5f)
                curveTo(14.59f, 4.5f, 17.5f, 7.41f, 17.5f, 11f)
                reflectiveCurveTo(14.59f, 17.5f, 11f, 17.5f)
                reflectiveCurveTo(4.5f, 14.59f, 4.5f, 11f)
                reflectiveCurveTo(7.41f, 4.5f, 11f, 4.5f)
                close()
                moveTo(15.8f, 15.8f)
                lineTo(20f, 20f)
            }
        }
    }

    val Sort: ImageVector by lazy {
        vectorIcon("Sort") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Obere Linie + Regler
                moveTo(4f, 7f)
                horizontalLineTo(13f)
                moveTo(17f, 7f)
                horizontalLineTo(20f)
                moveTo(15f, 5f)
                curveTo(16.1f, 5f, 17f, 5.9f, 17f, 7f)
                reflectiveCurveTo(16.1f, 9f, 15f, 9f)
                reflectiveCurveTo(13f, 8.1f, 13f, 7f)
                reflectiveCurveTo(13.9f, 5f, 15f, 5f)
                close()
                // Mittlere Linie + Regler
                moveTo(4f, 12f)
                horizontalLineTo(7f)
                moveTo(11f, 12f)
                horizontalLineTo(20f)
                moveTo(9f, 10f)
                curveTo(10.1f, 10f, 11f, 10.9f, 11f, 12f)
                reflectiveCurveTo(10.1f, 14f, 9f, 14f)
                reflectiveCurveTo(7f, 13.1f, 7f, 12f)
                reflectiveCurveTo(7.9f, 10f, 9f, 10f)
                close()
                // Untere Linie + Regler
                moveTo(4f, 17f)
                horizontalLineTo(14f)
                moveTo(18f, 17f)
                horizontalLineTo(20f)
                moveTo(16f, 15f)
                curveTo(17.1f, 15f, 18f, 15.9f, 18f, 17f)
                reflectiveCurveTo(17.1f, 19f, 16f, 19f)
                reflectiveCurveTo(14f, 18.1f, 14f, 17f)
                reflectiveCurveTo(14.9f, 15f, 16f, 15f)
                close()
            }
        }
    }

    val GridView: ImageVector by lazy {
        vectorIcon("GridView") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                roundedRect(4f, 4f, 10.5f, 10.5f, 1.8f)
                roundedRect(13.5f, 4f, 20f, 10.5f, 1.8f)
                roundedRect(4f, 13.5f, 10.5f, 20f, 1.8f)
                roundedRect(13.5f, 13.5f, 20f, 20f, 1.8f)
            }
        }
    }

    val ListView: ImageVector by lazy {
        vectorIcon("ListView") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 6.5f)
                horizontalLineTo(20f)
                moveTo(9f, 12f)
                horizontalLineTo(20f)
                moveTo(9f, 17.5f)
                horizontalLineTo(20f)
            }
            path(fill = SolidColor(Color.Black)) {
                circle(5f, 6.5f, 1.4f)
                circle(5f, 12f, 1.4f)
                circle(5f, 17.5f, 1.4f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        vectorIcon("Plus") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 5f)
                verticalLineTo(19f)
                moveTo(5f, 12f)
                horizontalLineTo(19f)
            }
        }
    }

    val Check: ImageVector by lazy {
        vectorIcon("Check") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.3f)
                lineTo(19.2f, 7.2f)
            }
        }
    }

    val Close: ImageVector by lazy {
        vectorIcon("Close") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        vectorIcon("ChevronRight") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.5f, 6f)
                lineTo(15.5f, 12f)
                lineTo(9.5f, 18f)
            }
        }
    }

    val OpenInNew: ImageVector by lazy {
        vectorIcon("OpenInNew") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14f, 4.5f)
                horizontalLineTo(19.5f)
                verticalLineTo(10f)
                moveTo(19.5f, 4.5f)
                lineTo(11f, 13f)
                moveTo(18f, 14f)
                verticalLineTo(18f)
                curveTo(18f, 19.1f, 17.1f, 20f, 16f, 20f)
                horizontalLineTo(6f)
                curveTo(4.9f, 20f, 4f, 19.1f, 4f, 18f)
                verticalLineTo(8f)
                curveTo(4f, 6.9f, 4.9f, 6f, 6f, 6f)
                horizontalLineTo(10f)
            }
        }
    }

    val PhotoLibrary: ImageVector by lazy {
        vectorIcon("PhotoLibrary") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                roundedRect(4f, 5f, 20f, 19f, 2.5f)
                moveTo(4.5f, 16.5f)
                lineTo(9f, 12f)
                lineTo(13f, 16f)
                lineTo(16f, 13f)
                lineTo(19.5f, 16.5f)
            }
            path(fill = SolidColor(Color.Black)) {
                circle(9.2f, 9.5f, 1.4f)
            }
        }
    }

    val Speed: ImageVector by lazy {
        vectorIcon("Speed") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.2f, 17.5f)
                curveTo(3.9f, 15.8f, 3.3f, 13.7f, 3.5f, 11.4f)
                curveTo(3.9f, 7.1f, 7.6f, 4f, 12f, 4f)
                curveTo(16.4f, 4f, 20.1f, 7.1f, 20.5f, 11.4f)
                curveTo(20.7f, 13.7f, 20.1f, 15.8f, 18.8f, 17.5f)
                moveTo(12f, 14f)
                lineTo(16.2f, 9.5f)
            }
            path(fill = SolidColor(Color.Black)) {
                circle(12f, 14f, 1.8f)
            }
        }
    }

    val Calendar: ImageVector by lazy {
        vectorIcon("Calendar") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                roundedRect(4f, 5.5f, 20f, 20f, 2.2f)
                moveTo(4f, 10f)
                horizontalLineTo(20f)
                moveTo(8.5f, 3.5f)
                verticalLineTo(7f)
                moveTo(15.5f, 3.5f)
                verticalLineTo(7f)
            }
        }
    }

    val Factory: ImageVector by lazy {
        vectorIcon("Factory") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 20f)
                verticalLineTo(10f)
                lineTo(9.5f, 13.5f)
                verticalLineTo(10f)
                lineTo(15.5f, 13.5f)
                verticalLineTo(5f)
                horizontalLineTo(20.5f)
                verticalLineTo(20f)
                close()
                moveTo(7.5f, 16.8f)
                horizontalLineTo(9f)
                moveTo(12f, 16.8f)
                horizontalLineTo(13.5f)
                moveTo(16.5f, 16.8f)
                horizontalLineTo(18f)
            }
        }
    }

    val MapPin: ImageVector by lazy {
        vectorIcon("MapPin") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 21f)
                curveTo(12f, 21f, 18.5f, 14.8f, 18.5f, 9.8f)
                curveTo(18.5f, 6.2f, 15.6f, 3.3f, 12f, 3.3f)
                curveTo(8.4f, 3.3f, 5.5f, 6.2f, 5.5f, 9.8f)
                curveTo(5.5f, 14.8f, 12f, 21f, 12f, 21f)
                close()
                circle(12f, 9.8f, 2.3f)
            }
        }
    }

    val Binoculars: ImageVector by lazy {
        vectorIcon("Binoculars") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                circle(6.8f, 16.2f, 3.2f)
                circle(17.2f, 16.2f, 3.2f)
                moveTo(4.2f, 14.2f)
                lineTo(6.4f, 6.2f)
                curveTo(6.7f, 5.2f, 7.6f, 4.5f, 8.6f, 4.5f)
                horizontalLineTo(9.8f)
                verticalLineTo(13.5f)
                moveTo(19.8f, 14.2f)
                lineTo(17.6f, 6.2f)
                curveTo(17.3f, 5.2f, 16.4f, 4.5f, 15.4f, 4.5f)
                horizontalLineTo(14.2f)
                verticalLineTo(13.5f)
                moveTo(9.8f, 9.5f)
                horizontalLineTo(14.2f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        vectorIcon("Refresh") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.5f, 12f)
                curveTo(19.5f, 16.14f, 16.14f, 19.5f, 12f, 19.5f)
                curveTo(8.5f, 19.5f, 5.56f, 17.1f, 4.74f, 13.85f)
                moveTo(4.5f, 12f)
                curveTo(4.5f, 7.86f, 7.86f, 4.5f, 12f, 4.5f)
                curveTo(14.6f, 4.5f, 16.9f, 5.83f, 18.24f, 7.85f)
                moveTo(19f, 4f)
                verticalLineTo(8.2f)
                horizontalLineTo(14.8f)
            }
        }
    }

    val ErrorOutline: ImageVector by lazy {
        vectorIcon("ErrorOutline") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                circle(12f, 12f, 8.2f)
                moveTo(12f, 7.8f)
                verticalLineTo(12.8f)
                moveTo(12f, 16.2f)
                horizontalLineTo(12.02f)
            }
        }
    }

    val Star: ImageVector by lazy {
        vectorIcon("Star") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2.8f)
                lineTo(14.78f, 8.43f)
                lineTo(21f, 9.33f)
                lineTo(16.5f, 13.72f)
                lineTo(17.56f, 19.91f)
                lineTo(12f, 16.99f)
                lineTo(6.44f, 19.91f)
                lineTo(7.5f, 13.72f)
                lineTo(3f, 9.33f)
                lineTo(9.22f, 8.43f)
                close()
            }
        }
    }

    val Camera: ImageVector by lazy {
        vectorIcon("Camera") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8.5f)
                curveTo(4f, 7.4f, 4.9f, 6.5f, 6f, 6.5f)
                horizontalLineTo(8f)
                lineTo(9.4f, 4.5f)
                horizontalLineTo(14.6f)
                lineTo(16f, 6.5f)
                horizontalLineTo(18f)
                curveTo(19.1f, 6.5f, 20f, 7.4f, 20f, 8.5f)
                verticalLineTo(17.5f)
                curveTo(20f, 18.6f, 19.1f, 19.5f, 18f, 19.5f)
                horizontalLineTo(6f)
                curveTo(4.9f, 19.5f, 4f, 18.6f, 4f, 17.5f)
                close()
                circle(12f, 13f, 3.2f)
            }
        }
    }

    val Photo: ImageVector by lazy {
        vectorIcon("Photo") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                roundedRect(3.5f, 5f, 20.5f, 19f, 2.5f)
                moveTo(4.2f, 16.5f)
                lineTo(9f, 11.7f)
                lineTo(13.2f, 15.8f)
                lineTo(16.2f, 12.8f)
                lineTo(19.8f, 16.5f)
            }
            path(fill = SolidColor(Color.Black)) {
                circle(8.8f, 9.5f, 1.3f)
            }
        }
    }

    val AddPhoto: ImageVector by lazy {
        vectorIcon("AddPhoto") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13f, 5f)
                horizontalLineTo(6f)
                curveTo(4.9f, 5f, 4f, 5.9f, 4f, 7f)
                verticalLineTo(17f)
                curveTo(4f, 18.1f, 4.9f, 19f, 6f, 19f)
                horizontalLineTo(17f)
                curveTo(18.1f, 19f, 19f, 18.1f, 19f, 17f)
                verticalLineTo(11f)
                moveTo(4.5f, 16f)
                lineTo(8.5f, 12f)
                lineTo(12f, 15.5f)
                lineTo(14.5f, 13f)
                lineTo(18.5f, 16.8f)
                moveTo(18.5f, 3.5f)
                verticalLineTo(8.5f)
                moveTo(16f, 6f)
                horizontalLineTo(21f)
            }
            path(fill = SolidColor(Color.Black)) {
                circle(8.5f, 9.2f, 1.2f)
            }
        }
    }

    val Location: ImageVector by lazy {
        vectorIcon("Location") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                circle(12f, 12f, 5.5f)
                moveTo(12f, 3f)
                verticalLineTo(6.5f)
                moveTo(12f, 17.5f)
                verticalLineTo(21f)
                moveTo(3f, 12f)
                horizontalLineTo(6.5f)
                moveTo(17.5f, 12f)
                horizontalLineTo(21f)
            }
            path(fill = SolidColor(Color.Black)) {
                circle(12f, 12f, 1.8f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        vectorIcon("Edit") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 20f)
                horizontalLineTo(8f)
                lineTo(18.8f, 9.2f)
                curveTo(19.6f, 8.4f, 19.6f, 7.1f, 18.8f, 6.3f)
                lineTo(17.7f, 5.2f)
                curveTo(16.9f, 4.4f, 15.6f, 4.4f, 14.8f, 5.2f)
                lineTo(4f, 16f)
                close()
                moveTo(13.2f, 6.8f)
                lineTo(17.2f, 10.8f)
            }
        }
    }

    val Delete: ImageVector by lazy {
        vectorIcon("Delete") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9f, 7f)
                verticalLineTo(5f)
                curveTo(9f, 4.4f, 9.4f, 4f, 10f, 4f)
                horizontalLineTo(14f)
                curveTo(14.6f, 4f, 15f, 4.4f, 15f, 5f)
                verticalLineTo(7f)
                moveTo(6.5f, 7f)
                lineTo(7.4f, 18.5f)
                curveTo(7.5f, 19.3f, 8.2f, 20f, 9f, 20f)
                horizontalLineTo(15f)
                curveTo(15.8f, 20f, 16.5f, 19.3f, 16.6f, 18.5f)
                lineTo(17.5f, 7f)
                moveTo(10f, 11f)
                verticalLineTo(16f)
                moveTo(14f, 11f)
                verticalLineTo(16f)
            }
        }
    }

    val HelpOutline: ImageVector by lazy {
        vectorIcon("HelpOutline") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                circle(12f, 12f, 8.2f)
                moveTo(9.4f, 9.5f)
                curveTo(9.4f, 8f, 10.6f, 7f, 12f, 7f)
                curveTo(13.5f, 7f, 14.6f, 7.9f, 14.6f, 9.2f)
                curveTo(14.6f, 10.8f, 12f, 11f, 12f, 13.2f)
                moveTo(12f, 16.6f)
                horizontalLineTo(12.02f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        vectorIcon("Clock") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                circle(12f, 12f, 8.2f)
                moveTo(12f, 7.5f)
                verticalLineTo(12.2f)
                lineTo(15.2f, 14.2f)
            }
        }
    }

    val Tag: ImageVector by lazy {
        vectorIcon("Tag") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 12.2f)
                verticalLineTo(5.5f)
                curveTo(4f, 4.7f, 4.7f, 4f, 5.5f, 4f)
                horizontalLineTo(12.2f)
                lineTo(20f, 11.8f)
                curveTo(20.6f, 12.4f, 20.6f, 13.4f, 20f, 14f)
                lineTo(14f, 20f)
                curveTo(13.4f, 20.6f, 12.4f, 20.6f, 11.8f, 20f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                circle(8.4f, 8.4f, 1.3f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        vectorIcon("Warning") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4f)
                lineTo(20.5f, 19.2f)
                horizontalLineTo(3.5f)
                close()
                moveTo(12f, 10f)
                verticalLineTo(14f)
                moveTo(12f, 16.8f)
                horizontalLineTo(12.02f)
            }
        }
    }

    private fun androidx.compose.ui.graphics.vector.PathBuilder.roundedRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
    ) {
        val r = radius.coerceAtMost(minOf(right - left, bottom - top) / 2f)
        moveTo(left + r, top)
        lineTo(right - r, top)
        curveTo(right, top, right, top, right, top + r)
        lineTo(right, bottom - r)
        curveTo(right, bottom, right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        curveTo(left, bottom, left, bottom, left, bottom - r)
        lineTo(left, top + r)
        curveTo(left, top, left, top, left + r, top)
        close()
    }

    private fun androidx.compose.ui.graphics.vector.PathBuilder.circle(
        cx: Float,
        cy: Float,
        r: Float,
    ) {
        moveTo(cx, cy - r)
        curveTo(cx + r * 0.552f, cy - r, cx + r, cy - r * 0.552f, cx + r, cy)
        curveTo(cx + r, cy + r * 0.552f, cx + r * 0.552f, cy + r, cx, cy + r)
        curveTo(cx - r * 0.552f, cy + r, cx - r, cy + r * 0.552f, cx - r, cy)
        curveTo(cx - r, cy - r * 0.552f, cx - r * 0.552f, cy - r, cx, cy - r)
        close()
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
