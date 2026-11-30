package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MathDatabase
import com.example.data.model.DailyStudyActivityEntity
import com.example.data.repository.MathRepository
import com.example.math.AnalyticsTimeFilter
import com.example.math.BcsExamProfile
import com.example.math.BcsPreparationStage
import com.example.math.BookCurriculumRepository
import com.example.math.BookId
import com.example.math.DailyActivityPoint
import com.example.math.LearningAnalyticsEngine
import com.example.math.MonotonicClock
import com.example.math.PracticeCategory
import com.example.math.PracticeDifficulty
import com.example.math.QuestionInputFormat
import com.example.math.toBengaliDigits
import com.example.ui.MathViewModel
import com.example.ui.Screen
import com.example.ui.customization.ColorUtils
import com.example.ui.screens.ActivityStripDayVisualState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.resolveActivityStripDayVisualStyle
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MathMasterTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Packet B / Task B-02 regression suite:
 * Verifies Dashboard Weekly Activity Strip qualifying-activity accuracy,
 * no-fabrication guarantees, 7-day ordering & timezone/DST safety,
 * Light/Dark Material 3 semantic color roles & WCAG contrast compliance,
 * and agreement with Study Streak on authoritative activity records.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-xhdpi")
class PacketBDashboardActivityAndContrastTest {

    private class FakeMonotonicClock(var nowMs: Long = 200_000L) : MonotonicClock {
        override fun elapsedRealtime(): Long = nowMs
    }

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: MathDatabase
    private lateinit var originalTimeZone: TimeZone
    private var fakeDateKey: String = "2026-11-26"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dhaka"))
        fakeDateKey = MathRepository.todayDateKey()
        MathViewModel.defaultDateKeyProviderForTesting = { fakeDateKey }
        MathViewModel.disableAutoBcsGoalCreditStartupSweepForTesting = true
        app.getSharedPreferences("math_master_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("math_customization_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = MathDatabase.getInstance(app)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        MathViewModel.defaultDateKeyProviderForTesting = null
        MathViewModel.disableAutoBcsGoalCreditStartupSweepForTesting = false
        app.getSharedPreferences("math_master_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("math_customization_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        TimeZone.setDefault(originalTimeZone)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun createFreshViewModel(clock: FakeMonotonicClock = FakeMonotonicClock()): MathViewModel {
        val vm = MathViewModel(
            application = app,
            clock = clock,
            savedStateHandle = SavedStateHandle()
        )
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        return vm
    }

    private fun dateKeyWithDayOffset(daysOffset: Int, nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, daysOffset)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(cal.time)
    }

    private fun contentDescriptionContains(substring: String): SemanticsMatcher {
        return SemanticsMatcher("ContentDescription contains '$substring'") { node ->
            val list = node.config.getOrNull(SemanticsProperties.ContentDescription)
            list?.any { it.contains(substring) } == true
        }
    }

    private fun waitForDashboardStripRendered(dateKey: String, expectedMetricText: String) {
        composeTestRule.waitUntil(timeoutMillis = 6_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val stripNodes = composeTestRule.onAllNodesWithTag("dashboard_activity_strip")
                .fetchSemanticsNodes()
            if (stripNodes.isEmpty()) return@waitUntil false
            val metricNodes = composeTestRule.onAllNodesWithTag("dashboard_activity_metric_$dateKey")
                .fetchSemanticsNodes()
            val textList = metricNodes.firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)
            textList?.any { it.text == expectedMetricText } == true
        }
    }

