package com.example

import android.os.Bundle
import android.os.Build
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.reminders.StudyReminders
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.BackHandler
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.authStateFlow
import com.example.auth.signOutSafely
import com.example.data.local.UserPreferencesRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChapterReaderScreen
import com.example.ui.screens.IntroVideoScreen
import com.example.ui.screens.TestimonialsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ProfileComplianceScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SampleNotesScreen
import com.example.ui.screens.SubscriptionPaywallSheet
import com.example.ui.screens.SparkPaymentSheet
import com.example.ui.screens.PayuLinksPaywallSheet
import com.example.ui.screens.SyllabusExplorerScreen
import com.example.ui.components.FloatingGlassNavBar
import com.example.ui.components.GlassNavigationItem
import com.example.ui.theme.LifeScienceAcademyTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.AcademyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_SYLLABUS = "syllabus"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_READER = "reader/{chapterId}"
private const val ROUTE_SAMPLE_NOTES = "sample-notes"

private data class TopDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_DESTINATIONS = listOf(
    TopDestination(ROUTE_HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopDestination(
        ROUTE_SYLLABUS,
        "Syllabus",
        Icons.AutoMirrored.Filled.MenuBook,
        Icons.AutoMirrored.Outlined.MenuBook,
        "nav_syllabus"
    ),
    TopDestination(ROUTE_SEARCH, "Search", Icons.Filled.Search, Icons.Outlined.Search, "nav_search"),
    TopDestination(ROUTE_PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
)

private val GLASS_NAV_ITEMS = TOP_DESTINATIONS.map { d -> GlassNavigationItem(d.route,d.label,d.selectedIcon,d.testTag) }

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        StudyReminders.appStarted(applicationContext)
    }
    override fun onStop() {
        StudyReminders.appStopped(applicationContext)
        super.onStop()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Debug-only OneSignal permission and subscription verification.
        OneSignalSetupVerification.installIfDebug()
        enableEdgeToEdge()
        setContent {
            val prefsRepo = remember { UserPreferencesRepository(applicationContext) }
            val readerPrefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.local.ReaderPreferences()
            )
            val introSeen by produceState<Boolean?>(initialValue = null, prefsRepo) {
                prefsRepo.hasSeenIntroFlow.collect { value = it }
            }
            val testimonialsSeen by produceState<Boolean?>(initialValue = null, prefsRepo) {
                prefsRepo.hasSeenTestimonialsFlow.collect { value = it }
            }
            val introScope = rememberCoroutineScope()
            LifeScienceAcademyTheme(themeMode = readerPrefs.themeMode) {
                when {
                    introSeen == null || (introSeen == true && testimonialsSeen == null) -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                    introSeen == false -> IntroVideoScreen(
                        onFinished = {
                            introScope.launch { prefsRepo.completeIntroAndQueueTestimonials() }
                        }
                    )
                    testimonialsSeen == false -> TestimonialsScreen(
                        onContinue = {
                            introScope.launch { prefsRepo.markTestimonialsSeen() }
                        }
                    )
                    else -> AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var showLogin by rememberSaveable { mutableStateOf(false) }
    val reminderContext = LocalContext.current.applicationContext
    LaunchedEffect(currentUser?.uid) {
        // Keep OneSignal's external identity aligned with the authenticated Firebase account.
        currentUser?.uid?.let { OneSignalManager.login(it) } ?: OneSignalManager.logout()
        StudyReminders.accountChanged(reminderContext)
        if (currentUser != null) showLogin = false
    }
    if (showLogin && currentUser == null) {
        BackHandler { showLogin = false }
        AuthScreen(onAuthSuccess = { showLogin = false }, onBack = { showLogin = false })
    } else {
        val uid = currentUser?.uid.orEmpty()
        key(uid) {
            AuthenticatedAcademyShell(currentUserId = uid, onSignIn = { showLogin = true })
        }
    }
}

@Composable
private fun AuthenticatedAcademyShell(currentUserId: String, onSignIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val owner = remember(currentUserId) { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val viewModel: AcademyViewModel = viewModel(
        viewModelStoreOwner = owner,
        key = currentUserId,
        factory = AcademyViewModel.provideFactory(currentUserId),
        extras = MutableCreationExtras().apply { set(APPLICATION_KEY, context.applicationContext as android.app.Application) }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        StudyReminders.setEnabled(context.applicationContext, granted)
    }
    // Ask once, only after a signed-in account's membership has been checked.
    LaunchedEffect(currentUserId, uiState.billingState.verifierReachable) {
        if (Build.VERSION.SDK_INT >= 33 && currentUserId.isNotBlank() &&
            uiState.billingState.verifierReachable && StudyReminders.enabled(context) &&
            !StudyReminders.permissionPrompted(context) && !StudyReminders.permitted(context)) {
            StudyReminders.markPrompted(context)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME

    val snackbarHostState = remember { SnackbarHostState() }
    var showPaywallSheet by rememberSaveable { mutableStateOf(false) }
    var focusedUnitId by rememberSaveable { mutableIntStateOf(1) }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
        }
    }

    val showNavigationChrome = !currentRoute.startsWith("reader/") && currentRoute != ROUTE_SAMPLE_NOTES

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openChapterOrPaywall(chapterId: String, isLocked: Boolean) {
        if (isLocked) {
            showPaywallSheet = true
        } else {
            navController.navigate("reader/$chapterId")
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showNavigationChrome && !useNavigationRail) FloatingGlassNavBar(selectedRoute=currentRoute,destinations=GLASS_NAV_ITEMS,onNavigate={navigateTopTab(it)})
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showNavigationChrome && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = if (showNavigationChrome) 860.dp else 960.dp)
                    ) {
                        composable(ROUTE_HOME) {
                            if (uiState.units.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (uiState.errorMessage != null) TextButton(onClick = { viewModel.retryCatalog() }) { Text("Retry offline syllabus") } else CircularProgressIndicator()
                                }
                            } else {
                                HomeDashboardScreen(
                                    uiState = uiState,
                                    onOpenChapter = { ch ->
                                        openChapterOrPaywall(ch.chapter.chapterId, ch.isLocked)
                                    },
                                    onOpenUnitInSyllabus = { unitId ->
                                        focusedUnitId = unitId
                                        navigateTopTab(ROUTE_SYLLABUS)
                                    },
                                    onOpenSearch = { navigateTopTab(ROUTE_SEARCH) },
                                    onSelectTheme = { viewModel.setThemeMode(it) },
                                    onSignIn = onSignIn,
                                    onOpenProPaywall = { showPaywallSheet = true },
                                    onOpenSampleNotes = { navController.navigate(ROUTE_SAMPLE_NOTES) }
                                )
                            }
                        }

                        composable(ROUTE_SAMPLE_NOTES) { SampleNotesScreen(onBack={navController.popBackStack()},onOpenPremium={showPaywallSheet=true}) }

                        composable(ROUTE_SYLLABUS) {
                            SyllabusExplorerScreen(
                                units = uiState.units,
                                initialExpandedUnitId = focusedUnitId,
                                onOpenChapter = { ch ->
                                    openChapterOrPaywall(ch.chapter.chapterId, ch.isLocked)
                                },
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onOpenProPaywall = { showPaywallSheet = true }
                            )
                        }

                        composable(ROUTE_SEARCH) {
                            SearchScreen(
                                query = searchQuery,
                                selectedFilter = searchFilter,
                                recentSearches = uiState.preferences.recentSearches,
                                results = searchResults,
                                onQueryChange = { viewModel.onSearchQueryChange(it) },
                                onSubmitSearch = { viewModel.submitSearch(it) },
                                onClearRecentSearches = { viewModel.clearRecentSearches() },
                                onSelectFilter = { viewModel.onSearchFilterSelected(it) },
                                onOpenChapter = { ch ->
                                    openChapterOrPaywall(ch.chapter.chapterId, ch.isLocked)
                                },
                                onOpenProPaywall = { showPaywallSheet = true }
                            )
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileComplianceScreen(
                                uiState = uiState,
                                onSelectTargetExam = { viewModel.updateTargetExam(it) },
                                onSelectDailyGoal = { viewModel.updateDailyGoal(it) },
                                onSelectThemeMode = { viewModel.setThemeMode(it) },
                                onOpenProPaywall = { showPaywallSheet = true },
                                onRestorePurchases = { if (currentUserId.isBlank()) onSignIn() else viewModel.restorePurchases() },
                                onSignIn = onSignIn,
                                onClearLocalProgress = { viewModel.clearLocalProgress() },
                                onSignOut = {
                                    signOutSafely(credentialManager = credentialManager, scope = scope)
                                },
                                onDeleteAccountConfirmed = {
                                    viewModel.deleteAccountAndCloudData {
                                        signOutSafely(credentialManager = credentialManager, scope = scope)
                                    }
                                }
                            )
                        }

                        composable(
                            route = ROUTE_READER,
                            arguments = listOf(navArgument("chapterId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val chapterId = backStackEntry.arguments?.getString("chapterId").orEmpty()
                            val index = uiState.allChapters.indexOfFirst { it.chapter.chapterId == chapterId }
                            val chapterItem = uiState.allChapters.getOrNull(index)
                            val prevChapter = uiState.allChapters.getOrNull(index - 1)
                            val nextChapter = uiState.allChapters.getOrNull(index + 1)

                            if (chapterItem == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            } else if (chapterItem.isLocked) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Premium access has ended or requires online verification. Restore access in Profile.")
                                }
                            } else {
                                ChapterReaderScreen(
                                    chapterItem = chapterItem,
                                    previousChapter = prevChapter,
                                    nextChapter = nextChapter,
                                    themeMode = uiState.preferences.themeMode,
                                    fontScalePercent = uiState.preferences.readerFontScale,
                                    onBack = { navController.popBackStack() },
                                    onToggleMastered = { viewModel.toggleMastered(chapterItem) },
                                    onToggleBookmark = { viewModel.toggleBookmark(chapterItem) },
                                    onCycleThemeMode = {
                                        val nextMode = when (uiState.preferences.themeMode) {
                                            ThemeMode.HIGH_CONTRAST_DARK -> ThemeMode.WARM_PAPER
                                            else -> ThemeMode.HIGH_CONTRAST_DARK
                                        }
                                        viewModel.setThemeMode(nextMode)
                                    },
                                    onAdjustFontScale = { viewModel.adjustReaderFontScale(it) },
                                    onNavigateChapter = { target ->
                                        if (target.isLocked) {
                                            showPaywallSheet = true
                                        } else {
                                            navController.navigate("reader/${target.chapter.chapterId}") {
                                                popUpTo("reader/$chapterId") { inclusive = true }
                                            }
                                        }
                                    },
                                    onMarkOpened = { viewModel.onChapterOpened(chapterItem) },
                                    onPosition = { viewModel.recordPosition(chapterItem, it) },
                                    onStudySeconds = { viewModel.recordStudyTime(chapterItem, it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPaywallSheet && com.example.BuildConfig.PAYU_LINKS) {
        PayuLinksPaywallSheet(uid = currentUserId, active = uiState.billingState.activePlayProductId != null,
            total = uiState.allChapters.size, published = uiState.allChapters.count { it.chapter.assetPath.isNotBlank() },
            onDismiss = { showPaywallSheet = false }, onSignIn = { showPaywallSheet = false; onSignIn() },
            onRestore = { viewModel.restorePurchases() })
    } else if (showPaywallSheet && com.example.BuildConfig.SPARK_MANUAL_UPI) {
        SparkPaymentSheet(uid = currentUserId, hasActiveAccess = uiState.billingState.activePlayProductId != null,
             totalTopics=uiState.allChapters.size, publishedTopics=uiState.allChapters.count { it.chapter.assetPath.isNotBlank() },
            onDismiss = { showPaywallSheet = false },
            onSignIn = { showPaywallSheet = false; onSignIn() },
            onRestore = { viewModel.restorePurchases() })
    } else if (showPaywallSheet) {
        SubscriptionPaywallSheet(
            billingState = uiState.billingState,
            signedIn = uiState.signedIn,
            onSignIn = { showPaywallSheet = false; onSignIn() },
            onDismiss = {
                viewModel.clearBillingMessage()
                showPaywallSheet = false
            },
            onSubscribe = { activity, plan ->
                viewModel.launchSubscriptionPurchase(activity, plan)
            },
            onRestorePurchases = {
                if (currentUserId.isBlank()) { showPaywallSheet = false; onSignIn() } else viewModel.restorePurchases()
            }
        )
    }
}
