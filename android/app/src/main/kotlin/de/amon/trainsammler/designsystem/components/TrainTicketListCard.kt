package de.amon.trainsammler.designsystem.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import java.io.File

/**
 * Horizontale Fahrkarten-Silhouette mit halbkreisförmigen Aussparungen oben und unten
 * auf Höhe der vertikalen Perforationslinie.
 */
class HorizontalRailwayTicketShape(
    private val cornerRadius: Dp = 16.dp,
    private val notchRadius: Dp = 6.dp,
    private val notchXRatio: Float = 0.34f,
    private val notchXPx: Float? = null,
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
        val nr = notchRadius.toPx().coerceIn(0f, (w / 2f - cr).coerceAtLeast(0f))
        val rawX = notchXPx ?: (w * notchXRatio)
        val minX = cr + nr + 2f
        val maxX = w - cr - nr - 2f
        val nx = if (maxX >= minX) rawX.coerceIn(minX, maxX) else w / 2f

        val path = Path().apply {
            // Obere Kante + obere Kerbe (nach innen)
            moveTo(cr, 0f)
            if (nr > 0f) {
                lineTo(nx - nr, 0f)
                arcTo(Rect(nx - nr, -nr, nx + nr, nr), 180f, -180f, false)
            }
            lineTo(w - cr, 0f)
            arcTo(Rect(w - 2 * cr, 0f, w, 2 * cr), -90f, 90f, false)

            // Rechte Kante
            lineTo(w, h - cr)
            arcTo(Rect(w - 2 * cr, h - 2 * cr, w, h), 0f, 90f, false)

            // Untere Kante + untere Kerbe (nach innen)
            if (nr > 0f) {
                lineTo(nx + nr, h)
                arcTo(Rect(nx - nr, h - nr, nx + nr, h + nr), 0f, -180f, false)
            }
            lineTo(cr, h)
            arcTo(Rect(0f, h - 2 * cr, 2 * cr, h), 90f, 90f, false)

            // Linke Kante
            lineTo(0f, cr)
            arcTo(Rect(0f, 0f, 2 * cr, 2 * cr), 180f, 90f, false)
            close()
        }
        Outline.Generic(path)
    }
}

@Composable
private fun VerticalTicketPerforationDivider(
    modifier: Modifier = Modifier,
    color: Color = TrainSammlerTheme.colors.borderStrong,
    strokeWidth: Dp = 1.dp,
    verticalInset: Dp = 10.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = verticalInset)
            .width(strokeWidth),
    ) {
        drawLine(
            color = color,
            start = Offset(size.width / 2f, 0f),
            end = Offset(size.width / 2f, size.height),
            strokeWidth = strokeWidth.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                phase = 0f,
            ),
        )
    }
}

/**
 * Horizontale Sammelkarte im Fahrkartenstil (Variant B — Fahrkartenliste).
 * Kompaktes Querformat-Foto (`96dp × 70dp`, `10dp` Eckenradius), vertikale Perforation mit oberen
 * und unteren halbkreisförmigen Aussparungen, rechter Bereich mit Titel, Monospace-Baureihe,
 * kompakter Kategorie-/Vmax-Zeile sowie [RarityBadge] und [DiscoveryStatusBadge]. Legendäre
 * entdeckte Baureihen erhalten einen dezenten metallischen Goldrahmen.
 */
