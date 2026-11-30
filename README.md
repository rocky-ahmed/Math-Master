# Math Master (গণিত মাস্টার) — Visual Math Explorer 2.0

**Math Master** is a 100% offline-first Android mathematics education, NCTB textbook (`Class 6–10`), hybrid 2D + 3D visual math studio (**Visual Math Explorer 2.0**), crash-safe **Study Timer 2.0**, deterministic step-by-step problem solver, and BCS preparation application written in **Kotlin** with **Jetpack Compose (Material 3)** and **Room Database (`v11`, `22` entities, `10` migrations)**.

- **Official GitHub Repository:** [`https://github.com/rocky-ahmed/Math-Master`](https://github.com/rocky-ahmed/Math-Master) (`main` branch)
- **Application ID:** `com.aistudio.applet.ghqqzu` (`namespace = "com.example"`)
- **Version:** `2.0` (`versionCode = 2`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`, `minorApiLevel = 1`)
- **Offline Permissions:** `0` `<uses-permission>` entries declared in `AndroidManifest.xml` (no `INTERNET` permission; bundled `Hind Siliguri` `.ttf` fonts)
- **Active Checkpoints:**
  - **Packet A (`A-01`–`A-07`):** **CLOSED** — see [`docs/release/BUGFIX_PACKET_A_CHECKPOINT.md`](docs/release/BUGFIX_PACKET_A_CHECKPOINT.md) (`A-07` structured Class 9–10 fallback active; `class_9_10.pdf` asset missing on disk)
  - **Packet B (`B-01`–`B-06`):** **`B-01`–`B-05` IMPLEMENTED & FOCUSED-VERIFIED** (`B-06` documentation consistency audit in progress; see [`docs/release/BUGFIX_PACKET_B_CHECKPOINT.md`](docs/release/BUGFIX_PACKET_B_CHECKPOINT.md) for `B-01`–`B-03` evidence)

---

## 1. Key Capabilities & 14 Interactive Modules (`31` Navigation Routes)

1. **নামতা ও গুণন (`TablesScreen`)** — Interactive multiplication tables (`1..40` across 4 ranges of 10), step-by-step patterns, mastery tracking, and practice tutor (`BUG-61`, `BUG-62`).
2. **মৌলিক সংখ্যা (`PrimesScreen`)** — Sieve of Eratosthenes visualizer (`1..200`: `25` primes in `1..100`, `21` primes in `101..200`, `46` total), primality checker with Bengali digit normalization (`BUG-77`), prime factorization, and twin/co-prime explorer (`BUG-60`).
3. **বর্গ, ঘন ও মূল (`SquaresCubesScreen`)** — Squares (`বর্গ`, `1..20`), cubes (`ঘন`, `1..20`), square roots, cube roots, and digital root patterns (`B-04` KDoc range and Bengali/English terminology aligned to `1..20`).
4. **বীজগণিতের সূত্রাবলি (`FormulasScreen`)** — `22` `AlgebraicFormula` entries (`14` `SQUARE` + `8` `CUBE`), geometric visual proofs, and interactive numerical substitution (`BUG-60`, `BUG-62`).
5. **সমন্বিত সূত্র ভাণ্ডার (`FormulaLibraryScreen`)** — `73` `LibraryFormula` entries across `12` `FormulaSubject` categories (`Arithmetic`, `Number Theory`, `Algebra`, `Geometry`, `Mensuration`, `Trigonometry`, `Coordinate Geometry`, `Statistics`, `Probability`, `Sequences & Series`, `Commercial Math`, `Calculus`) with bookmark deep-linking (`BUG-19`) and mastery tracking.
6. **অনুশীলন ল্যাব (`PracticeLabScreen`)** — Multi-format interactive drills (`MCQ`, `KEYPAD`, `TRUE_FALSE`) across `12` `PracticeCategory` areas with instant diagnostic feedback and unified mistake sync (`BUG-24`, `BUG-29`, `BUG-59`, `BUG-62`, `A-05`).
7. **মানসিক গণিত চ্যালেঞ্জ (`MentalMathScreen`)** — Timed mental arithmetic speed drills across `10` `MentalMathCategory` modes, streak multipliers, mental calculation tricks, and theme-aware Dark-Mode summary review cards (`BUG-24`, `BUG-59`, `BUG-64`, `A-05`).
8. **বাস্তব সংখ্যা ও বিভাজ্যতা (`NumberSystemScreen`)** — `8` `NumberSystemCategory` conceptual sections, Number base converter (`Binary`, `Octal`, `Decimal`, `Hex`), Euclidean GCD/LCM, `16` divisibility rules (`2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 15, 16, 18, 25`), modular exponentiation, divisor analysis with Bengali digit normalization (`BUG-77`), and `MCQ`/`KEYPAD`/`TRUE_FALSE` practice (`BUG-17`, `BUG-23`, `BUG-61`, `F4-01`, `A-05`).
9. **গাণিতিক সমাধানকারী ইঞ্জিন (`ProblemSolverScreen`)** — Deterministic offline step-by-step Bengali problem solver across **`16` `SolverTopic` modules** (`BASIC_ARITHMETIC`, `FRACTIONS_DECIMALS`, `PERCENTAGE`, `RATIO_PROPORTION`, `PROFIT_LOSS`, `AVERAGE`, `SIMPLE_INTEREST`, `TIME_AND_WORK`, `SPEED_DISTANCE_TIME`, `NUMBER_SYSTEM_DIVISIBILITY`, `HCF_LCM`, `SQUARES_CUBES_ROOTS`, `LINEAR_EQUATIONS`, `QUADRATIC_EQUATIONS`, `FACTORIZATION`, `SIMPLIFICATION`) in `LEARNING`, `SHORTCUT`, and `BCS` modes, with hardened step self-check validation (`A-02`) and distributive algebraic simplification (`BUG-08`, `BUG-30`, `BUG-61`, `BUG-66`).
10. **ভিজ্যুয়াল ম্যাথ এক্সপ্লোরার ২.০ (`VisualExplorerScreen` + `VisualExplorerStudioLabs` + `Math3DGlViewport`)** — Hybrid 2D + True 3D Interactive Mathematics Studio organized across **`5` `VisualExplorerSection` tabs** (`GEOMETRY`, `ALGEBRA`, `NUMBER_LINE`, `FORMULAS`, `SOLID_3D`):
    - **`10` 3D Solids** (`CUBE`, `CUBOID`, `CYLINDER`, `CONE`, `SPHERE`, `TRIANGULAR_PRISM`, `HEMISPHERE`, `SQUARE_PYRAMID`, `HEXAGONAL_PRISM`, `FRUSTUM`) with $SO(3)$ rigid-body hinge net unfolding (`BUG-76`), exact non-linear volume fill (`BUG-76`), analytical 3D plane cross-section slicer (`HORIZONTAL`, `VERTICAL`, `ANGLED`), 9-stage Bengali pedagogical stepper (`BUG-72` duplicate checkpoint guard), and hardware EGL 24-bit/16-bit depth-buffer fallback (`BUG-73`).
    - **`5` Interactive Studio Lab Cards (`VisualExplorerStudioLabs.kt`) + 2D Visualizers**: Trigonometry Unit Circle & Elevation Lab, 3D $(X, Y, Z)$ Coordinate & Vector Lab + 2D Transformations (`BUG-55`), Algebra Tiles Lab + Balance Scale (`BUG-57`, `BUG-58`), Quadratic 2D + 3D $z = f(x, y)$ Surface Explorer, Fraction Operations + Multi-Whole Improper Fractions (`BUG-54`), plus 2D Geometry (`zoomScale`, theme-aware Canvas labels, 3-side triangles, `BUG-56`, `BUG-57`), Number Line, and Formula Visual Proofs including 3D Cube (`BUG-53`).
11. **কুইজ ও পরীক্ষা কেন্দ্র (`QuizzesScreen`)** — Full Exam Center with **`9` `ExamPresetType` presets** (`QUICK_TEST`, `TOPIC_TEST`, `MIXED_TEST`, `TIMED_MOCK`, `FULL_LENGTH_MOCK`, `BCS_PRELIMINARY_MOCK`, `CUSTOM_EXAM`, `PRACTICE_EXAM`, `REVIEW_INCORRECT`) and **`8` `QuizTopic` areas** (`MULTIPLICATION`, `PRIMES`, `SQUARES_CUBES`, `ALGEBRA`, `ARITHMETIC_PERCENTAGE`, `NUMBER_SYSTEM_DIVISIBILITY`, `GEOMETRY_MENSURATION`, `MIXED_CHALLENGE`), supporting `MCQ`, `NUMERICAL`, and `TRUE_FALSE` formats with exact `v2` session persistence, `MonotonicClock` timer tracking, `effectiveAnswersMap` uncommitted answer inclusion (`BUG-47`), safe transactional exam deletion (`BUG-48`, `F4-05B`), strict numeric/boolean separation (`A-01`), and submit-before-finish coordination (`A-06`).
12. **অগ্রগতি ও বিশ্লেষণ ড্যাশবোর্ড (`DashboardScreen`)** — Cross-module accuracy analytics, truthful `0`-streak initial cold-launch state & genuine qualifying activity tracking (`B-01`), qualifying-activity weekly strip & WCAG-compliant light/dark styling (`B-02`), crash-safe **Study Timer 2.0** (`StudyTimerFlushReceiptEntity` in Room `v10`, `BUG-74`, `BUG-78`, `BUG-86`), deduplicated `BOOK_`/`VISUAL_` Exam vs. Practice KPIs (`BUG-25`, `BUG-41`), chronological Exam/Quiz Performance Trend (`BUG-42`, `BUG-46`), time-windowed Topic Mastery isolation (`BUG-43`), Bengali topic normalization (`BUG-44`), DST-safe streak tracking (`BUG-45`), and Daily Goal configuration (`BUG-75`).
13. **পাঠ্যবই ও ইন্টারেক্টিভ ল্যাব (`BookHubAndDetailScreens` / `BookReaderAndLabsScreens`)** — Complete NCTB secondary curriculum across **4 books & `47` chapters** (Class 6: `8`, Class 7: `11`, Class 8: `11`, Class 9–10: `17`), **`12` `BookInteractiveLabType`s**, hybrid reader pairing native `PdfRenderer` (`+5` printed-page offset, `BookPdfRenderCache` `Mutex` + `LruCache(12)` + `RGB_565`, `1.0x`–`3.0x` zoom, `BUG-09`, `BUG-35`) with **Structured Digital Textbook** pages for all 47 chapters (`B-03` item-level `BookContentProvenance`: `PAGE_PINNED`, `LESSON_REFERENCE`, `CHAPTER_FALLBACK`, `UNVERIFIED_SOURCE`, plus per-provenance UI grouping), **A-07 missing-PDF detection & Structured Reader fallback** for Class 9–10, rational/unit answer validation (`A-03`, `BUG-26`, `BUG-29`), and bookmark/spaced-revision sync (`BUG-22`, `BUG-27`, `BUG-31`, `BUG-71`).
14. **বিসিএস প্রস্তুতি (`BcsPreparationScreen`) & বুকমার্ক (`BookmarksAndTutorScreens`)** — **`6` official `BcsExamProfile` modes**, `2` `BcsSyllabusVersion`s, `5` `BcsSyllabusUnit`s, `9` `BcsMathDomain`s, `14` `BcsPracticeMode`s, `6` `BcsMentalAbilityCategory`s, **`40` `BcsMathQuestion`s** (`22` verified previous BCS questions + `18` syllabus-aligned practice questions), **`12` `BcsMentalAbilityQuestion`s**, **`11` `BcsTopicGuideLesson`s**, **`6` `BcsMentalAbilityCategoryGuide`s**, durable `BCS-GC-02` goal-credit ledger (`bcs_goal_credit_records` in Room `v11`), profile-isolated progress & canonical mistake sync (`A-04`, `F4-02`–`F4-05`), and **`B-05` defensive handling for unknown, blank, or corrupted bookmark categories** (safe Bengali fallback label + guard against invalid routing).

---

## 2. Database Schema & Persistence (`MathDatabase` v11)

- **Room Database Version:** **`11`** (`math_master_db`, `exportSchema = false`)
- **Total `@Entity` Tables:** **`22`** (`20` tables through `v9` + `study_timer_flush_receipts` [`v10`] + `bcs_goal_credit_records` [`v11`])
- **Migrations:** **`10` non-destructive migrations** (`MIGRATION_1_2` through `MIGRATION_10_11`), covering SQLite index parity (`v9`), crash-safe Study Timer 2.0 flush receipts (`v10`, `MIGRATION_9_10`), and idempotent BCS goal-credit ledger persistence (`v11`, `MIGRATION_10_11`).

---

## 3. Bundled NCTB PDF Assets vs. Structured Digital Content (`app/src/main/assets/books/`)

| Book ID | Asset Path | On-Disk Status | Exact Size (Bytes) | SHA-256 Checksum | Model PDF / Printed Pages | Chapters | Reader Behavior |
| :--- | :--- | :---: | ---: | :--- | :-: | :-: | :--- |
| **`CLASS_6`** | `app/src/main/assets/books/class_6.pdf` | **BUNDLED** | `5,372,426` | `124f9e02f1acc31cc54cbec797c1efbe7cf823c2e63050492581634bb174e5db` | `161` / `156` | `8` | Native `PdfRenderer` + Structured Digital Reader |
| **`CLASS_7`** | `app/src/main/assets/books/class_7.pdf` | **BUNDLED** | `6,391,697` | `39e50f015d1eb328824a6ce1b8df7dcafac834a748e4f1af07ad523b830a4871` | `181` / `176` | `11` | Native `PdfRenderer` + Structured Digital Reader |
| **`CLASS_8`** | `app/src/main/assets/books/class_8.pdf` | **BUNDLED** | `6,459,157` | `7b2e5b1dd718ed5684a0bacdfd9970d9eb99dbaa015feb07a88cddfbca6a1574` | `190` / `185` | `11` | Native `PdfRenderer` + Structured Digital Reader |
| **`CLASS_9_10`** | `app/src/main/assets/books/class_9_10.pdf` | **UNAVAILABLE / MISSING ON DISK** | `0` *(not bundled)* | *N/A (asset not present on disk)* | `362` / `357` *(metadata)* | `17` | **A-07 Structured Digital Reader Fallback** (PDF canvas mode disabled when asset unavailable) |
| **On-Disk Total** | **3 Bundled PDFs + 4 Structured Digital Books** | **3 / 4 PDFs Present** | **`18,223,280`** | **3 On-Disk SHA-256s Verified** | **`532` / `517` on disk** | **`47` digital chapters** | **100% offline structured coverage across all 47 chapters** |

> **Important Distinction:** Class 9–10 (`class_9_10.pdf`) is **not** present in `app/src/main/assets/books/` in the current workspace. All 17 chapters of Class 9–10 remain offline-accessible through the **Structured Digital Textbook Reader** (`BookCurriculumClass910.kt`), and Task **`A-07`** ensures the PDF canvas toggle and launch actions fail safely to the Structured Reader rather than attempting to open a missing PDF asset.

---

## 4. Build, Verification Status & Explicit Scope Boundaries

- **Gradle Build & Verification Commands:**
  - Compile check: `compile_applet` / `gradle :app:compileDebugKotlin`
  - Unit & Robolectric suite (`43` test files under `app/src/test/java/com/example/`): `gradle :app:testDebugUnitTest`
- **Packet A & Packet B Focused Verification Recorded on Current Codebase:**
  - **Packet A (`A-01`–`A-07`):** **CLOSED** in [`docs/release/BUGFIX_PACKET_A_CHECKPOINT.md`](docs/release/BUGFIX_PACKET_A_CHECKPOINT.md) (`Phase1ValidationAndIntegrityUnitTest` `14/14`, `Phase3DatabaseTransactionAndHistoryTest` `9/9`, `Phase4Wp41IntegrityRegressionTest` `15/15`, `Phase3MemoryAndPdfCacheTest` `8/8`, `PrincipalAuditBug94To97RegressionTest` `5/5`).
  - **Packet B (`B-01`–`B-06`):**
    - **`B-01` (Study Streak & Qualifying Activity):** **IMPLEMENTED & VERIFIED** (`PacketBStreakAndActivityRegressionTest` `8/8` + `ExampleRobolectricTest.verify math viewmodel creation and streak initialization` `1/1`).
    - **`B-02` (Dashboard Weekly Strip & WCAG Contrast):** **IMPLEMENTED & VERIFIED** (`PacketBDashboardActivityAndContrastTest` `8/8`; `47/47` focused run across 6 classes).
    - **`B-03` (Book Provenance & UI Grouping):** **IMPLEMENTED & VERIFIED** (**`31/31`** post-follow-up focused tests across 6 test groups; XMLs archived under `app/build/test-results/b03-evidence/`).
    - **`B-04` (Square & Cube KDoc Corrections):** **IMPLEMENTED & VERIFIED** (documentation-only update to `SquareCubeModels.kt`; verified by KDoc inspection & `compile_applet`; no dedicated unit tests run).
    - **`B-05` (Defensive Bookmark Category Handling):** **IMPLEMENTED & VERIFIED** (`UnknownBookmarkCategoryRegressionTest` **`3/3`** focused tests passed; XML archived at `app/build/test-results/b05-evidence/TEST-B05-UnknownBookmarkCategoryRegressionTest.xml`).
    - **`B-06` (Documentation & README Consistency Audit):** Current documentation reconciliation task.
- **Explicit Verification Limitations (Do Not Overstate):**
  - Full-project `gradle :app:testDebugUnitTest` across all `43` test files was **not** re-run during Packet B (Packet B ran targeted per-packet regression suites; the last documented full-suite run on disk is `340/340` across `29` suites at Phase 3 closure `PHASE_3_FINAL_CLOSURE_REVIEW.md`, while earlier Phase 1–2 docs under `docs/` preserve `165/165`, `215/215`, `226/226`, and `245/245` historical snapshots).
  - **No physical Android device or emulator GPU execution** (`Tier 3`) has been run in the cloud build environment; `Math3DGlViewport.kt` hardware OpenGL ES validation remains **PENDING PHYSICAL HARDWARE** (see [`docs/qa/FINAL_DEVICE_QA_REPORT.md`](docs/qa/FINAL_DEVICE_QA_REPORT.md)).
  - Workspace has no `.git` metadata directory, and `/RELEASE_APK/` currently contains only `SHA256SUMS.txt` (no `.apk` binaries on disk).

