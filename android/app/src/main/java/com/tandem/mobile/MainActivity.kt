package com.tandem.mobile

import android.os.Bundle
import android.app.TimePickerDialog
import android.app.DatePickerDialog
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.tandem.mobile.data.*
import com.tandem.mobile.notifications.WorkReminderScheduler
import com.tandem.mobile.notifications.WeeklyReminderRule
import com.tandem.mobile.notifications.WorkReminderSettings
import com.tandem.mobile.notifications.NotificationSoundChoice
import com.tandem.mobile.notifications.WorkAlarmPlaybackService
import com.tandem.mobile.notifications.WorkReminderPhase
import com.tandem.mobile.notifications.WorkReminderReceiver
import com.tandem.mobile.notifications.workReminderNotificationId
import com.tandem.mobile.ui.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import java.time.Instant
import android.media.MediaPlayer
import android.net.Uri
import android.content.Intent
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    // Bumped when an update notification is tapped while the app is running.
    private var openUpdatesRequest by androidx.compose.runtime.mutableIntStateOf(0)
    private val vm by viewModels<AppViewModel> {
        AppViewModelFactory(
            (application as TandemApplication).repository,
            (application as TandemApplication).tokens
        ) { itemKey, occurrenceDate ->
            // Explicit reopen supersedes the old Done completion (pending,
            // failed or synced) and cancels its queued work, so it cannot
            // complete the reopened item. Tasks supersede as a whole item;
            // planner reopens only that occurrence.
            if (occurrenceDate == null) {
                com.tandem.mobile.notifications.ReminderCompletionWorker.supersedeItem(applicationContext, itemKey)
            } else {
                com.tandem.mobile.notifications.ReminderCompletionWorker.supersedeOccurrence(applicationContext, itemKey, occurrenceDate)
            }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); handleWorkReminderOpen(intent); enableEdgeToEdge(); setContent { TandemApp(vm, intent?.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS, false) == true, intent?.getBooleanExtra(EXTRA_OPEN_LOCATION, false) == true, intent?.getBooleanExtra(EXTRA_OPEN_UPDATES, false) == true, openUpdatesRequest) } }
    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); setIntent(intent); handleWorkReminderOpen(intent); if (intent.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS, false)) vm.select("Notifications"); if (intent.getBooleanExtra(EXTRA_OPEN_LOCATION, false)) vm.select("Location"); if (intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false)) { vm.select("Settings"); openUpdatesRequest++ } }
    private fun handleWorkReminderOpen(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(EXTRA_STOP_WORK_ALARM, false) != true) return
        WorkAlarmPlaybackService.stop(this)
        val itemKey = intent.getStringExtra(WorkReminderReceiver.EXTRA_ITEM_KEY)
        val phase = runCatching { WorkReminderPhase.valueOf(intent.getStringExtra(WorkReminderReceiver.EXTRA_PHASE) ?: "") }.getOrNull()
        if (itemKey != null && phase != null) {
            NotificationManagerCompat.from(this).cancel(workReminderNotificationId(itemKey, phase))
        }
    }
    companion object {
        const val EXTRA_OPEN_NOTIFICATIONS = "tandem_open_notifications"
        const val EXTRA_OPEN_LOCATION = "tandem_open_location"
        const val EXTRA_OPEN_UPDATES = "tandem_open_updates"
        const val EXTRA_STOP_WORK_ALARM = "tandem_stop_work_alarm"
    }
}

@Composable private fun TandemApp(vm: AppViewModel, openNotifications: Boolean = false, openLocation: Boolean = false, openUpdates: Boolean = false, openUpdatesRequest: Int = 0) {
    val state by vm.state.collectAsStateWithLifecycle()
    val appContext = LocalContext.current
    LaunchedEffect(state.signedIn, state.accountId) {
        if (state.signedIn) {
            // Own tasks/planner/classes created elsewhere (admin, web,
            // another device) get local alarms on this phone too.
            com.tandem.mobile.notifications.SyncedReminderSyncWorker
                .enqueue(appContext.applicationContext)
            withContext(Dispatchers.IO) {
                com.tandem.mobile.notifications.ReminderCompletionWorker.recover(appContext.applicationContext)
            }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted) NotificationPromptStore.recordDismissed(appContext) }
    LaunchedEffect(openNotifications, state.signedIn, state.accessLoaded) { if (openNotifications && state.signedIn && state.accessLoaded) vm.select("Notifications") }
    LaunchedEffect(openLocation, state.signedIn, state.accessLoaded) { if (openLocation && state.signedIn && state.accessLoaded) vm.select("Location") }
    LaunchedEffect(openUpdates, state.signedIn, state.accessLoaded) { if (openUpdates && state.signedIn && state.accessLoaded) vm.select("Settings") }
    // Device-side sharing follows server consent; sign-out stops and clears it.
    SharingConsentSync(state)
    var lastNotificationAccount by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.signedIn) {
        if (state.signedIn) {
            state.accountId?.let { account ->
                if (lastNotificationAccount != null && lastNotificationAccount != account) NotificationManagerCompat.from(appContext).cancelAll()
                lastNotificationAccount = account
                com.tandem.mobile.notifications.PushTokenRegistrationWorker.enqueue(appContext)
            }
        } else if (lastNotificationAccount != null) {
            NotificationManagerCompat.from(appContext).cancelAll()
            lastNotificationAccount = null
        }
    }
    val appearanceSettings = remember(state.deviceAppearance) {
        state.deviceAppearance.let { TandemSettings(it.theme, it.accent, it.background, it.compact, it.reduceMotion) }
    }
    // Preview screens open on the plain page ground with a plain appbar;
    // only Focus (and login) keep a hero band. The status bar follows.
    val plainTop = state.signedIn && state.accessLoaded &&
        state.navigationModule != "Focus"
    TandemTheme(appearanceSettings, plainTop = plainTop, useSystemFont = state.deviceAppearance.useSystemFont) {
        TandemAppBackground {
        Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
            Box(Modifier.fillMaxSize()) {
                // First open / once after the update, per account on this
                // phone: permissions + explicit sharing agreement. Shown
                // only once sharing/me for this account has loaded, so a
                // slow server never traps the user on a blank gate.
                var onboardingDismissedFor by remember { mutableStateOf<Long?>(null) }
                val showOnboarding = onboardingDismissedFor != state.accountId &&
                    shouldShowSharingOnboarding(
                        signedIn = state.signedIn,
                        accountId = state.accountId,
                        sharingMeAccountId = state.sharingMe?.userId,
                        deviceOnboardingDone = state.accountId?.let {
                            com.tandem.mobile.sharing.SharingStore(appContext)
                                .onboardingDone(it)
                        } ?: true
                    )
                LaunchedEffect(state.signedIn, state.accountId, state.sharingMe?.userId) {
                    if (state.signedIn && state.sharingMe?.userId != state.accountId) {
                        vm.refreshSharingMe()
                    }
                }
                when {
                    !state.signedIn -> Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { LoginScreen(state, vm) }
                    !state.accessLoaded -> Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { AccessMatrixScreen(state, vm) }
                    showOnboarding -> Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                        SharingOnboardingScreen(state, vm) {
                            onboardingDismissedFor = state.accountId
                        }
                    }
                    else -> WorkspaceScreen(state, vm, openUpdates || openUpdatesRequest > 0, openUpdatesRequest) { if (android.os.Build.VERSION.SDK_INT >= 33) { NotificationPromptStore.recordAsked(appContext); notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) } else appContext.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, appContext.packageName)) }
                }
                // App-open notification prompt, independent of sharing
                // onboarding: skipping onboarding or completing it on
                // another phone must not leave this phone without the
                // permission reminders and alarms need. Cooldown and
                // permanent-denial handling live in the gate.
                NotificationPermissionPromptGate(
                    enabled = state.signedIn && state.accessLoaded && !showOnboarding
                )
                // Toasts float above everything, including the navigation bar.
                ToastHost(
                    message = state.toast,
                    onDismiss = vm::dismissToast,
                    modifier = Modifier.navigationBarsPadding()
                )
            }
        }
        }
    }
}

