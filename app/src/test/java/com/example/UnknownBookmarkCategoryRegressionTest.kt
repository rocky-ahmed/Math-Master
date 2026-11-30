package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.LooksOne
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MathDatabase
import com.example.data.model.BookmarkEntity
import com.example.math.BookCurriculumRepository
import com.example.math.BookId
import com.example.ui.MathViewModel
import com.example.ui.Screen
import com.example.ui.screens.BookmarkCategoryResolution
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.navigateBookmarkSafely
import com.example.ui.screens.resolveBookmarkCategory
import com.example.ui.screens.resolveBookmarkCategoryUiMeta
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MathMasterTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp-xhdpi")
class UnknownBookmarkCategoryRegressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: MathDatabase

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("math_master_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = MathDatabase.getInstance(app)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        app.getSharedPreferences("math_master_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun createViewModel(): Pair<ViewModelStore, MathViewModel> {
        val store = ViewModelStore()
        val vm = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[MathViewModel::class.java]
        return store to vm
    }

    @Test
    fun supportedCategoriesRetainExpectedLabelsIconsAndNavigation() {
        val (store, vm) = createViewModel()
        try {
            val expectedMeta = mapOf(
                "TABLE" to Triple(BookmarkCategoryResolution.TABLE, "নামতা", Icons.AutoMirrored.Filled.MenuBook),
                "PRIME" to Triple(BookmarkCategoryResolution.PRIME, "মৌলিক সংখ্যা", Icons.Default.LooksOne),
                "SQUARE_CUBE" to Triple(BookmarkCategoryResolution.SQUARE_CUBE, "বর্গ ও ঘন", Icons.Default.Straighten),
                "FORMULA" to Triple(BookmarkCategoryResolution.FORMULA, "গাণিতিক সূত্র", Icons.Default.Functions),
                "FORMULA_LIBRARY" to Triple(BookmarkCategoryResolution.FORMULA_LIBRARY, "ফর্মুলা লাইব্রেরি", Icons.Default.School),
                "NUMBER_SYSTEM" to Triple(BookmarkCategoryResolution.NUMBER_SYSTEM, "বাস্তব সংখ্যা", Icons.Default.Functions),
                "SOLVER" to Triple(BookmarkCategoryResolution.SOLVER, "সমস্যা সমাধান", Icons.Default.Calculate),
                "PROBLEM_SOLVER" to Triple(BookmarkCategoryResolution.PROBLEM_SOLVER, "সমস্যা সমাধান", Icons.Default.Calculate),
                "BOOK_PAGE" to Triple(BookmarkCategoryResolution.BOOK_PAGE, "পাঠ্যবই পৃষ্ঠা", Icons.Default.PictureAsPdf),
                "BCS_PREP" to Triple(BookmarkCategoryResolution.BCS_PREP, "বিসিএস প্রস্তুতি", Icons.Default.School)
            )

            expectedMeta.forEach { (rawCategory, expected) ->
                val resolution = resolveBookmarkCategory(rawCategory)
                assertEquals(expected.first, resolution)
                assertTrue(resolution.isSupported)
                assertEquals(rawCategory, resolution.canonicalCategory)

                val meta = resolveBookmarkCategoryUiMeta(rawCategory, isBookPagePdfAvailable = true)
                assertEquals(expected.second, meta.labelBn)
                assertEquals(expected.third, meta.icon)
                assertTrue(meta.isNavigable)
                assertNull(meta.fallbackNoteBn)
            }

            // BOOK_PAGE icon switches cleanly when offline PDF is unavailable
            val digitalBookMeta = resolveBookmarkCategoryUiMeta("BOOK_PAGE", isBookPagePdfAvailable = false)
            assertEquals(Icons.AutoMirrored.Filled.MenuBook, digitalBookMeta.icon)
            assertTrue(digitalBookMeta.isNavigable)

            // Verify valid category navigation routes are preserved
            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("table_9", "TABLE", "৯ এর নামতা", "গুণ", "৯×১=৯"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.TableDetail, vm.currentScreen)
            assertEquals(9, vm.selectedTableNumber.value)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("prime_13", "PRIME", "১৩", "মৌলিক", "১৩"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.Primes, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("sq_4", "SQUARE_CUBE", "৪ এর বর্গ", "বর্গ", "৪² = ১৬"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.SquaresCubes, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("ns_cat_real", "NUMBER_SYSTEM", "বাস্তব সংখ্যা", "Real", "সংজ্ঞা"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.NumberSystem, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("solver_1", "SOLVER", "শতকরা", "সমাধান", "২০%"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.ProblemSolver, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("solver_legacy_1", "PROBLEM_SOLVER", "অনুপাত", "সমাধান", "২:৩"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.ProblemSolver, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("bcs_1", "BCS_PREP", "বিসিএস", "প্রস্তুতি", "সেট"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.BcsPreparation, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("lib_alg_1", "FORMULA_LIBRARY", "(a+b)²", "বীজগণিত", "a²+2ab+b²"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.FormulaLibrary, vm.currentScreen)

            val chapterFormula = BookCurriculumRepository.getChapters(BookId.CLASS_7).first().formulas.first()
            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("book_formula_${chapterFormula.id}", "FORMULA", chapterFormula.titleBn, chapterFormula.expressionBn, "সূত্র"),
                    null,
                    vm
                )
            )
            assertEquals(Screen.BookChapterOverview, vm.currentScreen)

            assertTrue(
                navigateBookmarkSafely(
                    BookmarkEntity("book_page_class_8_12", "BOOK_PAGE", "অষ্টম শ্রেণি • পৃষ্ঠা ১২", "অধ্যায় ১", "পৃষ্ঠা ১২"),
                    BookId.CLASS_8 to 12,
                    vm
                )
            )
            assertEquals(Screen.BookPdfReader, vm.currentScreen)
            assertEquals(BookId.CLASS_8, vm.selectedBookId.value)
            assertEquals(12, vm.selectedBookPrintedPage.value)
        } finally {
            store.clear()
        }
    }

    @Test
    fun unknownBlankAndMalformedCategoriesResolveToSafeBengaliFallbackWithoutSilentCoercion() {
        val (store, vm) = createViewModel()
        try {
            vm.navigateTo(Screen.Bookmarks)
            assertEquals(Screen.Bookmarks, vm.currentScreen)

            val untrustedCategories = listOf(
                "UNKNOWN_CATEGORY",
                "LEGACY_QUIZ",
                "QUIZ",
                "",
                "   ",
                "null",
                "table",
                " TABLE ",
                "BOOK_PAGE_V2",
                "CORRUPT_#01\nBAD"
            )

            untrustedCategories.forEachIndexed { idx, badCategory ->
                val resolution = resolveBookmarkCategory(badCategory)
                assertEquals(
                    "Category '$badCategory' must resolve to UNKNOWN instead of coercing to a valid category",
                    BookmarkCategoryResolution.UNKNOWN,
                    resolution
                )
                assertFalse(resolution.isSupported)
                assertNull(resolution.canonicalCategory)

                val meta = resolveBookmarkCategoryUiMeta(badCategory)
                assertEquals("অজানা বিভাগ", meta.labelBn)
                assertEquals(Icons.Default.Bookmark, meta.icon)
                assertEquals("অজানা বুকমার্ক বিভাগ", meta.iconContentDescription)
                assertFalse(meta.isNavigable)
                assertNotNull(meta.fallbackNoteBn)
                assertTrue(meta.fallbackNoteBn!!.contains("অজানা বিভাগ"))

                val bookmark = BookmarkEntity(
                    id = "bad_bm_$idx",
                    category = badCategory,
                    titleBn = "সংরক্ষিত আইটেম $idx",
                    subtitleBn = "বিবরণ $idx",
                    detailBn = "বিস্তারিত $idx"
                )
                val navigated = navigateBookmarkSafely(
                    bookmark = bookmark,
                    bookPageTarget = null,
                    viewModel = vm
                )
                assertFalse("Unsupported category '$badCategory' must not navigate", navigated)
                assertEquals(Screen.Bookmarks, vm.currentScreen)
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun bookmarksScreenRendersUnknownAndBlankCategoriesSafelyAndPreservesRecord() {
        val validBookmark = BookmarkEntity(
            id = "table_7",
            category = "TABLE",
            titleBn = "৭ এর ঘরের নামতা",
            subtitleBn = "গুণ ও নামতা (১-৪০)",
            detailBn = "৭ × ১ = ৭",
            timestamp = 1_700_000_004_000L
        )
        val unknownBookmark = BookmarkEntity(
            id = "unknown_1",
            category = "LEGACY_ARCHIVE",
            titleBn = "পুরনো আর্কাইভ সূত্র",
            subtitleBn = "আর্কাইভ মডিউল",
            detailBn = "a² - b² = (a+b)(a-b)",
            timestamp = 1_700_000_003_000L
        )
        val blankBookmark = BookmarkEntity(
            id = "blank_1",
            category = "   ",
            titleBn = "ফাঁকা বিভাগ বুকমার্ক",
            subtitleBn = "অনির্ধারিত উৎস",
            detailBn = "বিবরণ সংরক্ষিত আছে",
            timestamp = 1_700_000_002_000L
        )
        val corruptedBookmark = BookmarkEntity(
            id = "corrupt_1",
            category = "CORRUPT_#99",
            titleBn = "",
            subtitleBn = "ক্ষতিগ্রস্ত মেটাডেটা",
            detailBn = "মূল তথ্য অক্ষত",
            timestamp = 1_700_000_001_000L
        )

        runBlocking(Dispatchers.IO) {
            db.mathDao().insertBookmark(validBookmark)
            db.mathDao().insertBookmark(unknownBookmark)
            db.mathDao().insertBookmark(blankBookmark)
            db.mathDao().insertBookmark(corruptedBookmark)
        }

        val (store, vm) = createViewModel()
        try {
            composeTestRule.runOnUiThread {
                vm.navigateTo(Screen.Bookmarks)
            }
            composeTestRule.setContent {
                MathMasterTheme(themeMode = AppThemeMode.LIGHT) {
                    BookmarksScreen(viewModel = vm)
                }
            }

            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                composeTestRule.onAllNodesWithTag("bookmark_item_table_7").fetchSemanticsNodes().isNotEmpty() &&
                    composeTestRule.onAllNodesWithTag("bookmark_item_unknown_1").fetchSemanticsNodes().isNotEmpty()
            }

            // Valid bookmark stays clickable and has no unknown badge
            composeTestRule.onNodeWithTag("bookmark_item_table_7")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
            assertTrue(
                composeTestRule.onAllNodesWithTag("bookmark_unknown_category_badge_table_7")
                    .fetchSemanticsNodes()
                    .isEmpty()
            )

            // Unknown, blank, and corrupted bookmarks render safely with Bengali fallback and disabled card navigation
            listOf(
                "unknown_1" to "পুরনো আর্কাইভ সূত্র",
                "blank_1" to "ফাঁকা বিভাগ বুকমার্ক",
                "corrupt_1" to "সংরক্ষিত বুকমার্ক"
            ).forEach { (id, expectedTitle) ->
                composeTestRule.onNodeWithTag("bookmark_item_$id")
                    .performScrollTo()
                    .assertIsDisplayed()
                    .assertIsNotEnabled()
                    .assertTextContains(expectedTitle, substring = true)

                composeTestRule.onNodeWithTag("bookmark_unknown_category_badge_$id", useUnmergedTree = true)
                    .assertTextContains("অজানা বিভাগ")
                composeTestRule.onNodeWithTag("bookmark_unknown_category_note_$id", useUnmergedTree = true)
                    .assertTextContains("সরাসরি নেভিগেশন সমর্থিত নয়", substring = true)
                composeTestRule.onNodeWithTag("delete_bookmark_$id")
                    .assertIsEnabled()
            }

            // Verify all original records are preserved intact in Room (no silent deletion or mutation)
            val storedBeforeDelete = runBlocking(Dispatchers.IO) { db.mathDao().getAllBookmarks().first() }
            assertEquals(4, storedBeforeDelete.size)
            assertEquals("LEGACY_ARCHIVE", storedBeforeDelete.first { it.id == "unknown_1" }.category)
            assertEquals("   ", storedBeforeDelete.first { it.id == "blank_1" }.category)
            assertEquals("CORRUPT_#99", storedBeforeDelete.first { it.id == "corrupt_1" }.category)
            assertEquals("পুরনো আর্কাইভ সূত্র", storedBeforeDelete.first { it.id == "unknown_1" }.titleBn)

            // Delete button on an unknown-category bookmark still works
            composeTestRule.onNodeWithTag("delete_bookmark_unknown_1")
                .performScrollTo()
                .performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                composeTestRule.onAllNodesWithTag("bookmark_item_unknown_1").fetchSemanticsNodes().isEmpty()
            }

            val storedAfterDelete = runBlocking(Dispatchers.IO) { db.mathDao().getAllBookmarks().first() }
            assertEquals(3, storedAfterDelete.size)
            assertTrue(storedAfterDelete.any { it.id == "blank_1" && it.category == "   " })
            assertTrue(storedAfterDelete.any { it.id == "corrupt_1" && it.category == "CORRUPT_#99" })

            // Valid bookmark navigation still routes accurately
            composeTestRule.onNodeWithTag("bookmark_item_table_7")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()
            assertEquals(Screen.TableDetail, vm.currentScreen)
            assertEquals(7, vm.selectedTableNumber.value)
        } finally {
            store.clear()
        }
    }
}
