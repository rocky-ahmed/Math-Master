package com.example

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MathDatabase
import com.example.data.model.BcsGoalCreditRecordEntity
import com.example.data.model.ExamAttemptEntity
import com.example.data.model.StudyTimerFlushOperation
import com.example.data.repository.MathRepository
import com.example.math.BcsGoalCreditLedgerTxnResult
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
class RoomV11EndToEndMigrationIntegrityTest {

    private lateinit var app: Application
    private val createdTempDbNames = mutableListOf<String>()

    private val expectedV11Tables = setOf(
        "bookmarks",
        "quiz_scores",
        "user_progress",
        "practice_history",
        "topic_analytics",
        "recent_formulas",
        "exam_attempts",
        "solver_history",
        "daily_study_activity",
        "book_lesson_progress",
        "book_reading_state",
        "book_notes",
        "book_mistakes",
        "book_spaced_revision",
        "bcs_user_profile",
        "bcs_topic_progress",
        "bcs_mistake_notebook",
        "bcs_study_goals",
        "unified_mistake_notebook",
        "formula_mastery_state",
        "study_timer_flush_receipts",
        "bcs_goal_credit_records"
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        createdTempDbNames.clear()
    }

    @After
    fun tearDown() {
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
        return Room.databaseBuilder(app, MathDatabase::class.java, dbName)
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
    }