@Composable private fun AccessMatrixScreen(state: AppState, vm: AppViewModel) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.loading) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text("Sign-in confirmed. Checking your account access…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(state.error ?: "TANDEM could not verify your module access.", color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.refresh() }) { Text("Retry") }
            TextButton(onClick = { vm.logout() }) { Text("Sign out") }
        }
    }
}
@Composable private fun LoginScreen(state: AppState, vm: AppViewModel) {
    LoginScreenContent(state, vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun WorkspaceScreen(state: AppState, vm: AppViewModel, openUpdates: Boolean = false, openUpdatesRequest: Int = 0, requestNotificationPermission: () -> Unit) {
    val context = LocalContext.current
    // Staged auto-update: one controller per signed-in account. Members only
    // ever hold an approved offer; the Master Admin also sees pending builds.
    val updateScope = rememberCoroutineScope()
    val updateController = remember(state.accountId, state.role) {
        AppUpdateController(
            context,
            (context.applicationContext as TandemApplication).repository,
            updateScope,
            state.accountId ?: 0L,
            state.role
        )
    }
    LaunchedEffect(updateController) { updateController.checkOnOpen() }
    LaunchedEffect(openUpdates, openUpdatesRequest, updateController) {
        if (openUpdates) updateController.checkAndShow()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var distractionFree by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = distractionFree) { distractionFree = false }
    DisposableEffect(lifecycleOwner, state.navigationModule) {
        var backgrounded = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> backgrounded = true
                Lifecycle.Event.ON_RESUME -> if (backgrounded) {
                    backgrounded = false
                    vm.refresh(state.navigationModule)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val currentFocus = state.focus?.current
    var scheduledFocusId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(currentFocus?.id, currentFocus?.startedAt, currentFocus?.pausedAt, currentFocus?.pausedSeconds, currentFocus?.plannedSeconds) {
        scheduledFocusId?.takeIf { it != currentFocus?.id }?.let {
            com.tandem.mobile.notifications.FocusAlarmScheduler.markHandled(context, it)
            context.stopService(Intent(context, com.tandem.mobile.notifications.FocusAlarmPlaybackService::class.java))
        }
        val delaySeconds = currentFocus?.let { focusTimerDelaySeconds(it, Instant.now()) }
        if (currentFocus == null || delaySeconds == null) {
            currentFocus?.let { com.tandem.mobile.notifications.FocusTimerNotificationWorker.cancel(context, it.id) }
            scheduledFocusId = null
        } else {
            com.tandem.mobile.notifications.FocusTimerNotificationWorker.schedule(context, currentFocus, delaySeconds)
            scheduledFocusId = currentFocus.id
        }
    }
    val navController = rememberNavController()
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val appearance = LocalTandemAppearance.current
    val visibleModules = remember(state.role, state.moduleAccess) { availableWorkspaceModules(state.role, state.moduleAccess) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
    var accountMenu by remember { mutableStateOf(false) }
    val selectedRoute = navigationRoute(state.navigationModule, visibleModules)
        ?: visibleModules.firstOrNull()?.route
        ?: "no-access"
    val displayModule = state.navigationModule
    LaunchedEffect(state.navigationModule) { moreOpen = false }
    BackHandler(enabled = !distractionFree) {
        when (workspaceBackAction(
            currentBackStackEntry?.destination?.route,
            navController.previousBackStackEntry?.destination?.route,
            distractionFree
        )) {
            BackNavigationAction.DISMISS_FOCUS -> Unit // The dedicated Focus BackHandler owns this case.
            BackNavigationAction.POP_TO_PARENT -> {
                if (currentBackStackEntry?.destination?.route == "planner" && navController.previousBackStackEntry?.destination?.route == "calendar") vm.select("Calendar")
                navController.popBackStack(); moreOpen = false
            }
            BackNavigationAction.RETURN_TO_MORE -> {
                moreOpen = true
                navController.navigate(MORE_DESTINATION_ROUTE) { launchSingleTop = true }
            }
            BackNavigationAction.GO_TO_TODAY -> {
                moreOpen = false
                vm.select("Today")
                navController.navigate("today") {
                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            BackNavigationAction.CONFIRM_EXIT -> showExitConfirmation = true
        }
    }
    LaunchedEffect(selectedRoute, moreOpen) {
        if (moreOpen) return@LaunchedEffect
        if (navController.currentDestination?.route != selectedRoute) {
            navController.navigate(selectedRoute) {
                val moreRouteOnStack = navController.currentDestination?.route == MORE_DESTINATION_ROUTE
                if (moreRouteOnStack) popUpTo(MORE_DESTINATION_ROUTE) { saveState = true }
                else popUpTo(navController.graph.startDestinationId) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        if (!moreOpen && state.signedIn && state.accessLoaded) AuthDiagnostics.event("workspace_navigation", "navigation_completed")
    }
    fun openNotification(notice: NoticeDto) {
        val link = notice.link ?: return
        val uri = runCatching { java.net.URI(link) }.getOrNull() ?: return
        if (uri.isAbsolute || uri.rawUserInfo != null) return
        val path = uri.path ?: return
        val destination = notificationDestinationModule(link) ?: return
        if (!canOpenWorkspaceModule(destination, state.role, state.moduleAccess)) return
        if (destination == "Planner") {
            val date = uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("date=") }?.substringAfter('=')
                ?.let { runCatching { java.net.URLDecoder.decode(it, Charsets.UTF_8.name()) }.getOrNull() }
                ?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
            vm.openPlannerDate(date)
            navController.navigate("planner") { launchSingleTop = true }
            return
        }
        vm.select(destination)
        visibleModules.firstOrNull { it.label == destination }?.let { module -> navController.navigate(module.route) { launchSingleTop = true } }
    }
    var taskDialog by remember { mutableStateOf(false) }; var taskRefreshModule by remember { mutableStateOf("Tasks & Projects") }; var plannerDialog by remember { mutableStateOf(false) }; var plannerRefreshModule by remember { mutableStateOf("Planner") }; var plannerDefaultDate by remember { mutableStateOf(state.plannerDate) }; var plannerDefaultStart by remember { mutableStateOf("09:00") }; var plannerDefaultEnd by remember { mutableStateOf("10:00") }; var plannerToEdit by remember { mutableStateOf<PlannerDto?>(null) }; var habitDialog by remember { mutableStateOf(false) }; var habitToEdit by remember { mutableStateOf<HabitDto?>(null) }; var routineDialog by remember { mutableStateOf(false) }; var routineToEdit by remember { mutableStateOf<RoutineDto?>(null) }; var taskToEdit by remember { mutableStateOf<TaskDto?>(null) }
    var journalDialog by remember { mutableStateOf(false) }
    var knowledgeDialog by remember { mutableStateOf(false) }
    var captureDialog by remember { mutableStateOf(false) }
    var weeklyDialog by remember { mutableStateOf(false) }
    var learningDialog by remember { mutableStateOf(false) }
    var challengeDialog by remember { mutableStateOf(false) }
    var notebookDialog by remember { mutableStateOf(false) }; var passwordDialog by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    Scaffold(containerColor = Color.Transparent, bottomBar = if (distractionFree) ({ }) else ({
        val primaryModules = mobileNavigationModules(visibleModules)
        // The mockup floats the navigation as a rounded white bar with a hairline border,
        // sitting on the pale page ground rather than spanning the full width edge to edge.
        Surface(
            modifier = Modifier.navigationBarsPadding(),
            color = Color.Transparent,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .height(74.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            ) {
                primaryModules.forEach { module ->
                    val label = module.label
                    val allowed = canOpenWorkspaceModule(label, state.role, state.moduleAccess)
                    val selected = !moreOpen && state.navigationModule == label
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (allowed) {
                                moreOpen = false
                                vm.select(label)
                                navController.navigate(module.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        enabled = allowed,
                        icon = {
                            Icon(
                                iconFor(label),
                                contentDescription = label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = {
                            Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .28f),
                            disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .28f)
                        )
                    )
                }
                NavigationBarItem(
                    // More stays highlighted while a More-hub module (e.g. Focus) is open.
                    selected = moreOpen || primaryModules.none {
                        canonicalModuleLabel(it.label) == canonicalModuleLabel(state.navigationModule)
                    },
                    onClick = {
                        moreOpen = true
                        navController.navigate(MORE_DESTINATION_ROUTE) { launchSingleTop = true }
                    },
                    icon = {
                        BadgedBox(badge = { if (updateController.badge) Badge() }) {
                            Icon(
                                Icons.Default.MoreHoriz,
                                contentDescription = mobileBottomNavigationLabels.last() +
                                    if (updateController.badge) " (update ready)" else "",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    label = {
                        Text(mobileBottomNavigationLabels.last(), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    })) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            com.tandem.mobile.ui.ConnectionStatusBanner()
            state.error?.let { error ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = .85f))
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.ErrorOutline, null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        error,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    TextButton(onClick = { vm.refresh() }, enabled = !state.loading) {
                        Text("Retry", fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = vm::dismissError, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, "Dismiss", Modifier.size(17.dp))
                    }
                }
            }
            if (state.loading) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = .12f)
                )
            }
            NavHost(
                navController = navController, startDestination = selectedRoute, modifier = Modifier.weight(1f),
                enterTransition = { if (appearance.reduceMotion) EnterTransition.None else TandemMotion.forward().targetContentEnter },
                exitTransition = { if (appearance.reduceMotion) ExitTransition.None else TandemMotion.forward().initialContentExit },
                popEnterTransition = { if (appearance.reduceMotion) EnterTransition.None else TandemMotion.backward().targetContentEnter },
                popExitTransition = { if (appearance.reduceMotion) ExitTransition.None else TandemMotion.backward().initialContentExit }
            ) {
                composable("today") { if (canOpenWorkspaceModule("Today", state.role, state.moduleAccess)) OverviewScreen(state, vm,
                    onAddTask = { taskRefreshModule = "Today"; taskDialog = true },
                    onAddPlanner = { plannerRefreshModule = "Today"; plannerDefaultDate = state.overview?.date ?: state.plannerDate; plannerDefaultStart = "09:00"; plannerDefaultEnd = "10:00"; plannerToEdit = null; vm.loadPlannerOwners(); plannerDialog = true },
                    onAddPlannerAt = { start, end -> plannerRefreshModule = "Today"; plannerDefaultDate = state.overview?.date ?: state.plannerDate; plannerDefaultStart = start; plannerDefaultEnd = end; plannerToEdit = null; vm.loadPlannerOwners(); plannerDialog = true },
                    onEditTask = { taskToEdit = it },
                    onCapture = { captureDialog = true },
                    onStartFocus = { vm.startFocus("FOCUS", 25 * 60) }) else ModuleUnavailableScreen() }
                composable("tasks") { if (canOpenWorkspaceModule("Tasks & Projects", state.role, state.moduleAccess)) TasksScreen(state, vm, { taskDialog = true }, { taskToEdit = it }, state.moduleAccess["TASKS"]?.create == true) else ModuleUnavailableScreen() }
                composable("goals") { if (canOpenWorkspaceModule("Goals", state.role, state.moduleAccess)) GoalsScreen(state, vm) else ModuleUnavailableScreen() }
                composable("planner") { if (canOpenWorkspaceModule("Planner", state.role, state.moduleAccess)) PlannerScreen(state, vm,
                    onAdd = { plannerRefreshModule = "Planner"; plannerDefaultDate = state.plannerDate; plannerDefaultStart = "09:00"; plannerDefaultEnd = "10:00"; plannerToEdit = null; vm.loadPlannerOwners(); plannerDialog = true },
                    onAddAt = { date, time -> plannerRefreshModule = "Calendar"; plannerDefaultDate = date.toString(); plannerDefaultStart = time.toString(); plannerDefaultEnd = time.plusMinutes(30).toString(); plannerToEdit = null; vm.loadPlannerOwners(); plannerDialog = true },
                    onEdit = { item -> plannerRefreshModule = "Calendar"; plannerDefaultDate = item.date; plannerToEdit = item; plannerDialog = true },
                    onEditRoutine = { routine -> routineToEdit = routine; routineDialog = true },
                    canCreate = state.moduleAccess["PLANNER"]?.create == true) else ModuleUnavailableScreen() }
                composable("calendar") { if (canOpenWorkspaceModule("Calendar", state.role, state.moduleAccess)) CalendarWorkspaceScreen(state, vm,
                    onAdd = { plannerRefreshModule = "Calendar"; plannerDefaultDate = state.calendarDate; plannerDefaultStart = "09:00"; plannerDefaultEnd = "10:00"; plannerToEdit = null; vm.loadPlannerOwners(); plannerDialog = true },
                    onAddAt = { date, time -> plannerRefreshModule = "Calendar"; plannerDefaultDate = date.toString(); plannerDefaultStart = time.toString(); plannerDefaultEnd = time.plusMinutes(30).toString(); plannerToEdit = null; vm.loadPlannerOwners(); plannerDialog = true },
                    onEdit = { item -> plannerRefreshModule = "Calendar"; plannerDefaultDate = item.date; plannerToEdit = item; plannerDialog = true },
                    onEditRoutine = { routine -> routineToEdit = routine; routineDialog = true },
                    canCreate = state.moduleAccess["PLANNER"]?.create == true,
                    onOpenPlanner = { date -> vm.openPlannerDate(date); navController.navigate("planner") { launchSingleTop = true } }) else ModuleUnavailableScreen() }
                composable("habits") { if (canOpenWorkspaceModule("Habits & Routines", state.role, state.moduleAccess)) HabitsScreen(state, vm, { habitToEdit = null; habitDialog = true }, { routineToEdit = null; routineDialog = true }, { routineToEdit = it; routineDialog = true }, state.routineOwners.isNotEmpty(), { habitToEdit = it; habitDialog = true }) else ModuleUnavailableScreen() }
                composable("focus") { if (canOpenWorkspaceModule("Focus", state.role, state.moduleAccess)) FocusScreen(state, vm, state.moduleAccess["FOCUS"]?.create == true, state.moduleAccess["FOCUS"]?.edit == true, state.loading, state.error, distractionFree, { distractionFree = !distractionFree }, requestNotificationPermission) else ModuleUnavailableScreen() }
                composable("insights") { if (canOpenWorkspaceModule("Insights", state.role, state.moduleAccess)) InsightsScreen(state, vm) else ModuleUnavailableScreen() }
                composable("notifications") { if (canOpenWorkspaceModule("Notifications", state.role, state.moduleAccess)) NotificationsScreen(state, vm, requestNotificationPermission, ::openNotification) else ModuleUnavailableScreen() }
                composable("users") { if (canOpenWorkspaceModule("User Management", state.role, state.moduleAccess)) AdminScreen(state, vm) else ModuleUnavailableScreen() }
                composable("settings") { if (canOpenWorkspaceModule("Settings", state.role, state.moduleAccess)) SettingsScreen(state, vm, requestNotificationPermission, updateController) { passwordDialog = true } else ModuleUnavailableScreen() }
                composable("journal") { if (canOpenWorkspaceModule("Journal", state.role, state.moduleAccess)) JournalScreen(state, vm, { journalDialog = true }) else ModuleUnavailableScreen() }
                composable("knowledge") { if (canOpenWorkspaceModule("Knowledge", state.role, state.moduleAccess)) KnowledgeScreen(state, vm, { knowledgeDialog = true }) else ModuleUnavailableScreen() }
                composable("time-tracking") { if (canOpenWorkspaceModule("Time Tracking", state.role, state.moduleAccess)) TimeTrackingScreen(state, vm) else ModuleUnavailableScreen() }
                composable("quick-capture") { if (canOpenWorkspaceModule("Quick Capture", state.role, state.moduleAccess)) QuickCaptureScreen(state, vm, { captureDialog = true }) else ModuleUnavailableScreen() }
                composable("weekly-plan") { if (canOpenWorkspaceModule("Weekly Plan", state.role, state.moduleAccess)) WeeklyPlanScreen(state, vm, { weeklyDialog = true }) else ModuleUnavailableScreen() }
                composable("learning") { if (canOpenWorkspaceModule("Learning", state.role, state.moduleAccess)) LearningScreen(state, vm, { learningDialog = true }) else ModuleUnavailableScreen() }
                composable("achievements") { if (canOpenWorkspaceModule("Achievements", state.role, state.moduleAccess)) AchievementsScreen(state, vm) else ModuleUnavailableScreen() }
                composable("challenges") { if (canOpenWorkspaceModule("Challenges", state.role, state.moduleAccess)) ChallengesScreen(state, vm, { challengeDialog = true }) else ModuleUnavailableScreen() }
                composable("study-notebook") { if (canOpenWorkspaceModule("Study Notebook", state.role, state.moduleAccess)) StudyNotebookScreen(state, vm, { notebookDialog = true }) else ModuleUnavailableScreen() }
                composable("location") { if (canOpenWorkspaceModule("Location", state.role, state.moduleAccess)) LocationMapScreen(state, vm) else ModuleUnavailableScreen() }
                composable("screen-time") { if (canOpenWorkspaceModule("Screen Time", state.role, state.moduleAccess)) ScreenTimeScreen(state, vm) else ModuleUnavailableScreen() }
                composable("people") { if (canOpenWorkspaceModule("People", state.role, state.moduleAccess)) PeopleScreen(state, vm) else ModuleUnavailableScreen() }
                composable(MORE_DESTINATION_ROUTE) { MoreModulesScreen(moreWorkspaceModules(visibleModules), state.navigationModule, updateController.badge) { module ->
                    if (canOpenWorkspaceModule(module.label, state.role, state.moduleAccess)) {
                        moreOpen = false
                        vm.select(module.label)
                        navController.navigate(module.route) { popUpTo(MORE_DESTINATION_ROUTE) { saveState = true }; launchSingleTop = true }
                    }
                } }
                composable("no-access") { ModuleUnavailableScreen() }
            }
        }
    }
    if (!distractionFree) {
        // Planned preview design: no app bar. Theme / notifications / account sit
        // inside each screen's gradient hero, top-right, as frosted 42dp tiles
        // aligned to the hero's 20dp padding; heroes reserve the top space.
        // Today (preview v2) opens on the plain page ground instead of a hero,
        // so there the tiles take surface colours — white frosted icons would
        // vanish on the light ground. Gradient mode keeps the frosted tiles,
        // because its ground is deep.
        val plainTodayTop = selectedRoute != "focus" &&
            appearance.mode != TandemColorMode.GRADIENT
        val overlayTileColor = if (plainTodayTop) MaterialTheme.colorScheme.surface else Color.White.copy(alpha = .18f)
        val overlayTileBorder = if (plainTodayTop) MaterialTheme.colorScheme.outlineVariant else Color.White.copy(alpha = .30f)
        val overlayIconTint = if (plainTodayTop) MaterialTheme.colorScheme.onSurface else Color.White
        Row(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 10.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(14.dp), color = overlayTileColor, border = BorderStroke(1.dp, overlayTileBorder)) {
                IconButton(onClick = { vm.updateAppearance(theme = nextTheme(state.deviceAppearance.theme)) }, modifier = Modifier.size(42.dp)) {
                    val theme = state.deviceAppearance.theme.uppercase()
                    val themeIcon = when (theme) {
                        "LIGHT" -> Icons.Default.LightMode
                        "DARK" -> Icons.Default.DarkMode
                        "GRADIENT" -> Icons.Default.Palette
                        else -> Icons.Default.SettingsBrightness
                    }
                    Icon(themeIcon, contentDescription = "Change light/dark mode · ${theme.lowercase()}", tint = overlayIconTint, modifier = Modifier.size(21.dp))
                }
            }
            if (visibleModules.any { it.label == "Notifications" }) Surface(shape = RoundedCornerShape(14.dp), color = overlayTileColor, border = BorderStroke(1.dp, overlayTileBorder)) {
                IconButton(onClick = { visibleModules.firstOrNull { it.label == "Notifications" }?.let { moreOpen = false; vm.select(it.label); navController.navigate(it.route) { launchSingleTop = true } } }, modifier = Modifier.size(42.dp)) { BadgedBox(badge = { if (state.notificationUnread > 0) Badge { Text(if (state.notificationUnread > 9) "9+" else state.notificationUnread.toString()) } }) { Icon(Icons.Default.NotificationsNone, "Notifications", tint = overlayIconTint, modifier = Modifier.size(21.dp)) } }
            }
            Box {
                Surface(shape = RoundedCornerShape(14.dp), color = overlayTileColor, border = BorderStroke(1.dp, overlayTileBorder)) {
                    IconButton(onClick = { accountMenu = true }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.AccountCircle, "Account options", tint = overlayIconTint, modifier = Modifier.size(21.dp)) }
                }
                DropdownMenu(expanded = accountMenu, onDismissRequest = { accountMenu = false }) {
                    Text(state.displayName, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    if (visibleModules.any { it.label == "Settings" }) DropdownMenuItem(text = { Text("Settings") }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = {
                        accountMenu = false
                        visibleModules.firstOrNull { it.label == "Settings" }?.let { module -> moreOpen = false; vm.select(module.label); navController.navigate(module.route) { launchSingleTop = true } }
                    })
                    DropdownMenuItem(text = { Text("Refresh data") }, leadingIcon = { Icon(Icons.Default.Refresh, null) }, onClick = { accountMenu = false; vm.refresh() })
                    DropdownMenuItem(text = { Text("Sign out") }, leadingIcon = { Icon(Icons.Default.Logout, null) }, onClick = { accountMenu = false; vm.logout() })
                }
            }
        }
    }
    }
    if (taskDialog) CreateTaskDialog(timezone = state.timezone, saving = state.loading, error = state.error, onDismiss = { taskDialog = false }, onCreate = { title, category, priority, date, onSaved ->
        vm.createTask(title, category, priority, date, taskRefreshModule) { id -> onSaved(id); taskDialog = false }
    })
    taskToEdit?.let { selected -> EditTaskDialog(selected, state.timezone, { taskToEdit = null }, saving = state.loading, error = state.error) { value, onSaved ->
        vm.updateTask(selected.id, value) { id -> onSaved(id); taskToEdit = null }
    } }
    if (plannerDialog) PlannerEditorDialog(plannerToEdit, plannerDefaultDate, plannerDefaultStart, plannerDefaultEnd, state.plannerOwners, state.accountId, state.timezone, { plannerDialog = false; plannerToEdit = null }, saving = state.loading, error = state.error) { id, ownerId, request, onSaved ->
        vm.savePlanner(id, request, ownerId, plannerRefreshModule) { savedId -> onSaved(savedId); plannerDialog = false; plannerToEdit = null }
    }
    if (habitDialog) HabitEditorDialog(habitToEdit, state.timezone, state.routineOwners, state.accountId, { habitDialog = false; habitToEdit = null }) { ownerId, request -> habitToEdit?.let { vm.updateHabit(it.id, request) } ?: vm.createHabit(request, ownerId); habitDialog = false; habitToEdit = null }
    val routineContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    if (routineDialog) CreateRoutineDialog(routineToEdit, state.routineOwners, state.accountId, { routineDialog = false; routineToEdit = null }) { request, ownerId, settings, sound ->
        val appContext = routineContext
        val onSaved: (Long) -> Unit = { id ->
            if (ownerId == state.accountId) {
                val zone = state.timezone ?: "Asia/Dhaka"
                WorkReminderScheduler.scheduleWeekly(appContext, request.subject, WeeklyReminderRule(
                    "routine:$id", request.weekday, request.start, request.end, zone, settings, sound))
            }
        }
        routineToEdit?.let {
            if (state.module == "Planner") vm.updateRoutineFromPlanner(it.id, request, onSaved)
            else vm.updateRoutine(it.id, request, onSaved)
        } ?: vm.createRoutine(request, ownerId, onSaved)
        routineDialog = false; routineToEdit = null
    }
    AppUpdateDialog(updateController)
    if (passwordDialog) ChangePasswordDialog({ passwordDialog = false }) { current, next -> vm.changePassword(current, next); passwordDialog = false }
    if (state.signedIn && state.mustChangePassword) ChangePasswordDialog({ }) { current, next -> vm.changePassword(current, next) }
    if (journalDialog) JournalEditorDialog(onDismiss = { journalDialog = false }) { date, title, content, mood ->
        vm.createJournalEntry(date, title, content, mood, true); journalDialog = false
    }
    if (knowledgeDialog) KnowledgeEditorDialog(onDismiss = { knowledgeDialog = false }) { value ->
        vm.createKnowledgeItem(value); knowledgeDialog = false
    }
    if (captureDialog) QuickCaptureEditorDialog(onDismiss = { captureDialog = false }) { type, title, details ->
        vm.createQuickCapture(type, title, details); captureDialog = false
    }
    if (weeklyDialog) WeeklyPlanEditorDialog(state.weeklyPlan, onDismiss = { weeklyDialog = false }) { value ->
        vm.saveWeeklyPlan(value); weeklyDialog = false
    }
    if (learningDialog) LearningPathEditorDialog(onDismiss = { learningDialog = false }) { value ->
        vm.createLearningPath(value); learningDialog = false
    }
    if (challengeDialog) ChallengeEditorDialog(onDismiss = { challengeDialog = false }) { value ->
        vm.createChallenge(value); challengeDialog = false
    }
    if (notebookDialog) StudyNotebookEditorDialog(onDismiss = { notebookDialog = false }) { title ->
        vm.createStudyNotebook(title); notebookDialog = false
    }
    if (showExitConfirmation) TandemPopup(
        onDismissRequest = { showExitConfirmation = false },
        title = { Text("Exit TANDEM?") },
        text = { Text("Do you want to close the app?") },
        confirmButton = { TextButton(onClick = { showExitConfirmation = false; (context as? android.app.Activity)?.finish() }) { Text("Exit") } },
        dismissButton = { TextButton(onClick = { showExitConfirmation = false }) { Text("Stay") } }
    )
}

@Composable private fun ModuleUnavailableScreen() = PageColumn {
    ModuleHeading("Module unavailable", "Access is checked by the server and refreshed when module permissions change.")
    EmptyCard("You do not have View permission for this module. Access may have changed; refresh or contact your administrator.")
}


@Composable private fun GoalsScreen(state: AppState, vm: AppViewModel) = PageColumn {
    val canCreate = state.moduleAccess["GOALS"]?.create == true
    var title by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Personal") }
    var targetDate by rememberSaveable { mutableStateOf("") }
    var progressMode by rememberSaveable { mutableStateOf("MANUAL") }
    var pendingDelete by remember { mutableStateOf<GoalDto?>(null) }
    var milestoneGoal by remember { mutableStateOf<GoalDto?>(null) }
    var editingMilestone by remember { mutableStateOf<Pair<GoalDto, GoalMilestoneDto>?>(null) }
    var pendingMilestoneDelete by remember { mutableStateOf<GoalMilestoneDto?>(null) }
    var milestoneTitle by rememberSaveable { mutableStateOf("") }
    var milestoneDescription by rememberSaveable { mutableStateOf("") }
    var milestoneDate by rememberSaveable { mutableStateOf("") }
    ModuleHeading("Goals", "Progress you can see move, milestone by milestone.")
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    ModuleSummaryStrip("Visible goals", listOf(
        "Goals" to state.goals.size.toString(),
        "Milestones" to state.goals.sumOf { it.milestones.size }.toString(),
        "Completed" to state.goals.sumOf { goal -> goal.milestones.count { it.completed } }.toString()
    ))
    if (canCreate) {
        PreviewSectionHead("New goal")
        DashboardPanel("Create a goal", "Set a clear target and update its progress over time.") {
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Goal title") }, singleLine = true)
            OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Category") }, singleLine = true)
            OutlinedTextField(targetDate, { targetDate = it }, Modifier.fillMaxWidth(), label = { Text("Target date (YYYY-MM-DD, optional)") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("MANUAL" to "Manual progress", "MILESTONES" to "Milestone progress").forEach { (mode, label) ->
                    FilterChip(selected = progressMode == mode, onClick = { progressMode = mode }, label = { Text(label) })
                }
            }
            Button(onClick = {
                val date = targetDate.trim().takeIf { it.isNotEmpty() }
                if (title.isNotBlank() && category.isNotBlank() && (date == null || runCatching { LocalDate.parse(date) }.isSuccess)) {
                    vm.createGoal(GoalCreate(title.trim(), null, category.trim(), "CUSTOM", date, progressMode = progressMode)); title = ""; targetDate = ""
                }
            }, enabled = !state.loading && title.isNotBlank() && category.isNotBlank()) { Text("Create goal") }
        }
    }
    PreviewSectionHead("Your goals", count = "${state.goals.size} visible")
    if (state.loading && state.goals.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.goals.isEmpty() && !state.loading) EmptyCard("No visible goals yet. Create one above and its progress will live here.")
    state.goals.forEachIndexed { goalIndex, goal ->
        var progress by remember(goal.id, goal.progress) { mutableFloatStateOf(goal.progress.toFloat()) }
        TandemCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    PreviewTileIcon(Icons.Default.Flag, goalIndex)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(goal.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("${goal.ownerName} · ${goal.category}${goal.targetDate?.let { " · Target $it" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    PreviewChipLabel("${progress.toInt()}%", previewAccent(goalIndex))
                }
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 100f) / 100f }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = previewAccent(goalIndex), trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(goal.status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (goal.milestones.isNotEmpty()) Text("${goal.milestones.count { it.completed }} of ${goal.milestones.size} milestones", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                if (goal.progressMode == "MILESTONES") Text("Progress is calculated from milestones.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (goal.canEdit && goal.progressMode != "MILESTONES") {
                    Slider(value = progress, onValueChange = { progress = it }, valueRange = 0f..100f, steps = 99)
                    Button(onClick = { vm.updateGoalProgress(goal.id, progress.toInt()) }, enabled = !state.loading) { Text("Save progress") }
                }
                if (goal.canCreate) OutlinedButton(onClick = { milestoneGoal = goal; editingMilestone = null; milestoneTitle = ""; milestoneDescription = ""; milestoneDate = "" }) { Icon(Icons.Default.Add, null, Modifier.size(16.dp)); Text("Add milestone") }
                if (goal.milestones.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("MILESTONES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    goal.milestones.forEach { milestone ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(checked = milestone.completed, onCheckedChange = { if (!milestone.completed && milestone.canEdit) vm.completeGoalMilestone(milestone.id) }, enabled = milestone.canEdit && !milestone.completed)
                            Column(Modifier.weight(1f)) {
                                Text(milestone.title, style = MaterialTheme.typography.bodyMedium, textDecoration = if (milestone.completed) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                                val detail = listOfNotNull(milestone.targetDate, milestone.description?.takeIf(String::isNotBlank)).joinToString(" · ")
                                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (milestone.canEdit) TextButton(onClick = { editingMilestone = goal to milestone; milestoneGoal = goal; milestoneTitle = milestone.title; milestoneDescription = milestone.description.orEmpty(); milestoneDate = milestone.targetDate.orEmpty() }) { Text("Edit") }
                            if (milestone.canDelete) TextButton(onClick = { pendingMilestoneDelete = milestone }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                if (goal.canDelete) TextButton(onClick = { pendingDelete = goal }) { Text("Move to Trash", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    milestoneGoal?.let { goal -> TandemPopup(
        onDismissRequest = { milestoneGoal = null; editingMilestone = null },
        title = { Text(if (editingMilestone == null) "Add milestone" else "Edit milestone") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(milestoneTitle, { milestoneTitle = it }, label = { Text("Title") }, singleLine = true)
            OutlinedTextField(milestoneDescription, { milestoneDescription = it }, label = { Text("Description (optional)") })
            OutlinedTextField(milestoneDate, { milestoneDate = it }, label = { Text("Target date (YYYY-MM-DD, optional)") }, singleLine = true)
        } },
        confirmButton = { TextButton(onClick = {
            val date = milestoneDate.trim().takeIf(String::isNotEmpty)
            if (milestoneTitle.isNotBlank() && (date == null || runCatching { LocalDate.parse(date) }.isSuccess)) {
                val request = GoalMilestoneWrite(milestoneTitle.trim(), milestoneDescription.trim().ifBlank { null }, date)
                editingMilestone?.second?.id?.let { vm.updateGoalMilestone(it, request) } ?: vm.createGoalMilestone(goal.id, request)
                milestoneGoal = null; editingMilestone = null
            }
        }, enabled = milestoneTitle.isNotBlank() && !state.loading) { Text("Save") } },
        dismissButton = { TextButton(onClick = { milestoneGoal = null; editingMilestone = null }) { Text("Cancel") } }
    ) }
    pendingMilestoneDelete?.let { milestone -> TandemPopup(onDismissRequest = { pendingMilestoneDelete = null },
        title = { Text("Delete milestone?") }, text = { Text("${milestone.title} will be removed from this goal.") },
        confirmButton = { TextButton(onClick = { vm.deleteGoalMilestone(milestone.id); pendingMilestoneDelete = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { pendingMilestoneDelete = null }) { Text("Cancel") } }) }
    pendingDelete?.let { goal -> TandemPopup(onDismissRequest = { pendingDelete = null },
        title = { Text("Move goal to Trash?") }, text = { Text("${goal.title} will be soft-deleted and can be restored by its owner or the administrator.") },
        confirmButton = { TextButton(onClick = { vm.deleteGoal(goal.id); pendingDelete = null }) { Text("Move to Trash") } },
        dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }) }
}


@Composable private fun MoreModulesScreen(modules: List<WorkspaceModule>, currentModule: String, updateBadge: Boolean = false, onOpen: (WorkspaceModule) -> Unit) = PageColumn {
    ModuleHeading("More", "Every TANDEM module, plus appearance and motion.")
    PreviewSectionHead("All modules", count = "${modules.size} available")
    if (modules.isEmpty()) EmptyCard("No modules are currently available. Refresh access or contact your administrator.")
    modules.chunked(2).forEachIndexed { rowIndex, rowModules ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            rowModules.forEachIndexed { columnIndex, module ->
                val index = rowIndex * 2 + columnIndex
                val detail = when (module.label) {
                    "Focus" -> "Pomodoro sessions and deep work"
                    "Habits & Routines" -> "Streaks, check-ins and weekly classes"
                    "Goals" -> "Milestones and visible progress"
                    "Insights" -> "Focus, tasks and habit trends"
                    "Notifications" -> "Reminders and account updates"
                    "Journal" -> "Private by default"
                    "Knowledge" -> "Notes you can search"
                    "Time Tracking" -> "Where the hours actually go"
                    "Quick Capture" -> "Catch it, sort it later"
                    "Weekly Plan" -> "The week on one page"
                    "Learning" -> "Paths, topics and progress"
                    "Achievements" -> "Badges and milestones earned"
                    "Challenges" -> "Shared challenges with your workspace"
                    "Study Notebook" -> "Notes by subject"
                    "Location" -> "Live map, only while you share"
                    "Screen Time" -> "App usage you choose to share"
                    "People" -> "Members shared with you, by category"
                    "User Management" -> "Members, roles and sharing access"
                    "Settings" -> "Appearance, motion, sounds and privacy"
                    else -> "Open ${module.label.lowercase()} tools and details"
                }
                val selected = module.label == currentModule
                PressableCard(
                    modifier = Modifier.weight(1f).heightIn(min = 118.dp),
                    onClick = { onOpen(module) },
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f) else MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PreviewTileIcon(iconFor(module.label), index)
                            if (updateBadge && module.label == "Settings") {
                                Text("Update ready", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(module.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (rowModules.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}


@Composable private fun ModuleHeading(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    // Preview plain appbar: kicker + title + subtitle on the page ground,
    // in the same row as the overlaid action tiles (end reserve keeps type
    // clear of them). The old full-bleed gradient hero band was not in the
    // approved preview and made every screen look unchanged.
    val kicker = when (title) {
        "Today" -> "Your day"
        "More" -> "TANDEM"
        "Habits & Routines" -> "Consistency"
        "Goals" -> "Direction"
        "Insights" -> "Analytics"
        "Notifications" -> "Inbox"
        "Settings" -> "TANDEM"
        "User Management" -> "Workspace"
        "Tasks & Projects" -> "Workspace"
        "Planner" -> "Your daily plan"
        "Calendar" -> "Month at a glance"
        "Focus" -> "Focus room"
        "Location" -> "Sharing"
        "Screen Time" -> "Sharing"
        else -> "TANDEM"
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp))
        Column(Modifier.fillMaxWidth().padding(end = 150.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(kicker.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = .96.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
        }
        subtitle?.takeIf(String::isNotBlank)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------
// Preview layout primitives (private to this file). These mirror the preview's
// section heads, navy KPI tiles, tinted icon tiles and timeline block rows so
// every screen in this file is assembled from the same structure.
// ---------------------------------------------------------------------------

/** Rotating preview accent: primary, info teal, secondary, amber (now/due soon — never red). */
@Composable private fun previewAccent(index: Int): Color = when (index.mod(4)) {
    0 -> MaterialTheme.colorScheme.primary
    1 -> MaterialTheme.colorScheme.tertiary
    2 -> MaterialTheme.colorScheme.secondary
    else -> rememberTandemSurfaceTokens().amberText
}

/**
 * Preview project-tile gradients, in the same rotation as [previewAccent], derived from the
 * active palette so the tiles repaint with the chosen theme instead of staying Ocean/Violet.
 */
@Composable private fun previewGradient(index: Int): Brush {
    val palette = tandemPaletteFor(LocalTandemAppearance.current.accent)
    val tokens = rememberTandemSurfaceTokens()
    val tertiary = MaterialTheme.colorScheme.tertiary
    return remember(palette, tokens, tertiary, index) {
        Brush.linearGradient(
            when (index.mod(4)) {
                0 -> palette.gradient
                1 -> listOf(tokens.infoText, tertiary, tokens.infoText)
                2 -> listOf(palette.gradient[0], palette.secondary, palette.gradient[2])
                else -> listOf(tokens.amberText, tokens.amberFill, tokens.amberFill)
            }
        )
    }
}

/** Tinted rounded icon tile (preview `.tile2` / hub tile). */
@Composable private fun PreviewTileIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, index: Int, size: androidx.compose.ui.unit.Dp = 42.dp) {
    val accent = previewAccent(index)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha = .14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(size * .5f))
    }
}

/** Small tinted status/count pill (preview `.tagchip` / `.ev-type`). */
@Composable private fun PreviewChipLabel(label: String, accent: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = .13f)) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Preview section head: bold title, optional count pill, optional trailing action. */
@Composable private fun PreviewSectionHead(title: String, count: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        count?.let { PreviewChipLabel(it, MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Navy KPI tile (preview `.kpi`): sky icon, big value, uppercase label. */
@Composable private fun PreviewKpiTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color? = null
) {
    val tokens = rememberTandemSurfaceTokens()
    val accentColor = accent ?: tokens.heroKicker
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(tokens.navy)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(17.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = .7.sp, color = tokens.heroKicker, maxLines = 2)
    }
}

/**
 * Preview timeline block row: time gutter, coloured rail, title/subtitle and a
 * trailing duration/status chip. [actions] renders under the subtitle so the
 * existing complete/edit/delete controls keep working inside the row.
 */
@Composable private fun PreviewBlockRow(
    time: String,
    timeMeta: String,
    accent: Color,
    title: String,
    subtitle: String,
    chip: String? = null,
    modifier: Modifier = Modifier,
    titleDecoration: androidx.compose.ui.text.style.TextDecoration? = null,
    actions: @Composable () -> Unit = {}
) {
    TandemCard(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                Modifier.width(56.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(time, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                if (timeMeta.isNotBlank()) Text(timeMeta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            Box(
                Modifier.width(4.dp).fillMaxHeight().clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(accent.copy(alpha = .55f), accent)))
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textDecoration = titleDecoration)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                actions()
            }
            chip?.let { PreviewChipLabel(it, accent) }
        }
    }
}

/** Minutes since midnight for a "HH:mm" string, or [Int.MAX_VALUE] when unparseable. */
private fun minutesOfDay(value: String?): Int =
    runCatching { LocalTime.parse(value?.take(5)).toSecondOfDay() / 60 }.getOrDefault(Int.MAX_VALUE)

/** Preview duration chip text ("45m", "2h", "1h 30m") from two "HH:mm" strings. */
private fun durationLabel(start: String?, end: String?): String {
    val from = minutesOfDay(start)
    val to = minutesOfDay(end)
    if (from == Int.MAX_VALUE || to == Int.MAX_VALUE || to <= from) return ""
    val minutes = to - from
    return when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}


/** Countdown text for a minute difference ("25 min", "5h 25m", "2d 3h", "now"). */
private fun countdownLabel(minutes: Long): String = when {
    minutes <= 0L -> "now"
    minutes < 60L -> "$minutes min"
    minutes < 24L * 60L -> if (minutes % 60L == 0L) "${minutes / 60}h" else "${minutes / 60}h ${minutes % 60}m"
    else -> "${minutes / (24 * 60)}d ${(minutes % (24 * 60)) / 60}h"
}

/** On-device priority rank: overdue first, then due today, then priority, then earliest deadline. */
private fun todayPriorityRank(task: TaskDto, today: LocalDate): Triple<Int, Int, String> {
    val deadlineDate = task.deadline?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val bucket = when {
        deadlineDate != null && deadlineDate.isBefore(today) -> 0
        deadlineDate == today -> 1
        deadlineDate != null -> 2
        else -> 3
    }
    val priority = when (task.priority.uppercase()) {
        "CRITICAL" -> 0
        "HIGH" -> 1
        "MEDIUM", "NORMAL" -> 2
        else -> 3
    }
    return Triple(bucket, priority, task.deadline ?: "9999")
}

@Composable private fun OverviewScreen(
    state: AppState,
    vm: AppViewModel,
    onAddTask: () -> Unit,
    onAddPlanner: () -> Unit,
    onAddPlannerAt: (String, String) -> Unit,
    onEditTask: (TaskDto) -> Unit,
    onCapture: () -> Unit,
    onStartFocus: () -> Unit
) = PageColumn {
    val reminderContext = LocalContext.current
    val tandemHaptic = rememberTandemHaptic()
    val data = state.overview
    when (dashboardLoadState(state.loading, state.error, data)) {
        DashboardLoadState.LOADING -> { ModuleHeading("Today", "Loading your day…"); LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading your day…") }
        DashboardLoadState.ERROR -> { ModuleHeading("Today", "Your dashboard could not be loaded."); EmptyCard(state.error ?: "Your dashboard could not be loaded."); OutlinedButton(onClick = { vm.refresh("Today") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Icons.Default.Refresh, null); Text("Try again") } }
        DashboardLoadState.EMPTY -> { ModuleHeading("Today", "Your daily overview will appear here."); EmptyCard("Your daily overview will appear here."); OutlinedButton(onClick = { vm.refresh("Today") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Icons.Default.Refresh, null); Text("Refresh") } }
        DashboardLoadState.CONTENT -> data?.let { overview ->
            // Today command centre (everyday-theme preview v2): greeting top,
            // Now card, Next line, command stats, ranked top-3 priority queue,
            // rest-of-day rail timeline with dashed free gaps, then habits and
            // countdowns side by side. Goals, quick actions and the weekly
            // trend stay below, as before. Every number is real overview data;
            // amber means now / due soon on all six themes.
            val sections = dashboardSections(state.moduleAccess)
            val quickActions = dashboardQuickActions(state.moduleAccess)
            val taskView = sections.tasks
            val taskCreate = quickActions.task
            val plannerView = sections.planner
            val plannerCreate = quickActions.planner
            val habitsView = sections.habits
            val focusView = sections.focus
            val focusCreate = quickActions.focus
            val insightsView = sections.insights
            val taskSummary = overview.taskSummary ?: DashboardTaskSummary()
            val todayClasses = if (habitsView) overview.todayClasses.orEmpty() else emptyList()
            val plannerItems = if (plannerView) overview.schedule else emptyList()
            val deadlineTasks = if (taskView) taskSummary.todayDeadlines.orEmpty().distinctBy { it.id } else emptyList()
            val today = runCatching { LocalDate.parse(overview.date) }.getOrDefault(accountToday(state.timezone))
            // Tick on the minute boundary: every value below is minute
            // precision, and each tick recomposes Today, so twice a minute
            // was pure cost.
            var nowMinutes by remember { mutableStateOf(LocalTime.now().toSecondOfDay() / 60) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000L - (System.currentTimeMillis() % 60_000L))
                    nowMinutes = LocalTime.now().toSecondOfDay() / 60
                }
            }
            // Plain local counter, NOT snapshot state: incrementing state during
            // composition re-invalidates this scope and recomposes the whole
            // Today screen again (and again), which reads as constant lag.
            var panelIndex = 0

            // Now / next / gaps, derived once per overview payload.
            val timedBlocks = remember(overview, plannerView, habitsView) {
                todayTimedBlocks(plannerItems, todayClasses)
            }
            val currentBlock = currentTodayBlock(timedBlocks, nowMinutes)
            val nextBlock = nextTodayBlock(timedBlocks, nowMinutes)
            val freeGaps = remember(timedBlocks, nowMinutes) { todayFreeGaps(timedBlocks, nowMinutes) }
            val nextDeadline = remember(overview, taskView) {
                (deadlineTasks + taskSummary.upcomingDeadlines.orEmpty())
                    .distinctBy { it.id }
                    .filter { it.status != "COMPLETED" && it.deadline != null }
                    .minByOrNull { it.deadline ?: "9999" }
            }

            TodayTopBar(state.displayName, overview, taskSummary)

            // One-time Indigo Dusk offer for devices whose saved accent
            // predates the theme. Their saved choice stays until they tap
            // Try it; Keep dismisses for good. Nothing is overridden.
            if (shouldShowIndigoPrompt(state.deviceAppearance.accent, state.deviceAppearance.indigoPromptDismissed)) {
                IndigoDuskPrompt(
                    currentAccent = state.deviceAppearance.accent,
                    onTry = { vm.updateAppearance(accent = DEFAULT_TANDEM_ACCENT, indigoPromptDismissed = true) },
                    onKeep = { vm.updateAppearance(indigoPromptDismissed = true) }
                )
            }

            // --- Now card: current planner/class block, or honest free time ---
            StaggeredReveal(panelIndex++) {
                TodayNowCard(
                    block = currentBlock,
                    nextBlock = nextBlock,
                    allDayTitle = plannerItems.firstOrNull { it.allDay && it.status != "COMPLETED" }?.title,
                    nowMinutes = nowMinutes,
                    canStartFocus = focusCreate && overview.currentFocus == null,
                    onStartFocus = onStartFocus,
                    canPlan = plannerCreate,
                    onPlanAt = onAddPlannerAt,
                    onExtend = { item, request -> vm.savePlanner(item.id, request, null, "Today") },
                    onDone = { item ->
                        tandemHaptic()
                        com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "planner:${item.id}")
                        vm.updatePlannerStatus(item.id, item.date, "COMPLETED")
                    }
                )
            }

            // --- Next line, with the free gap before it when there is one ---
            TodayNextLine(
                currentBlock = currentBlock,
                nextBlock = nextBlock,
                nextDeadline = if (nextBlock == null) nextDeadline else null,
                today = today,
                nowMinutes = nowMinutes,
                showSchedule = plannerView || habitsView
            )

            if (focusView && overview.currentFocus != null) {
                StaggeredReveal(panelIndex++) { DashboardFocusSummary(overview, focusCreate, onStartFocus) }
            }

            // --- Command stats: three real totals, permission-aware ---
            val commandStats = buildList {
                if (taskView) {
                    if (taskSummary.dueToday > 0) add("${taskSummary.completedDueToday}/${taskSummary.dueToday}" to "Tasks done")
                    else add("${taskSummary.pending + taskSummary.inProgress}" to "Tasks open")
                }
                if (focusView || overview.focusMinutes > 0) {
                    add(todayDurationLabel(overview.focusMinutes).let { if (it == "now") "0m" else it } to "Focus today")
                }
                if (plannerView) add("${todayPlansLeft(plannerItems, nowMinutes)}" to "Plans left")
                if (taskView && taskSummary.overdue > 0) add("${taskSummary.overdue}" to "Overdue")
                if (habitsView && overview.habits.isNotEmpty()) {
                    add("${overview.habits.count { it.todayDate in it.completedDays }}/${overview.habits.size}" to "Habits done")
                }
                if (overview.unreadNotifications > 0) add("${overview.unreadNotifications}" to "Unread")
            }.take(3)
            if (commandStats.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    commandStats.forEach { (value, label) -> TodayStatTile(value, label, Modifier.weight(1f)) }
                    repeat(3 - commandStats.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            // --- Priority queue: ranked top 3, due badges, tick completes ---
            // Rank each task once: the old comparator re-parsed every deadline
            // three times per comparison, on every recomposition of Today.
            val queue = remember(overview, taskView, today) {
                if (taskView) {
                    (overview.priorities + deadlineTasks + taskSummary.upcomingDeadlines.orEmpty())
                        .distinctBy { it.id }
                        .filter { it.status != "COMPLETED" }
                        .map { task -> task to todayPriorityRank(task, today) }
                        .sortedWith(compareBy({ it.second.first }, { it.second.second }, { it.second.third }))
                        .take(3)
                        .map { it.first }
                } else emptyList()
            }
            if (taskView) {
                TodaySectionHead(
                    "Priority queue · top ${queue.size}",
                    actionLabel = if (taskCreate) "New task" else null,
                    onAction = if (taskCreate) onAddTask else null
                )
                if (queue.isEmpty()) EmptyCard("Queue clear — nothing needs attention today.")
                else TandemCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        queue.forEachIndexed { index, task ->
                            TodayPriorityRow(
                                rank = index + 1,
                                task = task,
                                today = today,
                                onEdit = { onEditTask(task) },
                                onComplete = {
                                    tandemHaptic()
                                    com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "task:${task.id}")
                                    vm.updateTaskStatus(task.id, "COMPLETED")
                                }
                            )
                            if (index < queue.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            // --- Rest of today: rail timeline, dashed free gaps, Plan it + ---
            if (plannerView || habitsView || taskView) {
                var timelineFilter by rememberSaveable { mutableStateOf("All") }
                val filters = buildList {
                    add("All")
                    if (plannerView) add("Schedule")
                    if (habitsView) add("Classes")
                    if (taskView) add("Deadlines")
                }
                val showSchedule = timelineFilter == "All" || timelineFilter == "Schedule"
                val showClasses = timelineFilter == "All" || timelineFilter == "Classes"
                val showDeadlines = timelineFilter == "All" || timelineFilter == "Deadlines"
                // "All" is the rest of the day: finished blocks drop off, but
                // anything still actionable (overdue, all-day, deadlines)
                // stays. The single-kind filters keep the full day, so
                // reopen/delete of a finished block is still reachable.
                val visiblePlanner = if (!showSchedule) emptyList() else plannerItems.filter { item ->
                    timelineFilter != "All" || item.allDay || item.status != "COMPLETED" ||
                        (todayMinutesOfDay(item.end) ?: Int.MAX_VALUE) > nowMinutes
                }
                val visibleClasses = if (!showClasses) emptyList() else todayClasses.filter { routine ->
                    timelineFilter != "All" || (todayMinutesOfDay(routine.end) ?: 0) > nowMinutes
                }
                val visibleDeadlines = if (showDeadlines) deadlineTasks else emptyList()
                val visibleGaps = if (timelineFilter == "All" || timelineFilter == "Schedule") freeGaps else emptyList()
                val visibleCount = visiblePlanner.size + visibleClasses.size + visibleDeadlines.size
                TodaySectionHead(
                    if (timelineFilter == "All") "Rest of today" else "Day timeline",
                    actionLabel = if (plannerCreate) "Add block" else null,
                    onAction = if (plannerCreate) onAddPlanner else null
                )
                if (filters.size > 2) Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    filters.forEach { filter ->
                        FilterChip(
                            selected = timelineFilter == filter,
                            onClick = { timelineFilter = filter },
                            label = { Text(filter) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (visibleCount == 0 && visibleGaps.isEmpty()) {
                    EmptyCard(
                        when (timelineFilter) {
                            "Schedule" -> "Nothing scheduled today."
                            "Classes" -> "No classes today."
                            "Deadlines" -> "No deadlines due today."
                            else -> "An empty timeline — the whole day is one free gap. Plan a block or start a focus session."
                        }
                    )
                    if (timelineFilter == "All" && plannerCreate) {
                        FilledTonalButton(
                            onClick = {
                                val start = nowMinutes.coerceAtMost(23 * 60)
                                onAddPlannerAt(todayClockLabel(start), todayClockLabel(minOf(start + 60, 23 * 60 + 59)))
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("Plan it +") }
                    }
                } else {
                    val rowOrder = mutableListOf<Triple<Int, String, Int>>()
                    visiblePlanner.forEachIndexed { index, item ->
                        rowOrder += Triple(if (item.allDay) -1 else (todayMinutesOfDay(item.start) ?: Int.MAX_VALUE), "planner", index)
                    }
                    visibleClasses.forEachIndexed { index, routine ->
                        rowOrder += Triple(todayMinutesOfDay(routine.start) ?: Int.MAX_VALUE, "class", index)
                    }
                    visibleDeadlines.forEachIndexed { index, task ->
                        val deadlineTime = task.deadline?.takeIf { it.length > 15 }?.substring(11, 16)
                        rowOrder += Triple(todayMinutesOfDay(deadlineTime) ?: Int.MAX_VALUE, "deadline", index)
                    }
                    visibleGaps.forEachIndexed { index, gap ->
                        rowOrder += Triple(gap.startMinutes, "gap", index)
                    }
                    TandemCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                            val ordered = rowOrder.sortedBy { it.first }
                            ordered.forEachIndexed { position, (_, kind, index) ->
                                val isFirst = position == 0
                                val isLast = position == ordered.lastIndex
                                when (kind) {
                                    "gap" -> {
                                        val gap = visibleGaps[index]
                                        TodayTimelineRow(
                                            timeLabel = displayTime(gap.startLabel),
                                            title = "Free · ${todayDurationLabel(gap.minutes.toLong())}",
                                            subtitle = "until ${displayTime(gap.endLabel)}",
                                            isFree = true,
                                            isFirst = isFirst,
                                            isLast = isLast,
                                            trailing = if (plannerCreate) {
                                                {
                                                    TodayPlanItButton {
                                                        // Prefill the gap, capped at an hour
                                                        // so a long afternoon does not become
                                                        // one giant block by default.
                                                        onAddPlannerAt(
                                                            gap.startLabel,
                                                            todayClockLabel(minOf(gap.endMinutes, gap.startMinutes + 60))
                                                        )
                                                    }
                                                }
                                            } else null
                                        )
                                    }
                                    "planner" -> {
                                        val item = visiblePlanner[index]
                                        val start = todayMinutesOfDay(item.start)
                                        val end = todayMinutesOfDay(item.end)
                                        val isNow = !item.allDay && item.status != "COMPLETED" &&
                                            start != null && end != null && nowMinutes >= start && nowMinutes < end
                                        TodayTimelineRow(
                                            timeLabel = if (item.allDay) "All day" else displayTime(item.start),
                                            title = item.title,
                                            subtitle = listOfNotNull(
                                                if (item.allDay) null else "${displayTime(item.start)} – ${displayTime(item.end)}",
                                                item.category.takeIf { it.isNotBlank() },
                                                if (item.conflict) "Schedule conflict" else null,
                                                if (item.status == "COMPLETED") "Completed" else null
                                            ).joinToString(" · "),
                                            tag = when {
                                                isNow -> "NOW"
                                                item.allDay -> "All day"
                                                else -> durationLabel(item.start, item.end).ifBlank { item.category }
                                            },
                                            isNow = isNow,
                                            isFirst = isFirst,
                                            isLast = isLast,
                                            titleDecoration = if (item.status == "COMPLETED") {
                                                androidx.compose.ui.text.style.TextDecoration.LineThrough
                                            } else null,
                                            actions = {
                                                if (item.canEdit || item.canDelete) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        if (item.canEdit) TextButton(
                                                            onClick = {
                                                                if (item.status != "COMPLETED") {
                                                                    tandemHaptic()
                                                                    com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "planner:${item.id}")
                                                                }
                                                                vm.updatePlannerStatus(item.id, item.date, if (item.status == "COMPLETED") "PENDING" else "COMPLETED")
                                                            },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                                        ) {
                                                            Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text(if (item.status == "COMPLETED") "Reopen" else "Complete")
                                                        }
                                                        if (item.canDelete) TextButton(
                                                            onClick = {
                                                                com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "planner:${item.id}")
                                                                vm.deletePlanner(item.id)
                                                            },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                                        ) {
                                                            Icon(Icons.Default.DeleteOutline, null, Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    "class" -> {
                                        val routine = visibleClasses[index]
                                        val start = todayMinutesOfDay(routine.start)
                                        val end = todayMinutesOfDay(routine.end)
                                        val isNow = start != null && end != null && nowMinutes >= start && nowMinutes < end
                                        TodayTimelineRow(
                                            timeLabel = displayTime(routine.start),
                                            title = routine.subject,
                                            subtitle = listOfNotNull(
                                                "${displayTime(routine.start)} – ${displayTime(routine.end)}",
                                                routine.room?.takeIf { it.isNotBlank() }?.let { "Room $it" },
                                                routine.instructor?.takeIf { it.isNotBlank() }
                                            ).joinToString(" · "),
                                            tag = if (isNow) "NOW" else durationLabel(routine.start, routine.end).ifBlank { "Class" },
                                            isNow = isNow,
                                            isFirst = isFirst,
                                            isLast = isLast
                                        )
                                    }
                                    else -> {
                                        val task = visibleDeadlines[index]
                                        val deadlineTime = task.deadline?.takeIf { it.length > 15 }?.substring(11, 16)
                                        TodayTimelineRow(
                                            timeLabel = deadlineTime?.let { displayTime(it) } ?: "Due today",
                                            title = task.title,
                                            subtitle = listOfNotNull(
                                                task.category.takeIf { it.isNotBlank() },
                                                task.ownerName.takeIf { it.isNotBlank() },
                                                if (task.status == "COMPLETED") "Completed" else null
                                            ).joinToString(" · "),
                                            tag = task.priority.lowercase().replaceFirstChar { it.uppercase() },
                                            isFirst = isFirst,
                                            isLast = isLast,
                                            titleDecoration = if (task.status == "COMPLETED") {
                                                androidx.compose.ui.text.style.TextDecoration.LineThrough
                                            } else null,
                                            actions = {
                                                if (task.canEdit || task.canDelete) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        if (task.canEdit) TextButton(
                                                            onClick = {
                                                                if (task.status != "COMPLETED") {
                                                                    tandemHaptic()
                                                                    com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "task:${task.id}")
                                                                }
                                                                vm.updateTaskStatus(task.id, if (task.status == "COMPLETED") "PENDING" else "COMPLETED")
                                                            },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                                        ) {
                                                            Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text(if (task.status == "COMPLETED") "Reopen" else "Complete")
                                                        }
                                                        if (task.canDelete) TextButton(
                                                            onClick = {
                                                                com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "task:${task.id}")
                                                                vm.deleteTask(task.id)
                                                            },
                                                            modifier = Modifier.heightIn(min = 48.dp),
                                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                                        ) {
                                                            Icon(Icons.Default.DeleteOutline, null, Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "Activities and recurring classes in ${overview.timezone}.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // --- Habits + countdowns, side by side (preview duo) ---
            val nextClass = remember(overview, habitsView, nowMinutes) {
                todayClasses
                    .filter { (todayMinutesOfDay(it.end) ?: 0) > nowMinutes }
                    .minByOrNull { todayMinutesOfDay(it.start) ?: Int.MAX_VALUE }
            }
            val nearestGoal = remember(overview, today) {
                overview.goals.orEmpty()
                    .mapNotNull { goal ->
                        goal.targetDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
                            ?.takeIf { !it.isBefore(today) }
                            ?.let { goal to it }
                    }
                    .minByOrNull { it.second }
            }
            val countdownRows = buildList {
                nextClass?.let { routine ->
                    val startsIn = ((todayMinutesOfDay(routine.start) ?: nowMinutes) - nowMinutes).toLong()
                    add(Triple("Next class", if (startsIn <= 0) "In session" else todayDurationLabel(startsIn), startsIn in 1..59))
                }
                nextDeadline?.let { task ->
                    val deadlineDate = task.deadline?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val deadlineTime = task.deadline?.takeIf { it.length > 15 }?.substring(11, 16)
                    val minutesLeft = if (deadlineDate != null) {
                        (deadlineDate.toEpochDay() - today.toEpochDay()) * 24L * 60L +
                            (todayMinutesOfDay(deadlineTime) ?: (24 * 60 - 1)) - nowMinutes
                    } else Long.MAX_VALUE
                    val overdue = deadlineDate != null && deadlineDate.isBefore(today)
                    add(
                        Triple(
                            "Deadline",
                            when {
                                overdue -> "Past due"
                                deadlineDate == today.plusDays(1) && minutesLeft >= 24L * 60L -> "Tomorrow"
                                else -> todayDurationLabel(minutesLeft)
                            },
                            overdue || minutesLeft in 0..59
                        )
                    )
                }
                nearestGoal?.let { (goal, target) ->
                    val days = target.toEpochDay() - today.toEpochDay()
                    add(
                        Triple(
                            goal.title,
                            when (days) {
                                0L -> "Today"
                                1L -> "Tomorrow"
                                else -> "$days days"
                            },
                            days == 0L
                        )
                    )
                }
            }.take(3)
            if (habitsView || countdownRows.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (habitsView) {
                        val habitsDone = overview.habits.count { it.todayDate in it.completedDays }
                        val bestStreak = overview.habits.maxOfOrNull { it.currentStreak } ?: 0
                        TandemCard(Modifier.weight(1.25f).fillMaxHeight()) {
                            Column(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    buildString {
                                        append("HABITS · $habitsDone/${overview.habits.size} DONE")
                                        if (bestStreak > 0) append(" · ▲$bestStreak STREAK")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = .7.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (overview.habits.isEmpty()) {
                                    Text(
                                        "No active habits to track yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                overview.habits.chunked(2).forEach { habitRow ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        habitRow.forEach { habit ->
                                            val habitToday = runCatching { LocalDate.parse(habit.todayDate) }.getOrDefault(today)
                                            val actions = habitActions(habit, habitToday)
                                            val doneToday = habit.todayDate in habit.completedDays
                                            val canToggle = actions.canComplete || actions.canUndo
                                            val chipShape = RoundedCornerShape(TandemRadii.pill)
                                            Box(
                                                Modifier.weight(1f).heightIn(min = 48.dp).clip(chipShape)
                                                    .background(
                                                        if (doneToday) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surface
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (doneToday) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outlineVariant,
                                                        chipShape
                                                    )
                                                    .then(
                                                        if (canToggle) Modifier.clickable {
                                                            tandemHaptic()
                                                            vm.toggleHabit(habit.id, habitToday.toString(), "Today")
                                                        } else Modifier
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                                    .semantics {
                                                        contentDescription = if (doneToday) {
                                                            "${habit.name} logged today, ${habit.weekCount} of ${habit.weeklyTarget} this week"
                                                        } else {
                                                            "Log ${habit.name} today, ${habit.weekCount} of ${habit.weeklyTarget} this week"
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    if (doneToday) "✓ ${habit.name}" else habit.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (doneToday) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        repeat(2 - habitRow.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                    if (countdownRows.isNotEmpty()) {
                        val tokens = rememberTandemSurfaceTokens()
                        TandemCard(Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "COUNTDOWNS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = .7.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                countdownRows.forEach { (label, value, hot) ->
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 32.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            label,
                                            Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            value,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (hot) tokens.danger else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Goals: mini progress bars (kept from the B+C Today) ---
            val goals = overview.goals.orEmpty()
            if (goals.isNotEmpty()) {
                TodaySectionHead("Goals · ${goals.size} active")
                goals.take(3).forEach { goal -> StaggeredReveal(panelIndex++) { DashboardGoalCard(goal) } }
            }

            // --- Quick actions: wired to existing dialogs / focus ---
            if (taskCreate || plannerCreate || focusCreate) {
                TodaySectionHead("Quick actions")
                val actions = buildList {
                    if (taskCreate) add(Triple(Icons.Default.AddTask, "Add task", onAddTask))
                    if (focusCreate) add(Triple(Icons.Default.PlayArrow, "Focus 25", onStartFocus))
                    add(Triple(Icons.Default.EditNote, "Capture", onCapture))
                    if (plannerCreate) add(Triple(Icons.Default.EventAvailable, "Plan block", onAddPlanner))
                }
                actions.chunked(2).forEach { actionRow ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        actionRow.forEach { (icon, label, action) ->
                            TandemCard(Modifier.weight(1f).clickable { action() }) {
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .padding(horizontal = 14.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                                    }
                                    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        repeat(2 - actionRow.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            val weeklyTrend = overview.weeklyTrend.orEmpty()
            if (insightsView && weeklyTrend.isNotEmpty()) {
                StaggeredReveal(panelIndex++) {
                    WeeklyTrendCard("Tasks completed", weeklyTrend.map { it.label to it.completedTasks }, "${weeklyTrend.sumOf { it.completedTasks }} this week", "tasks")
                }
                if (focusView) StaggeredReveal(panelIndex++) {
                    WeeklyTrendCard("Focus time", weeklyTrend.map { it.label to it.focusMinutes }, "${overview.focusMinutes} min today", "minutes")
                }
            }
        }
    }
}

/**
 * Preview v2 top: date kicker and greeting on the plain page ground, in the
 * same row as the overlaid theme/notification/account tiles. In gradient
 * mode the ground is deep, so the type flips to white.
 */
@Composable private fun TodayTopBar(displayName: String, overview: OverviewDto, summary: DashboardTaskSummary) {
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val firstName = displayName.trim().substringBefore(' ').ifBlank { "there" }
    val dateLabel = runCatching {
        LocalDate.parse(overview.date).format(cachedMainFormatter("EEEE d MMM"))
    }.getOrDefault(overview.date)
    val headline = when {
        summary.overdue > 0 -> "A few things need attention."
        summary.dueToday > 0 && summary.completedDueToday >= summary.dueToday -> "Everything due today is done."
        summary.pending + summary.inProgress == 0L -> "A clear day ahead."
        else -> "A steady day ahead."
    }
    val gradientMode = LocalTandemAppearance.current.mode == TandemColorMode.GRADIENT
    val titleColor = if (gradientMode) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (gradientMode) Color.White.copy(alpha = .78f) else MaterialTheme.colorScheme.onSurfaceVariant
    // Compact preview top: greeting sits in the same row as the overlaid
    // theme/notification/account tiles (status bar + 10dp, 42dp tall), with
    // the end reserve keeping type clear of them. The old layout reserved
    // status + 54dp of empty ground above the greeting, which read as a
    // blank band under a dark status strip.
    Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp))
    Column(
        Modifier.fillMaxWidth().padding(end = 150.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            "$dateLabel · ${todayClassesLabel(overview)}".uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = .8.sp,
            color = mutedColor,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Text(
            "$greeting, $firstName",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold,
            color = titleColor,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
    Text(
        headline + if (overview.unreadNotifications > 0) " · ${overview.unreadNotifications} unread" else "",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = mutedColor
    )
}

/**
 * One-time offer of the new Indigo Dusk theme, shown on Today only to
 * devices whose saved accent predates it. Try it switches and dismisses;
 * Keep dismisses and leaves the saved theme exactly as chosen.
 */
@Composable private fun IndigoDuskPrompt(currentAccent: String, onTry: () -> Unit, onKeep: () -> Unit) {
    val indigo = TandemPalettes.getValue(DEFAULT_TANDEM_ACCENT)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(TandemRadii.card))
            .background(Brush.linearGradient(indigo.gradient))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "New theme: Indigo Dusk",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                "You're on ${appearanceAccentLabel(currentAccent)}. Try the new look, or keep yours — change anytime in Settings → Colour theme.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = .85f)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = onTry,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(TandemRadii.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = indigo.gradient[0]
                )
            ) { Text("Try it", fontWeight = FontWeight.ExtraBold, maxLines = 1) }
            TextButton(
                onClick = onKeep,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Keep mine", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

/**
 * The Now card: deep hero block, amber dot and ends-in pill, elapsed progress,
 * and only the actions the real item supports — Start focus, +15 min (planner
 * blocks the update API can honestly extend), Done (planner blocks the user
 * can edit). A class gets no Done/+15: routines have no completion or
 * one-off extension. With nothing current it says so and offers Plan it.
 */
@Composable private fun TodayNowCard(
    block: TodayBlock?,
    nextBlock: TodayBlock?,
    allDayTitle: String?,
    nowMinutes: Int,
    canStartFocus: Boolean,
    onStartFocus: () -> Unit,
    canPlan: Boolean,
    onPlanAt: (String, String) -> Unit,
    onExtend: (PlannerDto, PlannerCreate) -> Unit,
    onDone: (PlannerDto) -> Unit
) {
    val tokens = rememberTandemSurfaceTokens()
    val plannerItem = block?.planner
    val extended = plannerItem?.takeIf { it.canEdit }?.let { extendedPlannerRequest(it) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(TandemRadii.hero))
            .background(tokens.navy)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier.size(9.dp).clip(CircleShape)
                    .background(if (block == null) tokens.heroSub else tokens.amberFill)
            )
            Text(
                when (block?.kind) {
                    TodayBlockKind.PLANNER -> "NOW · PLANNER"
                    TodayBlockKind.CLASS -> "NOW · CLASS"
                    null -> "NOW · FREE"
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = .8.sp,
                color = tokens.heroKicker
            )
            val pill = when {
                block != null -> "Ends ${displayTime(block.endLabel)} · ${todayDurationLabel((block.endMinutes - nowMinutes).toLong())} left"
                nextBlock != null -> "Free until ${displayTime(nextBlock.startLabel)}"
                else -> "Rest of day free"
            }
            Surface(shape = RoundedCornerShape(TandemRadii.pill), color = tokens.amberFill) {
                Text(
                    pill,
                    Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.onAmberFill,
                    maxLines = 1
                )
            }
        }
        Text(
            block?.title ?: "Free now",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Text(
            when {
                block != null -> listOfNotNull(
                    "${displayTime(block.startLabel)} – ${displayTime(block.endLabel)}",
                    block.detail.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                nextBlock != null -> "${todayDurationLabel((nextBlock.startMinutes - nowMinutes).toLong())} free before ${nextBlock.title}" +
                    (allDayTitle?.let { " · All day: $it" } ?: "")
                allDayTitle != null -> "Nothing timed left today · All day: $allDayTitle"
                else -> "Nothing scheduled for the rest of today."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.heroSub
        )
        if (block != null) {
            val progress = todayBlockProgress(block, nowMinutes)
            Box(
                Modifier.fillMaxWidth().padding(top = 7.dp).height(8.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = .24f))
                    .semantics {
                        contentDescription = "${(progress * 100).toInt()} percent of this block elapsed"
                    }
            ) {
                Box(
                    Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape)
                        .background(tokens.amberFill)
                )
            }
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "${todayDurationLabel((nowMinutes - block.startMinutes).toLong()).let { if (it == "now") "0m" else it }} in",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.heroSub
                )
                Text(
                    "${(progress * 100).toInt()}% of block",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.heroSub
                )
            }
        }
        val showPlan = block == null && canPlan
        if (canStartFocus || extended != null || (plannerItem != null && plannerItem.canEdit) || showPlan) {
            Row(
                Modifier.fillMaxWidth().padding(top = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canStartFocus) {
                    Button(
                        onClick = onStartFocus,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(TandemRadii.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = tokens.navy
                        )
                    ) { Text("Start focus", fontWeight = FontWeight.ExtraBold, maxLines = 1) }
                }
                if (extended != null && plannerItem != null) {
                    Button(
                        onClick = { onExtend(plannerItem, extended) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(TandemRadii.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = .14f),
                            contentColor = Color.White
                        )
                    ) { Text("+15 min", fontWeight = FontWeight.ExtraBold, maxLines = 1) }
                }
                if (plannerItem != null && plannerItem.canEdit) {
                    Button(
                        onClick = { onDone(plannerItem) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(TandemRadii.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = .14f),
                            contentColor = Color.White
                        )
                    ) { Text("Done ✓", fontWeight = FontWeight.ExtraBold, maxLines = 1) }
                }
                if (showPlan) {
                    Button(
                        onClick = {
                            val start = nowMinutes.coerceAtMost(23 * 60)
                            val end = minOf(nextBlock?.startMinutes ?: (start + 60), start + 60)
                            onPlanAt(todayClockLabel(start), todayClockLabel(maxOf(end, minOf(start + 15, 23 * 60 + 59))))
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(TandemRadii.pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = .14f),
                            contentColor = Color.White
                        )
                    ) { Text("Plan it +", fontWeight = FontWeight.ExtraBold, maxLines = 1) }
                }
            }
        }
    }
}

/** Soft Next line: what follows, the free gap before it, right-aligned time. */
@Composable private fun TodayNextLine(
    currentBlock: TodayBlock?,
    nextBlock: TodayBlock?,
    nextDeadline: TaskDto?,
    today: LocalDate,
    nowMinutes: Int,
    showSchedule: Boolean
) {
    val tokens = rememberTandemSurfaceTokens()
    val softText = tokens.softText ?: MaterialTheme.colorScheme.primary
    val title: String
    val subtitle: String
    val whenLabel: String
    val inLabel: String
    when {
        nextBlock != null -> {
            title = "Next: ${nextBlock.title}"
            val gapBefore = if (currentBlock != null) nextBlock.startMinutes - currentBlock.endMinutes else 0
            subtitle = listOfNotNull(
                nextBlock.detail.takeIf { it.isNotBlank() },
                when {
                    currentBlock != null && gapBefore >= 5 -> "${todayDurationLabel(gapBefore.toLong())} free before it"
                    currentBlock != null -> "Starts right after"
                    else -> null
                }
            ).joinToString(" · ").ifBlank {
                if (nextBlock.kind == TodayBlockKind.CLASS) "Class" else "Planner block"
            }
            whenLabel = displayTime(nextBlock.startLabel)
            inLabel = "in ${todayDurationLabel((nextBlock.startMinutes - nowMinutes).toLong())}"
        }
        nextDeadline != null -> {
            val deadlineDate = nextDeadline.deadline?.take(10)
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val deadlineTime = nextDeadline.deadline?.takeIf { it.length > 15 }?.substring(11, 16)
            title = "Next deadline: ${nextDeadline.title}"
            subtitle = listOfNotNull(
                nextDeadline.category.takeIf { it.isNotBlank() },
                when (deadlineDate) {
                    today -> "Due today"
                    today.plusDays(1) -> "Due tomorrow"
                    null -> null
                    else -> "Due $deadlineDate"
                }
            ).joinToString(" · ")
            whenLabel = deadlineTime?.let { displayTime(it) } ?: (deadlineDate?.toString() ?: "")
            inLabel = if (deadlineDate != null && deadlineDate.isBefore(today)) "overdue" else "deadline"
        }
        currentBlock != null && showSchedule -> {
            title = "Nothing scheduled after this"
            subtitle = "The rest of the day is free once this ends"
            whenLabel = displayTime(currentBlock.endLabel)
            inLabel = "then free"
        }
        else -> return
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .background(tokens.primarySoft)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text("→", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = softText)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.ExtraBold,
                color = softText,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = softText.copy(alpha = .85f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                whenLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.ExtraBold,
                color = softText,
                maxLines = 1
            )
            Text(
                inLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = softText.copy(alpha = .8f),
                maxLines = 1
            )
        }
    }
}

/** Preview section head: uppercase muted label, optional right action. */
@Composable private fun TodaySectionHead(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            title.uppercase(),
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = .7.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) { Text(actionLabel, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/** Compact command stat: big tabular value over a muted label. */
@Composable private fun TodayStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    TandemCard(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                value,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

/** Small status pill in the preview badge tones. */
@Composable private fun TodayBadge(label: String, background: Color, foreground: Color) {
    Surface(shape = RoundedCornerShape(TandemRadii.pill), color = background) {
        Text(
            label,
            Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = foreground,
            maxLines = 1
        )
    }
}

/** Ranked priority row: rank tile, tick-to-complete, due badge on the right. */
@Composable private fun TodayPriorityRow(
    rank: Int,
    task: TaskDto,
    today: LocalDate,
    onEdit: () -> Unit,
    onComplete: () -> Unit
) {
    val tokens = rememberTandemSurfaceTokens()
    val tone = todayDueTone(task, today)
    val deadlineDate = task.deadline?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val deadlineTime = task.deadline?.takeIf { it.length > 15 }?.substring(11, 16)
    val meta = when (tone) {
        TodayDueTone.OVERDUE -> "Overdue since $deadlineDate"
        TodayDueTone.TODAY -> "Due today" + (deadlineTime?.let { " · ${displayTime(it)}" } ?: "")
        TodayDueTone.SOON -> "Due tomorrow" + (deadlineTime?.let { " · ${displayTime(it)}" } ?: "")
        TodayDueTone.LATER -> "Due $deadlineDate"
        TodayDueTone.NONE -> task.category.ifBlank { "No deadline" }
    }
    val badge = when (tone) {
        TodayDueTone.OVERDUE -> Triple("Overdue", tokens.dangerSoft, tokens.danger)
        TodayDueTone.TODAY -> Triple(deadlineTime?.let { displayTime(it) } ?: "Today", tokens.amberSoft, tokens.amberText)
        TodayDueTone.SOON -> Triple("Tomorrow", tokens.infoSoft, tokens.infoText)
        TodayDueTone.LATER -> Triple(
            deadlineDate?.format(cachedMainFormatter("MMM d")) ?: "Later",
            tokens.chip,
            tokens.muted
        )
        TodayDueTone.NONE -> Triple(
            task.priority.lowercase().replaceFirstChar { it.uppercase() },
            tokens.chip,
            tokens.muted
        )
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onEdit() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(8.dp))
                .background(if (rank == 1) tokens.amberFill else tokens.chip),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$rank",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (rank == 1) tokens.onAmberFill else tokens.muted
            )
        }
        IconButton(onClick = onComplete, enabled = task.canEdit, modifier = Modifier.size(48.dp)) {
            Box(
                Modifier.size(28.dp).clip(CircleShape)
                    .border(
                        2.dp,
                        if (task.canEdit) MaterialTheme.colorScheme.outlineVariant
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Mark done: ${task.title}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                task.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (tone == TodayDueTone.OVERDUE) FontWeight.Bold else FontWeight.Normal,
                color = if (tone == TodayDueTone.OVERDUE) tokens.danger
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        TodayBadge(badge.first, badge.second, badge.third)
    }
}

/**
 * Rest-of-day rail row: right-aligned time, rail with a dot (amber for now,
 * hollow dashed for a free gap), title/subtitle, and a tag or Plan it button
 * on the right. [actions] keeps the existing complete/delete controls.
 */
@Composable private fun TodayTimelineRow(
    timeLabel: String,
    title: String,
    subtitle: String,
    tag: String? = null,
    isNow: Boolean = false,
    isFree: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    titleDecoration: androidx.compose.ui.text.style.TextDecoration? = null,
    trailing: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    val tokens = rememberTandemSurfaceTokens()
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            timeLabel,
            Modifier.width(56.dp).padding(top = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = tokens.muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 2
        )
        Box(Modifier.width(16.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier.width(2.dp).fillMaxHeight()
                    .padding(top = if (isFirst) 14.dp else 0.dp, bottom = if (isLast) 14.dp else 0.dp)
                    .background(tokens.hair)
            )
            // Amber dot with a soft halo for now; hollow ring otherwise
            // (muted for a free gap, primary for a real block).
            Box(
                Modifier.padding(top = 4.dp).size(19.dp).clip(CircleShape)
                    .background(if (isNow) tokens.amberSoft else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(11.dp).clip(CircleShape)
                        .background(
                            when {
                                isNow -> tokens.amberFill
                                isFree -> Color.Transparent
                                else -> tokens.card
                            }
                        )
                        .border(
                            if (isNow) 0.dp else 3.dp,
                            when {
                                isNow -> tokens.amberFill
                                isFree -> tokens.muted
                                else -> MaterialTheme.colorScheme.primary
                            },
                            CircleShape
                        )
                )
            }
        }
        Column(
            Modifier.weight(1f).padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isFree) (tokens.softText ?: MaterialTheme.colorScheme.primary)
                else MaterialTheme.colorScheme.onSurface,
                textDecoration = titleDecoration,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            actions()
        }
        Box(Modifier.padding(top = 6.dp)) {
            when {
                trailing != null -> trailing()
                tag != null -> TodayBadge(
                    tag,
                    if (isNow) tokens.amberSoft else tokens.chip,
                    if (isNow) tokens.amberText else tokens.muted
                )
            }
        }
    }
}

/** Dashed "Plan it +" pill for a free gap, with a full 48dp touch target. */
@Composable private fun TodayPlanItButton(onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier.heightIn(min = 48.dp)
            .drawBehind {
                drawRoundRect(
                    color = primary,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 4.dp.toPx())
                        )
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
                )
            }
            .clip(RoundedCornerShape(TandemRadii.pill))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "Plan it +",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = primary,
            maxLines = 1
        )
    }
}


/** "3 classes · 1 deadline" hero sub-label from real overview counts. */
private fun todayClassesLabel(overview: OverviewDto): String {
    val classes = overview.todayClasses.orEmpty().size
    val deadlines = overview.taskSummary?.todayDeadlines.orEmpty().size
    return listOfNotNull(
        if (classes > 0) "$classes class${if (classes == 1) "" else "es"}" else null,
        if (deadlines > 0) "$deadlines deadline${if (deadlines == 1) "" else "s"}" else null
    ).joinToString(" · ").ifBlank { "No classes or deadlines today" }
}

@Composable private fun DashboardPanel(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable private fun TandemCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val elevation = LocalTandemElevation.current
    Card(
        // No animateContentSize: it ran a layout animation on every card
        // whenever any content changed size, in a scrolling column of cards.
        modifier = modifier,
        shape = RoundedCornerShape(TandemRadii.card),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation.cardElevation),
        content = content
    )
}


@Composable private fun ModuleSummaryStrip(title: String, stats: List<Pair<String, String>>) {
    if (stats.isEmpty()) return
    val tokens = rememberTandemSurfaceTokens()
    // Preview KPI row: navy tiles with a sky icon, big value and uppercase label.
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        SectionTitle(title)
        stats.chunked(3).forEachIndexed { rowIndex, rowStats ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                rowStats.forEachIndexed { columnIndex, (label, value) ->
                    val index = rowIndex * 3 + columnIndex
                    val icon = when {
                        label.contains("habit", true) -> Icons.Default.Repeat
                        label.contains("class", true) -> Icons.Default.School
                        label.contains("goal", true) -> Icons.Default.Flag
                        label.contains("milestone", true) || label.contains("complet", true) || label.contains("done", true) || label.contains("check", true) -> Icons.Default.CheckCircle
                        label.contains("focus", true) -> Icons.Default.Timer
                        label.contains("unread", true) -> Icons.Default.NotificationsActive
                        label.contains("account", true) || label.contains("active", true) || label.contains("member", true) -> Icons.Default.AccountCircle
                        label.contains("consistency", true) || label.contains("insight", true) -> Icons.Default.Insights
                        label.contains("filter", true) -> Icons.Default.Search
                        label.contains("streak", true) -> Icons.Default.Bolt
                        else -> Icons.Default.AutoGraph
                    }
                    PreviewKpiTile(
                        icon = icon,
                        value = value,
                        label = label,
                        modifier = Modifier.weight(1f),
                        accent = when (index.mod(3)) {
                            0 -> MaterialTheme.colorScheme.secondary
                            1 -> MaterialTheme.colorScheme.tertiary
                            else -> tokens.amberFill
                        }
                    )
                }
                repeat(3 - rowStats.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}


@Composable private fun DashboardMetricsCard(data: OverviewDto, taskView: Boolean, notificationView: Boolean) {
    val summary = data.taskSummary ?: DashboardTaskSummary()
    val fraction = completionFraction(summary)
    val ringProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(TandemMotion.SLOW * 2, easing = TandemEaseOut),
        label = "dailyProgress"
    )
    // Preview stat card: deep navy, huge percent, gradient bar, three mini tiles.
    val tokens = rememberTandemSurfaceTokens()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tokens.navy)
            .padding(horizontal = 19.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        if (taskView) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("TODAY'S PROGRESS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = Color.White.copy(alpha = .62f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        AnimatedCount(
                            summary.dueTodayCompletionPercent.coerceIn(0, 100).toLong(),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, color = Color.White)
                        )
                        Text("%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Text(
                    if (summary.dueToday == 0L) "No tasks due today"
                    else "${summary.completedDueToday} of ${summary.dueToday} tasks done",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = .78f)
                )
            }
            Box(
                Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f))
                    .semantics { contentDescription = "${summary.dueTodayCompletionPercent.coerceIn(0, 100)} percent of today's due tasks completed" }
            ) {
                Box(
                    Modifier.fillMaxWidth(ringProgress.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary)))
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                DashboardCountTile("Open", summary.pending + summary.inProgress, Modifier.weight(1f))
                DashboardCountTile("Focused min", data.focusMinutes, Modifier.weight(1f))
                DashboardCountTile("Overdue", summary.overdue, Modifier.weight(1f), warning = summary.overdue > 0)
            }
        }
        if (notificationView) Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = .09f))
                .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(17.dp))
            Text("${data.unreadNotifications} unread notifications", style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}


@Composable private fun DashboardCountTile(label: String, value: Long, modifier: Modifier = Modifier, warning: Boolean = false) {
    // Mini tile inside the navy stat card (preview `.stat-mini`).
    val tokens = rememberTandemSurfaceTokens()
    Column(
        modifier.clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = .09f))
            .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(15.dp))
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AnimatedCount(
            value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = if (warning) tokens.amberFill else Color.White
            )
        )
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = .62f), maxLines = 1)
    }
}


@Composable private fun DashboardFocusSummary(data: OverviewDto, canStart: Boolean, onStart: () -> Unit) {
    val current = data.currentFocus
    val tokens = rememberTandemSurfaceTokens()
    // Hero-gradient focus strip, echoing the Focus screen inside Today.
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(rememberTandemHeroBrush())
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.CenterFocusStrong, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("TODAY'S FOCUS", style = MaterialTheme.typography.labelSmall, color = tokens.heroKicker, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(current?.taskTitle ?: current?.type?.replace('_', ' ')?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "${data.focusMinutes} minutes focused", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(if (current != null) "Session in progress · ${formatFocusClock(focusClock(current, Instant.now()).elapsedSeconds)} elapsed" else "${data.focusMinutes} min · ${if (data.focusMinutes == 0L) "Ready when you are" else "Keep your momentum"}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = .78f))
        }
        if (canStart && current == null) FilledIconButton(onClick = onStart) { Icon(Icons.Default.PlayArrow, "Start a focus session") }
        else if (current != null) Icon(Icons.Default.Timelapse, null, tint = MaterialTheme.colorScheme.tertiary)
    }
}


@Composable private fun DashboardDeadlineCard(task: TaskDto) {
    val deadlineTime = task.deadline?.takeIf { it.length > 15 }?.substring(11, 16)
    PreviewBlockRow(
        time = deadlineTime?.let { displayTime(it) } ?: (task.deadline?.take(10) ?: "No date"),
        timeMeta = task.category,
        accent = if (task.priority.uppercase() in listOf("HIGH", "CRITICAL")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        title = task.title,
        subtitle = "${task.ownerName} · ${task.status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}",
        chip = task.priority.lowercase().replaceFirstChar { it.uppercase() },
        titleDecoration = if (task.status == "COMPLETED") androidx.compose.ui.text.style.TextDecoration.LineThrough else null
    )
}

@Composable private fun DashboardGoalCard(goal: DashboardGoalDto) {
    TandemCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                PreviewTileIcon(Icons.Default.Flag, 0)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(goal.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${goal.ownerName}${goal.targetDate?.let { " · target $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PreviewChipLabel("${goal.progress.coerceIn(0, 100)}%", MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(progress = { goal.progress.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), trackColor = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable private fun WeeklyTrendCard(title: String, values: List<Pair<String, Long>>, total: String, unit: String) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        PreviewSectionHead(title, count = total)
        TandemCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Monday through Sunday", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (values.isEmpty()) DashboardEmpty("No trend data for this week yet.") else {
                    val maxValue = values.maxOfOrNull { it.second } ?: 0L
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        values.forEach { (label, value) ->
                            Column(Modifier.weight(1f).semantics { contentDescription = "$label: $value $unit" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(value.toString(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.BottomCenter) {
                                    Box(
                                        Modifier.fillMaxWidth(.72f).height((96.dp * trendFraction(value, maxValue)).coerceAtLeast(4.dp))
                                            .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp, bottomStart = 5.dp, bottomEnd = 5.dp))
                                            .background(
                                                if (value == maxValue && maxValue > 0) Brush.verticalGradient(listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiary))
                                                else Brush.verticalGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary))
                                            )
                                    )
                                }
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun DashboardEmpty(message: String) {
    EmptyCard(message)
}


@Composable private fun TasksScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit, onEdit: (TaskDto) -> Unit, canCreate: Boolean) = PageColumn {
    val reminderContext = LocalContext.current
    val tandemHaptic = rememberTandemHaptic()
    var query by rememberSaveable(state.taskQuery) { mutableStateOf(state.taskQuery) }
    var projectFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val pageToday = accountToday(state.timezone)
    // Derived once per task list, not on every recomposition (search typing,
    // dialog state and loading flips all recompose this screen).
    val pageOpen = remember(state.tasks) { state.tasks.count { it.status != "COMPLETED" } }
    val pageDone = state.tasks.size - pageOpen
    val pageOverdue = remember(state.tasks, pageToday) { state.tasks.count { task -> task.status != "COMPLETED" && task.deadline?.take(10)?.let { runCatching { LocalDate.parse(it).isBefore(pageToday) }.getOrDefault(false) } == true } }
    var details by remember { mutableStateOf<TaskDto?>(null) }
    val projectGroups = remember(state.tasks) { state.tasks.groupBy { it.category.ifBlank { "Unassigned" } }.toSortedMap() }
    val projectIndexByName = remember(projectGroups) { projectGroups.keys.withIndex().associate { (index, name) -> name to index } }
    ModuleHeading("Tasks & Projects", "Every list in one place. Tap a task to edit it.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        TaskOverviewStat("Open", pageOpen, Modifier.weight(1f))
        TaskOverviewStat("Done", pageDone, Modifier.weight(1f))
        TaskOverviewStat("Overdue", pageOverdue, Modifier.weight(1f), highlight = pageOverdue > 0)
    }
    PreviewSectionHead(
        "Projects",
        count = "${projectGroups.size} active",
        actionLabel = if (canCreate) "New task" else null,
        onAction = if (canCreate) onAdd else null
    )
    if (state.tasks.isEmpty()) EmptyCard("No tasks yet. Add the first task to this workspace.")
    else projectGroups.entries.chunked(2).forEachIndexed { rowIndex, rowGroups ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            rowGroups.forEachIndexed { columnIndex, (project, projectTasks) ->
                val index = rowIndex * 2 + columnIndex
                val doneCount = projectTasks.count { it.status == "COMPLETED" }
                val percent = if (projectTasks.isEmpty()) 0 else doneCount * 100 / projectTasks.size
                val nextTask = projectTasks.firstOrNull { it.status != "COMPLETED" }
                val selected = projectFilter == project
                Column(
                    Modifier.weight(1f).heightIn(min = 118.dp).clip(RoundedCornerShape(20.dp))
                        .background(previewGradient(index))
                        .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(20.dp)) else Modifier)
                        .clickable { projectFilter = if (selected) null else project }
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(project, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("$doneCount of ${projectTasks.size} tasks · $percent%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = .85f))
                    if (nextTask != null) Text("Next: ${nextTask.title}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .75f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = .28f)
                    )
                }
            }
            if (rowGroups.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    if (projectFilter != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PreviewChipLabel("Showing ${projectFilter}", MaterialTheme.colorScheme.primary)
        TextButton(onClick = { projectFilter = null }) { Text("Show all projects") }
    }
    PreviewSectionHead("All tasks", count = "$pageOpen open · ${state.tasks.size} loaded")
    TandemCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Find a task or project") }, leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = ""; vm.taskSearch("") }) { Icon(Icons.Default.Close, "Clear search") } }, singleLine = true)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("All" to null, "Open" to "PENDING", "In progress" to "IN_PROGRESS", "Completed" to "COMPLETED").forEach { (label, value) ->
                    FilterChip(selected = state.taskStatus == value, onClick = { vm.taskFilter(value) }, label = { Text(label) }, leadingIcon = if (state.taskStatus == value) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null)
                }
                FilledTonalButton(onClick = { vm.taskSearch(query) }) { Text("Search") }
            }
        }
    }
    if (state.tasks.isNotEmpty()) {
        // Plain local counter, not snapshot state (see panelIndex on Today):
        // writing state while composing would recompose the task list endlessly.
        var taskIndex = 0
        val visibleGroups = projectGroups.filterKeys { projectFilter == null || it == projectFilter }
        if (visibleGroups.isEmpty()) EmptyCard("No tasks match this project filter.")
        visibleGroups.forEach { (project, tasks) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PreviewTileIcon(Icons.Default.FolderOpen, projectIndexByName[project] ?: 0, size = 34.dp)
                Text(project, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                PreviewChipLabel("${tasks.count { it.status != "COMPLETED" }} open", MaterialTheme.colorScheme.primary)
            }
            tasks.forEach { task ->
                StaggeredReveal(taskIndex++) {
                TaskCard(task,
                    onStatus = if (task.canEdit) ({ if (task.status != "COMPLETED") { tandemHaptic(); com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "task:${task.id}") }; vm.updateTaskStatus(task.id, if (task.status == "COMPLETED") "PENDING" else "COMPLETED") }) else null,
                    onDelete = if (task.canDelete) ({ com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "task:${task.id}"); vm.deleteTask(task.id) }) else null,
                    onEdit = if (task.canEdit) ({ onEdit(task) }) else null,
                    onDetails = { details = task })
                }
            }
        }
    }
    details?.let { task ->
        TaskDetailsDialog(task, onDismiss = { details = null }, onEdit = if (task.canEdit) { { details = null; onEdit(task) } } else null,
            onComplete = if (task.canEdit) ({ if (task.status != "COMPLETED") { tandemHaptic(); com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(reminderContext, "task:${task.id}") }; vm.updateTaskStatus(task.id, if (task.status == "COMPLETED") "PENDING" else "COMPLETED"); details = null }) else null)
    }
    if (state.taskTotalPages > 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) { TextButton(onClick = { vm.taskPage(state.taskPage - 1) }, enabled = state.taskPage > 0) { Text("Previous") }; Text("${state.taskPage + 1} / ${state.taskTotalPages}"); TextButton(onClick = { vm.taskPage(state.taskPage + 1) }, enabled = state.taskPage + 1 < state.taskTotalPages) { Text("Next") } }
}

@Composable private fun TaskOverviewStat(label: String, value: Int, modifier: Modifier = Modifier, highlight: Boolean = false) {
    PreviewKpiTile(
        icon = when (label) {
            "Done" -> Icons.Default.CheckCircle
            "Overdue" -> Icons.Default.Warning
            else -> Icons.Default.TaskAlt
        },
        value = value.toString(),
        label = label,
        modifier = modifier,
        accent = if (highlight) MaterialTheme.colorScheme.error else null
    )
}


@Composable private fun PlannerModeHeader(
    calendarMode: Boolean, selected: LocalDate, today: LocalDate, itemCount: Int, classCount: Int,
    onPrevious: () -> Unit, onToday: () -> Unit, onNext: () -> Unit, onAdd: (() -> Unit)?
) {
    // Preview plain appbar: month kicker, title, day summary, then the
    // day/month navigation as a surface row below.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp))
        Column(Modifier.fillMaxWidth().padding(end = 150.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(selected.format(cachedMainFormatter("MMMM yyyy")).uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = .96.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(if (calendarMode) "Calendar" else "Planner", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            "${selected.format(cachedMainFormatter("EEEE, MMM d"))} · $itemCount plan${if (itemCount == 1) "" else "s"} · $classCount class${if (classCount == 1) "" else "es"}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onPrevious, modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface)) { Icon(Icons.Default.ChevronLeft, "Previous ${if (calendarMode) "month" else "day"}", tint = MaterialTheme.colorScheme.onSurface) }
            TextButton(onClick = onToday, modifier = Modifier.weight(1f)) { Text(if (selected == today) "Today" else "Go to today", fontWeight = FontWeight.Bold) }
            if (!calendarMode) onAdd?.let { FilledTonalButton(onClick = it) { Icon(Icons.Default.Add, null); Text("Plan") } }
            IconButton(onClick = onNext, modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface)) { Icon(Icons.Default.ChevronRight, "Next ${if (calendarMode) "month" else "day"}", tint = MaterialTheme.colorScheme.onSurface) }
        }
    }
}

@Composable private fun PlannerScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit, onAddAt: (LocalDate, LocalTime) -> Unit, onEdit: (PlannerDto) -> Unit, onEditRoutine: (RoutineDto) -> Unit, canCreate: Boolean, calendarMode: Boolean = false, onOpenPlanner: ((String) -> Unit)? = null) = PageColumn {
    val context = rememberTandemDialogContext()
    val selected = runCatching { LocalDate.parse(if (calendarMode) state.calendarDate else state.plannerDate) }.getOrDefault(accountToday(state.timezone))
    val today = accountToday(state.timezone)
    val visiblePlannerRows = if (calendarMode) state.calendarPlanner else state.planner
    val visibleAccountability = if (calendarMode) state.calendarAccountability else state.accountability
    val blocks = remember(selected, visiblePlannerRows, state.routines) { plannerBlocks(selected, visiblePlannerRows, state.routines) }
    val range = remember(selected, calendarMode) { plannerDateRange(selected, if (calendarMode) "MONTH" else "DAY") }
    val selectedMonth = remember(selected.year, selected.monthValue) { java.time.YearMonth.from(selected) }
    val monthSchedule = remember(selectedMonth, state.calendarPlanner, state.routines) {
        plannerMonthSchedule(selectedMonth.atDay(1), state.calendarPlanner, state.routines)
    }
    val plannerLoad = plannerLoadState(state.loading, state.error, visiblePlannerRows.isNotEmpty() || state.routines.isNotEmpty())
    var pendingDelete by remember { mutableStateOf<PlannerBlock?>(null) }
    var selectedDetails by remember { mutableStateOf<PlannerBlock?>(null) }
    var currentMinute by remember { mutableIntStateOf(LocalTime.now(runCatching { java.time.ZoneId.of(state.timezone) }.getOrDefault(java.time.ZoneId.systemDefault())).toSecondOfDay() / 60) }
    LaunchedEffect(state.timezone) {
        while (true) {
            currentMinute = LocalTime.now(runCatching { java.time.ZoneId.of(state.timezone) }.getOrDefault(java.time.ZoneId.systemDefault())).toSecondOfDay() / 60
            // Wake on the next minute boundary so the now-line flips on time
            // (setting the same minute again would not recompose anyway).
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
        }
    }
    val navigationMode = if (calendarMode) "MONTH" else "DAY"
    PlannerModeHeader(
        calendarMode = calendarMode, selected = selected, today = today,
        itemCount = if (calendarMode) monthSchedule.values.sumOf { it.size } else blocks.size,
        classCount = if (calendarMode) monthSchedule.values.sumOf { day -> day.count { it.routine } } else blocks.count { it.routine },
        onPrevious = { val target = plannerMove(selected, navigationMode, -1).toString(); if (calendarMode) vm.calendarMonth(target) else vm.plannerWindow(target, "DAY") },
        onToday = { if (calendarMode) vm.calendarMonth(today.toString()) else vm.plannerWindow(today.toString(), "DAY") },
        onNext = { val target = plannerMove(selected, navigationMode, 1).toString(); if (calendarMode) vm.calendarMonth(target) else vm.plannerWindow(target, "DAY") },
        onAdd = if (canCreate) onAdd else null
    )
    if (!calendarMode) {
        // Preview week strip: seven day tiles, the selected day lifted on the
        // gradient, today ringed, dots for the selected day's blocks.
        val weekStart = selected.minusDays((selected.dayOfWeek.value - 1).toLong())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (0L..6L).forEach { offset ->
                val date = weekStart.plusDays(offset)
                val isSelected = date == selected
                val isToday = date == today
                Surface(
                    onClick = { vm.plannerWindow(date.toString(), "DAY") },
                    modifier = Modifier.weight(1f).height(72.dp),
                    shape = RoundedCornerShape(17.dp),
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isToday -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(1.dp, if (isToday && !isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            date.dayOfWeek.name.take(3),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = .8.sp,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        if (isSelected && blocks.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            blocks.take(3).forEachIndexed { dotIndex, _ ->
                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (dotIndex == 1) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onPrimary))
                            }
                        } else Spacer(Modifier.height(5.dp))
                    }
                }
            }
        }
        PreviewSectionHead(
            selected.format(cachedMainFormatter("EEEE d")),
            count = "${blocks.size} block${if (blocks.size == 1) "" else "s"}"
        )
        state.studyPlannerCards?.let { cards ->
            StudyPlannerCards(studyPlannerCardsForDate(cards, selected))
        }
    }
    val accountabilityToday = visibleAccountability.filter { it.date == selected.toString() }
    if (accountabilityToday.isNotEmpty()) {
        PreviewSectionHead("Work accountability", count = "${accountabilityToday.size} today")
        accountabilityToday.forEach { item ->
            var showHistory by remember(item.id) { mutableStateOf(false) }
            TandemCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(item.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); AssistChip(onClick = {}, label = { Text(item.state.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }) }) }
                Text("${item.start ?: ""} – ${item.end ?: ""} · ${item.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.timedOut) Text("Automatic timeout recorded; a response now will be kept as late history.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { showHistory = !showHistory; if (showHistory && state.accountabilityEvents[item.id] == null) vm.loadAccountabilityEvents(item.id) }) { Text(if (showHistory) "Hide history" else "Event history") }
                if (showHistory) state.accountabilityEvents[item.id].orEmpty().forEach { event -> Text("${event.type.replace('_', ' ')} · ${event.occurredAt}${event.actor?.let { " · $it" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.state == "SCHEDULED" || item.state == "IN_PROGRESS") TextButton(onClick = { vm.respondAccountability(item.id, "COMPLETED") }) { Text("Completed") }
                    if (item.state == "AWAITING_RESPONSE" || item.state == "INCOMPLETE") {
                        TextButton(onClick = { vm.respondAccountability(item.id, "INCOMPLETE") }) { Text("Incomplete") }
                        TextButton(onClick = { vm.respondAccountability(item.id, "PARTIALLY_COMPLETED") }) { Text("Partial") }
                    }
                    if (item.state == "SCHEDULED") TextButton(onClick = { vm.cancelAccountability(item.id) }) { Text("Cancel") }
                }
            } }
        }
    }
    if (plannerLoad == PlannerLoadState.LOADING) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Loading your schedule…", style = MaterialTheme.typography.bodySmall) }
    if (plannerLoad == PlannerLoadState.ERROR) TandemCard(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text("Planner data could not be loaded."); OutlinedButton(onClick = { if (calendarMode) vm.refresh("Calendar") else vm.refresh("Planner") }) { Icon(Icons.Default.Refresh, null); Text("Retry") } } }
    if (calendarMode) {
        val days = monthSchedule.keys.toList()
        TandemCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) { listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                days.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) { week.forEach { date ->
                        val dayItems = monthSchedule[date].orEmpty()
                        val isSelected = date == selected
                        val inMonth = date.month == selected.month
                        Surface(onClick = { vm.calendarMonth(date.toString()) }, modifier = Modifier.weight(1f).height(58.dp), shape = RoundedCornerShape(14.dp),
                            color = when { isSelected -> MaterialTheme.colorScheme.primary; date == today -> MaterialTheme.colorScheme.secondaryContainer; !inMonth -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .24f); else -> MaterialTheme.colorScheme.surfaceContainerLow }) {
                            Column(Modifier.padding(vertical = 6.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(date.dayOfMonth.toString(), fontWeight = if (isSelected || date == today) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else if (!inMonth) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .65f) else MaterialTheme.colorScheme.onSurface)
                                if (dayItems.isEmpty()) Spacer(Modifier.height(5.dp)) else Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    dayItems.take(3).forEach { item ->
                                        val indicator = when { isSelected -> MaterialTheme.colorScheme.onPrimary; item.overdue -> MaterialTheme.colorScheme.error; item.status == "COMPLETED" -> MaterialTheme.colorScheme.tertiary; item.routine -> MaterialTheme.colorScheme.secondary; else -> MaterialTheme.colorScheme.primary }
                                        Box(Modifier.size(4.dp).clip(CircleShape).background(indicator))
                                    }
                                }
                            }
                        }
                    } } }
            }
        }
        TandemCard(Modifier.fillMaxWidth(), MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(selected.format(cachedMainFormatter("EEEE, MMM d")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${blocks.size} plan${if (blocks.size == 1) "" else "s"} · ${blocks.count { it.routine }} recurring class${if (blocks.count { it.routine } == 1) "" else "es"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (canCreate) Button(onClick = onAdd) { Icon(Icons.Default.Add, null); Text("Add plan") }
            }
        }
        if (onOpenPlanner != null) OutlinedButton(onClick = { onOpenPlanner(selected.toString()) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(8.dp)); Text("Open this day in Planner") }
        PreviewSectionHead("Your plans", count = "${blocks.size}")
        val selectedBlocks = blocks.sortedWith(compareBy<PlannerBlock>({ !it.allDay }, { it.start ?: LocalTime.MIN }, { it.title }))
        if (selectedBlocks.isEmpty()) EmptyCard("Nothing scheduled for this date.")
        else selectedBlocks.forEach { block ->
            PlannerBlockCard(block, onClick = { selectedDetails = block }, onEdit = if (block.routine) { if (block.canEdit) ({ block.routineSource?.let(onEditRoutine) }) else null } else if (block.canEdit) ({ block.source?.let(onEdit) }) else null, onStatus = if (!block.routine && block.canEdit) ({ block.source?.let { vm.updatePlannerStatus(it.id, it.date, if (it.status == "COMPLETED") "PENDING" else "COMPLETED") } }) else null, onDelete = if (block.canDelete) ({ pendingDelete = block }) else null)
        }
    } else {
        TandemCard(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PreviewTileIcon(Icons.Default.AutoAwesome, 2, size = 34.dp); Text("Smart planning suggestions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            Text("Rule-based suggestions use task priority, deadlines, and open work windows. Nothing is scheduled until you approve it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.plannerSuggestions.isEmpty()) Text("No open task fits a suggested slot on this date.", style = MaterialTheme.typography.bodySmall)
            state.plannerSuggestions.forEach { suggestion ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { Text(suggestion.title, fontWeight = FontWeight.Medium); Text("${displayTime(suggestion.start)}–${displayTime(suggestion.end)} · ${suggestion.reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (canCreate) TextButton(onClick = { vm.approvePlannerSuggestion(suggestion) }) { Text("Add") }
                }
            }
        } }
        val allDay = blocks.filter { it.allDay }
        if (allDay.isNotEmpty()) {
            PreviewSectionHead("All day", count = "${allDay.size}")
            allDay.forEach { PlannerBlockCard(it, onClick = { selectedDetails = it }, onEdit = if (it.routine) null else if (it.canEdit) ({ it.source?.let(onEdit) }) else null, onStatus = if (!it.routine && it.canEdit) ({ it.source?.let { row -> vm.updatePlannerStatus(row.id, row.date, if (row.status == "COMPLETED") "PENDING" else "COMPLETED") } }) else null, onDelete = if (it.canDelete) ({ pendingDelete = it }) else null) }
        }
        if (blocks.none { !it.allDay }) EmptyCard(if (allDay.isEmpty()) "Nothing scheduled for this day. Tap a time slot below to add an activity." else "No timed activities. Tap a time slot to add one.")
        else PreviewSectionHead("Timeline", count = "${blocks.count { !it.allDay }} activities")
        TandemCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) { Text("DAY TIMELINE", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, fontWeight = FontWeight.Bold); Text("24 hours · half-hour slots", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    AssistChip(onClick = {}, label = { Text("${blocks.count { !it.allDay }} plans") })
                }
                PlannerTimeline(blocks.filter { !it.allDay }, selected, today, currentMinute, canCreate, onCreateAt = onAddAt, onSelect = { selectedDetails = it })
            }
        }
        if (blocks.any { !it.allDay }) PreviewSectionHead("Blocks", count = "${blocks.count { !it.allDay }}")
        blocks.filter { !it.allDay }.forEach { block -> PlannerBlockCard(block, onClick = { selectedDetails = block }, onEdit = if (block.routine) { if (block.canEdit) ({ block.routineSource?.let(onEditRoutine) }) else null } else if (block.canEdit) ({ block.source?.let(onEdit) }) else null, onStatus = if (!block.routine && block.canEdit) ({ block.source?.let { row -> vm.updatePlannerStatus(row.id, row.date, if (row.status == "COMPLETED") "PENDING" else "COMPLETED") } }) else null, onDelete = if (block.canDelete) ({ pendingDelete = block }) else null, onDuplicate = if (!block.routine && canCreate) ({ block.source?.let { row ->
            DatePickerDialog(context, { _, year, month, day -> vm.duplicatePlanner(row, LocalDate.of(year, month + 1, day).toString()) }, selected.year, selected.monthValue - 1, selected.dayOfMonth).show()
        } }) else null) }
        if (canCreate) OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Add a block") }
        if (canCreate) Text("Tap any half-hour slot in the timeline to prefill a new activity.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    pendingDelete?.let { block -> TandemPopup(onDismissRequest = { pendingDelete = null }, title = { Text(if (block.routine) "Delete weekly class?" else "Permanently delete activity?") }, text = { Text(if (block.routine) "${block.title} will be removed from the weekly routine." else "${block.title} will be permanently removed. This action cannot be undone.") }, confirmButton = { TextButton(onClick = { if (block.routine) vm.deleteRoutineFromPlanner(block.id) { WorkReminderScheduler.cancelSeries(context, "routine:${block.id}") } else { com.tandem.mobile.notifications.WorkReminderScheduler.cancelItem(context, "planner:${block.id}"); vm.deletePlanner(block.id) }; pendingDelete = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }) }
    selectedDetails?.let { block -> TandemPopup(onDismissRequest = { selectedDetails = null }, title = { Text(block.title) }, text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text("${block.date.format(cachedMainFormatter("EEEE, MMM d"))} · ${if (block.allDay) "All day" else "${displayTime(block.start?.toString())}–${displayTime(block.end?.toString())}"}"); Text("${block.ownerName} · ${block.category}"); Text(block.status.replace('_', ' ')); block.description?.takeIf(String::isNotBlank)?.let { Text(it) }; block.source?.let { row -> Text("${row.recurrence.lowercase().replaceFirstChar { it.uppercase() }}${row.recurrenceUntil?.let { " · until $it" } ?: ""}"); row.taskId?.let { Text("Linked task #$it") }; row.goalId?.let { Text("Linked goal #$it") }; if (row.reminderMinutes >= 0) Text(if (row.reminderMinutes == 0) "Reminder at start" else "Reminder ${row.reminderMinutes} min before"); Text("Recurring activity edits apply to the series. Completion status is tracked for this date.", style = MaterialTheme.typography.bodySmall) }; block.routineSource?.let { it.room?.let { room -> Text("Room $room") }; it.instructor?.let { teacher -> Text("Instructor $teacher") } } } }, confirmButton = { TextButton(onClick = { selectedDetails = null }) { Text("Done") } }) }
}

@Composable private fun HabitsScreen(state: AppState, vm: AppViewModel, onAddHabit: () -> Unit, onAddRoutine: () -> Unit, onEditRoutine: (RoutineDto) -> Unit, canCreate: Boolean, onEditHabit: (HabitDto) -> Unit) = PageColumn {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var pendingRoutineDelete by remember { mutableStateOf<RoutineDto?>(null) }
    var pendingHabitDelete by remember { mutableStateOf<HabitDto?>(null) }
    ModuleHeading("Habits & Routines", "Tap the check to log today — keep the streak alive.")
    val habitToday = accountToday(state.timezone)
    val activeHabits = state.habits.filterNot { it.paused || it.archived }
    val routineToday = state.routines.count { it.weekday.equals(habitToday.dayOfWeek.name, ignoreCase = true) }
    ModuleSummaryStrip("Today · ${habitToday.format(cachedMainFormatter("EEE, MMM d"))}", listOf(
        "Active habits" to activeHabits.size.toString(),
        "Checked in" to activeHabits.count { habitToday.toString() in it.completedDays }.toString(),
        "Classes" to routineToday.toString()
    ))
    PreviewSectionHead(
        "Habits",
        count = "${activeHabits.size} active",
        actionLabel = if (canCreate) "New habit" else null,
        onAction = if (canCreate) onAddHabit else null
    )
    if (state.habits.isEmpty()) when (habitLoadState(state.loading, state.error, false)) {
        HabitLoadState.LOADING -> { LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading your habits…") }
        HabitLoadState.ERROR -> EmptyCard("Your habits could not be loaded. Check the error message above and retry.")
        else -> EmptyCard("Choose one small habit to begin. Your completion history stays saved when you pause or archive it.")
    }
    else state.habits.forEach { habit ->
        val today = runCatching { LocalDate.parse(habit.todayDate) }.getOrDefault(accountToday(state.timezone))
        val actions = habitActions(habit, today)
        HabitCard(habit, today,
            onToggle = if (actions.canComplete || actions.canUndo) ({ vm.toggleHabit(habit.id, today.toString()) }) else null,
            onEdit = if (actions.canEdit) ({ onEditHabit(habit) }) else null,
            onPause = if (actions.canPause) ({ vm.pauseHabit(habit.id, !habit.paused) }) else null,
            onArchive = if (actions.canArchive) ({ vm.archiveHabit(habit.id, !habit.archived) }) else null,
            onDelete = if (actions.canDelete) ({ pendingHabitDelete = habit }) else null)
    }
    PreviewSectionHead(
        "Routines",
        count = "${state.routines.size} classes",
        actionLabel = if (canCreate) "Add class" else null,
        onAction = if (canCreate) onAddRoutine else null
    )
    if (state.routines.isEmpty()) when (habitLoadState(state.loading, state.error, false)) {
        HabitLoadState.LOADING -> { LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading your weekly routine…") }
        HabitLoadState.ERROR -> EmptyCard("Your weekly routine could not be loaded. Check the error message above and retry.")
        else -> EmptyCard("No classes in the weekly routine yet.")
    }
    else routineOwnerSummaries(state.routines).forEach { owner ->
        TandemCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PreviewTileIcon(Icons.Default.School, 1, size = 36.dp); Text(owner.ownerName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); PreviewChipLabel("${owner.activeDays} days · ${owner.weeklyMinutes / 60}h ${owner.weeklyMinutes % 60}m", MaterialTheme.colorScheme.primary) }
                Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    val maxMinutes = owner.days.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
                    owner.days.forEach { day ->
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().fillMaxHeight((day.minutes.toFloat() / maxMinutes).coerceIn(0.04f, 1f)).clip(RoundedCornerShape(5.dp)).background(if (day.day == habitToday.dayOfWeek) Brush.verticalGradient(listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiary)) else Brush.verticalGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary))))
                            }
                            Text(day.day.name.take(1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                owner.days.filter { it.routines.isNotEmpty() }.forEach { day ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("${day.day.name.lowercase().replaceFirstChar { it.uppercase() }} · ${day.minutes / 60}h ${day.minutes % 60}m", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        day.routines.forEach { routine ->
                            ListItem(
                                leadingContent = { PreviewTileIcon(Icons.Default.School, 0, size = 36.dp) },
                                headlineContent = { Text(routine.subject, fontWeight = FontWeight.SemiBold) },
                                supportingContent = { Text("${displayTime(routine.start)}–${displayTime(routine.end)}${routine.room?.let { " · $it" } ?: ""}${routine.instructor?.let { " · $it" } ?: ""}") },
                                trailingContent = { Row { if (routine.canEdit) IconButton(onClick = { onEditRoutine(routine) }) { Icon(Icons.Default.Edit, "Edit class") }; if (routine.canDelete) IconButton(onClick = { pendingRoutineDelete = routine }) { Icon(Icons.Default.DeleteOutline, "Delete class") } } }
                            )
                        }
                    }
                }
            }
        }
    }
    pendingRoutineDelete?.let { routine -> TandemPopup(onDismissRequest = { pendingRoutineDelete = null }, title = { Text("Permanently delete class?") }, text = { Text("${routine.subject} will be permanently removed from the weekly routine. This action cannot be undone.") }, confirmButton = { TextButton(onClick = { vm.deleteRoutine(routine.id) { WorkReminderScheduler.cancelSeries(context, "routine:${routine.id}") }; pendingRoutineDelete = null }) { Text("Delete permanently", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { pendingRoutineDelete = null }) { Text("Cancel") } }) }
    pendingHabitDelete?.let { habit -> TandemPopup(onDismissRequest = { pendingHabitDelete = null }, title = { Text("Permanently delete habit?") }, text = { Text("${habit.name} and its completion history will be permanently removed. This cannot be undone.") }, confirmButton = { TextButton(onClick = { vm.deleteHabit(habit.id); pendingHabitDelete = null }) { Text("Delete permanently", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { pendingHabitDelete = null }) { Text("Cancel") } }) }
}



/**
 * The focus ring and its clock text, isolated in its own composable so the
 * once-a-second [nowState] tick recomposes only this ring — not the whole
 * Focus screen (form, insights, session history) around it.
 */
@Composable private fun FocusClockRing(
    current: FocusDto?,
    type: String,
    customMinutes: String,
    isStopwatch: Boolean,
    nowState: androidx.compose.runtime.State<Instant>
) {
    val clock = current?.let { focusClock(it, nowState.value) }
    val shownSeconds = when {
        current == null -> if (type == "STOPWATCH") 0L else (customMinutes.toIntOrNull()?.coerceIn(0, 240) ?: 0) * 60L
        isStopwatch || current.pausedAt != null -> clock?.elapsedSeconds ?: 0L
        else -> clock?.remainingSeconds ?: clock?.elapsedSeconds ?: 0L
    }
    val ringProgress = when {
        current == null -> if (type == "STOPWATCH") 0f else 1f
        isStopwatch -> ((clock?.elapsedSeconds ?: 0L) % 3600) / 3600f
        else -> clock?.progress ?: 0f
    }
    Box(
        Modifier.size(262.dp).semantics {
            contentDescription = if (current == null) "Ready, ${formatFocusClock(shownSeconds)} selected"
            else if (isStopwatch) "Elapsed time ${formatFocusClock(shownSeconds)}"
            else "${formatFocusClock(clock?.remainingSeconds ?: 0L)} remaining"
        },
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = { ringProgress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize(),
            strokeWidth = 13.dp,
            trackColor = Color.White.copy(alpha = .13f),
            color = MaterialTheme.colorScheme.secondary
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                when {
                    current == null -> "READY"
                    current.pausedAt != null -> "PAUSED"
                    isStopwatch -> "ELAPSED"
                    else -> "REMAINING"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(formatFocusClock(shownSeconds), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            Text(
                when {
                    current == null && type == "STOPWATCH" -> "counts up until you finish"
                    current == null -> "of ${customMinutes.ifBlank { "0" }} minutes"
                    isStopwatch -> "stopwatch session"
                    else -> "of ${current.plannedSeconds / 60} minutes · ${((clock?.progress ?: 0f) * 100).toInt()}% complete"
                },
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = .60f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun FocusScreen(state: AppState, vm: AppViewModel, canCreate: Boolean, canEdit: Boolean,
    loading: Boolean, error: String?, distractionFree: Boolean, onToggleDistractionFree: () -> Unit, requestNotificationPermission: () -> Unit) = PageColumn {
    val summary = state.focus
    val current = summary?.current
    // Held as a State object (not read here) so the once-a-second tick only
    // recomposes the clock ring that reads it, not the whole Focus screen
    // with its form, insights and 20 history cards.
    val nowState = remember { mutableStateOf(Instant.now()) }
    var type by rememberSaveable { mutableStateOf("FOCUS") }
    var customMinutes by rememberSaveable { mutableStateOf("25") }
    var selectedTask by rememberSaveable { mutableStateOf<Long?>(null) }
    var intention by rememberSaveable { mutableStateOf("") }
    var showInterruption by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var interruptionCategory by rememberSaveable { mutableStateOf("Distraction") }
    var interruptionMinutes by rememberSaveable { mutableStateOf("0") }
    var interruptionNotes by rememberSaveable { mutableStateOf("") }
    val finished = remember { mutableSetOf<Long>() }
    val context = LocalContext.current
    val timerNotificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()

    LaunchedEffect(current?.id, current?.startedAt, current?.pausedAt, current?.pausedSeconds, current?.plannedSeconds) {
        while (current != null) {
            nowState.value = Instant.now()
            val clock = focusClock(current, nowState.value)
            if (clock.due && current.id !in finished && canEdit) {
                finished.add(current.id)
                vm.finishFocus(current.id)
                break
            }
            // Wake on the next whole second so the displayed clock flips
            // exactly when the second does, instead of drifting.
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }

    val isStopwatch = current != null && (current.type == "STOPWATCH" || current.plannedSeconds <= 0)
    val startSeconds = if (type == "STOPWATCH") 0 else (customMinutes.toIntOrNull()?.takeIf { it in 1..240 } ?: 0) * 60
    val todaySessions = remember(summary, state.timezone) {
        summary?.recent?.count { it.startedAt.startsWith(accountToday(state.timezone).toString()) } ?: 0
    }
    val pagePadding = LocalTandemSpacing.current.pagePadding

    // Preview focus world: full-bleed indigo hero, glowing ring, duration
    // chips, round controls and session dots. The form and history live below.
    Box(
        Modifier.fillMaxWidth().layout { measurable, constraints ->
            val extra = pagePadding.roundToPx() * 2
            val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
        }.clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(rememberTandemHeroBrush())
    ) {
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 64.dp).size(292.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.secondary.copy(alpha = .30f), Color.Transparent)))
        )
        Column(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 62.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(40.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("FOCUS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("One thing at a time", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        current?.taskTitle?.takeIf(String::isNotBlank)
                            ?: intention.takeIf(String::isNotBlank)
                            ?: if (current != null) "${current.type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }} session" else "Protect your attention, one session at a time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = .68f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                if (current != null) IconButton(onClick = onToggleDistractionFree, modifier = Modifier.size(40.dp)) {
                    Icon(if (distractionFree) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, if (distractionFree) "Exit focus mode" else "Enter distraction-free focus", tint = Color.White)
                } else Spacer(Modifier.size(40.dp))
            }
            FocusClockRing(current, type, customMinutes, isStopwatch, nowState)
            if (current == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 25, 50).forEach { minutes ->
                        val selected = type == "FOCUS" && customMinutes == minutes.toString()
                        Surface(
                            onClick = { type = "FOCUS"; customMinutes = minutes.toString() },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = .08f),
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = .24f))
                        ) {
                            Text(
                                "$minutes min",
                                Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onSecondary else Color.White.copy(alpha = .80f)
                            )
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        if (isStopwatch) "Stopwatch" else "${current.plannedSeconds / 60} min",
                        "${current.interruptionCount} interruption${if (current.interruptionCount == 1) "" else "s"}"
                    ).forEach { label ->
                        Surface(shape = CircleShape, color = Color.White.copy(alpha = .10f), border = BorderStroke(1.dp, Color.White.copy(alpha = .20f))) {
                            Text(label, Modifier.padding(horizontal = 14.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = .85f))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (current == null) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = .07f))
                            .border(1.dp, Color.White.copy(alpha = .24f), CircleShape)
                            .clickable { type = "FOCUS"; customMinutes = "25" }
                            .semantics { contentDescription = "Reset duration to 25 minutes" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.RestartAlt, null, tint = Color.White) }
                    Box(
                        Modifier.size(76.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)))
                            .clickable(enabled = canCreate && validFocusDuration(type, startSeconds) && !loading) {
                                vm.startFocus(type, startSeconds, selectedTask, intention.trim().ifBlank { null })
                            }
                            .semantics { contentDescription = "Start focus session" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = .07f))
                            .border(1.dp, Color.White.copy(alpha = .24f), CircleShape)
                            .clickable { if (type != "STOPWATCH") customMinutes = ((customMinutes.toIntOrNull() ?: 25) + 5).coerceAtMost(240).toString() }
                            .semantics { contentDescription = "Add five minutes" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Add, null, tint = Color.White) }
                } else if (canEdit) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = .07f))
                            .border(1.dp, Color.White.copy(alpha = .24f), CircleShape)
                            .clickable(enabled = !loading) { showReset = true }
                            .semantics { contentDescription = "Reset timer" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.RestartAlt, null, tint = Color.White) }
                    Box(
                        Modifier.size(76.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)))
                            .clickable(enabled = !loading) { vm.toggleFocusPause(current.id, current.pausedAt != null) }
                            .semantics { contentDescription = if (current.pausedAt == null) "Pause session" else "Resume session" },
                        contentAlignment = Alignment.Center
                    ) { Icon(if (current.pausedAt == null) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = .07f))
                            .border(1.dp, Color.White.copy(alpha = .24f), CircleShape)
                            .clickable(enabled = !loading) { vm.finishFocus(current.id) }
                            .semantics { contentDescription = "Finish session" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Check, null, tint = Color.White) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(4) { dot ->
                    Box(
                        Modifier.size(9.dp).clip(CircleShape)
                            .background(if (dot < todaySessions.coerceAtMost(4)) MaterialTheme.colorScheme.tertiary else Color.White.copy(alpha = .20f))
                    )
                }
                Text(
                    "$todaySessions session${if (todaySessions == 1) "" else "s"} today",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = .62f)
                )
            }
        }
    }
    if (loading && summary == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading your focus session…") }
    else if (error != null && summary == null) { EmptyCard(error); OutlinedButton(onClick = { vm.refresh("Focus") }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Text("Try again") } }
    else if (summary == null) { EmptyCard("Focus history is unavailable. Refresh to try again."); OutlinedButton(onClick = { vm.refresh("Focus") }, Modifier.fillMaxWidth()) { Text("Refresh") } }
    else if (current == null) {
        PreviewSectionHead("Start a session", count = type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() })
        TandemCard { Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose a focus block or break. Your session is saved to your account.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OptionRow("Session type", type, listOf("FOCUS", "SHORT_BREAK", "LONG_BREAK", "STOPWATCH")) { type = it; customMinutes = when (it) { "SHORT_BREAK" -> "5"; "LONG_BREAK" -> "15"; "STOPWATCH" -> "0"; else -> "25" } }
            if (type != "STOPWATCH") {
                Text("Quick durations", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val presets = when (type) { "SHORT_BREAK" -> listOf(5, 10); "LONG_BREAK" -> listOf(15, 30); else -> listOf(25, 50) }
                    presets.forEach { minutes -> FilterChip(selected = customMinutes == minutes.toString(), onClick = { customMinutes = minutes.toString() }, label = { Text("$minutes min") }) }
                }
                OutlinedTextField(customMinutes, { raw -> customMinutes = raw.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), label = { Text("Custom duration (1–240 minutes)") }, suffix = { Text("min") }, singleLine = true)
            } else Text("Stopwatch counts upward until you finish the session.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.focusTasks.isNotEmpty()) {
                var taskExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = taskExpanded, onExpandedChange = { taskExpanded = it }) {
                    OutlinedTextField(state.focusTasks.firstOrNull { it.id == selectedTask }?.title ?: "No linked task", {}, Modifier.menuAnchor().fillMaxWidth(), readOnly = true, label = { Text("Task (optional)") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(taskExpanded) })
                    ExposedDropdownMenu(expanded = taskExpanded, onDismissRequest = { taskExpanded = false }) {
                        DropdownMenuItem(text = { Text("No linked task") }, onClick = { selectedTask = null; taskExpanded = false })
                        state.focusTasks.forEach { task -> DropdownMenuItem(text = { Text(task.title, maxLines = 1) }, onClick = { selectedTask = task.id; taskExpanded = false }) }
                    }
                }
            }
            OutlinedTextField(intention, { intention = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Intention or notes (optional)") }, minLines = 2, maxLines = 4)
            Button(onClick = { vm.startFocus(type, startSeconds, selectedTask, intention.trim().ifBlank { null }) }, enabled = canCreate && validFocusDuration(type, startSeconds) && !loading, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.PlayArrow, null); Text(if (type == "STOPWATCH") "Start stopwatch" else "Start ${customMinutes.ifBlank { "0" }} minute session")
            }
            if (!canCreate) Text("You need Create permission to start a session.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        } }
    } else {
        if (!timerNotificationsEnabled && !isStopwatch) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Timer notifications are disabled. Android may not alert you while TANDEM is in the background.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) } }) { Text("Settings") }
            }
        }
        current.notes?.takeIf(String::isNotBlank)?.let { notes ->
            TandemCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("Intention")
                    Text(notes, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (canEdit) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showInterruption = true }, Modifier.weight(1f), enabled = !loading) { Icon(Icons.Default.ReportProblem, null); Text("Log interruption") }
            OutlinedButton(onClick = { showReset = true }, Modifier.weight(1f), enabled = !loading) { Icon(Icons.Default.RestartAlt, null); Text("Reset") }
        }
    }

    // Displayed in whole minutes, so derive minutes: the per-second tick then
    // only invalidates this tile when the minute actually changes.
    val todayMinutes by remember(summary, current) {
        androidx.compose.runtime.derivedStateOf {
            ((summary?.todayFocusedSeconds ?: 0L) +
                if (current?.type == "FOCUS") focusClock(current, nowState.value).elapsedSeconds else 0L) / 60
        }
    }
    PreviewSectionHead("Focus insights")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        PreviewKpiTile(Icons.Default.Timer, "$todayMinutes min", "Today", Modifier.weight(1f))
        PreviewKpiTile(Icons.Default.AutoGraph, "${(summary?.totalFocusedSeconds ?: 0L) / 60} min", "All time", Modifier.weight(1f), accent = MaterialTheme.colorScheme.tertiary)
        PreviewKpiTile(Icons.Default.CenterFocusStrong, "${summary?.recent?.size ?: 0}", "Recent sessions", Modifier.weight(1f), accent = MaterialTheme.colorScheme.secondary)
    }
    PreviewSectionHead("Session history", count = "${summary?.recent?.size ?: 0}")
    if (summary?.recent.isNullOrEmpty()) EmptyCard("Completed and interrupted sessions will appear here.")
    else summary!!.recent.take(20).forEachIndexed { index, item ->
        TandemCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                PreviewTileIcon(if (item.type == "FOCUS") Icons.Default.CenterFocusStrong else Icons.Default.Coffee, index)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${item.ownerName} · ${formatFocusClock(item.elapsedSeconds.toLong())} · ${item.startedAt.replace('T', ' ').take(16)}${item.taskTitle?.let { "\nTask · $it" } ?: ""}${item.notes?.let { "\n$it" } ?: ""}${if (item.interruptionCount > 0) " · ${item.interruptionCount} interruption(s)" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PreviewChipLabel(if (item.completedAt != null) "Completed" else "Interrupted", if (item.completedAt != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
            }
        }
    }
    if (!summary?.interruptions.isNullOrEmpty()) {
        PreviewSectionHead("Recent interruptions", count = "${summary!!.interruptions.size}")
        summary!!.interruptions.take(10).forEach { entry -> TandemCard { ListItem(headlineContent = { Text(entry.category) }, supportingContent = { Text("${entry.durationMinutes} min · ${entry.occurredAt.replace('T', ' ').take(16)}${entry.notes?.let { "\n$it" } ?: ""}") }) } }
    }

    var showAlarmSettings by rememberSaveable { mutableStateOf(false) }
    PreviewSectionHead("Completion alarm")
    TandemCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            PreviewTileIcon(Icons.Default.NotificationsActive, 3)
            Column(Modifier.weight(1f)) { Text("Completion alarm", fontWeight = FontWeight.Bold); Text("Choose and preview your Focus sound", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = { showAlarmSettings = !showAlarmSettings }) { Text(if (showAlarmSettings) "Hide" else "Sounds") }
        }
    }
    if (showAlarmSettings) FocusAlarmSettings(requestNotificationPermission)

    if (showReset && current != null) TandemPopup(onDismissRequest = { showReset = false }, title = { Text("Reset this timer?") }, text = { Text("The session will keep its notes and task, and its timer will start again now.") }, confirmButton = { Button(onClick = { vm.resetFocus(current.id); showReset = false }) { Text("Reset timer") } }, dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } })
    if (showInterruption && current != null) TandemPopup(onDismissRequest = { showInterruption = false }, title = { Text("Log interruption") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(interruptionCategory, { interruptionCategory = it.take(60) }, label = { Text("What interrupted you?") }, singleLine = true)
        OutlinedTextField(interruptionMinutes, { interruptionMinutes = it.filter(Char::isDigit).take(4) }, label = { Text("Minutes") }, singleLine = true)
        OutlinedTextField(interruptionNotes, { interruptionNotes = it.take(500) }, label = { Text("Notes (optional)") }, minLines = 2)
    } }, confirmButton = { Button(onClick = { vm.recordFocusInterruption(current.id, interruptionCategory, interruptionMinutes.toIntOrNull() ?: 0, interruptionNotes.trim().ifBlank { null }); showInterruption = false }, enabled = interruptionCategory.isNotBlank() && (interruptionMinutes.toIntOrNull() ?: 0) <= 1440) { Text("Save") } }, dismissButton = { TextButton(onClick = { showInterruption = false }) { Text("Cancel") } })
}

