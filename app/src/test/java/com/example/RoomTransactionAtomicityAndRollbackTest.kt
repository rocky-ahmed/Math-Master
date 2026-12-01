package com.example

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MathDao
import com.example.data.db.MathDatabase
import com.example.data.model.BcsGoalCreditRecordEntity
import com.example.data.model.DailyStudyActivityEntity
import com.example.data.model.ExamAttemptEntity
import com.example.data.model.StudyTimerFlushOperation
import com.example.data.model.StudyTimerFlushReceiptEntity
import com.example.data.model.UnifiedMistakeEntity
import com.example.data.repository.BcsTopicExamUpdate
import com.example.data.repository.ExamQuestionMistakeOutcome
import com.example.data.repository.MathRepository
import com.example.data.repository.TopicExamStat
import com.example.math.BcsGoalCreditLedgerTxnResult
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-xhdpi")
class RoomTransactionAtomicityAndRollbackTest {

    private lateinit var app: Application
    private val openDatabases = mutableListOf<MathDatabase>()
    private val createdTempDbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        openDatabases.clear()
        createdTempDbNames.clear()
    }

    @After
    fun tearDown() {
        openDatabases.forEach { db ->
            runCatching {
                if (db.isOpen) {
                    db.close()
                }
            }
        }
        openDatabases.clear()
        createdTempDbNames.forEach { dbName ->
            app.deleteDatabase(dbName)
        }
        createdTempDbNames.clear()
    }

    private fun registerTempDb(dbName: String): String {
        app.deleteDatabase(dbName)
        createdTempDbNames.add(dbName)
        return dbName
    }

    private fun openRoomV11(dbName: String): MathDatabase {
        val db = Room.databaseBuilder(app, MathDatabase::class.java, dbName)
            .addMigrations(
                MathDatabase.MIGRATION_1_2,
                MathDatabase.MIGRATION_2_3,
                MathDatabase.MIGRATION_3_4,
                MathDatabase.MIGRATION_4_5,
                MathDatabase.MIGRATION_5_6,
                MathDatabase.MIGRATION_6_7,
                MathDatabase.MIGRATION_7_8,
                MathDatabase.MIGRATION_8_9,
                MathDatabase.MIGRATION_9_10,
                MathDatabase.MIGRATION_10_11
            )
            .allowMainThreadQueries()
            .build()
        openDatabases.add(db)
        return db
    }

    private fun assertSqliteIntegrityClean(sqlite: SupportSQLiteDatabase) {
        sqlite.query("PRAGMA integrity_check").use { cursor ->
            assertTrue("PRAGMA integrity_check must return a row", cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
            assertFalse("PRAGMA integrity_check should return only one row when ok", cursor.moveToNext())
        }
        sqlite.query("PRAGMA foreign_key_check").use { cursor ->
            assertEquals("PRAGMA foreign_key_check must return 0 violations", 0, cursor.count)
        }
    }

    private fun sampleCompletedAttempt(
        attemptId: String,
        examTitleBn: String = "৫০তম বিসিএস মক টেস্ট",
        examType: String = "BCS_PRELIMINARY_MOCK",
        selectedTopicsCsv: String = "arithmetic",
        correctCount: Int = 7,
        wrongCount: Int = 3,
        elapsedSeconds: Int = 180,
        completedAt: Long = 1_763_800_000_000L,
        examProfileId: String = "BCS_50TH_PRELIM_2025"
    ): ExamAttemptEntity = ExamAttemptEntity(
        attemptId = attemptId,
        examTitleBn = examTitleBn,
        examType = examType,
        selectedTopicsCsv = selectedTopicsCsv,
        difficulty = "medium",
        questionType = "mcq",
        totalQuestions = correctCount + wrongCount,
        durationLimitSeconds = 600,
        marksPerCorrect = 1.0,
        negativeMarksPerWrong = 0.5,
        status = "COMPLETED",
        currentQuestionIndex = 0,
        elapsedSeconds = elapsedSeconds,
        remainingSeconds = 0,
        questionsJson = "[]",
        answersJson = "{}",
        markedForReviewCsv = "",
        visitedIndicesCsv = "0",
        questionTimeSecondsJson = "{}",
        correctCount = correctCount,
        wrongCount = wrongCount,
        unansweredCount = 0,
        earnedMarks = correctCount.toDouble(),
        negativeMarksDeducted = wrongCount * 0.5,
        finalScore = correctCount - (wrongCount * 0.5),
        percentage = 70.0,
        accuracyPercent = 70.0,
        startedAt = completedAt - (elapsedSeconds * 1000L),
        updatedAt = completedAt,
        completedAt = completedAt,
        examProfileId = examProfileId
    )

    private fun samplePendingLedger(
        attemptId: String,
        targetDateKey: String,
        examProfileId: String = "BCS_50TH_PRELIM_2025",
        questionsDelta: Int = 10,
        studyTimeMinutesDelta: Int = 3,
        mockExamsDelta: Int = 1,
        createdAtMs: Long = 1_763_800_000_000L
    ): BcsGoalCreditRecordEntity = BcsGoalCreditRecordEntity(
        attemptId = attemptId,
        examProfileId = examProfileId,
        targetDateKey = targetDateKey,
        questionsDelta = questionsDelta,
        studyTimeMinutesDelta = studyTimeMinutesDelta,
        mockExamsDelta = mockExamsDelta,
        revisionsDelta = 0,
        status = BcsGoalCreditRecordEntity.STATUS_PENDING,
        createdAtMs = createdAtMs,
        creditedAtMs = null
    )

    private suspend fun withAbortTriggers(
        sqlite: SupportSQLiteDatabase,
        triggers: List<Pair<String, String>>,
        block: suspend () -> Unit
    ) {
        triggers.forEach { (_, createSql) ->
            sqlite.execSQL(createSql)
        }
        try {
            block()
        } finally {
            triggers.forEach { (triggerName, _) ->
                sqlite.execSQL("DROP TRIGGER IF EXISTS $triggerName")
            }
        }
    }

    // =========================================================================
    // TEST 1: deleteExamAttemptSafely mid-transaction failure & retry
    // =========================================================================
    @Test
    fun deleteExamAttemptSafely_midTransactionFailure_rollsBackAttemptLedgerScoreHistoryAndDailyStudy_thenSucceedsOnRetry() = runBlocking {
        val dbName = registerTempDb("c03_02_test1_delete_exam.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)

        val baseTs = 1_763_800_000_000L
        val dateKey = MathRepository.todayDateKey(baseTs)

        val pendingAttemptId = "exam_del_pending_001"
        val creditedAttemptId = "exam_del_credited_002"

        repository.finalizeExamAttempt(
            completedAttempt = sampleCompletedAttempt(
                attemptId = pendingAttemptId,
                examTitleBn = "পাটিগণিত মক টেস্ট ১",
                selectedTopicsCsv = "arithmetic",
                correctCount = 7,
                wrongCount = 3,
                elapsedSeconds = 180,
                completedAt = baseTs
            ),
            perTopicStats = listOf(TopicExamStat("arithmetic", "পাটিগণিত", 10, 7, 3, 0, 180)),
            bcsTopicUpdates = emptyList(),
            questionMistakeOutcomes = emptyList(),
            pendingBcsGoalCredit = samplePendingLedger(
                attemptId = pendingAttemptId,
                targetDateKey = dateKey,
                questionsDelta = 10,
                studyTimeMinutesDelta = 3,
                mockExamsDelta = 1,
                createdAtMs = baseTs
            )
        )

        val secondTs = baseTs + 20_000L
        val secondDateKey = MathRepository.todayDateKey(secondTs)
        assertEquals("Both attempts should share the same local dateKey for aggregated rollback verification", dateKey, secondDateKey)

        repository.finalizeExamAttempt(
            completedAttempt = sampleCompletedAttempt(
                attemptId = creditedAttemptId,
                examTitleBn = "বীজগণিত মক টেস্ট ২",
                selectedTopicsCsv = "algebra",
                correctCount = 4,
                wrongCount = 1,
                elapsedSeconds = 120,
                completedAt = secondTs
            ),
            perTopicStats = listOf(TopicExamStat("algebra", "বীজগণিত", 5, 4, 1, 0, 120)),
            bcsTopicUpdates = emptyList(),
            questionMistakeOutcomes = emptyList(),
            pendingBcsGoalCredit = samplePendingLedger(
                attemptId = creditedAttemptId,
                targetDateKey = dateKey,
                questionsDelta = 5,
                studyTimeMinutesDelta = 2,
                mockExamsDelta = 1,
                createdAtMs = secondTs
            )
        )
        val creditResult = repository.applyBcsCompletionGoalCreditFromLedger(creditedAttemptId, secondTs + 1000L)
        assertTrue(creditResult is BcsGoalCreditLedgerTxnResult.Applied)

        // Pre-abort invariants
        assertEquals(2, dao.getAllExamAttempts().first().size)
        assertEquals(2, dao.getAllQuizScores().first().size)
        assertEquals(2, dao.getAllPracticeHistory().first().size)
        assertEquals(BcsGoalCreditRecordEntity.STATUS_PENDING, dao.getBcsGoalCreditRecordByAttemptId(pendingAttemptId)?.status)
        assertEquals(BcsGoalCreditRecordEntity.STATUS_CREDITED, dao.getBcsGoalCreditRecordByAttemptId(creditedAttemptId)?.status)
        val dailyBefore = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(15, dailyBefore.questionsAttempted)
        assertEquals(11, dailyBefore.correctCount)
        assertEquals(4, dailyBefore.wrongCount)
        assertEquals(300, dailyBefore.studyTimeSeconds)
        assertEquals(2, dailyBefore.examsCompleted)

        // Inject failure on final write inside deleteExamAttemptSafely (upsertDailyStudyActivity -> INSERT OR REPLACE)
        val sqlite = db.openHelper.writableDatabase
        var aborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_daily_study_insert_during_delete" to """
                    CREATE TEMP TRIGGER fail_daily_study_insert_during_delete
                    BEFORE INSERT ON daily_study_activity
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected failure on daily_study_activity inside deleteExamAttemptSafely');
                    END;
                """.trimIndent(),
                "fail_daily_study_update_during_delete" to """
                    CREATE TEMP TRIGGER fail_daily_study_update_during_delete
                    BEFORE UPDATE ON daily_study_activity
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected failure on daily_study_activity update inside deleteExamAttemptSafely');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.deleteExamAttempt(pendingAttemptId)
                fail("Expected SQLiteConstraintException from injected trigger")
            } catch (ex: SQLiteConstraintException) {
                aborted = ex.message?.contains("Injected failure on daily_study_activity") == true
            }
        }
        assertTrue("Trigger abort must surface SQLiteConstraintException", aborted)

        // Verify ALL FIVE affected tables rolled back cleanly
        assertNotNull("Attempt row must be restored by rollback", dao.getExamAttemptById(pendingAttemptId))
        assertEquals(2, dao.getAllExamAttempts().first().size)
        val ledgerAfterAbort = dao.getBcsGoalCreditRecordByAttemptId(pendingAttemptId)
        assertNotNull("PENDING ledger row must be restored by rollback", ledgerAfterAbort)
        assertEquals(BcsGoalCreditRecordEntity.STATUS_PENDING, ledgerAfterAbort!!.status)
        assertEquals("quiz_scores delete must roll back", 2, dao.getAllQuizScores().first().size)
        assertEquals("practice_history delete must roll back", 2, dao.getAllPracticeHistory().first().size)
        val dailyAfterAbort = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(15, dailyAfterAbort.questionsAttempted)
        assertEquals(11, dailyAfterAbort.correctCount)
        assertEquals(4, dailyAfterAbort.wrongCount)
        assertEquals(300, dailyAfterAbort.studyTimeSeconds)
        assertEquals(2, dailyAfterAbort.examsCompleted)

        // Retry deletion of PENDING attempt without triggers -> succeeds atomically
        repository.deleteExamAttempt(pendingAttemptId)

        assertNull("PENDING attempt must be deleted on retry", dao.getExamAttemptById(pendingAttemptId))
        assertNull("PENDING ledger row must be deleted on retry", dao.getBcsGoalCreditRecordByAttemptId(pendingAttemptId))
        val remainingAttempts = dao.getAllExamAttempts().first()
        assertEquals(1, remainingAttempts.size)
        assertEquals(creditedAttemptId, remainingAttempts.first().attemptId)
        val remainingScores = dao.getAllQuizScores().first()
        assertEquals(1, remainingScores.size)
        assertEquals("algebra", remainingScores.first().topic)
        val remainingHistory = dao.getAllPracticeHistory().first()
        assertEquals(1, remainingHistory.size)
        assertEquals("algebra", remainingHistory.first().topicId)

        val dailyAfterPendingDelete = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(5, dailyAfterPendingDelete.questionsAttempted)
        assertEquals(4, dailyAfterPendingDelete.correctCount)
        assertEquals(1, dailyAfterPendingDelete.wrongCount)
        assertEquals(120, dailyAfterPendingDelete.studyTimeSeconds)
        assertEquals(1, dailyAfterPendingDelete.examsCompleted)

        // Deleting an attempt whose ledger is CREDITED deletes attempt/score/history/daily-study while preserving CREDITED ledger
        repository.deleteExamAttempt(creditedAttemptId)
        assertNull(dao.getExamAttemptById(creditedAttemptId))
        assertEquals(0, dao.getAllQuizScores().first().size)
        assertEquals(0, dao.getAllPracticeHistory().first().size)
        val preservedCreditedLedger = dao.getBcsGoalCreditRecordByAttemptId(creditedAttemptId)
        assertNotNull("CREDITED ledger row must remain preserved", preservedCreditedLedger)
        assertEquals(BcsGoalCreditRecordEntity.STATUS_CREDITED, preservedCreditedLedger!!.status)
        val dailyAfterAllDeletes = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(0, dailyAfterAllDeletes.questionsAttempted)
        assertEquals(0, dailyAfterAllDeletes.correctCount)
        assertEquals(0, dailyAfterAllDeletes.wrongCount)
        assertEquals(0, dailyAfterAllDeletes.studyTimeSeconds)
        assertEquals(0, dailyAfterAllDeletes.examsCompleted)

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 2: applyStudyTimerFlushIdempotently SQLite trigger abort & retry
    // =========================================================================
    @Test
    fun applyStudyTimerFlushIdempotently_sqliteTriggerAbortOnReceiptInsert_rollsBackDailyStudy_thenCommitsOnceOnRetry() = runBlocking {
        val dbName = registerTempDb("c03_02_test2_study_timer_abort.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)

        val dateKey = "2026-11-30"
        val baselineTs = 1_764_490_000_000L
        dao.upsertDailyStudyActivity(
            DailyStudyActivityEntity(
                dateKey = dateKey,
                questionsAttempted = 12,
                correctCount = 10,
                wrongCount = 2,
                studyTimeSeconds = 120,
                examsCompleted = 1,
                practiceSessionsCompleted = 1,
                dailyTargetQuestions = 25,
                dailyTargetMinutes = 20,
                updatedAt = baselineTs
            )
        )

        val op = StudyTimerFlushOperation(
            operationId = "study_op_trigger_abort_001",
            studyDateKey = dateKey,
            pendingSeconds = 45,
            sessionId = "timer_session_1",
            completedSessionsDelta = 1,
            createdAtEpochMs = baselineTs + 10_000L
        )

        // 1. SQLite trigger abort on study_timer_flush_receipts AFTER daily_study_activity upsert
        val sqlite = db.openHelper.writableDatabase
        var triggerAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_study_timer_receipt_insert" to """
                    CREATE TEMP TRIGGER fail_study_timer_receipt_insert
                    BEFORE INSERT ON study_timer_flush_receipts
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected receipt insert failure');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.applyStudyTimerFlushOperation(op, timestampMs = baselineTs + 20_000L)
                fail("Expected SQLiteConstraintException from receipt insert trigger")
            } catch (ex: SQLiteConstraintException) {
                triggerAborted = ex.message?.contains("Injected receipt insert failure") == true
            }
        }
        assertTrue("Trigger abort must fire on study_timer_flush_receipts", triggerAborted)

        val afterTriggerAbortDay = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals("daily_study_activity studyTimeSeconds must roll back", 120, afterTriggerAbortDay.studyTimeSeconds)
        assertEquals("daily_study_activity practiceSessionsCompleted must roll back", 1, afterTriggerAbortDay.practiceSessionsCompleted)
        assertNull("No receipt row may exist after rolled-back flush", dao.getStudyTimerFlushReceiptById(op.operationId))

        // 2. Also verify production fault-hook rollback (FAIL_INSIDE_TRANSACTION_AFTER_UPSERT)
        val builtInFaultOp = op.copy(operationId = "study_op_builtin_fault_002")
        repository.studyFlushFaultInjector = { MathRepository.StudyFlushFaultPoint.FAIL_INSIDE_TRANSACTION_AFTER_UPSERT }
        var faultHookThrown = false
        try {
            repository.applyStudyTimerFlushOperation(builtInFaultOp, timestampMs = baselineTs + 25_000L)
            fail("Expected IllegalStateException from built-in studyFlushFaultInjector")
        } catch (ex: IllegalStateException) {
            faultHookThrown = ex.message?.contains("Injected Room failure after daily_study_activity upsert") == true
        } finally {
            repository.studyFlushFaultInjector = null
        }
        assertTrue(faultHookThrown)
        assertEquals(120, dao.getDailyStudyActivityByDate(dateKey)!!.studyTimeSeconds)
        assertEquals(1, dao.getDailyStudyActivityByDate(dateKey)!!.practiceSessionsCompleted)
        assertNull(dao.getStudyTimerFlushReceiptById(builtInFaultOp.operationId))

        // 3. Retry original operation cleanly -> commits once
        val appliedFirstRetry = repository.applyStudyTimerFlushOperation(op, timestampMs = baselineTs + 30_000L)
        assertTrue("Retry after rollback must apply cleanly and return true", appliedFirstRetry)

        val afterCommitDay = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(165, afterCommitDay.studyTimeSeconds)
        assertEquals(2, afterCommitDay.practiceSessionsCompleted)
        assertEquals(25, afterCommitDay.dailyTargetQuestions)
        assertEquals(20, afterCommitDay.dailyTargetMinutes)
        val receipt = dao.getStudyTimerFlushReceiptById(op.operationId)
        assertNotNull(receipt)
        assertEquals(45, receipt!!.pendingSeconds)
        assertEquals(1, receipt.completedSessionsDelta)

        // 4. Replaying same operationId is an idempotent no-op
        val replayed = repository.applyStudyTimerFlushOperation(op, timestampMs = baselineTs + 40_000L)
        assertFalse("Duplicate replay of same operationId must return false", replayed)
        val afterReplayDay = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(165, afterReplayDay.studyTimeSeconds)
        assertEquals(2, afterReplayDay.practiceSessionsCompleted)
        assertEquals(1, dao.getAllStudyTimerFlushReceipts().size)

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 3: Concurrent same-operationId Study Timer flush at Repo & DAO
    // =========================================================================
    @Test
    fun applyStudyTimerFlushIdempotently_concurrentSameOperationIdAtDaoAndRepo_neverDoubleCounts() = runBlocking {
        val dbName = registerTempDb("c03_02_test3_study_timer_concurrency.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)

        val dateKey = "2026-11-30"
        val baseTs = 1_764_491_000_000L

        // Part A: Concurrent repository callers sharing the same operationId
        val repoOpId = "study_op_concurrent_repo_001"
        val repoOp = StudyTimerFlushOperation(
            operationId = repoOpId,
            studyDateKey = dateKey,
            pendingSeconds = 60,
            sessionId = "conc_repo_sess",
            completedSessionsDelta = 2,
            createdAtEpochMs = baseTs
        )
        val workerCountA = 6
        val barrierA = CountDownLatch(1)
        val doneA = CountDownLatch(workerCountA)
        val poolA = Executors.newFixedThreadPool(workerCountA)
        val resultsA = CopyOnWriteArrayList<Boolean>()
        val errorsA = CopyOnWriteArrayList<Throwable>()

        repeat(workerCountA) { idx ->
            poolA.submit {
                try {
                    assertTrue(barrierA.await(5, TimeUnit.SECONDS))
                    val applied = runBlocking(Dispatchers.IO) {
                        repository.applyStudyTimerFlushOperation(repoOp, timestampMs = baseTs + idx)
                    }
                    resultsA.add(applied)
                } catch (t: Throwable) {
                    errorsA.add(t)
                } finally {
                    doneA.countDown()
                }
            }
        }
        barrierA.countDown()
        assertTrue("Repository concurrent workers timed out", doneA.await(15, TimeUnit.SECONDS))
        poolA.shutdownNow()

        assertTrue("Unexpected repository concurrency errors: $errorsA", errorsA.isEmpty())
        assertEquals(workerCountA, resultsA.size)
        assertEquals("Exactly 1 repo caller must apply", 1, resultsA.count { it })
        assertEquals("Remaining repo callers must return false", workerCountA - 1, resultsA.count { !it })

        val dayAfterA = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(60, dayAfterA.studyTimeSeconds)
        assertEquals(2, dayAfterA.practiceSessionsCompleted)

        // Part B: Competing Repo + direct DAO callers with the same operationId
        val mixedOpId = "study_op_concurrent_mixed_002"
        val mixedOp = StudyTimerFlushOperation(
            operationId = mixedOpId,
            studyDateKey = dateKey,
            pendingSeconds = 90,
            sessionId = "conc_mixed_sess",
            completedSessionsDelta = 1,
            createdAtEpochMs = baseTs + 5_000L
        )
        val workerCountB = 6
        val barrierB = CountDownLatch(1)
        val doneB = CountDownLatch(workerCountB)
        val poolB = Executors.newFixedThreadPool(workerCountB)
        val appliedResultsB = CopyOnWriteArrayList<Boolean>()
        val duplicateExceptionsB = CopyOnWriteArrayList<IllegalStateException>()
        val unexpectedErrorsB = CopyOnWriteArrayList<Throwable>()

        repeat(workerCountB) { idx ->
            poolB.submit {
                try {
                    assertTrue(barrierB.await(5, TimeUnit.SECONDS))
                    val applied = runBlocking(Dispatchers.IO) {
                        if (idx % 2 == 0) {
                            repository.applyStudyTimerFlushOperation(mixedOp, timestampMs = baseTs + 6_000L + idx)
                        } else {
                            dao.applyStudyTimerFlushIdempotently(
                                StudyTimerFlushReceiptEntity(
                                    operationId = mixedOp.operationId,
                                    studyDateKey = mixedOp.studyDateKey,
                                    pendingSeconds = mixedOp.pendingSeconds,
                                    sessionId = mixedOp.sessionId,
                                    completedSessionsDelta = mixedOp.completedSessionsDelta,
                                    createdAtEpochMs = mixedOp.createdAtEpochMs,
                                    appliedAtEpochMs = baseTs + 6_000L + idx
                                )
                            )
                        }
                    }
                    appliedResultsB.add(applied)
                } catch (ise: IllegalStateException) {
                    if (ise.message?.contains("Duplicate Study Timer flush receipt") == true) {
                        duplicateExceptionsB.add(ise)
                    } else {
                        unexpectedErrorsB.add(ise)
                    }
                } catch (t: Throwable) {
                    unexpectedErrorsB.add(t)
                } finally {
                    doneB.countDown()
                }
            }
        }
        barrierB.countDown()
        assertTrue("Mixed Repo/DAO concurrent workers timed out", doneB.await(15, TimeUnit.SECONDS))
        poolB.shutdownNow()

        assertTrue("Unexpected mixed concurrency errors: $unexpectedErrorsB", unexpectedErrorsB.isEmpty())
        assertEquals(workerCountB, appliedResultsB.size + duplicateExceptionsB.size)
        assertEquals("Exactly 1 competing caller must apply mixedOpId", 1, appliedResultsB.count { it })
        assertEquals(
            "All losing callers must return false or raise expected duplicate-receipt rollback error",
            workerCountB - 1,
            appliedResultsB.count { !it } + duplicateExceptionsB.size
        )

        val dayAfterB = dao.getDailyStudyActivityByDate(dateKey)!!
        assertEquals("Total studyTimeSeconds must reflect strictly one commit per operationId", 150, dayAfterB.studyTimeSeconds)
        assertEquals("Total practiceSessionsCompleted must reflect strictly one commit per operationId", 3, dayAfterB.practiceSessionsCompleted)

        val allReceipts = dao.getAllStudyTimerFlushReceipts()
        assertEquals(2, allReceipts.size)
        assertEquals(1, allReceipts.count { it.operationId == repoOpId })
        assertEquals(1, allReceipts.count { it.operationId == mixedOpId })

        assertSqliteIntegrityClean(db.openHelper.writableDatabase)
    }

    // =========================================================================
    // TEST 4: Book Mistake resolve & delete mid-transaction abort across 3 tables
    // =========================================================================
    @Test
    fun bookMistakeResolveAndDelete_midTransactionTriggerAbortOnUnifiedNotebook_rollsBackAllThreeTables() = runBlocking {
        val dbName = registerTempDb("c03_02_test4_book_mistake.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)

        val seededAt = 1_764_000_000_000L
        val rawId = "c8_q1"
        val mistakeId = "mistake_$rawId"
        val unifiedKey = "BOOK_$rawId"

        repository.recordBookQuestionMistake(
            questionId = mistakeId,
            bookId = "class_8",
            chapterNumber = 8,
            questionPromptBn = "চতুর্ভুজের চার কোণের সমষ্টি কত?",
            wrongAnswerBn = "১৮০°",
            correctAnswerBn = "৩৬০°",
            explanationBn = "যেকোনো চতুর্ভুজের চার কোণের সমষ্টি ৩৬০°।",
            sourceProvenance = "ORIGINAL_TEXTBOOK",
            chapterTitleBn = "অধ্যায় ৮: চতুর্ভুজ",
            nowMs = seededAt
        )

        val initialBook = dao.getBookMistakeById(mistakeId)!!
        val initialRev = dao.getBookSpacedRevisionById(mistakeId)!!
        val initialUnified = dao.getUnifiedMistakeByKey(unifiedKey)!!
        assertFalse(initialBook.isResolved)
        assertEquals(0, initialRev.intervalStage)
        assertFalse(initialUnified.resolved)

        val sqlite = db.openHelper.writableDatabase

        // Phase A: Abort on unified_mistake_notebook during resolve -> rolls back all 3 tables
        val resolveTime = seededAt + 50_000L
        var resolveAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_book_resolve_unified_insert" to """
                    CREATE TEMP TRIGGER fail_book_resolve_unified_insert
                    BEFORE INSERT ON unified_mistake_notebook
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected unified_mistake_notebook resolve abort');
                    END;
                """.trimIndent(),
                "fail_book_resolve_unified_update" to """
                    CREATE TEMP TRIGGER fail_book_resolve_unified_update
                    BEFORE UPDATE ON unified_mistake_notebook
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected unified_mistake_notebook resolve update abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.markBookMistakeResolved(mistakeId, resolved = true, nowMs = resolveTime)
                fail("Expected SQLiteConstraintException when unified_mistake_notebook upsert aborts")
            } catch (ex: SQLiteConstraintException) {
                resolveAborted = ex.message?.contains("Injected unified_mistake_notebook resolve") == true
            }
        }
        assertTrue(resolveAborted)

        val bookAfterResolveAbort = dao.getBookMistakeById(mistakeId)!!
        val revAfterResolveAbort = dao.getBookSpacedRevisionById(mistakeId)!!
        val unifiedAfterResolveAbort = dao.getUnifiedMistakeByKey(unifiedKey)!!
        assertFalse("book_mistakes.isResolved must roll back", bookAfterResolveAbort.isResolved)
        assertEquals("book_spaced_revision.intervalStage must roll back to 0", 0, revAfterResolveAbort.intervalStage)
        assertEquals(initialRev.nextReviewEpochMs, revAfterResolveAbort.nextReviewEpochMs)
        assertFalse("unified_mistake_notebook.resolved must roll back", unifiedAfterResolveAbort.resolved)

        // Retry resolve cleanly -> commits across all 3 tables
        repository.markBookMistakeResolved(mistakeId, resolved = true, nowMs = resolveTime)
        assertTrue(dao.getBookMistakeById(mistakeId)!!.isResolved)
        assertEquals(1, dao.getBookSpacedRevisionById(mistakeId)!!.intervalStage)
        assertEquals(MathRepository.nextSpacedReviewEpochMs(1, resolveTime), dao.getBookSpacedRevisionById(mistakeId)!!.nextReviewEpochMs)
        assertTrue(dao.getUnifiedMistakeByKey(unifiedKey)!!.resolved)

        // Repeated resolve when already resolved is an idempotent no-op (intervalStage stays 1)
        repository.markBookMistakeResolved(mistakeId, resolved = true, nowMs = resolveTime + 10_000L)
        assertEquals(1, dao.getBookSpacedRevisionById(mistakeId)!!.intervalStage)

        // Phase B: Abort on unified_mistake_notebook DELETE during deleteBookMistake -> rolls back all 3 tables
        var deleteAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_book_delete_unified" to """
                    CREATE TEMP TRIGGER fail_book_delete_unified
                    BEFORE DELETE ON unified_mistake_notebook
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected unified_mistake_notebook delete abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.deleteBookMistake(mistakeId)
                fail("Expected SQLiteConstraintException when unified_mistake_notebook delete aborts")
            } catch (ex: SQLiteConstraintException) {
                deleteAborted = ex.message?.contains("Injected unified_mistake_notebook delete abort") == true
            }
        }
        assertTrue(deleteAborted)

        assertNotNull("book_mistakes delete must roll back", dao.getBookMistakeById(mistakeId))
        assertNotNull("book_spaced_revision delete must roll back", dao.getBookSpacedRevisionById(mistakeId))
        assertNotNull("unified_mistake_notebook delete must roll back", dao.getUnifiedMistakeByKey(unifiedKey))

        // Retry delete cleanly -> all 3 tables remove their paired rows
        repository.deleteBookMistake(mistakeId)
        assertNull(dao.getBookMistakeById(mistakeId))
        assertNull(dao.getBookSpacedRevisionById(mistakeId))
        assertNull(dao.getUnifiedMistakeByKey(unifiedKey))

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 5: BCS & Unified resolve, unresolve, and delete abort & rollback
    // =========================================================================
    @Test
    fun bcsAndUnifiedMistakeResolveUnresolveAndDelete_midTransactionTriggerAbort_rollsBackBothTables() = runBlocking {
        val dbName = registerTempDb("c03_02_test5_bcs_unified_mistake.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)

        val baseTs = 1_764_100_000_000L
        val defaultProfile = "BCS_50TH_PRELIM_2025"
        val customProfile = "BCS_WRITTEN_REGULAR_008_009"
        val isolatedProfile = "BCS_51ST_SPECIAL_2026"

        val defaultQId = "bcs_q_default_1"
        val customQId = "bcs_q_written_2"
        val customScopedId = "$customProfile::$customQId"
        val defaultCanonicalUnified = "BCS_${defaultProfile}_$defaultQId"
        val defaultLegacyUnified = "BCS_$defaultQId"
        val customCanonicalUnified = "BCS_${customProfile}_$customQId"

        // Seed default profile mistake + legacy unified alias
        repository.recordBcsMistake(
            questionId = defaultQId,
            subjectTrack = "MATH",
            topicId = "percentage",
            questionPromptBn = "শতকরা প্রশ্ন ১",
            wrongAnswerBn = "২০%",
            correctAnswerBn = "২৫%",
            explanationBn = "ব্যাখ্যা ১",
            examProfileId = defaultProfile,
            nowMs = baseTs
        )
        dao.upsertUnifiedMistake(
            UnifiedMistakeEntity(
                mistakeKey = defaultLegacyUnified,
                sourceModule = "BCS",
                subjectId = "percentage",
                curriculumTrack = "BCS",
                questionPromptBn = "শতকরা প্রশ্ন ১",
                userAnswerBn = "২০%",
                correctAnswerBn = "২৫%",
                diagnosticExplanationBn = "ব্যাখ্যা ১",
                resolved = false,
                lastFailedAtMillis = baseTs
            )
        )

        // Seed custom written profile mistake
        repository.recordBcsMistake(
            questionId = customQId,
            subjectTrack = "MATH",
            topicId = "algebra",
            questionPromptBn = "লিখিত প্রশ্ন ২",
            wrongAnswerBn = "x = 2",
            correctAnswerBn = "x = 4",
            explanationBn = "ব্যাখ্যা ২",
            examProfileId = customProfile,
            nowMs = baseTs + 1000L
        )

        // Seed unrelated isolated profile row using the same raw questionId as defaultProfile
        repository.recordBcsMistake(
            questionId = defaultQId,
            subjectTrack = "MATH",
            topicId = "percentage",
            questionPromptBn = "৫১তম বিশেষ প্রশ্ন",
            wrongAnswerBn = "১০%",
            correctAnswerBn = "১৫%",
            explanationBn = "ব্যাখ্যা ৩",
            examProfileId = isolatedProfile,
            nowMs = baseTs + 2000L
        )

        val sqlite = db.openHelper.writableDatabase
        val resolveTriggers = listOf(
            "fail_bcs_unified_insert" to """
                CREATE TEMP TRIGGER fail_bcs_unified_insert
                BEFORE INSERT ON unified_mistake_notebook
                BEGIN
                    SELECT RAISE(ABORT, 'Injected unified_mistake_notebook write abort');
                END;
            """.trimIndent(),
            "fail_bcs_unified_update" to """
                CREATE TEMP TRIGGER fail_bcs_unified_update
                BEFORE UPDATE ON unified_mistake_notebook
                BEGIN
                    SELECT RAISE(ABORT, 'Injected unified_mistake_notebook update abort');
                END;
            """.trimIndent()
        )

        // 1. markBcsMistakeResolved (default profile) aborts on unified -> rolls back bcs_mistake_notebook & unified rows
        val resolveTs = baseTs + 20_000L
        var defaultResolveAborted = false
        withAbortTriggers(sqlite, resolveTriggers) {
            try {
                repository.markBcsMistakeResolved(defaultQId, nowMs = resolveTs, examProfileId = defaultProfile)
                fail("Expected SQLiteConstraintException on default BCS resolve")
            } catch (ex: SQLiteConstraintException) {
                defaultResolveAborted = ex.message?.contains("Injected unified_mistake_notebook") == true
            }
        }
        assertTrue(defaultResolveAborted)

        val defaultBcsAfterAbort = dao.getBcsMistakeById(defaultQId)!!
        assertFalse(defaultBcsAfterAbort.isResolved)
        assertEquals(0, defaultBcsAfterAbort.retrySuccessCount)
        assertEquals(0, defaultBcsAfterAbort.intervalStage)
        assertFalse(dao.getUnifiedMistakeByKey(defaultCanonicalUnified)!!.resolved)
        assertFalse(dao.getUnifiedMistakeByKey(defaultLegacyUnified)!!.resolved)

        // Retry default BCS resolve cleanly -> commits both tables; isolated profile untouched
        repository.markBcsMistakeResolved(defaultQId, nowMs = resolveTs, examProfileId = defaultProfile)
        val defaultBcsResolved = dao.getBcsMistakeById(defaultQId)!!
        assertTrue(defaultBcsResolved.isResolved)
        assertEquals(1, defaultBcsResolved.retrySuccessCount)
        assertEquals(1, defaultBcsResolved.intervalStage)
        assertTrue(dao.getUnifiedMistakeByKey(defaultCanonicalUnified)!!.resolved)
        assertTrue(dao.getUnifiedMistakeByKey(defaultLegacyUnified)!!.resolved)
        assertFalse(
            "Sibling profile with same rawQId must remain isolated and unresolved",
            dao.getBcsMistakeById("$isolatedProfile::$defaultQId")!!.isResolved
        )

        // 2. resolveUnifiedMistake (custom written profile) aborts -> rolls back both tables, then commits cleanly
        var customResolveAborted = false
        withAbortTriggers(sqlite, resolveTriggers) {
            try {
                repository.resolveUnifiedMistake(customCanonicalUnified, nowMs = resolveTs + 1000L)
                fail("Expected SQLiteConstraintException on custom BCS resolveUnifiedMistake")
            } catch (ex: SQLiteConstraintException) {
                customResolveAborted = ex.message?.contains("Injected unified_mistake_notebook") == true
            }
        }
        assertTrue(customResolveAborted)
        assertFalse(dao.getBcsMistakeById(customScopedId)!!.isResolved)
        assertEquals(0, dao.getBcsMistakeById(customScopedId)!!.retrySuccessCount)
        assertFalse(dao.getUnifiedMistakeByKey(customCanonicalUnified)!!.resolved)

        repository.resolveUnifiedMistake(customCanonicalUnified, nowMs = resolveTs + 1000L)
        assertTrue(dao.getBcsMistakeById(customScopedId)!!.isResolved)
        assertEquals(1, dao.getBcsMistakeById(customScopedId)!!.retrySuccessCount)
        assertTrue(dao.getUnifiedMistakeByKey(customCanonicalUnified)!!.resolved)

        // 3. unresolveUnifiedMistake (default + custom) aborts -> rolls back both tables, then commits cleanly
        val unresolveTs = resolveTs + 30_000L
        var defaultUnresolveAborted = false
        withAbortTriggers(sqlite, resolveTriggers) {
            try {
                repository.unresolveUnifiedMistake(defaultCanonicalUnified, nowMs = unresolveTs)
                fail("Expected SQLiteConstraintException on default BCS unresolveUnifiedMistake")
            } catch (ex: SQLiteConstraintException) {
                defaultUnresolveAborted = ex.message?.contains("Injected unified_mistake_notebook") == true
            }
        }
        assertTrue(defaultUnresolveAborted)
        assertTrue("bcs_mistake_notebook.isResolved must roll back to true", dao.getBcsMistakeById(defaultQId)!!.isResolved)
        assertTrue(dao.getUnifiedMistakeByKey(defaultCanonicalUnified)!!.resolved)
        assertTrue(dao.getUnifiedMistakeByKey(defaultLegacyUnified)!!.resolved)

        var customUnresolveAborted = false
        withAbortTriggers(sqlite, resolveTriggers) {
            try {
                repository.unresolveUnifiedMistake(customCanonicalUnified, nowMs = unresolveTs)
                fail("Expected SQLiteConstraintException on custom BCS unresolveUnifiedMistake")
            } catch (ex: SQLiteConstraintException) {
                customUnresolveAborted = ex.message?.contains("Injected unified_mistake_notebook") == true
            }
        }
        assertTrue(customUnresolveAborted)
        assertTrue(dao.getBcsMistakeById(customScopedId)!!.isResolved)
        assertTrue(dao.getUnifiedMistakeByKey(customCanonicalUnified)!!.resolved)

        // Clean retry unresolve for both default and custom profiles
        repository.unresolveUnifiedMistake(defaultCanonicalUnified, nowMs = unresolveTs)
        repository.unresolveUnifiedMistake(customCanonicalUnified, nowMs = unresolveTs)
        assertFalse(dao.getBcsMistakeById(defaultQId)!!.isResolved)
        assertEquals(unresolveTs, dao.getBcsMistakeById(defaultQId)!!.nextReviewEpochMs)
        assertFalse(dao.getUnifiedMistakeByKey(defaultCanonicalUnified)!!.resolved)
        assertFalse(dao.getUnifiedMistakeByKey(defaultLegacyUnified)!!.resolved)
        assertFalse(dao.getBcsMistakeById(customScopedId)!!.isResolved)
        assertFalse(dao.getUnifiedMistakeByKey(customCanonicalUnified)!!.resolved)

        // 4. deleteBcsMistake aborts on unified DELETE -> rolls back bcs_mistake_notebook delete, then commits cleanly
        var bcsDeleteAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_bcs_unified_delete" to """
                    CREATE TEMP TRIGGER fail_bcs_unified_delete
                    BEFORE DELETE ON unified_mistake_notebook
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected BCS unified delete abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.deleteBcsMistake(customQId, examProfileId = customProfile)
                fail("Expected SQLiteConstraintException on deleteBcsMistake unified delete abort")
            } catch (ex: SQLiteConstraintException) {
                bcsDeleteAborted = ex.message?.contains("Injected BCS unified delete abort") == true
            }
        }
        assertTrue(bcsDeleteAborted)
        assertNotNull("bcs_mistake_notebook delete must roll back", dao.getBcsMistakeById(customScopedId))
        assertNotNull("unified_mistake_notebook delete must roll back", dao.getUnifiedMistakeByKey(customCanonicalUnified))

        // Retry deleteBcsMistake cleanly -> deletes custom profile rows while preserving default & isolated profile
        repository.deleteBcsMistake(customQId, examProfileId = customProfile)
        assertNull(dao.getBcsMistakeById(customScopedId))
        assertNull(dao.getUnifiedMistakeByKey(customCanonicalUnified))
        assertNotNull(dao.getBcsMistakeById(defaultQId))
        assertNotNull(dao.getBcsMistakeById("$isolatedProfile::$defaultQId"))

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 6: Durability across explicit Room close and reopen
    // =========================================================================
    @Test
    fun rollbackAndCleanCommit_persistsConsistentlyAcrossDatabaseCloseAndReopen() = runBlocking {
        val dbName = registerTempDb("c03_02_test6_close_reopen.db")
        val db1 = openRoomV11(dbName)
        val dao1 = db1.mathDao()
        val repo1 = MathRepository(dao1)

        val baseTs = 1_764_200_000_000L
        val dateKey = MathRepository.todayDateKey(baseTs)
        val pendingAttemptId = "reopen_pending_attempt"
        val creditedAttemptId = "reopen_credited_attempt"
        val studyOpId = "reopen_study_op_001"
        val bookMistakeId = "mistake_reopen_book_1"
        val bcsQId = "reopen_bcs_q1"
        val bcsProfile = "BCS_50TH_PRELIM_2025"

        // 1. Seed two completed attempts (one PENDING to delete, one CREDITED to keep)
        repo1.finalizeExamAttempt(
            completedAttempt = sampleCompletedAttempt(
                attemptId = pendingAttemptId,
                examTitleBn = "রোলব্যাক পরীক্ষা ১",
                selectedTopicsCsv = "geometry",
                correctCount = 5,
                wrongCount = 5,
                elapsedSeconds = 100,
                completedAt = baseTs
            ),
            perTopicStats = listOf(TopicExamStat("geometry", "জ্যামিতি", 10, 5, 5, 0, 100)),
            bcsTopicUpdates = emptyList(),
            questionMistakeOutcomes = emptyList(),
            pendingBcsGoalCredit = samplePendingLedger(
                attemptId = pendingAttemptId,
                targetDateKey = dateKey,
                questionsDelta = 10,
                studyTimeMinutesDelta = 2,
                mockExamsDelta = 1,
                createdAtMs = baseTs
            )
        )
        repo1.finalizeExamAttempt(
            completedAttempt = sampleCompletedAttempt(
                attemptId = creditedAttemptId,
                examTitleBn = "স্থায়ী পরীক্ষা ২",
                selectedTopicsCsv = "number_system",
                correctCount = 8,
                wrongCount = 2,
                elapsedSeconds = 140,
                completedAt = baseTs + 15_000L
            ),
            perTopicStats = listOf(TopicExamStat("number_system", "সংখ্যা", 10, 8, 2, 0, 140)),
            bcsTopicUpdates = emptyList(),
            questionMistakeOutcomes = emptyList(),
            pendingBcsGoalCredit = samplePendingLedger(
                attemptId = creditedAttemptId,
                targetDateKey = dateKey,
                questionsDelta = 10,
                studyTimeMinutesDelta = 2,
                mockExamsDelta = 1,
                createdAtMs = baseTs + 15_000L
            )
        )
        assertTrue(repo1.applyBcsCompletionGoalCreditFromLedger(creditedAttemptId, baseTs + 20_000L) is BcsGoalCreditLedgerTxnResult.Applied)

        // 2. Seed book & BCS mistakes
        repo1.recordBookQuestionMistake(
            questionId = bookMistakeId,
            bookId = "class_9_10",
            chapterNumber = 2,
            questionPromptBn = "সেট ও ফাংশন প্রশ্ন",
            wrongAnswerBn = "A",
            correctAnswerBn = "B",
            explanationBn = "ব্যাখ্যা",
            sourceProvenance = "ORIGINAL_TEXTBOOK",
            chapterTitleBn = "অধ্যায় ২",
            nowMs = baseTs
        )
        repo1.recordBcsMistake(
            questionId = bcsQId,
            subjectTrack = "MATH",
            topicId = "set_theory",
            questionPromptBn = "বিসিএস সেট প্রশ্ন",
            wrongAnswerBn = "২",
            correctAnswerBn = "৪",
            explanationBn = "ব্যাখ্যা",
            examProfileId = bcsProfile,
            nowMs = baseTs
        )

        val sqlite1 = db1.openHelper.writableDatabase

        // Aborted deleteExamAttemptSafely -> rolled back
        withAbortTriggers(
            sqlite1,
            listOf(
                "reopen_fail_delete_exam" to """
                    CREATE TEMP TRIGGER reopen_fail_delete_exam
                    BEFORE INSERT ON daily_study_activity
                    BEGIN
                        SELECT RAISE(ABORT, 'Reopen test aborted deleteExamAttemptSafely');
                    END;
                """.trimIndent()
            )
        ) {
            runCatching { repo1.deleteExamAttempt(pendingAttemptId) }
        }
        // Clean retry deleteExamAttemptSafely -> committed
        repo1.deleteExamAttempt(pendingAttemptId)

        // Aborted study timer flush -> rolled back; then retried -> committed once
        val flushOp = StudyTimerFlushOperation(
            operationId = studyOpId,
            studyDateKey = dateKey,
            pendingSeconds = 75,
            sessionId = "reopen_timer_sess",
            completedSessionsDelta = 1,
            createdAtEpochMs = baseTs + 30_000L
        )
        withAbortTriggers(
            sqlite1,
            listOf(
                "reopen_fail_study_receipt" to """
                    CREATE TEMP TRIGGER reopen_fail_study_receipt
                    BEFORE INSERT ON study_timer_flush_receipts
                    BEGIN
                        SELECT RAISE(ABORT, 'Reopen test aborted receipt');
                    END;
                """.trimIndent()
            )
        ) {
            runCatching { repo1.applyStudyTimerFlushOperation(flushOp, baseTs + 31_000L) }
        }
        assertTrue(repo1.applyStudyTimerFlushOperation(flushOp, baseTs + 32_000L))

        // Aborted book resolve -> rolled back; then retried -> committed
        withAbortTriggers(
            sqlite1,
            listOf(
                "reopen_fail_book_unified" to """
                    CREATE TEMP TRIGGER reopen_fail_book_unified
                    BEFORE INSERT ON unified_mistake_notebook
                    BEGIN
                        SELECT RAISE(ABORT, 'Reopen test aborted book unified');
                    END;
                """.trimIndent()
            )
        ) {
            runCatching { repo1.markBookMistakeResolved(bookMistakeId, resolved = true, nowMs = baseTs + 35_000L) }
        }
        repo1.markBookMistakeResolved(bookMistakeId, resolved = true, nowMs = baseTs + 36_000L)

        // BCS mistake: resolve cleanly, abort unresolve (stays resolved), then leave resolved for close/reopen check
        repo1.markBcsMistakeResolved(bcsQId, nowMs = baseTs + 40_000L, examProfileId = bcsProfile)
        withAbortTriggers(
            sqlite1,
            listOf(
                "reopen_fail_bcs_unresolve" to """
                    CREATE TEMP TRIGGER reopen_fail_bcs_unresolve
                    BEFORE INSERT ON unified_mistake_notebook
                    BEGIN
                        SELECT RAISE(ABORT, 'Reopen test aborted BCS unresolve');
                    END;
                """.trimIndent()
            )
        ) {
            runCatching { repo1.unresolveUnifiedMistake("BCS_${bcsProfile}_$bcsQId", nowMs = baseTs + 42_000L) }
        }

        // Explicitly close Room instance #1 before reopening
        db1.close()

        val db2 = openRoomV11(dbName)
        val dao2 = db2.mathDao()
        val repo2 = MathRepository(dao2)

        // Verify durable state on reopened DB
        assertNull(dao2.getExamAttemptById(pendingAttemptId))
        assertNull(dao2.getBcsGoalCreditRecordByAttemptId(pendingAttemptId))
        val keptAttempt = dao2.getExamAttemptById(creditedAttemptId)
        assertNotNull(keptAttempt)
        assertEquals("COMPLETED", keptAttempt!!.status)

        val keptLedger = dao2.getBcsGoalCreditRecordByAttemptId(creditedAttemptId)
        assertNotNull(keptLedger)
        assertEquals(BcsGoalCreditRecordEntity.STATUS_CREDITED, keptLedger!!.status)

        val studyDay = dao2.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(10, studyDay.questionsAttempted)
        assertEquals(8, studyDay.correctCount)
        assertEquals(2, studyDay.wrongCount)
        assertEquals(140 + 75, studyDay.studyTimeSeconds)
        assertEquals(1, studyDay.examsCompleted)
        assertEquals(1, studyDay.practiceSessionsCompleted)

        val persistedReceipt = dao2.getStudyTimerFlushReceiptById(studyOpId)
        assertNotNull(persistedReceipt)
        assertEquals(75, persistedReceipt!!.pendingSeconds)
        assertFalse("Replaying already-committed study timer op after reopen must be no-op", repo2.applyStudyTimerFlushOperation(flushOp, baseTs + 50_000L))
        assertEquals(140 + 75, dao2.getDailyStudyActivityByDate(dateKey)!!.studyTimeSeconds)

        assertTrue(dao2.getBookMistakeById(bookMistakeId)!!.isResolved)
        assertEquals(1, dao2.getBookSpacedRevisionById(bookMistakeId)!!.intervalStage)
        assertTrue(dao2.getUnifiedMistakeByKey("BOOK_reopen_book_1")!!.resolved)

        assertTrue(
            "Aborted unresolve must remain rolled back across close/reopen",
            dao2.getBcsMistakeById(bcsQId)!!.isResolved
        )
        assertTrue(dao2.getUnifiedMistakeByKey("BCS_${bcsProfile}_$bcsQId")!!.resolved)

        assertSqliteIntegrityClean(db2.openHelper.writableDatabase)
        db2.close()
    }
}
