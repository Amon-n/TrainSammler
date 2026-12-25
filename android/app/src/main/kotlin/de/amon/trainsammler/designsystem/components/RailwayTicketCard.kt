package de.amon.trainsammler.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme

/**
 * Fahrkarten-Silhouette mit halbkreisförmigen Aussparungen auf Perforationshöhe
 * (Parität zu iOS `RailwayTicketShape`). Bewusst ohne QR-Code oder DB-Markenzeichen.
 */
class RailwayTicketShape(
    private val cornerRadius: Dp = 16.dp,
    private val notchRadius: Dp = 7.dp,
    private val notchYRatio: Float = 0.64f,
    private val notchYPx: Float? = null,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = with(density) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) {
            return@with Outline.Generic(Path())
        }

        val cr = cornerRadius.toPx().coerceIn(0f, minOf(w, h) / 2f)
        val nr = notchRadius.toPx().coerceIn(0f, (h / 2f - cr).coerceAtLeast(0f))
        val rawY = notchYPx ?: (h * notchYRatio)
        val minY = cr + nr + 2f
        val maxY = h - cr - nr - 2f
        val ny = if (maxY >= minY) rawY.coerceIn(minY, maxY) else h / 2f

        val path = Path().apply {
            moveTo(cr, 0f)
            lineTo(w - cr, 0f)
            arcTo(Rect(w - 2 * cr, 0f, w, 2 * cr), -90f, 90f, false)

            if (nr > 0f) {
                lineTo(w, ny - nr)
                arcTo(Rect(w - nr, ny - nr, w + nr, ny + nr), -90f, -180f, false)
            }

            lineTo(w, h - cr)
            arcTo(Rect(w - 2 * cr, h - 2 * cr, w, h), 0f, 90f, false)

            lineTo(cr, h)
            arcTo(Rect(0f, h - 2 * cr, 2 * cr, h), 90f, 90f, false)

            if (nr > 0f) {
                lineTo(0f, ny + nr)
                arcTo(Rect(-nr, ny - nr, nr, ny + nr), 90f, -180f, false)
            }

            lineTo(0f, cr)
            arcTo(Rect(0f, 0f, 2 * cr, 2 * cr), 180f, 90f, false)
            close()
        }
        Outline.Generic(path)
    }
}

@Composable
fun TicketPerforationDivider(
    modifier: Modifier = Modifier,
    color: Color = TrainSammlerTheme.colors.borderStrong,
    strokeWidth: Dp = 1.dp,
    horizontalInset: Dp = 13.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .height(strokeWidth),
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = strokeWidth.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                phase = 0f,
            ),
        )
    }
}

@Composable
fun RailwayTicketCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = TrainSammlerTheme.radii.card,
    notchRadius: Dp = 7.dp,
    backgroundColor: Color = TrainSammlerTheme.colors.surface,
    borderColor: Color = TrainSammlerTheme.colors.borderSubtle,
    perforationColor: Color = TrainSammlerTheme.colors.borderStrong,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit,
) {
    var measuredHeaderHeight by remember { mutableFloatStateOf(0f) }
    val ticketShape = remember(cornerRadius, notchRadius, measuredHeaderHeight) {
        RailwayTicketShape(
            cornerRadius = cornerRadius,
            notchRadius = notchRadius,
            notchYPx = measuredHeaderHeight.takeIf { it > 0f },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ticketShape,
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { measuredHeaderHeight = it.height.toFloat() },
            ) {
                header()
            }
            TicketPerforationDivider(
                color = perforationColor,
                horizontalInset = notchRadius + 6.dp,
            )
            Box(modifier = Modifier.fillMaxWidth()) {
                footer()
            }
        }
    }
}