@Composable private fun InsightsScreen(state: AppState, vm: AppViewModel) = PageColumn {
    val context = rememberTandemDialogContext()
    ModuleHeading("Insights", "Your activity, honestly — count-ups, not static numbers.")
    Text("Recorded activity and current progress, using ${state.timezone ?: "your account timezone"}.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val today = insightDateRange("today", Instant.now(), state.timezone)?.to ?: LocalDate.now()
    var customFrom by rememberSaveable(state.timezone) { mutableStateOf(state.insightFrom ?: today.minusDays(6).toString()) }
    var customTo by rememberSaveable(state.timezone) { mutableStateOf(state.insightTo ?: today.toString()) }
    val customValid = insightDateRange("custom", Instant.now(), state.timezone, customFrom, customTo) != null
    PreviewSectionHead("Date range", count = state.insightRange.replaceFirstChar { it.uppercase() })
    TandemCard { Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PreviewTileIcon(Icons.Default.CalendarMonth, 0, size = 34.dp); Text("Date range", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("today" to "Today", "last7" to "7 days", "last30" to "30 days", "custom" to "Custom").forEach { (key, label) ->
                FilterChip(selected = state.insightRange == key, onClick = {
                    if (key == "custom") vm.selectInsightRange("custom", customFrom, customTo)
                    else vm.selectInsightRange(key)
                }, label = { Text(label) })
            }
        }
        if (state.insightRange == "custom") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { val current = runCatching { LocalDate.parse(customFrom) }.getOrDefault(today.minusDays(6)); DatePickerDialog(context, { _, y, m, d -> customFrom = LocalDate.of(y, m + 1, d).toString() }, current.year, current.monthValue - 1, current.dayOfMonth).show() }, Modifier.weight(1f)) { Text("From · $customFrom", maxLines = 1) }
                OutlinedButton(onClick = { val current = runCatching { LocalDate.parse(customTo) }.getOrDefault(today); DatePickerDialog(context, { _, y, m, d -> customTo = LocalDate.of(y, m + 1, d).toString() }, current.year, current.monthValue - 1, current.dayOfMonth).show() }, Modifier.weight(1f)) { Text("To · $customTo", maxLines = 1) }
            }
            Button(onClick = { vm.selectInsightRange("custom", customFrom, customTo) }, enabled = customValid && !state.loading, modifier = Modifier.fillMaxWidth()) { Text("Apply custom range") }
        }
    } }

    val data = state.insight
    if (data == null && state.loading) { LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading your insights…") }
    else if (data == null && state.error != null) { EmptyCard("Insights could not be loaded."); OutlinedButton(onClick = { vm.refresh("Insights") }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Text("Retry") } }
    else if (data == null) { EmptyCard("No analytics are available yet."); OutlinedButton(onClick = { vm.refresh("Insights") }, Modifier.fillMaxWidth()) { Text("Refresh") } }
    else {
        ModuleSummaryStrip("Selected period · ${insightDateLabel(data.from)} – ${insightDateLabel(data.to)}", listOfNotNull(
            data.completedTasks?.let { "Completed tasks" to it.toString() },
            data.focusMinutes?.let { "Focus minutes" to it.toString() },
            data.habitConsistencyPercent?.let { "Habit consistency" to "$it%" }
        ).take(3))
        Text("Selected period · ${insightDateLabel(data.from)} – ${insightDateLabel(data.to)} · ${data.timezone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (data.taskTotal != null) {
            PreviewSectionHead("Tasks", count = data.completionPercent?.let { "$it% complete" })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Current total", data.taskTotal.toString(), Modifier.weight(1f))
                MetricCard("Completed", (data.completedTaskRecords ?: 0L).toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                data.completionPercent?.let { MetricCard("Completion", "$it%", Modifier.weight(1f)) }
                data.completedTasks?.let { MetricCard("Completed in range", it.toString(), Modifier.weight(1f)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                data.createdTasks?.let { MetricCard("Created in range", it.toString(), Modifier.weight(1f)) }
                data.overdueTasks?.let { MetricCard("Overdue now", it.toString(), Modifier.weight(1f)) }
            }
            data.taskTrend?.let { InsightTaskChart(it) }
            if (data.estimatedMinutes != null && data.actualMinutes != null) {
                PreviewSectionHead("Estimates vs tracked")
                InsightTimeComparison(data.estimatedMinutes, data.actualMinutes)
                Text("These are current task record totals; the selected range applies to the activity chart above.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (data.activeGoals != null) {
            PreviewSectionHead("Goals", count = "${data.activeGoals} active")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Active goals", data.activeGoals.toString(), Modifier.weight(1f))
                data.goalProgress?.let { MetricCard("Average progress", "$it%", Modifier.weight(1f)) }
            }
            data.goalProgress?.let { ProgressCard("Current goal progress", it, 100) }
            if (data.activeGoals == 0L) EmptyCard("There are no active goals in the visible data.")
        }
        if (data.focusMinutes != null) {
            PreviewSectionHead("Focus", count = "${data.focusMinutes} min")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Focus time", "${data.focusMinutes} min", Modifier.weight(1f))
                data.focusSessions?.let { MetricCard("Sessions", it.toString(), Modifier.weight(1f)) }
            }
            data.focusTrend?.let { InsightFocusChart(it) }
        }
        if (data.activeHabits != null) {
            PreviewSectionHead("Habits", count = data.habitConsistencyPercent?.let { "$it% consistent" })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Visible habits", data.activeHabits.toString(), Modifier.weight(1f))
                data.habitCompletions?.let { MetricCard("Check-ins in range", it.toString(), Modifier.weight(1f)) }
            }
            data.habitConsistencyPercent?.let { ProgressCard("Daily / selected-day consistency", it, 100) }
            data.habitTrend?.let { InsightHabitChart(it) }
            if (data.habitConsistencyPercent == null) Text("Consistency is unavailable when there are no scheduled daily or selected-day check-ins in this range.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        data.learningProgress?.let { progress ->
            PreviewSectionHead("Learning", count = "$progress%")
            ProgressCard("Average topic progress", progress, 100)
        }
        if (data.interruptions != null) {
            PreviewSectionHead("Interruptions", count = "${data.interruptions} logged")
            MetricCard("Logged in range", data.interruptions.toString(), Modifier.fillMaxWidth())
            val types = data.distractionTypes.orEmpty().entries.sortedByDescending { it.value }
            if (types.isEmpty()) EmptyCard("No interruptions were logged in this period.")
            else types.forEach { (category, count) ->
                TandemCard { Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row { Text(category, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text(count.toString()) }
                    LinearProgressIndicator(progress = { chartBarFraction(count, types.maxOf { it.value }) }, Modifier.fillMaxWidth().padding(top = 8.dp))
                } }
            }
        }
    }
}

@Composable private fun InsightTaskChart(buckets: List<InsightTaskBucketDto>) {
    PreviewSectionHead("Task activity")
    if (buckets.isEmpty()) { EmptyCard("No task activity in this period."); return }
    TandemCard { Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Created and completed by day or week", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val maxValue = buckets.maxOfOrNull { maxOf(it.created, it.completed) } ?: 0L
        val gridColor = MaterialTheme.colorScheme.outlineVariant
        val createdColor = MaterialTheme.colorScheme.tertiary
        val completedColor = MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = "Task activity chart, created and completed tasks" }) {
            val plotHeight = size.height - 8.dp.toPx(); val step = size.width / buckets.size.coerceAtLeast(1); val barWidth = (step * .26f).coerceAtLeast(2.dp.toPx())
            for (line in 0..3) { val y = plotHeight - plotHeight * line / 3f; drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx()) }
            buckets.forEachIndexed { index, item ->
                val center = step * (index + .5f); val createdHeight = plotHeight * chartBarFraction(item.created, maxValue); val completedHeight = plotHeight * chartBarFraction(item.completed, maxValue)
                drawRoundRect(createdColor, androidx.compose.ui.geometry.Offset(center - barWidth - 1.dp.toPx(), plotHeight - createdHeight), androidx.compose.ui.geometry.Size(barWidth, createdHeight), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                drawRoundRect(completedColor, androidx.compose.ui.geometry.Offset(center + 1.dp.toPx(), plotHeight - completedHeight), androidx.compose.ui.geometry.Size(barWidth, completedHeight), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            }
        }
        InsightBucketLabels(buckets.map { InsightTaskBucketDto(it.start, it.end, 0, 0) })
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { InsightLegend(MaterialTheme.colorScheme.tertiary, "Created"); InsightLegend(MaterialTheme.colorScheme.primary, "Completed") }
    } }
}

