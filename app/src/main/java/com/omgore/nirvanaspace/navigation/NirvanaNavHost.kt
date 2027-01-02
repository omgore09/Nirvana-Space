package com.omgore.nirvanaspace.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.omgore.nirvanaspace.core.common.AppContainer
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.feature.audio.AudioScreen
import com.omgore.nirvanaspace.feature.audio.AudioViewModel
import com.omgore.nirvanaspace.feature.controls.ControlsScreen
import com.omgore.nirvanaspace.feature.controls.ControlsViewModel
import com.omgore.nirvanaspace.feature.devices.DeviceDetailsScreen
import com.omgore.nirvanaspace.feature.devices.DevicesScreen
import com.omgore.nirvanaspace.feature.devices.DevicesViewModel
import com.omgore.nirvanaspace.feature.home.HomeScreen
import com.omgore.nirvanaspace.feature.home.HomeViewModel
import com.omgore.nirvanaspace.feature.settings.SettingsScreen
import com.omgore.nirvanaspace.feature.settings.SettingsViewModel
import com.omgore.nirvanaspace.feature.voice.VoiceScreen
import com.omgore.nirvanaspace.feature.voice.VoiceViewModel

@Composable
fun NirvanaNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val extras = NirvanaTheme.extras
    val context = LocalContext.current

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(
            container.deviceRepository,
            container.audioRepository,
            container.currentSettings,
            onRequestFastPairProbe = { container.probeFastPairBatteryIfConnected(force = true) }
        )
    )
    val devicesViewModel: DevicesViewModel = viewModel(
        factory = DevicesViewModel.Factory(
            container.deviceRepository,
            container.settingsRepository,
            container.currentSettings,
            container.airohaRaceProbe
        )
    )
    val audioViewModel: AudioViewModel = viewModel(
        factory = AudioViewModel.Factory(
            container.audioRepository,
            container.equalizerController,
            container.settingsRepository,
            container.currentSettings
        )
    )
    val controlsViewModel: ControlsViewModel = viewModel(
        factory = ControlsViewModel.Factory(
            container.deviceRepository,
            container.settingsRepository,
            container.currentSettings,
            container.airohaRaceProbe
        )
    )
    val voiceViewModel: VoiceViewModel = viewModel(
        factory = VoiceViewModel.Factory(
            context.applicationContext,
            container.voiceAssistantController,
            container.ttsEngine,
            container.settingsRepository,
            container.currentSettings,
            onSyncCallMonitor = { container.syncCallStateMonitor() }
        )
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(container.settingsRepository, container.currentSettings)
    )

    // Stop foreground SpeechRecognizer whenever navigating away from the Voice tab
    LaunchedEffect(currentDestination?.route) {
        if (currentDestination?.route != NirvanaDestination.VOICE.route) {
            container.voiceAssistantController.stopListening()
        }
        if (currentDestination?.route != NirvanaDestination.DEVICES.route &&
            currentDestination?.route != NirvanaDestination.DEVICE_DETAILS_ROUTE
        ) {
            container.deviceRepository.stopDiscovery()
        }
    }

    val navigateTab: (NirvanaDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            val showBottomBar = NirvanaDestination.entries.any { it.route == currentDestination?.route }
            if (showBottomBar) {
                NirvanaBottomBar(
                    selectedRoute = currentDestination?.route,
                    onSelect = navigateTab
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            val animMs = extras.animDuration(220)
            NavHost(
                navController = navController,
                startDestination = NirvanaDestination.HOME.route,
                enterTransition = { fadeIn(animationSpec = tween(animMs)) },
                exitTransition = { fadeOut(animationSpec = tween(animMs)) },
                popEnterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(animMs)) +
                        fadeIn(tween(animMs))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(animMs)) +
                        fadeOut(tween(animMs))
                }
            ) {
                composable(NirvanaDestination.HOME.route) {
                    HomeScreen(
                        viewModel = homeViewModel,
                        onNavigateToDevices = { navigateTab(NirvanaDestination.DEVICES) },
                        onNavigateToAudio = { navigateTab(NirvanaDestination.AUDIO) },
                        onNavigateToControls = { navigateTab(NirvanaDestination.CONTROLS) },
                        onNavigateToSettings = { navigateTab(NirvanaDestination.SETTINGS) }
                    )
                }
                composable(NirvanaDestination.DEVICES.route) {
                    DevicesScreen(
                        viewModel = devicesViewModel,
                        onOpenDeviceDetails = { address ->
                            if (address.isNotBlank()) {
                                navController.navigate(NirvanaDestination.deviceDetailsRoute(Uri.encode(address)))
                            }
                        }
                    )
                }
                composable(
                    route = NirvanaDestination.DEVICE_DETAILS_ROUTE,
                    arguments = listOf(navArgument("address") { type = NavType.StringType })
                ) { entry ->
                    // Navigation Compose automatically URL-decodes route arguments once
                    val address = entry.arguments?.getString("address").orEmpty()
                    DeviceDetailsScreen(
                        address = address,
                        viewModel = devicesViewModel,
                        onBack = {
                            if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                navController.popBackStack()
                            }
                        }
                    )
                }
                composable(NirvanaDestination.AUDIO.route) {
                    AudioScreen(viewModel = audioViewModel)
                }
                composable(NirvanaDestination.CONTROLS.route) {
                    ControlsScreen(viewModel = controlsViewModel)
                }
                composable(NirvanaDestination.VOICE.route) {
                    VoiceScreen(viewModel = voiceViewModel)
                }
                composable(NirvanaDestination.SETTINGS.route) {
                    SettingsScreen(viewModel = settingsViewModel)
                }
            }
        }
    }
}

@Composable
private fun NirvanaBottomBar(
    selectedRoute: String?,
    onSelect: (NirvanaDestination) -> Unit
) {
    val extras = NirvanaTheme.extras
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = extras.surfaceLow.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, extras.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NirvanaDestination.entries.forEach { destination ->
                    val selected = selectedRoute == destination.route
                    val tint = if (selected) extras.accent else extras.textSecondary
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelect(destination) }
                            )
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 10.sp,
                                letterSpacing = 0.1.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
