package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MathDatabase
import com.example.math.AttributedBookContent
import com.example.math.BengaliNumberFormatter
import com.example.math.BookChapterSpec
import com.example.math.BookContentItemKind
import com.example.math.BookContentProvenance
import com.example.math.BookCurriculumRepository
import com.example.math.BookFormulaSpec
import com.example.math.BookId
import com.example.math.BookInteractiveLabType
import com.example.math.BookLessonSection
import com.example.math.BookTheoremOrConstruction
import com.example.math.BookWorkedExample
import com.example.math.StructuredTextbookPageContent
import com.example.ui.MathViewModel
import com.example.ui.screens.BookPdfReaderScreen
import com.example.ui.screens.StructuredTextbookPageCard
import com.example.ui.screens.formatProvenanceNoteBn
import com.example.ui.screens.groupByProvenance
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MathMasterTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Packet B / Task B-03 regression suite:
 * Verifies explicit item-level content provenance (PAGE_PINNED, LESSON_REFERENCE,
 * CHAPTER_FALLBACK, UNVERIFIED_SOURCE), no fabricated page numbers, duplicate prevention,
 * missing/empty content safety, navigation compatibility, and accurate Bengali UI attribution
 * across all four NCTB books (Class 6, 7, 8, 9-10).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-xhdpi")
class BookContentProvenanceRegressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        MathViewModel.disableAutoBcsGoalCreditStartupSweepForTesting = true
        app.getSharedPreferences("math_master_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        MathViewModel.disableAutoBcsGoalCreditStartupSweepForTesting = false
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            MathDatabase.getInstance(app).clearAllTables()
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun b03_a_exactPageMatch_assignsPagePinnedWithExactPrintedPage() {
        // Real curriculum exact page-pinned worked examples & theorems across all 4 books
        val class6Page5 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 5)
        val c6PinnedExample = class6Page5.attributedWorkedExamples.firstOrNull { it.item.id == "c6_ch1_ex1" }
        assertTrue("Class 6 page 5 must include c6_ch1_ex1", c6PinnedExample != null)
        assertEquals(BookContentProvenance.PAGE_PINNED, c6PinnedExample!!.provenance)
        assertEquals(5, c6PinnedExample.sourcePrintedPage)

        val class7Page5 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_7, 5)
        val c7PinnedExample = class7Page5.attributedWorkedExamples.firstOrNull { it.item.id == "c7_ch1_ex1" }
        assertTrue("Class 7 page 5 must include c7_ch1_ex1", c7PinnedExample != null)
        assertEquals(BookContentProvenance.PAGE_PINNED, c7PinnedExample!!.provenance)
        assertEquals(5, c7PinnedExample.sourcePrintedPage)

        val class8Page142 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_8, 142)
        val c8PinnedTheorem = class8Page142.attributedTheorems.firstOrNull { it.item.id == "c8_9_th1" }
        assertTrue("Class 8 page 142 must include Pythagoras theorem", c8PinnedTheorem != null)
        assertEquals(BookContentProvenance.PAGE_PINNED, c8PinnedTheorem!!.provenance)
        assertEquals(142, c8PinnedTheorem.sourcePrintedPage)

        val class910Page131 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_9_10, 131)
        val c910PinnedTheorem = class910Page131.attributedTheorems.firstOrNull { it.item.id == "c910_6_th15" }
        assertTrue("Class 9-10 page 131 must include Theorem 15", c910PinnedTheorem != null)
        assertEquals(BookContentProvenance.PAGE_PINNED, c910PinnedTheorem!!.provenance)
        assertEquals(131, c910PinnedTheorem.sourcePrintedPage)

        // Synthetic formula explicitly pinned to page 5
        val syntheticChapter = BookChapterSpec(
            bookId = BookId.CLASS_6,
            chapterNumber = 1,
            chapterNumeralBn = "প্রথম অধ্যায়",
            titleBn = "পরীক্ষা অধ্যায়",
            printedStartPage = 1,
            printedEndPage = 10,
            linkedLab = BookInteractiveLabType.NUMBER_SYSTEM_EXPLORER,
            introductionBn = "সারসংক্ষেপ",
            learningObjectivesBn = listOf("লক্ষ্য"),
            formulas = listOf(
                BookFormulaSpec(
                    id = "pinned_f",
                    titleBn = "পৃষ্ঠা-নির্দিষ্ট সূত্র",
                    expressionBn = "a = b + c",
                    variablesExplanationBn = "ব্যাখ্যা",
                    printedPageRef = 5
                )
            ),
            workedExamples = emptyList(),
            subsections = listOf(
                BookLessonSection(
                    lessonId = "syn_1",
                    sectionCodeBn = "পাঠ ১.১",
                    titleBn = "পাঠ শিরোনাম",
                    printedPage = 1,
                    printedPageEndValue = 10,
                    conceptExplanationBn = "ধারণা",
                    keyDefinitionsBn = listOf("তথ্য"),
                    keyRulesBn = listOf("নিয়ম"),
                    miniCheckQuestionBn = "প্রশ্ন?",
                    miniCheckOptionsBn = listOf("ক", "খ"),
                    miniCheckCorrectIndex = 0,
                    miniCheckExplanationBn = "উত্তর"
                )
            ),
            exercisesListBn = listOf("অনুশীলনী")
        )
        val built = BookCurriculumRepository.buildStructuredPageContent(BookId.CLASS_6, syntheticChapter, 5)
        assertEquals(1, built.attributedFormulas.size)
        assertEquals(BookContentProvenance.PAGE_PINNED, built.attributedFormulas.first().provenance)
        assertEquals(5, built.attributedFormulas.first().sourcePrintedPage)
    }

    @Test
    fun b03_b_lessonFallback_assignsLessonReferenceWithoutClaimingExactPage() {
        // Class 6 page 1: Lesson 1.1 has a lesson-embedded worked example without exact printedPage
        val class6Page1 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 1)
        val lessonExample = class6Page1.attributedWorkedExamples.firstOrNull {
            it.provenance == BookContentProvenance.LESSON_REFERENCE
        }
        assertTrue("Class 6 page 1 must surface Lesson 1.1 example as LESSON_REFERENCE", lessonExample != null)
        assertEquals("1.1", lessonExample!!.sourceLessonId)
        assertNull("Lesson-embedded example must not fabricate sourcePrintedPage", lessonExample.sourcePrintedPage)

        // Class 6 page 10 lies inside Lesson 1.3 (starts p.8, next lesson starts p.12)
        val class6Page10 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 10)
        assertEquals("1.3", class6Page10.activeLessonId)
        val c6Lesson13Ex = class6Page10.attributedWorkedExamples.firstOrNull {
            it.provenance == BookContentProvenance.LESSON_REFERENCE
        }
        assertTrue("Class 6 page 10 must map to Lesson 1.3 example", c6Lesson13Ex != null)
        assertEquals("1.3", c6Lesson13Ex!!.sourceLessonId)
        assertNull(c6Lesson13Ex.sourcePrintedPage)

        // Class 7 page 12: Lesson 7_1.5 worked example
        val class7Page12 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_7, 12)
        val c7LessonEx = class7Page12.attributedWorkedExamples.firstOrNull {
            it.provenance == BookContentProvenance.LESSON_REFERENCE
        }
        assertTrue("Class 7 page 12 must map to Lesson 7_1.5 example", c7LessonEx != null)
        assertEquals("7_1.5", c7LessonEx!!.sourceLessonId)
        assertNull(c7LessonEx.sourcePrintedPage)

        // Lesson-referenced rules & definitions carry LESSON_REFERENCE
        assertTrue(
            class7Page12.attributedRules.any { it.provenance == BookContentProvenance.LESSON_REFERENCE }
        )
        assertTrue(
            class7Page12.attributedKeyDefinitions.any { it.provenance == BookContentProvenance.LESSON_REFERENCE }
        )

        // Synthetic lesson-referenced formula & theorem without exact page match
        val syntheticChapter = BookChapterSpec(
            bookId = BookId.CLASS_8,
            chapterNumber = 1,
            titleBn = "পাঠ পরীক্ষামূলক অধ্যায়",
            titleEn = "Test",
            printedPageStart = 1,
            printedPageEnd = 10,
            summaryBn = "সারসংক্ষেপ",
            objectivesBn = listOf("উদ্দেশ্য"),
            formulas = listOf(
                BookFormulaSpec(
                    id = "les_f",
                    titleBn = "পাঠের সূত্র",
                    expressionBn = "x + y = z",
                    variablesExplanationBn = "ব্যাখ্যা",
                    printedPageRef = null,
                    lessonIdRef = "les_1"
                )
            ),
            workedExamples = emptyList(),
            theoremsOrConstructions = listOf(
                BookTheoremOrConstruction(
                    id = "les_th",
                    typeLabelBn = "উপপাদ্য",
                    numberLabelBn = "উপপাদ্য ক",
                    statementBn = "বিবৃতি",
                    printedPageRef = 0,
                    lessonIdRef = "les_1"
                )
            ),
            lessons = listOf(
                BookLessonSection(
                    id = "les_1",
                    code = "১.১",
                    titleBn = "প্রথম পাঠ",
                    printedPageStart = 1,
                    printedPageEnd = 10,
                    conceptExplanationBn = "পাঠের ধারণা",
                    keyPointsBn = listOf("পয়েন্ট"),
                    stepByStepRulesBn = listOf("নিয়ম"),
                    quickMemoryTipsBn = emptyList(),
                    commonMistakesBn = emptyList(),
                    miniCheckQuestionBn = "প্রশ্ন?",
                    miniCheckOptionsBn = listOf("ক", "খ"),
                    miniCheckCorrectIndex = 0,
                    miniCheckExplanationBn = "ব্যাখ্যা"
                )
            ),
            exerciseNamesBn = listOf("অনুশীলনী ১"),
            linkedLabTypes = listOf(BookInteractiveLabType.NUMBER_SYSTEM_EXPLORER)
        )
        val built = BookCurriculumRepository.buildStructuredPageContent(BookId.CLASS_8, syntheticChapter, 3)
        assertEquals(BookContentProvenance.LESSON_REFERENCE, built.attributedFormulas.single().provenance)
        assertNull(built.attributedFormulas.single().sourcePrintedPage)
        assertEquals(BookContentProvenance.LESSON_REFERENCE, built.attributedTheorems.single().provenance)
        assertNull(built.attributedTheorems.single().sourcePrintedPage)
    }

    @Test
    fun b03_c_chapterFallback_assignsChapterFallbackForChapterLevelItems() {
        // Class 8 Ch 1 Page 2: formulas are chapter-level; worked example (p.4/p.8) and theorem (p.3) are from other pages
        val class8Page2 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_8, 2)
        assertTrue(class8Page2.attributedFormulas.isNotEmpty())
        class8Page2.attributedFormulas.forEach { f ->
            assertEquals(BookContentProvenance.CHAPTER_FALLBACK, f.provenance)
            assertNull("Undocumented chapter formula must have null sourcePrintedPage", f.sourcePrintedPage)
        }
        assertTrue(class8Page2.attributedWorkedExamples.isNotEmpty())
        class8Page2.attributedWorkedExamples.forEach { ex ->
            assertEquals(BookContentProvenance.CHAPTER_FALLBACK, ex.provenance)
            assertNotEquals(2, ex.sourcePrintedPage)
        }
        assertTrue(class8Page2.attributedTheorems.isNotEmpty())
        class8Page2.attributedTheorems.forEach { th ->
            assertEquals(BookContentProvenance.CHAPTER_FALLBACK, th.provenance)
            assertEquals(3, th.sourcePrintedPage)
        }

        // Class 9-10 Ch 1 Page 1 (chapter start): theorem is on p.4, example on p.12, formulas chapter-level
        val class910Page1 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_9_10, 1)
        class910Page1.attributedFormulas.forEach {
            assertEquals(BookContentProvenance.CHAPTER_FALLBACK, it.provenance)
        }
        class910Page1.attributedTheorems.forEach {
            assertEquals(BookContentProvenance.CHAPTER_FALLBACK, it.provenance)
            assertEquals(4, it.sourcePrintedPage)
        }
        class910Page1.attributedWorkedExamples.forEach {
            assertEquals(BookContentProvenance.CHAPTER_FALLBACK, it.provenance)
            assertEquals(12, it.sourcePrintedPage)
        }
    }

    @Test
    fun b03_d_mixedProvenance_preservesPerItemGranularityAndUiBengaliHeadings() {
        // Real data mixed provenance: Class 6 Page 5 has PAGE_PINNED example + LESSON_REFERENCE example + CHAPTER_FALLBACK formulas
        val class6Page5 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 5)
        assertTrue(class6Page5.attributedWorkedExamples.any { it.provenance == BookContentProvenance.PAGE_PINNED })
        assertTrue(class6Page5.attributedWorkedExamples.any { it.provenance == BookContentProvenance.LESSON_REFERENCE })
        assertTrue(class6Page5.attributedFormulas.all { it.provenance == BookContentProvenance.CHAPTER_FALLBACK })

        // Real data mixed provenance: Class 8 Page 127 has PAGE_PINNED theorem + CHAPTER_FALLBACK worked example + CHAPTER_FALLBACK formulas
        val class8Page127 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_8, 127)
        assertTrue(class8Page127.attributedTheorems.any { it.provenance == BookContentProvenance.PAGE_PINNED })
        assertTrue(class8Page127.attributedWorkedExamples.any { it.provenance == BookContentProvenance.CHAPTER_FALLBACK })
        assertTrue(class8Page127.attributedFormulas.all { it.provenance == BookContentProvenance.CHAPTER_FALLBACK })

        // Compose UI check in Dark Mode on Class 6 Page 5
        val vm = MathViewModel(app, savedStateHandle = SavedStateHandle())
        vm.openBookPdfReader(BookId.CLASS_6, printedPage = 5, chapterNumber = 1)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.DARK) {
                val activeScreen by vm.screenStack.collectAsStateWithLifecycle()
                if (activeScreen.last() == com.example.ui.Screen.BookPdfReader) {
                    BookPdfReaderScreen(viewModel = vm)
                }
            }
        }
        composeTestRule.waitForIdle()

        // Formulas are CHAPTER_FALLBACK -> heading MUST be "অধ্যায়ভিত্তিক সূত্রাবলি:", NEVER "এই পৃষ্ঠার সূত্র"
        composeTestRule.onNodeWithTag("formula_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ভিত্তিক সূত্রাবলি:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("formula_section_heading_PAGE_PINNED").assertDoesNotExist()
        composeTestRule.onNodeWithText("এই পৃষ্ঠার সংশ্লিষ্ট গাণিতিক সূত্র:").assertDoesNotExist()

        // Worked examples have BOTH PAGE_PINNED and LESSON_REFERENCE headings on Page 5
        composeTestRule.onNodeWithTag("example_section_heading_PAGE_PINNED")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পৃষ্ঠার উদাহরণ:").assertIsDisplayed()

        composeTestRule.onNodeWithTag("example_section_heading_LESSON_REFERENCE")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("পাঠভিত্তিক উদাহরণ:").assertIsDisplayed()

        // Navigate to Class 9-10 Page 131 (PAGE_PINNED theorem + CHAPTER_FALLBACK example & formulas)
        vm.openBookPdfReader(BookId.CLASS_9_10, printedPage = 131, chapterNumber = 6)
        composeTestRule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        composeTestRule.onNodeWithTag("theorem_section_heading_PAGE_PINNED")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পৃষ্ঠার উপপাদ্য:").assertIsDisplayed()

        composeTestRule.onNodeWithTag("example_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ের সহায়ক উদাহরণ:").assertIsDisplayed()
    }

    @Test
    fun b03_e_fallbackItemsNeverFabricateRequestedPrintedPage() {
        // 1. Default-constructed items without explicit page numbers must NEVER match page 1 as PAGE_PINNED
        val defaultFormula = BookFormulaSpec("df", "শিরোনাম", "x=1", "ব্যাখ্যা")
        val defaultExample = BookWorkedExample("de", "উদা", "প্রশ্ন", listOf("ধাপ"), "১")
        val defaultTheorem = BookTheoremOrConstruction("dt", "উপপাদ্য", "১", "বিবৃতি")
        assertNull(defaultFormula.verifiedPrintedPage)
        assertNull(defaultExample.verifiedPrintedPage)
        assertNull(defaultTheorem.verifiedPrintedPage)

        val synChapter = BookChapterSpec(
            bookId = BookId.CLASS_6,
            chapterNumber = 1,
            chapterNumeralBn = "প্রথম অধ্যায়",
            titleBn = "অধ্যায়",
            printedStartPage = 1,
            printedEndPage = 5,
            linkedLab = BookInteractiveLabType.NUMBER_SYSTEM_EXPLORER,
            introductionBn = "সারসংক্ষেপ",
            learningObjectivesBn = listOf("লক্ষ্য"),
            formulas = listOf(defaultFormula),
            workedExamples = listOf(defaultExample),
            theoremsAndConstructions = listOf(defaultTheorem),
            subsections = emptyList(),
            exercisesListBn = emptyList()
        )
        val page1 = BookCurriculumRepository.buildStructuredPageContent(BookId.CLASS_6, synChapter, 1)
        assertEquals(BookContentProvenance.CHAPTER_FALLBACK, page1.attributedFormulas.single().provenance)
        assertNull(page1.attributedFormulas.single().sourcePrintedPage)
        assertEquals(BookContentProvenance.CHAPTER_FALLBACK, page1.attributedWorkedExamples.single().provenance)
        assertNull(page1.attributedWorkedExamples.single().sourcePrintedPage)
        assertEquals(BookContentProvenance.CHAPTER_FALLBACK, page1.attributedTheorems.single().provenance)
        assertNull(page1.attributedTheorems.single().sourcePrintedPage)

        // 2. Across all 4 books and all pages, no fallback/lesson item may claim sourcePrintedPage == requestedPage
        for (book in BookId.entries) {
            for (page in 1..book.maxPrintedPage) {
                val content = BookCurriculumRepository.getStructuredPageContent(book, page)
                (content.attributedFormulas + content.attributedWorkedExamples + content.attributedTheorems).forEach { attr ->
                    if (attr.provenance == BookContentProvenance.PAGE_PINNED) {
                        assertEquals(page, attr.sourcePrintedPage)
                    } else {
                        assertNotEquals(
                            "Fallback item on ${book.id} p.$page must not fabricate current page",
                            page,
                            attr.sourcePrintedPage
                        )
                    }
                    // Verify provenance note never mentions current page when not PAGE_PINNED
                    val note = formatProvenanceNoteBn(attr, content.chapterNumber)
                    if (attr.provenance != BookContentProvenance.PAGE_PINNED && attr.sourcePrintedPage == null) {
                        assertFalse(
                            "Note '$note' must not claim current page ${BengaliNumberFormatter.toBengaliDigits(page)}",
                            note.contains("বর্তমান পৃষ্ঠা")
                        )
                    }
                }
            }
        }
    }

    @Test
    fun b03_f_and_g_allFourBooksAndContentPreservation_verifiedAcrossAll47Chapters() {
        val expectedChapterCounts = mapOf(
            BookId.CLASS_6 to 8,
            BookId.CLASS_7 to 11,
            BookId.CLASS_8 to 11,
            BookId.CLASS_9_10 to 17
        )

        var totalChapters = 0
        for (book in BookId.entries) {
            val chapters = BookCurriculumRepository.getChapters(book)
            assertEquals(expectedChapterCounts.getValue(book), chapters.size)
            totalChapters += chapters.size

            for (ch in chapters) {
                val startContent = BookCurriculumRepository.getStructuredPageContent(book, ch.printedPageStart)
                assertEquals(ch.chapterNumber, startContent.chapterNumber)
                assertTrue("Chapter ${book.id}-${ch.chapterNumber} must preserve formulas", startContent.formulasOnPage.isNotEmpty())
                assertTrue("Chapter ${book.id}-${ch.chapterNumber} must preserve key definitions", startContent.keyDefinitionsBn.isNotEmpty())
                assertTrue("Chapter ${book.id}-${ch.chapterNumber} must preserve exercises", startContent.exerciseSummaryBn.isNotEmpty())
                assertTrue("Chapter ${book.id}-${ch.chapterNumber} must preserve rules", startContent.rulesOnPageBn.isNotEmpty())

                // Every documented worked example must resolve as PAGE_PINNED on its exact printed page
                for (ex in ch.workedExamples) {
                    val exPage = BookCurriculumRepository.getStructuredPageContent(book, ex.printedPage)
                    val matched = exPage.attributedWorkedExamples.firstOrNull { it.item.id == ex.id }
                    assertTrue("Worked example ${ex.id} must appear on its printedPage ${ex.printedPage}", matched != null)
                    assertEquals(BookContentProvenance.PAGE_PINNED, matched!!.provenance)
                    assertEquals(ex.printedPage, matched.sourcePrintedPage)
                }

                // Every documented theorem/construction must resolve as PAGE_PINNED on its exact printed page
                for (th in ch.theoremsOrConstructions) {
                    val thPage = BookCurriculumRepository.getStructuredPageContent(book, th.printedPage)
                    val matched = thPage.attributedTheorems.firstOrNull { it.item.id == th.id }
                    assertTrue("Theorem ${th.id} must appear on its printedPage ${th.printedPage}", matched != null)
                    assertEquals(BookContentProvenance.PAGE_PINNED, matched!!.provenance)
                    assertEquals(th.printedPage, matched.sourcePrintedPage)
                }
            }
        }
        assertEquals(47, totalChapters)
    }

    @Test
    fun b03_h_navigationCompatibility_pageAndChapterNavigationUpdateProvenance() {
        val vm = MathViewModel(app, savedStateHandle = SavedStateHandle())
        vm.openBookPdfReader(BookId.CLASS_8, printedPage = 141, chapterNumber = 9)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                BookPdfReaderScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        // On p.141 (Ch 9 start), theorem (p.142) is CHAPTER_FALLBACK -> heading is "অধ্যায়ভিত্তিক পুনরালোচনা:"
        composeTestRule.onNodeWithTag("theorem_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ভিত্তিক পুনরালোচনা:").assertIsDisplayed()

        // Navigate to p.142 -> theorem becomes PAGE_PINNED ("এই পৃষ্ঠার উপপাদ্য:")
        vm.updateBookReaderPage(BookId.CLASS_8, printedPage = 142, chapterNumber = 9)
        composeTestRule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(142, vm.selectedBookPrintedPage.value)
        composeTestRule.onNodeWithTag("theorem_section_heading_PAGE_PINNED")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পৃষ্ঠার উপপাদ্য:").assertIsDisplayed()

        // Chapter jump to Ch 10 p.149 -> theorem c8_10_th1 (p.149) is PAGE_PINNED
        vm.updateBookReaderPage(BookId.CLASS_8, printedPage = 149, chapterNumber = 10)
        composeTestRule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(149, vm.selectedBookPrintedPage.value)
        composeTestRule.onNodeWithTag("theorem_card_c8_10_th1")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun b03_i_emptyAndMissingContent_doesNotInventProvenanceOrItems() {
        // Real curriculum: Class 9-10 Ch 7 has workedExamples = emptyList()
        val class910Ch7Page = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_9_10, 138)
        assertTrue(
            "Class 9-10 Ch 7 has no worked examples and must not invent any",
            class910Ch7Page.attributedWorkedExamples.isEmpty()
        )
        assertTrue(class910Ch7Page.workedExamplesOnPage.isEmpty())

        // Real curriculum: Class 6 Ch 1 has theoremsOrConstructions = emptyList()
        val class6Ch1Page = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 5)
        assertTrue(
            "Class 6 Ch 1 has no theorems and must not invent any",
            class6Ch1Page.attributedTheorems.isEmpty()
        )
        assertTrue(class6Ch1Page.theoremsOnPage.isEmpty())

        // Synthetic completely empty chapter
        val emptyChapter = BookChapterSpec(
            bookId = BookId.CLASS_6,
            chapterNumber = 99,
            chapterNumeralBn = "৯৯",
            titleBn = "খালি অধ্যায়",
            printedStartPage = 1,
            printedEndPage = 2,
            linkedLab = BookInteractiveLabType.NUMBER_SYSTEM_EXPLORER,
            introductionBn = "",
            learningObjectivesBn = emptyList(),
            formulas = emptyList(),
            workedExamples = emptyList(),
            theoremsAndConstructions = emptyList(),
            subsections = emptyList(),
            exercisesListBn = emptyList()
        )
        val built = BookCurriculumRepository.buildStructuredPageContent(BookId.CLASS_6, emptyChapter, 1)
        assertTrue(built.attributedFormulas.isEmpty())
        assertTrue(built.attributedWorkedExamples.isEmpty())
        assertTrue(built.attributedTheorems.isEmpty())
        assertTrue(built.attributedRules.isEmpty())
        assertTrue(built.attributedAnswerKeys.isEmpty())
    }

    @Test
    fun b03_j_duplicateFallbackPrevention_noDuplicateItemsWhenCombiningSources() {
        // 1. All 4 books & all pages must have zero duplicate IDs in formulas, examples, theorems, and rules
        for (book in BookId.entries) {
            for (page in 1..book.maxPrintedPage) {
                val content = BookCurriculumRepository.getStructuredPageContent(book, page)
                val formulaIds = content.attributedFormulas.map { it.item.id }
                assertEquals(
                    "Duplicate formulas on ${book.id} p.$page",
                    formulaIds.distinct().size,
                    formulaIds.size
                )
                val exampleIds = content.attributedWorkedExamples.map { it.item.id }
                assertEquals(
                    "Duplicate worked examples on ${book.id} p.$page",
                    exampleIds.distinct().size,
                    exampleIds.size
                )
                val theoremIds = content.attributedTheorems.map { it.item.id }
                assertEquals(
                    "Duplicate theorems on ${book.id} p.$page",
                    theoremIds.distinct().size,
                    theoremIds.size
                )
                val ruleTexts = content.attributedRules.map { it.item }
                assertEquals(
                    "Duplicate rules on ${book.id} p.$page",
                    ruleTexts.distinct().size,
                    ruleTexts.size
                )
            }
        }

        // 2. Synthetic single-formula chapter where that formula is PAGE_PINNED on page 2 must NOT duplicate it via CHAPTER_FALLBACK
        val synChapter = BookChapterSpec(
            bookId = BookId.CLASS_7,
            chapterNumber = 1,
            chapterNumeralBn = "১",
            titleBn = "পরীক্ষা",
            printedStartPage = 1,
            printedEndPage = 3,
            linkedLab = BookInteractiveLabType.NUMBER_SYSTEM_EXPLORER,
            introductionBn = "সারসংক্ষেপ",
            learningObjectivesBn = listOf("লক্ষ্য"),
            formulas = listOf(
                BookFormulaSpec("single_f", "একক সূত্র", "a = b", "ব্যাখ্যা", printedPageRef = 2),
                BookFormulaSpec("extra_f", "সহায়ক সূত্র", "c = d", "ব্যাখ্যা")
            ),
            workedExamples = listOf(
                BookWorkedExample("single_ex", "একক উদা", "একটি প্রশ্ন", listOf("ধাপ ১"), "উত্তর", printedPageRef = 2)
            ),
            theoremsAndConstructions = listOf(
                BookTheoremOrConstruction("single_th", "উপপাদ্য", "১", "বিবৃতি", printedPageRef = 2)
            ),
            subsections = listOf(
                BookLessonSection(
                    lessonId = "syn_l1",
                    sectionCodeBn = "পাঠ ১",
                    titleBn = "পাঠ",
                    printedPage = 1,
                    printedPageEndValue = 3,
                    conceptExplanationBn = "ধারণা",
                    keyDefinitionsBn = listOf("তথ্য"),
                    keyRulesBn = listOf("নিয়ম"),
                    workedExampleTitleBn = "একটি প্রশ্ন", // identical problemStatementBn to single_ex
                    workedExampleStepsBn = listOf("ধাপ ১"),
                    workedExampleAnswerBn = "উত্তর",
                    miniCheckQuestionBn = "প্রশ্ন?",
                    miniCheckOptionsBn = listOf("ক", "খ"),
                    miniCheckCorrectIndex = 0,
                    miniCheckExplanationBn = "ব্যাখ্যা"
                )
            ),
            exercisesListBn = listOf("অনুশীলনী")
        )
        val built = BookCurriculumRepository.buildStructuredPageContent(BookId.CLASS_7, synChapter, 2)
        assertEquals(listOf("single_f", "extra_f"), built.attributedFormulas.map { it.item.id })
        assertEquals(BookContentProvenance.PAGE_PINNED, built.attributedFormulas[0].provenance)
        assertEquals(BookContentProvenance.CHAPTER_FALLBACK, built.attributedFormulas[1].provenance)
        assertEquals(listOf("single_ex"), built.attributedWorkedExamples.map { it.item.id })
        assertEquals(listOf("single_th"), built.attributedTheorems.map { it.item.id })

        // Verify all BookContentItemKind heading labels stay distinct between PAGE_PINNED and CHAPTER_FALLBACK
        BookContentItemKind.entries.forEach { kind ->
            val pinnedSample = AttributedBookContent("x", BookContentProvenance.PAGE_PINNED)
            val fallbackSample = AttributedBookContent("x", BookContentProvenance.CHAPTER_FALLBACK)
            assertNotEquals(
                "Heading for $kind must distinguish PAGE_PINNED vs CHAPTER_FALLBACK",
                pinnedSample.headingLabelBn(kind),
                fallbackSample.headingLabelBn(kind)
            )
        }
    }

    @Test
    fun b03_k_secondarySections_keyDefinitions_groupMixedProvenanceAndPreserveLegacy() {
        // 1. Real data check: Class 9-10 p.355 (Mathematicians Appendix) has PAGE_PINNED + CHAPTER_FALLBACK definitions
        val appendixContent = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_9_10, 355)
        assertTrue(appendixContent.attributedKeyDefinitions.any { it.provenance == BookContentProvenance.PAGE_PINNED })
        assertTrue(appendixContent.attributedKeyDefinitions.any { it.provenance == BookContentProvenance.CHAPTER_FALLBACK })

        val vm = MathViewModel(app, savedStateHandle = SavedStateHandle())
        vm.openBookPdfReader(BookId.CLASS_9_10, printedPage = 355, chapterNumber = 17)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        var useSyntheticCard by mutableStateOf(false)
        var syntheticCardContent by mutableStateOf(appendixContent)

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                if (!useSyntheticCard) {
                    BookPdfReaderScreen(viewModel = vm)
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        StructuredTextbookPageCard(
                            structuredContent = syntheticCardContent,
                            onOpenChapter = {},
                            onStartPractice = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("definition_section_heading_PAGE_PINNED")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পৃষ্ঠার সংজ্ঞা ও তথ্য:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ের সারসংক্ষেপ:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_section_heading_LESSON_REFERENCE").assertDoesNotExist()

        // 2. Real data check: Class 6 p.5 has LESSON_REFERENCE + CHAPTER_FALLBACK definitions (no PAGE_PINNED)
        val class6Page5 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 5)
        assertTrue(class6Page5.attributedKeyDefinitions.any { it.provenance == BookContentProvenance.LESSON_REFERENCE })
        assertTrue(class6Page5.attributedKeyDefinitions.any { it.provenance == BookContentProvenance.CHAPTER_FALLBACK })

        vm.openBookPdfReader(BookId.CLASS_6, printedPage = 5, chapterNumber = 1)
        composeTestRule.waitForIdle()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        composeTestRule.onNodeWithTag("definition_section_heading_LESSON_REFERENCE")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পাঠের মূল ধারণা:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ের সারসংক্ষেপ:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_section_heading_PAGE_PINNED").assertDoesNotExist()

        // 3. Direct StructuredTextbookPageCard test: mixed PAGE_PINNED + LESSON_REFERENCE preserves text & order
        val mixedDefs = listOf(
            AttributedBookContent("পাঠের প্রথম ধারণা", BookContentProvenance.LESSON_REFERENCE, sourceLessonId = "l1"),
            AttributedBookContent("পৃষ্ঠার নির্দিষ্ট সংজ্ঞা ক", BookContentProvenance.PAGE_PINNED, sourcePrintedPage = 12),
            AttributedBookContent("পাঠের দ্বিতীয় ধারণা", BookContentProvenance.LESSON_REFERENCE, sourceLessonId = "l1"),
            AttributedBookContent("পৃষ্ঠার নির্দিষ্ট সংজ্ঞা খ", BookContentProvenance.PAGE_PINNED, sourcePrintedPage = 12)
        )
        syntheticCardContent = StructuredTextbookPageContent(
            bookId = BookId.CLASS_6,
            printedPage = 12,
            pdfPage = 12,
            chapterNumber = 1,
            chapterTitleBn = "স্বাভাবিক সংখ্যা",
            sectionHeadingBn = "পাঠ ১",
            keyDefinitionsBn = mixedDefs.map { it.item },
            formulasOnPage = emptyList(),
            workedExamplesOnPage = emptyList(),
            exerciseSummaryBn = emptyList(),
            attributedKeyDefinitions = mixedDefs
        )
        composeTestRule.runOnUiThread { useSyntheticCard = true }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("definition_section_heading_PAGE_PINNED")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_item_PAGE_PINNED_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("• পৃষ্ঠার নির্দিষ্ট সংজ্ঞা ক").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_item_PAGE_PINNED_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("• পৃষ্ঠার নির্দিষ্ট সংজ্ঞা খ").assertIsDisplayed()

        composeTestRule.onNodeWithTag("definition_section_heading_LESSON_REFERENCE")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_item_LESSON_REFERENCE_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("• পাঠের প্রথম ধারণা").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_item_LESSON_REFERENCE_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("• পাঠের দ্বিতীয় ধারণা").assertIsDisplayed()

        composeTestRule.onNodeWithTag("definition_section_heading_CHAPTER_FALLBACK").assertDoesNotExist()
        composeTestRule.onNodeWithTag("definition_section_heading_UNVERIFIED_SOURCE").assertDoesNotExist()

        // 4. Legacy fallback check when attributedKeyDefinitions is empty
        val legacyCard = syntheticCardContent.copy(
            keyDefinitionsBn = listOf("পুরোনো সংজ্ঞা ১", "পুরোনো সংজ্ঞা ২"),
            attributedKeyDefinitions = emptyList()
        )
        composeTestRule.runOnUiThread { syntheticCardContent = legacyCard }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("definition_item_legacy_0")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("• পুরোনো সংজ্ঞা ১").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_item_legacy_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("definition_section_heading_PAGE_PINNED").assertDoesNotExist()
        composeTestRule.onNodeWithTag("definition_section_heading_LESSON_REFERENCE").assertDoesNotExist()
        composeTestRule.onNodeWithTag("definition_section_heading_CHAPTER_FALLBACK").assertDoesNotExist()
    }

    @Test
    fun b03_l_secondarySections_exercises_groupMixedChapterFallbackAndLessonReferenceSeparately() {
        // Real data check: Class 6 p.5 combines CHAPTER_FALLBACK exercise names and LESSON_REFERENCE solution guidance
        val class6Page5 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 5)
        val lessonExercises = class6Page5.attributedExercises.filter { it.provenance == BookContentProvenance.LESSON_REFERENCE }
        val chapterExercises = class6Page5.attributedExercises.filter { it.provenance == BookContentProvenance.CHAPTER_FALLBACK }
        assertTrue("Class 6 p.5 must have LESSON_REFERENCE exercise guidance", lessonExercises.isNotEmpty())
        assertTrue("Class 6 p.5 must have CHAPTER_FALLBACK exercise names", chapterExercises.isNotEmpty())

        val vm = MathViewModel(app, savedStateHandle = SavedStateHandle())
        vm.openBookPdfReader(BookId.CLASS_6, printedPage = 5, chapterNumber = 1)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.DARK) {
                BookPdfReaderScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("exercise_section_heading_LESSON_REFERENCE")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পাঠের অনুশীলনী কৌশল:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("exercise_item_LESSON_REFERENCE_0")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("📌 ${lessonExercises.first().item}").assertIsDisplayed()

        composeTestRule.onNodeWithTag("exercise_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ের অনুশীলনী নির্দেশিকা:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("exercise_item_CHAPTER_FALLBACK_0")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("📌 ${chapterExercises.first().item}").assertIsDisplayed()

        composeTestRule.onNodeWithTag("exercise_section_heading_PAGE_PINNED").assertDoesNotExist()
        composeTestRule.onNodeWithTag("exercise_section_heading_UNVERIFIED_SOURCE").assertDoesNotExist()

        // Existing chapter guide & practice navigation buttons remain functional
        composeTestRule.onNodeWithTag("structured_page_open_chapter_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(com.example.ui.Screen.BookChapterOverview, vm.screenStack.value.last())
    }

    @Test
    fun b03_m_secondarySections_answerKeys_groupIndividuallyWithoutFirstItemInheritance() {
        // 1. Unit check on groupByProvenance: deterministic order, intra-group sequence preserved, empty groups omitted
        val mixedOrder = listOf(
            AttributedBookContent("অধ্যায়-১", BookContentProvenance.CHAPTER_FALLBACK),
            AttributedBookContent("পাঠ-১", BookContentProvenance.LESSON_REFERENCE),
            AttributedBookContent("পৃষ্ঠা-১", BookContentProvenance.PAGE_PINNED, sourcePrintedPage = 5),
            AttributedBookContent("পাঠ-২", BookContentProvenance.LESSON_REFERENCE),
            AttributedBookContent("অধ্যায়-২", BookContentProvenance.CHAPTER_FALLBACK)
        )
        val grouped = groupByProvenance(mixedOrder)
        assertEquals(
            listOf(
                BookContentProvenance.PAGE_PINNED,
                BookContentProvenance.LESSON_REFERENCE,
                BookContentProvenance.CHAPTER_FALLBACK
            ),
            grouped.map { it.first }
        )
        assertEquals(listOf("পৃষ্ঠা-১"), grouped[0].second.map { it.item })
        assertEquals(listOf("পাঠ-১", "পাঠ-২"), grouped[1].second.map { it.item })
        assertEquals(listOf("অধ্যায়-১", "অধ্যায়-২"), grouped[2].second.map { it.item })

        // 2. Real curriculum check on Class 6 p.5 if answer keys span multiple provenance groups
        val class6Page5 = BookCurriculumRepository.getStructuredPageContent(BookId.CLASS_6, 5)
        val realGroups = groupByProvenance(class6Page5.attributedAnswerKeys)
        assertTrue("Class 6 p.5 must produce non-empty answer key groups", realGroups.isNotEmpty())

        // 3. UI test with reversed input order (.first() is LESSON_REFERENCE, followed by PAGE_PINNED & CHAPTER_FALLBACK)
        // Proves answer keys NEVER inherit .first().headingLabelBn(...)
        val reversedAnswerKeys = listOf(
            AttributedBookContent("পাঠ উত্তর ১", BookContentProvenance.LESSON_REFERENCE, sourceLessonId = "l1"),
            AttributedBookContent("পৃষ্ঠা উত্তর ১", BookContentProvenance.PAGE_PINNED, sourcePrintedPage = 5),
            AttributedBookContent("পাঠ উত্তর ২", BookContentProvenance.LESSON_REFERENCE, sourceLessonId = "l1"),
            AttributedBookContent("অধ্যায় উত্তর ১", BookContentProvenance.CHAPTER_FALLBACK, sourceChapterNumber = 1)
        )
        var cardContent by mutableStateOf(
            StructuredTextbookPageContent(
                bookId = BookId.CLASS_6,
                printedPage = 5,
                pdfPage = 5,
                chapterNumber = 1,
                chapterTitleBn = "স্বাভাবিক সংখ্যা",
                sectionHeadingBn = "পাঠ ১",
                keyDefinitionsBn = emptyList(),
                formulasOnPage = emptyList(),
                workedExamplesOnPage = emptyList(),
                exerciseSummaryBn = emptyList(),
                answerKeyOnPageBn = reversedAnswerKeys.map { it.item },
                attributedAnswerKeys = reversedAnswerKeys
            )
        )

        composeTestRule.setContent {
            MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    StructuredTextbookPageCard(
                        structuredContent = cardContent,
                        onOpenChapter = {},
                        onStartPractice = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("answer_key_section_heading_PAGE_PINNED")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("এই পৃষ্ঠার উত্তরমালা:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("answer_key_item_PAGE_PINNED_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("✔ পৃষ্ঠা উত্তর ১").assertIsDisplayed()

        composeTestRule.onNodeWithTag("answer_key_section_heading_LESSON_REFERENCE")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("পাঠের উত্তর নির্দেশিকা:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("answer_key_item_LESSON_REFERENCE_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("✔ পাঠ উত্তর ১").assertIsDisplayed()
        composeTestRule.onNodeWithTag("answer_key_item_LESSON_REFERENCE_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("✔ পাঠ উত্তর ২").assertIsDisplayed()

        composeTestRule.onNodeWithTag("answer_key_section_heading_CHAPTER_FALLBACK")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("অধ্যায়ের উত্তরমালা ও দ্রুত মিলকরণ:").assertIsDisplayed()
        composeTestRule.onNodeWithTag("answer_key_item_CHAPTER_FALLBACK_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("✔ অধ্যায় উত্তর ১").assertIsDisplayed()

        composeTestRule.onNodeWithTag("answer_key_section_heading_UNVERIFIED_SOURCE").assertDoesNotExist()

        // 4. Legacy unattributed fallback check for answerKeyOnPageBn
        composeTestRule.runOnUiThread {
            cardContent = cardContent.copy(
                answerKeyOnPageBn = listOf("পুরোনো উত্তর ১"),
                attributedAnswerKeys = emptyList()
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("answer_key_item_legacy_0")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("✔ পুরোনো উত্তর ১").assertIsDisplayed()
        composeTestRule.onNodeWithTag("answer_key_section_heading_PAGE_PINNED").assertDoesNotExist()
        composeTestRule.onNodeWithTag("answer_key_section_heading_LESSON_REFERENCE").assertDoesNotExist()
        composeTestRule.onNodeWithTag("answer_key_section_heading_CHAPTER_FALLBACK").assertDoesNotExist()
    }
}
