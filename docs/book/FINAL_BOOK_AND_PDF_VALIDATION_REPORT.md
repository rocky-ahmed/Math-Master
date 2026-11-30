# Math Master — Final NCTB Book and PDF Validation Report

> **Current Asset & Provenance Notice (Packet A-07 / Packet B-03 / Packet B-06 Reconciliation):**
> - **Current On-Disk PDFs (`app/src/main/assets/books/`):** Only **3 PDFs** are currently bundled on disk — `class_6.pdf` (`5,372,426` bytes, `161` PDF pp.), `class_7.pdf` (`6,391,697` bytes, `181` PDF pp.), and `class_8.pdf` (`6,459,157` bytes, `190` PDF pp.), totaling **`18,223,280` bytes (`532` PDF pp. / `517` printed pp.)**.
> - **Class 9–10 Asset Status (`class_9_10.pdf`):** **MISSING / UNAVAILABLE ON DISK** in the current workspace (`BookModels.kt` retains metadata `books/class_9_10.pdf` / `362` PDF pp. / `357` printed pp. / `17` chapters). Per **Packet `A-07`**, the app detects missing bundled PDFs at runtime, disables PDF canvas mode for Class 9–10, and routes safely to the **Structured Digital Textbook Reader fallback** covering all 17 chapters.
> - **Structured Digital Coverage & `B-03` Provenance:** All **4 books (`47` chapters)** remain 100% offline-accessible in Structured Digital mode with explicit item-level `BookContentProvenance` (`PAGE_PINNED`, `LESSON_REFERENCE`, `CHAPTER_FALLBACK`, `UNVERIFIED_SOURCE`) and per-provenance UI grouping (`B-03`, verified by `31/31` focused tests).
> - *Historical Snapshot Note:* Sections 1–3 below preserve the historical Phase 1–3 4-PDF validation record from when `class_9_10.pdf` was present on disk.

**Historical Scope**: Module 14 (`BOOK — পাঠ্যবই`), Historically Verified 4 NCTB PDF Specifications (`class_6.pdf`, `class_7.pdf`, `class_8.pdf`, historical `class_9_10.pdf`), 47 Chapters, 894 Model PDF Pages (`874` Printed Pages), Hybrid Structured & Native `PdfRenderer` Reader, 12 Interactive Math Labs, Chapter Practice (`BUG-22`, `BUG-26`, `BUG-29`), and Spaced-Repetition Revision Hub (`BUG-27`, `BUG-31`, `BUG-35`).

---

## 1. Historical Bundled NCTB PDF Asset Inventory (`app/src/main/assets/books/` — See Notice Above for Current On-Disk Availability)

At the time of the earlier 4-PDF binary audit, the four PDF specifications below were inspected (`BookModels.kt` & `EcosystemUpgradeV7UnitTest`); in the current workspace, **`class_6.pdf`**, **`class_7.pdf`**, and **`class_8.pdf`** remain bundled on disk while **`class_9_10.pdf` is unavailable on disk (handled via `A-07` Structured Reader fallback)**:

| BookId | Exact Asset Path | Exact Size (Bytes) | Size (MiB) | SHA-256 Checksum | PDF Pages | Printed Pages (`BookId.totalPrintedPages`) | Chapters | Page Offset (`pdfPage = printedPage + 5`) | Status |
| :--- | :--- | ---: | ---: | :--- | :-: | :-: | :-: | :-: | :--- |
| **`CLASS_6`** | `app/src/main/assets/books/class_6.pdf` | `5,372,426` | `5.12 MiB` | `124f9e02f1acc31cc54cbec797c1efbe7cf823c2e63050492581634bb174e5db` | **`161`** | `1`–`156` (Ch 1–8: `1–149`, Ans: `150–155`) | `8` | `+5` (`pdfPage - 5`) | **VERIFIED** |
| **`CLASS_7`** | `app/src/main/assets/books/class_7.pdf` | `6,391,697` | `6.10 MiB` | `39e50f015d1eb328824a6ce1b8df7dcafac834a748e4f1af07ad523b830a4871` | **`181`** | `1`–`176` (Ch 1–11: `1–169`, Ans: `170–175`) | `11` | `+5` (`pdfPage - 5`) | **VERIFIED** |
| **`CLASS_8`** | `app/src/main/assets/books/class_8.pdf` | `6,459,157` | `6.16 MiB` | `7b2e5b1dd718ed5684a0bacdfd9970d9eb99dbaa015feb07a88cddfbca6a1574` | **`190`** | `1`–`185` (Ch 1–11: `1–174`, Ans: `175–184`) | `11` | `+5` (`pdfPage - 5`) | **VERIFIED** |
| **`CLASS_9_10`** | `app/src/main/assets/books/class_9_10.pdf` | `12,969,807` | `12.37 MiB` | `df1cbcf4f4451de94e3a57b7fbed3cf94fd4dbe031a571b85999a9591d2d65c0` | **`362`** | `1`–`357` (Ch 1–17: `1–344`, Ans: `345–354`) | `17` | `+5` (`pdfPage - 5`) | **VERIFIED** |
| **Total** | **4 Bundled NCTB PDFs** | **`31,193,087`** | **`29.75 MiB`** | **All 4 Checksums Verified** | **`894`** | **`874` Printed Pages** | **`47`** | **`+5` Uniform Offset** | **100% VERIFIED** |

