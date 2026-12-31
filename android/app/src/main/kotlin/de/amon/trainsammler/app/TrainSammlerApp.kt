package de.amon.trainsammler.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.features.spotting.QuickSpotBottomSheet
import de.amon.trainsammler.navigation.SettingsRoute
import de.amon.trainsammler.navigation.SpottingDetailRoute
import de.amon.trainsammler.navigation.SpottingLaunchAction
import de.amon.trainsammler.navigation.SpottingRoute
import de.amon.trainsammler.navigation.TopLevelDestination
import de.amon.trainsammler.navigation.TrainDetailRoute
import de.amon.trainsammler.navigation.TrainSammlerNavHost

internal fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    // Liegt die zentrale SpottingRoute über einem Tab, vor dem Tab-Wechsel abbauen,
    // damit saveState/restoreState SpottingRoute nicht dauerhaft auf diesem Tab einfriert.
    if (currentBackStackEntry?.destination?.hasRoute<SpottingRoute>() == true) {
        popBackStack<SpottingRoute>(inclusive = true)
    }
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Einstieg in die Sichtungserfassung über die zentrale `+`-Aktion.
 * Übergibt bewusst immer `preselectedCatalogId = null`, damit niemals
 * eine frühere Zugvorauswahl hängen bleibt.
 */
internal fun NavHostController.navigateToSpotting(
    launchAction: SpottingLaunchAction = SpottingLaunchAction.FORM,
) {
    navigate(
        SpottingRoute(
            preselectedCatalogId = null,
            launchAction = launchAction.name,
        ),
    ) {
        launchSingleTop = true
    }
}

private fun NavDestination?.isDestinationSelected(destination: TopLevelDestination): Boolean {
    if (this == null) return false
    return hierarchy.any { it.hasRoute(destination.routeClass) }
}

internal fun NavDestination?.shouldHideNavigationChrome(): Boolean {
    if (this == null) return false
    return hasRoute<SettingsRoute>() ||
        hasRoute<TrainDetailRoute>() ||
        hasRoute<SpottingRoute>() ||
        hasRoute<SpottingDetailRoute>()
}

@Composable
fun TrainSammlerApp(
    appContainer: AppContainer,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val hideChrome = currentDestination.shouldHideNavigationChrome()
    val colors = TrainSammlerTheme.colors

    var showQuickSpotSheet by remember { mutableStateOf(false) }
    val isCameraAvailable = remember(appContainer) {
        runCatching { appContainer.imageProcessor.isCameraAppAvailable() }.getOrDefault(false)
    }

    val summary by produceState<SharedResourceSummary?>(initialValue = null, appContainer) {
        value = runCatching { appContainer.loadSummary() }.getOrNull()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavigationRail && !hideChrome) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = colors.surface,
                    header = {
                        SpottingFabButton(
                            onClick = { showQuickSpotSheet = true },
                            onLongClick = {
                                showQuickSpotSheet = false
                                navController.navigateToSpotting(SpottingLaunchAction.CAMERA)
                            },
                            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                        )
                    },
                ) {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination.isDestinationSelected(destination)
                        val label = stringResource(destination.labelRes)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navController.navigateToTopLevel(destination) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = null,
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = colors.brandText,
                                selectedTextColor = colors.brandText,
                                indicatorColor = colors.brandFill.copy(alpha = 0.14f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = colors.canvas,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useNavigationRail && !hideChrome) {
                        TrainSammlerBottomBar(
                            currentDestination = currentDestination,
                            onSelectDestination = { navController.navigateToTopLevel(it) },
                            onSpotClick = { showQuickSpotSheet = true },
                            onSpotLongClick = {
                                showQuickSpotSheet = false
                                navController.navigateToSpotting(SpottingLaunchAction.CAMERA)
                            },
                        )
                    }
                },
            ) { innerPadding ->
                TrainSammlerNavHost(
                    navController = navController,
                    appContainer = appContainer,
                    summary = summary,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                )
            }
        }
    }

    if (showQuickSpotSheet) {
        QuickSpotBottomSheet(
            isCameraAvailable = isCameraAvailable,
            onTakePhoto = {
                showQuickSpotSheet = false
                navController.navigateToSpotting(SpottingLaunchAction.CAMERA)
            },
            onSelectTrain = {
                showQuickSpotSheet = false
                navController.navigateToSpotting(SpottingLaunchAction.TRAIN_PICKER)
            },
            onPickFromGallery = {
                showQuickSpotSheet = false
                navController.navigateToSpotting(SpottingLaunchAction.GALLERY)
            },
            onIdentifyLater = {
                showQuickSpotSheet = false
                navController.navigateToSpotting(SpottingLaunchAction.UNIDENTIFIED)
            },
            onDismiss = { showQuickSpotSheet = false },
        )
    }
}

@Composable
private fun TrainSammlerBottomBar(
    currentDestination: NavDestination?,
    onSelectDestination: (TopLevelDestination) -> Unit,
    onSpotClick: () -> Unit,
    onSpotLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = colors.borderSubtle,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BottomBarItem(
                    destination = TopLevelDestination.CATALOG,
                    selected = currentDestination.isDestinationSelected(TopLevelDestination.CATALOG),
                    onClick = { onSelectDestination(TopLevelDestination.CATALOG) },
                    modifier = Modifier.weight(1f),
                )
                BottomBarItem(
                    destination = TopLevelDestination.LOGBOOK,
                    selected = currentDestination.isDestinationSelected(TopLevelDestination.LOGBOOK),
                    onClick = { onSelectDestination(TopLevelDestination.LOGBOOK) },
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SpottingFabButton(
                        onClick = onSpotClick,
                        onLongClick = onSpotLongClick,
                    )
                }
                BottomBarItem(
                    destination = TopLevelDestination.BINGO,
                    selected = currentDestination.isDestinationSelected(TopLevelDestination.BINGO),
                    onClick = { onSelectDestination(TopLevelDestination.BINGO) },
                    modifier = Modifier.weight(1f),
                )
                BottomBarItem(
                    destination = TopLevelDestination.STATISTICS,
                    selected = currentDestination.isDestinationSelected(TopLevelDestination.STATISTICS),
                    onClick = { onSelectDestination(TopLevelDestination.STATISTICS) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val label = stringResource(destination.labelRes)
    val contentColor = if (selected) {
        colors.brandText
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                this.role = Role.Tab
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    if (selected) colors.brandFill.copy(alpha = 0.14f) else Color.Transparent,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpottingFabButton(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val spottingLabel = stringResource(R.string.nav_spotting)
    val shortTapLabel = stringResource(R.string.cd_spotting_short_tap)
    val longPressLabel = stringResource(R.string.cd_spotting_long_press)
    val hapticFeedback = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .size(56.dp)
            .clip(shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = shortTapLabel,
                onLongClickLabel = longPressLabel,
                onClick = onClick,
                onLongClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics {
                contentDescription = spottingLabel
                role = Role.Button
            },
        shape = shape,
        color = colors.brandFill,
        contentColor = Color.White,
        shadowElevation = 4.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TrainSammlerIcons.Plus,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
