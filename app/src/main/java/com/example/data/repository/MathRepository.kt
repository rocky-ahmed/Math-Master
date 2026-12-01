package com.example.data.repository

import com.example.data.db.MathDao
import com.example.data.model.BcsGoalCreditRecordEntity
import com.example.data.model.BookLessonProgressEntity
import com.example.data.model.BookMistakeEntity
import com.example.data.model.BookNoteEntity
import com.example.data.model.BookReadingStateEntity
import com.example.data.model.BookSpacedRevisionEntity
import com.example.data.model.BookmarkEntity
import com.example.data.model.DailyStudyActivityEntity
import com.example.data.model.ExamAttemptEntity
import com.example.data.model.FormulaMasteryEntity
import com.example.data.model.PracticeHistoryEntity
import com.example.data.model.ProgressEntity
import com.example.data.model.QuizScoreEntity
import com.example.data.model.RecentFormulaEntity
import com.example.data.model.SolverHistoryEntity
import com.example.data.model.StudyTimerFlushOperation
import com.example.data.model.StudyTimerFlushReceiptEntity
import com.example.data.model.TopicAnalyticsEntity
import com.example.data.model.UnifiedMistakeEntity
import com.example.math.BcsGoalCreditApplyResult
import com.example.math.BcsGoalCreditDelta
import com.example.math.BcsGoalCreditFaultStage
import com.example.math.BcsGoalCreditLedgerTxnResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

class MathRepository(private val dao: MathDao) {

    @Volatile
    internal var bcsGoalCreditFaultInjector: ((BcsGoalCreditFaultStage) -> Unit)? = null

    val allBookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()
    val allQuizScores: Flow<List<QuizScoreEntity>> = dao.getAllQuizScores()
    val allProgress: Flow<List<ProgressEntity>> = dao.getAllProgress()
    val allPracticeHistory: Flow<List<PracticeHistoryEntity>> = dao.getAllPracticeHistory()
    val allTopicAnalytics: Flow<List<TopicAnalyticsEntity>> = dao.getAllTopicAnalytics()
    val recentFormulas: Flow<List<RecentFormulaEntity>> = dao.getRecentFormulas()
    val allExamAttempts: Flow<List<ExamAttemptEntity>> = dao.getAllExamAttempts()
    val completedExamAttempts: Flow<List<ExamAttemptEntity>> = dao.getCompletedExamAttempts()
    val activeExamAttempt: Flow<ExamAttemptEntity?> = dao.getActiveExamAttemptFlow()
    val allSolverHistory: Flow<List<SolverHistoryEntity>> = dao.getAllSolverHistory()
    val allDailyStudyActivity: Flow<List<DailyStudyActivityEntity>> = dao.getAllDailyStudyActivity()

    // Book Module Flows (Room v5)
    val allBookLessonProgress: Flow<List<BookLessonProgressEntity>> = dao.getAllBookLessonProgress()
    val allBookReadingStates: Flow<List<BookReadingStateEntity>> = dao.getAllBookReadingStates()
    val allBookNotes: Flow<List<BookNoteEntity>> = dao.getAllBookNotes()
    val allBookMistakes: Flow<List<BookMistakeEntity>> = dao.getAllBookMistakes()
    val allBookSpacedRevision: Flow<List<BookSpacedRevisionEntity>> = dao.getAllBookSpacedRevision()
    val allBookSpacedRevisions: Flow<List<BookSpacedRevisionEntity>> get() = allBookSpacedRevision

    // BCS Module Flows (Room v6 / v8)
    val bcsUserProfile: Flow<com.example.data.model.BcsUserProfileEntity?> = dao.getBcsUserProfileFlow()
    val allBcsUserProfiles: Flow<List<com.example.data.model.BcsUserProfileEntity>> = dao.getAllBcsUserProfilesFlow()
    val allBcsTopicProgress: Flow<List<com.example.data.model.BcsTopicProgressEntity>> = dao.getAllBcsTopicProgress()
    val allBcsMistakes: Flow<List<com.example.data.model.BcsMistakeEntity>> = dao.getAllBcsMistakes()
    val allBcsStudyGoals: Flow<List<com.example.data.model.BcsStudyPlanGoalEntity>> = dao.getAllBcsStudyGoals()
    val allBcsGoalCreditRecords: Flow<List<BcsGoalCreditRecordEntity>> = dao.getAllBcsGoalCreditRecords()

    // Ecosystem Upgrade Flows (Room v7)
    val allUnifiedMistakes: Flow<List<UnifiedMistakeEntity>> = dao.getAllUnifiedMistakes()
    val allFormulaMastery: Flow<List<FormulaMasteryEntity>> = dao.getAllFormulaMastery()

    val bookmarks: Flow<List<BookmarkEntity>> get() = allBookmarks
    val quizScores: Flow<List<QuizScoreEntity>> get() = allQuizScores
    val progressList: Flow<List<ProgressEntity>> get() = allProgress
    val quizScoresCount: Flow<Int> = dao.getQuizScoresCount()
    val learnedTablesCount: Flow<Int> = dao.getLearnedTablesCount()

    fun getRecentSolverHistory(limit: Int): Flow<List<SolverHistoryEntity>> =
        dao.getRecentSolverHistory(limit)

    fun getRecentQuizScores(limit: Int = 5): Flow<List<QuizScoreEntity>> =
        dao.getRecentQuizScores(limit)