    private fun createV1TablesOn(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bookmarks` (
                `id` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `titleBn` TEXT NOT NULL,
                `subtitleBn` TEXT NOT NULL,
                `detailBn` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `quiz_scores` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `topic` TEXT NOT NULL,
                `topicTitleBn` TEXT NOT NULL,
                `score` INTEGER NOT NULL,
                `totalQuestions` INTEGER NOT NULL,
                `percentage` INTEGER NOT NULL,
                `timestamp` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `user_progress` (
                `itemId` TEXT NOT NULL,
                `isLearned` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`itemId`)
            )
            """.trimIndent()
        )
    }

    private data class ColumnMeta(
        val type: String,
        val notNull: Int,
        val pk: Int
    )

    private fun readTableColumns(sqlite: SupportSQLiteDatabase, tableName: String): Map<String, ColumnMeta> {
        val columns = linkedMapOf<String, ColumnMeta>()
        sqlite.query("PRAGMA table_info(`$tableName`)").use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1)
                val type = c.getString(2)
                val notNull = c.getInt(3)
                val pk = c.getInt(5)
                columns[name] = ColumnMeta(type = type, notNull = notNull, pk = pk)
            }
        }
        return columns
    }

    private fun readTableIndexes(sqlite: SupportSQLiteDatabase, tableName: String): Set<String> {
        val indexes = linkedSetOf<String>()
        sqlite.query("PRAGMA index_list(`$tableName`)").use { c ->
            while (c.moveToNext()) {
                indexes.add(c.getString(1))
            }
        }
        return indexes
    }

    private fun assertV11SqliteIntegrityAndMetadata(sqlite: SupportSQLiteDatabase) {
        assertEquals(11, sqlite.version)

        sqlite.query("PRAGMA integrity_check").use { c ->
            assertTrue("PRAGMA integrity_check must return a row", c.moveToFirst())
            assertEquals("ok", c.getString(0).lowercase())
        }

        sqlite.query("PRAGMA foreign_key_check").use { c ->
            assertEquals("PRAGMA foreign_key_check must return 0 violations", 0, c.count)
        }

        val actualTables = linkedSetOf<String>()
        sqlite.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            while (c.moveToNext()) {
                actualTables.add(c.getString(0))
            }
        }
        assertEquals(22, expectedV11Tables.size)
        expectedV11Tables.forEach { expected ->
            assertTrue("Missing expected v11 table '$expected' in $actualTables", actualTables.contains(expected))
        }

        // Verify Room master table identity hash matches MathDatabase_Impl (Room 2.7.0 v11)
        sqlite.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { c ->
            assertTrue("room_master_table row 42 must exist", c.moveToFirst())
            assertEquals("bed23d5de964c1112800083b01973f88", c.getString(0))
        }

        // Verify key primary keys and secondary indexes across v1, v8, v9, v10, v11 tables
        val bookmarksCols = readTableColumns(sqlite, "bookmarks")
        assertEquals(ColumnMeta("TEXT", 1, 1), bookmarksCols["id"])
        val bookmarkIndexes = readTableIndexes(sqlite, "bookmarks")
        assertTrue(bookmarkIndexes.contains("index_bookmarks_timestamp"))
        assertTrue(bookmarkIndexes.contains("index_bookmarks_category"))

        val quizCols = readTableColumns(sqlite, "quiz_scores")
        assertEquals(ColumnMeta("INTEGER", 1, 1), quizCols["id"])
        val quizIndexes = readTableIndexes(sqlite, "quiz_scores")
        assertTrue(quizIndexes.contains("index_quiz_scores_timestamp"))
        assertTrue(quizIndexes.contains("index_quiz_scores_topic"))

        val progressCols = readTableColumns(sqlite, "user_progress")
        assertEquals(ColumnMeta("TEXT", 1, 1), progressCols["itemId"])
        assertTrue(readTableIndexes(sqlite, "user_progress").contains("index_user_progress_isLearned"))

        val examCols = readTableColumns(sqlite, "exam_attempts")
        assertEquals(ColumnMeta("TEXT", 1, 1), examCols["attemptId"])
        assertEquals(ColumnMeta("INTEGER", 0, 0), examCols["completedAt"])
        assertEquals(ColumnMeta("TEXT", 1, 0), examCols["examProfileId"])
        val examIndexes = readTableIndexes(sqlite, "exam_attempts")
        assertTrue(examIndexes.contains("index_exam_attempts_status"))
        assertTrue(examIndexes.contains("index_exam_attempts_startedAt"))
        assertTrue(examIndexes.contains("index_exam_attempts_examType"))
        assertTrue(examIndexes.contains("index_exam_attempts_examProfileId"))

        val readingCols = readTableColumns(sqlite, "book_reading_state")
        assertEquals(ColumnMeta("TEXT", 1, 1), readingCols["bookId"])
        assertEquals(ColumnMeta("TEXT", 1, 0), readingCols["preferredViewMode"])
        assertEquals(ColumnMeta("REAL", 1, 0), readingCols["lastZoomScale"])
        assertEquals(ColumnMeta("TEXT", 1, 0), readingCols["activeEditionId"])

        val profileCols = readTableColumns(sqlite, "bcs_user_profile")
        assertEquals(ColumnMeta("TEXT", 1, 1), profileCols["profileId"])
        assertEquals(ColumnMeta("INTEGER", 0, 0), profileCols["targetCompletionEpochMs"])
        assertEquals(ColumnMeta("INTEGER", 0, 0), profileCols["officialExamDateEpochMs"])
        assertEquals(ColumnMeta("TEXT", 1, 0), profileCols["preparationLevel"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), profileCols["weeklyTargetTopics"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), profileCols["weeklyTargetMocks"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), profileCols["targetAccuracyPercent"])

        val bcsTopicCols = readTableColumns(sqlite, "bcs_topic_progress")
        assertEquals(ColumnMeta("TEXT", 1, 1), bcsTopicCols["topicId"])
        assertEquals(ColumnMeta("TEXT", 1, 0), bcsTopicCols["examProfileId"])
        assertTrue(readTableIndexes(sqlite, "bcs_topic_progress").contains("index_bcs_topic_progress_examProfileId"))

        val bcsMistakeCols = readTableColumns(sqlite, "bcs_mistake_notebook")
        assertEquals(ColumnMeta("TEXT", 1, 1), bcsMistakeCols["questionId"])
        assertEquals(ColumnMeta("TEXT", 1, 0), bcsMistakeCols["examProfileId"])
        assertTrue(readTableIndexes(sqlite, "bcs_mistake_notebook").contains("index_bcs_mistake_notebook_examProfileId"))

        val bcsGoalCols = readTableColumns(sqlite, "bcs_study_goals")
        assertEquals(ColumnMeta("TEXT", 1, 1), bcsGoalCols["goalKey"])
        val bcsGoalIndexes = readTableIndexes(sqlite, "bcs_study_goals")
        assertTrue(bcsGoalIndexes.contains("index_bcs_study_goals_examProfileId_dateKey"))
        assertTrue(bcsGoalIndexes.contains("index_bcs_study_goals_updatedAt"))

        // v10 table: study_timer_flush_receipts
        val receiptCols = readTableColumns(sqlite, "study_timer_flush_receipts")
        assertEquals(7, receiptCols.size)
        assertEquals(ColumnMeta("TEXT", 1, 1), receiptCols["operationId"])
        assertEquals(ColumnMeta("TEXT", 1, 0), receiptCols["studyDateKey"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), receiptCols["pendingSeconds"])
        assertEquals(ColumnMeta("TEXT", 1, 0), receiptCols["sessionId"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), receiptCols["completedSessionsDelta"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), receiptCols["createdAtEpochMs"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), receiptCols["appliedAtEpochMs"])
        val receiptIndexes = readTableIndexes(sqlite, "study_timer_flush_receipts")
        assertTrue(receiptIndexes.contains("index_study_timer_flush_receipts_studyDateKey"))
        assertTrue(receiptIndexes.contains("index_study_timer_flush_receipts_appliedAtEpochMs"))

        // v11 table: bcs_goal_credit_records
        val ledgerCols = readTableColumns(sqlite, "bcs_goal_credit_records")
        assertEquals(10, ledgerCols.size)
        assertEquals(ColumnMeta("TEXT", 1, 1), ledgerCols["attemptId"])
        assertEquals(ColumnMeta("TEXT", 1, 0), ledgerCols["examProfileId"])
        assertEquals(ColumnMeta("TEXT", 1, 0), ledgerCols["targetDateKey"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), ledgerCols["questionsDelta"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), ledgerCols["studyTimeMinutesDelta"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), ledgerCols["mockExamsDelta"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), ledgerCols["revisionsDelta"])
        assertEquals(ColumnMeta("TEXT", 1, 0), ledgerCols["status"])
        assertEquals(ColumnMeta("INTEGER", 1, 0), ledgerCols["createdAtMs"])
        assertEquals(ColumnMeta("INTEGER", 0, 0), ledgerCols["creditedAtMs"])
        val ledgerIndexes = readTableIndexes(sqlite, "bcs_goal_credit_records")
        assertTrue(ledgerIndexes.contains("index_bcs_goal_credit_records_status_createdAtMs"))
        assertTrue(ledgerIndexes.contains("index_bcs_goal_credit_records_examProfileId_targetDateKey"))
    }

    // =========================================================================
    // TEST A: Populated v1 database opened directly through Room v11
    // =========================================================================
    @Test
    fun testA_populatedV1Database_migratesEndToEndThroughRoomToV11_andPreservesAllLegacyRecords() = runBlocking {
        val dbName = registerTempDb("c03_e2e_v1_to_v11_${System.nanoTime()}.db")

        // Create genuine SQLite version 1 database with ONLY the 3 v1 tables and NO pre-executed migrations
        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createV1TablesOn(db)
                        db.execSQL(
                            "INSERT INTO `bookmarks` (`id`, `category`, `titleBn`, `subtitleBn`, `detailBn`, `timestamp`) " +
                                "VALUES ('bm_v1_table_12', 'TABLE', '১২ এর নামতা', 'গুণ ও নামতা', '১২ × ১২ = ১৪৪', 1700000100000)"
                        )
                        db.execSQL(
                            "INSERT INTO `bookmarks` (`id`, `category`, `titleBn`, `subtitleBn`, `detailBn`, `timestamp`) " +
                                "VALUES ('bm_v1_formula_sq', 'FORMULA', '(a+b)² সূত্র', 'বীজগণিত', 'a² + 2ab + b²', 1700000200000)"
                        )
                        db.execSQL(
                            "INSERT INTO `quiz_scores` (`id`, `topic`, `topicTitleBn`, `score`, `totalQuestions`, `percentage`, `timestamp`) " +
                                "VALUES (1, 'TABLES', 'নামতা কুইজ', 9, 10, 90, 1700000300000)"
                        )
                        db.execSQL(
                            "INSERT INTO `quiz_scores` (`id`, `topic`, `topicTitleBn`, `score`, `totalQuestions`, `percentage`, `timestamp`) " +
                                "VALUES (2, 'PRIME', 'মৌলিক সংখ্যা কুইজ', 10, 10, 100, 1700000400000)"
                        )
                        db.execSQL(
                            "INSERT INTO `user_progress` (`itemId`, `isLearned`, `updatedAt`) " +
                                "VALUES ('table_12', 1, 1700000500000)"
                        )
                        db.execSQL(
                            "INSERT INTO `user_progress` (`itemId`, `isLearned`, `updatedAt`) " +
                                "VALUES ('prime_1_100', 0, 1700000600000)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        try {
            val rawV1 = v1Helper.writableDatabase
            assertEquals("Legacy fixture must start at user_version = 1", 1, rawV1.version)
        } finally {
            v1Helper.close()
        }

        // Open directly with Room v11 so Room executes MIGRATION_1_2 .. MIGRATION_10_11 + onValidateSchema
        val roomDb = openRoomV11(dbName)
        try {
            val sqlite = roomDb.openHelper.writableDatabase
            assertV11SqliteIntegrityAndMetadata(sqlite)

            val dao = roomDb.mathDao()
            val bookmarks = dao.getAllBookmarks().first()
            assertEquals(2, bookmarks.size)
            val bmFormula = bookmarks.first { it.id == "bm_v1_formula_sq" }
            assertEquals("FORMULA", bmFormula.category)
            assertEquals("(a+b)² সূত্র", bmFormula.titleBn)
            assertEquals("বীজগণিত", bmFormula.subtitleBn)
            assertEquals("a² + 2ab + b²", bmFormula.detailBn)
            assertEquals(1700000200000L, bmFormula.timestamp)

            val bmTable = bookmarks.first { it.id == "bm_v1_table_12" }
            assertEquals("TABLE", bmTable.category)
            assertEquals("১২ × ১২ = ১৪৪", bmTable.detailBn)

            val quizScores = dao.getAllQuizScores().first()
            assertEquals(2, quizScores.size)
            val qsPrime = quizScores.first { it.id == 2 }
            assertEquals("PRIME", qsPrime.topic)
            assertEquals("মৌলিক সংখ্যা কুইজ", qsPrime.topicTitleBn)
            assertEquals(10, qsPrime.score)
            assertEquals(10, qsPrime.totalQuestions)
            assertEquals(100, qsPrime.percentage)
            assertEquals(1700000400000L, qsPrime.timestamp)

            val qsTable = quizScores.first { it.id == 1 }
            assertEquals("TABLES", qsTable.topic)
            assertEquals(9, qsTable.score)
            assertEquals(90, qsTable.percentage)

            val progress = dao.getAllProgress().first()
            assertEquals(2, progress.size)
            val pTable12 = progress.first { it.itemId == "table_12" }
            assertTrue(pTable12.isLearned)
            assertEquals(1700000500000L, pTable12.updatedAt)
            val pPrime = progress.first { it.itemId == "prime_1_100" }
            assertFalse(pPrime.isLearned)
            assertEquals(1700000600000L, pPrime.updatedAt)

            // Verify Study Timer 2.0 flush storage works on migrated v1 -> v11 DB
            val repo = MathRepository(dao)
            val flushOp = StudyTimerFlushOperation(
                operationId = "e2e-v1-flush-op-1",
                studyDateKey = "2026-11-30",
                pendingSeconds = 45,
                sessionId = "sess-v1-1",
                completedSessionsDelta = 1,
                createdAtEpochMs = 1764500000000L
            )
            assertTrue(repo.applyStudyTimerFlushOperation(flushOp, timestampMs = 1764500001000L))
            assertFalse(repo.applyStudyTimerFlushOperation(flushOp, timestampMs = 1764500002000L))
            val dayRow = dao.getDailyStudyActivityByDate("2026-11-30")
            assertNotNull(dayRow)
            assertEquals(45, dayRow!!.studyTimeSeconds)
            assertEquals(1, dayRow.practiceSessionsCompleted)
            assertEquals(1, dao.getAllStudyTimerFlushReceipts().size)
        } finally {
            roomDb.close()
        }

        // Close and reopen same DB name, reconfirm version 11, integrity_check, and preserved records
        val reopenedDb = openRoomV11(dbName)
        try {
            val reopenedSqlite = reopenedDb.openHelper.writableDatabase
            assertV11SqliteIntegrityAndMetadata(reopenedSqlite)
            val dao = reopenedDb.mathDao()
            assertEquals(2, dao.getAllBookmarks().first().size)
            assertEquals(2, dao.getAllQuizScores().first().size)
            assertEquals(2, dao.getAllProgress().first().size)
            assertEquals(45, dao.getDailyStudyActivityByDate("2026-11-30")?.studyTimeSeconds)
            assertEquals(1, dao.getAllStudyTimerFlushReceipts().size)
        } finally {
            reopenedDb.close()
        }
    }

    // =========================================================================
    // TEST B: Populated v7 database upgraded through Room to v11
    // =========================================================================
    @Test
    fun testB_populatedV7Database_migratesThroughRoomToV11_backfillsDefaultsAndPreservesProfileCompatibility() = runBlocking {
        val dbName = registerTempDb("c03_e2e_v7_to_v11_${System.nanoTime()}.db")

        // Build genuine v7 SQLite schema using v1 tables + MIGRATION_1_2..MIGRATION_6_7
        val v7Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createV1TablesOn(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        try {
            val rawDb = v7Helper.writableDatabase
            MathDatabase.MIGRATION_1_2.migrate(rawDb)
            MathDatabase.MIGRATION_2_3.migrate(rawDb)
            MathDatabase.MIGRATION_3_4.migrate(rawDb)
            MathDatabase.MIGRATION_4_5.migrate(rawDb)
            MathDatabase.MIGRATION_5_6.migrate(rawDb)
            MathDatabase.MIGRATION_6_7.migrate(rawDb)

            // Seed v7 rows across tables affected by MIGRATION_7_8 plus core user activity tables
            rawDb.execSQL(
                "INSERT INTO `bookmarks` VALUES ('bm_v7_1', 'BCS_PREP', 'শতকরা শর্টকাট', 'পাটিগণিত', 'x% = x/100', 1760000001000)"
            )
            rawDb.execSQL(
                "INSERT INTO `quiz_scores` (`id`, `topic`, `topicTitleBn`, `score`, `totalQuestions`, `percentage`, `timestamp`) " +
                    "VALUES (11, 'ALGEBRA', 'বীজগণিত মক', 8, 10, 80, 1760000002000)"
            )
            rawDb.execSQL(
                "INSERT INTO `daily_study_activity` VALUES ('2026-11-10', 30, 24, 6, 720, 1, 2, 25, 20, 1760000003000)"
            )

            // 1. exam_attempts (30 v7 columns, no examProfileId)
            rawDb.execSQL(
                """
                INSERT INTO `exam_attempts` (
                    `attemptId`, `examTitleBn`, `examType`, `selectedTopicsCsv`, `difficulty`, `questionType`,
                    `totalQuestions`, `durationLimitSeconds`, `marksPerCorrect`, `negativeMarksPerWrong`,
                    `status`, `currentQuestionIndex`, `elapsedSeconds`, `remainingSeconds`,
                    `questionsJson`, `answersJson`, `markedForReviewCsv`, `visitedIndicesCsv`, `questionTimeSecondsJson`,
                    `correctCount`, `wrongCount`, `unansweredCount`, `earnedMarks`, `negativeMarksDeducted`,
                    `finalScore`, `percentage`, `accuracyPercent`, `startedAt`, `updatedAt`, `completedAt`
                ) VALUES (
                    'exam_v7_hist_001', '৪৬তম বিসিএস প্রস্তুতি', 'BCS_PRELIMINARY_MOCK', 'arithmetic,algebra', 'medium', 'mcq',
                    20, 1200, 1.0, 0.5,
                    'COMPLETED', 19, 910, 290,
                    '[]', '{}', '3,7', '0,1,2,3', '{}',
                    16, 2, 2, 16.0, 1.0,
                    15.0, 75.0, 88.89, 1760000100000, 1760001010000, 1760001010000
                )
                """.trimIndent()
            )

            // 2. book_reading_state (9 v7 columns, no preferredViewMode/lastZoomScale/activeEditionId)
            rawDb.execSQL(
                "INSERT INTO `book_reading_state` VALUES ('CLASS_7', 4, 'c7_ch4_l2', 'QUIZ', 68, 74, 35, '12,68', 1760000200000)"
            )

            // 3. bcs_user_profile (9 v7 columns, no preparationLevel/weeklyTargetTopics/weeklyTargetMocks/targetAccuracyPercent)
            rawDb.execSQL(
                "INSERT INTO `bcs_user_profile` VALUES ('active_profile', 'BCS_50TH_PRELIM_2025', 1, 3, 45, 30, 1770000000000, NULL, 1760000300000)"
            )

            // 4. bcs_topic_progress (9 v7 columns, un-prefixed topicId, no examProfileId)
            rawDb.execSQL(
                "INSERT INTO `bcs_topic_progress` VALUES ('bcs_arith_pct', 'MATH', 1, 1, 14, 12, 420, 86, 1760000400000)"
            )

            // 5. bcs_mistake_notebook (15 v7 columns, un-prefixed questionId, no examProfileId)
            rawDb.execSQL(
                "INSERT INTO `bcs_mistake_notebook` VALUES " +
                    "('q_bcs_v7_legacy_1', 'MATH', 'bcs_arith_pct', 'একটি সংখ্যার ২০% = ৩০ হলে সংখ্যাটি কত?', '১২০', '১৫০', '৩০ / ০.২০ = ১৫০', '২০% = ১/৫', '৪৫তম বিসিএস', 2, 0, 0, 1760086800000, 0, 1760000500000)"
            )

            rawDb.version = 7
            assertEquals(7, rawDb.version)
        } finally {
            v7Helper.close()
        }

        // Open directly through Room v11 -> Room runs MIGRATION_7_8 .. MIGRATION_10_11 + onValidateSchema
        val roomDb = openRoomV11(dbName)
        try {
            val sqlite = roomDb.openHelper.writableDatabase
            assertV11SqliteIntegrityAndMetadata(sqlite)

            val dao = roomDb.mathDao()

            // Verify MIGRATION_7_8 backfilled exam_attempts.examProfileId = '' and preserved attempt fields
            val exam = dao.getExamAttemptById("exam_v7_hist_001")
            assertNotNull(exam)
            assertEquals("", exam!!.examProfileId)
            assertEquals("COMPLETED", exam.status)
            assertEquals(16, exam.correctCount)
            assertEquals(15.0, exam.finalScore, 0.001)
            assertEquals(1760001010000L, exam.completedAt)

            // Verify MIGRATION_7_8 backfilled book_reading_state defaults and preserved legacy values
            val reading = dao.getBookReadingStateByBookId("CLASS_7")
            assertNotNull(reading)
            assertEquals(4, reading!!.lastChapterNumber)
            assertEquals("c7_ch4_l2", reading.lastLessonId)
            assertEquals(68, reading.lastPrintedPage)
            assertEquals("12,68", reading.bookmarkedPagesCsv)
            assertEquals("STRUCTURED", reading.preferredViewMode)
            assertEquals(1.0f, reading.lastZoomScale, 0.0001f)
            assertEquals("NCTB_2026_STANDARD", reading.activeEditionId)

            // Verify MIGRATION_7_8 backfilled bcs_user_profile target defaults and preserved nullability
            val profile = dao.getBcsUserProfile("active_profile")
            assertNotNull(profile)
            assertEquals("BCS_50TH_PRELIM_2025", profile!!.selectedExamProfileId)
            assertTrue(profile.onboardingCompleted)
            assertEquals(45, profile.dailyTargetMinutes)
            assertEquals(30, profile.dailyTargetQuestions)
            assertEquals(1770000000000L, profile.targetCompletionEpochMs)
            assertNull(profile.officialExamDateEpochMs)
            assertEquals("BEGINNER", profile.preparationLevel)
            assertEquals(3, profile.weeklyTargetTopics)
            assertEquals(1, profile.weeklyTargetMocks)
            assertEquals(75, profile.targetAccuracyPercent)

            // Verify MIGRATION_7_8 backfilled bcs_topic_progress.examProfileId & belongsToProfile semantics
            val topicProg = dao.getBcsTopicProgressById("bcs_arith_pct")
            assertNotNull(topicProg)
            assertEquals("BCS_50TH_PRELIM_2025", topicProg!!.examProfileId)
            assertEquals("bcs_arith_pct", topicProg.rawTopicId)
            assertEquals(86, topicProg.masteryPercent)
            assertTrue(topicProg.belongsToProfile("BCS_50TH_PRELIM_2025"))
            assertFalse(topicProg.belongsToProfile("BCS_WRITTEN_008_MATH"))
            assertEquals(1, dao.getBcsTopicProgressByProfile("BCS_50TH_PRELIM_2025").first().size)
            assertEquals(0, dao.getBcsTopicProgressByProfile("BCS_WRITTEN_008_MATH").first().size)

            // Verify MIGRATION_7_8 backfilled bcs_mistake_notebook.examProfileId & belongsToProfile semantics
            val mistake = dao.getBcsMistakeById("q_bcs_v7_legacy_1")
            assertNotNull(mistake)
            assertEquals("BCS_50TH_PRELIM_2025", mistake!!.examProfileId)
            assertEquals("q_bcs_v7_legacy_1", mistake.rawQuestionId)
            assertEquals(2, mistake.mistakeCount)
            assertTrue(mistake.belongsToProfile("BCS_50TH_PRELIM_2025"))
            assertFalse(mistake.belongsToProfile("BCS_WRITTEN_008_MATH"))
            assertEquals(1, dao.getBcsMistakesByProfile("BCS_50TH_PRELIM_2025").first().size)

            // Verify MIGRATION_8_9 bookmarks/quiz_scores survived and daily_study_activity survived
            assertEquals(1, dao.getAllBookmarks().first().size)
            assertEquals(1, dao.getAllQuizScores().first().size)
            val daily = dao.getDailyStudyActivityByDate("2026-11-10")
            assertNotNull(daily)
            assertEquals(720, daily!!.studyTimeSeconds)
            assertEquals(2, daily.practiceSessionsCompleted)
        } finally {
            roomDb.close()
        }

        // Reopen DB and reconfirm v11 + preserved MIGRATION_7_8 defaults and legacy rows
        val reopenedDb = openRoomV11(dbName)
        try {
            assertV11SqliteIntegrityAndMetadata(reopenedDb.openHelper.writableDatabase)
            val dao = reopenedDb.mathDao()
            assertEquals("NCTB_2026_STANDARD", dao.getBookReadingStateByBookId("CLASS_7")?.activeEditionId)
            assertEquals("BEGINNER", dao.getBcsUserProfile("active_profile")?.preparationLevel)
            assertEquals("BCS_50TH_PRELIM_2025", dao.getBcsTopicProgressById("bcs_arith_pct")?.examProfileId)
            assertEquals("BCS_50TH_PRELIM_2025", dao.getBcsMistakeById("q_bcs_v7_legacy_1")?.examProfileId)
            assertEquals(720, dao.getDailyStudyActivityByDate("2026-11-10")?.studyTimeSeconds)
        } finally {
            reopenedDb.close()
        }
    }

    // =========================================================================
    // TEST C: Populated v8 database upgraded through Room to v11
    // =========================================================================
    @Test
    fun testC_populatedV8Database_migratesThroughRoomToV11_createsV10V11LedgersAndPreservesTransactionalPersistence() = runBlocking {
        val dbName = registerTempDb("c03_e2e_v8_to_v11_${System.nanoTime()}.db")

        // Build genuine v8 SQLite schema using v1 tables + MIGRATION_1_2..MIGRATION_7_8
        val v8Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createV1TablesOn(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        try {
            val rawDb = v8Helper.writableDatabase
            MathDatabase.MIGRATION_1_2.migrate(rawDb)
            MathDatabase.MIGRATION_2_3.migrate(rawDb)
            MathDatabase.MIGRATION_3_4.migrate(rawDb)
            MathDatabase.MIGRATION_4_5.migrate(rawDb)
            MathDatabase.MIGRATION_5_6.migrate(rawDb)
            MathDatabase.MIGRATION_6_7.migrate(rawDb)
            MathDatabase.MIGRATION_7_8.migrate(rawDb)

            // Seed realistic historical v8 records across v1, v4, v5, v8 tables
            rawDb.execSQL(
                "INSERT INTO `bookmarks` VALUES ('bm_v8_geom', 'FORMULA_LIBRARY', 'পিথাগোরাসের উপপাদ্য', 'জ্যামিতি', 'a² + b² = c²', 1762000001000)"
            )
            rawDb.execSQL(
                "INSERT INTO `quiz_scores` (`id`, `topic`, `topicTitleBn`, `score`, `totalQuestions`, `percentage`, `timestamp`) " +
                    "VALUES (21, 'GEOMETRY', 'জ্যামিতি কুইজ', 9, 10, 90, 1762000002000)"
            )
            rawDb.execSQL(
                "INSERT INTO `daily_study_activity` VALUES ('2026-11-20', 20, 17, 3, 500, 1, 2, 20, 15, 1762000003000)"
            )
            rawDb.execSQL(
                "INSERT INTO `book_reading_state` VALUES ('CLASS_8', 5, 'c8_ch5_l1', 'CONCEPT', 92, 99, 40, '15,92', 1762000004000, 'PDF', 1.5, 'NCTB_2026_STANDARD')"
            )
            rawDb.execSQL(
                "INSERT INTO `bcs_user_profile` VALUES ('active_profile', 'BCS_WRITTEN_008_MATH', 1, 4, 60, 35, 1775000000000, 1776000000000, 1762000005000, 'INTERMEDIATE', 5, 2, 85)"
            )
            rawDb.execSQL(
                """
                INSERT INTO `exam_attempts` (
                    `attemptId`, `examTitleBn`, `examType`, `selectedTopicsCsv`, `difficulty`, `questionType`,
                    `totalQuestions`, `durationLimitSeconds`, `marksPerCorrect`, `negativeMarksPerWrong`,
                    `status`, `currentQuestionIndex`, `elapsedSeconds`, `remainingSeconds`,
                    `questionsJson`, `answersJson`, `markedForReviewCsv`, `visitedIndicesCsv`, `questionTimeSecondsJson`,
                    `correctCount`, `wrongCount`, `unansweredCount`, `earnedMarks`, `negativeMarksDeducted`,
                    `finalScore`, `percentage`, `accuracyPercent`, `startedAt`, `updatedAt`, `completedAt`, `examProfileId`
                ) VALUES (
                    'exam_v8_hist_written', 'লিখিত গণিত মক', 'BCS_PRELIMINARY_MOCK', 'calculus', 'hard', 'mcq',
                    15, 900, 1.0, 0.25,
                    'COMPLETED', 14, 615, 285,
                    '[]', '{}', '', '0,1', '{}',
                    12, 2, 1, 12.0, 0.5,
                    11.5, 76.67, 85.71, 1762000100000, 1762000715000, 1762000715000, 'BCS_WRITTEN_008_MATH'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                "INSERT INTO `bcs_study_goals` VALUES ('BCS_50TH_PRELIM_2025_2026-11-20', 'BCS_50TH_PRELIM_2025', '2026-11-20', 2, 18, 1, 25, 1, 1762000800000)"
            )
            rawDb.execSQL(
                "INSERT INTO `bcs_study_goals` VALUES ('BCS_WRITTEN_008_MATH_2026-11-20', 'BCS_WRITTEN_008_MATH', '2026-11-20', 1, 14, 2, 30, 1, 1762000900000)"
            )

            rawDb.version = 8
            assertEquals(8, rawDb.version)
        } finally {
            v8Helper.close()
        }

        // Open directly through Room v11 -> Room executes MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11 + onValidateSchema
        val roomDb = openRoomV11(dbName)
        try {
            val sqlite = roomDb.openHelper.writableDatabase
            assertV11SqliteIntegrityAndMetadata(sqlite)

            val dao = roomDb.mathDao()
            val repo = MathRepository(dao)

            // Verify historical v8 records survived untouched
            val bm = dao.getAllBookmarks().first().single()
            assertEquals("bm_v8_geom", bm.id)
            assertEquals("FORMULA_LIBRARY", bm.category)

            val qs = dao.getAllQuizScores().first().single()
            assertEquals(21, qs.id)
            assertEquals("GEOMETRY", qs.topic)
            assertEquals(90, qs.percentage)

            val reading = dao.getBookReadingStateByBookId("CLASS_8")!!
            assertEquals("PDF", reading.preferredViewMode)
            assertEquals(1.5f, reading.lastZoomScale, 0.0001f)
            assertEquals(92, reading.lastPrintedPage)

            val profile = dao.getBcsUserProfile("active_profile")!!
            assertEquals("BCS_WRITTEN_008_MATH", profile.selectedExamProfileId)
            assertEquals("INTERMEDIATE", profile.preparationLevel)
            assertEquals(5, profile.weeklyTargetTopics)
            assertEquals(2, profile.weeklyTargetMocks)
            assertEquals(85, profile.targetAccuracyPercent)
            assertEquals(1776000000000L, profile.officialExamDateEpochMs)

            val histExam = dao.getExamAttemptById("exam_v8_hist_written")!!
            assertEquals("COMPLETED", histExam.status)
            assertEquals("BCS_WRITTEN_008_MATH", histExam.examProfileId)
            assertEquals(11.5, histExam.finalScore, 0.001)

            // Study Timer 2.0 check on migrated v8 -> v11 daily_study_activity
            val timerOp = StudyTimerFlushOperation(
                operationId = "e2e-v8-timer-op-1",
                studyDateKey = "2026-11-20",
                pendingSeconds = 120,
                sessionId = "sess-v8-1",
                completedSessionsDelta = 1,
                createdAtEpochMs = 1762001000000L
            )
            assertTrue(repo.applyStudyTimerFlushOperation(timerOp, timestampMs = 1762001005000L))
            assertFalse(repo.applyStudyTimerFlushOperation(timerOp, timestampMs = 1762001006000L))
            val updatedDaily = dao.getDailyStudyActivityByDate("2026-11-20")!!
            assertEquals(620, updatedDaily.studyTimeSeconds)
            assertEquals(3, updatedDaily.practiceSessionsCompleted)
            assertEquals(1, dao.getAllStudyTimerFlushReceipts().size)

            // BCS-GC-02 check: enqueue PENDING ledger row, enforce PK uniqueness, apply credit without cross-profile leakage
            val newAttemptId = "bcs_mock_v8_migrated_001"
            val newAttempt = ExamAttemptEntity(
                attemptId = newAttemptId,
                examTitleBn = "লিখিত গণিত মক ২",
                examType = "BCS_PRELIMINARY_MOCK",
                selectedTopicsCsv = "algebra",
                difficulty = "medium",
                questionType = "mcq",
                totalQuestions = 10,
                durationLimitSeconds = 600,
                marksPerCorrect = 1.0,
                negativeMarksPerWrong = 0.5,
                status = "COMPLETED",
                currentQuestionIndex = 9,
                elapsedSeconds = 240,
                remainingSeconds = 360,
                questionsJson = "[]",
                answersJson = "{}",
                markedForReviewCsv = "",
                visitedIndicesCsv = "0",
                questionTimeSecondsJson = "{}",
                correctCount = 8,
                wrongCount = 2,
                unansweredCount = 0,
                earnedMarks = 8.0,
                negativeMarksDeducted = 1.0,
                finalScore = 7.0,
                percentage = 70.0,
                accuracyPercent = 80.0,
                startedAt = 1762002000000L,
                updatedAt = 1762002240000L,
                completedAt = 1762002240000L,
                examProfileId = "BCS_WRITTEN_008_MATH"
            )
            val pendingLedger = BcsGoalCreditRecordEntity(
                attemptId = newAttemptId,
                examProfileId = "BCS_WRITTEN_008_MATH",
                targetDateKey = "2026-11-20",
                questionsDelta = 10,
                studyTimeMinutesDelta = 4,
                mockExamsDelta = 1,
                revisionsDelta = 0,
                status = BcsGoalCreditRecordEntity.STATUS_PENDING,
                createdAtMs = 1762002240000L,
                creditedAtMs = null
            )
            repo.finalizeExamAttempt(
                completedAttempt = newAttempt,
                perTopicStats = emptyList(),
                bcsTopicUpdates = emptyList(),
                questionMistakeOutcomes = emptyList(),
                pendingBcsGoalCredit = pendingLedger
            )

            // Verify PK uniqueness on bcs_goal_credit_records rejects duplicate attemptId
            try {
                dao.insertBcsGoalCreditRecordStrict(pendingLedger.copy(questionsDelta = 99))
                fail("Duplicate attemptId insert into bcs_goal_credit_records must throw SQLiteConstraintException")
            } catch (_: SQLiteConstraintException) {
                // Expected PRIMARY KEY constraint violation
            }

            val apply1 = repo.applyBcsCompletionGoalCreditFromLedger(newAttemptId, creditedAtMs = 1762002245000L)
            assertTrue("Expected Applied result, got $apply1", apply1 is BcsGoalCreditLedgerTxnResult.Applied)
            val apply2 = repo.applyBcsCompletionGoalCreditFromLedger(newAttemptId, creditedAtMs = 1762002250000L)
            assertTrue("Duplicate ledger credit must return AlreadyCredited, got $apply2", apply2 is BcsGoalCreditLedgerTxnResult.AlreadyCredited)

            // Verify BCS_WRITTEN_008_MATH goal incremented once and BCS_50TH_PRELIM_2025 remained isolated/unchanged
            val writtenGoal = dao.getBcsStudyGoalByKey("BCS_WRITTEN_008_MATH_2026-11-20")!!
            assertEquals(24, writtenGoal.questionsSolved)
            assertEquals(34, writtenGoal.studyTimeMinutes)
            assertEquals(2, writtenGoal.mockExamsCompleted)
            assertEquals(2, writtenGoal.revisionsCompleted)

            val prelimGoal = dao.getBcsStudyGoalByKey("BCS_50TH_PRELIM_2025_2026-11-20")!!
            assertEquals(18, prelimGoal.questionsSolved)
            assertEquals(25, prelimGoal.studyTimeMinutes)
            assertEquals(1, prelimGoal.mockExamsCompleted)
            assertEquals(1, prelimGoal.revisionsCompleted)
        } finally {
            roomDb.close()
        }

        // Close and reopen same DB name, reconfirm version 11, historical records, and post-migration ledger state
        val reopenedDb = openRoomV11(dbName)
        try {
            assertV11SqliteIntegrityAndMetadata(reopenedDb.openHelper.writableDatabase)
            val dao = reopenedDb.mathDao()
            assertEquals("exam_v8_hist_written", dao.getExamAttemptById("exam_v8_hist_written")?.attemptId)
            assertEquals(620, dao.getDailyStudyActivityByDate("2026-11-20")?.studyTimeSeconds)
            assertEquals(1, dao.getAllStudyTimerFlushReceipts().size)
            val ledger = dao.getBcsGoalCreditRecordByAttemptId("bcs_mock_v8_migrated_001")!!
            assertEquals(BcsGoalCreditRecordEntity.STATUS_CREDITED, ledger.status)
            assertEquals(1762002245000L, ledger.creditedAtMs)
            assertEquals(24, dao.getBcsStudyGoalByKey("BCS_WRITTEN_008_MATH_2026-11-20")?.questionsSolved)
            assertEquals(18, dao.getBcsStudyGoalByKey("BCS_50TH_PRELIM_2025_2026-11-20")?.questionsSolved)
        } finally {
            reopenedDb.close()
        }
    }
}
