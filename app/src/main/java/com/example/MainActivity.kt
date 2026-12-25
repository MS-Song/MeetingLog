package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.configureAppCheck
import com.example.data.model.CalendarEventMatch
import com.example.data.model.SpeakerProfile
import com.example.data.model.ThemePreference
import com.example.ui.screens.AutomationSecurityScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.KnowledgeHubScreen
import com.example.ui.screens.MeetingDetailScreen
import com.example.ui.screens.RecordingStudioScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.StartManualMeetingDialog
import com.example.ui.theme.SorokTheme
import com.example.viewmodel.SorokViewModel

private const val ROUTE_HOME = "home"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_KNOWLEDGE = "knowledge"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_RECORDING = "recording"
private const val ROUTE_DETAIL_PATTERN = "meeting/{meetingId}"

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopDestinations = listOf(
    TopDestination(ROUTE_HOME, R.string.nav_home, Icons.Rounded.AutoStories, Icons.Outlined.AutoStories),
    TopDestination(ROUTE_SEARCH, R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search),
    TopDestination(ROUTE_KNOWLEDGE, R.string.nav_knowledge, Icons.Rounded.Book, Icons.Outlined.Book),
    TopDestination(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (REQUIRED): Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val viewModel: SorokViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themePreference) {
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            SorokTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SorokAppShell(viewModel = viewModel)
                }
            }
        }
    }
}

private data class PendingRecordingStart(
    val title: String,
    val categoryId: Long?,
    val calendarEventId: String? = null,
    val fromAutoRoutine: Boolean = false
)

