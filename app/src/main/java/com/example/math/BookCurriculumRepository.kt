package com.example.math

object BookCurriculumRepository {
    val allBooks: List<BookId> = BookId.entries

    private val chaptersByBook: Map<BookId, List<BookChapterSpec>> = mapOf(
        BookId.CLASS_6 to BookCurriculumClass6.chapters,
        BookId.CLASS_7 to BookCurriculumClass7.chapters,
        BookId.CLASS_8 to BookCurriculumClass8.chapters,
        BookId.CLASS_9_10 to BookCurriculumClass910.chapters
    )

    fun getChapters(bookId: BookId): List<BookChapterSpec> =
        chaptersByBook[bookId].orEmpty()

    fun getAllChapters(): List<BookChapterSpec> =
        allBooks.flatMap { getChapters(it) }

    fun getChapter(bookId: BookId, chapterNumber: Int): BookChapterSpec? =
        getChapters(bookId).firstOrNull { it.chapterNumber == chapterNumber }

    fun getLesson(bookId: BookId, chapterNumber: Int, lessonId: String): BookLessonSection? =
        getChapter(bookId, chapterNumber)?.lessons?.firstOrNull { it.id == lessonId }

    fun getChapterForPrintedPage(bookId: BookId, printedPage: Int): BookChapterSpec {
        val chapters = getChapters(bookId)
        val clamped = printedPage.coerceIn(1, bookId.maxPrintedPage)
        return chapters.firstOrNull { clamped in it.printedPageStart..it.printedPageEnd }
            ?: chapters.lastOrNull { clamped >= it.printedPageStart }
            ?: chapters.first()
    }

    fun getTotalLessonsCount(bookId: BookId): Int =
        getChapters(bookId).sumOf { it.lessons.size }

    fun getTotalFormulasCount(bookId: BookId): Int =
        getChapters(bookId).sumOf { it.formulas.size }

    fun getStructuredPageContent(bookId: BookId, printedPage: Int): StructuredTextbookPageContent {
        val safePrintedPage = printedPage.coerceIn(1, bookId.maxPrintedPage)
        val allChaptersInBook = getChapters(bookId)
        val chapter = getChapterForPrintedPage(bookId, safePrintedPage)
        return buildStructuredPageContent(
            bookId = bookId,
            chapter = chapter,
            printedPage = safePrintedPage,
            allChaptersInBook = allChaptersInBook
        )
    }