    @Test
    fun b02_a_genuineStudyTimeOnlyDayWithZeroQuestions_displaysActiveStylingAndTimeMetric() {
        val nowMs = System.currentTimeMillis()
        val todayKey = MathRepository.todayDateKey(nowMs)
        fakeDateKey = todayKey

        val vm = createFreshViewModel()
        // Genuine Study Timer session (3 minutes = 180s) with 0 questions attempted
        vm.startStudySession()
        vm.tickStudySessionTimer(180)
        vm.finishAndSaveStudySession()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) {
                (db.mathDao().getDailyStudyActivityByDate(todayKey)?.studyTimeSeconds ?: 0) >= 180
            }
        }

        val activities = runBlocking(Dispatchers.IO) { db.mathDao().getAllDailyStudyActivity().first() }
        val report = LearningAnalyticsEngine.computeDailyGoalsAndStreaks(
            dailyActivities = activities,
            practiceHistory = emptyList(),
            completedExams = emptyList(),
            quizScores = emptyList(),
            nowMs = nowMs
        )
        val todayPt = report.last7DaysActivity.last()
        assertEquals(todayKey, todayPt.dateKey)
        assertEquals(0, todayPt.questionsAttempted)
        assertEquals(3, todayPt.studyMinutes)
        assertTrue("Time-only qualifying day must have isActive=true", todayPt.isActive)
        assertFalse("3 min < 15 min target so goalMet=false", todayPt.goalMet)
        assertTrue(todayPt.isToday)
        assertEquals(1, report.activeDaysLast7)
        assertEquals(1, report.currentStreakDays)

        var capturedLightScheme: ColorScheme? = null
        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                capturedLightScheme = MaterialTheme.colorScheme
                DashboardScreen(viewModel = vm)
            }
        }
        waitForDashboardStripRendered(todayKey, "৩ মি.")

        val lightScheme = capturedLightScheme!!
        val style = resolveActivityStripDayVisualStyle(todayPt, lightScheme)
        assertEquals(ActivityStripDayVisualState.ACTIVE_STUDY_TIME_ONLY, style.state)
        assertEquals(lightScheme.tertiary, style.containerColor)
        assertEquals("৩ মি.", style.metricLabelBn)

        composeTestRule.onNodeWithTag("dashboard_activity_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_activity_day_$todayKey")
            .assert(contentDescriptionContains("অধ্যয়ন সময় সক্রিয়"))
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$todayKey")
            .assertTextEquals("৩ মি.")
    }

    @Test
    fun b02_b_qualifyingQuestionsDay_displaysActiveStylingForPartialAndGoalMetDays() {
        val nowMs = System.currentTimeMillis()
        val todayKey = MathRepository.todayDateKey(nowMs)
        val yesterdayKey = dateKeyWithDayOffset(-1, nowMs)
        fakeDateKey = todayKey

        runBlocking(Dispatchers.IO) {
            // Yesterday: 6 questions (active, not goal met)
            db.mathDao().upsertDailyStudyActivity(
                DailyStudyActivityEntity(
                    dateKey = yesterdayKey,
                    questionsAttempted = 6,
                    correctCount = 5,
                    wrongCount = 1,
                    studyTimeSeconds = 120,
                    examsCompleted = 0,
                    practiceSessionsCompleted = 1,
                    dailyTargetQuestions = 20,
                    dailyTargetMinutes = 15,
                    updatedAt = nowMs - 86_400_000L
                )
            )
            // Today: 20 questions (goal met)
            db.mathDao().upsertDailyStudyActivity(
                DailyStudyActivityEntity(
                    dateKey = todayKey,
                    questionsAttempted = 20,
                    correctCount = 18,
                    wrongCount = 2,
                    studyTimeSeconds = 300,
                    examsCompleted = 0,
                    practiceSessionsCompleted = 2,
                    dailyTargetQuestions = 20,
                    dailyTargetMinutes = 15,
                    updatedAt = nowMs
                )
            )
        }

        val vm = createFreshViewModel()
        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                DashboardScreen(viewModel = vm)
            }
        }

        waitForDashboardStripRendered(todayKey, "২০টি")
        composeTestRule.onNodeWithTag("dashboard_activity_day_$yesterdayKey")
            .assert(contentDescriptionContains("প্রশ্ন অনুশীলন সক্রিয়"))
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$yesterdayKey")
            .assertTextEquals("৬টি")

        composeTestRule.onNodeWithTag("dashboard_activity_day_$todayKey")
            .assert(contentDescriptionContains("দৈনিক লক্ষ্য অর্জিত"))
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$todayKey")
            .assertTextEquals("২০টি")
    }

    @Test
    fun b02_c_dayWithNoQualifyingActivityOrTargetConfigOnly_remainsInactive() {
        val nowMs = System.currentTimeMillis()
        val todayKey = MathRepository.todayDateKey(nowMs)
        fakeDateKey = todayKey

        // Simulate saving daily goal targets without performing any study activity
        val vm = createFreshViewModel()
        vm.updateDailyStudyTargets(targetQuestions = 30, targetMinutes = 25)

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) {
                db.mathDao().getDailyStudyActivityByDate(todayKey)?.dailyTargetQuestions == 30
            }
        }

        val storedRow = runBlocking(Dispatchers.IO) { db.mathDao().getDailyStudyActivityByDate(todayKey) }
        assertNotNull(storedRow)
        assertFalse(
            "Target-config-only row (0 questions, 0 time, 0 sessions) must NOT qualify as active",
            LearningAnalyticsEngine.isQualifyingActiveDay(storedRow)
        )

        // Also verify corrupt zero-target row with 0 activity cannot be marked goalMet
        val corruptZeroTargetRow = storedRow!!.copy(dailyTargetQuestions = 0, dailyTargetMinutes = 0)
        val report = LearningAnalyticsEngine.computeDailyGoalsAndStreaks(
            dailyActivities = listOf(corruptZeroTargetRow),
            practiceHistory = emptyList(),
            completedExams = emptyList(),
            quizScores = emptyList(),
            nowMs = nowMs
        )
        assertFalse("Inactive day must never evaluate goalMet=true", report.isTodayGoalMet)
        assertEquals(0, report.activeDaysLast7)
        assertEquals(0, report.currentStreakDays)
        assertTrue(report.last7DaysActivity.none { it.isActive || it.goalMet })

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                DashboardScreen(viewModel = vm)
            }
        }
        waitForDashboardStripRendered(todayKey, "০টি")
        composeTestRule.onNodeWithTag("dashboard_activity_day_$todayKey")
            .assert(contentDescriptionContains("কোনো অধ্যয়ন কার্যক্রম নেই"))
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$todayKey")
            .assertTextEquals("০টি")
    }

    @Test
    fun b02_d_appLaunchAndModuleNavigationWithoutStudying_doesNotFabricateDashboardActivity() {
        val nowMs = System.currentTimeMillis()
        val todayKey = MathRepository.todayDateKey(nowMs)
        fakeDateKey = todayKey

        val vm = createFreshViewModel()
        vm.navigateTo(Screen.FormulaLibrary)
        vm.navigateTo(Screen.PracticeLab)
        vm.navigateTo(Screen.Quizzes)
        vm.navigateTo(Screen.BcsPreparation)
        vm.openBookHub()
        vm.openBookDetail(BookId.CLASS_8)
        vm.openBookChapter(BookId.CLASS_8, 1)
        val firstLesson = BookCurriculumRepository.getChapter(BookId.CLASS_8, 1)!!.lessons.first()
        vm.openBookLesson(BookId.CLASS_8, 1, firstLesson.id)
        vm.saveBcsOnboarding(
            profile = BcsExamProfile.BCS_50TH_PRELIM,
            stage = BcsPreparationStage.CONCEPT_MASTERY,
            dailyMinutes = 30,
            dailyQuestions = 20
        )
        vm.navigateTo(Screen.Dashboard)

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) {
                db.mathDao().getBcsUserProfile("active_profile")?.onboardingCompleted == true
            }
        }

        val allRows = runBlocking(Dispatchers.IO) { db.mathDao().getAllDailyStudyActivity().first() }
        assertTrue(
            "Navigation alone must produce zero qualifying rows",
            allRows.none { LearningAnalyticsEngine.isQualifyingActiveDay(it) }
        )
        assertEquals(0, vm.streakDays.value)
        assertEquals(0, vm.longestStreak.value)

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                DashboardScreen(viewModel = vm)
            }
        }
        waitForDashboardStripRendered(todayKey, "০টি")
        composeTestRule.onNodeWithTag("dashboard_daily_goal_card").assertIsDisplayed()
        for (offset in -6..0) {
            val k = dateKeyWithDayOffset(offset, nowMs)
            composeTestRule.onNodeWithTag("dashboard_activity_metric_$k").assertTextEquals("০টি")
            composeTestRule.onNodeWithTag("dashboard_activity_day_$k")
                .assert(contentDescriptionContains("কোনো অধ্যয়ন কার্যক্রম নেই"))
        }
    }

    @Test
    fun b02_e_multipleQualifyingSessionsOnSameDay_mergeIntoSingleActiveCalendarDay() {
        val nowMs = System.currentTimeMillis()
        val todayKey = MathRepository.todayDateKey(nowMs)
        fakeDateKey = todayKey

        // 1. Unit-level duplicate dateKey rows + malformed rows safety check
        val duplicateRows = listOf(
            DailyStudyActivityEntity(
                dateKey = todayKey,
                questionsAttempted = 0,
                correctCount = 0,
                wrongCount = 0,
                studyTimeSeconds = 120,
                examsCompleted = 0,
                practiceSessionsCompleted = 1,
                updatedAt = nowMs - 10_000L
            ),
            DailyStudyActivityEntity(
                dateKey = todayKey,
                questionsAttempted = 8,
                correctCount = 7,
                wrongCount = 1,
                studyTimeSeconds = 180,
                examsCompleted = 1,
                practiceSessionsCompleted = 0,
                updatedAt = nowMs
            ),
            DailyStudyActivityEntity(
                dateKey = "bad-date-key",
                questionsAttempted = 99,
                correctCount = 99,
                wrongCount = 0,
                studyTimeSeconds = 999,
                examsCompleted = 1,
                practiceSessionsCompleted = 1
            )
        )
        val mergedReport = LearningAnalyticsEngine.computeDailyGoalsAndStreaks(
            dailyActivities = duplicateRows,
            practiceHistory = emptyList(),
            completedExams = emptyList(),
            quizScores = emptyList(),
            nowMs = nowMs
        )
        assertEquals(7, mergedReport.last7DaysActivity.size)
        assertEquals(1, mergedReport.last7DaysActivity.count { it.dateKey == todayKey })
        assertEquals(1, mergedReport.activeDaysLast7)
        assertEquals(1, mergedReport.currentStreakDays)
        val mergedToday = mergedReport.last7DaysActivity.last()
        assertEquals(8, mergedToday.questionsAttempted)
        assertEquals(5, mergedToday.studyMinutes)
        assertEquals(2, mergedToday.completedSessions)
        assertTrue(mergedToday.isActive)

        // 2. End-to-end ViewModel: Study Timer session + Practice Lab session on same day
        val vm = createFreshViewModel()
        vm.startStudySession()
        vm.tickStudySessionTimer(90)
        vm.finishAndSaveStudySession()

        vm.startPracticeSession(
            category = PracticeCategory.ARITHMETIC,
            difficulty = PracticeDifficulty.EASY,
            count = 1,
            inputFormat = QuestionInputFormat.MCQ,
            isUnlimitedMode = false
        )
        val q = vm.practiceSession.value.questions.first()
        vm.selectPracticeOption(q.correctIndex)
        vm.submitPracticeAnswer()
        vm.finishPracticeSessionNow()

        composeTestRule.waitUntil(timeoutMillis = 6_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) {
                val row = db.mathDao().getDailyStudyActivityByDate(todayKey)
                row != null && row.questionsAttempted >= 1 && row.studyTimeSeconds >= 90 && row.practiceSessionsCompleted >= 2
            }
        }

        val dbRows = runBlocking(Dispatchers.IO) { db.mathDao().getAllDailyStudyActivity().first() }
        val dbReport = LearningAnalyticsEngine.computeDailyGoalsAndStreaks(
            dailyActivities = dbRows,
            practiceHistory = emptyList(),
            completedExams = emptyList(),
            quizScores = emptyList(),
            nowMs = nowMs
        )
        assertEquals(7, dbReport.last7DaysActivity.size)
        assertEquals(1, dbReport.last7DaysActivity.count { it.dateKey == todayKey })
        assertEquals(1, dbReport.activeDaysLast7)
        assertEquals(14, dbReport.weeklyConsistencyPercent)
        assertEquals(1, dbReport.currentStreakDays)
    }

    @Test
    fun b02_f_sevenDayOrderingAndTimezoneDstDateBoundaries_remainConsistent() {
        // 1. Month-boundary 7-day ordering in Asia/Dhaka: 2026-12-02 -> [2026-11-26 .. 2026-12-02]
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dhaka"))
        val dec2Cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 2, 0, 15, 0)
        }
        val dec2Ms = dec2Cal.timeInMillis
        assertEquals("2026-12-02", MathRepository.todayDateKey(dec2Ms))

        val monthReport = LearningAnalyticsEngine.computeDailyGoalsAndStreaks(
            dailyActivities = listOf(
                DailyStudyActivityEntity("2026-11-30", 0, 0, 0, 240, 0, 1),
                DailyStudyActivityEntity("2026-12-01", 5, 4, 1, 180, 0, 1),
                DailyStudyActivityEntity("2026-12-02", 10, 9, 1, 300, 0, 1)
            ),
            practiceHistory = emptyList(),
            completedExams = emptyList(),
            quizScores = emptyList(),
            nowMs = dec2Ms
        )
        val expectedKeys = listOf(
            "2026-11-26", "2026-11-27", "2026-11-28", "2026-11-29",
            "2026-11-30", "2026-12-01", "2026-12-02"
        )
        assertEquals(expectedKeys, monthReport.last7DaysActivity.map { it.dateKey })
        assertEquals(listOf("২৬", "২৭", "২৮", "২৯", "৩০", "১", "২"), monthReport.last7DaysActivity.map { it.shortLabelBn })
        assertTrue(monthReport.last7DaysActivity.last().isToday)
        assertEquals(6, monthReport.last7DaysActivity.count { !it.isToday })
        assertEquals(3, monthReport.activeDaysLast7)
        assertEquals(3, monthReport.currentStreakDays)

        // 2. DST Fall-Back day boundary in America/New_York (2026-11-01 had 25 hours)
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        val dstFallBackCal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 2, 0, 10, 0)
        }
        val dstMs = dstFallBackCal.timeInMillis
        assertEquals("2026-11-02", MathRepository.todayDateKey(dstMs))

        val dstReport = LearningAnalyticsEngine.computeDailyGoalsAndStreaks(
            dailyActivities = listOf(
                DailyStudyActivityEntity("2026-10-31", 3, 3, 0, 60, 0, 1),
                DailyStudyActivityEntity("2026-11-01", 0, 0, 0, 120, 0, 1),
                DailyStudyActivityEntity("2026-11-02", 4, 4, 0, 120, 0, 1)
            ),
            practiceHistory = emptyList(),
            completedExams = emptyList(),
            quizScores = emptyList(),
            nowMs = dstMs
        )
        assertEquals(
            listOf("2026-10-27", "2026-10-28", "2026-10-29", "2026-10-30", "2026-10-31", "2026-11-01", "2026-11-02"),
            dstReport.last7DaysActivity.map { it.dateKey }
        )
        assertEquals(3, dstReport.activeDaysLast7)
        assertEquals(3, dstReport.currentStreakDays)
    }

    @Test
    fun b02_g_lightAndDarkThemes_renderAllActivityStripStatesWithWcagContrastAndReadableBengaliLabels() {
        val nowMs = System.currentTimeMillis()
        val k0 = dateKeyWithDayOffset(-6, nowMs) // inactive
        val k1 = dateKeyWithDayOffset(-5, nowMs) // time-only active
        val k2 = dateKeyWithDayOffset(-4, nowMs) // question-active
        val k3 = dateKeyWithDayOffset(-3, nowMs) // goal-met (questions)
        val k4 = dateKeyWithDayOffset(-2, nowMs) // goal-met (minutes only, 0 questions)
        val k5 = dateKeyWithDayOffset(-1, nowMs) // inactive
        val k6 = dateKeyWithDayOffset(0, nowMs)  // today + time-only active

        val points = listOf(
            DailyActivityPoint(k0, "১", 0, 0, 0, goalMet = false, studyTimeSeconds = 0, isActive = false, isToday = false),
            DailyActivityPoint(k1, "২", 0, 0, 4, goalMet = false, studyTimeSeconds = 240, isActive = true, isToday = false),
            DailyActivityPoint(k2, "৩", 7, 86, 5, goalMet = false, studyTimeSeconds = 300, isActive = true, isToday = false),
            DailyActivityPoint(k3, "৪", 22, 91, 10, goalMet = true, studyTimeSeconds = 600, isActive = true, isToday = false),
            DailyActivityPoint(k4, "৫", 0, 0, 16, goalMet = true, studyTimeSeconds = 960, isActive = true, isToday = false),
            DailyActivityPoint(k5, "৬", 0, 0, 0, goalMet = false, studyTimeSeconds = 0, isActive = false, isToday = false),
            DailyActivityPoint(k6, "৭", 0, 0, 2, goalMet = false, studyTimeSeconds = 120, isActive = true, isToday = true)
        )

        runBlocking(Dispatchers.IO) {
            db.mathDao().upsertDailyStudyActivity(DailyStudyActivityEntity(k1, 0, 0, 0, 240, 0, 1))
            db.mathDao().upsertDailyStudyActivity(DailyStudyActivityEntity(k2, 7, 6, 1, 300, 0, 1))
            db.mathDao().upsertDailyStudyActivity(DailyStudyActivityEntity(k3, 22, 20, 2, 600, 1, 0))
            db.mathDao().upsertDailyStudyActivity(DailyStudyActivityEntity(k6, 0, 0, 0, 120, 0, 1))
        }
        val vm = createFreshViewModel()

        var activeThemeMode by mutableStateOf(AppThemeMode.LIGHT)
        var capturedLightScheme: ColorScheme? = null
        var capturedDarkScheme: ColorScheme? = null

        composeTestRule.setContent {
            MathMasterTheme(themeMode = activeThemeMode) {
                if (activeThemeMode == AppThemeMode.LIGHT) {
                    capturedLightScheme = MaterialTheme.colorScheme
                } else {
                    capturedDarkScheme = MaterialTheme.colorScheme
                }
                DashboardScreen(viewModel = vm)
            }
        }

        // Verify Light theme UI & contrast
        waitForDashboardStripRendered(k6, "২ মি.")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k0").assertTextEquals("০টি")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k1").assertTextEquals("৪ মি.")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k2").assertTextEquals("৭টি")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k3").assertTextEquals("২২টি")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k6").assertTextEquals("২ মি.")
        composeTestRule.onNodeWithTag("dashboard_activity_day_$k6")
            .assert(contentDescriptionContains("আজকের দিন"))

        // Switch to Dark theme and verify UI & capture Dark ColorScheme
        composeTestRule.runOnUiThread {
            activeThemeMode = AppThemeMode.DARK
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            capturedDarkScheme != null
        }
        waitForDashboardStripRendered(k6, "২ মি.")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k0").assertTextEquals("০টি")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k1").assertTextEquals("৪ মি.")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k2").assertTextEquals("৭টি")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k3").assertTextEquals("২২টি")
        composeTestRule.onNodeWithTag("dashboard_activity_metric_$k6").assertTextEquals("২ মি.")

        // Verify WCAG contrast ratios & state distinction across both Light and Dark schemes
        val schemes = listOf(
            AppThemeMode.LIGHT to capturedLightScheme!!,
            AppThemeMode.DARK to capturedDarkScheme!!
        )
        for ((mode, scheme) in schemes) {
            val cardBg = scheme.primaryContainer
            assertTrue("$mode card backdrop must be opaque", cardBg.alpha >= 0.999f)

            val fireContrast = ColorUtils.calculateContrastRatio(scheme.tertiary, cardBg, cardBg)
            assertTrue("$mode fire icon contrast ($fireContrast) must be >= 3.0", fireContrast >= 3.0)
            val subLabelContrast = ColorUtils.calculateContrastRatio(scheme.onPrimaryContainer, cardBg, cardBg)
            assertTrue("$mode metric sub-label contrast ($subLabelContrast) must be >= 4.5", subLabelContrast >= 4.5)

            val resolved = points.map { resolveActivityStripDayVisualStyle(it, scheme) }
            resolved.forEach { style ->
                val textContrast = ColorUtils.calculateContrastRatio(style.contentColor, style.containerColor, cardBg)
                assertTrue(
                    "$mode ${style.state} circle text contrast ($textContrast) must be >= 4.5",
                    textContrast >= 4.5
                )
                style.borderColor?.let { border ->
                    val borderOnCircle = ColorUtils.calculateContrastRatio(border, style.containerColor, cardBg)
                    assertTrue("$mode ${style.state} border contrast on circle ($borderOnCircle) >= 3.0", borderOnCircle >= 3.0)
                }
                style.todayRingColor?.let { ring ->
                    val ringContrast = ColorUtils.calculateContrastRatio(ring, cardBg, cardBg)
                    assertTrue("$mode today ring contrast ($ringContrast) >= 3.0", ringContrast >= 3.0)
                }
            }

            val inactiveStyle = resolved[0]
            val timeOnlyStyle = resolved[1]
            val questionActiveStyle = resolved[2]
            val goalMetStyle = resolved[3]
            val goalMetMinutesOnlyStyle = resolved[4]
            val todayStyle = resolved[6]

            assertEquals(ActivityStripDayVisualState.INACTIVE, inactiveStyle.state)
            assertEquals(ActivityStripDayVisualState.ACTIVE_STUDY_TIME_ONLY, timeOnlyStyle.state)
            assertEquals(ActivityStripDayVisualState.ACTIVE_QUESTIONS, questionActiveStyle.state)
            assertEquals(ActivityStripDayVisualState.GOAL_MET, goalMetStyle.state)
            assertEquals(ActivityStripDayVisualState.GOAL_MET, goalMetMinutesOnlyStyle.state)
            assertNotNull(todayStyle.todayRingColor)

            assertNotEquals(inactiveStyle.containerColor, timeOnlyStyle.containerColor)
            assertNotEquals(inactiveStyle.containerColor, questionActiveStyle.containerColor)
            assertNotEquals(inactiveStyle.containerColor, goalMetStyle.containerColor)
            assertNotEquals(questionActiveStyle.containerColor, goalMetStyle.containerColor)
            assertEquals("১৬ মি.", goalMetMinutesOnlyStyle.metricLabelBn)
        }
    }

    @Test
    fun b02_h_dashboardAndStudyStreak_agreeOnSameAuthoritativeActivityRecords() {
        val nowMs = System.currentTimeMillis()
        val dMinus3 = dateKeyWithDayOffset(-3, nowMs) // gap before dMinus1
        val dMinus1 = dateKeyWithDayOffset(-1, nowMs) // yesterday: time-only active
        val todayKey = MathRepository.todayDateKey(nowMs)
        fakeDateKey = todayKey

        // Seed authoritative Room activity + matching B-01 prefs prior to today
        runBlocking(Dispatchers.IO) {
            db.mathDao().upsertDailyStudyActivity(
                DailyStudyActivityEntity(
                    dateKey = dMinus3,
                    questionsAttempted = 10,
                    correctCount = 8,
                    wrongCount = 2,
                    studyTimeSeconds = 300,
                    examsCompleted = 0,
                    practiceSessionsCompleted = 1,
                    updatedAt = nowMs - 3 * 86_400_000L
                )
            )
            db.mathDao().upsertDailyStudyActivity(
                DailyStudyActivityEntity(
                    dateKey = dMinus1,
                    questionsAttempted = 0,
                    correctCount = 0,
                    wrongCount = 0,
                    studyTimeSeconds = 180,
                    examsCompleted = 0,
                    practiceSessionsCompleted = 1,
                    updatedAt = nowMs - 86_400_000L
                )
            )
        }
        app.getSharedPreferences("math_master_prefs", Context.MODE_PRIVATE).edit()
            .putString("streak_last_active_date", dMinus1)
            .putInt("streak_current_days", 1)
            .putInt("streak_longest_days", 1)
            .putInt("act_$dMinus3", 1)
            .putInt("act_$dMinus1", 1)
            .commit()

        val vm = createFreshViewModel()
        assertEquals(1, vm.streakDays.value)

        // Complete a genuine Study Timer session today -> streak increments to 2
        vm.startStudySession()
        vm.tickStudySessionTimer(120)
        vm.finishAndSaveStudySession()

        composeTestRule.waitUntil(timeoutMillis = 6_000L) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking(Dispatchers.IO) {
                (db.mathDao().getDailyStudyActivityByDate(todayKey)?.studyTimeSeconds ?: 0) >= 120
            }
        }

        val allRows = runBlocking(Dispatchers.IO) { db.mathDao().getAllDailyStudyActivity().first() }
        val dashboard = LearningAnalyticsEngine.buildDashboardAnalytics(
            timeFilter = AnalyticsTimeFilter.ALL_TIME,
            completedExams = emptyList(),
            activeExam = null,
            quizScores = emptyList(),
            practiceHistory = emptyList(),
            topicAnalytics = emptyList(),
            progressItems = emptyList(),
            dailyActivities = allRows,
            nowMs = nowMs
        )

        val goal = dashboard.goalProgress
        assertEquals("ViewModel streakDays must equal Dashboard currentStreakDays", vm.streakDays.value, goal.currentStreakDays)
        assertEquals("ViewModel longestStreak must equal Dashboard bestStreakDays", vm.longestStreak.value, goal.bestStreakDays)
        assertEquals(2, goal.currentStreakDays)
        assertEquals(2, goal.bestStreakDays)
        assertEquals(3, goal.activeDaysLast7)
        assertEquals(
            "Strip active count must match activeDaysLast7",
            goal.activeDaysLast7,
            goal.last7DaysActivity.count { it.isActive }
        )
        assertEquals(
            ((goal.activeDaysLast7 / 7.0) * 100.0).roundToInt(),
            goal.weeklyConsistencyPercent
        )

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                DashboardScreen(viewModel = vm)
            }
        }
        waitForDashboardStripRendered(todayKey, "২ মি.")
        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_daily_goal_card"))
        val expectedHeaderSummary =
            "বর্তমান স্ট্রিক: ${2.toBengaliDigits()} দিন • সর্বোচ্চ: ${2.toBengaliDigits()} দিন • সাপ্তাহিক ধারাবাহিকতা: ${43.toBengaliDigits()}%"
        composeTestRule.onNodeWithTag("dashboard_daily_goal_card").assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedHeaderSummary).assertIsDisplayed()
    }
}