@Composable private fun InsightFocusChart(buckets: List<InsightFocusBucketDto>) {
    PreviewSectionHead("Focus trend", count = "minutes")
    if (buckets.isEmpty()) { EmptyCard("No completed focus sessions in this period."); return }
    TandemCard { Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Focus minutes by day or week", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val maxValue = buckets.maxOfOrNull { it.focusMinutes } ?: 0L
        val gridColor = MaterialTheme.colorScheme.outlineVariant
        val barColor = MaterialTheme.colorScheme.secondary
        val highlightColor = MaterialTheme.colorScheme.tertiary
        Canvas(Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = "Focus minutes trend chart" }) {
            val plotHeight = size.height - 8.dp.toPx(); val step = size.width / buckets.size.coerceAtLeast(1); val barWidth = (step * .55f).coerceAtLeast(3.dp.toPx())
            for (line in 0..3) { val y = plotHeight - plotHeight * line / 3f; drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx()) }
            buckets.forEachIndexed { index, item -> val h = plotHeight * chartBarFraction(item.focusMinutes, maxValue); val left = step * index + (step - barWidth) / 2; drawRoundRect(if (item.focusMinutes == maxValue && maxValue > 0) highlightColor else barColor, androidx.compose.ui.geometry.Offset(left, plotHeight - h), androidx.compose.ui.geometry.Size(barWidth, h), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx())) }
        }
        InsightBucketLabels(buckets.map { InsightTaskBucketDto(it.start, it.end, 0, 0) })
    } }
}

