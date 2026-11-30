# MATH MASTER — OFFLINE & DEPENDENCY AUDIT REPORT

## 1. 100% Offline-First Verification

### 1.1 Android Manifest Audit (`/app/src/main/AndroidManifest.xml`)
- **Declared `<uses-permission>` tags**: **ZERO (`0`)**.
  - Does **not** request `android.permission.INTERNET` or `android.permission.ACCESS_NETWORK_STATE`.
  - Does **not** request any dangerous or storage permissions (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `CAMERA`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`).
- **Network API Usage Audit**:
  - `grep` across `/app/src/main/` confirms **zero** usages of `Retrofit`, `OkHttp`, `Ktor`, `HttpURLConnection`, `WebView`, or remote URLs required for app functionality.

### 1.2 Bundled Offline Assets
1. **NCTB Textbook PDFs & Structured Fallback (`/app/src/main/assets/books/`)**:
   - `class_6.pdf` (`161` PDF pages, `5,372,426` bytes / `5.12 MiB`) — **bundled on disk**
   - `class_7.pdf` (`181` PDF pages, `6,391,697` bytes / `6.10 MiB`) — **bundled on disk**
   - `class_8.pdf` (`190` PDF pages, `6,459,157` bytes / `6.16 MiB`) — **bundled on disk**
   - `class_9_10.pdf` — **NOT PRESENT ON DISK** (`A-07` detects unavailability and routes Class 9–10 safely to the offline **Structured Digital Textbook Reader fallback** covering all `17` chapters in `BookCurriculumClass910.kt`)
   - Total on-disk PDF payload: `18,223,280` bytes (`17.38 MiB`, `532` PDF pages), configured with `androidResources { noCompress += listOf("pdf") }` in `app/build.gradle.kts`.
2. **Bundled Bengali Typography (`/app/src/main/res/font/`)**:
   - `hind_siliguri_regular.ttf`
   - `hind_siliguri_medium.ttf`
   - `hind_siliguri_semibold.ttf`
   - `hind_siliguri_bold.ttf`
   - Referenced statically in `/app/src/main/java/com/example/ui/theme/Type.kt` (`Font(R.font.hind_siliguri_...)`), eliminating any runtime Google Fonts network fetch.
3. **Custom Adaptive Launcher Icon (`/app/src/main/res/mipmap-anydpi-v26/`)**:
   - `ic_launcher.xml` and `ic_launcher_round.xml` referencing `@drawable/ic_launcher_background` and `@drawable/ic_launcher_foreground`.

---

## 2. Gradle & Dependency Configuration Audit

### 2.1 Active Dependencies (`/app/build.gradle.kts` & `/gradle/libs.versions.toml`)

| Dependency | Scope | Purpose in Math Master |
| :--- | :--- | :--- |
| `androidx.core:core-ktx` | `implementation` | Core Android Kotlin extensions |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `implementation` | Lifecycle coroutine scope |
| `androidx.lifecycle:lifecycle-runtime-compose` | `implementation` | `collectAsStateWithLifecycle()` across all 14 modules |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `implementation` | `viewModel()` Compose integration |
| `androidx.activity:activity-compose` | `implementation` | `ComponentActivity`, `enableEdgeToEdge()`, `BackHandler` |
| `androidx.compose:compose-bom` (`ui`, `graphics`, `material3`, `material-icons-extended`) | `implementation` | Material Design 3 UI, Canvas diagrams, and icons |
| `androidx.room:room-runtime`, `room-ktx`, `room-compiler` (KSP) | `implementation` / `ksp` | Room **`v11`** local database persistence (`MathDatabase`, `22` entities, `10` migrations) |
| `com.squareup.moshi:moshi-kotlin` & `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `implementation` | Local JSON/state serialization & asynchronous coroutine/Flow execution |
| `junit:junit`, `org.robolectric:robolectric`, `androidx.test:core` | `testImplementation` | Local JVM & Robolectric automated test suite |

### 2.2 Unused Dependencies Commented Out for APK Size Optimization
- Network, Firebase, CameraX, ML Kit, Coil, Media3, WorkManager, Navigation-Compose, DataStore, OkHttp, Retrofit, and Maps libraries are commented out in `app/build.gradle.kts`, keeping the APK lean and 100% offline.

### 2.3 Signing & Build Types Preserved
- Both `debug` and `release` signing configurations (`debug.keystore`) and `buildTypes` in `/app/build.gradle.kts` are preserved unmodified.