    suspend fun getPracticeHistoryPage(limit: Int, offset: Int): List<PracticeHistoryEntity> =
        dao.getPracticeHistoryPage(limit, offset)

    companion object {
        // Default 1, 3, 7, and 14 days spaced revision intervals in milliseconds
        val SPACED_REVISION_INTERVAL_DAYS = listOf(1, 3, 7, 14)
        private const val DAY_MS = 24L * 60L * 60L * 1000L

        private val DATE_FORMAT_THREAD_LOCAL = ThreadLocal.withInitial {
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
        }
        private val BCS_PREFIX_REGEX = Regex("""^(?:bcs_ma_exam|bcs_mistake_retry|bcs_exam|bcs_prev)_\d+_""")
        private val BCS_REPEAT_SUFFIX_REGEX = Regex("""_rep_\d+$""")

        // Independent serialization locks (strictly disjoint; never nested across one another).
        private val dailyStudyWriteMutex = Mutex()
        private val bcsStudyGoalMutex = Mutex()
        private val mistakeResolutionMutex = Mutex()
        private val bookProgressMutex = Mutex()
        private val bookReadingStateMutex = Mutex()
        private val bcsProfileMutex = Mutex()
        private val formulaMasteryMutex = Mutex()
        private val progressWriteMutex = Mutex()
        private val spacedRevisionMutex = Mutex()

        fun todayDateKey(timestampMs: Long = System.currentTimeMillis()): String {
            val sdf = DATE_FORMAT_THREAD_LOCAL.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).also {
                DATE_FORMAT_THREAD_LOCAL.set(it)
            }
            sdf.timeZone = java.util.TimeZone.getDefault()
            sdf.isLenient = false
            return sdf.format(Date(timestampMs))
        }

        internal fun extractCanonicalBcsQuestionId(questionId: String): String {
            val withoutProfile = questionId.substringAfter("::", questionId)
            return withoutProfile
                .replace(BCS_PREFIX_REGEX, "")
                .replace(BCS_REPEAT_SUFFIX_REGEX, "")
                .ifBlank { withoutProfile }
        }