@Composable private fun InsightHabitChart(points: List<InsightHabitPointDto>) {
    if (points.isEmpty()) return
    TandemCard { Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Habit check-ins by date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val maxValue = points.maxOfOrNull { it.completions } ?: 0L
        val gridColor = MaterialTheme.colorScheme.outlineVariant
        val barColor = MaterialTheme.colorScheme.tertiary
        Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = "Habit check-ins trend chart" }) {
            val plotHeight = size.height - 8.dp.toPx(); val step = size.width / points.size.coerceAtLeast(1); val barWidth = (step * .55f).coerceAtLeast(2.dp.toPx())
            for (line in 0..2) { val y = plotHeight - plotHeight * line / 2f; drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx()) }
            points.forEachIndexed { index, item -> val h = plotHeight * chartBarFraction(item.completions, maxValue); val left = step * index + (step - barWidth) / 2; drawRoundRect(barColor, androidx.compose.ui.geometry.Offset(left, plotHeight - h), androidx.compose.ui.geometry.Size(barWidth, h), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx())) }
        }
        InsightBucketLabels(points.map { InsightTaskBucketDto(it.date, it.date, 0, 0) })
    } }
}

@Composable private fun InsightBucketLabels(buckets: List<InsightTaskBucketDto>) {
    val stride = insightLabelStride(buckets.size)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        buckets.forEachIndexed { index, bucket -> if (index % stride == 0 || index == buckets.lastIndex) Text(insightTrendLabel(bucket, buckets.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable private fun InsightLegend(color: Color, label: String) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color)); Text(label, style = MaterialTheme.typography.labelSmall) } }

