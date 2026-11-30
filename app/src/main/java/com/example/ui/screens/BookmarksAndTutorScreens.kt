package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.LooksOne
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BookmarkEntity
import com.example.math.BengaliNumberFormatter
import com.example.math.BookCurriculumRepository
import com.example.math.BookId
import com.example.ui.MathViewModel
import com.example.ui.Screen
import com.example.ui.components.MathTopAppBar
import com.example.ui.theme.MathSpacing

@Composable
fun BookmarksScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler { viewModel.navigateBack() }

    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val appContext = LocalContext.current.applicationContext

    Column(modifier = modifier.fillMaxSize()) {
        MathTopAppBar(
            title = "বুকমার্ক সংগ্রহ",
            subtitle = "${BengaliNumberFormatter.toBn(bookmarks.size)} টি সংরক্ষিত আইটেম",
            onBackClick = { viewModel.navigateBack() }
        )

        if (bookmarks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.BookmarkRemove,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "এখনও কোনো বুকমার্ক যুক্ত করা হয়নি",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "নামতা, মৌলিক সংখ্যা অথবা সূত্রের পাশে থাকা বুকমার্ক আইকনে ট্যাপ করে এখানে সংরক্ষণ করতে পারেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            val bookmarksListState = com.example.ui.rememberManagedLazyListState(
                viewModel = viewModel,
                stateKey = "bookmarks:main"
            )
            LazyColumn(
                state = bookmarksListState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("bookmarks_list"),
                contentPadding = MathSpacing.screenListContentPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    val bookPageTarget = remember(bm.id, bm.category) {
                        if (bm.category == "BOOK_PAGE") {
                            val suffix = bm.id.removePrefix("book_page_")
                            val bookIdStr = suffix.substringBeforeLast("_", "class_6")
                            val printedPage = suffix.substringAfterLast("_", "1").toIntOrNull() ?: 1
                            BookId.fromId(bookIdStr) to printedPage
                        } else {
                            null
                        }
                    }
                    val isBookPagePdfAvailable = remember(appContext, bookPageTarget) {
                        bookPageTarget?.first?.let { isOfflinePdfAssetAvailable(appContext, it) } ?: true
                    }
                    val categoryMeta = remember(bm.category, isBookPagePdfAvailable) {
                        resolveBookmarkCategoryUiMeta(bm.category, isBookPagePdfAvailable)
                    }
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = categoryMeta.isNavigable) {
                                navigateBookmarkSafely(
                                    bookmark = bm,
                                    bookPageTarget = bookPageTarget,
                                    viewModel = viewModel
                                )
                            }
                            .testTag("bookmark_item_${bm.id}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (categoryMeta.isNavigable) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = categoryMeta.icon,
                                        contentDescription = categoryMeta.iconContentDescription,
                                        tint = if (categoryMeta.isNavigable) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                if (categoryMeta.fallbackNoteBn != null) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    ) {
                                        Text(
                                            text = categoryMeta.labelBn,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                                .testTag("bookmark_unknown_category_badge_${bm.id}")
                                        )
                                    }
                                }
                                Text(
                                    text = bm.titleBn.ifBlank { "সংরক্ষিত বুকমার্ক" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = bm.subtitleBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val detailText = if (bm.category == "BOOK_PAGE" && !isBookPagePdfAvailable && bookPageTarget != null) {
                                    "ডিজিটাল পাঠ্যবই পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(bookPageTarget.second)} (ডিজিটাল কনটেন্ট • মূল PDF অনুপলব্ধ)"
                                } else {
                                    bm.detailBn
                                }
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2
                                )
                                if (categoryMeta.fallbackNoteBn != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = categoryMeta.fallbackNoteBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("bookmark_unknown_category_note_${bm.id}")
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.removeBookmark(bm.id) },
                                modifier = Modifier.testTag("delete_bookmark_${bm.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "মুছে ফেলুন",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PracticeTutorScreen(
    viewModel: MathViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler { viewModel.navigateBack() }

    val number by viewModel.tutorNumber.collectAsStateWithLifecycle()
    val step by viewModel.tutorStep.collectAsStateWithLifecycle()
    val userAnswer by viewModel.tutorUserAnswer.collectAsStateWithLifecycle()
    val feedback by viewModel.tutorFeedback.collectAsStateWithLifecycle()
    val tutorCompleted by viewModel.tutorCompleted.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        MathTopAppBar(
            title = "ধাপে ধাপে নামতা টিউটর",
            subtitle = "${BengaliNumberFormatter.toBn(number)} এর ঘরের নামতা অনুশীলন",
            onBackClick = { viewModel.navigateBack() },
            actions = {
                IconButton(onClick = { viewModel.setTutorNumber(number) }) {
                    Icon(imageVector = Icons.Default.RestartAlt, contentDescription = "পুনরায় শুরু")
                }
            }
        )

        val tutorScrollState = com.example.ui.rememberManagedScrollState(
            viewModel = viewModel,
            stateKey = "practice_tutor:$number"
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(tutorScrollState)
                .padding(
                    start = MathSpacing.screenHorizontal,
                    end = MathSpacing.screenHorizontal,
                    top = MathSpacing.screenTop,
                    bottom = MathSpacing.screenBottom
                )
                .testTag("practice_tutor_list"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Tutor Progress Step indicator
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ধাপ: ${BengaliNumberFormatter.toBn(step)} / ১০",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${BengaliNumberFormatter.toBn(step * 10)}% সম্পন্ন",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { step / 10f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            // Interactive Math Step Challenge
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "নিচের সমস্যাটির সমাধান করুন:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Big Math Equation Prompt
                    Text(
                        text = "${BengaliNumberFormatter.toBn(number)}  ×  ${BengaliNumberFormatter.toBn(step)}  =  ?",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 36.sp
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Number input
                    OutlinedTextField(
                        value = userAnswer,
                        onValueChange = { viewModel.setTutorAnswerInput(it) },
                        enabled = !tutorCompleted,
                        label = { Text("আপনার উত্তর লিখুন (বাংলা বা ইংরেজি সংখ্যায়)") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { viewModel.checkTutorStep() }
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tutor_answer_input")
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (tutorCompleted) {
                        Button(
                            onClick = { viewModel.setTutorNumber(if (number < 40) number + 1 else 1) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("tutor_next_table_btn")
                        ) {
                            Text(
                                text = "পরবর্তী নামতা অনুশীলন করুন (${BengaliNumberFormatter.toBn(if (number < 40) number + 1 else 1)})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.checkTutorStep() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("tutor_check_btn")
                        ) {
                            Text(
                                text = if (step < 10) "উত্তর যাচাই ও পরবর্তী ধাপ" else "সম্পন্ন করুন",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    // Feedback message
                    if (feedback != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        val isCorrect = feedback!!.startsWith("সঠিক") || feedback!!.startsWith("অভিনন্দন")
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCorrect) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .semantics { liveRegion = LiveRegionMode.Polite }
                                .testTag("tutor_feedback_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isCorrect) Icons.Default.Check else Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    tint = if (isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = feedback!!,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isCorrect) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            // Quick table picker for practicing another number (1 to 40)
            Text(
                text = "অন্য যেকোনো ঘরের নামতা অনুশীলন করুন:",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(3, 7, 12, 17, 25).forEach { sampleNum ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (number == sampleNum) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { viewModel.setTutorNumber(sampleNum) }
                            .testTag("tutor_sample_table_$sampleNum")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${BengaliNumberFormatter.toBn(sampleNum)} এর ঘর",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (number == sampleNum) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

internal enum class BookmarkCategoryResolution(
    val canonicalCategory: String?,
    val labelBn: String,
    val isSupported: Boolean
) {
    TABLE("TABLE", "নামতা", true),
    PRIME("PRIME", "মৌলিক সংখ্যা", true),
    SQUARE_CUBE("SQUARE_CUBE", "বর্গ ও ঘন", true),
    FORMULA("FORMULA", "গাণিতিক সূত্র", true),
    FORMULA_LIBRARY("FORMULA_LIBRARY", "ফর্মুলা লাইব্রেরি", true),
    NUMBER_SYSTEM("NUMBER_SYSTEM", "বাস্তব সংখ্যা", true),
    SOLVER("SOLVER", "সমস্যা সমাধান", true),
    PROBLEM_SOLVER("PROBLEM_SOLVER", "সমস্যা সমাধান", true),
    BOOK_PAGE("BOOK_PAGE", "পাঠ্যবই পৃষ্ঠা", true),
    BCS_PREP("BCS_PREP", "বিসিএস প্রস্তুতি", true),
    UNKNOWN(null, "অজানা বিভাগ", false)
}

internal data class BookmarkCategoryUiMeta(
    val resolution: BookmarkCategoryResolution,
    val labelBn: String,
    val icon: ImageVector,
    val iconContentDescription: String?,
    val isNavigable: Boolean,
    val fallbackNoteBn: String?
)

internal fun resolveBookmarkCategory(category: String): BookmarkCategoryResolution =
    when (category) {
        "TABLE" -> BookmarkCategoryResolution.TABLE
        "PRIME" -> BookmarkCategoryResolution.PRIME
        "SQUARE_CUBE" -> BookmarkCategoryResolution.SQUARE_CUBE
        "FORMULA" -> BookmarkCategoryResolution.FORMULA
        "FORMULA_LIBRARY" -> BookmarkCategoryResolution.FORMULA_LIBRARY
        "NUMBER_SYSTEM" -> BookmarkCategoryResolution.NUMBER_SYSTEM
        "SOLVER" -> BookmarkCategoryResolution.SOLVER
        "PROBLEM_SOLVER" -> BookmarkCategoryResolution.PROBLEM_SOLVER
        "BOOK_PAGE" -> BookmarkCategoryResolution.BOOK_PAGE
        "BCS_PREP" -> BookmarkCategoryResolution.BCS_PREP
        else -> BookmarkCategoryResolution.UNKNOWN
    }

internal fun resolveBookmarkCategoryUiMeta(
    category: String,
    isBookPagePdfAvailable: Boolean = true
): BookmarkCategoryUiMeta {
    val resolution = resolveBookmarkCategory(category)
    return when (resolution) {
        BookmarkCategoryResolution.TABLE -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.AutoMirrored.Filled.MenuBook,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.PRIME -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.LooksOne,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.SQUARE_CUBE -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.Straighten,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.FORMULA -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.Functions,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.FORMULA_LIBRARY -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.School,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.NUMBER_SYSTEM -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.Functions,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.SOLVER,
        BookmarkCategoryResolution.PROBLEM_SOLVER -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.Calculate,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.BOOK_PAGE -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = if (isBookPagePdfAvailable) {
                Icons.Default.PictureAsPdf
            } else {
                Icons.AutoMirrored.Filled.MenuBook
            },
            iconContentDescription = if (isBookPagePdfAvailable) {
                "মূল পিডিএফ পৃষ্ঠা খুলুন"
            } else {
                "ডিজিটাল পাঠ্যবই কনটেন্ট খুলুন (মূল PDF অনুপলব্ধ)"
            },
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.BCS_PREP -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.School,
            iconContentDescription = null,
            isNavigable = true,
            fallbackNoteBn = null
        )
        BookmarkCategoryResolution.UNKNOWN -> BookmarkCategoryUiMeta(
            resolution = resolution,
            labelBn = resolution.labelBn,
            icon = Icons.Default.Bookmark,
            iconContentDescription = "অজানা বুকমার্ক বিভাগ",
            isNavigable = false,
            fallbackNoteBn = "অজানা বিভাগ • সরাসরি নেভিগেশন সমর্থিত নয়"
        )
    }
}

internal fun navigateBookmarkSafely(
    bookmark: BookmarkEntity,
    bookPageTarget: Pair<BookId, Int>?,
    viewModel: MathViewModel
): Boolean {
    return when (resolveBookmarkCategory(bookmark.category)) {
        BookmarkCategoryResolution.TABLE -> {
            val num = bookmark.id.removePrefix("table_").toIntOrNull() ?: 1
            viewModel.openTable(num)
            true
        }
        BookmarkCategoryResolution.FORMULA -> {
            if (bookmark.id.startsWith("book_formula_")) {
                val rawFormulaId = bookmark.id.removePrefix("book_formula_")
                val matchingChapter = BookCurriculumRepository.getAllChapters().firstOrNull { ch ->
                    ch.formulas.any { it.id == rawFormulaId }
                }
                if (matchingChapter != null) {
                    viewModel.openBookChapter(matchingChapter.bookId, matchingChapter.chapterNumber)
                } else {
                    viewModel.openBookHub()
                }
            } else {
                viewModel.openFormula(bookmark.id)
            }
            true
        }
        BookmarkCategoryResolution.FORMULA_LIBRARY -> {
            viewModel.openLibraryFormulaFromBookmark(bookmark.id)
            true
        }
        BookmarkCategoryResolution.PRIME -> {
            viewModel.navigateTo(Screen.Primes)
            true
        }
        BookmarkCategoryResolution.SQUARE_CUBE -> {
            viewModel.navigateTo(Screen.SquaresCubes)
            true
        }
        BookmarkCategoryResolution.NUMBER_SYSTEM -> {
            viewModel.navigateTo(Screen.NumberSystem)
            true
        }
        BookmarkCategoryResolution.SOLVER,
        BookmarkCategoryResolution.PROBLEM_SOLVER -> {
            viewModel.navigateTo(Screen.ProblemSolver)
            true
        }
        BookmarkCategoryResolution.BOOK_PAGE -> {
            val target = bookPageTarget
            if (target != null) {
                viewModel.openBookPdfReader(target.first, target.second)
                true
            } else {
                false
            }
        }
        BookmarkCategoryResolution.BCS_PREP -> {
            viewModel.navigateTo(Screen.BcsPreparation)
            true
        }
        BookmarkCategoryResolution.UNKNOWN -> false
    }
}