    internal fun buildStructuredPageContent(
        bookId: BookId,
        chapter: BookChapterSpec,
        printedPage: Int,
        allChaptersInBook: List<BookChapterSpec> = getChapters(bookId)
    ): StructuredTextbookPageContent {
        val safePrintedPage = printedPage.coerceIn(1, bookId.maxPrintedPage)
        val isBackCoverPage = safePrintedPage == bookId.maxPrintedPage
        val isMathematiciansAppendix = bookId == BookId.CLASS_9_10 && safePrintedPage in 355..356
        val isAnswerKeyPage = safePrintedPage in bookId.answerKeyStartPrintedPage..bookId.answerKeyEndPrintedPage
        val isSpecialNonLessonPage = isBackCoverPage || isMathematiciansAppendix || isAnswerKeyPage

        val matchingLesson = if (isSpecialNonLessonPage) {
            null
        } else {
            chapter.lessons.firstOrNull {
                safePrintedPage in it.printedPageStart..it.printedPageEnd
            } ?: chapter.lessons
                .filter { it.printedPageStart <= safePrintedPage }
                .maxByOrNull { it.printedPageStart }
        }

        val sectionHeadingBn = when {
            isBackCoverPage -> "সমাপনী পৃষ্ঠা ও মুদ্রণ তথ্য (NCTB)"
            isMathematiciansAppendix -> "গণিতবিদদের সংক্ষিপ্ত পরিচিতি (পৃষ্ঠা ৩৫৫–৩৫৬)"
            isAnswerKeyPage -> "উত্তরমালা (অধ্যায়ভিত্তিক সংক্ষিপ্ত উত্তর)"
            matchingLesson != null -> "পাঠ ${matchingLesson.code.removePrefix("পাঠ").trim()}: ${matchingLesson.titleBn}"
            else -> "অধ্যায় ${BengaliNumberFormatter.toBengaliDigits(chapter.chapterNumber)}: ${chapter.titleBn}"
        }

        val pageOffsetInChapter = (safePrintedPage - chapter.printedPageStart).coerceAtLeast(0)

        // 1. Formulas with item-level provenance (no fabricated printedPage)
        val pagePinnedFormulas = chapter.formulas
            .filter { it.verifiedPrintedPage == safePrintedPage }
            .map { formula ->
                AttributedBookContent(
                    item = formula,
                    provenance = BookContentProvenance.PAGE_PINNED,
                    sourcePrintedPage = safePrintedPage,
                    sourceLessonId = formula.lessonIdRef,
                    sourceLessonCodeBn = matchingLesson?.takeIf { it.lessonId == formula.lessonIdRef }?.sectionCodeBn,
                    sourceChapterNumber = chapter.chapterNumber
                )
            }
        val lessonRefFormulas = if (matchingLesson != null) {
            chapter.formulas
                .filter { it.lessonIdRef == matchingLesson.lessonId && it.verifiedPrintedPage != safePrintedPage }
                .map { formula ->
                    AttributedBookContent(
                        item = formula,
                        provenance = BookContentProvenance.LESSON_REFERENCE,
                        sourcePrintedPage = formula.verifiedPrintedPage,
                        sourceLessonId = matchingLesson.lessonId,
                        sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                }
        } else {
            emptyList()
        }
        val seenFormulaIds = (pagePinnedFormulas + lessonRefFormulas).map { it.item.id }.toMutableSet()
        val chapterFallbackFormulaCandidates = if (chapter.formulas.isNotEmpty()) {
            val idx = pageOffsetInChapter % chapter.formulas.size
            val secondIdx = (idx + 1) % chapter.formulas.size
            if (chapter.formulas.size > 1 && pageOffsetInChapter == 0) {
                chapter.formulas
            } else if (chapter.formulas.size > 1) {
                listOf(chapter.formulas[idx], chapter.formulas[secondIdx]).distinctBy { it.id }
            } else {
                listOf(chapter.formulas[idx])
            }
        } else {
            emptyList()
        }
        val chapterFallbackFormulas = chapterFallbackFormulaCandidates
            .filter { seenFormulaIds.add(it.id) }
            .map { formula ->
                AttributedBookContent(
                    item = formula,
                    provenance = BookContentProvenance.CHAPTER_FALLBACK,
                    sourcePrintedPage = formula.verifiedPrintedPage,
                    sourceLessonId = formula.lessonIdRef,
                    sourceChapterNumber = chapter.chapterNumber
                )
            }
        val attributedFormulas = (pagePinnedFormulas + lessonRefFormulas + chapterFallbackFormulas)
            .distinctBy { it.item.id }

        // 2. Worked examples with item-level provenance
        val pagePinnedExamples = chapter.workedExamples
            .filter { it.verifiedPrintedPage == safePrintedPage }
            .map { ex ->
                AttributedBookContent(
                    item = ex,
                    provenance = BookContentProvenance.PAGE_PINNED,
                    sourcePrintedPage = safePrintedPage,
                    sourceLessonId = ex.lessonIdRef,
                    sourceLessonCodeBn = matchingLesson?.takeIf { it.lessonId == ex.lessonIdRef }?.sectionCodeBn,
                    sourceChapterNumber = chapter.chapterNumber
                )
            }
        val explicitLessonExamples = if (matchingLesson != null) {
            chapter.workedExamples
                .filter { it.lessonIdRef == matchingLesson.lessonId && it.verifiedPrintedPage != safePrintedPage }
                .map { ex ->
                    AttributedBookContent(
                        item = ex,
                        provenance = BookContentProvenance.LESSON_REFERENCE,
                        sourcePrintedPage = ex.verifiedPrintedPage,
                        sourceLessonId = matchingLesson.lessonId,
                        sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                }
        } else {
            emptyList()
        }
        val existingProblemStatements = (pagePinnedExamples + explicitLessonExamples)
            .map { it.item.problemStatementBn.trim() }
            .toSet()
        val lessonEmbeddedExample = if (
            matchingLesson != null &&
            matchingLesson.workedExampleTitleBn.isNotBlank() &&
            matchingLesson.workedExampleStepsBn.isNotEmpty() &&
            matchingLesson.workedExampleTitleBn.trim() !in existingProblemStatements
        ) {
            listOf(
                AttributedBookContent(
                    item = BookWorkedExample(
                        id = "lesson_ex_${matchingLesson.lessonId}",
                        titleBn = "পাঠের উদাহরণ: ${matchingLesson.workedExampleTitleBn}",
                        problemStatementBn = matchingLesson.workedExampleTitleBn,
                        stepsBn = matchingLesson.workedExampleStepsBn,
                        finalAnswerBn = matchingLesson.workedExampleAnswerBn,
                        conceptNoteBn = matchingLesson.practicalApplicationBn,
                        printedPageRef = 0,
                        lessonIdRef = matchingLesson.lessonId
                    ),
                    provenance = BookContentProvenance.LESSON_REFERENCE,
                    sourcePrintedPage = null,
                    sourceLessonId = matchingLesson.lessonId,
                    sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                    sourceChapterNumber = chapter.chapterNumber
                )
            )
        } else {
            emptyList()
        }
        val seenExampleIds = (pagePinnedExamples + explicitLessonExamples + lessonEmbeddedExample)
            .map { it.item.id }
            .toMutableSet()
        val chapterFallbackExamples = if (pagePinnedExamples.isEmpty() && chapter.workedExamples.isNotEmpty()) {
            val candidate = chapter.workedExamples[pageOffsetInChapter % chapter.workedExamples.size]
            if (seenExampleIds.add(candidate.id)) {
                listOf(
                    AttributedBookContent(
                        item = candidate,
                        provenance = BookContentProvenance.CHAPTER_FALLBACK,
                        sourcePrintedPage = candidate.verifiedPrintedPage,
                        sourceLessonId = candidate.lessonIdRef,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
        val attributedWorkedExamples = (
            pagePinnedExamples + explicitLessonExamples + lessonEmbeddedExample + chapterFallbackExamples
        ).distinctBy { it.item.id }

        // 3. Theorems & constructions with item-level provenance
        val pagePinnedTheorems = chapter.theoremsOrConstructions
            .filter { it.verifiedPrintedPage == safePrintedPage }
            .map { th ->
                AttributedBookContent(
                    item = th,
                    provenance = BookContentProvenance.PAGE_PINNED,
                    sourcePrintedPage = safePrintedPage,
                    sourceLessonId = th.lessonIdRef,
                    sourceLessonCodeBn = matchingLesson?.takeIf { it.lessonId == th.lessonIdRef }?.sectionCodeBn,
                    sourceChapterNumber = chapter.chapterNumber
                )
            }
        val lessonRefTheorems = if (matchingLesson != null) {
            chapter.theoremsOrConstructions
                .filter { it.lessonIdRef == matchingLesson.lessonId && it.verifiedPrintedPage != safePrintedPage }
                .map { th ->
                    AttributedBookContent(
                        item = th,
                        provenance = BookContentProvenance.LESSON_REFERENCE,
                        sourcePrintedPage = th.verifiedPrintedPage,
                        sourceLessonId = matchingLesson.lessonId,
                        sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                }
        } else {
            emptyList()
        }
        val seenTheoremIds = (pagePinnedTheorems + lessonRefTheorems).map { it.item.id }.toMutableSet()
        val chapterFallbackTheorems = when {
            chapter.theoremsOrConstructions.isEmpty() -> emptyList()
            pageOffsetInChapter == 0 -> chapter.theoremsOrConstructions
                .filter { seenTheoremIds.add(it.id) }
                .map { th ->
                    AttributedBookContent(
                        item = th,
                        provenance = BookContentProvenance.CHAPTER_FALLBACK,
                        sourcePrintedPage = th.verifiedPrintedPage,
                        sourceLessonId = th.lessonIdRef,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                }
            pagePinnedTheorems.isEmpty() && lessonRefTheorems.isEmpty() -> chapter.theoremsOrConstructions
                .take(1)
                .filter { seenTheoremIds.add(it.id) }
                .map { th ->
                    AttributedBookContent(
                        item = th,
                        provenance = BookContentProvenance.CHAPTER_FALLBACK,
                        sourcePrintedPage = th.verifiedPrintedPage,
                        sourceLessonId = th.lessonIdRef,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                }
            else -> emptyList()
        }
        val attributedTheorems = (pagePinnedTheorems + lessonRefTheorems + chapterFallbackTheorems)
            .distinctBy { it.item.id }

        // 4. Rules & tips with item-level provenance
        val attributedRules = buildList {
            matchingLesson?.stepByStepRulesBn?.forEach { rule ->
                add(
                    AttributedBookContent(
                        item = rule,
                        provenance = BookContentProvenance.LESSON_REFERENCE,
                        sourceLessonId = matchingLesson.lessonId,
                        sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            }
            chapter.mathematicalRulesBn.forEach { rule ->
                add(
                    AttributedBookContent(
                        item = rule,
                        provenance = BookContentProvenance.CHAPTER_FALLBACK,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            }
            matchingLesson?.quickMemoryTipsBn?.forEach { tip ->
                add(
                    AttributedBookContent(
                        item = tip,
                        provenance = BookContentProvenance.LESSON_REFERENCE,
                        sourceLessonId = matchingLesson.lessonId,
                        sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            }
        }.distinctBy { it.item }

        // 5. Answer key summary with item-level provenance
        val attributedAnswerKeys = if (isAnswerKeyPage) {
            allChaptersInBook.flatMap { ch ->
                if (ch.answerKeySummaryBn.isNotEmpty()) {
                    ch.answerKeySummaryBn.map { ans ->
                        AttributedBookContent(
                            item = "অধ্যায় ${BengaliNumberFormatter.toBengaliDigits(ch.chapterNumber)}: $ans",
                            provenance = BookContentProvenance.CHAPTER_FALLBACK,
                            sourceChapterNumber = ch.chapterNumber
                        )
                    }
                } else {
                    ch.workedExamples.map { ex ->
                        AttributedBookContent(
                            item = "অধ্যায় ${BengaliNumberFormatter.toBengaliDigits(ch.chapterNumber)} (${ex.titleBn}): উত্তর = ${ex.finalAnswerBn}",
                            provenance = BookContentProvenance.CHAPTER_FALLBACK,
                            sourcePrintedPage = ex.verifiedPrintedPage,
                            sourceChapterNumber = ch.chapterNumber
                        )
                    }
                }
            }
        } else if (chapter.answerKeySummaryBn.isNotEmpty()) {
            chapter.answerKeySummaryBn.map { ans ->
                AttributedBookContent(
                    item = ans,
                    provenance = BookContentProvenance.CHAPTER_FALLBACK,
                    sourceChapterNumber = chapter.chapterNumber
                )
            }
        } else {
            attributedWorkedExamples.map { attrEx ->
                AttributedBookContent(
                    item = "${attrEx.item.titleBn}: চূড়ান্ত উত্তর = ${attrEx.item.finalAnswerBn}",
                    provenance = attrEx.provenance,
                    sourcePrintedPage = attrEx.sourcePrintedPage,
                    sourceLessonId = attrEx.sourceLessonId,
                    sourceLessonCodeBn = attrEx.sourceLessonCodeBn,
                    sourceChapterNumber = chapter.chapterNumber
                )
            }
        }

        // 6. Key definitions & concept summaries with item-level provenance
        val attributedKeyDefinitions = buildList {
            if (isMathematiciansAppendix) {
                add(
                    AttributedBookContent(
                        item = "ইউক্লিড, পিথাগোরাস, আর্যভট্ট, ব্রহ্মগুপ্ত, আল-খোয়ারিজমি, জন নেপিয়ার, দেকার্তে ও জর্জ ক্যান্টরের গাণিতিক অবদান।",
                        provenance = BookContentProvenance.PAGE_PINNED,
                        sourcePrintedPage = safePrintedPage,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            }
            if (chapter.summaryBn.isNotBlank()) {
                add(
                    AttributedBookContent(
                        item = chapter.summaryBn,
                        provenance = BookContentProvenance.CHAPTER_FALLBACK,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            }
            matchingLesson?.let { lesson ->
                if (lesson.conceptExplanationBn.isNotBlank()) {
                    add(
                        AttributedBookContent(
                            item = lesson.conceptExplanationBn,
                            provenance = BookContentProvenance.LESSON_REFERENCE,
                            sourceLessonId = lesson.lessonId,
                            sourceLessonCodeBn = lesson.sectionCodeBn,
                            sourceChapterNumber = chapter.chapterNumber
                        )
                    )
                }
                lesson.keyPointsBn.forEach { kp ->
                    add(
                        AttributedBookContent(
                            item = kp,
                            provenance = BookContentProvenance.LESSON_REFERENCE,
                            sourceLessonId = lesson.lessonId,
                            sourceLessonCodeBn = lesson.sectionCodeBn,
                            sourceChapterNumber = chapter.chapterNumber
                        )
                    )
                }
            }
            attributedTheorems.forEach { attrTh ->
                val th = attrTh.item
                add(
                    AttributedBookContent(
                        item = "${th.typeLabelBn} — ${th.titleBn}: ${th.statementBn}",
                        provenance = attrTh.provenance,
                        sourcePrintedPage = attrTh.sourcePrintedPage,
                        sourceLessonId = attrTh.sourceLessonId,
                        sourceLessonCodeBn = attrTh.sourceLessonCodeBn,
                        sourceChapterNumber = chapter.chapterNumber
                    )
                )
            }
        }

        // 7. Exercises summary with item-level provenance
        val attributedExercises = if (isAnswerKeyPage || isMathematiciansAppendix || isBackCoverPage) {
            allChaptersInBook.map { ch ->
                AttributedBookContent(
                    item = "অধ্যায় ${BengaliNumberFormatter.toBengaliDigits(ch.chapterNumber)} (${ch.titleBn}): অনুশীলনীর উত্তরমালা ও যাচাই নির্দেশিকা",
                    provenance = BookContentProvenance.CHAPTER_FALLBACK,
                    sourceChapterNumber = ch.chapterNumber
                )
            }
        } else {
            buildList {
                chapter.exerciseNamesBn.forEach { exName ->
                    add(
                        AttributedBookContent(
                            item = exName,
                            provenance = BookContentProvenance.CHAPTER_FALLBACK,
                            sourceChapterNumber = chapter.chapterNumber
                        )
                    )
                }
                matchingLesson?.stepByStepRulesBn?.forEach { rule ->
                    add(
                        AttributedBookContent(
                            item = "সমাধান কৌশল: $rule",
                            provenance = BookContentProvenance.LESSON_REFERENCE,
                            sourceLessonId = matchingLesson.lessonId,
                            sourceLessonCodeBn = matchingLesson.sectionCodeBn,
                            sourceChapterNumber = chapter.chapterNumber
                        )
                    )
                }
            }
        }

        return StructuredTextbookPageContent(
            bookId = bookId,
            printedPage = safePrintedPage,
            pdfPage = bookId.printedToPdfPage(safePrintedPage),
            chapterNumber = chapter.chapterNumber,
            chapterTitleBn = chapter.titleBn,
            sectionHeadingBn = sectionHeadingBn,
            keyDefinitionsBn = attributedKeyDefinitions.map { it.item },
            formulasOnPage = attributedFormulas.map { it.item },
            workedExamplesOnPage = attributedWorkedExamples.map { it.item },
            exerciseSummaryBn = attributedExercises.map { it.item },
            theoremsOnPage = attributedTheorems.map { it.item },
            rulesOnPageBn = attributedRules.map { it.item },
            answerKeyOnPageBn = attributedAnswerKeys.map { it.item },
            attributedFormulas = attributedFormulas,
            attributedWorkedExamples = attributedWorkedExamples,
            attributedTheorems = attributedTheorems,
            attributedKeyDefinitions = attributedKeyDefinitions,
            attributedRules = attributedRules,
            attributedExercises = attributedExercises,
            attributedAnswerKeys = attributedAnswerKeys,
            activeLessonId = matchingLesson?.lessonId,
            activeLessonCodeBn = matchingLesson?.sectionCodeBn,
            activeLessonTitleBn = matchingLesson?.titleBn
        )
    }

    fun searchAllBooks(
        query: String,
        filterType: BookSearchFilterType = BookSearchFilterType.ALL,
        bookFilter: BookId? = null
    ): List<BookSearchResult> {
        val trimmed = query.trim()
        val lowerQuery = trimmed.lowercase()
        val normalizedQuery = BengaliNumberFormatter.toEnglishDigits(lowerQuery)
        val booksToSearch = if (bookFilter != null) listOf(bookFilter) else allBooks
        val results = ArrayList<BookSearchResult>(80)

        fun matchesSingle(text: String): Boolean {
            if (trimmed.isEmpty()) return true
            val lower = text.lowercase()
            if (lower.contains(lowerQuery)) return true
            return BengaliNumberFormatter.toEnglishDigits(lower).contains(normalizedQuery)
        }

        fun matches(vararg texts: String): Boolean {
            if (trimmed.isEmpty()) return true
            for (text in texts) {
                if (matchesSingle(text)) return true
            }
            return false
        }

        fun matchesList(items: List<String>): Boolean {
            if (trimmed.isEmpty()) return true
            for (item in items) {
                if (matchesSingle(item)) return true
            }
            return false
        }

        outerBooks@ for (book in booksToSearch) {
            for (chapter in getChapters(book)) {
                if (results.size >= 80) break@outerBooks
                val chNumStr = chapter.chapterNumber.toString()
                val chNumBn = BengaliNumberFormatter.toBengaliDigits(chapter.chapterNumber)

                // 1. Chapter search
                if (filterType == BookSearchFilterType.ALL || filterType == BookSearchFilterType.CHAPTER) {
                    if (matches(chapter.titleBn, chapter.titleEn, chapter.summaryBn, "অধ্যায় $chNumBn", "chapter $chNumStr")) {
                        results.add(
                            BookSearchResult(
                                id = "ch_${book.id}_${chapter.chapterNumber}",
                                bookId = book,
                                chapterNumber = chapter.chapterNumber,
                                titleBn = "অধ্যায় $chNumBn: ${chapter.titleBn}",
                                subtitleBn = "${book.titleBn} • পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(chapter.printedPageStart)}–${BengaliNumberFormatter.toBengaliDigits(chapter.printedPageEnd)}",
                                snippetBn = chapter.summaryBn,
                                resultType = BookSearchFilterType.CHAPTER,
                                printedPage = chapter.printedPageStart
                            )
                        )
                        if (results.size >= 80) break@outerBooks
                    }
                }

                // 2. Lesson search
                if (filterType == BookSearchFilterType.ALL || filterType == BookSearchFilterType.LESSON) {
                    for (lesson in chapter.lessons) {
                        if (matches(lesson.titleBn, lesson.code, lesson.sectionCodeBn, lesson.conceptExplanationBn) ||
                            matchesList(lesson.keyPointsBn)
                        ) {
                            results.add(
                                BookSearchResult(
                                    id = "les_${lesson.id}",
                                    bookId = book,
                                    chapterNumber = chapter.chapterNumber,
                                    titleBn = "পাঠ ${lesson.code.removePrefix("পাঠ").trim()}: ${lesson.titleBn}",
                                    subtitleBn = "${book.shortLabelBn} • অধ্যায় $chNumBn • পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(lesson.printedPageStart)}",
                                    snippetBn = lesson.conceptExplanationBn,
                                    resultType = BookSearchFilterType.LESSON,
                                    lessonId = lesson.id,
                                    printedPage = lesson.printedPageStart
                                )
                            )
                            if (results.size >= 80) break@outerBooks
                        }
                    }
                }

                // 3. Formula search
                if (filterType == BookSearchFilterType.ALL || filterType == BookSearchFilterType.FORMULA) {
                    for (formula in chapter.formulas) {
                        if (matches(formula.titleBn, formula.expressionBn, formula.explanationBn, chapter.titleBn)) {
                            val pageTag = formula.verifiedPrintedPage?.let { " • পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(it)}" } ?: ""
                            results.add(
                                BookSearchResult(
                                    id = "frm_${formula.id}",
                                    bookId = book,
                                    chapterNumber = chapter.chapterNumber,
                                    titleBn = formula.titleBn,
                                    subtitleBn = "${book.shortLabelBn} • অধ্যায় $chNumBn (${chapter.titleBn})$pageTag",
                                    snippetBn = "${formula.expressionBn} — ${formula.explanationBn}",
                                    resultType = BookSearchFilterType.FORMULA,
                                    printedPage = formula.verifiedPrintedPage ?: chapter.printedPageStart
                                )
                            )
                            if (results.size >= 80) break@outerBooks
                        }
                    }
                }

                // 4. Worked example search
                if (filterType == BookSearchFilterType.ALL || filterType == BookSearchFilterType.EXAMPLE) {
                    for (ex in chapter.workedExamples) {
                        if (matches(ex.titleBn, ex.problemStatementBn, ex.finalAnswerBn) ||
                            matchesList(ex.stepsBn)
                        ) {
                            val exPage = ex.verifiedPrintedPage
                            val pageTag = exPage?.let { " • পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(it)}" } ?: ""
                            results.add(
                                BookSearchResult(
                                    id = "ex_${ex.id}",
                                    bookId = book,
                                    chapterNumber = chapter.chapterNumber,
                                    titleBn = ex.titleBn,
                                    subtitleBn = "${book.shortLabelBn} • অধ্যায় $chNumBn$pageTag",
                                    snippetBn = "${ex.problemStatementBn} (উত্তর: ${ex.finalAnswerBn})",
                                    resultType = BookSearchFilterType.EXAMPLE,
                                    printedPage = exPage ?: chapter.printedPageStart
                                )
                            )
                            if (results.size >= 80) break@outerBooks
                        }
                    }
                }

                // 5. Theorem / Construction search
                if (filterType == BookSearchFilterType.ALL || filterType == BookSearchFilterType.THEOREM) {
                    for (th in chapter.theoremsOrConstructions) {
                        if (matches(th.titleBn, th.typeLabelBn, th.statementBn) ||
                            matchesList(th.stepsBn)
                        ) {
                            val thPage = th.verifiedPrintedPage
                            val pageTag = thPage?.let { " • পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(it)}" } ?: ""
                            results.add(
                                BookSearchResult(
                                    id = "th_${th.id}",
                                    bookId = book,
                                    chapterNumber = chapter.chapterNumber,
                                    titleBn = "${th.typeLabelBn}: ${th.titleBn}",
                                    subtitleBn = "${book.shortLabelBn} • অধ্যায় $chNumBn$pageTag",
                                    snippetBn = th.statementBn,
                                    resultType = BookSearchFilterType.THEOREM,
                                    printedPage = thPage ?: chapter.printedPageStart
                                )
                            )
                            if (results.size >= 80) break@outerBooks
                        }
                    }
                }
            }
        }

        // 6. Question search if requested
        if (results.size < 80 && (filterType == BookSearchFilterType.ALL || filterType == BookSearchFilterType.QUESTION)) {
            outerQuestions@ for (book in booksToSearch) {
                for (chapter in getChapters(book)) {
                    val questions = BookQuestionEngine.getQuestionsForChapter(book, chapter.chapterNumber)
                    for (q in questions) {
                        if (matches(q.promptBn, q.explanationBn, q.correctTextAnswer, q.provenance.badgeBn)) {
                            val pageTag = q.sourcePrintedPage?.let { " • পৃষ্ঠা ${BengaliNumberFormatter.toBengaliDigits(it)}" } ?: ""
                            results.add(
                                BookSearchResult(
                                    id = "q_${q.id}",
                                    bookId = book,
                                    chapterNumber = chapter.chapterNumber,
                                    titleBn = "${q.provenance.badgeBn} (${q.format.labelBn})",
                                    subtitleBn = "${book.shortLabelBn} • অধ্যায় ${BengaliNumberFormatter.toBengaliDigits(chapter.chapterNumber)} (${chapter.titleBn})$pageTag",
                                    snippetBn = q.promptBn,
                                    resultType = BookSearchFilterType.QUESTION,
                                    printedPage = q.sourcePrintedPage ?: chapter.printedPageStart
                                )
                            )
                            if (results.size >= 80) break@outerQuestions
                        }
                    }
                }
            }
        }

        return results
    }
}
