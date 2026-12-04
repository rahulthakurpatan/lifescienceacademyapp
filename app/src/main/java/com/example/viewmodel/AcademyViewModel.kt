package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.billing.BillingUiState
import com.example.data.billing.PlayBillingManager
import com.example.data.billing.SandboxAccess
import com.example.data.billing.SubscriptionPlanOffer
import com.example.data.local.AppDatabase
import com.example.data.local.StudyProgressDatabase
import com.example.data.local.StudyProgressDao
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import com.example.data.local.BundledNotesHydrator
import com.example.data.local.ChapterEntity
import com.example.data.local.ReaderPreferences
import com.example.data.local.SubunitEntity
import com.example.data.local.SyllabusDao
import com.example.data.local.UnitEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.ChapterProgress
import com.example.data.remote.ChapterStatus
import com.example.data.remote.SubscriptionTier
import com.example.data.remote.TargetExam
import com.example.data.remote.UserCloudRepository
import com.example.data.remote.UserProfile
import com.example.data.sync.HtmlSiteSyncRepository
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class SearchFilter(val label: String) {
    ALL("All"),
    FREE_UNIT_1("Unit 1 Free"),
    MASTERED("Mastered"),
    IN_PROGRESS("In Progress"),
    BOOKMARKED("Bookmarked")
}

data class ChapterWithProgress(
    val chapter: ChapterEntity,
    val unitIsFree: Boolean,
    val status: ChapterStatus,
    val scrollPercent: Int,
    val bookmarked: Boolean,
    val isLocked: Boolean
)

data class SubunitWithChapters(
    val subunit: SubunitEntity,
    val chapters: List<ChapterWithProgress>
) {
    val masteredCount: Int get() = chapters.count { it.status == ChapterStatus.MASTERED }
}

data class UnitWithProgress(
    val unit: UnitEntity,
    val subunits: List<SubunitWithChapters>,
    val totalChapters: Int,
    val masteredChapters: Int,
    val inProgressChapters: Int,
    val isLocked: Boolean
) {
    val completionFraction: Float
        get() = if (totalChapters == 0) 0f else masteredChapters.toFloat() / totalChapters.toFloat()
    val completionPercent: Int
        get() = (completionFraction * 100f).toInt()
}

data class DashboardSummary(
    val totalChapters: Int = 0,
    val masteredChapters: Int = 0,
    val inProgressChapters: Int = 0,
    val bookmarkedChapters: List<ChapterWithProgress> = emptyList(),
    val nextRecommended: ChapterWithProgress? = null,
    val continueReading: ChapterWithProgress? = null,
    val overallPercent: Int = 0,
    val overallFraction: Float = 0f,
    val todayMinutes: Long = 0,
    val streakDays: Int = 0
)

data class AcademyUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val profile: UserProfile? = null,
    val signedIn: Boolean = false,
    val units: List<UnitWithProgress> = emptyList(),
    val allChapters: List<ChapterWithProgress> = emptyList(),
    val dashboard: DashboardSummary = DashboardSummary(),
    val preferences: ReaderPreferences = ReaderPreferences(),
    val billingState: BillingUiState = BillingUiState(),
    val isSyncingSite: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val snackbarMessage: String? = null
)