@Composable private fun InsightTimeComparison(estimated: Int, actual: Int) {
    val max = maxOf(estimated, actual, 1)
    TandemCard { Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth()) { Text("Estimated", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("${estimated / 60}h ${estimated % 60}m", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        LinearProgressIndicator(progress = { estimated.toFloat() / max }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), trackColor = MaterialTheme.colorScheme.surfaceVariant)
        Row(Modifier.fillMaxWidth()) { Text("Tracked", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("${actual / 60}h ${actual % 60}m", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary) }
        LinearProgressIndicator(progress = { actual.toFloat() / max }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = MaterialTheme.colorScheme.tertiary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
    } }
}

private fun insightDateLabel(value: String): String = runCatching { LocalDate.parse(value).format(cachedMainFormatter("MMM d, yyyy")) }.getOrDefault(value)

@Composable private fun NotificationsScreen(state: AppState, vm: AppViewModel, requestPermission: () -> Unit, onOpen: (NoticeDto) -> Unit) = PageColumn {
    val context = LocalContext.current
    val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    var snoozeTarget by remember { mutableStateOf<NoticeDto?>(null) }
    var snoozeMenu by remember { mutableStateOf(false) }
    ModuleHeading("Notifications", if (state.notificationUnread > 0) "${state.notificationUnread} unread. Open one, snooze it, or mark it read." else "All caught up. Nothing needs you.")
    ModuleSummaryStrip("Inbox", listOf(
        "Unread total" to state.notificationUnread.toString(),
        "Loaded here" to state.notifications.size.toString(),
        "Filter" to state.notificationReadFilter.lowercase().replaceFirstChar { it.uppercase() }
    ))
    if (!notificationsEnabled) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Device notifications are off", fontWeight = FontWeight.SemiBold)
            Text("You can still review notifications here. Android will not show reminder alerts until permission is enabled.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = requestPermission) { Icon(Icons.Default.NotificationsActive, null); Text("Enable device notifications") }
        }
    }
    PreviewSectionHead(
        "Inbox",
        count = "${state.notificationUnread} unread",
        actionLabel = if (state.notificationUnread > 0 && state.moduleAccess["NOTIFICATIONS"]?.edit == true) "Mark all read" else null,
        onAction = if (state.notificationUnread > 0 && state.moduleAccess["NOTIFICATIONS"]?.edit == true) ({ if (!state.loading) vm.markAllNotificationsRead() }) else null
    )
    TandemCard { Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { PreviewTileIcon(Icons.Default.Search, 2, size = 34.dp); Text("Filter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL" to "All", "UNREAD" to "Unread", "READ" to "Read").forEach { (key, label) ->
                FilterChip(selected = state.notificationReadFilter == key, onClick = { vm.notificationFilters(readFilter = key) }, label = { Text(label) })
            }
        }
        OptionRow("Category", notificationCategoryLabel(state.notificationTypeFilter), listOf("All categories", "Task reminders", "Task deadlines", "Task created", "Task status changes", "Goal deadlines", "Schedule reminders", "Habit reminders")) { label ->
            vm.notificationFilters(type = notificationCategoryKey(label))
        }
    } }
    if (state.loading && state.notifications.isEmpty()) { LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading notifications…") }
    else if (state.error != null && state.notifications.isEmpty()) {
        EmptyCard("Notifications could not be loaded. Check your connection and try again.")
        OutlinedButton(onClick = { vm.refresh("Notifications") }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Text("Retry") }
    } else if (state.notifications.isEmpty()) {
        EmptyCard(if (state.notificationReadFilter == "UNREAD") "You have no unread notifications." else "No notifications match these filters.")
        OutlinedButton(onClick = { vm.refresh("Notifications") }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Text("Refresh") }
    } else {
state.notifications.forEachIndexed { noticeIndex, notice ->
            val noticeIcon = when {
                notice.type.contains("TASK", true) -> Icons.Default.TaskAlt
                notice.type.contains("GOAL", true) -> Icons.Default.Flag
                notice.type.contains("HABIT", true) -> Icons.Default.Repeat
                notice.type.contains("SCHEDULE", true) || notice.type.contains("PLANNER", true) -> Icons.Default.Schedule
                else -> if (notice.read) Icons.Default.NotificationsNone else Icons.Default.NotificationsActive
            }
            TandemCard(
                Modifier.fillMaxWidth(),
                containerColor = if (notice.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = .38f)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Box(
                            Modifier.padding(top = 6.dp).size(9.dp).clip(CircleShape)
                                .background(if (notice.read) Color.Transparent else MaterialTheme.colorScheme.primary)
                        )
                        PreviewTileIcon(noticeIcon, noticeIndex)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(notice.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (notice.read) FontWeight.SemiBold else FontWeight.Bold)
                            Text(notice.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${notificationCategoryLabel(notice.type)} · ${notificationTimestamp(notice.createdAt, state.timezone)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!notice.read) PreviewChipLabel("Unread", MaterialTheme.colorScheme.primary)
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (canOpenNotificationDestination(notice.link, state.role, state.moduleAccess)) TextButton(onClick = { onOpen(notice) }) { Icon(Icons.Default.OpenInNew, null); Text("Open") }
                        if (!notice.read && state.moduleAccess["NOTIFICATIONS"]?.edit == true) TextButton(onClick = { vm.markRead(notice.id) }, enabled = !state.loading) { Icon(Icons.Default.MarkEmailRead, null); Text("Mark read") }
                        if (state.moduleAccess["NOTIFICATIONS"]?.edit == true) Box {
                            TextButton(onClick = { snoozeTarget = notice; snoozeMenu = true }, enabled = !state.loading) { Icon(Icons.Default.Snooze, null); Text("Snooze") }
                            DropdownMenu(expanded = snoozeMenu && snoozeTarget?.id == notice.id, onDismissRequest = { snoozeMenu = false }) {
                                listOf(1 to "1 hour", 8 to "8 hours", 24 to "Tomorrow").forEach { (hours, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { vm.snoozeNotification(notice.id, hours); snoozeMenu = false; snoozeTarget = null }) }
                            }
                        }
                        if (state.moduleAccess["NOTIFICATIONS"]?.delete == true) TextButton(onClick = { vm.dismissNotification(notice.id) }, enabled = !state.loading) { Icon(Icons.Default.Close, null); Text("Dismiss") }
                    }
                }
            }
        }
        if (state.notificationTotalPages > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.notificationPage(state.notificationPage - 1) }, enabled = state.notificationPage > 0 && !state.loading) { Text("Previous") }
            Text("Page ${state.notificationPage + 1} of ${state.notificationTotalPages}", style = MaterialTheme.typography.labelMedium)
            Button(onClick = { vm.notificationPage(state.notificationPage + 1) }, enabled = state.notificationPage + 1 < state.notificationTotalPages && !state.loading) { Text("Next") }
        }
    }
}

private fun notificationTimestamp(value: String, timezone: String?): String = runCatching {
    java.time.Instant.parse(value).atZone(java.time.ZoneId.of(timezone ?: "UTC"))
        .format(cachedMainFormatter("MMM d · h:mm a"))
}.getOrDefault(value)

@Composable private fun AdminScreen(state: AppState, vm: AppViewModel) = PageColumn {
    LaunchedEffect(state.adminNotice) {
        state.adminNotice?.let { vm.notify(it, com.tandem.mobile.ui.ToastTone.Success) }
    }
    ModuleHeading("User Management", "Who's in, and what they can see.")
    ModuleSummaryStrip("Account status", listOf(
        "Accounts" to state.users.size.toString(),
        "Active" to state.users.count { it.active }.toString(),
        "Inactive" to state.users.count { !it.active }.toString()
    ))
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AdminUserFilter.ALL) }
    var pendingStatus by remember { mutableStateOf<AdminUserDto?>(null) }
    var inviteDialog by remember { mutableStateOf(false) }
    var revokeTarget by remember { mutableStateOf<InvitationDto?>(null) }
    var resetTarget by remember { mutableStateOf<AdminUserDto?>(null) }
    PreviewSectionHead("Invitations", count = "${state.invitations.count { it.usable }} active", actionLabel = "New invitation") { inviteDialog = true }
    Text("Create a code, copy or share it, and the new member registers with it. Codes are shown once and stored hashed.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    if (state.invitations.isEmpty()) EmptyCard("No invitations yet. Tap New invitation to make a code.")
    state.invitations.forEach { invitation ->
        TandemCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Invitation #${invitation.id}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Used ${invitation.usedCount} of ${invitation.usageLimit} · " + (invitation.expiresAt?.let { "expires ${it.take(10)}" } ?: "never expires"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PreviewChipLabel(if (invitation.usable) "Active" else "Expired / used", if (invitation.usable) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                if (invitation.usable) TextButton(onClick = { revokeTarget = invitation }) { Text("Revoke") }
            }
        }
    }
    PreviewSectionHead("Members", count = "${state.users.size} accounts")
    TandemCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search name, email, or role") }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminUserFilter.values().forEach { option -> FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) }) }
            }
        }
    }
    if (state.loading && state.users.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (!state.error.isNullOrBlank()) Text(state.error, color = MaterialTheme.colorScheme.error)
    state.adminNotice?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
    val visibleUsers = filterAdminUsers(state.users, query, filter)
    if (visibleUsers.isEmpty()) EmptyCard(if (state.users.isEmpty()) "No accounts available." else "No accounts match this search and filter.")
visibleUsers.forEach { user ->
        val isAdmin = user.role == "MASTER_ADMIN"
        TandemCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(user.displayName)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(user.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("${user.email} · ${user.timezone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    PreviewChipLabel(
                        if (isAdmin) "Admin" else user.role.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                        if (isAdmin) rememberTandemSurfaceTokens().amberText else MaterialTheme.colorScheme.primary
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewChipLabel(if (user.active) "Active" else "Inactive", if (user.active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                    Spacer(Modifier.weight(1f))
                    if (!isAdmin) TextButton(onClick = { pendingStatus = user }) { Text(if (user.active) "Deactivate" else "Activate") }
                    else Text("Master administrator", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!isAdmin) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.loadUserFeatures(user.id) }) { Text("Module access") }
                    OutlinedButton(onClick = { resetTarget = user }) { Text("Reset password") }
                }
            }
        }
    }
    pendingStatus?.let { user ->
        val nextActive = !user.active
        TandemPopup(
            onDismissRequest = { pendingStatus = null },
            title = { Text(if (nextActive) "Activate account?" else "Deactivate account?") },
            text = { Text("${user.displayName} (${user.email}) will ${if (nextActive) "be able to sign in" else "lose access to sign in"}.") },
            confirmButton = { TextButton(onClick = { pendingStatus = null; vm.setUserActive(user.id, nextActive) }) { Text(if (nextActive) "Activate" else "Deactivate") } },
            dismissButton = { TextButton(onClick = { pendingStatus = null }) { Text("Cancel") } }
        )
    }
    if (state.featureAccessRows.isNotEmpty() && state.featureAccessUserId != null) FeatureAccessEditor(state, vm)
    if (state.role == "MASTER_ADMIN" && state.users.count { it.role != "MASTER_ADMIN" } >= 2) PermissionEditor(state, vm)
    else if (state.role == "MASTER_ADMIN") {
        PreviewSectionHead("Privacy · who can see whose data", count = "per module")
        EmptyCard("Add at least two member accounts to set cross-member privacy rules. The Master Admin sees members who completed sharing setup; location and screen time also need the member's own switch on.")
    }
    AdminSharingSection(state, vm)
    AdminModerationSection(state, vm)
    if (inviteDialog) CreateInvitationSheet(onDismiss = { inviteDialog = false }) { uses, days -> inviteDialog = false; vm.createInvitation(uses, days) }
    state.createdInvitation?.let { created ->
        SecretSheet("Invitation code", "Copy or share this code now. It will not be shown again. " + (created.expiresAt?.let { "Expires ${it.take(10)}" } ?: "Never expires — revoke it anytime to stop it") + ", ${created.usageLimit} use(s).", created.code) { vm.dismissCreatedInvitation() }
    }
    revokeTarget?.let { invitation ->
        TandemPopup(onDismissRequest = { revokeTarget = null }, title = { Text("Revoke invitation?") },
            text = { Text("Invitation #${invitation.id} will stop working immediately. Anyone who already registered keeps their account.") },
            confirmButton = { TextButton(onClick = { revokeTarget = null; vm.revokeInvitation(invitation.id) }) { Text("Revoke") } },
            dismissButton = { TextButton(onClick = { revokeTarget = null }) { Text("Cancel") } })
    }
    resetTarget?.let { user -> ResetPasswordSheet(user, onDismiss = { resetTarget = null }) { temporary -> resetTarget = null; vm.resetUserPassword(user, temporary) } }
    state.temporaryPassword?.let { temporary ->
        SecretSheet("Temporary password", "Give this to ${state.temporaryPasswordFor ?: "the member"} now. It will not be shown again, and they must change it on next sign-in.", temporary) { vm.dismissTemporaryPassword() }
    }
}

@Composable private fun SecretSheet(title: String, note: String, secret: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    TandemPopup(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(secret, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { clipboard.setText(AnnotatedString(secret)) }) { Text("Copy") }
                OutlinedButton(onClick = {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, secret)
                    }
                    context.startActivity(android.content.Intent.createChooser(send, title))
                }) { Text("Share") }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }, dismissButton = { })
}

