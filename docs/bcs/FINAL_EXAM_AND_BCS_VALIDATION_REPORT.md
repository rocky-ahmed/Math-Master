# Math Master — Final Exam and BCS Validation Report

> **Current Source-of-Truth Update (Packet A / BCS-GC-02 / Packet B-06 Reconciliation):**
> - **Room `v11` (`BCS-GC-02`):** `bcs_goal_credit_records` (`MIGRATION_10_11`) provides durable idempotent BCS study-goal accounting (`F4-02`, `F4-05`).
> - **Packet A Hardening (`A-04`, `A-06`):** `recordBcsTopicProgress` executes under a dedicated concurrency lock (`A-04`), and `finishQuizSession` coordinates in-flight immediate-feedback answers and pending drafts (`A-06`).

**Scope**: Quiz & Exam Engine (`QuizModels.kt`, `ExamEngineModels.kt`), BCS Preparation Module (`BcsExamProfileModels.kt`, `BcsPreparationModels.kt`, `BcsCurriculumAndGuideRepository.kt`), Negative Marking (`BUG-01`), Weak Topic Diagnostics (`BUG-34`), Timer & Draft Integrity (`BUG-04`, `BUG-14`, `BUG-33`, `A-06`), and Multi-Profile Persistence & Mistake Sync (`BUG-05`, `BUG-06`, `BUG-13`, `BUG-20`, `BUG-21`, `BUG-32`, `A-04`, `BCS-GC-02`).

---

## 1. Quiz & Exam Engine Validation

### 1.1 Exam Presets, Topics & Question Generation (`ExamEngineModels.kt`, `QuizModels.kt`, `BUG-02`, `BUG-16`)
- **`9` `ExamPresetType` Presets Verified (`ExamEngineModels.kt`)**:
  1. `QUICK_TEST`
  2. `TOPIC_TEST`
  3. `MIXED_TEST`
  4. `TIMED_MOCK`
  5. `FULL_LENGTH_MOCK`
  6. `BCS_PRELIMINARY_MOCK`
  7. `CUSTOM_EXAM`
  8. `PRACTICE_EXAM`
  9. `REVIEW_INCORRECT`
- **`8` `QuizTopic` Areas Verified (`QuizModels.kt`)**:
  - `MULTIPLICATION`, `PRIMES`, `SQUARES_CUBES`, `ALGEBRA`, `ARITHMETIC_PERCENTAGE`, `NUMBER_SYSTEM_DIVISIBILITY`, `GEOMETRY_MENSURATION`, `MIXED_CHALLENGE`.
- **3 Question Formats Verified (`BUG-16`)**:
  - `MCQ` (4 distinct options with verified `correctIndex in 0..3`)
  - `TRUE_FALSE` (2 options: `"সত্য (True)"`, `"মিথ্যা (False)"` with `correctIndex in 0..1`)
  - `NUMERICAL` (Keypad input with guaranteed numeric `correctAnswerText` validated via `SharedMathEngine.isAnswerCorrect`, isolated from boolean tokens per `A-01`)

### 1.2 Timer, Auto-Submit & Draft Integrity (`BUG-04`, `BUG-14`, `BUG-33` Verified)
- **Timed Modes** (`QuizMode.TIMED` and timed `ExamConfig` presets):
  - Driven by `MonotonicClock` (`deadlineElapsedRealtimeMs`), immune to UI frame drops or recomposition delays (`BUG-04`).
  - Automatically invokes `finishQuizSession()` when `remainingSec <= 0`, rescuing any unsubmitted pending option or typed answer drafts across visited questions (`BUG-33`).
- **Untimed Practice Modes** (`QuizMode.TOPIC`, `QuizMode.PRACTICE`, `QuizMode.MIXED`, `ExamPresetType.PRACTICE_EXAM`, `BcsPracticeMode.TOPIC_PRACTICE`, `BcsPracticeMode.MISTAKE_PRACTICE`):
  - Strictly set `configuredDurationSeconds = 0` and `deadlineElapsedRealtimeMs = 0L` (`BUG-14`).
  - Count elapsed time upward (`elapsedSeconds`) without ever triggering premature auto-submission.

### 1.3 Negative Marking, Review Incorrect & Weak Topic Diagnostics (`BUG-01`, `BUG-15`, `BUG-34` Verified)
- **Negative Marking Formula (`BUG-01`)**:
  $$\text{Net Score} = \max\left(0.0,\; \text{Correct} \times 1.0 - \text{Wrong} \times \text{Penalty}\right)$$
  - Supports `0.0`, `0.25`, and `0.50` (BCS Preliminary standard) penalty per wrong answer (`-2` sentinel for wrong non-distractor numerical keypad answers).
  - Unanswered (`null` or `-1`) questions incur **zero penalty** (`0.0`).