class AcademyViewModel(
    private val currentUserId: String,
    private val syllabusDao: SyllabusDao,
    private val hydrator: BundledNotesHydrator,
    private val cloudRepository: UserCloudRepository?,
    private val progressDao: StudyProgressDao,
    private val prefsRepository: UserPreferencesRepository,
    private val billingManager: PlayBillingManager?
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.ALL)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _transientState = MutableStateFlow(TransientFlags())

    private data class TransientFlags(
        val isSyncingSite: Boolean = false,
        val isDeletingAccount: Boolean = false,
        val snackbarMessage: String? = null
    )

    private val profileFlow: Flow<UserProfile?> = cloudRepository?.observeUserProfile(currentUserId)
        ?.onStart { emit(null) }?.catch { if (it is CancellationException) throw it; emit(null) } ?: flowOf(null)
    private val hydration = MutableStateFlow<String?>(null)
    private val ready = MutableStateFlow(false)

    private data class LocalCatalog(
        val units: List<UnitEntity>,
        val subunits: List<SubunitEntity>,
        val chapters: List<ChapterEntity>
    )

    private val localCatalogFlow: Flow<LocalCatalog> = combine(
        syllabusDao.observeUnits(),
        syllabusDao.observeSubunits(),
        syllabusDao.observeAllChapters()
    ) { units, subunits, chapters ->
        LocalCatalog(units, subunits, chapters)
    }

    private val learningFlow = combine(progressDao.observeProgress(), progressDao.observeDays(), prefsRepository.preferencesFlow) { rows, days, prefs ->
        Triple(rows, days, prefs)
    }
    private val sessionFlow = combine(profileFlow, billingManager?.state ?: flowOf(BillingUiState()), ready, hydration, SandboxAccess.observe(currentUserId)) { profile, billing, loaded, error, sandboxAccess ->
        Session(profile, billing, loaded, error, sandboxAccess)
    }
    private data class Session(val profile: UserProfile?, val billing: BillingUiState, val loaded: Boolean, val error: String?, val sandboxAccess: Boolean)

    val uiState: StateFlow<AcademyUiState> = combine(
        localCatalogFlow, learningFlow, sessionFlow, _transientState
    ) { rawCatalog, learning, session, flags ->
        val catalog = if (session.loaded && rawCatalog.chapters.isNotEmpty() && rawCatalog.subunits.isNotEmpty()) rawCatalog else LocalCatalog(emptyList(), emptyList(), emptyList())
        val profile = session.profile
        val billing = session.billing
        val prefs = learning.third
        val progressMap = learning.first.associateBy { it.chapterId }
        val hasPro = currentUserId.isNotBlank() && (billing.activePlayProductId != null || (com.example.BuildConfig.PAYU_SANDBOX && session.sandboxAccess))

        val unitFreeLookup = catalog.units.associate { it.unitId to it.isFree }
        val chaptersWithProgress = catalog.chapters.map { ch ->
            val p = if (ch.assetPath.isNotBlank()) progressMap[ch.chapterId] else null
            val unitFree = unitFreeLookup[ch.unitId] ?: (ch.unitId == 1)
            ChapterWithProgress(
                chapter = ch,
                unitIsFree = unitFree,
                status = p?.parsedStatus ?: ChapterStatus.NOT_STARTED,
                scrollPercent = (p?.scrollPercent ?: 0).coerceIn(0, 100),
                bookmarked = p?.bookmarked == true,
                isLocked = !unitFree && !hasPro
            )
        }

        val chaptersBySubunit = chaptersWithProgress.groupBy { it.chapter.subunitId }
        val subunitsByUnit = catalog.subunits.groupBy { it.unitId }

        val unitsWithProgress = catalog.units.map { unit ->
            val unitSubunits = subunitsByUnit[unit.unitId].orEmpty().map { sub ->
                SubunitWithChapters(
                    subunit = sub,
                    chapters = chaptersBySubunit[sub.subunitId].orEmpty()
                )
            }
            val flatUnitChapters = unitSubunits.flatMap { it.chapters }
            UnitWithProgress(
                unit = unit,
                subunits = unitSubunits,
                totalChapters = flatUnitChapters.size,
                masteredChapters = flatUnitChapters.count { it.status == ChapterStatus.MASTERED },
                inProgressChapters = flatUnitChapters.count { it.status == ChapterStatus.IN_PROGRESS },
                isLocked = !unit.isFree && !hasPro
            )
        }

        val totalCount = chaptersWithProgress.size
        val masteredCount = chaptersWithProgress.count { it.status == ChapterStatus.MASTERED }
        val inProgressCount = chaptersWithProgress.count { it.status == ChapterStatus.IN_PROGRESS }
        val overallFraction = if (totalCount == 0) 0f else masteredCount.toFloat() / totalCount.toFloat()

        val continueChapter = learning.first.sortedByDescending { it.lastOpenedMs }.firstNotNullOfOrNull { row ->
            chaptersWithProgress.firstOrNull { it.chapter.chapterId == row.chapterId && row.lastOpenedMs > 0 && !it.isLocked && it.chapter.assetPath.isNotBlank() }
        }
        val nextRecommended = chaptersWithProgress.firstOrNull {
            !it.isLocked && it.chapter.assetPath.isNotBlank() && it.status == ChapterStatus.IN_PROGRESS
        } ?: chaptersWithProgress.firstOrNull {
            !it.isLocked && it.chapter.assetPath.isNotBlank() && it.status == ChapterStatus.NOT_STARTED
        } ?: chaptersWithProgress.firstOrNull { !it.isLocked && it.chapter.assetPath.isNotBlank() }

        val dayMap = learning.second.associate { it.day to it.seconds }
        val cal = Calendar.getInstance()
        val todayMinutes = (dayMap[dayKey(cal.time)] ?: 0L) / 60L
        var streak = 0
        if ((dayMap[dayKey(cal.time)] ?: 0L) == 0L) cal.add(Calendar.DAY_OF_YEAR,-1)
        while ((dayMap[dayKey(cal.time)] ?: 0L) > 0L) { streak++; cal.add(Calendar.DAY_OF_YEAR,-1) }
        val dashboard = DashboardSummary(
            totalChapters = totalCount,
            masteredChapters = masteredCount,
            inProgressChapters = inProgressCount,
            bookmarkedChapters = chaptersWithProgress.filter { it.bookmarked },
            nextRecommended = nextRecommended,
            continueReading = continueChapter,
            overallPercent = (overallFraction * 100f).toInt(),
            overallFraction = overallFraction,
            todayMinutes = todayMinutes, streakDays = streak
        )

        AcademyUiState(
            isLoading = catalog.units.isEmpty() && session.error == null,
            errorMessage = session.error,
            profile = profile,
            signedIn = currentUserId.isNotBlank(),
            units = unitsWithProgress,
            allChapters = chaptersWithProgress,
            dashboard = dashboard,
            preferences = prefs,
            billingState = billing,
            isSyncingSite = flags.isSyncingSite,
            isDeletingAccount = flags.isDeletingAccount,
            snackbarMessage = flags.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AcademyUiState()
    )

    val searchResults: StateFlow<List<ChapterWithProgress>> = combine(
        uiState.map { it.allChapters },
        _searchQuery,
        _searchFilter
    ) { allChapters, rawQuery, filter ->
        val query = rawQuery.trim()
        allChapters.filter { item ->
            val matchesFilter = when (filter) {
                SearchFilter.ALL -> true
                SearchFilter.FREE_UNIT_1 -> item.unitIsFree
                SearchFilter.MASTERED -> item.status == ChapterStatus.MASTERED
                SearchFilter.IN_PROGRESS -> item.status == ChapterStatus.IN_PROGRESS
                SearchFilter.BOOKMARKED -> item.bookmarked
            }
            if (!matchesFilter) return@filter false
            if (query.isEmpty()) return@filter true
            val ch = item.chapter
            ch.title.contains(query, ignoreCase = true) ||
                ch.summary.contains(query, ignoreCase = true) ||
                ch.subunitTitle.contains(query, ignoreCase = true) ||
                ch.unitCode.contains(query, ignoreCase = true) ||
                ch.subunitCode.contains(query, ignoreCase = true) ||
                ch.searchablePlainText.contains(query, ignoreCase = true)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    init {
        retryCatalog()
        if (currentUserId.isNotBlank()) {
            viewModelScope.launch { cloudRepository?.ensureProfileInitialized(currentUserId) }
            billingManager?.connectAndRefresh()
        }
    }

    fun retryCatalog() {
        viewModelScope.launch {
            hydration.value = null
            try { hydrator.ensureHydrated(); ready.value = true }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { hydration.value = "Offline syllabus could not load. Tap Retry." }
        }
    }

    private fun dayKey(date: Date): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun submitSearch(query: String) {
        _searchQuery.value = query
        if (query.trim().length >= 2) {
            viewModelScope.launch { prefsRepository.addRecentSearch(query) }
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { prefsRepository.clearRecentSearches() }
    }

    fun onSearchFilterSelected(filter: SearchFilter) {
        _searchFilter.value = filter
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun adjustReaderFontScale(delta: Int) {
        val current = uiState.value.preferences.readerFontScale
        viewModelScope.launch { prefsRepository.setReaderFontScale(current + delta) }
    }

    fun onChapterOpened(item: ChapterWithProgress) {
        if (item.isLocked || item.chapter.assetPath.isBlank()) return
        viewModelScope.launch { progressDao.opened(item.chapter.chapterId, System.currentTimeMillis()) }
    }

    fun toggleMastered(item: ChapterWithProgress) {
        if (item.isLocked || item.chapter.assetPath.isBlank()) return
        viewModelScope.launch { progressDao.toggleMastered(item.chapter.chapterId) }
    }
    fun toggleBookmark(item: ChapterWithProgress) {
        if (item.chapter.assetPath.isBlank()) { showSnackbar("Chapter pending publication."); return }
        viewModelScope.launch { progressDao.toggleBookmark(item.chapter.chapterId) }
    }
    fun recordPosition(item: ChapterWithProgress, percent: Int) {
        if (item.isLocked || item.chapter.assetPath.isBlank()) return
        viewModelScope.launch { progressDao.position(item.chapter.chapterId, percent) }
    }
    fun recordStudyTime(item: ChapterWithProgress, seconds: Long) {
        if (item.isLocked || item.chapter.assetPath.isBlank()) return
        viewModelScope.launch { progressDao.addTime(dayKey(Date()), seconds) }
    }
    fun clearLocalProgress() {
        viewModelScope.launch { progressDao.clearAll(); showSnackbar("Device progress cleared.") }
    }
    fun updateTargetExam(exam: TargetExam) {
        viewModelScope.launch { prefsRepository.setTargetExam(exam) }
    }
    fun updateDailyGoal(minutes: Int) {
        viewModelScope.launch { prefsRepository.setDailyGoal(minutes) }
    }
    fun launchSubscriptionPurchase(activity: Activity, plan: SubscriptionPlanOffer) {
        billingManager?.launchSubscriptionPurchase(activity, plan)
    }
    fun restorePurchases() {
        billingManager?.queryActiveSubscriptions()
        showSnackbar("Checking verified annual access...")
    }

    fun deleteAccountAndCloudData(onAccountDeleted: () -> Unit) {
        viewModelScope.launch {
            _transientState.update { it.copy(isDeletingAccount = true) }
            val dataResult = cloudRepository?.deleteAllUserCloudData(currentUserId) ?: Result.failure(IllegalStateException("Sign in required"))
            if (dataResult.isFailure) {
                _transientState.update {
                    it.copy(
                        isDeletingAccount = false,
                        snackbarMessage = "Could not delete cloud data. Please check connectivity."
                    )
                }
                return@launch
            }
            try {
                Firebase.auth.currentUser?.delete()?.await()
            } catch (e: Exception) {
                Log.w(TAG, "Auth account deletion requires recent login", e)
                _transientState.update { it.copy(isDeletingAccount = false, snackbarMessage = "Sign in again to complete account deletion.") }
                return@launch
            }
            _transientState.update { it.copy(isDeletingAccount = false) }
            onAccountDeleted()
        }
    }

    fun showSnackbar(message: String) {
        _transientState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _transientState.update { it.copy(snackbarMessage = null) }
    }

    fun clearBillingMessage() {
        billingManager?.clearMessage()
    }

    override fun onCleared() {
        super.onCleared()
        billingManager?.endConnection()
    }

    companion object {
        private const val TAG = "AcademyViewModel"

        fun provideFactory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = if (currentUserId.isNotBlank()) FirebaseFirestore.getInstance(databaseId) else null
                val roomDb = AppDatabase.getInstance(app)
                val dao = roomDb.syllabusDao()
                val cloudRepo = firestore?.let { UserCloudRepository(it) }
                val hydrator = BundledNotesHydrator(app, dao)
                val prefsRepo = UserPreferencesRepository(app)
                val progressDao = StudyProgressDatabase.get(app).progressDao()

                lateinit var vmRef: AcademyViewModel
                val billingManager = if (currentUserId.isNotBlank()) PlayBillingManager(app, currentUserId) else null
                vmRef = AcademyViewModel(
                    currentUserId = currentUserId,
                    syllabusDao = dao,
                    hydrator = hydrator,
                    cloudRepository = cloudRepo,
                    prefsRepository = prefsRepo,
                    progressDao = progressDao,
                    billingManager = billingManager
                )
                vmRef
            }
        }
    }
}