@Composable
private fun SorokAppShell(viewModel: SorokViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val speakers by viewModel.speakers.collectAsStateWithLifecycle()
    val glossary by viewModel.glossary.collectAsStateWithLifecycle()
    val styleSamples by viewModel.styleSamples.collectAsStateWithLifecycle()
    val calendarRules by viewModel.calendarRules.collectAsStateWithLifecycle()
    val meetings by viewModel.meetings.collectAsStateWithLifecycle()
    val allActionItems by viewModel.allActionItems.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val onlyDecisions by viewModel.onlyDecisions.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val hasCalendarPermission by viewModel.hasCalendarPermission.collectAsStateWithLifecycle()
    val upcomingCalendarEvents by viewModel.upcomingCalendarEvents.collectAsStateWithLifecycle()
    val pendingAutoEvent by viewModel.pendingAutoStartEvent.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val enrollmentState by viewModel.enrollmentState.collectAsStateWithLifecycle()
    val geminiTestState by viewModel.geminiTestState.collectAsStateWithLifecycle()
    val freeApiDiscoveryState by viewModel.freeApiDiscoveryState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var pendingStart by remember { mutableStateOf<PendingRecordingStart?>(null) }
    var pendingEnrollSpeaker by remember { mutableStateOf<SpeakerProfile?>(null) }
    var showQuickRecordDialog by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onCalendarPermissionResult(granted)
        if (!granted) {
            viewModel.showMessage("캘린더 권한이 거부되었습니다. 수동 녹음은 언제든 사용할 수 있습니다.")
        }
    }

    val audioPermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            val enrollTarget = pendingEnrollSpeaker
            if (enrollTarget != null) {
                pendingEnrollSpeaker = null
                viewModel.recordSpeakerVoiceSample(enrollTarget)
            } else {
                val startReq = pendingStart
                pendingStart = null
                if (startReq != null) {
                    viewModel.startRecordingSession(
                        title = startReq.title,
                        categoryId = startReq.categoryId,
                        calendarEventId = startReq.calendarEventId,
                        fromAutoRoutine = startReq.fromAutoRoutine
                    )
                    navController.navigate(ROUTE_RECORDING) {
                        launchSingleTop = true
                    }
                }
            }
        } else {
            pendingStart = null
            pendingEnrollSpeaker = null
            viewModel.showMessage("실시간 음성 인식 및 화자 학습을 위해 마이크 권한이 필요합니다.")
        }
    }

    fun requestMicAndStart(req: PendingRecordingStart) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            viewModel.startRecordingSession(
                title = req.title,
                categoryId = req.categoryId,
                calendarEventId = req.calendarEventId,
                fromAutoRoutine = req.fromAutoRoutine
            )
            navController.navigate(ROUTE_RECORDING) { launchSingleTop = true }
        } else {
            pendingStart = req
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            audioPermissionsLauncher.launch(perms.toTypedArray())
        }
    }

    fun requestMicAndEnroll(speaker: SpeakerProfile) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            viewModel.recordSpeakerVoiceSample(speaker)
        } else {
            pendingEnrollSpeaker = speaker
            audioPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME
    val isTopLevelRoute = TopDestinations.any { it.route == currentRoute }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && isTopLevelRoute) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                    TopDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(ROUTE_HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = { Text(stringResource(dest.labelRes)) },
                            modifier = Modifier.testTag("nav_rail_${dest.route}")
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail && isTopLevelRoute) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            TopDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(ROUTE_HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("nav_bar_${dest.route}")
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (currentRoute == ROUTE_HOME) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                if (recordingState.isActive) {
                                    navController.navigate(ROUTE_RECORDING) { launchSingleTop = true }
                                } else {
                                    showQuickRecordDialog = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = stringResource(R.string.cd_start_recording)
                                )
                            },
                            text = {
                                Text(if (recordingState.isActive) "녹음 화면 열기" else "회의 녹음")
                            },
                            containerColor = if (recordingState.isActive) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.primary,
                            contentColor = if (recordingState.isActive) MaterialTheme.colorScheme.onSecondary
                            else MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("fab_start_recording")
                        )
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                meetings = meetings,
                                categories = categories,
                                allActionItems = allActionItems,
                                upcomingEvents = upcomingCalendarEvents,
                                hasCalendarPermission = hasCalendarPermission,
                                isOnline = isOnline,
                                isHardwareEncrypted = viewModel.isHardwareEncrypted,
                                isRecordingActive = recordingState.isActive,
                                onRequestCalendarPermission = {
                                    calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                },
                                onRefreshCalendar = { viewModel.refreshCalendarMatches() },
                                onStartManualRecording = { title, catId ->
                                    requestMicAndStart(PendingRecordingStart(title, catId))
                                },
                                onStartCalendarRecording = { ev: CalendarEventMatch ->
                                    requestMicAndStart(
                                        PendingRecordingStart(
                                            title = ev.title,
                                            categoryId = ev.matchedCategoryId,
                                            calendarEventId = ev.eventId,
                                            fromAutoRoutine = true
                                        )
                                    )
                                },
                                onResumeActiveRecording = {
                                    navController.navigate(ROUTE_RECORDING) { launchSingleTop = true }
                                },
                                onOpenMeeting = { meetingId ->
                                    navController.navigate("meeting/$meetingId")
                                },
                                onEnhanceQueuedMeeting = { meetingId ->
                                    viewModel.enhanceMeetingWithGemini(meetingId)
                                    navController.navigate("meeting/$meetingId")
                                }
                            )
                        }

                        composable(ROUTE_SEARCH) {
                            SearchScreen(
                                query = searchQuery,
                                onlyDecisions = onlyDecisions,
                                results = searchResults,
                                onQueryChange = { viewModel.setSearchQuery(it) },
                                onToggleOnlyDecisions = { viewModel.setOnlyDecisions(it) },
                                onOpenMeeting = { meetingId ->
                                    navController.navigate("meeting/$meetingId")
                                }
                            )
                        }

                        composable(ROUTE_KNOWLEDGE) {
                            KnowledgeHubScreen(
                                styleSamples = styleSamples,
                                glossaryTerms = glossary,
                                speakers = speakers,
                                categories = categories,
                                enrollmentState = enrollmentState,
                                onImportStyleSample = { title, content ->
                                    viewModel.importStyleSample(title, content)
                                },
                                onDeleteStyleSample = { viewModel.deleteStyleSample(it) },
                                onAddGlossary = { term, aliases, desc ->
                                    viewModel.addGlossaryTerm(term, aliases, desc)
                                },
                                onDeleteGlossary = { viewModel.deleteGlossaryTerm(it) },
                                onAddSpeaker = { name, role, colorHex ->
                                    viewModel.addSpeakerProfile(name, role, colorHex)
                                },
                                onRecordSpeakerSample = { sp -> requestMicAndEnroll(sp) },
                                onDeleteSpeaker = { viewModel.deleteSpeakerProfile(it) },
                                onAddCategory = { name, colorHex, sections ->
                                    viewModel.addCategory(name, colorHex, sections)
                                },
                                onDeleteCategory = { viewModel.deleteCategory(it) }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            AutomationSecurityScreen(
                                settings = settings,
                                geminiTestState = geminiTestState,
                                freeApiDiscoveryState = freeApiDiscoveryState,
                                calendarRules = calendarRules,
                                categories = categories,
                                upcomingEvents = upcomingCalendarEvents,
                                hasCalendarPermission = hasCalendarPermission,
                                isHardwareEncrypted = viewModel.isHardwareEncrypted,
                                onRequestCalendarPermission = {
                                    calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                },
                                onAddCalendarRule = { keyword, catId ->
                                    viewModel.addCalendarRule(keyword, catId)
                                },
                                onToggleCalendarRule = { rule, enabled ->
                                    viewModel.toggleCalendarRule(rule, enabled)
                                },
                                onDeleteCalendarRule = { viewModel.deleteCalendarRule(it) },
                                onSetOfflineFirstSpeech = { viewModel.setOfflineFirstSpeech(it) },
                                onSetAutoEnhanceOnline = { viewModel.setAutoEnhanceWhenOnline(it) },
                                onSetCalendarAutoRoutine = { viewModel.setCalendarAutoRoutineEnabled(it) },
                                onSetThemePreference = { viewModel.setThemePreference(it) },
                                onSetAiProviderMode = { viewModel.setAiProviderMode(it) },
                                onSelectExternalProvider = { viewModel.selectExternalProvider(it) },
                                onSelectProviderModel = { providerId, model ->
                                    viewModel.setModelForProvider(providerId, model)
                                },
                                onSaveExternalProviderConfig = { providerId, key, model, endpoint ->
                                    viewModel.saveExternalProviderConfig(providerId, key, model, endpoint)
                                },
                                onClearExternalProviderKey = { viewModel.clearExternalProviderKey(it) },
                                onTestExternalProviderConnection = { providerId, key, model, endpoint ->
                                    viewModel.testExternalProviderConnection(providerId, key, model, endpoint)
                                },
                                onScanFreeApiProviders = { viewModel.scanFreeApiProviders() },
                                onDiscoverModelsForProvider = { providerId, draftKey, endpoint ->
                                    viewModel.discoverModelsForProvider(providerId, draftKey, endpoint)
                                }
                            )
                        }

                        composable(ROUTE_RECORDING) {
                            RecordingStudioScreen(
                                state = recordingState,
                                speakers = speakers,
                                categories = categories,
                                onNavigateBack = { navController.popBackStack() },
                                onTogglePause = { viewModel.togglePauseRecording() },
                                onStopAndSave = {
                                    viewModel.stopAndSaveRecording { savedMeetingId ->
                                        navController.navigate("meeting/$savedMeetingId") {
                                            popUpTo(ROUTE_RECORDING) { inclusive = true }
                                        }
                                    }
                                },
                                onAddBookmark = { viewModel.addTimestampBookmark() },
                                onToggleHighlightArm = { viewModel.toggleNextHighlight() },
                                onSelectActiveSpeaker = { viewModel.selectActiveSpeaker(it) },
                                onAddManualNote = { viewModel.addManualLiveNote(it) },
                                onToggleSegmentBookmark = { id ->
                                    viewModel.toggleLiveSegmentFlag(id, toggleBookmark = true)
                                },
                                onToggleSegmentHighlight = { id ->
                                    viewModel.toggleLiveSegmentFlag(id, toggleHighlight = true)
                                },
                                onReassignSegmentSpeaker = { id, sp ->
                                    viewModel.reassignLiveSegmentSpeaker(id, sp)
                                }
                            )
                        }

                        composable(
                            route = ROUTE_DETAIL_PATTERN,
                            arguments = listOf(navArgument("meetingId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val meetingId = backStackEntry.arguments?.getLong("meetingId") ?: 0L
                            val meetingFlow = remember(meetingId) { viewModel.repository.observeMeeting(meetingId) }
                            val segmentsFlow = remember(meetingId) { viewModel.repository.observeSegments(meetingId) }
                            val actionsFlow = remember(meetingId) { viewModel.repository.observeActionItems(meetingId) }

                            val meeting by meetingFlow.collectAsStateWithLifecycle(initialValue = null)
                            val segments by segmentsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                            val actionItems by actionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                            val category = remember(categories, meeting?.categoryId) {
                                categories.firstOrNull { it.id == meeting?.categoryId }
                            }

                            MeetingDetailScreen(
                                meeting = meeting,
                                category = category,
                                segments = segments,
                                actionItems = actionItems,
                                speakers = speakers,
                                aiState = aiState,
                                isOnline = isOnline,
                                aiProviderMode = settings.aiProviderMode,
                                externalProviderId = settings.externalProviderId,
                                onBack = {
                                    viewModel.clearAiState()
                                    navController.popBackStack()
                                },
                                onEnhanceWithGemini = { viewModel.enhanceMeetingWithGemini(it) },
                                onRegenerateLocal = { viewModel.regenerateLocalSummary(it) },
                                onToggleActionItem = { viewModel.toggleActionItem(it) },
                                onAddActionItem = { mId, task, assignee, due ->
                                    viewModel.addActionItem(mId, task, assignee, due)
                                },
                                onDeleteActionItem = { viewModel.deleteActionItem(it) },
                                onToggleSegmentBookmark = { viewModel.toggleSegmentBookmark(it) },
                                onToggleSegmentHighlight = { viewModel.toggleSegmentHighlight(it) },
                                onReassignSegmentSpeaker = { seg, sp ->
                                    viewModel.reassignSegmentSpeaker(seg, sp)
                                },
                                onDeleteMeeting = { mId ->
                                    viewModel.deleteMeeting(mId) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickRecordDialog) {
        StartManualMeetingDialog(
            categories = categories,
            onDismiss = { showQuickRecordDialog = false },
            onConfirm = { title, catId ->
                showQuickRecordDialog = false
                requestMicAndStart(PendingRecordingStart(title, catId))
            }
        )
    }

    // Automatic Calendar Routine Prompt when a matching scheduled meeting starts
    val autoEvent = pendingAutoEvent
    if (autoEvent != null && !recordingState.isActive) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissAutoStartPrompt(autoEvent.eventId) },
            title = { Text("예정된 회의가 시작되었습니다", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "캘린더 키워드 '${autoEvent.matchedRuleKeyword}' 규칙에 일치하는 '${autoEvent.title}' 일정이 시작되었습니다. 지금 바로 암호화 회의 녹음을 시작할까요?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        requestMicAndStart(
                            PendingRecordingStart(
                                title = autoEvent.title,
                                categoryId = autoEvent.matchedCategoryId,
                                calendarEventId = autoEvent.eventId,
                                fromAutoRoutine = true
                            )
                        )
                    },
                    modifier = Modifier.testTag("confirm_auto_calendar_start_button")
                ) {
                    Text("자동 녹음 시작")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissAutoStartPrompt(autoEvent.eventId) }) {
                    Text("건너뛰기")
                }
            }
        )
    }
}
