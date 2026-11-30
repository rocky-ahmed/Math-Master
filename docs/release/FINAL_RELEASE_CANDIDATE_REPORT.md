# Math Master — Final Release Candidate & Signed APK Verification Report *(Historical Pre-v11 Release Snapshot)*

> **Current Workspace State Notice (Packet B-06 Reconciliation):**
> - Sections 1–3 below record a **historical pre-`v11` release build (`Room v10`, `21` entities, `245/245` tests, `4` bundled PDFs, and historical APK copies)**.
> - **Current Codebase State:** **Room `v11`** (`22` `@Entity` tables, `10` migrations `MIGRATION_1_2`..`MIGRATION_10_11`), **Packet A (`A-01`–`A-07`) CLOSED**, **Packet B (`B-01`–`B-05`) implemented & focused-verified** (`B-06` doc audit in progress), **only `3` PDFs on disk** under `app/src/main/assets/books/` (`class_6.pdf`, `class_7.pdf`, `class_8.pdf` = `532` PDF pp. / `18,223,280` bytes; **`class_9_10.pdf` unavailable on disk** with **`A-07` Structured Digital Reader fallback**), and **`RELEASE_APK/` currently contains only `SHA256SUMS.txt`** (no `.apk` binaries on disk). Full-project test execution and physical-device/GPU validation have not been run in Packet B.

## 1. Historical Release Summary (`BUG-01`..`BUG-93` Snapshot)

| Gate / Deliverable | Historical Snapshot Status | Historical Evidence *(Superseded by v11 / Packet A & B; see Notice above)* |
|---|---|---|
| **Engineering Audit (Phase A–I)** | **PASS *(Historical)*** | 14 modules, 31 routes, 6 BCS profiles, Room `v10` (`21` `@Entity` tables; now `v11` / `22` tables), historical 4 NCTB PDFs (now 3 on disk + `A-07` fallback) |
| **Root-Cause Bug Fixing (`BUG-01`..`BUG-93`)** | **PASS *(Historical)*** | Superseded by subsequent Phase 4, Packet A (`A-01`–`A-07`), and Packet B (`B-01`–`B-05`) fixes |
| **Automated Regression Suite (Phase J)** | **PASS (`245 / 245` Historical)** | Historical Phase J snapshot; current workspace holds `43` test files (`B-01..B-05` focused suites verified; full suite not re-run in Packet B) |
| **Release Build (`:app:assembleRelease`)** | **HISTORICAL SNAPSHOT** | Recorded for the earlier `v2.0` (`Room v10`) artifact; no `.apk` binary is stored in `/RELEASE_APK/` today |
| **APK Signature Verification (`apksigner`)** | **HISTORICAL SNAPSHOT** | `signingConfigs` (`release` and `debugConfig`) remain preserved in `app/build.gradle.kts` |
| **Security & `.gitignore` Audit (Phase M–N)** | **PASS** | Zero committed `.jks`/`.keystore` secrets or hardcoded credentials; `AndroidManifest.xml` declares `0` `<uses-permission>` entries |
| **GitHub Synchronization Readiness (`rocky-ahmed/Math-Master`)** | **HISTORICAL SNAPSHOT** | `.git` metadata is not present in the current cloud workspace |
| **Physical Handset QA (`adb`)** | **PENDING PHYSICAL HARDWARE** | No physical Android device or `adb` is attached to the cloud container (`docs/qa/DEVICE_TEST_REPORT.md` records historical Redmi Note 9 runs) |

---

## 2. Fresh Signed Release APK Metadata (Phase K — `v2.0`)

| Property | Verified Value |
|---|---|
| **Build Output Path** | `app/build/outputs/apk/release/app-release.apk` |
| **Designated Release Folder Copies** | `RELEASE_APK/app-release.apk` & `RELEASE_APK/Math-Master-v2.0-release.apk` |
| **Byte-for-Byte Match (`cmp -s`)** | **IDENTICAL (`0` byte difference)** |
| **Exact File Size** | **`44,822,939` bytes (`42.75 MiB`)** |
| **APK File SHA-256 Digest** | `6fc366c5f4b9b9568d917738cc744e0cea6a7fac400606585c693415fa618bdc` |
| **Application ID** | `com.aistudio.applet.ghqqzu` |
| **Android Namespace** | `com.example` |
| **Version Code / Version Name** | `versionCode = 2`, `versionName = "2.0"` |
| **SDK Compatibility** | `minSdk = 24` (Android 7.0) • `targetSdk = 36` • `compileSdk = 36` (`.1`) |
| **APK Signature Scheme** | **APK Signature Scheme v2 (`Verified: true`)** |
| **Signer Certificate DN** | `CN=Math Master, OU=Education, O=MathMaster, L=Dhaka, ST=Dhaka, C=BD` |
| **Signer Certificate SHA-256** | `a72da2e82a085fb16698b0e65701ed2b52f225f612706b406dd8254533f4a657` |
| **Signer Certificate SHA-1** | `0bbedd59b1499dfc187ce42f902d4225f15136e1` |
| **Signer Public Key** | `RSA 2048-bit` (SHA-256: `06bc93a84cf022952bb0d077105eeb76f8cec32726cd72fd9c5616e1fa57d837`) |

---

## 3. Bundled Offline Assets Inside Release APK

All 4 NCTB mathematics textbooks (`app/src/main/assets/books/`) are packaged directly inside the APK for 100% offline reading and interactive lab synchronization:
- `assets/books/class_6.pdf` — `5,372,426` bytes (`161` PDF pages, `8` chapters, SHA-256 `124f9e02f1acc31cc54cbec797c1efbe7cf823c2e63050492581634bb174e5db`)
- `assets/books/class_7.pdf` — `6,391,697` bytes (`181` PDF pages, `11` chapters, SHA-256 `39e50f015d1eb328824a6ce1b8df7dcafac834a748e4f1af07ad523b830a4871`)
- `assets/books/class_8.pdf` — `6,459,157` bytes (`190` PDF pages, `11` chapters, SHA-256 `7b2e5b1dd718ed5684a0bacdfd9970d9eb99dbaa015feb07a88cddfbca6a1574`)
- `assets/books/class_9_10.pdf` — `12,969,807` bytes (`362` PDF pages, `17` chapters, SHA-256 `df1cbcf4f4451de94e3a57b7fbed3cf94fd4dbe031a571b85999a9591d2d65c0`)
- **Total Bundled PDF Payload:** `31,193,087` bytes (`29.75 MiB`), `894` pages, `47` chapters.