- **Review Incorrect Filtering (`BUG-15`)**:
  - `startReviewIncorrectQuiz()` includes only questions the user actively answered wrong (`ExamScoringEngine.isOptionAnswered(chosen) && chosen != q.correctIndex`), excluding skipped/unanswered items.
- **Zero-Attempt Topic Exclusion from `weakTopics` (`BUG-34`)**:
  - `ExamScoringEngine.evaluateExam()` requires `attemptedCount > 0` before classifying a topic with `accuracyPercent < 65.0` as a `weakTopic`, ensuring skipped topics with `0` wrong answers are never mislabeled as weak areas.

---

## 2. BCS Preparation Module Validation

### 2.1 All 6 BCS Exam Profiles Verified (`BcsExamProfileModels.kt`, `BUG-05`)
1. **50th BCS Preliminary (`BCS_50TH_PRELIM_2025`, Default)** — ৩৫ নম্বর প্রিলিমিনারি (২০ গাণিতিক যুক্তি + ১৫ মানসিক দক্ষতা)
2. **BCS Written Combined (`BCS_WRITTEN_COMBINED_100`)** — ১০০ নম্বর লিখিত (৫০ গণিত + ৫০ মানসিক দক্ষতা)
3. **BCS Written Mathematical Reasoning (`BCS_WRITTEN_MATH_008`)** — বিষয় কোড ০০৮ (৫০ নম্বর)
4. **BCS Written Mental Ability (`BCS_WRITTEN_MENTAL_009`)** — বিষয় কোড ০০৯ (৫০ নম্বর)
5. **51st Special BCS (`BCS_51ST_SPECIAL_2026`)** — বিশেষ বিসিএস (১০ গণিত + ১০ মানসিক দক্ষতা = ২০ নম্বর)
6. **Legacy 35th–49th BCS Preliminary (`BCS_LEGACY_35_TO_49_PRELIM`)** — ৩০ নম্বর প্রিলিমিনারি (১৫ গণিত + ১৫ মানসিক দক্ষতা)

### 2.2 Curated Archive, Guides & Multi-Profile Isolation (`BcsPreparationModels.kt`, `BcsCurriculumAndGuideRepository.kt`, `BUG-06`, `BUG-13`, `BUG-20`, `BUG-21`, `BUG-32`, `A-04`, `BCS-GC-02`)
- **Verified Codebase Curriculum & Question Counts**:
  - **`2` `BcsSyllabusVersion`s**, **`5` `BcsSyllabusUnit`s**, **`9` `BcsMathDomain`s**, **`14` `BcsPracticeMode`s**, and **`6` `BcsMentalAbilityCategory`s**.
  - **`40` `BcsMathQuestion`s** (`22` verified previous BCS archive questions + `18` syllabus-aligned practice questions) + **`12` `BcsMentalAbilityQuestion`s** *(supplemented by procedural/dynamic question generation during sessions)*.
  - **`11` `BcsTopicGuideLesson`s** + **`6` `BcsMentalAbilityCategoryGuide`s**, providing concept summaries, key formulas, worked examples, BCS shortcuts, common traps, and quick practice links.
- **Profile-Scoped Persistence & Canonical Mistake Sync (`BUG-13`, `BUG-20`, `BUG-21`, `BUG-32`, `A-04`, `BCS-GC-02` Verified)**:
  - `bcs_topic_progress`, `bcs_mistake_notebook`, `bcs_study_goals`, and `bcs_goal_credit_records` (`v11`) are scoped by `examProfileId` (`"$examProfileId::$id"`), with mutex-serialized progress writes (`A-04`), durable `PENDING`/`CREDITED` goal accounting (`BCS-GC-02`), and `rawTopicId` Hub/Dashboard deduplication (`BUG-13`, `BUG-20`, `BUG-21`).
  - `MathRepository.extractCanonicalBcsQuestionId()` strips mode-specific prefixes (`bcs_exam_`, `bcs_prev_`, `bcs_mistake_retry_`, `bcs_ma_exam_`) and `_rep_` suffixes so retrying a question resolves the canonical mistake across both `bcs_mistake_notebook` and `unified_mistake_notebook` (`BUG-32`, `F4-03` single canonical key `"BCS_${activeBcsProfileId}_$canonicalRawBcsId"`).
