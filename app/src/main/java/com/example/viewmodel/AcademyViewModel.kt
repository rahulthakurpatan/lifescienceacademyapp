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
import com.example.data.billing.SubscriptionPlanOffer
import com.example.data.local.AppDatabase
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
    val overallFraction: Float = 0f
)

data class AcademyUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val profile: UserProfile? = null,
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
    private val cloudRepository: UserCloudRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val siteSyncRepository: HtmlSiteSyncRepository,
    private val billingManager: PlayBillingManager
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

    private sealed interface CloudSnapshot {
        data object Loading : CloudSnapshot
        data class Ready(
            val profile: UserProfile?,
            val progressMap: Map<String, ChapterProgress>
        ) : CloudSnapshot
        data class Error(val message: String) : CloudSnapshot
    }

    private val cloudFlow: Flow<CloudSnapshot> = combine(
        cloudRepository.observeUserProfile(currentUserId),
        cloudRepository.observeChapterProgress(currentUserId)
    ) { profile, progressMap ->
        CloudSnapshot.Ready(profile, progressMap) as CloudSnapshot
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Cloud stream failed", root)
        emit(CloudSnapshot.Error(root.message ?: "Unable to sync cloud progress."))
    }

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

    val uiState: StateFlow<AcademyUiState> = combine(
        localCatalogFlow,
        cloudFlow,
        prefsRepository.preferencesFlow,
        billingManager.state,
        _transientState
    ) { catalog, cloud, prefs, billing, flags ->
        val profile = (cloud as? CloudSnapshot.Ready)?.profile
        val progressMap = (cloud as? CloudSnapshot.Ready)?.progressMap.orEmpty()
        val hasPro = com.example.BuildConfig.DEBUG || (profile?.hasProAccess == true) || (billing.activePlayProductId != null)

        val unitFreeLookup = catalog.units.associate { it.unitId to it.isFree }
        val chaptersWithProgress = catalog.chapters.map { ch ->
            val p = progressMap[ch.chapterId]
            val unitFree = unitFreeLookup[ch.unitId] ?: (ch.unitId == 1)
            ChapterWithProgress(
                chapter = ch,
                unitIsFree = unitFree,
                status = p?.parsedStatus ?: ChapterStatus.NOT_STARTED,
                scrollPercent = (p?.scrollPercent ?: 0L).toInt().coerceIn(0, 100),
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

        val continueChapter = profile?.lastStudiedChapterId?.let { lastId ->
            chaptersWithProgress.firstOrNull { it.chapter.chapterId == lastId }
        }
        val nextRecommended = chaptersWithProgress.firstOrNull {
            !it.isLocked && it.status == ChapterStatus.IN_PROGRESS
        } ?: chaptersWithProgress.firstOrNull {
            !it.isLocked && it.status == ChapterStatus.NOT_STARTED
        } ?: chaptersWithProgress.firstOrNull { !it.isLocked }

        val dashboard = DashboardSummary(
            totalChapters = totalCount,
            masteredChapters = masteredCount,
            inProgressChapters = inProgressCount,
            bookmarkedChapters = chaptersWithProgress.filter { it.bookmarked },
            nextRecommended = nextRecommended,
            continueReading = continueChapter,
            overallPercent = (overallFraction * 100f).toInt(),
            overallFraction = overallFraction
        )

        AcademyUiState(
            isLoading = catalog.units.isEmpty() && cloud is CloudSnapshot.Loading,
            errorMessage = (cloud as? CloudSnapshot.Error)?.message,
            profile = profile,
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
        viewModelScope.launch {
            hydrator.ensureHydrated()
        }
        viewModelScope.launch {
            cloudRepository.ensureProfileInitialized(currentUserId)
        }
        billingManager.connectAndRefresh()
    }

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
        if (item.isLocked) return
        val nextStatus = if (item.status == ChapterStatus.NOT_STARTED) {
            ChapterStatus.IN_PROGRESS
        } else {
            item.status
        }
        val nextScroll = if (item.scrollPercent == 0) 20 else item.scrollPercent
        viewModelScope.launch {
            val result = cloudRepository.recordChapterStudy(
                userId = currentUserId,
                currentProfile = uiState.value.profile,
                chapterId = item.chapter.chapterId,
                unitId = item.chapter.unitId,
                status = nextStatus,
                scrollPercent = nextScroll,
                bookmarked = item.bookmarked
            )
            result.onFailure {
                showSnackbar("Offline mode: reading locally (progress will sync when online).")
            }
        }
    }

    fun toggleMastered(item: ChapterWithProgress) {
        val nextStatus = if (item.status == ChapterStatus.MASTERED) {
            ChapterStatus.IN_PROGRESS
        } else {
            ChapterStatus.MASTERED
        }
        val nextScroll = if (nextStatus == ChapterStatus.MASTERED) 100 else 50
        viewModelScope.launch {
            val result = cloudRepository.recordChapterStudy(
                userId = currentUserId,
                currentProfile = uiState.value.profile,
                chapterId = item.chapter.chapterId,
                unitId = item.chapter.unitId,
                status = nextStatus,
                scrollPercent = nextScroll,
                bookmarked = item.bookmarked
            )
            result.onSuccess {
                showSnackbar(
                    if (nextStatus == ChapterStatus.MASTERED) {
                        "Marked '${item.chapter.title}' as Mastered!"
                    } else {
                        "Moved back to In Progress."
                    }
                )
            }.onFailure {
                showSnackbar("Could not sync progress right now.")
            }
        }
    }

    fun toggleBookmark(item: ChapterWithProgress) {
        val nextBookmark = !item.bookmarked
        viewModelScope.launch {
            val result = cloudRepository.recordChapterStudy(
                userId = currentUserId,
                currentProfile = uiState.value.profile,
                chapterId = item.chapter.chapterId,
                unitId = item.chapter.unitId,
                status = item.status,
                scrollPercent = item.scrollPercent,
                bookmarked = nextBookmark
            )
            result.onSuccess {
                showSnackbar(if (nextBookmark) "Saved to Bookmarks." else "Removed from Bookmarks.")
            }.onFailure {
                showSnackbar("Could not update bookmark.")
            }
        }
    }

    fun updateTargetExam(exam: TargetExam) {
        viewModelScope.launch {
            cloudRepository.updateStudyPreferences(userId = currentUserId, targetExam = exam)
                .onSuccess { showSnackbar("Target exam updated to ${exam.shortLabel}.") }
                .onFailure { showSnackbar("Failed to update target exam.") }
        }
    }

    fun updateDailyGoal(minutes: Int) {
        viewModelScope.launch {
            cloudRepository.updateStudyPreferences(userId = currentUserId, dailyGoalMinutes = minutes)
                .onSuccess { showSnackbar("Daily goal set to $minutes min.") }
                .onFailure { showSnackbar("Failed to update daily goal.") }
        }
    }

    fun importFromGithubPages(url: String) {
        viewModelScope.launch {
            _transientState.update { it.copy(isSyncingSite = true) }
            cloudRepository.updateStudyPreferences(userId = currentUserId, githubPagesUrl = url)
            val onlyFree = !(uiState.value.profile?.hasProAccess == true)
            val result = siteSyncRepository.syncFromGithubPages(url, onlyFreeUnit = onlyFree)
            _transientState.update {
                it.copy(isSyncingSite = false, snackbarMessage = result.message)
            }
        }
    }

    fun launchSubscriptionPurchase(activity: Activity, plan: SubscriptionPlanOffer) {
        billingManager.launchSubscriptionPurchase(activity, plan)
    }

    fun restorePurchases() {
        billingManager.queryActiveSubscriptions()
        showSnackbar("Checking Google Play subscription status...")
    }

    fun deleteAccountAndCloudData(onAccountDeleted: () -> Unit) {
        viewModelScope.launch {
            _transientState.update { it.copy(isDeletingAccount = true) }
            val dataResult = cloudRepository.deleteAllUserCloudData(currentUserId)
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
                Log.w(TAG, "Auth account deletion requires recent login; signing out after cloud wipe", e)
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
        billingManager.clearMessage()
    }

    override fun onCleared() {
        super.onCleared()
        billingManager.endConnection()
    }

    companion object {
        private const val TAG = "AcademyViewModel"

        fun provideFactory(currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val roomDb = AppDatabase.getInstance(app)
                val dao = roomDb.syllabusDao()
                val cloudRepo = UserCloudRepository(firestore)
                val hydrator = BundledNotesHydrator(app, dao)
                val prefsRepo = UserPreferencesRepository(app)
                val siteSyncRepo = HtmlSiteSyncRepository(dao)

                lateinit var vmRef: AcademyViewModel
                val billingManager = PlayBillingManager(app) { isPro, productId ->
                    vmRef.viewModelScope.launch {
                        cloudRepo.syncSubscriptionEntitlement(
                            userId = currentUserId,
                            tier = if (isPro) SubscriptionTier.PRO else SubscriptionTier.FREE,
                            productId = productId
                        )
                    }
                }
                vmRef = AcademyViewModel(
                    currentUserId = currentUserId,
                    syllabusDao = dao,
                    hydrator = hydrator,
                    cloudRepository = cloudRepo,
                    prefsRepository = prefsRepo,
                    siteSyncRepository = siteSyncRepo,
                    billingManager = billingManager
                )
                vmRef
            }
        }
    }
}