        fun nextSpacedReviewEpochMs(intervalStage: Int, nowMs: Long = System.currentTimeMillis()): Long {
            val days = SPACED_REVISION_INTERVAL_DAYS.getOrElse(intervalStage.coerceIn(0, SPACED_REVISION_INTERVAL_DAYS.lastIndex)) { 14 }
            return nowMs + days * DAY_MS
        }
    }

    suspend fun toggleBookmark(bookmark: BookmarkEntity) {
        val exists = dao.isBookmarked(bookmark.id)
        if (exists) {
            dao.deleteBookmarkById(bookmark.id)
        } else {
            dao.insertBookmark(bookmark)
        }
    }

    suspend fun toggleBookmark(bookmark: BookmarkEntity, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            dao.deleteBookmarkById(bookmark.id)
        } else {
            dao.insertBookmark(bookmark)
        }
    }

    suspend fun removeBookmark(id: String) {
        dao.deleteBookmarkById(id)
    }

    suspend fun recordQuizScore(score: QuizScoreEntity) {
        dao.insertQuizScore(score)
    }

    suspend fun saveQuizScore(
        topic: String,
        topicTitleBn: String,
        score: Int,
        totalQuestions: Int
    ) {
        val percentage = if (totalQuestions > 0) (score * 100) / totalQuestions else 0
        dao.insertQuizScore(
            QuizScoreEntity(
                topic = topic,
                topicTitleBn = topicTitleBn,
                score = score,
                totalQuestions = totalQuestions,
                percentage = percentage
            )
        )
    }

    suspend fun deleteQuizScore(id: Int) {
        dao.deleteQuizScoreById(id)
    }

    suspend fun setItemLearned(itemId: String, isLearned: Boolean) {
        dao.upsertProgress(ProgressEntity(itemId = itemId, isLearned = isLearned))
    }

    suspend fun toggleLearned(itemId: String, currentlyLearned: Boolean) {
        setItemLearned(itemId, !currentlyLearned)
    }

    suspend fun toggleLearnedAuthoritative(itemId: String): Boolean {
        return progressWriteMutex.withLock {
            dao.toggleLearnedAuthoritativeTransaction(itemId, System.currentTimeMillis())
        }
    }

    suspend fun recordPractice(itemId: String) {
        setItemLearned(itemId, true)
    }

    suspend fun recordSessionAndAnalytics(
        module: String,
        topicId: String,
        topicTitleBn: String,
        difficulty: String,
        mode: String,
        score: Int,
        correctCount: Int,
        wrongCount: Int,
        totalQuestions: Int,
        bestStreak: Int,
        durationSeconds: Int
    ) {
        val now = System.currentTimeMillis()
        val dateKey = todayDateKey(now)
        dailyStudyWriteMutex.lockWith {
            dao.recordSessionAndAnalyticsTransaction(
                module = module,
                topicId = topicId,
                topicTitleBn = topicTitleBn,
                difficulty = difficulty,
                mode = mode,
                score = score,
                correctCount = correctCount,
                wrongCount = wrongCount,
                totalQuestions = totalQuestions,
                bestStreak = bestStreak,
                durationSeconds = durationSeconds,
                nowMs = now,
                dateKey = dateKey
            )
        }
    }

    suspend fun upsertTopicMasteryDelta(
        module: String,
        topicId: String,
        topicTitleBn: String,
        difficulty: String,
        attemptedDelta: Int,
        correctDelta: Int,
        wrongDelta: Int,
        bestStreak: Int,
        durationSeconds: Int,
        now: Long = System.currentTimeMillis()
    ) {
        dailyStudyWriteMutex.lockWith {
            dao.upsertTopicMasteryDeltaTransaction(
                module = module,
                topicId = topicId,
                topicTitleBn = topicTitleBn,
                difficulty = difficulty,
                attemptedDelta = attemptedDelta,
                correctDelta = correctDelta,
                wrongDelta = wrongDelta,
                bestStreak = bestStreak,
                durationSeconds = durationSeconds,
                now = now
            )
        }
    }

    suspend fun recordSessionAndAnalytics(
        moduleType: String,
        categoryId: String,
        categoryTitleBn: String,
        difficulty: String,
        mode: String,
        inputFormat: String = "mcq",
        score: Int,
        correctCount: Int,
        wrongCount: Int,
        totalQuestions: Int,
        accuracyPercent: Int = 0,
        durationSeconds: Long,
        highestStreak: Int
    ) {
        recordSessionAndAnalytics(
            module = moduleType,
            topicId = categoryId,
            topicTitleBn = categoryTitleBn,
            difficulty = difficulty,
            mode = "$mode:$inputFormat",
            score = score,
            correctCount = correctCount,
            wrongCount = wrongCount,
            totalQuestions = totalQuestions,
            bestStreak = highestStreak,
            durationSeconds = durationSeconds.toInt().coerceAtLeast(1)
        )
    }

    /**
     * A-05 / F4-05C: Atomically records a completed practice session's QuizScoreEntity,
     * optional learned ProgressEntity item, PracticeHistoryEntity, cumulative TopicAnalyticsEntity,
     * and DailyStudyActivityEntity inside a single Room SQLite transaction under [dailyStudyWriteMutex].
     *
     * When [sessionId] is non-blank, duplicate or retried completion calls for the same sessionId
     * are idempotently ignored (`returns false`) without double-counting scores, history, or analytics.
     */
    suspend fun completePracticeSessionAtomically(
        sessionId: String = "",
        quizScoreTopicId: String,
        quizScoreTitleBn: String,
        quizScoreValue: Int,
        totalQuestions: Int,
        percentage: Int,
        learnedProgressItemId: String? = null,
        moduleType: String,
        categoryId: String,
        categoryTitleBn: String,
        difficulty: String,
        mode: String,
        inputFormat: String = "mcq",
        sessionScore: Int,
        correctCount: Int,
        wrongCount: Int,
        durationSeconds: Long,
        highestStreak: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val dateKey = todayDateKey(nowMs)
        return dailyStudyWriteMutex.lockWith {
            dao.completePracticeSessionTransaction(
                sessionId = sessionId,
                quizScoreTopicId = quizScoreTopicId,
                quizScoreTitleBn = quizScoreTitleBn,
                quizScoreValue = quizScoreValue,
                totalQuestions = totalQuestions,
                percentage = percentage,
                learnedProgressItemId = learnedProgressItemId,
                module = moduleType,
                topicId = categoryId,
                topicTitleBn = categoryTitleBn,
                difficulty = difficulty,
                mode = "$mode:$inputFormat",
                score = sessionScore,
                correctCount = correctCount,
                wrongCount = wrongCount,
                bestStreak = highestStreak,
                durationSeconds = durationSeconds.toInt().coerceAtLeast(1),
                nowMs = nowMs,
                dateKey = dateKey
            )
        }
    }

    suspend fun recordFormulaViewed(
        formulaId: String,
        titleBn: String,
        subjectId: String = "",
        subjectName: String = ""
    ) {
        val resolvedSubject = subjectId.ifEmpty { subjectName }
        dao.upsertRecentFormula(
            RecentFormulaEntity(
                formulaId = formulaId,
                titleBn = titleBn,
                subjectId = resolvedSubject,
                viewedAt = System.currentTimeMillis()
            )
        )
    }

    // Exam Attempt Persistence (Room v4)
    suspend fun saveExamAttemptState(attempt: ExamAttemptEntity) {
        dao.upsertExamAttempt(attempt)
    }

    suspend fun getActiveExamAttemptSnapshot(): ExamAttemptEntity? {
        return dao.getActiveExamAttempt()
    }

    suspend fun getExamAttemptById(attemptId: String): ExamAttemptEntity? {
        return dao.getExamAttemptById(attemptId)
    }

    suspend fun abandonActiveExams() {
        dao.abandonActiveExamAttempts(System.currentTimeMillis())
    }

    suspend fun deleteExamAttempt(attemptId: String) {
        dailyStudyWriteMutex.lockWith {
            val existing = dao.getExamAttemptById(attemptId) ?: return@lockWith
            val refTs = existing.completedAt ?: existing.updatedAt
            val dateKey = if (refTs > 0L) todayDateKey(refTs) else ""
            dao.deleteExamAttemptSafely(attemptId, dateKey)
        }
    }

    // Preserved 2-argument JVM method signature (100% source & binary compatible), delegating to the authoritative path.
    suspend fun finalizeExamAttempt(
        completedAttempt: ExamAttemptEntity,
        perTopicStats: List<TopicExamStat>
    ) {
        finalizeExamAttempt(
            completedAttempt = completedAttempt,
            perTopicStats = perTopicStats,
            bcsTopicUpdates = emptyList(),
            questionMistakeOutcomes = emptyList(),
            pendingBcsGoalCredit = null
        )
    }

    // Single authoritative transactional implementation.
    suspend fun finalizeExamAttempt(
        completedAttempt: ExamAttemptEntity,
        perTopicStats: List<TopicExamStat>,
        bcsTopicUpdates: List<BcsTopicExamUpdate>,
        questionMistakeOutcomes: List<ExamQuestionMistakeOutcome>,
        pendingBcsGoalCredit: BcsGoalCreditRecordEntity? = null
    ) {
        dailyStudyWriteMutex.lockWith {
            dao.finalizeExamAttemptTransaction(
                completedAttempt = completedAttempt,
                perTopicStats = perTopicStats,
                bcsTopicUpdates = bcsTopicUpdates,
                questionMistakeOutcomes = questionMistakeOutcomes,
                pendingBcsGoalCredit = pendingBcsGoalCredit
            )
        }
    }

    // Solver History Persistence (Room v4)
    suspend fun saveSolvedProblemHistory(history: SolverHistoryEntity) {
        dao.insertSolverHistory(history)
    }

    suspend fun deleteSolvedProblemHistory(id: Int) {
        dao.deleteSolverHistoryById(id)
    }

    suspend fun clearSolvedProblemHistory() {
        dao.clearAllSolverHistory()
    }

    // Daily Study Goals & Activity (Room v4 / v10 Crash-Safe Flush Journal BUG-86)
    enum class StudyFlushFaultPoint {
        NONE,
        FAIL_BEFORE_TRANSACTION,
        FAIL_INSIDE_TRANSACTION_AFTER_UPSERT,
        FAIL_AFTER_COMMIT_BEFORE_ACK
    }

    internal var studyFlushFaultInjector: ((StudyTimerFlushOperation) -> StudyFlushFaultPoint)? = null

    suspend fun applyStudyTimerFlushOperation(
        operation: StudyTimerFlushOperation,
        timestampMs: Long = System.currentTimeMillis()
    ): Boolean {
        val safeSec = max(0, operation.pendingSeconds)
        val safeSessions = max(0, operation.completedSessionsDelta)
        if (safeSec == 0 && safeSessions == 0) return false
        val cleanDateKey = operation.studyDateKey.trim()
        if (cleanDateKey.isEmpty()) return false

        return dailyStudyWriteMutex.lockWith {
            val fault = studyFlushFaultInjector?.invoke(operation) ?: StudyFlushFaultPoint.NONE
            if (fault == StudyFlushFaultPoint.FAIL_BEFORE_TRANSACTION) {
                throw IllegalStateException("Injected fault before Room transaction for ${operation.operationId}")
            }
            val receipt = StudyTimerFlushReceiptEntity(
                operationId = operation.operationId,
                studyDateKey = cleanDateKey,
                pendingSeconds = safeSec,
                sessionId = operation.sessionId,
                completedSessionsDelta = safeSessions,
                createdAtEpochMs = operation.createdAtEpochMs,
                appliedAtEpochMs = timestampMs
            )
            val applied = dao.applyStudyTimerFlushIdempotently(
                receipt = receipt,
                simulateTransactionFailureAfterUpsert = (fault == StudyFlushFaultPoint.FAIL_INSIDE_TRANSACTION_AFTER_UPSERT)
            )
            if (fault == StudyFlushFaultPoint.FAIL_AFTER_COMMIT_BEFORE_ACK) {
                throw IllegalStateException("Injected fault after Room commit before journal acknowledgement for ${operation.operationId}")
            }
            applied
        }
    }

    suspend fun recordDailyStudyDelta(
        questionsAttemptedDelta: Int,
        correctDelta: Int,
        wrongDelta: Int,
        studyTimeSecondsDelta: Int,
        examsCompletedDelta: Int,
        practiceSessionsCompletedDelta: Int,
        timestampMs: Long = System.currentTimeMillis(),
        dateKeyOverride: String? = null
    ) = dailyStudyWriteMutex.lockWith {
        val dateKey = dateKeyOverride?.takeIf { it.isNotBlank() } ?: todayDateKey(timestampMs)
        dao.recordDailyStudyDeltaTransaction(
            dateKey = dateKey,
            questionsAttemptedDelta = questionsAttemptedDelta,
            correctDelta = correctDelta,
            wrongDelta = wrongDelta,
            studyTimeSecondsDelta = studyTimeSecondsDelta,
            examsCompletedDelta = examsCompletedDelta,
            practiceSessionsCompletedDelta = practiceSessionsCompletedDelta,
            timestampMs = timestampMs
        )
    }

    suspend fun updateDailyStudyTargets(
        targetQuestions: Int,
        targetMinutes: Int,
        timestampMs: Long = System.currentTimeMillis()
    ) = dailyStudyWriteMutex.lockWith {
        dao.updateDailyStudyTargetsTransaction(
            targetQuestions = targetQuestions,
            targetMinutes = targetMinutes,
            dateKey = todayDateKey(timestampMs),
            timestampMs = timestampMs
        )
    }

    suspend fun updateDailyStudyTargetMinutesOnly(
        targetMinutes: Int,
        timestampMs: Long = System.currentTimeMillis()
    ) = dailyStudyWriteMutex.lockWith {
        dao.updateDailyStudyTargetMinutesOnlyTransaction(
            targetMinutes = targetMinutes,
            dateKey = todayDateKey(timestampMs),
            timestampMs = timestampMs
        )
    }

    private suspend inline fun <T> kotlinx.coroutines.sync.Mutex.lockWith(action: () -> T): T {
        lock()
        try {
            return action()
        } finally {
            unlock()
        }
    }

    // ==========================================
    // BOOK MODULE PERSISTENCE (Room v5)
    // ==========================================
    suspend fun upsertBookLessonProgress(
        bookId: String,
        chapterNumber: Int,
        lessonId: String,
        isCompleted: Boolean,
        miniCheckPassed: Boolean = false,
        timeSpentDeltaSeconds: Int = 15,
        nowMs: Long = System.currentTimeMillis()
    ) {
        bookProgressMutex.withLock {
            dao.upsertBookLessonProgressTransaction(
                bookId = bookId,
                chapterNumber = chapterNumber,
                lessonId = lessonId,
                isCompleted = isCompleted,
                miniCheckPassed = miniCheckPassed,
                timeSpentDeltaSeconds = timeSpentDeltaSeconds,
                nowMs = nowMs
            )
        }
    }

    suspend fun toggleBookLessonCompleted(
        bookId: String,
        chapterNumber: Int,
        lessonId: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        toggleBookLessonCompletedAndReturnState(
            bookId = bookId,
            chapterNumber = chapterNumber,
            lessonId = lessonId,
            nowMs = nowMs
        )
    }

    suspend fun toggleBookLessonCompletedAndReturnState(
        bookId: String,
        chapterNumber: Int,
        lessonId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        return bookProgressMutex.withLock {
            dao.toggleBookLessonCompletedTransaction(
                bookId = bookId,
                chapterNumber = chapterNumber,
                lessonId = lessonId,
                nowMs = nowMs
            )
        }
    }

    suspend fun getBookReadingStateByBookId(bookId: String): BookReadingStateEntity? {
        return dao.getBookReadingStateByBookId(bookId)
    }

    suspend fun updateBookReadingState(
        bookId: String,
        chapterNumber: Int? = null,
        lessonId: String? = null,
        practiceMode: String? = null,
        printedPage: Int? = null,
        pdfPage: Int? = null,
        incrementPagesRead: Boolean = false,
        preferredViewMode: String? = null,
        lastZoomScale: Float? = null,
        activeEditionId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) {
        bookReadingStateMutex.withLock {
            dao.updateBookReadingStateTransaction(
                bookId = bookId,
                chapterNumber = chapterNumber,
                lessonId = lessonId,
                practiceMode = practiceMode,
                printedPage = printedPage,
                pdfPage = pdfPage,
                incrementPagesRead = incrementPagesRead,
                preferredViewMode = preferredViewMode,
                lastZoomScale = lastZoomScale,
                activeEditionId = activeEditionId,
                nowMs = nowMs
            )
        }
    }

    suspend fun toggleBookPageBookmark(
        bookId: String,
        printedPage: Int,
        bookTitleBn: String,
        chapterTitleBn: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        bookReadingStateMutex.withLock {
            dao.toggleBookPageBookmarkTransaction(
                bookId = bookId,
                printedPage = printedPage,
                bookTitleBn = bookTitleBn,
                chapterTitleBn = chapterTitleBn,
                nowMs = nowMs
            )
        }
    }

    suspend fun saveBookNote(
        id: Int = 0,
        bookId: String,
        chapterNumber: Int,
        lessonId: String,
        printedPage: Int,
        titleBn: String,
        contentBn: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        // BUG-91 FIX: Preserve original createdAt timestamp when editing an existing note (id > 0)
        val existingCreatedAt = if (id > 0) dao.getBookNoteById(id)?.createdAt else null
        dao.upsertBookNote(
            BookNoteEntity(
                id = id,
                bookId = bookId,
                chapterNumber = chapterNumber,
                lessonId = lessonId,
                printedPage = printedPage,
                titleBn = titleBn,
                contentBn = contentBn,
                createdAt = existingCreatedAt ?: nowMs,
                updatedAt = nowMs
            )
        )
    }

    suspend fun deleteBookNote(id: Int) {
        dao.deleteBookNoteById(id)
    }

    suspend fun recordBookQuestionMistake(
        questionId: String,
        bookId: String,
        chapterNumber: Int,
        questionPromptBn: String,
        wrongAnswerBn: String,
        correctAnswerBn: String,
        explanationBn: String,
        sourceProvenance: String,
        chapterTitleBn: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        mistakeResolutionMutex.withLock {
            dao.recordBookQuestionMistakeTransaction(
                questionId = questionId,
                bookId = bookId,
                chapterNumber = chapterNumber,
                questionPromptBn = questionPromptBn,
                wrongAnswerBn = wrongAnswerBn,
                correctAnswerBn = correctAnswerBn,
                explanationBn = explanationBn,
                sourceProvenance = sourceProvenance,
                chapterTitleBn = chapterTitleBn,
                nowMs = nowMs
            )
        }
    }

    suspend fun markBookMistakeResolved(
        questionId: String,
        resolved: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ) {
        mistakeResolutionMutex.withLock {
            dao.markBookMistakeResolvedTransaction(
                questionId = questionId,
                resolved = resolved,
                nowMs = nowMs
            )
        }
    }

    suspend fun deleteBookMistake(questionId: String) {
        mistakeResolutionMutex.withLock {
            dao.deleteBookMistakeTransaction(questionId)
        }
    }

    suspend fun scheduleSpacedRevisionItem(
        itemId: String,
        itemType: String,
        bookId: String,
        chapterNumber: Int,
        titleBn: String,
        subtitleBn: String,
        resetToFirstStage: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        spacedRevisionMutex.withLock {
            dao.scheduleSpacedRevisionItemTransaction(
                itemId = itemId,
                itemType = itemType,
                bookId = bookId,
                chapterNumber = chapterNumber,
                titleBn = titleBn,
                subtitleBn = subtitleBn,
                resetToFirstStage = resetToFirstStage,
                nowMs = nowMs
            )
        }
    }

    suspend fun advanceSpacedRevisionItem(
        itemId: String,
        answeredCorrectly: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        spacedRevisionMutex.withLock {
            dao.advanceSpacedRevisionItemTransaction(
                itemId = itemId,
                answeredCorrectly = answeredCorrectly,
                nowMs = nowMs
            )
        }
    }

    // ==========================================
    // BCS PREPARATION PERSISTENCE (Room v6 / v8)
    // ==========================================
    suspend fun getBcsUserProfile(profileId: String = "active_profile"): com.example.data.model.BcsUserProfileEntity? {
        return dao.getBcsUserProfile(profileId)
    }

    suspend fun saveBcsUserProfile(profile: com.example.data.model.BcsUserProfileEntity) {
        bcsProfileMutex.withLock {
            dao.saveBcsUserProfileTransaction(profile)
        }
    }

    suspend fun switchBcsExamProfile(
        examProfileId: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        bcsProfileMutex.withLock {
            dao.switchBcsActiveProfileTransaction(examProfileId, nowMs)
        }
    }

    suspend fun recordBcsTopicProgress(
        topicId: String,
        subjectTrack: String,
        isGuideCompleted: Boolean,
        miniCheckPassed: Boolean,
        additionalTimeSeconds: Int = 30,
        questionsAttemptedDelta: Int = 0,
        questionsCorrectDelta: Int = 0,
        examProfileId: String = "BCS_50TH_PRELIM_2025",
        nowMs: Long = System.currentTimeMillis()
    ) {
        dao.recordBcsTopicProgressTransaction(
            topicId = topicId,
            subjectTrack = subjectTrack,
            isGuideCompleted = isGuideCompleted,
            miniCheckPassed = miniCheckPassed,
            additionalTimeSeconds = additionalTimeSeconds,
            questionsAttemptedDelta = questionsAttemptedDelta,
            questionsCorrectDelta = questionsCorrectDelta,
            examProfileId = examProfileId,
            nowMs = nowMs
        )
    }

    internal fun extractCanonicalBcsQuestionId(questionId: String): String {
        return Companion.extractCanonicalBcsQuestionId(questionId)
    }

    suspend fun recordBcsMistake(
        questionId: String,
        subjectTrack: String,
        topicId: String,
        questionPromptBn: String,
        wrongAnswerBn: String,
        correctAnswerBn: String,
        explanationBn: String,
        shortcutTipBn: String = "",
        provenanceBadgeBn: String = "",
        examProfileId: String = "BCS_50TH_PRELIM_2025",
        nowMs: Long = System.currentTimeMillis()
    ) {
        mistakeResolutionMutex.withLock {
            dao.recordBcsMistakeTransaction(
                questionId = questionId,
                subjectTrack = subjectTrack,
                topicId = topicId,
                questionPromptBn = questionPromptBn,
                wrongAnswerBn = wrongAnswerBn,
                correctAnswerBn = correctAnswerBn,
                explanationBn = explanationBn,
                shortcutTipBn = shortcutTipBn,
                provenanceBadgeBn = provenanceBadgeBn,
                examProfileId = examProfileId,
                nowMs = nowMs
            )
        }
    }

    suspend fun markBcsMistakeResolved(
        questionId: String,
        nowMs: Long = System.currentTimeMillis(),
        examProfileId: String = ""
    ) {
        mistakeResolutionMutex.withLock {
            dao.markBcsMistakeResolvedTransaction(
                questionId = questionId,
                nowMs = nowMs,
                examProfileId = examProfileId
            )
        }
    }

    suspend fun deleteBcsMistake(questionId: String, examProfileId: String = "") {
        mistakeResolutionMutex.withLock {
            dao.deleteBcsMistakeTransaction(
                questionId = questionId,
                examProfileId = examProfileId
            )
        }
    }

    suspend fun recordBcsStudyGoalDelta(
        examProfileId: String,
        lessonsDelta: Int = 0,
        questionsDelta: Int = 0,
        revisionsDelta: Int = 0,
        studyTimeMinutesDelta: Int = 0,
        mockExamsDelta: Int = 0,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val safeProfile = examProfileId.ifBlank { "BCS_50TH_PRELIM_2025" }
        val dateKey = todayDateKey(nowMs)
        val goalKey = "${safeProfile}_$dateKey"
        bcsStudyGoalMutex.withLock {
            dao.applyBcsStudyGoalDeltaTransaction(
                goalKey = goalKey,
                examProfileId = safeProfile,
                dateKey = dateKey,
                lessonsDelta = lessonsDelta,
                questionsDelta = questionsDelta,
                revisionsDelta = revisionsDelta,
                studyTimeMinutesDelta = studyTimeMinutesDelta,
                mockExamsDelta = mockExamsDelta,
                nowMs = nowMs
            )
        }
    }

    // BCS Goal Credit Ledger Query Helpers (Room v11 - BCS-GC-02)
    suspend fun getBcsGoalCreditRecordByAttemptId(attemptId: String): BcsGoalCreditRecordEntity? {
        return dao.getBcsGoalCreditRecordByAttemptId(attemptId)
    }

    suspend fun getPendingBcsGoalCreditRecords(): List<BcsGoalCreditRecordEntity> {
        return dao.getPendingBcsGoalCreditRecords()
    }

    /**
     * BCS-GC-02: Authoritative Room-ledger goal-credit API.
     *
     * Delegates exclusively to [MathDao.applyBcsCompletionGoalCreditIdempotently] using only
     * [attemptId] and [creditedAtMs]. Persisted PENDING ledger fields are the sole authority for
     * profile, date, and delta values. Includes post-fault Room ledger verification so an exception
     * raised after a committed PENDING -> CREDITED transition resolves as [BcsGoalCreditLedgerTxnResult.AlreadyCredited]
     * without ever re-applying a goal increment.
     */
    suspend fun applyBcsCompletionGoalCreditFromLedger(
        attemptId: String,
        creditedAtMs: Long = System.currentTimeMillis()
    ): BcsGoalCreditLedgerTxnResult {
        return bcsStudyGoalMutex.withLock {
            applyBcsCompletionGoalCreditFromLedgerLocked(
                attemptId = attemptId,
                creditedAtMs = creditedAtMs,
                onMutationEntered = null
            )
        }
    }

    /**
     * BCS-GC-02 (Stage 4B1): Reconciles a caller-verified legacy SharedPreferences receipt by
     * transitioning an existing PENDING Room ledger row to CREDITED without mutating
     * bcs_study_goals. Serialized under [bcsStudyGoalMutex]; never fabricates missing rows or
     * writes SharedPreferences.
     */
    suspend fun markPendingBcsGoalCreditCreditedWithoutGoalMutation(
        attemptId: String,
        creditedAtMs: Long = System.currentTimeMillis()
    ): Boolean {
        return bcsStudyGoalMutex.withLock {
            dao.markPendingBcsGoalCreditCreditedWithoutGoalMutation(
                attemptId = attemptId,
                creditedAtMs = creditedAtMs
            )
        }
    }

    /**
     * BCS-GC-02 (Stage 4B1): Deletes only a stale PENDING Room ledger record for [attemptId],
     * serialized under [bcsStudyGoalMutex]. Never deletes CREDITED records, exam attempts, or
     * bcs_study_goals.
     */
    suspend fun deletePendingBcsGoalCreditRecordByAttemptId(
        attemptId: String
    ): Int {
        val cleanAttemptId = attemptId.trim()
        if (cleanAttemptId.isEmpty()) {
            return 0
        }
        return bcsStudyGoalMutex.withLock {
            dao.deletePendingBcsGoalCreditRecordByAttemptId(cleanAttemptId)
        }
    }

    private suspend fun applyBcsCompletionGoalCreditFromLedgerLocked(
        attemptId: String,
        creditedAtMs: Long,
        onMutationEntered: (() -> Unit)?
    ): BcsGoalCreditLedgerTxnResult {
        val cleanAttemptId = attemptId.trim()
        return try {
            bcsGoalCreditFaultInjector?.invoke(BcsGoalCreditFaultStage.BEFORE_DB_MUTATION)
            onMutationEntered?.invoke()
            val result = dao.applyBcsCompletionGoalCreditIdempotently(
                attemptId = attemptId,
                creditedAtMs = creditedAtMs
            )
            if (result is BcsGoalCreditLedgerTxnResult.Applied) {
                bcsGoalCreditFaultInjector?.invoke(BcsGoalCreditFaultStage.AFTER_DB_COMMIT)
            }
            result
        } catch (ce: CancellationException) {
            throw ce
        } catch (originalFailure: Throwable) {
            if (cleanAttemptId.isEmpty()) {
                throw originalFailure
            }
            val verified = try {
                dao.getBcsGoalCreditRecordByAttemptId(cleanAttemptId)
            } catch (verificationCe: CancellationException) {
                throw verificationCe
            } catch (verificationFailure: Throwable) {
                originalFailure.addSuppressed(verificationFailure)
                throw originalFailure
            }
            if (verified != null && verified.status == BcsGoalCreditRecordEntity.STATUS_CREDITED) {
                BcsGoalCreditLedgerTxnResult.AlreadyCredited(record = verified)
            } else {
                throw originalFailure
            }
        }
    }

    /**
     * Compatibility adapter for pre-Stage-4 callers (e.g., MathViewModel).
     *
     * Caller-supplied delta/profile/date fields are never used to authorize or compute a goal
     * mutation. All mutations route strictly through the persisted Room PENDING ledger transaction
     * keyed by [delta.attemptId].
     */
    suspend fun applyBcsCompletionGoalCredit(
        delta: BcsGoalCreditDelta,
        nowMs: Long = System.currentTimeMillis(),
        onMutationEntered: (() -> Unit)? = null
    ): BcsGoalCreditApplyResult {
        var enteredDbMutation = false
        return try {
            bcsStudyGoalMutex.withLock {
                when (
                    val ledgerResult = applyBcsCompletionGoalCreditFromLedgerLocked(
                        attemptId = delta.attemptId,
                        creditedAtMs = nowMs,
                        onMutationEntered = {
                            enteredDbMutation = true
                            onMutationEntered?.invoke()
                        }
                    )
                ) {
                    is BcsGoalCreditLedgerTxnResult.Applied -> {
                        BcsGoalCreditApplyResult.Committed(ledgerResult.updatedGoal)
                    }
                    is BcsGoalCreditLedgerTxnResult.AlreadyCredited -> {
                        val goalKey = "${ledgerResult.record.examProfileId.trim()}_${ledgerResult.record.targetDateKey.trim()}"
                        val existingGoal = dao.getBcsStudyGoalByKey(goalKey)
                        if (existingGoal != null) {
                            BcsGoalCreditApplyResult.Committed(existingGoal)
                        } else {
                            BcsGoalCreditApplyResult.AmbiguousOutcome(
                                IllegalStateException(
                                    "Ledger record for attempt '${ledgerResult.record.attemptId}' is CREDITED but matching goal '$goalKey' was not found"
                                )
                            )
                        }
                    }
                    is BcsGoalCreditLedgerTxnResult.NoPendingRecord -> {
                        BcsGoalCreditApplyResult.FailedBeforeMutation(
                            IllegalStateException(
                                "No PENDING Room ledger record exists for attempt '${ledgerResult.attemptId}'"
                            )
                        )
                    }
                    is BcsGoalCreditLedgerTxnResult.InvalidLedgerState -> {
                        BcsGoalCreditApplyResult.FailedBeforeMutation(
                            IllegalStateException(
                                "Invalid Room ledger state for attempt '${ledgerResult.attemptId}' (status='${ledgerResult.status}'): ${ledgerResult.reason}"
                            )
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (!enteredDbMutation) {
                BcsGoalCreditApplyResult.FailedBeforeMutation(t)
            } else {
                BcsGoalCreditApplyResult.AmbiguousOutcome(t)
            }
        }
    }

    // ==========================================
    // ECOSYSTEM UPGRADE PERSISTENCE (Room v7)
    // ==========================================
    suspend fun recordUnifiedMistake(
        mistakeKey: String,
        sourceModule: String,
        subjectId: String,
        curriculumTrack: String = "NCTB",
        questionPromptBn: String,
        userAnswerBn: String,
        correctAnswerBn: String,
        diagnosticExplanationBn: String,
        errorType: String = "CONCEPTUAL",
        nowMs: Long = System.currentTimeMillis()
    ) {
        mistakeResolutionMutex.withLock {
            dao.recordUnifiedMistakeTransaction(
                mistakeKey = mistakeKey,
                sourceModule = sourceModule,
                subjectId = subjectId,
                curriculumTrack = curriculumTrack,
                questionPromptBn = questionPromptBn,
                userAnswerBn = userAnswerBn,
                correctAnswerBn = correctAnswerBn,
                diagnosticExplanationBn = diagnosticExplanationBn,
                errorType = errorType,
                nowMs = nowMs
            )
        }
    }

    suspend fun resolveUnifiedMistake(
        mistakeKey: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        mistakeResolutionMutex.withLock {
            dao.resolveUnifiedMistakeTransaction(mistakeKey, nowMs)
        }
    }

    suspend fun unresolveUnifiedMistake(
        mistakeKey: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        mistakeResolutionMutex.withLock {
            dao.unresolveUnifiedMistakeTransaction(mistakeKey, nowMs)
        }
    }

    suspend fun deleteUnifiedMistake(mistakeKey: String) {
        mistakeResolutionMutex.withLock {
            dao.deleteUnifiedMistakeTransaction(mistakeKey)
        }
    }

    suspend fun recordFormulaMastery(
        formulaId: String,
        subjectId: String,
        masteryLevel: String = "MASTERED",
        nowMs: Long = System.currentTimeMillis()
    ) {
        formulaMasteryMutex.withLock {
            dao.recordFormulaMasteryTransaction(
                formulaId = formulaId,
                subjectId = subjectId,
                masteryLevel = masteryLevel,
                nowMs = nowMs
            )
        }
    }
}

data class TopicExamStat(
    val topicId: String,
    val topicTitleBn: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val timeSpentSeconds: Int
)

data class BcsTopicExamUpdate(
    val topicId: String,
    val subjectTrack: String = "MATH_REASONING",
    val isGuideCompleted: Boolean = false,
    val miniCheckPassed: Boolean,
    val additionalTimeSeconds: Int,
    val questionsAttemptedDelta: Int,
    val questionsCorrectDelta: Int,
    val examProfileId: String
)

data class ExamQuestionMistakeOutcome(
    val unifiedMistakeKey: String,
    val sourceModule: String,
    val subjectId: String,
    val curriculumTrack: String,
    val questionPromptBn: String,
    val userAnswerBn: String,
    val correctAnswerBn: String,
    val diagnosticExplanationBn: String,
    val isCorrect: Boolean,
    val shouldRecordMistake: Boolean,
    val isBcsSession: Boolean,
    val bcsQuestionId: String,
    val bcsTopicId: String,
    val examProfileId: String
)
