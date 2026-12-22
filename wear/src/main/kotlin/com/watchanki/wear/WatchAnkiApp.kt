package com.watchanki.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.watchanki.wear.data.prefs.AppSettings
import com.watchanki.wear.ui.auth.LoginScreen
import com.watchanki.wear.ui.decks.DeckListScreen
import com.watchanki.wear.ui.decks.DeckListViewModel
import com.watchanki.wear.ui.settings.GestureCalibrationScreen
import com.watchanki.wear.ui.settings.GestureMappingScreen
import com.watchanki.wear.ui.settings.SettingsScreen
import com.watchanki.wear.ui.study.StudyScreen
import com.watchanki.wear.ui.study.StudyViewModel
import com.watchanki.wear.ui.theme.WatchAnkiTheme
import kotlinx.coroutines.launch

private object Routes {
    const val DECKS = "decks"
    const val STUDY = "study/{deckId}"
    const val LOGIN = "login"
    const val SETTINGS = "settings"
    const val GESTURE_MAPPING = "gesture_mapping"
    const val GESTURE_CALIBRATION = "gesture_calibration"

    fun study(deckId: Long): String = "study/$deckId"
}

@Composable
fun WatchAnkiApp(
    app: WatchAnkiApplication,
    initialStudyDeckId: Long?,
    onInitialStudyConsumed: () -> Unit,
) {
    WatchAnkiTheme {
        val navController = rememberSwipeDismissableNavController()
        val scope = rememberCoroutineScope()

        LaunchedEffect(initialStudyDeckId) {
            if (initialStudyDeckId != null) {
                navController.navigate(Routes.study(initialStudyDeckId)) {
                    launchSingleTop = true
                }
                onInitialStudyConsumed()
            }
        }

        SwipeDismissableNavHost(
            navController = navController,
            startDestination = Routes.DECKS,
        ) {
            composable(Routes.DECKS) {
                val factory = remember(app) {
                    DeckListViewModel.Factory(
                        repository = app.repository,
                        settingsStore = app.settingsStore,
                        credentialStore = app.credentialStore,
                    )
                }
                val vm: DeckListViewModel = viewModel(factory = factory)
                val state by vm.uiState.collectAsStateWithLifecycle()
                DeckListScreen(
                    state = state,
                    onOpenDeck = { deckId -> navController.navigate(Routes.study(deckId)) },
                    onToggleDeckCollapsed = vm::toggleDeckCollapsed,
                    onSync = vm::syncNow,
                    onFullSync = vm::confirmFullSync,
                    onOpenLogin = { navController.navigate(Routes.LOGIN) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                )
            }

            composable(
                route = Routes.STUDY,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val deckId = backStackEntry.arguments?.getLong("deckId") ?: 0L
                val factory = remember(app, deckId) {
                    StudyViewModel.Factory(
                        deckId = deckId,
                        repository = app.repository,
                        settingsStore = app.settingsStore,
                        gestureDispatcher = app.gestureDispatcher,
                    )
                }
                val vm: StudyViewModel = viewModel(
                    key = "study_$deckId",
                    factory = factory,
                )
                val state by vm.uiState.collectAsStateWithLifecycle()
                StudyScreen(
                    state = state,
                    resolveMediaFile = app.repository::resolveMediaFile,
                    hapticHelper = app.hapticHelper,
                    onShowAnswer = vm::showAnswer,
                    onRate = vm::answer,
                    onUndo = vm::undo,
                    onGestureInput = vm::onGestureInput,
                    onBackToDecks = { navController.popBackStack() },
                )
            }

            composable(Routes.LOGIN) {
                LoginScreen(
                    standaloneRepository = app.standaloneRepository,
                    onLoginSuccess = { navController.popBackStack() },
                )
            }

            composable(Routes.SETTINGS) {
                val settings by app.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
                val credentials by app.credentialStore.credentials.collectAsStateWithLifecycle()
                SettingsScreen(
                    settings = settings,
                    isAuthenticated = credentials != null,
                    username = credentials?.username,
                    onToggleHideHardAndEasy = { hide ->
                        scope.launch {
                            app.settingsStore.setHideHardAndEasy(hide)
                            if (hide) {
                                val scrubbed = app.gestureDispatcher.sanitizeMapping(settings.gestureMapping, true)
                                app.settingsStore.updateGestureMapping(scrubbed)
                            }
                        }
                    },
                    onToggleSyncMode = { mode ->
                        scope.launch { app.settingsStore.setSyncMode(mode) }
                    },
                    onToggleAutoPlayFront = { enabled ->
                        scope.launch { app.settingsStore.setAutoPlayAudioFront(enabled) }
                    },
                    onToggleAutoPlayBack = { enabled ->
                        scope.launch { app.settingsStore.setAutoPlayAudioBack(enabled) }
                    },
                    onToggleKeepScreenOn = { enabled ->
                        scope.launch { app.settingsStore.setKeepScreenOnStudying(enabled) }
                    },
                    onToggleImuGestures = { enabled ->
                        scope.launch { app.settingsStore.setImuGesturesEnabled(enabled) }
                    },
                    onOpenGestureMapping = { navController.navigate(Routes.GESTURE_MAPPING) },
                    onOpenCalibration = { navController.navigate(Routes.GESTURE_CALIBRATION) },
                    onOpenLogin = { navController.navigate(Routes.LOGIN) },
                    onSignOut = { app.standaloneRepository.signOut() },
                )
            }

            composable(Routes.GESTURE_MAPPING) {
                val settings by app.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
                GestureMappingScreen(
                    mapping = settings.gestureMapping,
                    hideHardAndEasy = settings.hideHardAndEasy,
                    onUpdateMapping = { updated ->
                        scope.launch { app.settingsStore.updateGestureMapping(updated) }
                    },
                )
            }

            composable(Routes.GESTURE_CALIBRATION) {
                val settings by app.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
                GestureCalibrationScreen(
                    settings = settings,
                    hapticHelper = app.hapticHelper,
                    onWristSideChange = { side ->
                        scope.launch { app.settingsStore.setWristSide(side) }
                    },
                    onPinchThresholdChange = { v ->
                        scope.launch { app.settingsStore.setPinchThreshold(v) }
                    },
                    onDoublePinchWindowChange = { ms ->
                        scope.launch { app.settingsStore.setDoublePinchWindowMs(ms) }
                    },
                    onWristTurnThresholdChange = { v ->
                        scope.launch { app.settingsStore.setWristTurnThresholdRadS(v) }
                    },
                )
            }
        }
    }
}