@Composable private fun CreateInvitationSheet(onDismiss: () -> Unit, onCreate: (Int, Int?) -> Unit) {
    var uses by remember { mutableIntStateOf(1) }
    var days by remember { mutableStateOf<Int?>(null) } // null = never expires (default)
    TandemPopup(onDismissRequest = onDismiss, title = { Text("New invitation code") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("The new member registers in the app with this code. All modules are included; you can restrict them afterwards under Module access.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Uses", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 2, 5, 10).forEach { option -> FilterChip(selected = uses == option, onClick = { uses = option }, label = { Text(option.toString()) }) } }
            Text("Expires", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                FilterChip(selected = days == null, onClick = { days = null }, label = { Text("Never") })
                listOf(1, 7, 30).forEach { option -> FilterChip(selected = days == option, onClick = { days = option }, label = { Text("$option day" + if (option == 1) "" else "s") }) }
            }
            Text("Never-expiring codes work until you revoke them.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { Button(onClick = { onCreate(uses, days) }) { Text("Create code") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun ResetPasswordSheet(user: AdminUserDto, onDismiss: () -> Unit, onReset: (String?) -> Unit) {
    var generate by remember { mutableStateOf(true) }
    var own by remember { mutableStateOf("") }
    TandemPopup(onDismissRequest = onDismiss, title = { Text("Reset password for ${user.displayName}?") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${user.email} will be signed out everywhere and must change the temporary password on next sign-in.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = generate, onClick = { generate = true }, label = { Text("Generate for me") })
                FilterChip(selected = !generate, onClick = { generate = false }, label = { Text("Set my own") })
            }
            if (!generate) OutlinedTextField(own, { own = it }, Modifier.fillMaxWidth(), label = { Text("Temporary password (12+ characters)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        }
    }, confirmButton = { Button(onClick = { onReset(if (generate) null else own) }, enabled = generate || own.length >= 12) { Text("Reset password") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun FeatureAccessEditor(state: AppState, vm: AppViewModel) {
    val userId = state.featureAccessUserId ?: return
    val member = state.users.firstOrNull { it.id == userId }
    val edited = remember(state.featureAccessRows, userId) { mutableStateListOf<FeatureAccessDto>().apply { addAll(state.featureAccessRows) } }
    PreviewSectionHead("Module access", count = member?.displayName ?: "member")
    Text("Modules ${member?.displayName ?: "this member"} can open in the app and on the web. Settings always stays available.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    edited.forEachIndexed { index, row ->
        TandemCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Switch(row.enabled, { enabled -> edited[index] = row.copy(enabled = enabled) })
            }
        }
    }
    Button(onClick = { vm.saveUserFeatures(userId, edited.filter { it.enabled }.map { it.feature }) }, Modifier.fillMaxWidth(), enabled = !state.loading) { Text("Save module access") }
}

@Composable private fun PermissionEditor(state: AppState, vm: AppViewModel) {
    val members = remember(state.users) { state.users.filter { it.role != "MASTER_ADMIN" } }
    var owner by remember(state.users) { mutableStateOf(members.firstOrNull()?.id) }
    var viewer by remember(state.users) { mutableStateOf(members.getOrNull(1)?.id ?: members.firstOrNull()?.id) }
    PreviewSectionHead("Data permissions", count = "per module")
    Text("Choose a data owner and viewer, then grant each operation separately. Create applies only to the viewer's own account. Master Admin retains full access.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    TandemCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminAccountSelector("Data owner · whose records", members, owner) { owner = it }
            AdminAccountSelector("Viewer · receives access", members, viewer) { viewer = it }
            Button(onClick = { val o = owner; val v = viewer; if (o != null && v != null) vm.loadPermissions(o, v) }, enabled = owner != null && viewer != null && !state.loading, modifier = Modifier.fillMaxWidth()) { Text("Load effective access") }
        }
    }
    if (state.loading && state.permissions.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.permissions.isEmpty()) Text("Select two different member accounts and load access settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.permissions.isNotEmpty()) {
        val edited = remember(state.permissions) { mutableStateListOf<PermissionDto>().apply { addAll(state.permissions) } }
        Text("Effective permissions for ${state.users.firstOrNull { it.id == state.permissionViewer }?.displayName ?: "selected viewer"} on ${state.users.firstOrNull { it.id == state.permissionOwner }?.displayName ?: "selected owner's"} data")
        edited.forEachIndexed { index, p ->
            TandemCard(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PreviewTileIcon(iconFor(p.label), index, size = 34.dp)
                    Text(p.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    PreviewChipLabel(p.provenance, MaterialTheme.colorScheme.secondary)
                }
                PermissionSwitch("View", p.view) { edited[index] = updatePermission(edited[index], "View", it) }
                PermissionSwitch("Create in viewer's own account", p.create, enabled = state.permissionOwner == state.permissionViewer) { edited[index] = updatePermission(edited[index], "Create", it) }
                PermissionSwitch("Edit owner's records", p.edit) { edited[index] = updatePermission(edited[index], "Edit", it) }
                PermissionSwitch("Delete owner's records", p.delete) { edited[index] = updatePermission(edited[index], "Delete", it) }
                Text("Effective source: ${p.provenance}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }
        }
        Button(onClick = {
            val view = edited.filter { it.view }.map { it.module }
            val create = edited.filter { it.create }.map { it.module }
            val edit = edited.filter { it.edit }.map { it.module }
            val delete = edited.filter { it.delete }.map { it.module }
            vm.savePermissions(view, create, edit, delete)
        }, Modifier.fillMaxWidth(), enabled = !state.loading) { Text("Save permissions") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AdminAccountSelector(label: String, accounts: List<AdminUserDto>, selectedId: Long?, onSelected: (Long) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = accounts.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(value = selected?.let { "${it.displayName} · ${it.email}" } ?: "Select account", onValueChange = {}, readOnly = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(), label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            accounts.forEach { account -> DropdownMenuItem(text = { Text("${account.displayName} · ${account.email}") }, onClick = { onSelected(account.id); expanded = false }) }
        }
    }
}

@Composable private fun PermissionSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChecked: (Boolean) -> Unit) { Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant); Switch(checked, onChecked, enabled = enabled) } }

@Composable private fun SettingsScreen(state: AppState, vm: AppViewModel, onRequestNotificationPermission: () -> Unit, updateController: AppUpdateController, onPassword: () -> Unit) = PageColumn {
    ModuleHeading("Settings", "Appearance, motion, sounds and privacy.")
    val settings = state.settings
    if (settings == null) {
        if (state.loading) { LinearProgressIndicator(Modifier.fillMaxWidth()); EmptyCard("Loading your settings…") }
        else { EmptyCard("Settings could not be loaded."); OutlinedButton(onClick = { vm.refresh("Settings") }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Refresh, null); Text("Retry") } }
    }
    if (settings != null) {
        var name by remember(settings.displayName) { mutableStateOf(settings.displayName) }; var timezone by remember(settings.timezone) { mutableStateOf(settings.timezone) }
        var reminder by remember(settings.taskReminderMinutes) { mutableIntStateOf(settings.taskReminderMinutes) }
        var accountabilityReminder by remember(settings.accountabilityEarlyReminderMinutes) { mutableIntStateOf(settings.accountabilityEarlyReminderMinutes) }
        val deviceAppearance = state.deviceAppearance
        var theme by remember(deviceAppearance.theme) { mutableStateOf(deviceAppearance.theme) }
        var accent by remember(deviceAppearance.accent) { mutableStateOf(normalizeAccent(deviceAppearance.accent)) }; var background by remember(deviceAppearance.background) { mutableStateOf(deviceAppearance.background) }
        var compact by remember(deviceAppearance.compact) { mutableStateOf(deviceAppearance.compact) }; var reduceMotion by remember(deviceAppearance.reduceMotion) { mutableStateOf(deviceAppearance.reduceMotion) }
        var quietStart by remember(settings.quietHoursStart) { mutableStateOf(settings.quietHoursStart?.take(5)) }; var quietEnd by remember(settings.quietHoursEnd) { mutableStateOf(settings.quietHoursEnd?.take(5)) }
        PreviewSectionHead("Account")
        TandemCard { Column(Modifier.padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(LocalTandemSpacing.current.pageGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(settings.displayName)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(settings.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(settings.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PreviewChipLabel(state.role.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }, MaterialTheme.colorScheme.primary)
            }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Display name") })
            OutlinedTextField(timezone, { timezone = it }, Modifier.fillMaxWidth(), label = { Text("Timezone (IANA)") })
        } }
        PreviewSectionHead("Appearance")
        TandemCard { Column(Modifier.padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(LocalTandemSpacing.current.pageGap)) {
            Text("Android appearance is saved on this device and does not change your web theme.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OptionRow("Theme", theme, listOf("LIGHT", "DARK", "SYSTEM", "GRADIENT"), ::appearanceThemeLabel) { selected -> theme = selected; vm.updateAppearance(theme = selected) }
            Text("Colour theme", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            // Every preset stays selectable: Indigo Dusk is an addition, the previous
            // Ocean/Sage/Violet/Graphite/Ember themes are not removed.
            TandemAccentPresets.chunked(3).forEach { rowPresets ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowPresets.forEach { preset ->
                        val palette = TandemPalettes[preset] ?: TandemPalettes.getValue(DEFAULT_TANDEM_ACCENT)
                        val selected = accent == preset
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f) else Color.Transparent)
                                .clickable { accent = preset; vm.updateAppearance(accent = preset) }
                                .heightIn(min = 48.dp)
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
                                    .background(Brush.linearGradient(palette.gradient)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) Icon(Icons.Default.Check, contentDescription = "${appearanceAccentLabel(preset)} selected", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Text(appearanceAccentLabel(preset) + if (preset == DEFAULT_TANDEM_ACCENT) " · New" else "", style = MaterialTheme.typography.labelSmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                        }
                    }
                }
            }
            OptionRow("Background", background, listOf("CLOUD", "DUSK", "PAPER"), ::appearanceOptionLabel) { selected -> background = selected; vm.updateAppearance(background = selected) }
            PermissionSwitch("Compact layout", compact) { enabled -> compact = enabled; vm.updateAppearance(compact = enabled) }
            PermissionSwitch("Reduce motion", reduceMotion) { enabled -> reduceMotion = enabled; vm.updateAppearance(reduceMotion = enabled) }
            PermissionSwitch("Use device font", deviceAppearance.useSystemFont) { enabled -> vm.updateAppearance(useSystemFont = enabled) }
        } }
        PreviewSectionHead("Notifications & reminders")
        TandemCard { Column(Modifier.padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(LocalTandemSpacing.current.pageGap)) {
            Text("Reminder interval: ${if (reminder == 0) "Off" else "$reminder minutes"}")
            Slider(value = reminder.toFloat(), onValueChange = { reminder = listOf(0,30,60,120,240,480).minBy { v -> kotlin.math.abs(v - it.toInt()) } }, valueRange = 0f..480f, steps = 4)
            Text("Work reminder: ${if (accountabilityReminder == 0) "Off" else "$accountabilityReminder minutes before start"}")
            Slider(value = accountabilityReminder.toFloat(), onValueChange = { accountabilityReminder = ((it / 5f).toInt() * 5).coerceIn(0,60) }, valueRange = 0f..60f, steps = 11)
            Text("Quiet hours", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietTimeButton("From", quietStart, { value -> quietStart = value }, Modifier.weight(1f))
                QuietTimeButton("Until", quietEnd, { value -> quietEnd = value }, Modifier.weight(1f))
            }
            if (quietStart != null || quietEnd != null) TextButton(onClick = { quietStart = null; quietEnd = null }) { Text("Turn quiet hours off") }
        } }
        PreviewSectionHead("Sounds & alerts")
        NotificationSoundSettings()
        WorkReminderSettingsCard(onRequestNotificationPermission)
        FocusAlarmSettings(onRequestNotificationPermission)
        Button(onClick = { vm.saveSettings(settings.copy(displayName = name, timezone = timezone, taskReminderMinutes = reminder, accountabilityEarlyReminderMinutes = accountabilityReminder, quietHoursStart = quietStart, quietHoursEnd = quietEnd)) }, enabled = (quietStart == null) == (quietEnd == null) && (quietStart == null || quietStart != quietEnd), modifier = Modifier.fillMaxWidth()) { Text("Save account preferences") }
        OutlinedButton(onClick = onPassword, Modifier.fillMaxWidth()) { Text("Change password") }
    }
    SharingSettingsSection(state, vm)
    PreviewSectionHead("About")
    TandemCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("TANDEM", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Your goals. Your progress. Together.",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text("Developed by", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Md. Rokon Yeamony Shafin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
    PreviewSectionHead("App updates")
    AppUpdateSettingsSection(updateController)
    PreviewSectionHead("Device sessions", count = "${state.sessions.size} active")
    if (state.sessions.isEmpty()) EmptyCard("No active devices found.")
    else state.sessions.forEachIndexed { index, session ->
        TandemCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                PreviewTileIcon(Icons.Default.AccountCircle, index)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(session.deviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${session.platform} · last active ${session.lastUsedAt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!session.current) TextButton(onClick = { vm.revokeSession(session.sessionId) }) { Text("Revoke", color = MaterialTheme.colorScheme.error) }
                else PreviewChipLabel("This device", MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

private fun appearanceOptionLabel(value: String?): String = value.orEmpty().lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable private fun SoundOptionRow(label: String, selected: Boolean, onSelect: () -> Unit, onPreview: () -> Unit, previewing: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .08f) else Color.Transparent)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onPreview) { Text(if (previewing) "Stop" else "Preview") }
    }
}

@Composable private fun NotificationSoundSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf(com.tandem.mobile.notifications.NotificationSoundStore.read(context)) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewing by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun stopPreview() { previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = null }
    fun preview(choice: com.tandem.mobile.notifications.NotificationSoundChoice, choiceName: String) {
        if (previewing == choiceName) { stopPreview(); return }
        stopPreview()
        val selected = selection.copy(choice = choice, name = choice.label)
        val player = runCatching { com.tandem.mobile.notifications.NotificationSoundStore.createPlayer(context, selected) }.getOrNull()
        if (player == null) { message = "This sound is unavailable on the device."; return }
        previewPlayer = player; previewing = choiceName; message = null
        player.setOnCompletionListener { it.release(); previewPlayer = null; previewing = null }
        player.start()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            stopPreview()
            runCatching { withContext(Dispatchers.IO) { com.tandem.mobile.notifications.NotificationSoundStore.import(context, uri) } }
                .onSuccess { selection = it; message = null }.onFailure { message = it.message ?: "That audio file could not be used." }
        }
    }
    DisposableEffect(Unit) { onDispose { previewPlayer?.runCatching { stop(); release() } } }
    TandemCard { Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle("Notification sound")
        Text("Choose a sound for ordinary TANDEM reminders and updates. Focus completion alarms have separate sounds.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        com.tandem.mobile.notifications.NotificationSoundChoice.entries.filter { it.rawId != null }.forEach { choice ->
            SoundOptionRow(choice.label, selection.choice == choice, {
                stopPreview(); com.tandem.mobile.notifications.NotificationSoundStore.select(context, choice)
                selection = com.tandem.mobile.notifications.NotificationSoundStore.read(context); message = null
            }, { preview(choice, choice.name) }, previewing == choice.name)
        }
        SoundOptionRow("Silent", selection.choice == com.tandem.mobile.notifications.NotificationSoundChoice.SILENT, {
            stopPreview(); com.tandem.mobile.notifications.NotificationSoundStore.select(context, com.tandem.mobile.notifications.NotificationSoundChoice.SILENT)
            selection = com.tandem.mobile.notifications.NotificationSoundStore.read(context)
        }, { message = "Silent mode has nothing to preview." })
        if (selection.choice == com.tandem.mobile.notifications.NotificationSoundChoice.CUSTOM) {
            SoundOptionRow(selection.name, true, {}, { preview(com.tandem.mobile.notifications.NotificationSoundChoice.CUSTOM, "CUSTOM") }, previewing == "CUSTOM")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/mpeg", "audio/wav", "audio/ogg", "audio/mp4", "audio/*")) }, modifier = Modifier.weight(1f)) {
                Text(if (selection.choice == com.tandem.mobile.notifications.NotificationSoundChoice.CUSTOM) "Replace audio" else "Choose custom audio")
            }
            if (selection.choice == com.tandem.mobile.notifications.NotificationSoundChoice.CUSTOM) TextButton(onClick = {
                stopPreview(); com.tandem.mobile.notifications.NotificationSoundStore.select(context, com.tandem.mobile.notifications.NotificationSoundChoice.CHIME)
                selection = com.tandem.mobile.notifications.NotificationSoundStore.read(context)
            }) { Text("Remove") }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    } }
}

@Composable private fun FocusAlarmSettings(onRequestNotificationPermission: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf(com.tandem.mobile.notifications.FocusSoundStore.read(context)) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val exactAccess = remember { mutableStateOf(com.tandem.mobile.notifications.FocusAlarmScheduler.hasExactAlarmAccess(context)) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = false
            scope.launch {
                val imported = runCatching { withContext(Dispatchers.IO) { com.tandem.mobile.notifications.FocusSoundStore.import(context, uri) } }
                imported.onSuccess { selection = it; message = null }.onFailure { message = it.message ?: "That audio file could not be used." }
            }
        }
    }
    DisposableEffect(previewPlayer) {
        val activePlayer = previewPlayer
        onDispose { activePlayer?.runCatching { stop(); release() } }
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) exactAccess.value = com.tandem.mobile.notifications.FocusAlarmScheduler.hasExactAlarmAccess(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    TandemCard { Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Focus completion alarm")
        Text("The alarm uses an Android alarm and a foreground audio service. It repeats the selected sound until you dismiss its notification.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val notificationsAllowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!notificationsAllowed) {
            Text("Android notifications are off. The alarm notification and its Dismiss control need notification permission.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onRequestNotificationPermission, modifier = Modifier.fillMaxWidth()) { Text("Allow alarm notifications") }
        }
        Text("Selected sound · ${selection.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        listOf(
            com.tandem.mobile.notifications.FocusSoundChoice.FOCUS_GENTLE,
            com.tandem.mobile.notifications.FocusSoundChoice.FOCUS_WOODLAND,
            com.tandem.mobile.notifications.FocusSoundChoice.FOCUS_RISING,
            com.tandem.mobile.notifications.FocusSoundChoice.FOCUS_BRIGHT
        ).forEach { choice ->
            SoundOptionRow(choice.label, selection.choice == choice, {
                previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = false
                com.tandem.mobile.notifications.FocusSoundStore.select(context, choice)
                selection = com.tandem.mobile.notifications.FocusSoundStore.read(context); message = null
            }, {
                previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = false
                val player = runCatching { com.tandem.mobile.notifications.FocusSoundStore.createPlayer(context, selection.copy(choice = choice, name = choice.label)) }.getOrNull()
                if (player == null) message = "This sound is unavailable on the device."
                else { previewPlayer = player; previewing = true; player.setOnCompletionListener { it.release(); previewPlayer = null; previewing = false }; player.start(); message = null }
            }, previewing && selection.choice == choice)
        }
        SoundOptionRow("Silent", selection.choice == com.tandem.mobile.notifications.FocusSoundChoice.SILENT, {
            previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = false
            com.tandem.mobile.notifications.FocusSoundStore.select(context, com.tandem.mobile.notifications.FocusSoundChoice.SILENT)
            selection = com.tandem.mobile.notifications.FocusSoundStore.read(context); message = null
        }, { message = "Silent mode has nothing to preview." })
        if (selection.choice == com.tandem.mobile.notifications.FocusSoundChoice.CUSTOM) {
            SoundOptionRow(selection.name, true, {}, {
                previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = false
                val player = runCatching { com.tandem.mobile.notifications.FocusSoundStore.createPlayer(context, selection) }.getOrNull()
                if (player == null) message = "The custom sound is unavailable. Choose it again."
                else { previewPlayer = player; previewing = true; player.setOnCompletionListener { it.release(); previewPlayer = null; previewing = false }; player.start(); message = null }
            }, previewing)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(arrayOf("audio/mpeg", "audio/wav", "audio/ogg", "audio/mp4", "audio/*")) }, modifier = Modifier.weight(1f)) { Text(if (selection.choice == com.tandem.mobile.notifications.FocusSoundChoice.CUSTOM) "Replace audio" else "Choose audio") }
            if (selection.choice == com.tandem.mobile.notifications.FocusSoundChoice.CUSTOM) TextButton(onClick = {
                previewPlayer?.runCatching { stop(); release() }; previewPlayer = null; previewing = false
                com.tandem.mobile.notifications.FocusSoundStore.removeCustom(context)
                selection = com.tandem.mobile.notifications.FocusSoundStore.read(context); message = null
            }) { Text("Remove") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Text(if (exactAccess.value) "Precise alarm access is enabled." else "Without precise alarm access, Android may delay Focus completion alerts while idle.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!exactAccess.value) OutlinedButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
            }, modifier = Modifier.fillMaxWidth()) { Text("Allow precise Focus alarms") }
        }
        Text(
            "For background reliability, allow TANDEM background activity. On Redmi/Xiaomi, set Battery saver to No restrictions and enable Autostart. Android may defer work under battery restrictions; force-stopping the app disables its alarms and background jobs until TANDEM is opened again.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
        }, modifier = Modifier.fillMaxWidth()) { Text("Open TANDEM app settings") }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    } }
}

@Composable private fun OptionRow(label: String, value: String?, options: List<String>, labelFor: (String?) -> String = { it.orEmpty() }, onValue: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Box { OutlinedButton(onClick = { expanded = true }) { Text(labelFor(value)) }; DropdownMenu(expanded, { expanded = false }) { options.forEach { option -> DropdownMenuItem(text = { Text(labelFor(option)) }, onClick = { onValue(option); expanded = false }) } } } }
}
@Composable private fun QuietTimeButton(label: String, value: String?, onValue: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = rememberTandemDialogContext()
    OutlinedButton(onClick = {
        val time = runCatching { LocalTime.parse(value ?: "22:00") }.getOrDefault(LocalTime.of(22, 0))
        TimePickerDialog(context, { _, hour, minute -> onValue("%02d:%02d".format(hour, minute)) }, time.hour, time.minute, false).show()
    }, modifier = modifier) { Text("$label: ${value ?: "Set time"}") }
}


@Composable private fun TaskCard(task: TaskDto, onStatus: (() -> Unit)?, onDelete: (() -> Unit)?, onEdit: (() -> Unit)? = null, onDetails: (() -> Unit)? = null) {
    val completed = task.status == "COMPLETED"
    val priorityColor = when (task.priority.uppercase()) {
        "CRITICAL", "HIGH" -> MaterialTheme.colorScheme.error
        "MEDIUM" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }
    // Preview task row: square check, title, meta chips, trash at the edge.
    TandemCard(
        Modifier.fillMaxWidth().then(if (onDetails != null) Modifier.clickable(onClick = onDetails) else Modifier),
        containerColor = if (completed) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f) else MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(11.dp))
                        .background(if (completed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, if (completed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(11.dp))
                        .then(if (onStatus != null) Modifier.clickable(onClick = onStatus) else Modifier)
                        .semantics { contentDescription = if (completed) "Reopen task ${task.title}" else "Complete task ${task.title}" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, null, tint = if (completed) MaterialTheme.colorScheme.onTertiary else Color.Transparent, modifier = Modifier.size(16.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (completed) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        PreviewChipLabel(task.category.ifBlank { "Unassigned" }, MaterialTheme.colorScheme.primary)
                        if (task.priority.uppercase() in listOf("HIGH", "CRITICAL")) PreviewChipLabel(task.priority.lowercase().replaceFirstChar { it.uppercase() }, priorityColor)
                        Icon(if (task.deadline == null) Icons.Default.Schedule else Icons.Default.Event, null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(task.deadline?.let { "Due ${it.take(10)}" + (it.takeIf { d -> d.length > 15 }?.substring(11, 16)?.let { tm -> " · ${displayTime(tm)}" } ?: "") } ?: "No due date", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Text("${task.ownerName} · ${task.status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                onDelete?.let { IconButton(onClick = it, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.DeleteOutline, "Move task to Trash", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp)) } }
            }
            if (!task.description.isNullOrBlank()) Text(task.description, Modifier.padding(start = 42.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (onDetails != null || onEdit != null) Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (onDetails != null) TextButton(onClick = onDetails, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Details") }
                onEdit?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.Edit, null, Modifier.size(16.dp)); Text("Edit") } }
            }
        }
    }
}

@Composable private fun TaskDetailsDialog(task: TaskDto, onDismiss: () -> Unit, onEdit: (() -> Unit)?, onComplete: (() -> Unit)?) {
    TandemPopup(onDismissRequest = onDismiss,
        title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Icon(Icons.Default.TaskAlt, null, tint = MaterialTheme.colorScheme.primary); Text("Task details") } },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(task.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text(task.category) }, leadingIcon = { Icon(Icons.Default.FolderOpen, null) })
                AssistChip(onClick = {}, label = { Text(task.priority.lowercase().replaceFirstChar { it.uppercase() }) }, leadingIcon = { Icon(Icons.Default.Flag, null) })
            }
            TaskDetailLine(Icons.Default.Event, "Due date", task.deadline?.let { it.take(10) + (it.takeIf { d -> d.length > 15 }?.substring(11, 16)?.let { tm -> " · ${displayTime(tm)}" } ?: "") } ?: "No due date")
            TaskDetailLine(Icons.Default.PersonOutline, "Owner", task.ownerName)
            TaskDetailLine(Icons.Default.CheckCircle, "Status", task.status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() })
            task.estimatedMinutes?.let { TaskDetailLine(Icons.Default.Timer, "Estimated time", "$it min") }
            if (task.actualMinutes > 0) TaskDetailLine(Icons.Default.Timelapse, "Tracked time", "${task.actualMinutes} min")
            task.description?.takeIf(String::isNotBlank)?.let { Text(it, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(13.dp), style = MaterialTheme.typography.bodyMedium) }
        } },
        confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            onComplete?.let { TextButton(onClick = it) { Text(if (task.status == "COMPLETED") "Reopen" else "Complete") } }
            onEdit?.let { Button(onClick = it) { Icon(Icons.Default.Edit, null); Text("Edit") } }
            if (onComplete == null && onEdit == null) TextButton(onClick = onDismiss) { Text("Done") }
        } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}

@Composable private fun TaskDetailLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}


@Composable private fun PlannerCard(item: PlannerDto, showDate: Boolean = false, onStatus: (() -> Unit)? = null, onDelete: (() -> Unit)? = null, use12HourTime: Boolean = false) {
    val accent = when {
        item.conflict -> MaterialTheme.colorScheme.error
        item.status == "COMPLETED" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    PreviewBlockRow(
        time = if (item.allDay) "All day" else if (use12HourTime) displayTime(item.start) else (item.start?.take(5) ?: ""),
        timeMeta = if (item.allDay) item.category else if (use12HourTime) displayTime(item.end) else (item.end?.take(5) ?: ""),
        accent = accent,
        title = item.title,
        subtitle = "${if (showDate) "${item.date} · " else ""}${item.category} · ${item.status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}${if (item.conflict) " · Schedule conflict" else ""}",
        chip = durationLabel(item.start, item.end).ifBlank { if (item.allDay) "All day" else item.status.lowercase().replaceFirstChar { it.uppercase() } },
        titleDecoration = if (item.status == "COMPLETED") androidx.compose.ui.text.style.TextDecoration.LineThrough else null
    ) {
        if (onStatus != null || onDelete != null) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            onStatus?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp)); Text(if (item.status == "COMPLETED") "Reopen" else "Complete") } }
            onDelete?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.DeleteOutline, null, Modifier.size(16.dp)); Text("Delete", color = MaterialTheme.colorScheme.error) } }
        }
    }
}

@Composable private fun PlannerBlockCard(block: PlannerBlock, onClick: () -> Unit, onEdit: (() -> Unit)?, onStatus: (() -> Unit)?, onDelete: (() -> Unit)?, onDuplicate: (() -> Unit)? = null) {
    val accent = when {
        block.overdue -> MaterialTheme.colorScheme.error
        block.status == "COMPLETED" -> MaterialTheme.colorScheme.tertiary
        block.status == "SKIPPED" -> MaterialTheme.colorScheme.outline
        block.conflict -> MaterialTheme.colorScheme.error
        block.routine -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    PreviewBlockRow(
        time = if (block.allDay) "All day" else displayTime(block.start?.toString()),
        timeMeta = if (block.allDay) block.category else displayTime(block.end?.toString()),
        accent = accent,
        title = block.title,
        subtitle = "${block.ownerName} · ${block.category} · ${if (block.routine) "Weekly class" else block.status.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}${if (block.overdue) " · Overdue" else ""}${if (block.conflict) " · Schedule conflict" else ""}",
        chip = durationLabel(block.start?.toString(), block.end?.toString()).ifBlank { if (block.allDay) "All day" else block.category },
        modifier = Modifier.clickable(onClick = onClick),
        titleDecoration = if (block.status == "COMPLETED") androidx.compose.ui.text.style.TextDecoration.LineThrough else null
    ) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            onEdit?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.Edit, null, Modifier.size(16.dp)); Text(if (block.routine) "Edit series" else "Edit") } }
            onStatus?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp)); Text(if (block.status == "COMPLETED") "Reopen" else "Complete") } }
            onDuplicate?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp)); Text("Duplicate") } }
            onDelete?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Default.DeleteOutline, null, Modifier.size(16.dp)); Text("Delete", color = MaterialTheme.colorScheme.error) } }
        }
    }
}

@Composable private fun PlannerTimeline(blocks: List<PlannerBlock>, selected: LocalDate, today: LocalDate, currentMinute: Int, canCreate: Boolean, onCreateAt: (LocalDate, LocalTime) -> Unit, onSelect: (PlannerBlock) -> Unit) {
    val lanes = remember(blocks) { timelineLanes(blocks).associateBy { it.key } }
    val hourHeight = 72.dp
    val totalHeight = hourHeight * 24
    val gutter = 52.dp
    Box(Modifier.fillMaxWidth().height(totalHeight)) {
        Column(Modifier.fillMaxSize()) {
            plannerTimelineSlotMinutes.forEach { minute ->
                Row(Modifier.fillMaxWidth().height(hourHeight / 2).clickable(enabled = canCreate) {
                    onCreateAt(selected, LocalTime.of(minute / 60, minute % 60))
                }, verticalAlignment = Alignment.Top) {
                    Text(
                        if (minute % 60 == 0) displayTime("%02d:00".format(minute / 60)).replace(":00", "") else "",
                        Modifier.width(44.dp).padding(top = 1.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        HorizontalDivider(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (minute % 60 == 0) .8f else .35f), thickness = if (minute % 60 == 0) 1.dp else .5.dp)
                        if (canCreate) Text("+", Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = .55f), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val trackWidth = maxWidth - gutter
            blocks.forEach { block ->
                val start = block.start ?: return@forEach
                val end = block.end ?: return@forEach
                val lane = lanes[block.key] ?: TimelineLane(block.key, 0, 1)
                val laneWidth = trackWidth / lane.laneCount
                val top = hourHeight * (start.hour + start.minute / 60f)
                val durationMinutes = (end.toSecondOfDay() - start.toSecondOfDay()).coerceAtLeast(15) / 60f
                val height = (hourHeight * (durationMinutes / 60f)).coerceAtLeast(38.dp)
                val edge = when {
                    block.overdue || block.conflict -> MaterialTheme.colorScheme.error
                    block.status == "COMPLETED" -> MaterialTheme.colorScheme.tertiary
                    block.routine -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.primary
                }
                val shape = RoundedCornerShape(13.dp)
                // Preview event block: tinted fill, coloured border, inset rail.
                Box(
                    Modifier.offset(x = gutter + laneWidth * lane.lane, y = top).width((laneWidth - 4.dp).coerceAtLeast(52.dp)).height(height)
                        .clip(shape).background(edge.copy(alpha = .16f)).border(1.dp, edge.copy(alpha = .45f), shape)
                        .clickable { onSelect(block) }
                ) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(edge))
                    Column(Modifier.fillMaxSize().padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 4.dp)) {
                        Text(block.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = if (height < 52.dp) 1 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                        if (height >= 52.dp) Text("${displayTime(start.toString())}–${displayTime(end.toString())}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (selected == today) {
                // Preview now-line: red rule, halo dot and the current time pill.
                val nowColor = MaterialTheme.colorScheme.error
                val y = hourHeight * (currentMinute / 60f)
                Row(Modifier.offset(x = gutter - 5.dp, y = y).width(trackWidth + 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(nowColor).border(2.dp, nowColor.copy(alpha = .30f), CircleShape))
                    HorizontalDivider(Modifier.weight(1f), color = nowColor, thickness = 2.dp)
                    Surface(shape = CircleShape, color = nowColor) {
                        Text(
                            displayTime(LocalTime.of((currentMinute / 60).coerceIn(0, 23), currentMinute % 60).toString()),
                            Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}


@Composable private fun HabitCard(habit: HabitDto, today: LocalDate, onToggle: (() -> Unit)?, onEdit: (() -> Unit)?, onPause: (() -> Unit)?, onArchive: (() -> Unit)?, onDelete: (() -> Unit)?, compact: Boolean = false) {
    val actions = habitActions(habit, today)
    val history = habitHistory(habit, today)
    var showHistory by remember(habit.id) { mutableStateOf(false) }
    val doneToday = today.toString() in habit.completedDays
    TandemCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                PreviewTileIcon(Icons.Default.Repeat, if (doneToday) 1 else 0)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(habit.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(
                        "${habit.category} · ${habit.frequency.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }} · ${habit.currentStreak}-day streak · ${habit.ownerName}" +
                            (if (habit.paused) " · Paused" else "") + (if (habit.archived) " · Archived" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // Preview check-in square.
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(15.dp))
                        .background(if (doneToday) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface)
                        .border(2.dp, if (doneToday) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(15.dp))
                        .then(if (onToggle != null && (actions.canComplete || actions.canUndo)) Modifier.clickable { onToggle() } else Modifier)
                        .semantics { contentDescription = if (doneToday) "Undo ${habit.name} today" else "Log ${habit.name} today" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, null, tint = if (doneToday) MaterialTheme.colorScheme.onTertiary else Color.Transparent, modifier = Modifier.size(19.dp))
                }
            }
            habit.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(if (habit.frequency == "WEEKLY") "Week streak" else "Current streak", "${habit.currentStreak}", 0),
                    Triple("Best streak", "${habit.longestStreak}", 1),
                    Triple("This week", "${habit.weekCount}/${habit.weeklyTarget}", 2)
                ).forEach { (label, value, tone) ->
                    val accent = previewAccent(tone)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = .10f))
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Weekly target", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium); Text("${habit.completionPercent.coerceIn(0, 100)}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            LinearProgressIndicator(progress = { habit.completionPercent.coerceIn(0, 100) / 100f }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), trackColor = MaterialTheme.colorScheme.surfaceVariant)
            if (!compact) Row(verticalAlignment = Alignment.CenterVertically) { Text("Last 30 days", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold); TextButton(onClick = { showHistory = !showHistory }) { Text(if (showHistory) "Hide details" else "History details") } }
            if (!compact) history.chunked(10).forEach { week -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                week.forEach { day ->
                    val bg = when (day.state) {
                        HabitDayState.COMPLETED -> MaterialTheme.colorScheme.tertiary
                        HabitDayState.MISSED -> MaterialTheme.colorScheme.errorContainer
                        HabitDayState.NOT_SCHEDULED -> MaterialTheme.colorScheme.surfaceVariant
                        HabitDayState.FUTURE -> MaterialTheme.colorScheme.surface
                    }
                    Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(7.dp)).background(bg).then(if (day.state == HabitDayState.FUTURE) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(7.dp)) else Modifier).semantics { contentDescription = "${day.date}: ${day.state.name.lowercase().replace('_', ' ')}" }, contentAlignment = Alignment.Center) {
                        Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (day.state == HabitDayState.COMPLETED) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } }
            if (!compact) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text("● Done", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelSmall); Text("● Missed", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall); Text("● Rest day", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall) }
            if (!compact && showHistory) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                history.asReversed().forEach { day -> Text("${day.date.format(cachedMainFormatter("EEE, MMM d"))} · ${day.state.name.lowercase().replace('_', ' ')}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (actions.canComplete || actions.canUndo) TextButton(onClick = { onToggle?.invoke() }, enabled = onToggle != null) { Icon(if (actions.canUndo) Icons.Default.Undo else Icons.Default.CheckCircle, null); Text(if (actions.canUndo) "Undo today" else "Complete today") }
                if (!compact) {
                    if (actions.canEdit) IconButton(onClick = { onEdit?.invoke() }) { Icon(Icons.Default.Edit, "Edit habit") }
                    if (actions.canPause) IconButton(onClick = { onPause?.invoke() }) { Icon(if (habit.paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (habit.paused) "Resume habit" else "Pause habit") }
                    if (actions.canArchive) IconButton(onClick = { onArchive?.invoke() }) { Icon(if (habit.archived) Icons.Default.Unarchive else Icons.Default.Archive, if (habit.archived) "Unarchive habit" else "Archive habit") }
                    if (actions.canDelete) IconButton(onClick = { onDelete?.invoke() }) { Icon(Icons.Default.DeleteOutline, "Permanently delete habit", tint = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}


@Composable private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    TandemCard(modifier) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.width(4.dp).fillMaxHeight().clip(CircleShape).background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary))))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = .7.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable private fun ProgressCard(label: String, value: Int, max: Int) {
    TandemCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                PreviewChipLabel("${(value * 100 / max.coerceAtLeast(1)).coerceIn(0, 100)}%", MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(progress = { (value.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), trackColor = MaterialTheme.colorScheme.surfaceVariant)
            Text("$value of $max", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Preview empty state: centred tinted icon disc over a calm message. */
@Composable private fun EmptyCard(message: String) {
    TandemCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = .12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Inbox, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
            Text(message, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** Preview group label: small uppercase marker with an accent bar. */
@Composable private fun SectionTitle(text: String) {
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(3.dp).height(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun Avatar(name: String) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))),
        contentAlignment = Alignment.Center
    ) {
        Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable private fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalTandemSpacing.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(start = spacing.pagePadding, end = spacing.pagePadding, bottom = spacing.pagePadding), verticalArrangement = Arrangement.spacedBy(spacing.pageGap), content = content)
}
private fun iconFor(module: String) = when (module) {
    "Today" -> Icons.Default.Dashboard
    "Tasks", "Tasks & Projects" -> Icons.Default.TaskAlt
    "Goals" -> Icons.Default.Flag
    "Planner" -> Icons.Default.Schedule
    "Calendar" -> Icons.Default.CalendarMonth
    "Habits & Routines" -> Icons.Default.Repeat
    "Focus" -> Icons.Default.Timer
    "Insights" -> Icons.Default.Insights
    "Notifications" -> Icons.Default.Notifications
    "User Management" -> Icons.Default.AdminPanelSettings
    "Journal" -> Icons.Default.MenuBook
    "Knowledge" -> Icons.Default.Lightbulb
    "Time Tracking" -> Icons.Default.Timer
    "Quick Capture" -> Icons.Default.Bolt
    "Weekly Plan" -> Icons.Default.ViewWeek
    "Learning" -> Icons.Default.School
    "Achievements" -> Icons.Default.EmojiEvents
    "Challenges" -> Icons.Default.Leaderboard
    "Study Notebook" -> Icons.Default.EditNote
    "Location" -> Icons.Default.LocationOn
    "Screen Time" -> Icons.Default.PhoneAndroid
    "People" -> Icons.Default.Groups
    "More" -> Icons.Default.MoreHoriz
    else -> Icons.Default.Settings
}
private fun formatDuration(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)
// Cached formatters: ofPattern per row per recomposition is wasted work.
// Formatters are immutable/thread-safe; keyed by pattern+locale.
private val mainFormatterCache = java.util.concurrent.ConcurrentHashMap<String, DateTimeFormatter>()

private fun cachedMainFormatter(pattern: String): DateTimeFormatter {
    val locale = java.util.Locale.getDefault()
    return mainFormatterCache.getOrPut(pattern + "|" + locale.toLanguageTag()) {
        DateTimeFormatter.ofPattern(pattern, locale)
    }
}

private fun displayTime(value: String?): String = runCatching {
    LocalTime.parse(value).format(cachedMainFormatter("h:mm a"))
}.getOrDefault(value.orEmpty())

@Composable private fun CreateTaskDialog(timezone: String?, saving: Boolean, error: String?, onDismiss: () -> Unit, onCreate: (String,String,String,String?, (Long) -> Unit) -> Unit) {
    val context = rememberTandemDialogContext()
    var title by remember { mutableStateOf("") }; var category by remember { mutableStateOf("Personal") }; var priority by remember { mutableStateOf("MEDIUM") }; var deadline by remember { mutableStateOf("") }
    var dueTime by remember { mutableStateOf("19:00") }
    var setTime by remember { mutableStateOf(false) }
    val reminderDefaults = remember { com.tandem.mobile.notifications.WorkReminderScheduler.readDefaults(context) }
    var alertSettings by remember { mutableStateOf(reminderDefaults.settings) }
    var alertSound by remember { mutableStateOf(reminderDefaults.soundChoice) }
    TandemPopup(onDismissRequest = onDismiss,
        title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Default.AddTask, null, tint = MaterialTheme.colorScheme.primary); Column { Text("Create a task"); Text("Add a clear next step to your workboard.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } } },
        text = { Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Task title") }, leadingIcon = { Icon(Icons.Default.EditNote, null) }, singleLine = true)
            OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Project / category") }, leadingIcon = { Icon(Icons.Default.FolderOpen, null) }, singleLine = true)
            Text("PRIORITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("LOW", "MEDIUM", "HIGH", "CRITICAL").forEach { option -> FilterChip(selected = priority == option, onClick = { priority = option }, label = { Text(option.lowercase().replaceFirstChar { it.uppercase() }) }) }
            }
            OutlinedButton(onClick = {
                val date = runCatching { LocalDate.parse(deadline) }.getOrDefault(accountToday(null))
                DatePickerDialog(context, { _, year, month, day -> deadline = LocalDate.of(year, month + 1, day).toString() }, date.year, date.monthValue - 1, date.dayOfMonth).show()
            }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Event, null); Spacer(Modifier.width(8.dp)); Text(if (deadline.isBlank()) "Add due date (optional)" else "Due · $deadline"); if (deadline.isNotBlank()) Spacer(Modifier.weight(1f)); if (deadline.isNotBlank()) IconButton(onClick = { deadline = "" }) { Icon(Icons.Default.Close, "Remove due date") } }
            if (deadline.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Set your own time", Modifier.weight(1f)); Switch(setTime, { setTime = it }) }
                if (setTime) OutlinedButton(onClick = {
                    val parsed = runCatching { LocalTime.parse(dueTime) }.getOrDefault(LocalTime.of(19, 0))
                    TimePickerDialog(context, { _, hour, minute -> dueTime = "%02d:%02d".format(hour, minute) }, parsed.hour, parsed.minute, false).show()
                }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(8.dp)); Text("Due at · ${displayTime(dueTime)}") }
                else Text("No time set — due any time that day. Turn on to pick your own time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                WorkReminderControls(alertSettings, { alertSettings = it }, alertSound) { alertSound = it }
            }
        } },
        confirmButton = { Button(onClick = {
            onCreate(title.trim(), category.trim(), priority, if (deadline.isBlank()) null else if (setTime) "$deadline" + "T" + dueTime else deadline) { id ->
                scheduleWorkAlerts(context.applicationContext, "task:$id", title, deadline, if (setTime) dueTime else null, null, alertSettings, alertSound, timezone)
            } }, enabled = !saving && title.isNotBlank() && category.isNotBlank()) { Icon(Icons.Default.Add, null); Text(if (saving) "Saving…" else "Create task") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable private fun PlannerEditorDialog(initial: PlannerDto?, defaultDate: String, defaultStart: String, defaultEnd: String, owners: List<PlannerOwnerOption>, accountId: Long?, timezone: String?, onDismiss: () -> Unit, saving: Boolean, error: String?, onSave: (Long?, Long?, PlannerCreate, (Long) -> Unit) -> Unit) {
    val context = rememberTandemDialogContext()
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var date by remember(initial, defaultDate) { mutableStateOf(initial?.date ?: defaultDate) }
    var start by remember(initial, defaultStart) { mutableStateOf(initial?.start?.take(5) ?: defaultStart) }
    var end by remember(initial, defaultEnd) { mutableStateOf(initial?.end?.take(5) ?: defaultEnd) }
    var allDay by remember(initial) { mutableStateOf(initial?.allDay ?: false) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "Personal") }
    var priority by remember(initial) { mutableStateOf(initial?.priority ?: "MEDIUM") }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }
    var recurrence by remember(initial) { mutableStateOf(initial?.recurrence ?: "NONE") }
    var recurrenceUntil by remember(initial) { mutableStateOf(initial?.recurrenceUntil.orEmpty()) }
    var reminder by remember(initial) { mutableIntStateOf(initial?.reminderMinutes ?: -1) }
    val reminderDefaults = remember { com.tandem.mobile.notifications.WorkReminderScheduler.readDefaults(context) }
    var alertSettings by remember(initial) { mutableStateOf(reminderDefaults.settings.copy(
        beforeEnabled = (initial?.reminderMinutes ?: -1) >= 0 || reminderDefaults.settings.beforeEnabled,
        beforeMinutes = (initial?.reminderMinutes ?: 0).takeIf { it > 0 } ?: reminderDefaults.settings.beforeMinutes)) }
    var alertSound by remember(initial) { mutableStateOf(reminderDefaults.soundChoice) }
    var taskId by remember(initial) { mutableStateOf(initial?.taskId?.toString().orEmpty()) }
    var goalId by remember(initial) { mutableStateOf(initial?.goalId?.toString().orEmpty()) }
    var selectedOwner by remember(initial, owners) { mutableStateOf(initial?.ownerId ?: owners.firstOrNull { it.id == accountId }?.id ?: owners.firstOrNull()?.id) }
    val weekdays = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")
    var selectedDays by remember(initial) { mutableStateOf(initial?.recurrenceDays?.split(",")?.toSet().orEmpty()) }
    fun chooseDate(current: String, update: (String) -> Unit) {
        val parsed = runCatching { LocalDate.parse(current) }.getOrDefault(LocalDate.now())
        DatePickerDialog(context, { _, year, month, day -> update(LocalDate.of(year, month + 1, day).toString()) }, parsed.year, parsed.monthValue - 1, parsed.dayOfMonth).show()
    }
    fun chooseTime(current: String, update: (String) -> Unit) {
        val parsed = runCatching { LocalTime.parse(current) }.getOrDefault(LocalTime.of(9, 0))
        TimePickerDialog(context, { _, hour, minute -> update("%02d:%02d".format(hour, minute)) }, parsed.hour, parsed.minute, false).show()
    }
    val valid = runCatching { LocalDate.parse(date) }.isSuccess && validPlannerActivity(title, category, allDay, start, end) && (recurrence != "CUSTOM" || selectedDays.isNotEmpty())
    TandemPopup(onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Schedule an activity" else "Edit activity series") },
        text = { Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
            if (initial == null && owners.isNotEmpty()) {
                val selectedLabel = owners.firstOrNull { it.id == selectedOwner }?.let { if (it.id == accountId) "My plan" else "${it.label} (#${it.id})" } ?: "Choose owner"
                OptionRow("Owner", selectedLabel, owners.map { if (it.id == accountId) "My plan" else "${it.label} (#${it.id})" }) { label ->
                    selectedOwner = owners.firstOrNull { option -> (if (option.id == accountId) "My plan" else "${option.label} (#${option.id})") == label }?.id
                }
            }
            OutlinedButton(onClick = { chooseDate(date) { date = it } }, Modifier.fillMaxWidth()) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text("Date · $date") }
            Text("SET YOUR TIME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            if (!allDay) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { chooseTime(start) { picked -> start = picked; if (runCatching { !LocalTime.parse(end).isAfter(LocalTime.parse(picked)) }.getOrDefault(true)) end = runCatching { LocalTime.parse(picked).plusMinutes(60).toString().take(5) }.getOrDefault(end) } }, Modifier.weight(1f)) { Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(6.dp)); Text("Starts ${displayTime(start)}") }
                OutlinedButton(onClick = { chooseTime(end) { end = it } }, Modifier.weight(1f)) { Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(6.dp)); Text("Ends ${displayTime(end)}") }
            }
            if (!allDay && runCatching { !LocalTime.parse(end).isAfter(LocalTime.parse(start)) }.getOrDefault(false)) Text("End time must be after start time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("All-day activity (no set time)", Modifier.weight(1f)); Switch(allDay, { allDay = it }) }
            OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 2)
            OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Category") }, singleLine = true)
            OptionRow("Priority", priority, listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")) { priority = it }
            OptionRow("Repeat", recurrence, listOf("NONE", "DAILY", "WEEKLY", "WEEKDAYS", "WEEKENDS", "CUSTOM")) { recurrence = it }
            if (recurrence != "NONE") OutlinedButton(onClick = { chooseDate(recurrenceUntil.ifBlank { date }) { recurrenceUntil = it } }, Modifier.fillMaxWidth()) { Text("Repeat until · ${recurrenceUntil.ifBlank { "No end date" }}") }
            if (recurrence == "CUSTOM") {
                Text("Repeat on", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) { weekdays.forEach { day -> FilterChip(selected = day in selectedDays, onClick = { selectedDays = if (day in selectedDays) selectedDays - day else selectedDays + day }, label = { Text(day.take(3).lowercase().replaceFirstChar { it.uppercase() }) }) } }
            }
            WorkReminderControls(alertSettings, { alertSettings = it }, alertSound) { alertSound = it }
            OutlinedTextField(taskId, { taskId = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Linked task ID (optional)") }, singleLine = true)
            OutlinedTextField(goalId, { goalId = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Linked goal ID (optional)") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Notes") }, minLines = 2)
            if (initial?.recurrence?.let { it != "NONE" } == true) Text("Changes apply to the recurring series. Status changes remain specific to each occurrence.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } },
        confirmButton = { Button(onClick = {
            val normalizedDays = if (recurrence == "CUSTOM") selectedDays.sorted().joinToString(",") else null
            onSave(initial?.id, if (initial == null) selectedOwner else null, PlannerCreate(title.trim(), description.trim().ifBlank { null }, date, if (allDay) null else start, if (allDay) null else end, allDay, category.trim(), priority, notes.trim().ifBlank { null }, taskId.toLongOrNull(), goalId.toLongOrNull(), recurrence, normalizedDays, recurrenceUntil.ifBlank { null }, if (alertSettings.beforeEnabled) alertSettings.beforeMinutes else -1)) { savedId ->
                if (selectedOwner == accountId) scheduleWorkAlerts(context.applicationContext, "planner:$savedId",
                    title, date, if (allDay) null else start, if (allDay) null else end, alertSettings, alertSound, timezone,
                    explicitReschedule = initial == null || initial.date != date || initial.allDay != allDay ||
                        (!allDay && (initial.start?.take(5) != start || initial.end?.take(5) != end)))
            }
        }, enabled = valid && !saving) { Text(if (saving) "Saving…" else if (initial == null) "Add activity" else "Save series") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable private fun HabitEditorDialog(initial: HabitDto?, timezone: String?, owners: List<PlannerOwnerOption>, accountId: Long?, onDismiss: () -> Unit, onSave: (Long?, HabitCreate) -> Unit) {
    val context = rememberTandemDialogContext()
    val orderedDays = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")
    val today = remember(timezone, initial?.todayDate) { initial?.todayDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: accountToday(timezone) }
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "Personal") }
    var frequency by remember(initial) { mutableStateOf(initial?.frequency ?: "DAILY") }
    var selectedDays by remember(initial) { mutableStateOf(initial?.selectedDays?.toSet().orEmpty()) }
    var target by remember(initial) { mutableStateOf((initial?.weeklyTarget ?: 7).toString()) }
    var startDate by remember(initial) { mutableStateOf(initial?.startDate ?: today.toString()) }
    var reminder by remember(initial) { mutableStateOf(initial?.reminderTime?.take(5).orEmpty()) }
    var selectedOwnerId by remember(initial, owners, accountId) { mutableStateOf(initial?.ownerId ?: owners.firstOrNull { it.id == accountId }?.id ?: owners.firstOrNull()?.id) }
    var ownerMenu by remember { mutableStateOf(false) }
    var frequencyMenu by remember { mutableStateOf(false) }
    fun chooseReminder() {
        val time = runCatching { LocalTime.parse(reminder) }.getOrDefault(LocalTime.of(9, 0))
        TimePickerDialog(context, { _, hour, minute -> reminder = "%02d:%02d".format(hour, minute) }, time.hour, time.minute, false).show()
    }
    fun chooseDate() {
        val date = runCatching { LocalDate.parse(startDate) }.getOrDefault(today)
        DatePickerDialog(context, { _, year, month, day -> startDate = LocalDate.of(year, month + 1, day).toString() }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }
    val parsedTarget = target.toIntOrNull()
    val valid = name.isNotBlank() && name.length <= 120 && category.isNotBlank() && category.length <= 60 && parsedTarget != null && parsedTarget in 1..7 && runCatching { LocalDate.parse(startDate) }.isSuccess && (frequency != "SELECTED_DAYS" || selectedDays.isNotEmpty())
    TandemPopup(onDismissRequest = onDismiss, title = { Text(if (initial == null) "Create habit" else "Edit habit") }, text = {
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 2)
            OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Category") }, singleLine = true)
            if (initial == null && (owners.size > 1 || owners.singleOrNull()?.id != accountId)) {
                Box {
                    OutlinedButton(onClick = { ownerMenu = true }, Modifier.fillMaxWidth()) { Text("Owner · ${owners.firstOrNull { it.id == selectedOwnerId }?.label ?: "Select owner"}") }
                    DropdownMenu(expanded = ownerMenu, onDismissRequest = { ownerMenu = false }) { owners.forEach { owner -> DropdownMenuItem(text = { Text(owner.label) }, onClick = { selectedOwnerId = owner.id; ownerMenu = false }) } }
                }
            }
            Box {
                OutlinedButton(onClick = { frequencyMenu = true }, Modifier.fillMaxWidth()) { Text("Frequency · ${frequency.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}") }
                DropdownMenu(expanded = frequencyMenu, onDismissRequest = { frequencyMenu = false }) {
                    listOf("DAILY", "WEEKLY", "SELECTED_DAYS").forEach { value -> DropdownMenuItem(text = { Text(value.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }) }, onClick = { frequency = value; frequencyMenu = false }) }
                }
            }
            if (frequency == "SELECTED_DAYS") {
                Text("Scheduled weekdays", style = MaterialTheme.typography.labelLarge)
                orderedDays.chunked(4).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { day ->
                        val short = day.take(3).lowercase().replaceFirstChar { it.uppercase() }
                        FilterChip(selected = day in selectedDays, onClick = { selectedDays = if (day in selectedDays) selectedDays - day else selectedDays + day }, label = { Text(short) })
                    }
                } }
            }
            OutlinedTextField(target, { target = it.filter(Char::isDigit).take(1) }, Modifier.fillMaxWidth(), label = { Text("Weekly target (1–7)") }, singleLine = true)
            OutlinedButton(onClick = ::chooseDate, Modifier.fillMaxWidth()) { Text("Starts · $startDate") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = ::chooseReminder, Modifier.weight(1f)) { Text(if (reminder.isBlank()) "Set reminder" else "Reminder · $reminder") }
                if (reminder.isNotBlank()) TextButton(onClick = { reminder = "" }) { Text("Clear") }
            }
            Text("Completion history is retained when a habit is edited, paused, or archived.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { Button(onClick = {
        val sortedDays = orderedDays.filter { it in selectedDays }
        onSave(selectedOwnerId, HabitCreate(name.trim(), description.trim().ifBlank { null }, category.trim(), frequency, sortedDays, parsedTarget!!, startDate, reminder.ifBlank { null }))
    }, enabled = valid) { Text(if (initial == null) "Create habit" else "Save changes") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable private fun CreateRoutineDialog(initial: RoutineDto?, owners: List<PlannerOwnerOption>, accountId: Long?, onDismiss: () -> Unit, onCreate: (RoutineWrite, Long?, WorkReminderSettings, NotificationSoundChoice) -> Unit) {
    val context = rememberTandemDialogContext()
    val defaults = remember { WorkReminderScheduler.readDefaults(context) }
    val existingRule = remember(initial) { initial?.let { WorkReminderScheduler.weeklyRule(context, "routine:${it.id}") } }
    var alertSettings by remember(initial) { mutableStateOf(existingRule?.settings ?: if (initial == null) defaults.settings else WorkReminderSettings(false, 15, false, false)) }
    var alertSound by remember(initial) { mutableStateOf(existingRule?.soundChoice ?: defaults.soundChoice) }
    var subject by remember(initial) { mutableStateOf(initial?.subject ?: "") }; var weekday by remember(initial) { mutableStateOf(initial?.weekday ?: "MONDAY") }
    var start by remember(initial) { mutableStateOf(initial?.start?.take(5) ?: "09:00") }; var end by remember(initial) { mutableStateOf(initial?.end?.take(5) ?: "10:00") }
    var room by remember(initial) { mutableStateOf(initial?.room ?: "") }; var instructor by remember(initial) { mutableStateOf(initial?.instructor ?: "") }
    var expanded by remember { mutableStateOf(false) }
    var selectedOwnerId by remember(initial, owners, accountId) { mutableStateOf(initial?.ownerId ?: owners.firstOrNull { it.id == accountId }?.id ?: owners.firstOrNull()?.id) }
    var ownerMenu by remember { mutableStateOf(false) }
    fun chooseTime(value: String, update: (String) -> Unit) {
        val parsed = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(9, 0))
        TimePickerDialog(context, { _, hour, minute -> update("%02d:%02d".format(hour, minute)) }, parsed.hour, parsed.minute, false).show()
    }
    TandemPopup(onDismissRequest = onDismiss, title = { Text(if (initial == null) "Add weekly class" else "Edit weekly class") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(subject, { subject = it }, label = { Text("Subject") }, singleLine = true)
            if (initial == null && (owners.size > 1 || owners.singleOrNull()?.id != accountId)) {
                Box {
                    OutlinedButton(onClick = { ownerMenu = true }, Modifier.fillMaxWidth()) { Text("Owner · ${owners.firstOrNull { it.id == selectedOwnerId }?.label ?: "Select owner"}") }
                    DropdownMenu(expanded = ownerMenu, onDismissRequest = { ownerMenu = false }) { owners.forEach { owner -> DropdownMenuItem(text = { Text(owner.label) }, onClick = { selectedOwnerId = owner.id; ownerMenu = false }) } }
                }
            }
            Box { OutlinedButton(onClick = { expanded = true }) { Text(weekday.lowercase().replaceFirstChar { it.uppercase() }) }; DropdownMenu(expanded, { expanded = false }) { listOf("MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY").forEach { day -> DropdownMenuItem(text = { Text(day.lowercase().replaceFirstChar { it.uppercase() }) }, onClick = { weekday = day; expanded = false }) } } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { chooseTime(start) { start = it } }, Modifier.weight(1f)) { Text("Starts $start") }
                OutlinedButton(onClick = { chooseTime(end) { end = it } }, Modifier.weight(1f)) { Text("Ends $end") }
            }
            OutlinedTextField(room, { room = it }, label = { Text("Room") }, singleLine = true)
            OutlinedTextField(instructor, { instructor = it }, label = { Text("Instructor (optional)") }, singleLine = true)
            WorkReminderControls(alertSettings, { alertSettings = it }, alertSound) { alertSound = it }
        }
    }, confirmButton = { Button(onClick = { onCreate(RoutineWrite(subject.trim(), weekday, start, end, room.ifBlank { null }, instructor.ifBlank { null }, initial?.color ?: "BLUE"), selectedOwnerId, alertSettings, alertSound) }, enabled = subject.isNotBlank() && selectedOwnerId != null && runCatching { LocalTime.parse(end).isAfter(LocalTime.parse(start)) }.getOrDefault(false)) { Text("Save class") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable private fun EditTaskDialog(task: TaskDto, timezone: String?, onDismiss: () -> Unit, saving: Boolean, error: String?, onSave: (TaskUpdate, (Long) -> Unit) -> Unit) {
    var title by remember(task) { mutableStateOf(task.title) }; var description by remember(task) { mutableStateOf(task.description.orEmpty()) }
    var category by remember(task) { mutableStateOf(task.category) }; var priority by remember(task) { mutableStateOf(task.priority) }
    var deadline by remember(task) { mutableStateOf(task.deadline?.take(10).orEmpty()) }
    var dueTime by remember(task) { mutableStateOf(task.deadline?.takeIf { it.length > 15 }?.substring(11, 16) ?: "19:00") }
    var setTime by remember(task) { mutableStateOf((task.deadline?.length ?: 0) > 15) }
    val context = rememberTandemDialogContext()
    val reminderDefaults = remember { com.tandem.mobile.notifications.WorkReminderScheduler.readDefaults(context) }
    var alertSettings by remember(task) { mutableStateOf(reminderDefaults.settings) }
    var alertSound by remember(task) { mutableStateOf(reminderDefaults.soundChoice) }
    TandemPopup(onDismissRequest = onDismiss,
        title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Default.EditNote, null, tint = MaterialTheme.colorScheme.primary); Column { Text("Edit task"); Text("Update details and priority.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } } },
        text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Task title") }, singleLine = true)
            OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 3)
            OutlinedTextField(category, { category = it }, Modifier.fillMaxWidth(), label = { Text("Project / category") }, leadingIcon = { Icon(Icons.Default.FolderOpen, null) }, singleLine = true)
            Text("PRIORITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("LOW", "MEDIUM", "HIGH", "CRITICAL").forEach { option -> FilterChip(selected = priority == option, onClick = { priority = option }, label = { Text(option.lowercase().replaceFirstChar { it.uppercase() }) }) } }
            OutlinedButton(onClick = {
                val date = runCatching { LocalDate.parse(deadline.take(10)) }.getOrDefault(accountToday(null))
                DatePickerDialog(context, { _, year, month, day -> deadline = LocalDate.of(year, month + 1, day).toString() }, date.year, date.monthValue - 1, date.dayOfMonth).show()
            }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Event, null); Spacer(Modifier.width(8.dp)); Text(if (deadline.isBlank()) "Add due date" else "Due · ${deadline.take(10)}") }
            if (deadline.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Set your own time", Modifier.weight(1f)); Switch(setTime, { setTime = it }) }
                if (setTime) OutlinedButton(onClick = {
                    val parsed = runCatching { LocalTime.parse(dueTime) }.getOrDefault(LocalTime.of(19, 0))
                    TimePickerDialog(context, { _, hour, minute -> dueTime = "%02d:%02d".format(hour, minute) }, parsed.hour, parsed.minute, false).show()
                }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(8.dp)); Text("Due at · ${displayTime(dueTime)}") }
                else Text("No time set — due any time that day. Turn on to pick your own time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                WorkReminderControls(alertSettings, { alertSettings = it }, alertSound) { alertSound = it }
            }
        } },
        confirmButton = { Button(onClick = {
            val newDeadline = if (deadline.isBlank()) null else if (setTime) "$deadline" + "T" + dueTime else deadline
            onSave(TaskUpdate(title.trim(), description.ifBlank { null }, category.trim(), priority, newDeadline, task.estimatedMinutes)) { id ->
                scheduleWorkAlerts(context.applicationContext, "task:$id", title, deadline.ifBlank { null }, if (setTime) dueTime else null, null, alertSettings, alertSound, timezone,
                    explicitReschedule = task.deadline?.take(16) != newDeadline?.take(16))
            } }, enabled = !saving && title.isNotBlank() && category.isNotBlank()) { Icon(Icons.Default.Check, null); Text(if (saving) "Saving…" else "Save changes") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable private fun ChangePasswordDialog(onDismiss: () -> Unit, onChange: (String,String) -> Unit) {
    var current by remember { mutableStateOf("") }; var next by remember { mutableStateOf("") }
    TandemPopup(onDismissRequest=onDismiss,title={Text("Change password")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(current,{current=it},label={Text("Current password")},visualTransformation=PasswordVisualTransformation());OutlinedTextField(next,{next=it},label={Text("New password (12+ characters)")},visualTransformation=PasswordVisualTransformation())}},confirmButton={Button(onClick={onChange(current,next)},enabled=current.isNotBlank()&&next.length>=12){Text("Update")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