### Full SHA-256 Digest Reference
- `app/src/main/assets/books/class_6.pdf`: `124f9e02f1acc31cc54cbec797c1efbe7cf823c2e63050492581634bb174e5db`
- `app/src/main/assets/books/class_7.pdf`: `39e50f015d1eb328824a6ce1b8df7dcafac834a748e4f1af07ad523b830a4871`
- `app/src/main/assets/books/class_8.pdf`: `7b2e5b1dd718ed5684a0bacdfd9970d9eb99dbaa015feb07a88cddfbca6a1574`
- `app/src/main/assets/books/class_9_10.pdf`: `df1cbcf4f4451de94e3a57b7fbed3cf94fd4dbe031a571b85999a9591d2d65c0`

---

## 2. Hybrid Reader (`BookReaderAndLabsScreens.kt`)

### 2.1 Native `PdfRenderer` Mode (`PreferredReaderViewMode.PDF_CANVAS`, `BUG-09` & `BUG-35`)
- **Book PDF Reader Concurrency, Bitmap Memory Management, `Mutex` Serialization & `LruCache` Optimization (`BUG-35`)**:
  - **Synchronized Atomic Asset Extraction (`resolveOfflinePdfFile`, `BUG-35`)**:
    - Copies the bundled PDF from `context.assets.open("books/${bookId.id}.pdf")` to a unique temporary file `cached_${bookId.id}_${System.nanoTime()}.pdf.tmp` in `context.cacheDir` under `pdfExtractionLock` synchronization and atomically renames to `cached_${bookId.id}.pdf`.
  - **Serialized Rendering & Bounded Cache (`BookPdfRenderCache`, `BUG-35`)**:
    - Serializes `PdfRenderer.openPage` operations using a coroutine `Mutex` (`renderMutex`).
    - Caches rendered page bitmaps in a bounded `LruCache<String, Bitmap>(12)` using `Bitmap.Config.RGB_565` (50% lower memory footprint than `ARGB_8888`) with an automatic `OutOfMemoryError` cache-eviction fallback.
- **Zoom & Page Controls**:
  - Supports `1.0x`, `1.25x`, `1.5x`, `2.0x`, `2.5x`, and `3.0x` zoom chips, direct printed-page and PDF-page jump (`BUG-09`), and 1-tap page bookmarking (`toggleBookPageBookmark`).

### 2.2 Structured Native Page Mode (`PreferredReaderViewMode.STRUCTURED`)
- Renders rich Bengali mathematical cards for every printed page across all 47 chapters (`BookCurriculumRepository.getStructuredPageContent`), including:
  - Learning objectives, concept blocks, highlighted formula boxes, step-by-step worked examples, common mistakes, and exercise problem sets.
  - Direct **"ল্যাব খুলুন"** deep links to all **12 Interactive Textbook Math Labs** (`BookInteractiveLabType`).

---

## 3. Book Practice & Revision Hub Refinements (`BUG-22`, `BUG-26`, `BUG-27`, `BUG-29`, `BUG-31`)

1. **Bidirectional Question Navigation (`BUG-22` Fixed)**:
   - Students can navigate backward (`previousBookPracticeQuestion()`) and forward (`nextBookPracticeQuestion()`) during a Book Practice session without losing their selected options or typed answers, and already-submitted questions are locked against duplicate submission or score inflation.
2. **Fractional, Ratio, Mixed Fraction & Dotless Unit Equivalence (`BUG-26` & `BUG-29` Fixed)**:
   - `BookQuestionEngine.isTextEquivalent()` delegates fallback validation to `SharedMathEngine.isAnswerCorrect()`, supporting equivalent fractions (`১/২` vs `0.5` vs `২/৪`), mixed fractions (`১ ১/২` vs `1.5` vs `১ সমস্ত ১/২`), ratios (`৩ : ৪` vs `6 : 8`), and dotted/dotless Bengali unit suffixes (`২৪ সেমি`, `১৫০ বর্গসেমি`, `৩৬টি`).
3. **Multi-Book Filter Bar in Revision Hub (`BUG-27` Fixed)**:
   - `BookRevisionScreen` provides a horizontal filter chip bar (`সব বই` + `ষষ্ঠ শ্রেণি`, `সপ্তম শ্রেণি`, `অষ্টম শ্রেণি`, `নবম-দশম শ্রেণি`) that filters Spaced Revisions, Mistakes, Personal Notes, and Bookmarked Pages by textbook.
4. **Book Mistake & Spaced Revision Cross-Table Synchronization (`BUG-31` Fixed)**:
   - Normalizes `rawId = questionId.removePrefix("mistake_").removePrefix("BOOK_")` and `revItemId = "mistake_$rawId"` across `recordBookQuestionMistake`, `markBookMistakeResolved`, and `deleteBookMistake` so no orphaned or double-prefixed rows remain in `book_spaced_revision`, and synchronizes resolution states with `unified_mistake_notebook` (`"BOOK_$rawId"`).
