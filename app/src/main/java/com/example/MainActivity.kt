package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.PatternRepository
import com.example.haptics.VibrationEngine
import com.example.ui.AuthScreen
import com.example.ui.MotorScreen
import com.example.ui.PlaybackSource
import com.example.ui.SavedPatternsScreen
import com.example.ui.StudioEvent
import com.example.ui.StudioScreen
import com.example.ui.VibrationViewModel
import com.example.ui.theme.TitresimStudyoTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val titleResId: Int,
    val icon: ImageVector,
    val testTag: String
) {
    MOTOR(R.string.nav_motor, Icons.Rounded.Speed, "nav_tab_motor"),
    STUDIO(R.string.nav_studio, Icons.Rounded.Tune, "nav_tab_studio"),
    SAVED(R.string.nav_saved, Icons.Rounded.Bookmarks, "nav_tab_saved")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TitresimStudyoTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedStudioShell(
                currentUserId = user.uid
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VibrationViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VibrationViewModel(
                    repository = PatternRepository(db),
                    vibrationEngine = VibrationEngine(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    // Ensure phone motor stops cleanly when app goes into background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.stopAllPlayback()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopAllPlayback()
        }
    }

    val motorState by viewModel.motorState.collectAsStateWithLifecycle()
    val playbackSource by viewModel.playbackSource.collectAsStateWithLifecycle()
    val playheadStepIndex by viewModel.playheadStepIndex.collectAsStateWithLifecycle()
    val studioDraft by viewModel.studioDraft.collectAsStateWithLifecycle()
    val savedPatternsState by viewModel.savedPatternsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.MOTOR) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            val msgRes = when (event) {
                StudioEvent.SAVED -> R.string.snackbar_saved
                StudioEvent.UPDATED -> R.string.snackbar_updated
                StudioEvent.DELETED -> R.string.snackbar_deleted
                StudioEvent.MAX_STEPS_REACHED -> R.string.studio_max_steps_reached
                StudioEvent.EMPTY_PATTERN -> R.string.studio_empty_error
                StudioEvent.ERROR_GENERIC -> R.string.snackbar_error_generic
            }
            snackbarHostState.showSnackbar(context.getString(msgRes))
        }
    }

    BackHandler(enabled = currentTab != AppTab.MOTOR) {
        currentTab = AppTab.MOTOR
    }

    val screenTitle = when (currentTab) {
        AppTab.MOTOR -> stringResource(R.string.motor_title)
        AppTab.STUDIO -> stringResource(R.string.studio_title)
        AppTab.SAVED -> stringResource(R.string.saved_title)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = screenTitle,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        AnimatedVisibility(visible = playbackSource !is PlaybackSource.Idle) {
                            FilledTonalButton(
                                onClick = viewModel::stopAllPlayback,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .testTag("topbar_stop_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_stop_all))
                            }
                        }

                        IconButton(
                            onClick = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeSignOut = { viewModel.stopAllPlayback() }
                                )
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.action_sign_out)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.titleResId)
                                    )
                                },
                                label = { Text(stringResource(tab.titleResId)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.titleResId)
                                    )
                                },
                                label = { Text(stringResource(tab.titleResId)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        AppTab.MOTOR -> MotorScreen(
                            motorState = motorState,
                            playbackSource = playbackSource,
                            playheadStepIndex = playheadStepIndex,
                            onToggleMotor = viewModel::toggleLiveMotor,
                            onSpeedChange = viewModel::updateSpeedHz,
                            onIntensityChange = viewModel::updateIntensityPercent,
                            onContinuousModeChange = viewModel::setContinuousMode,
                            onTogglePreset = viewModel::togglePreset
                        )

                        AppTab.STUDIO -> StudioScreen(
                            draft = studioDraft,
                            playbackSource = playbackSource,
                            playheadStepIndex = playheadStepIndex,
                            onToggleRecording = viewModel::toggleRecording,
                            onPadPressDown = viewModel::onRecordPadPressDown,
                            onPadRelease = viewModel::onRecordPadRelease,
                            onAddStep = viewModel::addStudioStep,
                            onUpdateStep = viewModel::updateStudioStep,
                            onRemoveStep = viewModel::removeStudioStep,
                            onClearSteps = viewModel::clearStudioSteps,
                            onStartNewDraft = viewModel::startNewDraft,
                            onUpdateDraftMeta = { speed, loop, intensity ->
                                viewModel.updateDraftMeta(
                                    speedMultiplier = speed,
                                    repeatLoop = loop,
                                    defaultIntensityPercent = intensity
                                )
                            },
                            onTogglePreview = viewModel::toggleStudioPreview,
                            onSavePattern = { name, category, onDone ->
                                viewModel.saveStudioPattern(name, category) {
                                    onDone()
                                    currentTab = AppTab.SAVED
                                }
                            }
                        )

                        AppTab.SAVED -> SavedPatternsScreen(
                            patternsState = savedPatternsState,
                            searchQuery = searchQuery,
                            selectedFilter = libraryFilter,
                            playbackSource = playbackSource,
                            playheadStepIndex = playheadStepIndex,
                            onSearchChange = viewModel::updateSearchQuery,
                            onFilterChange = viewModel::updateLibraryFilter,
                            onTogglePlay = viewModel::toggleSavedPatternPlayback,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onEditPattern = { pattern ->
                                viewModel.loadPatternIntoStudio(pattern)
                                currentTab = AppTab.STUDIO
                            },
                            onDeletePattern = viewModel::deletePattern,
                            onCreateFirstClick = {
                                viewModel.startNewDraft()
                                currentTab = AppTab.STUDIO
                            }
                        )
                    }
                }
            }
        }
    }
}
