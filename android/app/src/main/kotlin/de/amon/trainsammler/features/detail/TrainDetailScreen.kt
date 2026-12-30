package de.amon.trainsammler.features.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.DiscoveryStatusBadge
import de.amon.trainsammler.designsystem.components.RarityBadge
import de.amon.trainsammler.designsystem.components.TrainPhotoImage
import de.amon.trainsammler.designsystem.components.TrainSammlerErrorState
import de.amon.trainsammler.designsystem.components.TrainSammlerLoadingState
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SpotterFeature
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun TrainDetailScreen(
    viewModel: TrainDetailViewModel,
    onNavigateBack: () -> Unit,
    onSpotTrain: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TrainDetailScreenContent(
        state = uiState,
        onNavigateBack = onNavigateBack,
        onSpotTrain = onSpotTrain,
        modifier = modifier,
        onToggleCustomCover = viewModel::toggleCustomCover,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainDetailScreenContent(
    state: TrainDetailUiState,
    onNavigateBack: () -> Unit,
    onSpotTrain: (String) -> Unit,
    modifier: Modifier = Modifier,
    onToggleCustomCover: (String) -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    var attributionPhoto by remember { mutableStateOf<TrainPhoto?>(null) }
    var lightboxItem by remember { mutableStateOf<DetailGalleryItem?>(null) }

    val topBarTitle = when (state) {
        is TrainDetailUiState.Ready -> state.train.seriesCode
        TrainDetailUiState.Loading -> "Baureihe"
        is TrainDetailUiState.Error -> "Baureihe"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = topBarTitle,
                        style = TrainSammlerTheme.typography.seriesCodeLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.canvas,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        when (state) {
            TrainDetailUiState.Loading -> {
                TrainSammlerLoadingState(
                    message = "Baureihe wird geladen …",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            is TrainDetailUiState.Error -> {
                TrainSammlerErrorState(
                    title = "Baureihe nicht verfügbar",
                    message = state.message,
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = onRetry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            is TrainDetailUiState.Ready -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(
                        top = spacing.xxs,
                        bottom = spacing.xl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    if (state.galleryItems.isNotEmpty()) {
                        item(key = "hero_gallery") {
                            HeroGallerySection(
                                train = state.train,
                                galleryItems = state.galleryItems,
                                onOpenLightbox = { lightboxItem = it },
                                onOpenAttribution = { attributionPhoto = it },
                                onToggleCustomCover = onToggleCustomCover,
                            )
                        }
                    }

                    item(key = "title_header") {
                        TitleHeaderSection(
                            train = state.train,
                            isSpotted = state.isSpotted,
                            spotCount = state.spotCount,
                            modifier = Modifier.padding(horizontal = spacing.md),
                        )
                    }

                    item(key = "quick_facts") {
                        QuickFactsGridSection(
                            train = state.train,
                            modifier = Modifier.padding(horizontal = spacing.md),
                        )
                    }

                    if (state.train.spotterFeatures.isNotEmpty()) {
                        item(key = "spotter_guide") {
                            SpotterGuideSection(
                                train = state.train,
                                modifier = Modifier.padding(horizontal = spacing.md),
                            )
                        }
                    }

                    item(key = "overview") {
                        OverviewSection(
                            train = state.train,
                            modifier = Modifier.padding(horizontal = spacing.md),
                        )
                    }

                    if (state.train.regions.isNotEmpty() || state.train.operators.isNotEmpty()) {
                        item(key = "deployment") {
                            DeploymentSection(
                                train = state.train,
                                modifier = Modifier.padding(horizontal = spacing.md),
                            )
                        }
                    }

                    item(key = "spottings") {
                        PersonalSpottingsSection(
                            spotCount = state.spotCount,
                            uniqueTzUnits = state.uniqueTzUnits,
                            spottings = state.spottings,
                            onOpenPhoto = { spotting ->
                                val file = spotting.photoFile ?: return@PersonalSpottingsSection
                                lightboxItem = DetailGalleryItem.UserPhoto(
                                    spottingId = spotting.id,
                                    file = file,
                                    station = spotting.stationOrLocationName,
                                    spottedAtEpochMs = spotting.spottedAtEpochMs,
                                    isCustomCover = spotting.isCustomCover,
                                )
                            },
                            modifier = Modifier.padding(horizontal = spacing.md),
                        )
                    }

                    item(key = "spot_action") {
                        SpotActionSection(
                            onSpotTrain = { onSpotTrain(state.train.catalogId) },
                            modifier = Modifier.padding(horizontal = spacing.md),
                        )
                    }
                }
            }
        }
    }

    attributionPhoto?.let { photo ->
        PhotoAttributionSheet(
            photo = photo,
            onDismiss = { attributionPhoto = null },
        )
    }

    lightboxItem?.let { item ->
        PhotoLightboxDialog(
            item = item,
            onDismiss = { lightboxItem = null },
        )
    }
}

@Composable
private fun rememberBoundedFileRequest(
    file: File,
    maxSizePx: Int,
): ImageRequest {
    val context = LocalContext.current
    return remember(context, file.absolutePath, maxSizePx) {
        ImageRequest.Builder(context)
            .data(file)
            .size(maxSizePx)
            .build()
    }
}

@Composable
private fun HeroGallerySection(
    train: CatalogTrain,
    galleryItems: List<DetailGalleryItem>,
    onOpenLightbox: (DetailGalleryItem) -> Unit,
    onOpenAttribution: (TrainPhoto) -> Unit,
    onToggleCustomCover: (String) -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val pagerState = rememberPagerState(pageCount = { galleryItems.size })
    val thumbnailListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val isLegendary = train.rarity == RarityTier.LEGENDARY

    LaunchedEffect(pagerState.currentPage, galleryItems.size) {
        if (galleryItems.size > 1 && pagerState.currentPage in galleryItems.indices) {
            thumbnailListState.animateScrollToItem(pagerState.currentPage)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val heroShape = RoundedCornerShape(radii.hero)
        val borderModifier = if (isLegendary) {
            Modifier.border(width = 1.8.dp, brush = colors.legendaryBorderBrush, shape = heroShape)
        } else {
            Modifier.border(width = 1.dp, color = colors.borderSubtle, shape = heroShape)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md)
                .height(224.dp)
                .clip(heroShape)
                .then(borderModifier),
        ) {
            HorizontalPager(
                state = pagerState,
                key = { index -> galleryItems.getOrNull(index)?.id ?: index },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = galleryItems[page]
                HeroGalleryPage(
                    item = item,
                    index = page,
                    total = galleryItems.size,
                    onClick = { onOpenLightbox(item) },
                )
            }
        }

        if (galleryItems.size > 1) {
            LazyRow(
                state = thumbnailListState,
                contentPadding = PaddingValues(horizontal = spacing.md),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = galleryItems,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val isSelected = pagerState.currentPage == index
                    GalleryThumbnailItem(
                        item = item,
                        index = index,
                        total = galleryItems.size,
                        isSelected = isSelected,
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        },
                    )
                }
            }
        }

        val activeItem = galleryItems.getOrNull(pagerState.currentPage)
        if (activeItem != null) {
            ActivePhotoCaptionBar(
                item = activeItem,
                onOpenLightbox = { onOpenLightbox(activeItem) },
                onOpenAttribution = onOpenAttribution,
                onToggleCustomCover = onToggleCustomCover,
                modifier = Modifier.padding(horizontal = spacing.md),
            )
        }
    }
}

@Composable
private fun HeroGalleryPage(
    item: DetailGalleryItem,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    val spacing = TrainSammlerTheme.spacing
    val colors = TrainSammlerTheme.colors
    var userPhotoFailed by remember(item.id) { mutableStateOf(false) }

    val openDescription = when (item) {
        is DetailGalleryItem.UserPhoto -> "Eigenes Foto im Vollbild öffnen"
        is DetailGalleryItem.CatalogPhoto -> "${item.photo.label} im Vollbild öffnen"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceElevated)
            .clickable(
                role = Role.Button,
                onClickLabel = openDescription,
                onClick = onClick,
            ),
    ) {
        when (item) {
            is DetailGalleryItem.UserPhoto -> {
                if (userPhotoFailed) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                } else {
                    AsyncImage(
                        model = rememberBoundedFileRequest(file = item.file, maxSizePx = 1400),
                        contentDescription = item.station ?: "Dein Sichtungsfoto",
                        contentScale = ContentScale.Crop,
                        onError = { userPhotoFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            is DetailGalleryItem.CatalogPhoto -> {
                TrainPhotoImage(
                    photo = item.photo,
                    contentDescription = item.photo.label,
                    maxSizePx = 1400,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.52f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            when (item) {
                is DetailGalleryItem.UserPhoto -> {
                    val pillText = when {
                        item.isCustomCover -> "Titelbild"
                        !item.station.isNullOrBlank() -> "Dein Foto · ${item.station}"
                        else -> "Dein Foto"
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.62f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (item.isCustomCover) TrainSammlerIcons.Star else TrainSammlerIcons.PhotoLibrary,
                                contentDescription = null,
                                tint = if (item.isCustomCover) Color(0xFFF5C442) else Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                is DetailGalleryItem.CatalogPhoto -> {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.PhotoLibrary,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = item.photo.label.ifBlank { "Katalogfoto" },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (total > 1) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                ) {
                    Text(
                        text = "${index + 1}/$total",
                        style = TrainSammlerTheme.typography.technicalCaption,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryThumbnailItem(
    item: DetailGalleryItem,
    index: Int,
    total: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val shape = RoundedCornerShape(8.dp)
    var userPhotoFailed by remember(item.id) { mutableStateOf(false) }

    val a11yLabel = when (item) {
        is DetailGalleryItem.UserPhoto -> {
            val coverHint = if (item.isCustomCover) ", aktuelles Titelbild" else ""
            val stationHint = item.station?.let { ", $it" }.orEmpty()
            "Eigenes Foto ${index + 1} von $total$stationHint$coverHint"
        }

        is DetailGalleryItem.CatalogPhoto -> {
            "Katalogfoto ${index + 1} von $total: ${item.photo.label}"
        }
    }

    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = a11yLabel
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 60.dp, height = 42.dp)
                .alpha(if (isSelected) 1f else 0.58f)
                .clip(shape)
                .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) colors.brandText else colors.borderSubtle,
                    shape = shape,
                )
                .background(colors.surfaceElevated),
        ) {
            when (item) {
                is DetailGalleryItem.UserPhoto -> {
                    if (!userPhotoFailed) {
                        AsyncImage(
                            model = rememberBoundedFileRequest(file = item.file, maxSizePx = 220),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            onError = { userPhotoFailed = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp),
                    ) {
                        Icon(
                            imageVector = if (item.isCustomCover) TrainSammlerIcons.Star else TrainSammlerIcons.PhotoLibrary,
                            contentDescription = null,
                            tint = Color(0xFFF5C442),
                            modifier = Modifier
                                .padding(2.dp)
                                .size(9.dp),
                        )
                    }
                }

                is DetailGalleryItem.CatalogPhoto -> {
                    TrainPhotoImage(
                        photo = item.photo,
                        contentDescription = null,
                        maxSizePx = 220,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Schlanke, unaufdringliche Bildunterschrift und Lizenz-/Titelbildleiste direkt unter der Galerie,
 * damit keine wuchtige Rahmenkarte mit dem Zugnamen konkurriert.
 */
@Composable
private fun ActivePhotoCaptionBar(
    item: DetailGalleryItem,
    onOpenLightbox: () -> Unit,
    onOpenAttribution: (TrainPhoto) -> Unit,
    onToggleCustomCover: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    when (item) {
        is DetailGalleryItem.UserPhoto -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Icon(
                    imageVector = if (item.isCustomCover) TrainSammlerIcons.Star else TrainSammlerIcons.PhotoLibrary,
                    contentDescription = null,
                    tint = colors.gold,
                    modifier = Modifier.size(16.dp),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = item.station ?: "Deine Zugsichtung",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatSpottingDateTime(item.spottedAtEpochMs),
                        style = TrainSammlerTheme.typography.technicalCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = { onToggleCustomCover(item.spottingId) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (item.isCustomCover) {
                            colors.gold.copy(alpha = 0.16f)
                        } else {
                            colors.brandFill.copy(alpha = 0.10f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (item.isCustomCover) {
                                colors.gold.copy(alpha = 0.42f)
                            } else {
                                colors.brandFill.copy(alpha = 0.28f)
                            },
                        ),
                    ) {
                        Text(
                            text = if (item.isCustomCover) "Titelbild entfernen" else "Als Titelbild",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.isCustomCover) colors.gold else colors.brandText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onOpenLightbox,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.OpenInNew,
                        contentDescription = "Foto im Vollbild ansehen",
                        tint = colors.brandText,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        is DetailGalleryItem.CatalogPhoto -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (item.photo.characteristicDescription.isNotBlank()) {
                        Text(
                            text = item.photo.characteristicDescription,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "${item.photo.photographer} · ${item.photo.license}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = { onOpenAttribution(item.photo) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.Info,
                        contentDescription = "Bildnachweis und Lizenzdetails anzeigen",
                        tint = colors.brandText,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleHeaderSection(
    train: CatalogTrain,
    isSpotted: Boolean,
    spotCount: Int,
    modifier: Modifier = Modifier,
) {
    val spacing = TrainSammlerTheme.spacing

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = train.displayTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = train.seriesCode,
                style = TrainSammlerTheme.typography.seriesCodeLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RarityBadge(rarity = train.rarity)
            DiscoveryStatusBadge(
                isSpotted = isSpotted,
                spotCount = if (isSpotted) spotCount else null,
            )
        }
    }
}

private data class FactEntry(
    val icon: ImageVector,
    val title: String,
    val value: String,
    val iconColor: Color,
    val valueColor: Color,
    val isMonospaced: Boolean = false,
)

@Composable
private fun QuickFactsGridSection(
    train: CatalogTrain,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val radii = TrainSammlerTheme.radii
    val onSurface = MaterialTheme.colorScheme.onSurface

    val facts = buildList {
        train.maxSpeedKmH?.let { speed ->
            add(
                FactEntry(
                    icon = TrainSammlerIcons.Speed,
                    title = "Vmax",
                    value = "$speed km/h",
                    iconColor = colors.brandText,
                    valueColor = onSurface,
                    isMonospaced = true,
                ),
            )
        }
        add(
            FactEntry(
                icon = TrainSammlerIcons.Spotting,
                title = "Antrieb",
                value = train.propulsion.shortLabel,
                iconColor = colors.brandText,
                valueColor = onSurface,
            ),
        )
        add(
            FactEntry(
                icon = TrainSammlerIcons.TrainDex,
                title = "Kategorie",
                value = train.category.shortLabel,
                iconColor = colors.brandText,
                valueColor = onSurface,
            ),
        )
        train.builtFromYear?.let { year ->
            add(
                FactEntry(
                    icon = TrainSammlerIcons.Calendar,
                    title = "Baujahr ab",
                    value = year.toString(),
                    iconColor = colors.brandText,
                    valueColor = onSurface,
                    isMonospaced = true,
                ),
            )
        }
        if (train.manufacturer.isNotBlank()) {
            add(
                FactEntry(
                    icon = TrainSammlerIcons.Factory,
                    title = "Hersteller",
                    value = train.manufacturer,
                    iconColor = colors.brandText,
                    valueColor = onSurface,
                ),
            )
        }
    }

    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = when {
            fontScale >= 1.5f -> 1
            maxWidth >= 560.dp -> 3
            else -> 2
        }
        val rows = facts.chunked(columns)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(radii.card),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderSubtle),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                rows.forEachIndexed { rowIndex, rowItems ->
                    if (rowIndex > 0) {
                        HorizontalDivider(color = colors.borderSubtle)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        rowItems.forEachIndexed { colIndex, fact ->
                            if (colIndex > 0) {
                                VerticalDivider(
                                    color = colors.borderSubtle,
                                    modifier = Modifier.fillMaxHeight(),
                                )
                            }
                            FactCell(
                                entry = fact,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FactCell(
    entry: FactEntry,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = entry.iconColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = entry.title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = entry.value,
            style = if (entry.isMonospaced) {
                TrainSammlerTheme.typography.technicalValue
            } else {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            },
            color = entry.valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpotterGuideSection(
    train: CatalogTrain,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val accentColor = when (train.rarity) {
        RarityTier.COMMON -> colors.brandText
        RarityTier.UNCOMMON -> colors.uncommon
        RarityTier.RARE -> colors.rare
        RarityTier.LEGENDARY -> colors.gold
    }

    DetailSectionCard(modifier = modifier) {
        DetailSectionHeader(
            title = "Woran erkenne ich ihn?",
            trailing = "Spotter-Guide",
            icon = TrainSammlerIcons.Binoculars,
        )

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            train.spotterFeatures.forEach { feature ->
                Surface(
                    shape = RoundedCornerShape(radii.tile),
                    color = colors.surfaceElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = spotterFeatureIcon(feature.iconKey),
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = feature.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = feature.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewSection(
    train: CatalogTrain,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    DetailSectionCard(modifier = modifier) {
        Text(
            text = "Über diese Baureihe",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = train.overviewDescription,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val designation = train.designation?.takeIf { it.isNotBlank() }
        if (designation != null) {
            HorizontalDivider(
                color = colors.borderSubtle,
                modifier = Modifier.padding(vertical = spacing.xxs),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Besonderheit",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(spacing.sm))
                Text(
                    text = designation,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

@Composable
private fun DeploymentSection(
    train: CatalogTrain,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors

    DetailSectionCard(modifier = modifier) {
        DetailSectionHeader(
            title = "Typische Einsatzgebiete & Betreiber",
            icon = TrainSammlerIcons.MapPin,
        )

        if (train.regions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "REGIONEN",
                    style = TrainSammlerTheme.typography.technicalCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = train.regions.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (train.regions.isNotEmpty() && train.operators.isNotEmpty()) {
            HorizontalDivider(color = colors.borderSubtle)
        }

        if (train.operators.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "BETREIBER",
                    style = TrainSammlerTheme.typography.technicalCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = train.operators.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Text(
            text = "Hinweis: Typische Einsatzinformationen – keine garantierte aktuelle Fahrzeugdisposition.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PersonalSpottingsSection(
    spotCount: Int,
    uniqueTzUnits: List<String>,
    spottings: List<DetailSpottingItem>,
    onOpenPhoto: (DetailSpottingItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        DetailSectionHeader(
            title = "Deine Sichtungen",
            trailing = spotCount.toString(),
        )

        if (uniqueTzUnits.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                itemsIndexed(
                    items = uniqueTzUnits,
                    key = { _, tz -> tz },
                ) { _, tz ->
                    Surface(
                        shape = CircleShape,
                        color = colors.brandFill.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = "Tz $tz",
                            style = TrainSammlerTheme.typography.technicalCaption.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.brandText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        if (spottings.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(radii.card),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = "Noch kein Eintrag im Logbuch",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Erfasse diesen Zug am Gleis, um ihn im Train-Dex freizuschalten.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                spottings.forEach { spotting ->
                    SpottingHistoryCard(
                        spotting = spotting,
                        onOpenPhoto = { onOpenPhoto(spotting) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpottingHistoryCard(
    spotting: DetailSpottingItem,
    onOpenPhoto: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    var photoFailed by remember(spotting.id) { mutableStateOf(false) }
    val hasClickablePhoto = spotting.photoFile != null && !photoFailed

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (hasClickablePhoto) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = "Sichtungsfoto im Vollbild ansehen",
                        onClick = onOpenPhoto,
                    )
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(radii.tile),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            if (spotting.photoFile != null && !photoFailed) {
                Box(modifier = Modifier.size(48.dp)) {
                    AsyncImage(
                        model = rememberBoundedFileRequest(file = spotting.photoFile, maxSizePx = 160),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = { photoFailed = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceElevated),
                    )
                    if (spotting.isCustomCover) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.78f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Star,
                                contentDescription = null,
                                tint = Color(0xFFF5C442),
                                modifier = Modifier
                                    .padding(2.dp)
                                    .size(9.dp),
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.brandFill.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.TrainDex,
                        contentDescription = null,
                        tint = colors.brandText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = spotting.stationOrLocationName ?: "Standort erfasst",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatSpottingDate(spotting.spottedAtEpochMs),
                        style = TrainSammlerTheme.typography.technicalCaption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (spotting.normalizedTz != null) {
                        Text(
                            text = "· Tz ${spotting.normalizedTz}",
                            style = TrainSammlerTheme.typography.technicalCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (spotting.isCustomCover) {
                    Surface(
                        shape = CircleShape,
                        color = colors.gold.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "Titelbild",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.gold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                if (!spotting.notes.isNullOrBlank()) {
                    Text(
                        text = spotting.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = colors.success.copy(alpha = 0.14f),
            ) {
                Text(
                    text = "+${spotting.earnedXp} XP",
                    style = TrainSammlerTheme.typography.technicalCaption.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.success,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SpotActionSection(
    onSpotTrain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Button(
            onClick = onSpotTrain,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(radii.card),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.brandFill,
                contentColor = Color.White,
            ),
        ) {
            Icon(
                imageVector = TrainSammlerIcons.Plus,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Text(
                text = stringResource(R.string.nav_spotting),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Text(
            text = "Direkter Erfassungs-Assistent für diese Baureihe folgt in WP6b.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DetailSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radii.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            content()
        }
    }
}

@Composable
private fun DetailSectionHeader(
    title: String,
    trailing: String? = null,
    icon: ImageVector? = null,
) {
    val colors = TrainSammlerTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.brandText,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = TrainSammlerTheme.typography.technicalCaption.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun spotterFeatureIcon(iconKey: String): ImageVector = when (iconKey) {
    "speedometer", "fast_accel" -> TrainSammlerIcons.Speed
    "crown" -> TrainSammlerIcons.Crown
    "sparkles", "color_palette", "paintbrush" -> TrainSammlerIcons.Sparkles
    "electric_bolt", "electric_dual_system", "third_rail_power", "battery_block", "battery_full" -> TrainSammlerIcons.Spotting
    "flag", "flags_crossed", "swiss_cross_square", "network_multi_system" -> TrainSammlerIcons.MapPin
    "eye_view", "panorama_zoom", "window_laser", "cab_window", "windshield_curved" -> TrainSammlerIcons.Binoculars
    "heritage_cycle" -> TrainSammlerIcons.Calendar
    "gears_testing" -> TrainSammlerIcons.Factory
    "shield_half" -> TrainSammlerIcons.Shield
    "number_hash", "name_tag" -> TrainSammlerIcons.Info
    "night_stars" -> TrainSammlerIcons.Star
    else -> TrainSammlerIcons.TrainDex
}

private val SPOTTING_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMAN)

private val SPOTTING_DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm", Locale.GERMAN)

internal fun formatSpottingDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(SPOTTING_DATE_FORMATTER)

internal fun formatSpottingDateTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(SPOTTING_DATE_TIME_FORMATTER)

private fun previewTrain(rarity: RarityTier = RarityTier.LEGENDARY): CatalogTrain {
    val photo = TrainPhoto(
        assetName = "ice_regenbogen",
        filename = "ice_regenbogen.jpg",
        assetPath = "file:///android_asset/shared/assets/trains/ice_regenbogen.jpg",
        focalPoint = FocalPoint(0.25f, 0.5f),
        label = "Hauptansicht (Strecke)",
        photographer = "Johannes Maximilian",
        license = "CC BY-SA 4.0",
        characteristicDescription = "Der berühmte ICE 3 mit sechsfarbigem Regenbogen-Zierstreifen.",
        licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
        commonsUrl = "https://commons.wikimedia.org/",
    )
    return CatalogTrain(
        catalogId = "ice_regenbogen",
        seriesCode = "BR 403 (Tz 304)",
        commercialName = "Regenbogen-ICE",
        displayTitle = "Regenbogen-ICE",
        designation = "München",
        rarity = rarity,
        category = TrainCategory.SPECIAL,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 330,
        manufacturer = "Siemens / Bombardier",
        builtFromYear = 2000,
        overviewDescription = "Der berühmte ICE 3 mit sechsfarbigem Regenbogen-Zierstreifen für Toleranz, Vielfalt und Respekt auf deutschen Schienen.",
        primaryPhoto = photo,
        regions = listOf("Bundesweit (ICE-Netz)"),
        operators = listOf("DB Fernverkehr"),
        galleryPhotos = listOf(photo),
        spotterFeatures = listOf(
            SpotterFeature(
                iconKey = "color_palette",
                title = "Regenbogen-Zierstreifen",
                description = "Durchgehendes sechsfarbiges Band über die gesamte Zuglänge.",
            ),
            SpotterFeature(
                iconKey = "number_hash",
                title = "Triebzugnummer Tz 304",
                description = "Eindeutiges Einzelstück auf Basis der Baureihe 403.",
            ),
        ),
    )
}

@Preview(name = "Detail Spotted – Light", showBackground = true)
@Composable
private fun TrainDetailSpottedLightPreview() {
    val train = previewTrain(RarityTier.LEGENDARY)
    TrainSammlerTheme(darkTheme = false) {
        TrainDetailScreenContent(
            state = TrainDetailUiState.Ready(
                train = train,
                galleryItems = listOf(DetailGalleryItem.CatalogPhoto(train.primaryPhoto)),
                isSpotted = true,
                spotCount = 2,
                uniqueTzUnits = listOf("304"),
                spottings = listOf(
                    DetailSpottingItem(
                        id = "11111111-1111-1111-1111-111111111111",
                        spottedAtEpochMs = 1_760_000_000_000L,
                        stationOrLocationName = "München Hbf",
                        normalizedTz = "304",
                        notes = "Gleis 21, pünktliche Einfahrt.",
                        earnedXp = 225,
                        photoFile = null,
                        isCustomCover = false,
                    ),
                    DetailSpottingItem(
                        id = "22222222-2222-2222-2222-222222222222",
                        spottedAtEpochMs = 1_750_000_000_000L,
                        stationOrLocationName = "Frankfurt (Main) Hbf",
                        normalizedTz = "304",
                        notes = null,
                        earnedXp = 100,
                        photoFile = null,
                        isCustomCover = false,
                    ),
                ),
                customCoverSpottingId = null,
            ),
            onNavigateBack = {},
            onSpotTrain = {},
        )
    }
}

@Preview(name = "Detail Spotted – Dark", showBackground = true)
@Composable
private fun TrainDetailSpottedDarkPreview() {
    val train = previewTrain(RarityTier.LEGENDARY)
    TrainSammlerTheme(darkTheme = true) {
        TrainDetailScreenContent(
            state = TrainDetailUiState.Ready(
                train = train,
                galleryItems = listOf(DetailGalleryItem.CatalogPhoto(train.primaryPhoto)),
                isSpotted = true,
                spotCount = 1,
                uniqueTzUnits = listOf("304"),
                spottings = listOf(
                    DetailSpottingItem(
                        id = "11111111-1111-1111-1111-111111111111",
                        spottedAtEpochMs = 1_760_000_000_000L,
                        stationOrLocationName = "Berlin Hbf",
                        normalizedTz = "304",
                        notes = "Abendlicht am Bahnsteig 2.",
                        earnedXp = 225,
                        photoFile = null,
                        isCustomCover = false,
                    ),
                ),
                customCoverSpottingId = null,
            ),
            onNavigateBack = {},
            onSpotTrain = {},
        )
    }
}

@Preview(name = "Detail Unspotted – Light", showBackground = true)
@Composable
private fun TrainDetailUnspottedLightPreview() {
    val train = previewTrain(RarityTier.RARE)
    TrainSammlerTheme(darkTheme = false) {
        TrainDetailScreenContent(
            state = TrainDetailUiState.Ready(
                train = train,
                galleryItems = listOf(DetailGalleryItem.CatalogPhoto(train.primaryPhoto)),
                isSpotted = false,
                spotCount = 0,
                uniqueTzUnits = emptyList(),
                spottings = emptyList(),
                customCoverSpottingId = null,
            ),
            onNavigateBack = {},
            onSpotTrain = {},
        )
    }
}

@Preview(name = "Detail Unspotted – Dark", showBackground = true)
@Composable
private fun TrainDetailUnspottedDarkPreview() {
    val train = previewTrain(RarityTier.RARE)
    TrainSammlerTheme(darkTheme = true) {
        TrainDetailScreenContent(
            state = TrainDetailUiState.Ready(
                train = train,
                galleryItems = listOf(DetailGalleryItem.CatalogPhoto(train.primaryPhoto)),
                isSpotted = false,
                spotCount = 0,
                uniqueTzUnits = emptyList(),
                spottings = emptyList(),
                customCoverSpottingId = null,
            ),
            onNavigateBack = {},
            onSpotTrain = {},
        )
    }
}
