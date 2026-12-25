package de.amon.trainsammler.designsystem.components

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private val PROGRESS_MILESTONES = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/**
 * Streckenförmige Fortschrittsanzeige (Parität zu iOS `RailwayProgressTrackView`).
 * Zeigt 5 Haltepunkte bei 0 %, 25 %, 50 %, 75 % und 100 % sowie optional Prozent-Labels.
 */
@Composable
fun RailwayProgressTrack(
    progress: Float,
    modifier: Modifier = Modifier,
    tint: Color = TrainSammlerTheme.colors.brandFill,
    trackColor: Color = TrainSammlerTheme.colors.progressTrack,
    accessibilityLabel: String = "Sammlungsfortschritt",
    showMilestoneLabels: Boolean = false,
) {
    val clamped = remember(progress) {
        if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    }
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val animatedProgress = if (reduceMotion) {
        clamped
    } else {
        animateFloatAsState(
            targetValue = clamped,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 260f),
            label = "railwayProgress",
        ).value
    }

    val percentageInt = (clamped * 100f).roundToInt()
    val reachedStops = PROGRESS_MILESTONES.count { clamped + 0.0001f >= it }
    val canvasBg = TrainSammlerTheme.colors.canvas
    val markerRingColor = TrainSammlerTheme.colors.surface
    val unreachedStrokeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$accessibilityLabel: $percentageInt Prozent, $reachedStops von 5 Haltepunkten erreicht"
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(19.dp),
        ) {
            val edgeInset = 7.5.dp.toPx()
            val trackHeight = 4.dp.toPx()
            val stopRadius = 4.5.dp.toPx()
            val currentRadius = 6.5.dp.toPx()
            val usableWidth = (size.width - edgeInset * 2f).coerceAtLeast(0f)
            val centerY = size.height / 2f
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

            // Durchgehende Schiene (Basis)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(edgeInset, centerY - trackHeight / 2f),
                size = Size(usableWidth, trackHeight),
                cornerRadius = corner,
            )

            // Befahrener Abschnitt
            if (animatedProgress > 0f) {
                val activeWidth = (usableWidth * animatedProgress).coerceAtLeast(trackHeight)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(edgeInset, centerY - trackHeight / 2f),
                    size = Size(activeWidth, trackHeight),
                    cornerRadius = corner,
                )
            }

            val isNearStop = PROGRESS_MILESTONES.any { abs(animatedProgress - it) < 0.018f }

            // 5 Haltepunkte
            PROGRESS_MILESTONES.forEach { stop ->
                val stopX = edgeInset + usableWidth * stop
                val isReached = animatedProgress + 0.0001f >= stop
                val isCurrentStop = abs(animatedProgress - stop) < 0.018f
                val radius = if (isCurrentStop) currentRadius else stopRadius

                if (isCurrentStop && animatedProgress > 0f) {
                    drawCircle(
                        color = tint.copy(alpha = 0.24f),
                        radius = radius + 3.dp.toPx(),
                        center = Offset(stopX, centerY),
                    )
                }

                drawCircle(
                    color = if (isReached) tint else canvasBg,
                    radius = radius,
                    center = Offset(stopX, centerY),
                )
                drawCircle(
                    color = if (isReached) markerRingColor else unreachedStrokeColor,
                    radius = radius,
                    center = Offset(stopX, centerY),
                    style = Stroke(width = if (isCurrentStop) 2.dp.toPx() else 1.5.dp.toPx()),
                )
            }

            // Aktueller Punkt zwischen zwei Haltepunkten
            if (!isNearStop) {
                val currentX = edgeInset + usableWidth * animatedProgress
                drawCircle(
                    color = tint.copy(alpha = 0.24f),
                    radius = currentRadius + 3.dp.toPx(),
                    center = Offset(currentX, centerY),
                )
                drawCircle(
                    color = tint,
                    radius = currentRadius,
                    center = Offset(currentX, centerY),
                )
                drawCircle(
                    color = markerRingColor,
                    radius = currentRadius,
                    center = Offset(currentX, centerY),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        if (showMilestoneLabels) {
            Row(modifier = Modifier.fillMaxWidth()) {
                PROGRESS_MILESTONES.forEachIndexed { idx, stop ->
                    Text(
                        text = "${(stop * 100f).roundToInt()}%",
                        style = TrainSammlerTheme.typography.technicalCaption,
                        color = if (clamped + 0.0001f >= stop) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (idx < PROGRESS_MILESTONES.lastIndex) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
