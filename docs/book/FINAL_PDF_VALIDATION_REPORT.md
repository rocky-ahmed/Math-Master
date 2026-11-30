# MATH MASTER — FINAL PDF & TEXTBOOK VALIDATION REPORT (MODULE 14)

> **Current Asset Availability Notice (Packet A-07 / Packet B-06 Reconciliation):**
> - **Currently Bundled on Disk (`app/src/main/assets/books/`):** **`class_6.pdf`** (`5,372,426` bytes, `161` PDF pp.), **`class_7.pdf`** (`6,391,697` bytes, `181` PDF pp.), and **`class_8.pdf`** (`6,459,157` bytes, `190` PDF pp.) — **`3` PDFs totaling `18,223,280` bytes (`532` PDF pp. / `517` printed pp.)**.
> - **Class 9–10 PDF (`class_9_10.pdf`):** **UNAVAILABLE / NOT BUNDLED ON DISK** in the current workspace. Per **`A-07`**, PDF canvas mode is disabled when the asset is missing and the app automatically falls back to the **Structured Digital Textbook Reader** covering all `17` Class 9–10 chapters (`BookCurriculumClass910.kt`) with `B-03` item-level `BookContentProvenance`.
> - *Historical Note:* The tables below preserve the earlier 4-PDF baseline validation when `class_9_10.pdf` was previously included.

**Application Name:** Math Master  
**Module:** Module 14 — `BOOK (পাঠ্যবই)` (Offline NCTB Secondary Mathematics System)  
**Target Classes:** Class 6, Class 7, Class 8, and Class 9–10  
**Total Verified Structured Chapters:** **47 Chapters** (`8 + 11 + 11 + 17`)  
**Current On-Disk Bundled PDFs:** **3 Files / 532 PDF Pages** (`161 + 181 + 190`; `517` printed pages); **Model Metadata (All 4 Books):** `894` PDF / `874` printed pages (`+5` front-matter offset)

---

## 1. Historical Packaged PDF Asset Binary, Checksum & Structural Audit *(Baseline Snapshot)*

All four textbook PDF specifications below reflect the historical 4-PDF audit (`class_6.pdf`, `class_7.pdf`, `class_8.pdf` remain present and verified on disk; `class_9_10.pdf` is currently missing/unavailable on disk and served via `A-07` Structured fallback):

| Book ID | Asset Path | Exact File Size (Bytes) | Size (MiB) | SHA-256 Checksum | Actual PDF Pages | Printed Pages (`+5` Offset) | Chapters | Structural Match |
| :--- | :--- | ---: | ---: | :--- | :---: | :---: | :---: | :---: |
| `CLASS_6` | `app/src/main/assets/books/class_6.pdf` | `5,372,426` | `5.12 MiB` | `124f9e02f1acc31cc54cbec797c1efbe7cf823c2e63050492581634bb174e5db` | **161** | `1–156` | `8` | **100% MATCH** |
| `CLASS_7` | `app/src/main/assets/books/class_7.pdf` | `6,391,697` | `6.10 MiB` | `39e50f015d1eb328824a6ce1b8df7dcafac834a748e4f1af07ad523b830a4871` | **181** | `1–176` | `11` | **100% MATCH** |
| `CLASS_8` | `app/src/main/assets/books/class_8.pdf` | `6,459,157` | `6.16 MiB` | `7b2e5b1dd718ed5684a0bacdfd9970d9eb99dbaa015feb07a88cddfbca6a1574` | **190** | `1–185` | `11` | **100% MATCH** |
| `CLASS_9_10` | `app/src/main/assets/books/class_9_10.pdf` | `12,969,807` | `12.37 MiB` | `df1cbcf4f4451de94e3a57b7fbed3cf94fd4dbe031a571b85999a9591d2d65c0` | **362** | `1–357` | `17` | **100% MATCH** |
| **TOTAL** | **4 Bundled NCTB Textbooks** | **`31,193,087`** | **`29.75 MiB`** | **All 4 SHA-256 Hashes Verified** | **894** | **874** | **47** | **100% MATCH** |

---

## 2. Offline Extraction & `PdfRenderer` Verification (`BUG-09` Printed-to-PDF Offset & `BUG-35` Book PDF Reader Concurrency, Bitmap Memory Management, `Mutex` Serialization & `LruCache` Optimization)

1. **Synchronized Atomic Offline Extraction (`resolveOfflinePdfFile` in `BookReaderAndLabsScreens.kt`, `BUG-35`)**:
   - Extracts `books/class_6.pdf`, `books/class_7.pdf`, `books/class_8.pdf`, and `books/class_9_10.pdf` from APK `AssetManager` to `File(context.cacheDir, "cached_${bookId.id}_${System.nanoTime()}.pdf.tmp")` under `pdfExtractionLock` and atomically renames to `cached_${bookId.id}.pdf`.
   - Subsequent page turns and zoom operations reuse the cached file in `context.cacheDir` with zero redundant asset stream copying.
2. **Page Rendering, `BookPdfRenderCache` & Zoom Handling (`BookPdfReaderScreen`, `BUG-35`)**:
   - Uses `BookPdfRenderCache.renderMutex` (`Mutex`) and `ParcelFileDescriptor.open(pdfFile, MODE_READ_ONLY).use { pfd -> PdfRenderer(pfd).use { renderer -> ... } }` on `Dispatchers.IO` to prevent concurrent `PdfRenderer` access or file descriptor leaks.
   - Caches rendered bitmaps in a bounded `LruCache<String, Bitmap>(12)` using `Bitmap.Config.RGB_565` bitmap memory management with an `OutOfMemoryError` cache-eviction fallback, clamps bitmap dimensions (`width.coerceIn(300, 1600)`, `height.coerceIn(400, 2200)`), and debounces zoom slider re-renders by `100ms` (`delay(100L)`).
   - Includes `BackHandler { viewModel.navigateBack() }` in both `BookPdfReaderScreen` and `BookInteractiveLabScreen`.

---

## 3. Complete 47-Chapter & 894-Page Curriculum Validation

Verified by `EcosystemUpgradeV7UnitTest.releaseCandidate_phaseD_all4PdfAssets894PagesAnd47Chapters`:

| Class | Book Enum | Chapters | PDF Page Count | Printed Page Range (`BookId.totalPrintedPages`) | Content Printed Pages | Answer Key Printed Pages |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| **Class 6** | `BookId.CLASS_6` | **8** (`1..8`) | **`161`** | `1 – 156` | `1 – 149` (PDF `6 – 154`) | `150 – 155` (PDF `155 – 160`) |
| **Class 7** | `BookId.CLASS_7` | **11** (`1..11`) | **`181`** | `1 – 176` | `1 – 169` (PDF `6 – 174`) | `170 – 175` (PDF `175 – 180`) |
| **Class 8** | `BookId.CLASS_8` | **11** (`1..11`) | **`190`** | `1 – 185` | `1 – 174` (PDF `6 – 179`) | `175 – 184` (PDF `180 – 189`) |
| **Class 9–10** | `BookId.CLASS_9_10` | **17** (`1..17`) | **`362`** | `1 – 357` | `1 – 344` (PDF `6 – 349`) | `345 – 354` (PDF `350 – 359`) |
| **Total** | **All 4 Books** | **47 Chapters** | **`894` Pages** | **`874` Printed Pages** | **`836` Chapter Pages** | **All 4 Answer Keys Verified** |
