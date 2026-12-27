package de.amon.trainsammler.designsystem.components

import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import kotlin.math.roundToInt

private val PROGRESS_MILESTONES = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

/**
 * Schwellen- und Doppelschienen-Fortschrittsanzeige (Parität zum freigegebenen TrainDex-Mockup).
 * Zeigt zwei parallele Schienen mit vertikalen Schwellen in Signalrot auf dem bereits
 * befahrenen Abschnitt und gedämpftem Neutralgrau auf dem verbleibenden Abschnitt sowie
 * klare Haltepunkt-Knoten mit weißem Zentrum bei 0 %, aktueller Position und 100 %.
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
    val colors = TrainSammlerTheme.colors
    val isDark = colors.canvas.luminance() < 0.5f
    val remainingTrackColor = remember(trackColor, colors.progressTrack, isDark) {
        if (trackColor == colors.progressTrack) {
            if (isDark) Color(0xFF4C4D59) else Color(0xFFC4C6D0)
        } else {
            trackColor
        }
    }
    val nodeCenterColor = Color.White
    val unreachedCenterColor = if (isDark) colors.surface else Color.White

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$accessibilityLabel: $percentageInt Prozent"
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
        ) {
            val edgeInset = 8.dp.toPx()
            val usableWidth = (size.width - edgeInset * 2f).coerceAtLeast(0f)
            if (usableWidth <= 0f) return@Canvas

            val centerY = size.height / 2f
            val railOffset = 2.6.dp.toPx()
            val railStroke = 1.9.dp.toPx()
            val sleeperHalfHeight = 5.4.dp.toPx()
            val sleeperStroke = 1.7.dp.toPx()
            val sleeperSpacing = 6.2.dp.toPx()

            val currentX = edgeInset + usableWidth * animatedProgress
            val endX = edgeInset + usableWidth

            // 1. Vertikale Bahnschwellen (unterhalb der Schienen)
            var sleeperX = edgeInset
            while (sleeperX <= endX + 0.5f) {
                val isCompleted = animatedProgress > 0f && sleeperX <= currentX + 0.5f
                drawLine(
                    color = if (isCompleted) tint else remainingTrackColor.copy(alpha = 0.85f),
                    start = Offset(sleeperX, centerY - sleeperHalfHeight),
                    end = Offset(sleeperX, centerY + sleeperHalfHeight),
                    strokeWidth = sleeperStroke,
                    cap = StrokeCap.Round,
                )
                sleeperX += sleeperSpacing
            }

            // 2. Verbleibende Doppelschienen (Neutralgrau)
            drawLine(
                color = remainingTrackColor,
                start = Offset(edgeInset, centerY - railOffset),
                end = Offset(endX, centerY - railOffset),
                strokeWidth = railStroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = remainingTrackColor,
                start = Offset(edgeInset, centerY + railOffset),
                end = Offset(endX, centerY + railOffset),
                strokeWidth = railStroke,
                cap = StrokeCap.Round,
            )

            // 3. Befahrene Doppelschienen (Signalrot)
            if (animatedProgress > 0f) {
                drawLine(
                    color = tint,
                    start = Offset(edgeInset, centerY - railOffset),
                    end = Offset(currentX, centerY - railOffset),
                    strokeWidth = railStroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(edgeInset, centerY + railOffset),
                    end = Offset(currentX, centerY + railOffset),
                    strokeWidth = railStroke,
                    cap = StrokeCap.Round,
                )
            }

            // 4. Haltepunkt-Knoten bei 0 % (Start) und 100 % (Ziel)
            val endNodeRadius = 4.6.dp.toPx()
            val endNodeStroke = 2.dp.toPx()
            val isEndReached = animatedProgress >= 0.999f

            // Start-Knoten (0 %)
            drawCircle(
                color = nodeCenterColor,
                radius = endNodeRadius,
                center = Offset(edgeInset, centerY),
            )
            drawCircle(
                color = tint,
                radius = endNodeRadius,
                center = Offset(edgeInset, centerY),
                style = Stroke(width = endNodeStroke),
            )

            // End-Knoten (100 %)
            drawCircle(
                color = if (isEndReached) nodeCenterColor else unreachedCenterColor,
                radius = endNodeRadius,
                center = Offset(endX, centerY),
            )
            drawCircle(
                color = if (isEndReached) tint else remainingTrackColor,
                radius = endNodeRadius,
                center = Offset(endX, centerY),
                style = Stroke(width = endNodeStroke),
            )

            // 5. Aktueller Fortschrittsknoten
            val isBetweenEnds = animatedProgress in 0.015f..0.985f
            val activeX = when {
                isBetweenEnds -> currentX
                animatedProgress >= 0.985f -> endX
                else -> edgeInset
            }
            val activeOuterRadius = if (isBetweenEnds) 6.2.dp.toPx() else 5.8.dp.toPx()
            val activeInnerRadius = 2.4.dp.toPx()

            if (animatedProgress > 0f) {
                drawCircle(
                    color = tint.copy(alpha = if (isDark) 0.28f else 0.18f),
                    radius = activeOuterRadius + 3.dp.toPx(),
                    center = Offset(activeX, centerY),
                )
            }
            drawCircle(
                color = tint,
                radius = activeOuterRadius,
                center = Offset(activeX, centerY),
            )
            drawCircle(
                color = nodeCenterColor,
                radius = activeInnerRadius,
                center = Offset(activeX, centerY),
            )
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

@Preview(name = "RailwayProgressTrack Light", showBackground = true)
@Preview(
    name = "RailwayProgressTrack Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun RailwayProgressTrackPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TrainSammlerTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            RailwayProgressTrack(progress = 0f, showMilestoneLabels = true)
            RailwayProgressTrack(progress = 0.28f)
            RailwayProgressTrack(progress = 0.62f, showMilestoneLabels = true)
            RailwayProgressTrack(progress = 1f)
        }
    }
}
