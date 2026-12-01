package com.example

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MathDatabase
import com.example.data.model.BcsUserProfileEntity
import com.example.data.model.BookLessonProgressEntity
import com.example.data.model.FormulaMasteryEntity
import com.example.data.model.StudyTimerFlushOperation
import com.example.data.model.StudyTimerFlushReceiptEntity
import com.example.data.repository.MathRepository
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
class RoomHardeningAndConcurrencyTest {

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
        assertEquals(11, sqlite.version)
        sqlite.query("PRAGMA integrity_check").use { cursor ->
            assertTrue("PRAGMA integrity_check must return a row", cursor.moveToFirst())
            assertEquals("ok", cursor.getString(0))
            assertFalse("PRAGMA integrity_check should return only one row when ok", cursor.moveToNext())
        }
        sqlite.query("PRAGMA foreign_key_check").use { cursor ->
            assertEquals("PRAGMA foreign_key_check must return 0 violations", 0, cursor.count)
        }
    }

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

    private fun runConcurrentWorkers(
        workerCount: Int,
        timeoutSeconds: Long = 20L,
        worker: suspend (index: Int) -> Unit
    ) {
        val barrier = CountDownLatch(1)
        val done = CountDownLatch(workerCount)
        val pool = Executors.newFixedThreadPool(workerCount)
        val errors = CopyOnWriteArrayList<Throwable>()

        repeat(workerCount) { idx ->
            pool.submit {
                try {
                    assertTrue("Barrier timed out", barrier.await(5, TimeUnit.SECONDS))
                    runBlocking(Dispatchers.IO) {
                        worker(idx)
                    }
                } catch (t: Throwable) {
                    errors.add(t)
                } finally {
                    done.countDown()
                }
            }
        }
        barrier.countDown()
        assertTrue("Concurrent workers timed out", done.await(timeoutSeconds, TimeUnit.SECONDS))
        pool.shutdownNow()
        assertTrue("Unexpected concurrency errors: $errors", errors.isEmpty())
    }

    // =========================================================================
    // TEST 1: Book Lesson Progress & Toggle Atomicity (SQLite trigger abort + retry)
    // =========================================================================
    @Test
    fun bookLessonUpsertAndToggle_midTransactionTriggerAbortOnUserProgress_rollsBackBookLessonProgress_thenCommitsCleanlyOnRetry() = runBlocking {
        val dbName = registerTempDb("c03_hardening_test1_book_lesson.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)
        val sqlite = db.openHelper.writableDatabase

        val bookId = "class_8"
        val chapterNumber = 3
        val lessonId = "3.2"
        val lessonKey = "$bookId:$chapterNumber:$lessonId"
        val progressKey = "book_lesson_$lessonKey"
        val t0 = 1_764_500_000_000L

        val userProgressAbortTriggers = listOf(
            "fail_user_progress_insert" to """
                CREATE TEMP TRIGGER fail_user_progress_insert
                BEFORE INSERT ON user_progress
                BEGIN
                    SELECT RAISE(ABORT, 'Injected user_progress insert abort');
                END;
            """.trimIndent(),
            "fail_user_progress_update" to """
                CREATE TEMP TRIGGER fail_user_progress_update
                BEFORE UPDATE ON user_progress
                BEGIN
                    SELECT RAISE(ABORT, 'Injected user_progress update abort');
                END;
            """.trimIndent()
        )

        // 1A. First-time upsert aborts on user_progress -> book_lesson_progress must stay absent
        var firstUpsertAborted = false
        withAbortTriggers(sqlite, userProgressAbortTriggers) {
            try {
                repository.upsertBookLessonProgress(
                    bookId = bookId,
                    chapterNumber = chapterNumber,
                    lessonId = lessonId,
                    isCompleted = true,
                    miniCheckPassed = true,
                    timeSpentDeltaSeconds = 45,
                    nowMs = t0
                )
                fail("Expected SQLiteConstraintException when user_progress write aborts")
            } catch (ex: SQLiteConstraintException) {
                firstUpsertAborted = ex.message?.contains("Injected user_progress") == true
            }
        }
        assertTrue(firstUpsertAborted)
        assertNull("book_lesson_progress must roll back when user_progress aborts", dao.getBookLessonProgressByKey(lessonKey))
        assertNull(dao.getProgressByItemId(progressKey))

        // 1B. Retry cleanly -> both tables commit
        repository.upsertBookLessonProgress(
            bookId = bookId,
            chapterNumber = chapterNumber,
            lessonId = lessonId,
            isCompleted = false,
            miniCheckPassed = false,
            timeSpentDeltaSeconds = 20,
            nowMs = t0 + 1000L
        )
        assertEquals(20, dao.getBookLessonProgressByKey(lessonKey)?.timeSpentSeconds)
        assertEquals(false, dao.getProgressByItemId(progressKey)?.isLearned)

        // 1C. toggleBookLessonCompletedAndReturnState aborts on user_progress -> rolls back isCompleted and +10s
        var toggleAborted = false
        withAbortTriggers(sqlite, userProgressAbortTriggers) {
            try {
                repository.toggleBookLessonCompletedAndReturnState(
                    bookId = bookId,
                    chapterNumber = chapterNumber,
                    lessonId = lessonId,
                    nowMs = t0 + 2000L
                )
                fail("Expected SQLiteConstraintException on toggleBookLessonCompletedAndReturnState")
            } catch (ex: SQLiteConstraintException) {
                toggleAborted = ex.message?.contains("Injected user_progress") == true
            }
        }
        assertTrue(toggleAborted)
        val afterToggleAbort = dao.getBookLessonProgressByKey(lessonKey)!!
        assertFalse("isCompleted must roll back to false", afterToggleAbort.isCompleted)
        assertEquals("timeSpentSeconds must roll back to 20", 20, afterToggleAbort.timeSpentSeconds)
        assertEquals(false, dao.getProgressByItemId(progressKey)?.isLearned)

        // 1D. Retry toggle cleanly -> flips to true & 30s across both tables
        val flipped = repository.toggleBookLessonCompletedAndReturnState(
            bookId = bookId,
            chapterNumber = chapterNumber,
            lessonId = lessonId,
            nowMs = t0 + 3000L
        )
        assertTrue(flipped)
        val committed = dao.getBookLessonProgressByKey(lessonKey)!!
        assertTrue(committed.isCompleted)
        assertEquals(30, committed.timeSpentSeconds)
        assertEquals(true, dao.getProgressByItemId(progressKey)?.isLearned)

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 2: Book Page Bookmark Add/Remove Atomicity (SQLite trigger abort + retry)
    // =========================================================================
    @Test
    fun toggleBookPageBookmark_addAndRemoveAbortOnBookmarks_rollsBackBookReadingState_thenCommitsOnRetry() = runBlocking {
        val dbName = registerTempDb("c03_hardening_test2_book_bookmark.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)
        val sqlite = db.openHelper.writableDatabase

        val bookId = "class_7"
        val page = 42
        val bookmarkId = "book_page_${bookId}_$page"
        val t0 = 1_764_510_000_000L

        // 2A. Abort on bookmarks INSERT -> book_reading_state must roll back
        var addAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_bookmarks_insert" to """
                    CREATE TEMP TRIGGER fail_bookmarks_insert
                    BEFORE INSERT ON bookmarks
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected bookmarks insert abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.toggleBookPageBookmark(
                    bookId = bookId,
                    printedPage = page,
                    bookTitleBn = "সপ্তম শ্রেণির গণিত",
                    chapterTitleBn = "অধ্যায় ৪",
                    nowMs = t0
                )
                fail("Expected SQLiteConstraintException when bookmarks insert aborts")
            } catch (ex: SQLiteConstraintException) {
                addAborted = ex.message?.contains("Injected bookmarks insert abort") == true
            }
        }
        assertTrue(addAborted)
        assertNull("book_reading_state insert must roll back", dao.getBookReadingStateByBookId(bookId))
        assertFalse(dao.isBookmarked(bookmarkId))

        // 2B. Retry add cleanly -> both tables match
        repository.toggleBookPageBookmark(
            bookId = bookId,
            printedPage = page,
            bookTitleBn = "সপ্তম শ্রেণির গণিত",
            chapterTitleBn = "অধ্যায় ৪",
            nowMs = t0 + 1000L
        )
        assertEquals("42", dao.getBookReadingStateByBookId(bookId)?.bookmarkedPagesCsv)
        assertTrue(dao.isBookmarked(bookmarkId))

        // 2C. Abort on bookmarks DELETE -> book_reading_state CSV removal must roll back
        var removeAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_bookmarks_delete" to """
                    CREATE TEMP TRIGGER fail_bookmarks_delete
                    BEFORE DELETE ON bookmarks
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected bookmarks delete abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.toggleBookPageBookmark(
                    bookId = bookId,
                    printedPage = page,
                    bookTitleBn = "সপ্তম শ্রেণির গণিত",
                    chapterTitleBn = "অধ্যায় ৪",
                    nowMs = t0 + 2000L
                )
                fail("Expected SQLiteConstraintException when bookmarks delete aborts")
            } catch (ex: SQLiteConstraintException) {
                removeAborted = ex.message?.contains("Injected bookmarks delete abort") == true
            }
        }
        assertTrue(removeAborted)
        assertEquals("bookmarkedPagesCsv must roll back to 42", "42", dao.getBookReadingStateByBookId(bookId)?.bookmarkedPagesCsv)
        assertTrue(dao.isBookmarked(bookmarkId))

        // 2D. Retry remove cleanly -> both removed
        repository.toggleBookPageBookmark(
            bookId = bookId,
            printedPage = page,
            bookTitleBn = "সপ্তম শ্রেণির গণিত",
            chapterTitleBn = "অধ্যায় ৪",
            nowMs = t0 + 3000L
        )
        assertEquals("", dao.getBookReadingStateByBookId(bookId)?.bookmarkedPagesCsv)
        assertFalse(dao.isBookmarked(bookmarkId))

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 3: BCS Profile Save & Formula Mastery Atomicity (SQLite trigger abort + retry)
    // =========================================================================
    @Test
    fun saveBcsUserProfileAndFormulaMastery_midTransactionTriggerAbort_rollsBackAllWrites_thenCommitsOnRetry() = runBlocking {
        val dbName = registerTempDb("c03_hardening_test3_profile_formula.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repository = MathRepository(dao)
        val sqlite = db.openHelper.writableDatabase
        val t0 = 1_764_520_000_000L

        // 3A. saveBcsUserProfile writes active_profile AND profile_<selectedExamProfileId>.
        // Inject failure only when writing the secondary scoped row -> active_profile must roll back!
        val profile = BcsUserProfileEntity(
            profileId = "active_profile",
            selectedExamProfileId = "BCS_LEGACY_PRELIM_15",
            onboardingCompleted = true,
            currentStageIndex = 3,
            dailyTargetMinutes = 50,
            dailyTargetQuestions = 40,
            updatedAt = t0
        )
        var profileAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_scoped_bcs_profile_insert" to """
                    CREATE TEMP TRIGGER fail_scoped_bcs_profile_insert
                    BEFORE INSERT ON bcs_user_profile
                    WHEN NEW.profileId LIKE 'profile_%'
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected scoped bcs_user_profile abort');
                    END;
                """.trimIndent(),
                "fail_scoped_bcs_profile_update" to """
                    CREATE TEMP TRIGGER fail_scoped_bcs_profile_update
                    BEFORE UPDATE ON bcs_user_profile
                    WHEN NEW.profileId LIKE 'profile_%'
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected scoped bcs_user_profile update abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.saveBcsUserProfile(profile)
                fail("Expected SQLiteConstraintException on secondary scoped profile row")
            } catch (ex: SQLiteConstraintException) {
                profileAborted = ex.message?.contains("Injected scoped bcs_user_profile") == true
            }
        }
        assertTrue(profileAborted)
        assertNull("Primary active_profile row must roll back when scoped row aborts", dao.getBcsUserProfile("active_profile"))
        assertNull(dao.getBcsUserProfile("profile_BCS_LEGACY_PRELIM_15"))

        // Retry saveBcsUserProfile cleanly -> both rows commit
        repository.saveBcsUserProfile(profile)
        assertEquals("BCS_LEGACY_PRELIM_15", dao.getBcsUserProfile("active_profile")?.selectedExamProfileId)
        assertEquals(50, dao.getBcsUserProfile("profile_BCS_LEGACY_PRELIM_15")?.dailyTargetMinutes)

        // 3B. recordFormulaMastery writes formula_mastery_state AND user_progress.
        // Seed initial LEARNING state, then abort on user_progress during MASTERED upgrade -> practiceCount & level roll back.
        repository.recordFormulaMastery(
            formulaId = "alg_bin_1",
            subjectId = "algebra",
            masteryLevel = "LEARNING",
            nowMs = t0
        )
        var formulaAborted = false
        withAbortTriggers(
            sqlite,
            listOf(
                "fail_formula_user_progress_insert" to """
                    CREATE TEMP TRIGGER fail_formula_user_progress_insert
                    BEFORE INSERT ON user_progress
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected formula user_progress abort');
                    END;
                """.trimIndent(),
                "fail_formula_user_progress_update" to """
                    CREATE TEMP TRIGGER fail_formula_user_progress_update
                    BEFORE UPDATE ON user_progress
                    BEGIN
                        SELECT RAISE(ABORT, 'Injected formula user_progress update abort');
                    END;
                """.trimIndent()
            )
        ) {
            try {
                repository.recordFormulaMastery(
                    formulaId = "alg_bin_1",
                    subjectId = "algebra",
                    masteryLevel = "MASTERED",
                    nowMs = t0 + 1000L
                )
                fail("Expected SQLiteConstraintException on formula user_progress write")
            } catch (ex: SQLiteConstraintException) {
                formulaAborted = ex.message?.contains("Injected formula user_progress") == true
            }
        }
        assertTrue(formulaAborted)
        val formulaAfterAbort = dao.getFormulaMasteryById("alg_bin_1")!!
        assertEquals("LEARNING", formulaAfterAbort.masteryLevel)
        assertEquals(1, formulaAfterAbort.practiceCount)
        assertEquals(false, dao.getProgressByItemId("formula_lib_alg_bin_1")?.isLearned)

        // Retry cleanly -> commits both tables
        repository.recordFormulaMastery(
            formulaId = "alg_bin_1",
            subjectId = "algebra",
            masteryLevel = "MASTERED",
            nowMs = t0 + 2000L
        )
        val formulaCommitted = dao.getFormulaMasteryById("alg_bin_1")!!
        assertEquals("MASTERED", formulaCommitted.masteryLevel)
        assertEquals(2, formulaCommitted.practiceCount)
        assertEquals(true, dao.getProgressByItemId("formula_lib_alg_bin_1")?.isLearned)

        assertSqliteIntegrityClean(sqlite)
    }

    // =========================================================================
    // TEST 4: Multi-Threaded Book Lesson, Reading/Bookmark & Formula Mastery Concurrency
    // =========================================================================
    @Test
    fun concurrentBookLessonProgressBookmarksAndFormulaMastery_zeroLostUpdatesAndCrossTableSync() = runBlocking {
        val dbName = registerTempDb("c03_hardening_test4_book_formula_concurrency.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repoA = MathRepository(dao)
        val repoB = MathRepository(dao)
        val t0 = 1_764_530_000_000L

        // 4A. 10 concurrent threads updating the same formulaId via two MathRepository instances + direct DAO
        runConcurrentWorkers(workerCount = 10) { idx ->
            when (idx % 3) {
                0 -> repoA.recordFormulaMastery("geom_pyth_1", "geometry", masteryLevel = "MASTERED", nowMs = t0 + idx)
                1 -> repoB.recordFormulaMastery("geom_pyth_1", "geometry", masteryLevel = "MASTERED", nowMs = t0 + idx)
                else -> dao.recordFormulaMasteryTransaction("geom_pyth_1", "geometry", masteryLevel = "MASTERED", nowMs = t0 + idx)
            }
        }
        val finalFormula = dao.getFormulaMasteryById("geom_pyth_1")!!
        assertEquals("All 10 formula practice increments must be preserved", 10, finalFormula.practiceCount)
        assertEquals("MASTERED", finalFormula.masteryLevel)
        assertEquals(true, dao.getProgressByItemId("formula_lib_geom_pyth_1")?.isLearned)

        // 4B. 10 concurrent threads updating the same book lesson (+15s each)
        runConcurrentWorkers(workerCount = 10) { idx ->
            val targetRepo = if (idx % 2 == 0) repoA else repoB
            if (idx == 9) {
                dao.upsertBookLessonProgressTransaction(
                    bookId = "class_9_10",
                    chapterNumber = 2,
                    lessonId = "2.1",
                    isCompleted = true,
                    miniCheckPassed = true,
                    timeSpentDeltaSeconds = 15,
                    nowMs = t0 + idx
                )
            } else {
                targetRepo.upsertBookLessonProgress(
                    bookId = "class_9_10",
                    chapterNumber = 2,
                    lessonId = "2.1",
                    isCompleted = idx == 0,
                    miniCheckPassed = idx == 1,
                    timeSpentDeltaSeconds = 15,
                    nowMs = t0 + idx
                )
            }
        }
        val finalLesson = dao.getBookLessonProgressByKey("class_9_10:2:2.1")!!
        assertEquals("All 10 time increments (+15s) must accumulate", 150, finalLesson.timeSpentSeconds)
        assertTrue("isCompleted true must never be overwritten by concurrent false", finalLesson.isCompleted)
        assertTrue("miniCheckPassed true must never be overwritten by concurrent false", finalLesson.miniCheckPassed)
        assertEquals(true, dao.getProgressByItemId("book_lesson_class_9_10:2:2.1")?.isLearned)

        // 4C. 10 concurrent threads bookmarking 10 distinct pages of the SAME bookId + 2 reading-state updates
        runConcurrentWorkers(workerCount = 12) { idx ->
            if (idx < 10) {
                val page = idx + 1
                if (idx % 2 == 0) {
                    repoA.toggleBookPageBookmark(
                        bookId = "class_6",
                        printedPage = page,
                        bookTitleBn = "ষষ্ঠ শ্রেণির গণিত",
                        chapterTitleBn = "অধ্যায় ১",
                        nowMs = t0 + idx
                    )
                } else {
                    dao.toggleBookPageBookmarkTransaction(
                        bookId = "class_6",
                        printedPage = page,
                        bookTitleBn = "ষষ্ঠ শ্রেণির গণিত",
                        chapterTitleBn = "অধ্যায় ১",
                        nowMs = t0 + idx
                    )
                }
            } else {
                repoB.updateBookReadingState(
                    bookId = "class_6",
                    printedPage = idx + 50,
                    incrementPagesRead = true,
                    nowMs = t0 + idx
                )
            }
        }
        val readingState = dao.getBookReadingStateByBookId("class_6")!!
        val csvPages = readingState.bookmarkedPagesCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        assertEquals("All 10 concurrent page bookmarks must be retained in CSV", (1..10).toSet(), csvPages)
        val bookmarks = dao.getAllBookmarks().first().filter { it.id.startsWith("book_page_class_6_") }
        assertEquals("bookmarks table must have all 10 page bookmarks", 10, bookmarks.size)

        assertSqliteIntegrityClean(db.openHelper.writableDatabase)
    }

    // =========================================================================
    // TEST 5: Multi-Threaded Unified, Book & BCS Mistake Concurrency
    // =========================================================================
    @Test
    fun concurrentUnifiedBookAndBcsMistakes_zeroLostIncrementsAndCrossTableConsistency() = runBlocking {
        val dbName = registerTempDb("c03_hardening_test5_mistakes_concurrency.db")
        val db = openRoomV11(dbName)
        val dao = db.mathDao()
        val repoA = MathRepository(dao)
        val repoB = MathRepository(dao)
        val t0 = 1_764_540_000_000L

        // 5A. 10 concurrent threads recording the same unified mistake across repoA, repoB, and direct DAO
        val unifiedKey = "PRACTICE_LAB:ALGEBRA:conc_q_1"
        runConcurrentWorkers(workerCount = 10) { idx ->
            when (idx % 3) {
                0 -> repoA.recordUnifiedMistake(
                    mistakeKey = unifiedKey,
                    sourceModule = "PRACTICE_LAB",
                    subjectId = "ALGEBRA",
                    questionPromptBn = "x + 2 = 5 হলে x কত?",
                    userAnswerBn = "2",
                    correctAnswerBn = "3",
                    diagnosticExplanationBn = "5 - 2 = 3",
                    errorType = "CALCULATION",
                    nowMs = t0 + idx
                )
                1 -> repoB.recordUnifiedMistake(
                    mistakeKey = unifiedKey,
                    sourceModule = "PRACTICE_LAB",
                    subjectId = "ALGEBRA",
                    questionPromptBn = "x + 2 = 5 হলে x কত?",
                    userAnswerBn = "2",
                    correctAnswerBn = "3",
                    diagnosticExplanationBn = "5 - 2 = 3",
                    errorType = "CALCULATION",
                    nowMs = t0 + idx
                )
                else -> dao.recordUnifiedMistakeTransaction(
                    mistakeKey = unifiedKey,
                    sourceModule = "PRACTICE_LAB",
                    subjectId = "ALGEBRA",
                    questionPromptBn = "x + 2 = 5 হলে x কত?",
                    userAnswerBn = "2",
                    correctAnswerBn = "3",
                    diagnosticExplanationBn = "5 - 2 = 3",
                    errorType = "CALCULATION",
                    nowMs = t0 + idx
                )
            }
        }
        val unifiedAfter = dao.getUnifiedMistakeByKey(unifiedKey)!!
        assertEquals("All 10 concurrent failureCount increments must persist", 10, unifiedAfter.failureCount)
        assertFalse(unifiedAfter.resolved)
        assertEquals("CALCULATION", unifiedAfter.errorType)

        // 5B. Concurrent Book record + resolve on distinct vs shared IDs -> clean cross-table state
        runConcurrentWorkers(workerCount = 8) { idx ->
            val qId = "mistake_c8_conc_$idx"
            repoA.recordBookQuestionMistake(
                questionId = qId,
                bookId = "class_8",
                chapterNumber = 5,
                questionPromptBn = "প্রশ্ন $idx",
                wrongAnswerBn = "১",
                correctAnswerBn = "২",
                explanationBn = "ব্যাখ্যা $idx",
                sourceProvenance = "ORIGINAL_TEXTBOOK",
                chapterTitleBn = "অধ্যায় ৫",
                nowMs = t0 + idx
            )
            if (idx % 2 == 0) {
                repoB.markBookMistakeResolved(qId, resolved = true, nowMs = t0 + 100 + idx)
            }
        }
        repeat(8) { idx ->
            val qId = "mistake_c8_conc_$idx"
            val expectedResolved = (idx % 2 == 0)
            assertEquals(expectedResolved, dao.getBookMistakeById(qId)?.isResolved)
            assertEquals(expectedResolved, dao.getUnifiedMistakeByKey("BOOK_c8_conc_$idx")?.resolved)
            assertEquals(if (expectedResolved) 1 else 0, dao.getBookSpacedRevisionById(qId)?.intervalStage)
        }

        // 5C. Concurrent BCS mistake updates across default and custom profiles preserve profile isolation
        val defaultProfile = "BCS_50TH_PRELIM_2025"
        val customProfile = "BCS_WRITTEN_REGULAR_008_009"
        runConcurrentWorkers(workerCount = 8) { idx ->
            val profile = if (idx < 4) defaultProfile else customProfile
            val targetRepo = if (idx % 2 == 0) repoA else repoB
            targetRepo.recordBcsMistake(
                questionId = "bcs_shared_q1",
                subjectTrack = "MATH_REASONING",
                topicId = "ARITHMETIC",
                questionPromptBn = "বিসিএস প্রশ্ন",
                wrongAnswerBn = "১০",
                correctAnswerBn = "২০",
                explanationBn = "সঠিক ২০",
                examProfileId = profile,
                nowMs = t0 + idx
            )
        }
        val defaultRow = dao.getBcsMistakeById("bcs_shared_q1")!!
        val customRow = dao.getBcsMistakeById("$customProfile::bcs_shared_q1")!!
        assertEquals(4, defaultRow.mistakeCount)
        assertEquals(4, customRow.mistakeCount)

        // Resolving custom profile must leave default profile untouched
        repoA.markBcsMistakeResolved("bcs_shared_q1", nowMs = t0 + 5000L, examProfileId = customProfile)
        assertTrue(dao.getBcsMistakeById("$customProfile::bcs_shared_q1")!!.isResolved)
        assertTrue(dao.getUnifiedMistakeByKey("BCS_${customProfile}_bcs_shared_q1")!!.resolved)
        assertFalse(dao.getBcsMistakeById("bcs_shared_q1")!!.isResolved)
        assertFalse(dao.getUnifiedMistakeByKey("BCS_${defaultProfile}_bcs_shared_q1")!!.resolved)

        assertSqliteIntegrityClean(db.openHelper.writableDatabase)
    }

    // =========================================================================
    // TEST 6: Multi-Repo & Direct DAO Daily Study + Study Timer 2.0 + Session Receipt Concurrency
    // =========================================================================
    @Test
    fun concurrentDailyStudyAcrossMultipleReposAndDirectDao_plusStudyTimerIdempotencyAndFileBackedReopen() = runBlocking {
        val dbName = registerTempDb("c03_hardening_test6_daily_study_reopen.db")
        val db1 = openRoomV11(dbName)
        val dao1 = db1.mathDao()
        val repo1 = MathRepository(dao1)
        val repo2 = MathRepository(dao1) // Separate repository instance sharing companion dailyStudyWriteMutex & @Transaction

        val fixedTs = 1_764_550_000_000L
        val dateKey = MathRepository.todayDateKey(fixedTs)

        // Configure daily study targets first
        repo1.updateDailyStudyTargets(targetQuestions = 40, targetMinutes = 45, timestampMs = fixedTs)

        // 12 concurrent workers across repo1, repo2, direct DAO daily delta, and Study Timer 2.0 flush
        // - Workers 0..3: repo1.recordDailyStudyDelta (+5 q, +4 c, +1 w, +20s, +1 practice)
        // - Workers 4..7: repo2.recordDailyStudyDelta (+5 q, +4 c, +1 w, +20s, +1 practice)
        // - Workers 8..9: dao.recordDailyStudyDeltaTransaction (+5 q, +4 c, +1 w, +20s, +1 practice)
        // - Workers 10..11: competing Study Timer flush for SAME operationId (+35s, +1 session -> must apply strictly once!)
        val sharedTimerOp = StudyTimerFlushOperation(
            operationId = "c03_timer_conc_op_1",
            studyDateKey = dateKey,
            pendingSeconds = 35,
            sessionId = "timer_conc_sess_1",
            completedSessionsDelta = 1,
            createdAtEpochMs = fixedTs + 100L
        )
        runConcurrentWorkers(workerCount = 12) { idx ->
            when (idx) {
                in 0..3 -> repo1.recordDailyStudyDelta(5, 4, 1, 20, 0, 1, timestampMs = fixedTs + idx, dateKeyOverride = dateKey)
                in 4..7 -> repo2.recordDailyStudyDelta(5, 4, 1, 20, 0, 1, timestampMs = fixedTs + idx, dateKeyOverride = dateKey)
                in 8..9 -> dao1.recordDailyStudyDeltaTransaction(dateKey, 5, 4, 1, 20, 0, 1, timestampMs = fixedTs + idx)
                else -> {
                    try {
                        repo1.applyStudyTimerFlushOperation(sharedTimerOp, timestampMs = fixedTs + 500L)
                    } catch (ise: IllegalStateException) {
                        if (ise.message?.contains("Duplicate Study Timer flush receipt") != true) throw ise
                    }
                }
            }
        }

        // Complete an idempotent practice session twice with the same sessionId (+10 q, +9 c, +1 w, +60s, +1 practice)
        val firstSessionCommit = repo1.completePracticeSessionAtomically(
            sessionId = "c03_practice_sess_1",
            quizScoreTopicId = "ALGEBRA",
            quizScoreTitleBn = "বীজগণিত",
            quizScoreValue = 9,
            totalQuestions = 10,
            percentage = 90,
            learnedProgressItemId = "practice_topic_algebra",
            moduleType = "PRACTICE_LAB",
            categoryId = "ALGEBRA",
            categoryTitleBn = "বীজগণিত",
            difficulty = "MEDIUM",
            mode = "PRACTICE",
            sessionScore = 9,
            correctCount = 9,
            wrongCount = 1,
            durationSeconds = 60L,
            highestStreak = 5,
            nowMs = fixedTs + 1000L
        )
        val duplicateSessionCommit = repo2.completePracticeSessionAtomically(
            sessionId = "c03_practice_sess_1",
            quizScoreTopicId = "ALGEBRA",
            quizScoreTitleBn = "বীজগণিত",
            quizScoreValue = 9,
            totalQuestions = 10,
            percentage = 90,
            learnedProgressItemId = "practice_topic_algebra",
            moduleType = "PRACTICE_LAB",
            categoryId = "ALGEBRA",
            categoryTitleBn = "বীজগণিত",
            difficulty = "MEDIUM",
            mode = "PRACTICE",
            sessionScore = 9,
            correctCount = 9,
            wrongCount = 1,
            durationSeconds = 60L,
            highestStreak = 5,
            nowMs = fixedTs + 2000L
        )
        assertTrue(firstSessionCommit)
        assertFalse("Duplicate sessionId must be idempotently ignored", duplicateSessionCommit)

        // Verify __session_receipt__ is excluded from getAllProgress()
        val visibleProgress = dao1.getAllProgress().first()
        assertTrue(
            "__session_receipt__ rows must remain hidden from getAllProgress()",
            visibleProgress.none { it.itemId.startsWith("__session_receipt__") }
        )
        assertTrue(visibleProgress.any { it.itemId == "practice_topic_algebra" && it.isLearned })

        // Write Book/Formula/Profile state to also verify file-backed persistence across close & reopen
        repo1.recordFormulaMastery("c03_reopen_formula", "geometry", "MASTERED", nowMs = fixedTs)
        repo1.upsertBookLessonProgress("class_8", 1, "1.1", isCompleted = true, miniCheckPassed = true, timeSpentDeltaSeconds = 40, nowMs = fixedTs)

        val expectedQuestions = (10 * 5) + 10 // 60
        val expectedCorrect = (10 * 4) + 9   // 49
        val expectedWrong = (10 * 1) + 1     // 11
        val expectedSeconds = (10 * 20) + 35 + 60 // 295
        val expectedPracticeSessions = 10 + 1 + 1 // 12

        val dayBeforeClose = dao1.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(expectedQuestions, dayBeforeClose.questionsAttempted)
        assertEquals(expectedCorrect, dayBeforeClose.correctCount)
        assertEquals(expectedWrong, dayBeforeClose.wrongCount)
        assertEquals(expectedSeconds, dayBeforeClose.studyTimeSeconds)
        assertEquals(expectedPracticeSessions, dayBeforeClose.practiceSessionsCompleted)
        assertEquals(40, dayBeforeClose.dailyTargetQuestions)
        assertEquals(45, dayBeforeClose.dailyTargetMinutes)
        assertEquals(1, dao1.getAllStudyTimerFlushReceipts().size)

        assertSqliteIntegrityClean(db1.openHelper.writableDatabase)
        db1.close()

        // Reopen file-backed database and verify durability + SQLite integrity
        val db2 = openRoomV11(dbName)
        val dao2 = db2.mathDao()
        val dayAfterReopen = dao2.getDailyStudyActivityByDate(dateKey)!!
        assertEquals(expectedQuestions, dayAfterReopen.questionsAttempted)
        assertEquals(expectedCorrect, dayAfterReopen.correctCount)
        assertEquals(expectedWrong, dayAfterReopen.wrongCount)
        assertEquals(expectedSeconds, dayAfterReopen.studyTimeSeconds)
        assertEquals(expectedPracticeSessions, dayAfterReopen.practiceSessionsCompleted)
        assertEquals(40, dayAfterReopen.dailyTargetQuestions)
        assertEquals(45, dayAfterReopen.dailyTargetMinutes)
        assertNotNull(dao2.getStudyTimerFlushReceiptById("c03_timer_conc_op_1"))
        assertEquals(1, dao2.getFormulaMasteryById("c03_reopen_formula")?.practiceCount)
        assertEquals(40, dao2.getBookLessonProgressByKey("class_8:1:1.1")?.timeSpentSeconds)
        assertSqliteIntegrityClean(db2.openHelper.writableDatabase)
    }
}