@Composable
fun TrainTicketListCard(
    train: CatalogTrain,
    isSpotted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spotCount: Int? = null,
    customCoverFile: File? = null,
) {
    val colors = TrainSammlerTheme.colors
    val radii = TrainSammlerTheme.radii
    val fontScale = LocalDensity.current.fontScale
    val notchRadius = 5.5.dp
    val isLegendarySpotted = train.rarity == RarityTier.LEGENDARY && isSpotted

    var measuredLeftWidth by remember { mutableFloatStateOf(0f) }
    val ticketShape = remember(radii.card, notchRadius, measuredLeftWidth) {
        HorizontalRailwayTicketShape(
            cornerRadius = radii.card,
            notchRadius = notchRadius,
            notchXRatio = 0.31f,
            notchXPx = measuredLeftWidth.takeIf { it > 0f },
        )
    }

    val borderStroke = if (isLegendarySpotted) {
        BorderStroke(width = 1.6.dp, brush = colors.legendaryBorderBrush)
    } else {
        BorderStroke(width = 1.dp, color = colors.borderSubtle)
    }

    val statusText = when {
        isSpotted && spotCount != null && spotCount > 0 ->
            if (spotCount == 1) "Entdeckt, 1 Sichtung" else "Entdeckt, $spotCount Sichtungen"
        isSpotted -> "Entdeckt"
        else -> "Fehlt"
    }

    val metaSuffix = remember(train.category, train.maxSpeedKmH) {
        buildList {
            add(train.category.shortLabel)
            train.maxSpeedKmH?.let { add("$it km/h") }
        }.joinToString(" · ")
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 82.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${train.displayTitle}, ${train.seriesCode}, " +
                    "${train.category.displayName}, Seltenheit ${train.rarity.displayName}, $statusText"
            },
        shape = ticketShape,
        color = colors.surface,
        border = borderStroke,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Linke Foto-Sektion (Breite für exakte Kerbenposition gemessen)
            Box(
                modifier = Modifier
                    .onSizeChanged { measuredLeftWidth = it.width.toFloat() }
                    .padding(start = 7.dp, top = 7.dp, bottom = 7.dp, end = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                TrainPhotoImage(
                    photo = train.primaryPhoto,
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 96.dp, height = 70.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    isMonochrome = !isSpotted,
                    customCoverFile = customCoverFile,
                    maxSizePx = 380,
                )
            }

            VerticalTicketPerforationDivider(
                color = colors.borderStrong,
                verticalInset = notchRadius + 3.dp,
            )

            // Rechte Text- und Badge-Sektion (kompakt ohne ungenutzten Leerraum)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 11.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = train.displayTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (fontScale >= 1.3f) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = train.seriesCode,
                            style = TrainSammlerTheme.typography.seriesCode,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (fontScale < 1.5f && metaSuffix.isNotEmpty()) {
                            Text(
                                text = "· $metaSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RarityBadge(rarity = train.rarity)
                    Spacer(modifier = Modifier.width(6.dp))
                    DiscoveryStatusBadge(
                        isSpotted = isSpotted,
                        spotCount = spotCount,
                    )
                }
            }
        }
    }
}

@Preview(name = "TrainTicketListCard Light", showBackground = true, widthDp = 390)
@Preview(
    name = "TrainTicketListCard Dark",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TrainTicketListCardPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val samplePhoto = TrainPhoto(
        assetName = "ice_3neo",
        filename = "ice_3neo.jpg",
        assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
        focalPoint = FocalPoint.Center,
        label = "ICE 3neo",
        photographer = "Beispiel",
        license = "CC BY-SA 4.0",
    )
    val spotted = CatalogTrain(
        catalogId = "ice_s_advanced",
        seriesCode = "BR 411",
        commercialName = "advanced TrainLab",
        displayTitle = "advanced TrainLab",
        designation = null,
        rarity = RarityTier.LEGENDARY,
        category = TrainCategory.SPECIAL,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 230,
        manufacturer = "Siemens",
        builtFromYear = 2000,
        overviewDescription = "",
        primaryPhoto = samplePhoto,
    )
    val missing = spotted.copy(
        catalogId = "ice_3neo",
        seriesCode = "BR 408",
        commercialName = "ICE 3neo",
        displayTitle = "ICE 3neo",
        rarity = RarityTier.UNCOMMON,
        category = TrainCategory.HIGH_SPEED,
    )
    TrainSammlerTheme(darkTheme = isDark) {
        Column(
            modifier = Modifier
                .background(TrainSammlerTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrainTicketListCard(
                train = spotted,
                isSpotted = true,
                spotCount = 3,
                onClick = {},
            )
            TrainTicketListCard(
                train = missing,
                isSpotted = false,
                onClick = {},
            )
        }
    }
}
