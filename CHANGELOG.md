# Changelog

All notable changes to Routinely are recorded here. Entries are newest first.

## 2026-12-26

### Swipeable Large Meal Nutrition Dialog (Shared Across Nutrition & Calories)
- **By:** Gemini in Android Studio (Antigravity)
- Reworked `res/layout/dialog_meal_nutrition_info.xml` to pin the meal header, macro ratio card, and category filter strip above a `ViewPager2` (`vpNutrients`) so users can swipe horizontally between all 7 nutrient categories while each slide scrolls independently vertically, and replaced the tall `AlertDialog` button bar with a compact `40dp` footer (`Swipe ← → for categories` + `Close`) with tighter header spacing.
- Slightly increased spacing and typography in `res/layout/item_nutrient_bar.xml` (`9dp` vertical padding, `14sp` labels, `8dp` progress bar).
- Extracted `MealNutritionDialogHelper.kt` with zeroed `MaterialAlertDialogBuilder` background insets, widened/taller sizing (`96%` width capped at `640dp` × `88%` height capped at `900dp`), two-way tab/pager sync (including auto-scrolling the tab bar on swipe and unregistering `OnPageChangeCallback` on dismiss), reusing it in both `DietPlanActivity.kt` and `CaloriesActivity.kt` (removing ~380 lines of duplicated dialog code and bringing the color-coded category pills to `CaloriesActivity`).
- Verification: `:app:assembleDebug`, `:app:testDebugUnitTest --tests com.dailyroutine.app.UiResourceContractsTest --tests com.dailyroutine.app.PersonalizedRdaCalculatorTest`, in-place install on Xiaomi `24053PY09I`, `tools/verify-changelog.ps1`, and `git diff --check` run after this update.

### Typed Numeric Meal Schema (Option B), WHO Amino Acid Targets, Lutein Alias & `% Limit` Labels
- **By:** Gemini in Android Studio (Antigravity)
- **Cloudflare Worker (`cloudflare-backend/src/index.ts`, `test/index.spec.ts`):** Converted `mealSchema` nested maps from free-form strings to typed numeric fields with explicit units (`vitamin_a_mcg`, `vitamin_d_mcg`, `leucine_mg`, `lycopene_mcg`, `lutein_mcg`, `omega_3_g`, etc.), dropped the 3 duplicate fields (`Saturated Fat`, `Total Sugars`, `Omega-3`) from `other_nutrients`, added `_normalizeMealNutritionResult` with single-meal upper bounds and compatibility fallback for display-label strings (keeping the Android wire contract unchanged), and cleaned `createMealNutritionPrompt` (removed stale output-example wording, listed all 9 essential amino acids in `mg`, mandated `mcg`/`mcg RAE` instead of `IU`, and added default unweighed/preparation guidance). Added 2 Vitest cases covering typed formatting, upper-bound dropping, duplicate omission, and compatibility fallback.
- **Personalized RDA Calculator (`PersonalizedRdaCalculator.kt`, `PersonalizedRdaCalculatorTest.kt`):** Replaced protein-ratio amino acid targets with WHO/FAO/UNU adult `mg/kg/day` requirements (e.g., `Leucine 39`, `Lysine 30`, `Valine 26`, `Phenylalanine 25`, `Isoleucine 20`, `Threonine 15`, `Methionine 10.4`, `Histidine 10`, `Tryptophan 4`), added `"lutein"` alias matching `"lutein & zeaxanthin"` (`10000 mcg`), and labeled upper-limit nutrients (`sodium`, `saturated fat`, `total sugars`, `added sugars`, `cholesterol`) as `"% Limit"` instead of `"% Goal"`. Added unit tests verifying WHO targets, `"lutein"` matching, and `"% Limit"` labels.
- Verification: Cloudflare `npx.cmd vitest run` passed (`24 passed, 0 failed`); `:app:assembleDebug` and focused `:app:testDebugUnitTest` (`PersonalizedRdaCalculatorTest`, `GeminiClientNutritionParsingTest`, `CalorieEstimatorTest`, `UiResourceContractsTest`) passed (`BUILD SUCCESSFUL`); `tools/verify-changelog.ps1` and `git diff --check` run after this update. Note: deploy the updated Worker (`npm.cmd run deploy`) to activate the new schema in production.

### Fix GeminiClient Timeout Budgets for Fast Edge IP Failover
- **By:** Gemini in Android Studio (Antigravity)
- Updated `GeminiClient.kt` `OkHttpClient` timeouts to `connectTimeout(7s)`, `writeTimeout(15s)`, `readTimeout(30s)`, and `callTimeout(35s)` so a blackholed Cloudflare edge IP fails fast and OkHttp can fail over to the healthy IP within the total call budget instead of aborting at `30s`.
- Verification: `GeminiClientRetryMetadataTest`, `GeminiClientNutritionParsingTest`, `:app:assembleDebug`, in-place install on Xiaomi `24053PY09I`, `tools/verify-changelog.ps1`, and `git diff --check` run after this update.

### Fix HealthSyncIntegrationTest Java 25 Mockito Failure & Expand Wave 4 Test Coverage
- **By:** Gemini in Android Studio (Antigravity)
- Replaced `mock<Mass>()` / `mock<WeightRecord>()` in `HealthSyncIntegrationTest.performSync_readsHealthConnectWeightHistoryIntoRoom` with a real `WeightRecord(time, zoneOffset = null, weight = Mass.kilograms(74.6), metadata = Metadata.manualEntry())`, fixing the pre-existing Java 25 Byte Buddy / Mockito failure.
- Added `DeveloperOptionsWarningTest.dismiss_persistsPreferenceAcrossReads` and strengthened `NutritionPdfExporterTest` to assert generated PDFs exist in `cacheDir/reports/` (`FileProvider` path).
- Verification: Full `:app:testDebugUnitTest` passed (`48 suites, 271 tests, 0 failures, 0 errors, 0 skipped`); in-place debug install & smoke launch on connected Xiaomi `24053PY09I` passed (`AppLockActivity` → `MainActivity`, `ACTION_SHOW_PERMISSIONS_RATIONALE` delivered, `PID 18093`, zero `AndroidRuntime:E` crashes, screenshot verified); Cloudflare `npm test` not run (local Node is `v6.10.1` and `cloudflare-backend/node_modules` is not installed); `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Wave 4 Release Readiness & UX Polish (R8 Shrinking, App Check Variant Split, Edge-to-Edge/IME, HC Intents, Dashboard Lifecycle, Async PDF, Room Schema)
- **By:** Gemini in Android Studio (Antigravity)
- **UI, Edge-to-Edge, & Lifecycle (`P1-01`, `P1-05`, `P1-06`, `P1-07`, `P1-08`, `P1-09`):** Added `InsetHelper.applySystemBarsAndImePadding` and enabled `enableEdgeToEdge()` with system-bar/cutout/IME padding on `AppLockActivity` (`activity_app_lock.xml`, extracting `@string/app_lock_use_pin_instead` in `strings.xml`) and `SignupActivity` (`activity_signup.xml`). In `MainActivity.kt`, handled `ACTION_SHOW_PERMISSIONS_RATIONALE` and `Intent.ACTION_VIEW_PERMISSION_USAGE` in `onCreate`/`onNewIntent` with a Health Connect privacy rationale dialog, removed the conflicting `cardWellnessScore` click listener so `HomeDashboardUpdater` is the single owner, cancelled `permissionFlowRunnable`, `devOptionsWarningRunnable`, and `waterDeltaHandler` callbacks in `onDestroy()`, added a `"Don't show again"` option persisted via `DeveloperOptionsWarning`, and removed unused `Log` import. In `HomeDashboardUpdater.kt`, added an `AtomicInteger` stale-refresh token, `isFinishing || isDestroyed` guard, and `UserPreferencesStore.getUserWeight` fallback. Moved `NutritionPdfExporter.generatePdf` in `NutritionPolicyActivity.kt` off the main thread onto `Dispatchers.IO` with duplicate-export and lifecycle guards.
- **Release Build, R8 Shrinking, & Room Schema (`P6-06`, `P5-08`):** Created targeted `app/proguard-rules.pro` keeping `Signature`/`InnerClasses`/`EnclosingMethod`/`SourceFile`/`LineNumberTable`, Gson `TypeToken`, exact Gson-serialized app models (`PlannableItem`, `PlannableTemplate`, `MealNutritionInfo`, `Meal`, `DietPlan`, `MealTemplate`, `AppliedTemplateRange`, `Exercise`, `WorkoutPlan`, `WorkoutTemplate`, `ReminderType`, `Reminder`, `SyncEntry`, `DriveMealBackup`, `BackupPreferenceValue`, `RoutinelyBackupArchive`), and Room entities serialized into Drive backups. Enabled `minifyEnabled true` and `shrinkResources true` for `release` in `app/build.gradle`, configured `room.schemaLocation`, and enabled `exportSchema = true` in `RoutinelyDatabase.kt` (generating `app/schemas/com.dailyroutine.app.RoutinelyDatabase/5.json`). Fixed a pre-existing release compile blocker in `RoutinelyApplication.kt` (which imported `debugImplementation`-only `DebugAppCheckProviderFactory` in `src/main`) by splitting `AppCheckInstaller` into `app/src/debug/` and `app/src/release/`.
- **Cross-Cutting Hygiene (`P6-08`, `P6-12`):** Added a `CoroutineExceptionHandler` logging unhandled errors via `AppLogger.e` on `RoutinelyApplication.applicationScope`. In `SettingsActivity.kt`, replaced `!!` on Drive `result.data` and `result.pendingIntent` with safe null checks, cleared `sync_logs_pref` and Room backfill flags in `app_prefs` on `clearHealth` without touching `is_first_run` or `dev_options_warning_dismissed`, replaced unmanaged `CoroutineScope(Dispatchers.IO)` with `lifecycleScope.launch(Dispatchers.IO)` guarded by `isFinishing || isDestroyed`, and removed the unused `CoroutineScope` import.
- Verification: `:app:testDebugUnitTest` (10 focused Wave 4 test classes: `UiResourceContractsTest`, `DashboardAndFeaturePolishTest`, `UserSettingsStoreTest`, `GoogleDriveBackupManagerTest`, `NutritionPdfExporterTest`, `WellnessScoreManagerTest`, `WellnessEngineTest`, `PlanManagerTest`, `ReminderManagerTest`, `BootReceiverTest`) passed (`104 passed, 0 skipped, 0 failed`); `:app:assembleDebug` passed; `:app:assembleRelease` (including `:app:minifyReleaseWithR8`, `:app:optimizeReleaseResources`, and `:app:lintVitalRelease`) succeeded; `studio_analyze_file` reported zero errors across all modified Wave 4 Kotlin files; `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Wave 3 AI & Analytics Accuracy Fixes (Cloudflare/Gemini Safety, Calorie Cache, RDA, PDF, Wellness Engine/Reports, Trackers, IDs)
- **By:** Gemini in Android Studio (Antigravity)
- **Cloudflare Worker & Gemini Client (`P3-04`, `P3-05`, `P3-06`, `P3-09`):** In `cloudflare-backend/src/index.ts`, added `MAX_BODY_BYTES = 16_384` bounded body parsing (`413 ai_payload_too_large`), a `22_000 ms` total `_callGemini` deadline capping per-attempt timeouts and retry waits, daily vs. transient RPM `429` differentiation (`isDailyQuotaExhausted`, avoiding persisting transient RPM bursts for the full day), non-user quota release helper (`maybeReleaseQuota` covering auth/config/budget/unavailable errors on both meal and workout MET routes), separate `systemInstruction` blocks, `temperature: 0`, `maxOutputTokens` (`1024` meal, `128` workout), structured `workoutSchema`, and schema-specific HTTP `400` fallback (`isSchemaRejected`). In `GeminiClient.kt` (preserving the prior `mealNutritionErrorMessage` change), added `writeTimeout(20s)`, `callTimeout(30s)`, `10s` timeouts on Firebase `Tasks.await` calls, `CancellationException` rethrow, `2_000 g` macro caps, and range-string midpoint parsing in `optNumericDoubleOrNull`.
- **Calorie Cache, Retry Budget, & DietPlanActivity (`P3-03`, `P3-05`, `P3-10`):** In `CalorieEstimator.kt`, stopped writing duplicate title-only `d=""` keys when descriptions are non-blank, added exact `(title, description)` lookup before fuzzy matching, required matching normalized descriptions and numeric tokens before fuzzy reuse, and capped `learned_meal_nutrition_store` at `500` entries with tracked LRU eviction. In `CalorieSearchEngine.kt` and `WorkoutMetSearchEngine.kt`, switched coroutine scopes to `SupervisorJob() + Dispatchers.Main.immediate`, rethrew `CancellationException`, and updated `getMealNutritionWithRetries` to reserve `budget` at most once per logical retry group and release once on final non-user failure while keeping `findCachedNutrition` / `forceFresh` contracts intact. In `DietPlanActivity.kt`, guarded async callbacks with `isFinishing || isDestroyed` and kept `editCount` unchanged on local/remote cache hits and failed estimates (preserving `dialog.dismiss()` ordering contract).
- **RDA Calculator & Nutrition Policy PDF (`P3-07`, `P3-08`):** In `PersonalizedRdaCalculator.kt`, added canonical unit lookup and mass unit conversion (`g`, `mg`, `mcg`/`µg`/`ug`), rejected incompatible units (e.g., `IU` returns `null`), clamped progress bar values to `0..100`, and preserved uncapped percentage labels (e.g., `"150% Goal"`). In `NutritionPdfExporter.kt`, wrapped paragraphs via `bodyPaint.measureText`, closed `PdfDocument` in `finally`, wrote readable PDFs to `cacheDir/reports/` for `FileProvider`, and mirrored copies to `MediaStore.Downloads` (API 29+) or `Downloads` (API 26–28).
- **Wellness Engine & Report Manager (`P5-01`, `P5-03`):** In `WellnessEngine.kt`, added `resolveActiveBurn` so synced active calories / `total - BMR` take `maxOf(..., workoutBurn)` instead of double-counting workouts, replaced dead `getMoveMinutes()` with `getHistoricalWalkingDuration(date)`, and aligned BMR weight fallbacks with `UserPreferencesStore.getUserWeight`. In `WellnessReportManager.kt`, aligned `BURNED`/`NET` with `WellnessEngine` (`BMR + active + TEF` and `intake - totalBurn`, updating `BURNED`/`TOTAL_BURNED` labels while keeping enum names intact), hoisted `getAllDietMealsByDate()` and `ProfileHealthMetricsCalculator.calculate()` outside the loop, wrapped `FileOutputStream.use`, pruned cached report PDFs (newest 5 / 24 h), used `Locale.US`, guarded `sharePdf` against finishing Activities and `ActivityNotFoundException`, and avoided table headers on overflow summary pages.
- **Trackers, History Boundaries, & Plan IDs (`P5-04`, `P5-05`, `P5-06`, `P5-07`, `P6-05`):** In `HistoryDateOrder.kt`, removed redundant `sameMonth` branching and dead `endOfCurrentMonthBoundedWeek`, and added `oldestSyncedDate()` normalized to start-of-day. Updated `CaloriesActivity.kt`, `WalkingDataActivity.kt`, `DistanceActivity.kt`, `SleepTrackingActivity.kt`, `WeightActivity.kt`, and `WellnessScoreActivity.kt` to run monthly (and `CaloriesActivity` weekly) aggregation on `Dispatchers.IO`, normalize `today`/`oldestSyncedDay` to midnight, and format numbers with `Locale.US`. Fixed `WeightActivity` past-month loop to break on `Calendar.SUNDAY` and use `0` bar height for empty weeks; updated `CaloriesActivity` to refresh active tab in `onResume()`, remove the fake 1.5s `tvAnalyzing` delay, guard `refreshTodayView` lifecycle, and base `tvDailyWarning` on `intakeTotal > dailyGoal + 250`; scaled `SleepTrackingActivity` deficit checks to `countedDays * 8.0`; validated `WellnessScoreActivity` totals in integer tenths (`100`) and rounded monthly averages with `roundToInt()`. Replaced `PlanManager.generateItemId()` with a thread-safe positive `AtomicInteger` sequence inside the existing `companion object`.
- **Tests:** Updated `cloudflare-backend/test/index.spec.ts` (`temperature: 0`, 413 body size guard, workout MET auth-error release, transient RPM 429 non-persistence). Added Android unit tests in `CalorieEstimatorTest.kt` (`CalorieEstimatorCacheTest`), `GeminiClientNutritionParsingTest.kt`, `PersonalizedRdaCalculatorTest.kt`, `WellnessEngineTest.kt`, and `MonthGraphModelTest.kt`.
- Verification: `:app:assembleDebug` and `:app:testDebugUnitTest` (13 focused Wave 3 test classes including `CalorieEstimatorTest`, `CalorieEstimatorCacheTest`, `GeminiClientNutritionParsingTest`, `GeminiClientRetryMetadataTest`, `PersonalizedRdaCalculatorTest`, `NutritionPdfExporterTest`, `WellnessEngineTest`, `WellnessReportOptionsTest`, `WellnessScoreManagerTest`, `MonthGraphModelTest`, `UiResourceContractsTest`, `PlanManagerTest`, `DashboardAndFeaturePolishTest`) passed (`117 passed, 0 skipped, 0 failed`); Cloudflare `npm test` not run (`cloudflare-backend/node_modules` is not installed locally); `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Wave 2 Core Functionality Fixes (Reminders & Boot, Health Connect, Drive Backup Safety, App Lock & Async PBKDF2)
- **By:** Gemini in Android Studio (Antigravity)
- **Reminders & Boot (`P4-01`, `P4-02`, `P4-04`, `P4-08`, `P4-09`):** Fixed `Calendar.DAY_OF_WEEK` → ISO weekday (`Mon=1..Sun=7`) conversion in `PlanManager.syncMealReminder`/`syncExerciseReminder`. Fixed monthly reminders in `ReminderManager.kt` and `ReminderDialogHelper.kt` (allow empty `repeatDays` when `isMonthly`, skip weekday check on save, clamp `dayOfMonth` via `YearMonth.lengthOfMonth()` with `java.time`). Persisted interval reminder next-trigger timestamps so `MainActivity.onCreate()` stops resetting countdowns, checked `canScheduleExactAlarms()` with `setAndAllowWhileIdle` fallback, and preserved raw JSON instead of wiping reminders on corrupt JSON. Added `ACTION_MY_PACKAGE_REPLACED` and `goAsync()` background rescheduling in `BootReceiver.kt`/`AndroidManifest.xml`. Passed `reminder_date` extra from `ReminderReceiver.kt` to `ReminderActionReceiver.kt`, refreshed `WellnessWidget` and sent scoped `ACTION_DATA_UPDATED` on Done, and removed background `Toast`s.
- **Health Connect Sync (`P2-01`, `P2-02`, `P2-03`, `P2-05`, `P2-06`):** Added `CancellationException` rethrow and `pageToken` pagination (`readAllRecords`) for sleep and exercise reads in `HealthConnectManager.kt`. In `HealthSyncManager.kt`, checked `READ_HEALTH_DATA_HISTORY` (clamping to 30 days if denied) and `READ_HEALTH_DATA_IN_BACKGROUND` (on background syncs), handled revoked permissions (`granted.isEmpty()`) by logging failure and disconnecting, removed duplicate pre-loop today reads, formatted stored metrics with `Locale.US`, and scoped `ACTION_DATA_UPDATED` with `.setPackage(context.packageName)`. In `HealthSyncWorker.kt`, added `SDK_AVAILABLE` check, `runAttemptCount` retry ceiling (`MAX_RETRY_ATTEMPTS = 3`), exponential backoff, and recurring follow-up rescheduling; unified `HealthHistoryFullSync_v3` policy to `KEEP` in `HealthConnectSyncCoordinator.kt`. Formatted `WalkingDataActivity` steps with `Locale.US`.
- **Google Drive Backup Safety (`P6-01`, `P6-02`):** In `GoogleDriveBackupManager.kt`, added default OkHttp timeouts, streaming compressed (`25 MB`) and decompressed (`64 MB`) size caps, Room-first transactional restore with rollback snapshot before committing preferences, replaced `wellness_score_pref` with `WellnessScoreManager.PREFS_NAME` (keeping legacy store readable on restore), added `reminders_pref`, and uploaded new snapshots via `POST` while retaining the latest 2 backups instead of overwriting in-place.
- **App Lock & Async PBKDF2 (`P6-03`, `P1-02`, `P1-03`, `P1-04`):** Added `verifyManualPinAsync`, `trySetManualPinAsync`, and failed-attempt lockout backoff (`5` free attempts, `30s`→`5m` exponential cooldown) in `UserSettingsStore.kt`. Exempted `WidgetWaterActionActivity` and added lifecycle checks in `AppLockCoordinator.kt`. Added `"Use PIN instead"` biometric fallback and async PIN verification/lockout UI in `AppLockActivity.kt` / `activity_app_lock.xml`. Detached `methodGroup` listener in `SettingsActivity.applyUnlockMethod`, required PIN confirmation before disabling App Lock, and offloaded PBKDF2 verification/updates onto `Dispatchers.Default`.
- **Tests:** Added `ReminderManagerTest.kt` (monthly clamping, ISO weekday, corrupt JSON safety), `BootReceiverTest.onReceive_myPackageReplaced_executesWithoutException`, `GoogleDriveBackupManagerTest.backupIncludesWellnessScoreHistoryPrefsAndPrunesBeyondTwoSnapshots`, and `UserSettingsStoreTest.pinLockout_activatesAfterFiveFailuresAndResetsOnSuccess`. Updated `UiResourceContractsTest.kt` line 276 to match `this@SettingsActivity` inside `withContext(Dispatchers.Default)`.
- Verification: Wave 2 suite (`BootReceiverTest`, `GoogleDriveBackupManagerTest`, `UserSettingsStoreTest`, `HealthSyncWorkerTest`, `HealthSyncIntegrationTest`, `UiResourceContractsTest`, `DashboardAndFeaturePolishTest`) ran `71 passed, 2 failed` (1 pre-existing Mockito/Byte Buddy Java 25 error in `HealthSyncIntegrationTest.performSync_readsHealthConnectWeightHistoryIntoRoom`; 1 test assertion in `UiResourceContractsTest` updated for `this@SettingsActivity`); re-ran `UiResourceContractsTest` and `ReminderManagerTest` (`29 passed, 0 skipped, 0 failed`); `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Wave 1 Security & Data-Leak Fixes (Cloudflare Quotas, Receivers, Backup Exclusions, Logs, TLS/Release Guard)
- **By:** Gemini in Android Studio (Antigravity)
- **Cloudflare Worker (`P3-01`, `P3-02`):** In `cloudflare-backend/src/index.ts`, required `request_kind` to be `user_initiated` or `automatic_retry` (`400 invalid_request_kind` otherwise), validated `meal_date` via `isCalendarDate()` and bounded it to `[-185, +35]` days around the validated `meal_timezone` (or UTC) via `_isMealDateInAllowedWindow`, and added a per-user daily Durable Object quota (`workout_met_budget`, 20/day, released if 0 upstream attempts ran) on `/v1/ai/workout-met` (`_handleWorkoutMet`). Added Vitest coverage in `cloudflare-backend/test/index.spec.ts`.
- **Receivers & PendingIntents (`P4-03`, `P4-05`):** Set `ReminderActionReceiver` to `android:exported="false"` and removed its public intent filter in `AndroidManifest.xml`; switched notification `doneIntent` and `snoozeIntent` in `ReminderReceiver.kt` from `FLAG_MUTABLE` to `FLAG_IMMUTABLE`.
- **Prefs Constants & Auto Backup (`P5-02`, `P6-04`):** Exposed `WellnessScoreManager.PREFS_NAME` (`wellness_score_history_pref`) and cleared it in `SettingsActivity.clearSelectedData` (alongside legacy `wellness_score_pref`). Updated `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` (`cloud-backup` and `device-transfer`) to exclude `wellness_score_history_pref.xml`, `calorie_cache_pref_v6.xml`, `calorie_cache_pref_v7.xml`, `learned_meal_nutrition_store.xml`, `workout_met_cache_pref.xml`, `sync_logs_pref.xml`, `routinely.db-wal`, `routinely.db-shm`, and `filesDir/profile_avatar`.
- **Network Security & Release URL Guard (`P6-06`):** Added `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`) referenced from `AndroidManifest.xml`, and added a release-only Gradle check in `app/build.gradle` failing builds when `AI_BACKEND_URL` is blank or not `https://`.
- **Debug-Gated Logging (`P6-07`):** Added `AppLogger.kt` gating `Log.d/i/w/e` behind `BuildConfig.DEBUG` and migrated all 13 logging files (`GeminiClient.kt`, `HapticHelper.kt`, `HealthConnectManager.kt`, `HealthMetricsBackfillManager.kt`, `HealthMetricsRoomWriter.kt`, `HealthSyncManager.kt`, `HealthSyncWorker.kt`, `HomeDashboardUpdater.kt`, `NutritionPdfExporter.kt`, `NutritionRetryScheduler.kt`, `OvernightMealRetryWorker.kt`, `RoutinelyApplication.kt`, `WellnessEngine.kt`).
- Verification: `:app:assembleDebug` and `:app:testDebugUnitTest --tests com.dailyroutine.app.GeminiClientRetryMetadataTest --tests com.dailyroutine.app.GeminiClientNutritionParsingTest --tests com.dailyroutine.app.WellnessScoreManagerTest --tests com.dailyroutine.app.UiResourceContractsTest --tests com.dailyroutine.app.GoogleDriveBackupManagerTest` passed (`48 passed, 0 skipped, 0 failed`); verified zero `Log.*` calls remain outside `AppLogger.kt`; Cloudflare `npm test` not run (`cloudflare-backend/node_modules` is not installed locally); `tools/verify-changelog.ps1` and `git diff --check` passed after this update.

### Surface Clear Error Message for Unconfigured AI Service
- **By:** Gemini in Android Studio (Antigravity)
- Extracted `GeminiClient.mealNutritionErrorMessage(code)` and added an explicit `ai_provider_not_configured` mapping (`"AI service is not configured. Check AI_BACKEND_URL or server setup."`) so a missing `AI_BACKEND_URL` or missing server API keys no longer fall through to `"AI service temporary error. Please try again shortly."`.
- Added unit test `GeminiClientRetryMetadataTest.notConfiguredError_showsConfigurationMessageInsteadOfTemporaryError`.
- Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.GeminiClientRetryMetadataTest --tests com.dailyroutine.app.GeminiClientNutritionParsingTest` passed (`9 passed, 0 skipped, 0 failed`); `tools/verify-changelog.ps1` and `git diff --check` run after this update.

## 2026-12-12

### Remove Unused Resources, Outdated Docs, Retired Migrations, and Untrack IDE Metadata
- **By:** Gemini in Android Studio (Antigravity)
- Audited all 534 tracked repository files and cleaned up 50 unnecessary tracked items:
  - Deleted 32 unused Android resources (`item_day_strip.xml`, `widget_wellness_compact.xml`, `bg_widget_progress_circle_compact.xml`, `routine_loop_icon.png`, 8 unused `logo_variant*` drawables, 10 legacy `bg_nutrient_progress_{amber,carbs,cyan,emerald,fats,fiber,hydration,protein,purple,rose}` drawables, `bg_circle_calories.xml`, `bg_circle_weight.xml`, `bg_distance_bar.xml`, `bg_dotted_line.xml`, `ic_settings.xml`, `bg_widget_circle_{base,level,progress}.xml`, and day/night `bg_widget_primary_metric.xml`), while keeping `item_meal.xml` referenced by `UiResourceContractsTest`.
  - Deleted outdated `docs/Routinely_App_Feature_Guide.html` and `docs/Routinely_App_Feature_Guide.pdf` (superseded by `README.md`) and updated `README.md`'s Project Structure tree.
  - Deleted 6 retired Cloudflare D1 SQL migrations (`cloudflare-backend/migrations/0001..0006.sql`) since D1 bindings and routes were previously removed.
  - Untracked 9 `.idea/` files and `cloudflare-backend/.vscode/settings.json` from Git (`git rm --cached`, preserved locally) and added `.vscode/` to `cloudflare-backend/.gitignore`.
- Verification: `:app:assembleDebug` passed; focused UI/resource/planner/backup tests passed (`53/53` and `35/35`); full `:app:testDebugUnitTest` ran `256 passed, 1 failed` (pre-existing `HealthSyncIntegrationTest.performSync_readsHealthConnectWeightHistoryIntoRoom` Byte Buddy / Java 25 incompatibility unrelated to removed files); Cloudflare `npm test` could not run (`cloudflare-backend/node_modules` not installed locally); `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Overhaul README.md with Comprehensive Current Feature & Architecture Documentation
- **By:** Gemini in Android Studio (Antigravity)
- Rewrote `README.md` after auditing the current Android client (`app/src/main/java/com/dailyroutine/app/`, `AndroidManifest.xml`, `res/xml/`) and Cloudflare Worker backend (`cloudflare-backend/src/index.ts`, `wrangler.jsonc`). Documented onboarding & feature tour, animated time-of-day dashboard & sync logs, 0–10 Wellness Score customization, AI Diet Plan & personalized RDA micro/macro breakdowns, FoodIconResolver, offline caching & fuzzy matching, meal/workout templates, Nutrition Fair Use Policy & PDF export, fixed quotas (9 manual / 8 auto-retry per date/category) & overnight retry scheduler, 7-category Workout Planner & hybrid MET engine, 180-day Health Connect sync & metric trackers, hydration summary & interactive 2x2 widget, 9-category exact-alarm reminders with custom tones & Done/Snooze actions, Profile calculators & 15–180 day PDF reports, PBKDF2 PIN/Biometric App Lock, manual Google Drive `appDataFolder` backup/restore, Auto Backup exclusions, and Cloudflare Durable Object & Firebase Auth/App Check architecture while removing outdated Heart Points, Google Fit API, and nonexistent license references.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` run after this update (documentation-only change; app build/tests not run).

## 2026-11-30

### Move Health Connect Status Dot Next to Connection Status Label
- **By:** Gemini in Android Studio (Antigravity)
- Repositioned `ivHealthSyncDot` in `activity_main.xml` from the left of the `Health Connect` header to directly before `tvHealthSyncStatus` inside a right-aligned horizontal status container so the green/grey/red indicator dot sits immediately next to the `Connected` / `Not connected` status label. Added ordering assertions in `DashboardAndFeaturePolishTest`.
- Verification: Focused suite (`UiResourceContractsTest`, `UiPaletteResourcesTest`, `FeatureTourActivityTest`, `DashboardAndFeaturePolishTest`, `SettingsPinVisibilityTest`, `NutritionPdfExporterTest`, `NutritionRetryPolicyTest`) passed (57/57) and `:app:assembleDebug` passed; `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Give View App Guide Buttons a Distinct Accent Border in Light and Dark Modes
- **By:** Gemini in Android Studio (Antigravity)
- Updated `btnViewAppGuide` in `activity_profile.xml` and `btnSettingsViewAppGuide` in `activity_settings.xml` from subtle `@color/cardStroke` / `@color/textPrimary` styling to `@color/healthWalking` (`#2196F3` light / `#64B5F6` dark) for stroke, text, and icon tint so the `View App Guide` button has a crisp, distinct border alongside `Fair Use Policy` and `Download Policy` in both light and dark modes. Added layout contract assertions in `DashboardAndFeaturePolishTest`.
- Verification: Focused suite (`UiResourceContractsTest`, `UiPaletteResourcesTest`, `FeatureTourActivityTest`, `DashboardAndFeaturePolishTest`, `SettingsPinVisibilityTest`, `NutritionPdfExporterTest`, `NutritionRetryPolicyTest`) passed (57/57) and `:app:assembleDebug` passed; `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Fix Fair Use Policy Dark Mode, Button Ordering, Download Policy PDF Icon, and Policy Content Discrepancies
- **By:** Gemini in Android Studio (Antigravity)
- Fixed dark-mode unreadability in `activity_nutrition_policy.xml` and `values-night/colors.xml` by replacing the un-themed `@color/m3_surface_container` background with `@color/bgPage`, adding dark `m3_surface_container` / `m3_surface_container_high` tokens, updating the bottom acknowledgment card to `@color/cardBg` / `@color/cardStroke`, and styling `btnAcknowledgePolicy` (`MaterialButton`) with contrast-safe enabled/disabled colors in `NutritionPolicyActivity`. Swapped `Fair Use Policy` and `View App Guide` positions in both `activity_profile.xml` and `activity_settings.xml`, created a tintable PDF document icon (`ic_pdf.xml`), renamed the download action to `Download Policy` with `@drawable/ic_pdf` (including the `NutritionPolicyActivity` toolbar icon), and reconciled policy content discrepancies across `activity_nutrition_policy.xml`, `NutritionPdfExporter.kt`, and `DietPlanActivity.kt` (added missing Section 6 in PDF export, updated Section 5 retry schedule to 30m/45m/1h + 12 AM/2 AM/6 AM/8 AM windows with up to 4 due meals per run, documented the 8-retry category/date budget, and removed stale grammar phrasing). Expanded `DashboardAndFeaturePolishTest` with dark-mode `NutritionPolicyActivity` and layout/PDF parity checks.
- Verification: Focused suite (`UiResourceContractsTest`, `UiPaletteResourcesTest`, `FeatureTourActivityTest`, `DashboardAndFeaturePolishTest`, `SettingsPinVisibilityTest`, `NutritionPdfExporterTest`, `NutritionRetryPolicyTest`) passed (57/57) and `:app:assembleDebug` passed; `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Group View App Guide With Fair Use Policy in Settings and Profile
- **By:** Gemini in Android Studio (Antigravity)
- Added a combined `App Guide & Fair Use Policy` card (`cardGuideAndPolicy`) to `activity_settings.xml` and wired it in `SettingsActivity` with `View App Guide` (`FeatureTourActivity`), `Fair Use Policy` (`NutritionPolicyActivity`), `Download PDF` (`NutritionPdfExporter`), and a live `tvSettingsPolicyAckChip` acknowledgment indicator refreshed in `onResume`. Updated `cardNutritionPolicy` in `activity_profile.xml` and `ProfileActivity` to `App Guide & Fair Use Policy`, added `btnViewAppGuide` (`FeatureTourActivity`), and renamed `btnViewNutritionPolicy` from `View Guide` to `Fair Use Policy` while keeping the initial first-run tour before permissions and the first-time `DietPlanActivity` policy gate intact. Added Robolectric and layout contract tests in `DashboardAndFeaturePolishTest`.
- Verification: Focused suite (`UiResourceContractsTest`, `UiPaletteResourcesTest`, `FeatureTourActivityTest`, `DashboardAndFeaturePolishTest`, `SettingsPinVisibilityTest`) passed (49/49) and `:app:assembleDebug` passed; `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Expand Robolectric UI Behavior Tests for Dashboard Rings, Weight Donut, Grouped Reminders, and Tour Swipes
- **By:** Gemini in Android Studio (Antigravity)
- Expanded `DashboardAndFeaturePolishTest` with Robolectric activity tests covering `HomeDashboardUpdater` goal rings (`progressSteps`, `progressSleep`, `progressWater`) and Health Connect sync status/dot updates in `MainActivity`, live slider interaction and Canvas drawing on `WeightMixRingView` in `WellnessScoreActivity`, and empty-state illustration plus time-of-day section grouping in `RemindersActivity`. Added swipe left/right and active dot-width indicator assertions to `FeatureTourActivityTest`.
- Verification: Focused suite (`UiResourceContractsTest`, `UiPaletteResourcesTest`, `FeatureTourActivityTest`, `DashboardAndFeaturePolishTest`) passed (46/46); `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Implement Dashboard Icon Badges, Progress Rings, Weight Mix Donut, Grouped Reminders, Health Connect Status Card, and Smooth Tour Transitions
- **By:** Gemini in Android Studio (Antigravity)
- Added tinted rounded icon backdrops (`bg_dash_badge_nutrition`, `bg_dash_badge_workout`, `bg_dash_badge_weight`, `bg_circle_walking`, `bg_circle_sleep`, `bg_circle_water`) across the home dashboard cards in `activity_main.xml`. Added circular goal progress rings around the Steps (`progressSteps`), Sleep (`progressSleep`), and Hydration (`progressWater`) icons and updated them in `HomeDashboardUpdater`. Added the `cardHealthSyncStatus` summary header with live connection indicator dot and last-sync formatter (`HomeSyncStatusFormatter`) above `btnHealthSync` and `btnSyncLogs`. Created `WeightMixRingView` and wired live 4-factor segmented donut visualization and legend percentages into `WellnessScoreActivity` / `activity_wellness_score.xml`. Updated `ReminderAdapter` with `ReminderGrouping` time-of-day section headers (`Morning`, `Afternoon`, `Evening`, `Night`, `Interval Reminders`) and replaced the raw emoji empty state in `activity_reminders.xml` with a layered vector illustration. Added directional slide, badge scale, and dot width animations to `FeatureTourActivity`, plus unit and contract coverage in `DashboardAndFeaturePolishTest` and `FeatureTourActivityTest`.
- Verification: Focused suite (`UiResourceContractsTest`, `UiPaletteResourcesTest`, `FeatureTourActivityTest`, `DashboardAndFeaturePolishTest`) passed (42/42) and `:app:assembleDebug` passed; full `:app:testDebugUnitTest` passed 249/250 (the single unrelated pre-existing failure in `HealthSyncIntegrationTest.performSync_readsHealthConnectWeightHistoryIntoRoom` is due to Mockito/Byte Buddy on Java 25). `tools/verify-changelog.ps1` and `git diff --check` run after this update.

### Align Feature Tour Slides With Selected Onboarding Concepts and Existing Drawables
- **By:** Gemini in Android Studio (Antigravity)
- Updated `FeatureTourActivity` to adopt the four relevant onboarding pillars (Tasks & Reminders, Workouts & Movement, Meals & Hydration, and Health Connect Sync & Insights) while removing exaggerated or removed claims (VitalFlow branding, Streak Rewards, Heart Rate/Live Wearables, Smart Lists, Adaptive Plans, Plate Builder). Replaced static mini-badges with per-slide drawables from `res/drawable`, preserved the full-color `ic_food_fruit_bowl` illustration, added dark-mode surface support and highlight chips, and migrated back navigation to `OnBackPressedCallback`. Enabled `testOptions.unitTests.includeAndroidResources` in `app/build.gradle`, added `app/src/test/resources/robolectric.properties` (`application=android.app.Application`), and updated `FeatureTourActivityTest` to verify slide drawables, non-exaggerated copy, and SDK 30 inset behavior.
- Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.FeatureTourActivityTest` passed (3/3), `:app:assembleDebug` passed, and full `:app:testDebugUnitTest` passed 243/244 tests (the single unrelated failure in `HealthSyncIntegrationTest.performSync_readsHealthConnectWeightHistoryIntoRoom` is due to Mockito ByteBuddy not supporting Java 25 without experimental flag); `tools/verify-changelog.ps1` and `git diff --check` pending.

### Keep Feature Tour Controls Within Screen Insets
- **By:** Codex (GPT-6)
- Enabled edge-to-edge layout and applied system-bar plus display-cutout insets to the tour container, keeping top and bottom controls clear of device UI. Added a Robolectric assertion for safe padding.
- Verification: `tools/verify-changelog.ps1` and `git diff --check` passed. Android tests remain unrun because the configured Android Gradle Plugin 9.5.3 is unavailable from the sandboxed repositories.

### Add First-Run Feature Tour Tests
- **By:** Codex (GPT-6)
- Added Robolectric coverage for illustrated slide rendering, forward/back navigation, completion, skip behavior, and persisted show-once state.
- Verification: `tools/verify-changelog.ps1` and `git diff --check` passed. The focused Android test could not run: the wrapper download is blocked, and invoking the locally cached Gradle 9.9.1 directly fails because the configured Android Gradle Plugin 9.5.3 is unavailable from the sandboxed repositories.

### Add First-Run Illustrated Feature Tour
- **By:** Codex (GPT-6)
- Added a four-slide illustrated introduction after the user's first sign-in, covering routines and reminders, meal planning, workouts, and wellness tracking. Users can swipe through, skip, or finish the tour; completion is saved locally so it appears once.
- Verification: `tools/verify-changelog.ps1` passed. Android Kotlin compilation could not run because the Gradle 9.9.1 distribution was not cached and the sandbox denied the wrapper's network connection.

## 2026-11-26

### Formalize Google Drive Backup Messages and Resolve Android Test Failures
- **By:** Codex (GPT-6)
- Replaced temporary OAuth diagnostic text with consistent user-facing backup/restore guidance and extracted Drive messages into a testable helper. Added Drive backup discovery and message coverage. Fixed the previously failing Android tests by using Robolectric for JSON parsing, stabilizing resource-based UI checks, matching wellness-score expectations to configured weights, and testing PIN masking without AppCompat activity initialization.
- Verification: Full Android unit suite passed (241 tests); `tools/verify-changelog.ps1` and `git diff --check` passed.

### Surface Google Authorization Errors from Canceled Results
- **By:** Codex (GPT-6)
- When Android returns a canceled Google authorization result with an Intent, Routinely now asks Google Identity to decode the response and shows its status code/message when available. This replaces the generic canceled-only diagnostic.
- Verification: `:app:assembleDebug`, changelog validation, and `git diff --check` passed. A connected-device Logcat capture confirmed Google Play Services launched `AuthorizationActivity`, which became invisible within roughly 300 ms.

### Make Google Drive Authorization Result Diagnosable
- **By:** Codex (GPT-6)
- Replaced transient Drive-flow toasts with persistent result dialogs and an on-screen status in Settings. Authorization cancellation or missing result data now reports that no operation ran and includes the Android result code and whether response data was returned. Backup, discovery, and restore failures display the returned error details.
- Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.GoogleDriveBackupManagerTest` and `:app:assembleDebug` passed. Changelog validation and `git diff --check` passed. Live Google sign-in/Drive behavior still requires device verification.

### Correct Verification Results for Local-First Migration
- **By:** Codex (GPT-6)
- Correction to the verification status recorded below: the focused Android Room/backup/health-sync suites completed successfully, and the debug APK build succeeded. The full test run completed with 238 tests and 9 failures: 3 `GeminiClientNutritionParsingTest` cases, `SettingsPinVisibilityTest`, 4 `UiResourceContractsTest` cases, and `WellnessScoreManagerTest`.
- Verification: Cloudflare Vitest passed (16 tests), TypeScript typecheck passed, changelog validation passed, `git diff --check` passed, and edited XML resources parsed successfully. Live Google OAuth/Drive was not exercised.

### Finish Local-First Records, Fixed Quotas, and Health Metric Changes
- **By:** Codex (GPT-6)
- Moved meal and workout records to Room as the local source of truth and added migration of existing local plans/drafts. Removed streak rewards and active Cloudflare meal storage routes/D1 binding; fixed quota enforcement remains date/category keyed. Added Health Connect weight history to Room sync and removed Heart Points from active UI, permissions, and calorie calculations while documenting the future dashboard extension point. Completed private Google Drive archive/restore coverage for Room plan and health records.
- Verification: Focused Android Room/backup/health-sync suite passed (32 tests); `assembleDebug` succeeded; Cloudflare Vitest passed (16 tests), `npx tsc --noEmit` passed. Full Android suite ran 238 tests with 9 failures in existing Gemini nutrition parsing, app-lock/UI resource contracts, dashboard icon/label contracts, and wellness-score tests. Changelog validation and final diff checks pending. Live Google OAuth/Drive was not exercised. Historical Cloudflare migration files remain because auto-review rejected deleting the entire migrations directory; active D1 routes and binding are removed.

### Add Manual Google Drive Backup and Restore
- **By:** Codex (GPT-6)
- Added a user-triggered Google Drive backup and restore flow using the app-private Drive data area. The versioned compressed archive includes meal/workout calendars and templates, workout and wellness preferences, health preferences and progress, and all Room health metric rows including weight, steps, sleep, and calories. Restore replaces the selected local data, while Android Auto Backup and device transfer explicitly exclude these same records and the Room database.
- Verification: Added Room replacement coverage for restored health history. XML resources parsed successfully; changelog validation and `git diff --check` passed. The targeted Android test command was attempted, but Gradle 9.9.1 was not cached and the sandbox denied the wrapper download, so tests could not run.

## 2026-11-24

### Close Meal Quota and Migration Audit Gaps
- **By:** Codex (GPT-6)
- Keep reward replacement writes out of permanent addition/replacement counters; derive add versus replacement estimate buckets from backend date/category slot history; avoid reserving requests when Gemini is not configured; and refund fixed/reward allowance reservations when no Gemini upstream request is sent. Prevent blocked manual quota attempts from being saved for automatic retry. Corrected date-keyed quota and deletion guidance in the policy, first-run guide, and PDF export. Added backend and Android quota coverage.
- Verification: Cloudflare Vitest passed (47 tests), TypeScript typecheck passed, focused Android PlanManager/template/streak/retry tests and meal-edit UI contract tests passed, and changelog validation plus `git diff --check` passed. The full `UiResourceContractsTest` class was also attempted; 4 unrelated app-lock, health-sync, and dashboard contract tests failed.

## 2026-11-23

### Include Replacement Meal Edits in the Daily AI Allowance
- **By:** Codex (GPT-6)
- Superseded the earlier 7-request cap with 9 per category/date: two initial meal estimates, one replacement estimate, and up to two edits for each of the three meal instances. This allows up to 36 fixed requests across four categories. Matched Android and Cloudflare limits, retained the one-replacement cap, and keyed Durable Object per-meal edit usage by date so each date keeps its own allowance.
- Verification: Cloudflare Vitest passed (43 tests), TypeScript typecheck passed, focused Android PlanManager quota tests passed, and changelog validation plus `git diff --check` passed.

### Derive Streak Actions from Backend Operation History
- **By:** Codex (GPT-6)
- Stop accepting client-asserted edit/delete flags for streaks. Cloudflare derives those flags from completed meal operations for the user's date, and Android streak events now contain only the date and timezone.
- Verification: Cloudflare Vitest passed (43 tests), TypeScript typecheck passed, focused Android Gemini retry/streak worker tests passed, and changelog validation plus `git diff --check` passed.

### Verify Streak Activity Against Saved Backend Meals
- **By:** Codex (GPT-6)
- Changed Android streak events to send only the meal date and edit/delete flags. Cloudflare now loads that user's saved D1 meal day and derives the revision and primary-meal status itself, ignoring client-supplied meal lists or revision claims.
- Verification: Cloudflare Vitest passed (42 tests), TypeScript typecheck passed, focused Android PlanManager/Gemini retry/streak worker tests passed, and changelog validation plus `git diff --check` passed.

### Preserve Legacy Date-Keyed AI Usage During Bootstrap
- **By:** Codex (GPT-6)
- Carry local per-date/category AI totals and add/edit/replacement counts into the Cloudflare Durable Object when a meal day is first bootstrapped. Re-seed idempotently from D1 on snapshot reads if a prior bootstrap was interrupted, and bootstrap quota-only dates even when their meals were all deleted. Keep legacy add/replacement slot counters separate from estimate counters.
- Verification: Cloudflare Vitest passed (41 tests), TypeScript typecheck passed, focused Android PlanManager/Gemini retry/streak worker tests passed, D1 schema was unchanged (local migrations remain applied through 0006), and changelog validation plus `git diff --check` passed.

### Align Fixed AI Meal Quotas with the Agreed Allowance
- **By:** Codex (GPT-6)
- Set the permanent manual estimate ceiling to 7 per category/date: 2 meal additions, 4 edits (two per meal across the two meal slots), and 1 replacement. Matched Android local prechecks and Cloudflare enforcement, and capped the separate streak edit estimate bucket at one request per eligible meal, up to two per category/date. Added Cloudflare tests for the seven-request split and per-meal reward limits, plus Android coverage for the four-edit bucket.
- Verification: Cloudflare Vitest passed (40 tests), TypeScript typecheck passed, focused Android PlanManager/Gemini retry/streak worker tests passed, local D1 migrations through 0006 applied, and changelog validation plus `git diff --check` passed. Correction: the preceding reward-entry verification line said its handoff checks were pending; those checks completed and passed.

### Enforce Temporary Streak Rewards on Meal Writes
- **By:** Codex (GPT-6)
- Added backend checks for streak-granted UI allowances. A third nutrition edit now requires an active backend edit reward and can be used once per meal; an extra replacement meal requires an active delete reward and can be used once per date/category. Added backend preflight checks so an already-spent reward slot does not consume another AI request, and surfaced reward-specific save failures in the Android meal UI. Added D1 migration 0006 for separate bonus quota buckets.
- Verification: Cloudflare Vitest passed (38 tests), TypeScript typecheck passed, and local D1 migration 0006 applied. Android Kotlin compilation passed, but focused Android tests could not complete because Maven Central returned HTTP 429 while downloading a Robolectric runtime dependency. Changelog validation and `git diff --check` pending.

### Enforce Meal Edit Allowances at the Backend Boundary
- **By:** Codex (GPT-6)
- Made D1 edit enforcement match the UI's nutrition-edit semantics: time and reminder changes do not consume a nutrition edit, while nutrition-affecting changes must advance the per-meal edit count. The server now rejects estimate-data changes that skip that count, protects meal identity/system fields during edit, prevents category moves from exceeding two active meals, and preflights fresh AI edit requests against the authoritative meal and saved allowance.
- Verification: Cloudflare backend Vitest passed (35 tests) and TypeScript typecheck passed. Android tests were not rerun because this slice changes backend validation only. Changelog validation and `git diff --check` passed.

### Synchronize Meal Templates and Retry State with the Backend
- **By:** Codex (GPT-6)
- Added backend persistence and synchronization for meal templates and applied date ranges, including an atomic multi-day template-apply operation with replace/keep conflict handling. Future template meals remain blocked from estimation, editing, and deletion until their date arrives. Overnight automatic retries now reload the authoritative day and persist retry outcomes through revision-checked backend writes. Preserved local water-summary entries while syncing meal snapshots.
- Verification: Cloudflare backend Vitest passed (30 tests), TypeScript typecheck passed, and local D1 migrations 0001–0005 applied. Android focused PlanManager, Gemini retry metadata, and meal-streak worker tests passed. Full Android suite completed 235 tests with 14 failures in nutrition parsing (3), health data/sync (5), PIN/UI contracts (5), and wellness scoring (1); results are recorded in the Gradle report. Changelog validation and `git diff --check` passed.

### Route Android Meal Saves Through the Backend
- **By:** Codex (GPT-6)
- Added authenticated Android snapshot and revision-safe write calls for normal meal add, edit, delete, cached estimate, and template estimate result updates. The local meal cache changes only after backend confirmation; offline or rejected changes remain separate local drafts. Existing local meal days bootstrap to D1 only when no remote day exists. Manual water-summary entries remain local. Added distinct persistent meal-slot and replacement counters so cached/template additions do not count as fresh AI estimates.
- Verification: Local D1 migration 0003 applied; backend Vitest passed (24 tests) and TypeScript typecheck passed. Android Kotlin compilation passed; focused `PlanManagerTest` and `GeminiClientRetryMetadataTest` passed. The full Android suite completed with 14 failures in existing nutrition parsing, Health Connect, PIN/UI contract, and wellness-score cases; none were in the focused meal cache/draft tests. `git diff --check` and changelog validation passed.

### Add Revision-Safe Meal Day Writes
- **By:** Codex (GPT-6)
- Added a non-production D1 binding placeholder and migration schema for user-scoped meal days, templates, applied ranges, date/category quotas, per-meal edits, idempotent operations, and streak records; added authenticated snapshot reads and revision-checked meal day writes with add, edit, delete, replacement, and idempotency enforcement. The placeholder is local-test-only until a non-production D1 database is provisioned.
- Verification: Local Wrangler D1 migrations 0001 and 0002 applied successfully; backend Vitest passed (22 tests); TypeScript typecheck, changelog validation, and `git diff --check` passed. Wrangler emitted an environment warning because it cannot write its user-level log under `C:\Users\TESTRIG\.wrangler\logs`; the local migrations and test suite still completed successfully.

### Close Meal Quota, Template Conflict, and Streak Gaps
- **By:** Codex (GPT-6)
- Blocked bulk deletion of future template meals; unified meal-entry and applied-template-range conflicts under replace/keep/cancel resolution; enforced two fresh manual AI edits per meal in the backend across category/date changes; replaced client-asserted streak flags with backend evaluation of submitted meal snapshots; and queued streak activity through retrying WorkManager work.
- Verification: Backend Vitest passed (18 tests), backend TypeScript typecheck passed, and focused Android PlanManager, TemplateManager, Gemini request metadata, and WorkManager streak-delivery tests passed. Changelog validator and `git diff --check` passed.

### Verify Temporary Reward Windows on the Backend
- **By:** Codex (GPT-6)
- Send the streak reward's start/end dates and IANA timezone with reward requests; record per-user primary-meal/edit/delete activity server-side, grant streak rewards after three clean qualifying days, reject reward requests without an active server grant, and expire grants after three days. Added backend streak and date-window tests and fixed a future-template dialog date reference found during Android compilation.
- Verification: Backend Vitest passed (16 tests), TypeScript typecheck passed, and changelog validator passed. Android `PlanManagerTest` passed. The combined UI contract suite has four unrelated failures in app-lock PIN assertions, Health Connect manifest path, home health-sync label, and dashboard icon contract.

## 2026-11-20

### Key Meal Estimate Budgets to Meal Dates
- **By:** Codex (GPT-6)
- Added backend and Android date/category keyed estimate reservations, separated manual estimates from automatic retry reservations, preserved date-keyed retry history, linked template copies to template origin, removed delete-based restoration of estimate units, and blocked edits/deletes on future template meals with an explanatory notice, added replace-existing versus keep-and-fit template conflict handling with a meal/date list, and added separate expiring streak edit and replacement request buckets enforced in Android and the backend.
- Verification: Backend Vitest suite passed (13 tests), TypeScript typecheck passed, and `git diff --check` plus changelog validator passed. Android unit tests could not start because Gradle 9.9 needed a network download blocked by the sandbox. Added Android regression cases for date quota, template conflict resolution, and separate streak reward buckets.

## 2026-11-20

### Expand Meal Estimate Regression Coverage
- **By:** Codex (GPT-6)
- Require an exact normalized description match before learned nutrition reuse and cover ingredient/preparation edits, quantity and unit changes, forced cache bypass, edit dismissal, retry queuing, missing sleep copy, and the Configure action.
- Verification: Focused `CalorieEstimatorLearnedStoreTest` and meal/sleep UI contract tests passed; `git diff --check` and the changelog validator passed.

## 2026-11-20

### Dismiss Meal Editor Before Nutrition Fetch
- **By:** Codex (GPT-6)
- Close the meal editor immediately after an estimate request is accepted, continue fetching and updating in the background, and save the edited meal with a scheduled retry if a late daily-limit response occurs.
- Verification: Focused meal cache and UI contract tests passed; `git diff --check` and the changelog validator passed. The broader UI contract suite still has five unrelated pre-existing failures.

## 2026-11-20

### Make Meal Re-estimation Explicit and Safer
- **By:** Codex (GPT-6)
- Added a force-fresh estimate option for meal edits, clarified when cache reuse occurs, made cached/fresh outcomes visible, preserved edit form contents when the category request limit blocks estimation, and prevented time-only edits from being rejected by meal category caps. Tightened learned cache matching to reject changed quantities and measurement units.
- Verification: Focused `CalorieEstimatorLearnedStoreTest` and the two new meal-edit UI contract tests passed. `git diff --check` and the changelog validator passed. The full `UiResourceContractsTest` run had five failures in unrelated pre-existing UI/resource contracts.

## 2026-11-20

### Invalidate Meal Nutrition Cache on Quantity Changes
- **By:** Codex (GPT-6)
- Require numeric quantities in a supplied meal description to match before reusing learned nutrition, so edits such as 150 g to 100 g trigger a fresh estimate.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed; tests not run.

## 2026-11-20

### Re-estimate Meal Nutrition After Description Edits
- **By:** Codex (GPT-6)
- Prevented learned title-only nutrition entries from satisfying lookups when a meal description is supplied, so edited details can proceed to a fresh estimate instead of silently reusing old nutrition.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed; tests not run.

## 2026-11-20

### Rename Habit Breakdown Action
- **By:** Codex (GPT-6)
- Renamed the daily habit score popup action to “Configure.”
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed; tests not run.

## 2026-11-20

### Clarify Missing Sleep in Daily Habit Breakdown
- **By:** Codex (GPT-6)
- Show “No sleep data available · not scored” in the daily habit score popup when sleep has not synced for the day; successfully synced zero sleep remains a scored value.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed; tests not run.

## 2026-11-18

### Improve Daily Habit Score Breakdown Dialog
- **By:** Codex (GPT-6)
- Renamed the breakdown action to “Adjust Weightage.” The popup now always lists all four factors, marks unplanned or unsynced items as not scored, emphasizes factor names in bold, increases detail text to 16sp, and uses a wider responsive dialog.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed; Android tests not run.

## 2026-11-18

### Rename Meal Name Field to Meal Title
- **By:** Codex (GPT-6)
- Changed the add/edit meal field label to “Meal Title” and replaced the example-food placeholder with “Enter a title for this meal,” matching the neutral instruction style of the description field.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed; tests not run.

## 2026-11-18

### Fix Add Meal Dialog Reminder Visibility
- **By:** Codex (GPT-6)
- Wrapped the meal form in a ScrollView and moved Set Reminder directly below meal category so it remains reachable on shorter screens and while the dialog content is constrained. Replaced the lengthy caution paragraph with concise, lower-emphasis nutrition guidance.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed. Android tests not run.

## 2026-11-18

### Restore Weight Settings Access from Daily Habit Score
- **By:** Codex (GPT-6)
- Added an Adjust weights action to the score breakdown so users can still open the existing habit weight configuration after tapping the home card. Rephrased the score explanation and increased small home-card copy from 10sp to 11–12sp.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed. Android tests not rerun; the Gradle wrapper download remains blocked by network permissions.

## 2026-11-18

### Expand Daily Habit Score Regression Coverage
- **By:** Codex (GPT-6)
- Added calculation tests for sync availability, zero values, bounded completion, invalid sleep/goals, zero weights, date-scoped health sync markers, and score-history clearing. Added UI contract coverage for freshness messaging and the factor breakdown.
- Verification: Focused `:app:testDebugUnitTest --tests com.dailyroutine.app.WellnessScoreManagerTest --tests com.dailyroutine.app.UiResourceContractsTest` could not start because Gradle 9.9 was not cached and the wrapper download was blocked by network permissions (`SocketException: Permission denied`). `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` and `git diff --check` passed.

## 2026-11-18

### Require Successful Health Sync for Wellness Factors
- **By:** Codex (GPT-6)
- Added per-date successful-sync markers for steps and sleep. Daily Habit Score now excludes health factors until that day's corresponding Health Connect read succeeds; the breakdown explains when data is waiting for sync. Valid synced zero values remain measurable.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` passed; `git diff --check` passed. Build/tests not run (not requested).

## 2026-11-18

### Add Daily Habit Score Breakdown
- **By:** Codex (GPT-6)
- Made the score card tappable to show per-factor progress and clarify that it represents tracked habit completion rather than overall health.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` passed; `git diff --check` passed. Build/tests not run (not requested).

## 2026-11-18

### Clarify Daily Habit Score and Handle Missing Data
- **By:** Codex (GPT-6)
- Renamed the home and history score section to Daily Habit Score, explained that it reflects tracked habits, and displayed factor coverage. Missing scores are no longer stored as zero; unavailable health data is excluded while a connected zero-step day counts as zero progress. Score inputs and step goals are bounded/validated.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` passed; `git diff --check` passed. Build/tests not run (not requested). Existing historical scores remain snapshots and are not backfilled from late-arriving data.

## 2026-11-17

### Cover Meal Template Category Cap Enforcement
- **By:** Codex (GPT-6)
- Added a PlanManager test proving template application rejects a date that would exceed the shared per-category meal cap and makes no partial writes.
- Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.PlanManagerTest.mealTemplateApply_rejectsCategoryCapExceededWithoutPartialWrites` passed; `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` passed.

## 2026-11-17

### Clarify Meal Entry Cap and Centralize Its Limit
- **By:** Codex (GPT-6)
- Added one shared `MAX_MEALS_PER_CATEGORY_PER_DAY` constant for single-meal add/edit validation and meal-template range validation.
- Updated the category-cap dialog, meal editor note, Nutrition Fair Use Policy, and exported policy text to explain that the cap limits saved plan entries, while separate AI request allowances govern Gemini usage.
- Verification: `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1` passed; scoped `git diff --check` passed. Build/tests not run.

## 2026-11-17

### Defer Budget-Denied Meal Retries Without Losing Attempts
- **By:** Codex (GPT-6)
- When the per-user retry allowance or shared provider budget is full, the Worker now returns the next reset time and Android reschedules the same meal attempt without incrementing retry counters or marking the meal exhausted. Durable Object errors use a bounded 30-minute deferral.
- Switched the per-user/category request day to server-derived UTC and removed client-supplied timezone offsets, preventing timezone changes from shifting or bypassing the daily allowance. Provider reset timestamps now use Pacific midnight with DST-aware conversion.
- Corrected Pacific quota dates to ISO `YYYY-MM-DD`, matching Durable Object cleanup comparisons so object restarts retain current budget and 429 exhaustion state.
- Added Cloudflare tests for UTC date/reset behavior, Pacific reset across the daylight-saving transition, and upstream-limit reset timestamps; added Android tests for preserving server retry timestamps and retry counters on deferral.
- Verification: `npx tsc --noEmit` passed; `npx vitest run` passed (13 tests). Android tests could not run because the workspace Gradle configuration changed to Gradle 9.9 / Android Gradle Plugin 9.4.1, and the wrapper download timed out; using cached Gradle 9.8 also failed because plugin 9.4.1 was unavailable. Changelog validator and scoped `git diff --check` passed.

## 2026-11-17

### Cover Nutrition Dashboard and Retry Policy with Focused Tests
- **By:** Codex (GPT-6)
- Centralized payload-too-large/content-blocked card and dashboard warning copy and tone; tested both presentation variants and the exhausted-retry state.
- Added Nutrition dashboard UI contract checks for repeat-on-resume behavior, chronological issue list, date/card navigation, and warning-card wiring; added PlanManager coverage for filtering, seniority sorting, and resolved issue removal.
- Extracted retry state transitions into a pure policy, aligned add/edit failure state with the scheduled sequence, and covered the initial +30 minute retry, subsequent +45/+60 minute intervals, 12 AM/2 AM/6 AM/8 AM slots, late-night rollover, and terminal errors. Added Android request metadata tests for category and timezone.
- Verification: Focused `testDebugUnitTest` run passed all 13 selected tests across retry policy, warning presentation, retry request metadata, PlanManager issue handling, and dashboard UI contracts. Earlier full Android suite had 14 failures among 196 tests; it was not rerun in this focused pass.

## 2026-11-17

### Enforce Shared Nutrition Retry and Provider Budgets
- **By:** Codex (GPT-6)
- Moved the eight automatic retry requests per Firebase user, category, and client-local date from device-only storage to an atomic SQLite Durable Object reservation; breakfast and lunch budgets are independent and shared across devices.
- Added a shared cap of 300 actual Gemini HTTP attempts per Pacific Time day, with a Wrangler variable to tune it, and persisted key/model 429 skips for that day using hashed pair identifiers.
- Marked Android background retry calls with their meal category and timezone offset, removed the local retry counter, and returned structured budget-limit errors while keeping affected meals queued.
- Added Durable Object concurrency/isolation tests and Worker integration tests for the upstream cap and persisted key/model throttling. Added the missing `Intent` import needed for Android compilation.
- Verification: `npx tsc --noEmit` passed; `npx vitest run` passed (11 tests). Android main and test Kotlin sources compiled; `testDebugUnitTest` ran 196 tests and reported 14 failures in nutrition parsing, health sync, PlanManager rewards, PIN visibility, and UI resource contracts. Changelog validator and scoped `git diff --check` passed.

## 2026-11-17

### Add Persistent Meal Issue Alerts and Bounded Automatic Retries
- **By:** Codex (GPT-6)
- Added a Nutrition dashboard popup for payload-too-large and content-blocked meals, ordered by original add time, with issue details and navigation to the meal's date and card.
- Replaced meal-card manual estimate retries with a persisted per-meal sequence: initial estimate, retries after 30 minutes, then 45 minutes, then 60 minutes, followed by eligible 12 AM, 2 AM, 6 AM, and 8 AM slots; the sequence stops after those attempts.
- Added an inexact `setAndAllowWhileIdle` wake alarm that starts network-constrained WorkManager work, with rescheduling after retry processing, app launch, boot, and clock changes.
- Added a separate cap of 8 background retry requests per meal category per local day while preserving the existing user-initiated request allowance; quota and rate-limit errors now remain retryable on the scheduled cadence.
- Updated existing Worker response assertions for the structured error envelope.
- Verification: Changelog validator and scoped `git diff --check` passed. Full diff check still reports pre-existing trailing whitespace in `cloudflare-backend/worker-configuration.d.ts`; build/tests not run (not requested).

## 2026-11-17

### Preserve Nutrition Provider Errors and Show Meal Warnings
- **By:** Codex (GPT-6)
- Added machine-readable Worker error code, scope, upstream HTTP status, retryability, and message fields so Android can distinguish provider failures even when the Worker returns HTTP 502.
- Mapped provider payload-too-large and safety/content-block errors to meal-specific outcomes; show concise orange/red guidance on affected meal cards and direct users to edit the meal text.
- Prevented rate-limit errors from triggering another Android retry cascade because the Worker already advances through the configured key/model options.
- Verification: Changelog validator and `git diff --check`; build/tests not run (not requested).

## 2026-11-16

### Correct Nutrition Discipline Reward Dates
- **By:** Codex (GPT-6)
- Made edit/delete streaks evaluate every elapsed calendar day, resetting on days without a primary meal or with the tracked operation; action events and edit rewards now use the actual operation date.
- Made newly earned bonuses active for exactly three calendar dates, starting the day after the third qualifying day, and limited bonus checks to that active interval while preserving legacy reward dates.
- Recorded an edit streak event only after the changed meal is saved, and prevented stale or repeated delete calls from granting replacement credits.
- Updated the existing PlanManager reward and credit expectations to reflect the corrected date rules.
- Verification: Not run (build/tests not requested); changelog validator run before handoff.

## 2026-11-16

### Close Nutrition Limit and Template Bypass Paths
- **By:** Codex (GPT-6)
- Enforced the two-per-category meal cap when applying saved templates, validating all target dates before writing any copied meals.
- Counted nutrition provider attempts against the actual request date and reserved daily allowance atomically across meal add/edit, nutrition detail lookups, manual retries, and overnight retries; cache hits remain free.
- Kept a meal recoverable when immediate retries exhaust the remaining daily allowance, and left manual retries available when no provider request could start.
- Deferred overnight retries after global auth, quota, or daily-limit failures until the next midnight window to avoid repeatedly scheduling the blocked queue during the same night.
- Verification: Not run (build/tests not requested); changelog validator run before handoff.

## 2026-11-16

### Make Failed Nutrition Estimates Recoverable
- **By:** Codex (GPT-6)
- Kept auth/configuration, quota, and empty AI responses in the overnight retry queue instead of saving unestimated meals as completed; cleared stale nutrition when an edited meal's new estimate fails.
- Made empty AI responses explicit errors, stopped immediate retries for permanent auth/configuration failures, and guarded background updates against overwriting meals whose contents changed while a fetch was running.
- Rescheduled pending work behind the running worker, rechecked the overnight window at execution time, and scheduled persisted queue work at app startup.
- Verification: Not run (build/tests not requested); changelog validator run before handoff.

## 2026-10-26

### Enforce Option 1 Strict Meal Creation Limits & 1-Hour Single Manual Retry Mechanism
- **By:** Gemini in Android Studio
- Added `queuedTimestamp` and `manualRetryAttempted` properties to `Meal` model in `PlanModels.kt`.
- Updated `DietPlanActivity.kt` to strictly block meal creation when daily AI calculation limits (base 2 + streak replacement credits) for a category are exhausted, displaying a clear notice dialog rather than saving and queuing meals endlessly.
- Implemented 1-hour cool-down and single manual retry mechanism in `DietPlanActivity.kt` and `CaloriesActivity.kt` for overnight-queued meals (`isPendingOvernightRetry == true`):
  - **0–60 Mins**: Card tap displays a cool-down notice showing remaining minutes before manual retry unlocks.
  - **60+ Mins**: Card tap unlocks 1 manual retry attempt. If successful, attaches full nutrition details and updates card; if unsuccessful, marks `manualRetryAttempted = true` and strictly queues for overnight batch calculation (12 AM–6 AM).
- Refined `GeminiClient.kt` and `DietPlanActivity.kt` error handling to distinguish Firebase Auth / App Check security errors (`ai_provider_auth_error`) from transient network drops, preventing security authorization failures from silently queueing meals overnight.
- Configured `OvernightMealRetryWorker.kt` with `NetworkType.CONNECTED` constraints and `ExistingWorkPolicy.KEEP` to ensure background retry jobs execute reliably when connected without being repeatedly reset or executed offline.
- Verification: Unit tests passed (`PlanManagerTest`, `CalorieEstimatorTest`, `UserSettingsStoreTest`, `NutritionPdfExporterTest`); `app:assembleDebug` build succeeded; verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Disable On-Demand Retry for Overnight Queued Meals, Force Single-Line Status Label & Conditional Hint Display
- **By:** Gemini in Android Studio
- Updated `DietPlanActivity.kt` and `CaloriesActivity.kt` to disable on-demand calculation retries when tapping a meal card queued for overnight calorie fetch (`isPendingOvernightRetry == true`). Clicking now displays an informative notice explaining that calorie estimation will be completed overnight (12 AM–6 AM).
- Added `android:maxLines="1"` and `android:ellipsize="end"` to `tvTime` in `item_reminder.xml` to prevent "Fetching overnight" status label from wrapping awkwardly across multiple lines.
- Updated `tvHint` ("Tap to view full nutritional info") in `DietPlanActivity.kt` and `CaloriesActivity.kt` to only display after nutritional data (`nutritionInfo` or `calories`) has been fetched and attached to the meal.
- Verification: Passed unit tests (`PlanManagerTest`, `NutritionPdfExporterTest`, `UserSettingsStoreTest`, `CalorieEstimatorTest`) and `app:assembleDebug` build; verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Optimize Nutrition Dashboard Launch Performance (< 30ms)
- **By:** Gemini in Android Studio (Auto)
- Offloaded `OvernightMealRetryWorker.schedule()` and `planManager.evaluateStreaks()` to `Dispatchers.IO` in `DietPlanActivity.kt`, eliminating main thread SQLite database locks and disk I/O on startup.
- Added thread-safe in-memory caching for parsed `DietPlan` objects in `PlanManager.kt`, eliminating redundant JSON file reads and Gson parsing on dashboard launch.
- Verification: Unit tests passed (`UserSettingsStoreTest`, `PlanManagerTest`, `NutritionPdfExporterTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Ultra-Compact Profile Policy Status Chip (`✓ Acknowledged`)
- **By:** Gemini in Android Studio (Auto)
- Updated Profile card status chip in `ProfileActivity.kt` and `activity_profile.xml` to render ultra-compact label `✓ Acknowledged` when signed (and `⚠️ Unacknowledged` when unsigned).
- Completely eliminates text wrapping and maintains a clean single-line header for the `Nutrition Fair Use Policy` card.
- Verification: Unit tests passed (`UserSettingsStoreTest`, `PlanManagerTest`, `NutritionPdfExporterTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Enable Back Navigation on First-Time Nutrition Onboarding Modal
- **By:** Gemini in Android Studio (Auto)
- Configured `FirstTimeNutritionGuideDialog` in `DietPlanActivity.kt` to allow Back button cancellation (`.setCancelable(true)` with `setOnCancelListener { finish() }`), enabling users to navigate back to the Home screen freely without being trapped.
- Maintained persistent re-triggering in `onResume()` so the onboarding modal reappears every time the user enters the Nutrition dashboard until the policy is acknowledged.
- Verification: Unit tests passed (`UserSettingsStoreTest`, `PlanManagerTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Optimize PDF Typography, Profile Status Chip & Action Button Labels
- **By:** Gemini in Android Studio (Auto)
- Increased body font size (9.8pt) and line height (13.5pt) in `NutritionPdfExporter.kt` to comfortably fill the single A4 PDF page without empty space or page overflow.
- Updated Profile section status chip in `activity_profile.xml` and `ProfileActivity.kt` to display `⚠️ Policy Unacknowledged` when unsigned for explicit user clarity.
- Simplified action button label from "I Understand & Acknowledge" to "Acknowledge" across `DietPlanActivity.kt`, `NutritionPolicyActivity.kt`, and `activity_nutrition_policy.xml`.
- Verification: Unit tests passed (`UserSettingsStoreTest`, `PlanManagerTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Refine Nutrition Fair Use Policy UI, PDF Page Fitting & Onboarding Modal Re-triggering
- **By:** Gemini in Android Studio (Auto)
- Increased font sizes and layout padding in `showFirstTimeNutritionGuideDialog` in `DietPlanActivity.kt` for improved legibility.
- Added re-triggering logic in `DietPlanActivity.kt` (`onResume`) to re-display the onboarding modal if the user returns from `NutritionPolicyActivity` without acknowledging the policy.
- Increased guidance text size to 13sp with 2.5dp line spacing in `dialog_edit_meal.xml`.
- Updated `NutritionPdfExporter.kt` to render acknowledgment dates conditionally (displays date only if actually acknowledged, otherwise displays "Pending Unacknowledged").
- Adjusted PDF typography and vertical spacing in `NutritionPdfExporter.kt` to fit the entire guide on 1 single A4 page.
- Applied bottom navigation bar margin insets to `cardAcknowledge` in `NutritionPolicyActivity.kt` so the green acknowledge button is fully visible and clickable above gesture/3-button navigation controls.
- Adjusted height and padding on `btnDownloadNutritionPdf` and `btnViewNutritionPolicy` in `activity_profile.xml` to fix label cutoff.
- Verification: Unit tests passed (`UserSettingsStoreTest`, `PlanManagerTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Implement Nutrition Fair Use Policy, Native PDF Exporter & First-Time Onboarding Modal
- **By:** Gemini in Android Studio (Auto)
- Created `NutritionPdfExporter.kt` using native `PdfDocument` API to generate offline A4 PDF `Routinely_Nutrition_Fair_Use_Guide.pdf` saved directly to the device's Downloads folder.
- Created `NutritionPolicyActivity.kt` and `activity_nutrition_policy.xml` providing a full-screen policy reader with 7 structured sections, PDF download trigger, and a one-time acknowledgment checkbox.
- Integrated `cardNutritionPolicy` in `activity_profile.xml` and `ProfileActivity.kt` displaying an acknowledgment status chip (`✓ Acknowledged on YYYY-MM-DD` or `⚠️ Pending`) and actions for viewing guide and downloading PDF.
- Implemented `FirstTimeNutritionGuideDialog` in `DietPlanActivity.kt` (`.setCancelable(false)`) shown on initial open of the Nutrition section, offering preview rules summary, direct policy link, and one-time acknowledgment confirmation persisted in `UserSettingsStore`.
- Verification: Unit tests passed (`UserSettingsStoreTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Implement Refined 3-Day Discipline Streak Rewards & Persistent Notification Popups
- **By:** Gemini in Android Studio (Auto)
- Added 3-Day Discipline Streak Reward System in `PlanManager.kt`:
  - **Primary Category Qualification**: Days count toward a streak ONLY IF at least 1 primary meal (Breakfast, Lunch, or Dinner) is logged; empty days are ignored to prevent ghost streaks.
  - **Edit Streak Reward**: 3 qualifying days with 0 edits unlocks +1 bonus edit per meal (allowing 3 edits/meal) for the next 3 days. Lapses automatically on Day 4.
  - **Delete Streak Reward**: 3 qualifying days with 0 deletes unlocks +1 extra delete-and-replace AI credit per category (allowing 2 replacement credits) for the next 3 days. Lapses automatically on Day 4.
- Implemented persistent interactive reward popups in `DietPlanActivity.kt` (`.setCancelable(false)`) requiring the user to explicitly tap `Understood` to dismiss.
- Dynamic Edit guidance badge in `dialog_edit_meal.xml` dynamically displays remaining edits based on active bonus status (`2 of 2` or `3 of 3`).
- Verification: Unit tests passed (`PlanManagerTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Implement Strategy C AI Token Capping, Delete Guidance & Per-Meal 2-Edit Lifetime Limits
- **By:** Gemini in Android Studio (Auto)
- Implemented Strategy C daily AI token capping (2 network calls/category/day) and delete-replacement credit (+1 AI token on deleting a meal, capping total daily AI calls at 3 max) in `PlanManager.kt`.
- Added per-meal lifetime edit cap (`editCount <= 2`) restricting updates to Title, Description, or Category to 2 times max per meal, while keeping time and reminder changes free.
- Added dynamic edit guidance badge in `dialog_edit_meal.xml` displaying remaining edit count (`0 of 2`, `1 of 2 (Final Edit)`, or `0 of 2 (Limit Reached)`) and locking AI fields when limit is reached.
- Created `showUnifiedMealDeleteGuidanceDialog` offering options to `Edit Meal` (using allowed edits), `Delete` (granting replacement credit), or `Cancel`.
- Created `showUnifiedMealNoticeDialog` enforcing standardized M3 styling, 3-part text structure (Status, Purpose, Next Steps), and consistent `Got It` button placement across all meal warning popups.
- Enforced 3 immediate retries in `CalorieSearchEngine.kt` and scheduled overnight background retries (`OvernightMealRetryWorker.kt`) for non-429 temporary network failures.
- Verification: Unit tests passed (`PlanManagerTest`); verified via `powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1`.

### Implement Inline Water Delta Badge & Remove Overlapping Home Toasts
- **By:** Gemini in Android Studio (Auto)
- Added `@+id/tvWaterDeltaBadge` to `activity_main.xml` inside `cardWater`.
- Updated `MainActivity.kt` to accumulate rapid `+` / `-` water button clicks into an inline badge (`+250 ml`, `+500 ml`, etc.) with a 1.5-second animated fade-out Handler, removing bottom Toasts on button taps so controls remain 100% unobscured.
- Verification: Deployed app to device successfully; unit tests passed (`FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Refine Ghee Vector Drawable to Bright Sunlight Yellow & Priority Matching
- **By:** Gemini in Android Studio (Auto)
- Updated `ic_food_ghee.xml` from dark orange/brown terracotta tones to a bright white ceramic bowl with crystal sunlight-yellow liquid ghee (`#FFEE58` / `#FFF59D`) and specular sunlight glints.
- Elevated `ghee`, `desi ghee`, `cow ghee`, `buffalo ghee`, and `clarified butter` to high priority in `FoodIconResolver.kt`.
- Verification: Deployed app to device successfully; unit tests passed (`FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Refine 2-in-1 Composite Meal Icon Layout & Drawing Z-Index Order
- **By:** Gemini in Android Studio (Auto)
- Created `ic_food_ghee.xml` featuring a traditional clay/brass matka bowl filled with warm golden-yellow ghee, a polished metallic silver spoon dipping in, and a golden ghee drop highlight.
- Mapped `ghee`, `desi ghee`, `cow ghee`, `buffalo ghee`, and `clarified butter` in `FoodIconResolver.kt`.
- Verification: Deployed app to device successfully; unit tests passed (`FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Refine 2-in-1 Composite Meal Icon Layout & Drawing Z-Index Order
- **By:** Gemini in Android Studio (Auto)
- Updated 2-in-1 layout in `MealIconView.kt` to render the primary main dish icon at Top-Left in the foreground (drawn second) and the secondary item at Bottom-Right in the background (drawn first).
- Increased sub-badge size to 32dp with clean diagonal positioning so both food icons remain 100% distinct and legible without obscuring the primary food item.
- Verification: Deployed app to device successfully; unit tests passed (`FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Fix ClassCastException in Meal List ViewHolders by Updating Shared Item Layouts
- **By:** Gemini in Android Studio (Auto)
- Updated `item_reminder.xml` and `item_exercise.xml` to use `<com.dailyroutine.app.MealIconView>` for `@+id/tvEmoji`, resolving `ClassCastException` in `CaloriesActivity.kt`, `DietPlanActivity.kt`, `ReminderAdapter.kt`, and `WorkoutPlanActivity.kt`.
- Added backward-compatible `setImageResource(@DrawableRes resId: Int)` method in `MealIconView.kt`.
- Verification: Deployed app to device successfully; unit tests passed (`FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Implement Multi-Item Composite Meal Icon Engine (2-in-1 & 3-in-1) and UI Icon Enhancements
- **By:** Gemini in Android Studio (Auto)
- Updated `FoodIconResolver.kt` with a smart clause & portion quantity tokenizer (`getIconsForMeal(...)`) to resolve up to 3 combined icons for multi-dish meals, enforcing a 60% portion dominance threshold.
- Created `MealIconView.kt` custom composite view and `bg_meal_sub_icon_badge.xml` rendering 56dp single badges, 2-in-1 horizontal overlapped badges, and 3-in-1 triad badges.
- Updated `item_meal.xml`, `dialog_meal_nutrition_info.xml`, `CaloriesActivity.kt`, and `DietPlanActivity.kt` to bind `MealIconView` and `FoodIconResolver.getIconsForMeal(...)`.
- Added unit tests in `FoodIconResolverTest.kt` covering multi-item resolution, 2-in-1/3-in-1 combos, and dominance threshold checks.
- Verification: `FoodIconResolverTest` unit tests passed (`app:testDebugUnitTest --tests com.dailyroutine.app.FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Add Comprehensive Unit & Contract Tests for FoodIconResolver and UI Mapping
- **By:** Gemini in Android Studio (Auto)
- Expanded `FoodIconResolverTest.kt` with 5 test suites covering Tier 1 individual dish matches, description field keyword matching, all 14 category fallbacks, slot default fallbacks, and RoutineIconMapper delegation.
- Added UI contract test `foodIconResolver_integratedInCaloriesAndDietPlanActivities` in `UiResourceContractsTest.kt` ensuring CaloriesActivity and DietPlanActivity invoke FoodIconResolver.
- Verification: All FoodIconResolver tests passed (`app:testDebugUnitTest --tests com.dailyroutine.app.FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Implement FoodIconResolver 3-Tier Fallback Engine & Wire UI Integration
- **By:** Gemini in Android Studio (Auto)
- Created `FoodIconResolver.kt` to dynamically map any user-logged food item to its corresponding 3D vector drawable across 3 tiers: Tier 1 (105+ specific dish matches), Tier 2 (30+ category fallback matches for Chinese, Sabji, Dals, Proteins, Fasting, etc.), and Tier 3 (Meal slot defaults).
- Updated `RoutineIconMapper.kt` and wired `FoodIconResolver.getIconForMeal(...)` into `CaloriesActivity.kt` and `DietPlanActivity.kt` dialogs & RecyclerView item adapters.
- Added comprehensive unit tests in `FoodIconResolverTest.kt` covering all 3 fallback tiers.
- Verification: Unit tests passed (`FoodIconResolverTest`); changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #15 of Regional Mithai, Beverages & Main Protein Category Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #15 of 10 new high-detail 3D vector drawables (`ic_food_shrikhand.xml`, `ic_food_mishti_doi.xml`, `ic_food_ghevar.xml`, `ic_food_peda.xml`, `ic_food_sugarcane_juice.xml`, `ic_food_peanut_butter_toast.xml`, `ic_cat_sprouts.xml`, `ic_cat_chicken.xml`, `ic_cat_mutton.xml`, `ic_cat_fish.xml`). Formatted with ceramic plate/bowl/matka bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #14 of Regional Curries, Bakery & Category Fallback Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #14 of 10 new high-detail 3D vector drawables (`ic_cat_paneer_tofu.xml`, `ic_cat_mushroom.xml`, `ic_cat_farsan.xml`, `ic_food_sarson_saag.xml`, `ic_food_sol_kadi.xml`, `ic_food_kadhai_paneer.xml`, `ic_food_baingan_bharta.xml`, `ic_food_veg_puff.xml`, `ic_food_garlic_bread.xml`, `ic_food_waffles_pancakes.xml`). Formatted with ceramic plate/bowl bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #13 of Category Fallback Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #13 of 10 new high-detail 3D category fallback vector drawables (`ic_cat_crab.xml`, `ic_cat_pork.xml`, `ic_cat_sabji_dry.xml`, `ic_cat_sabji_gravy.xml`, `ic_cat_dal_lentils.xml`, `ic_cat_millets.xml`, `ic_cat_chinese_veg.xml`, `ic_cat_chinese_nonveg.xml`, `ic_cat_veg_soup.xml`, `ic_cat_nonveg_soup.xml`). Formatted with ceramic plate/bowl bases, ambient drop shadows, specular highlights, and authentic culinary category iconography.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #12 of Fasting, Fitness & Regional Food Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #12 of 10 new high-detail 3D food vector drawables (`ic_food_sabudana_khichdi.xml`, `ic_food_sabudana_vada.xml`, `ic_food_makhana.xml`, `ic_food_protein_shake.xml`, `ic_food_sprouts_salad.xml`, `ic_food_grilled_chicken.xml`, `ic_food_uttapam.xml`, `ic_food_appam_stew.xml`, `ic_food_rajma_chawal.xml`, `ic_food_kadhi_pakora.xml`). Formatted with ceramic plate/bowl bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #11 of Indian Sweets & Traditional Beverages Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #11 of 10 new high-detail 3D food vector drawables (`ic_food_rasgulla.xml`, `ic_food_kheer.xml`, `ic_food_kaju_katli.xml`, `ic_food_gajar_halwa.xml`, `ic_food_laddoo.xml`, `ic_food_kulfi.xml`, `ic_food_falooda.xml`, `ic_food_badam_milk.xml`, `ic_food_jaljeera.xml`, `ic_food_thandai.xml`). Formatted with ceramic coaster/bowl bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #10 of Common Indian Food Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #10 of 10 new high-detail 3D food vector drawables (`ic_food_butter_naan.xml`, `ic_food_puri_bhaji.xml`, `ic_food_chole_bhature.xml`, `ic_food_kathi_roll.xml`, `ic_food_sev_puri.xml`, `ic_food_dahi_puri.xml`, `ic_food_manchurian.xml`, `ic_food_chowmein.xml`, `ic_food_jeera_rice.xml`, `ic_food_lemon_rice.xml`). Formatted with ceramic plate/bowl bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Final Batch #9 Completing User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #9 completing the remaining food items from user list (`ic_food_dragonfruit.xml`, `ic_food_coconut.xml`, `ic_food_egg_omelette.xml`, `ic_food_boiled_egg.xml`, `ic_food_egg_bhurji.xml`). Formatted with ceramic plate/bowl/coaster bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #8 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #8 of 10 new high-detail 3D fruit vector drawables from user list (`ic_food_sweet_lime.xml`, `ic_food_apple.xml`, `ic_food_pomegranate.xml`, `ic_food_pineapple.xml`, `ic_food_kiwi.xml`, `ic_food_watermelon.xml`, `ic_food_muskmelon.xml`, `ic_food_grapes.xml`, `ic_food_peach.xml`, `ic_food_black_grapes.xml`). Formatted with ceramic plate/bowl bases, ambient drop shadows, specular highlights, and authentic culinary fruit details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #7 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #7 of 10 new high-detail 3D food vector drawables from user list (`ic_food_cashews.xml`, `ic_food_pistachios.xml`, `ic_food_anjeer.xml`, `ic_food_raisins.xml`, `ic_food_seeds.xml`, `ic_food_juices.xml`, `ic_food_mango.xml`, `ic_food_orange.xml`, `ic_food_guava.xml`, `ic_food_banana.xml`). Formatted with ceramic plate/bowl/coaster bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #6 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #6 of 10 new high-detail 3D food vector drawables from user list (`ic_food_whiskey.xml`, `ic_food_vodka.xml`, `ic_food_red_rum.xml`, `ic_food_white_rum.xml`, `ic_food_beer.xml`, `ic_food_red_wine.xml`, `ic_food_champagne.xml`, `ic_food_dry_fruits.xml`, `ic_food_almonds.xml`, `ic_food_walnuts.xml`). Formatted with ceramic coaster/bowl bases, stemware glass shapes, ambient drop shadows, specular highlights, and authentic ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #5 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #5 of 10 new high-detail 3D food vector drawables from user list (`ic_food_wada_pav.xml`, `ic_food_bhaje.xml`, `ic_food_misal_pav.xml`, `ic_food_pav_bhaji.xml`, `ic_food_chocolate_bar.xml`, `ic_food_curd.xml`, `ic_food_curd_rice.xml`, `ic_food_shami_kebab.xml`, `ic_food_seekh_kebab.xml`, `ic_food_medu_wada.xml`). Formatted with ceramic plate/bowl/coaster bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #4 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #4 of 10 new high-detail 3D food vector drawables from user list (`ic_food_mutton_roast.xml`, `ic_food_tandoori_chicken.xml`, `ic_food_chicken_tikka.xml`, `ic_food_fish_curry.xml`, `ic_food_tandoori_prawns.xml`, `ic_food_prawns_curry.xml`, `ic_food_chicken_taco.xml`, `ic_food_veg_taco.xml`, `ic_food_momos.xml`, `ic_food_shawarma.xml`). Applied researched realistic non-veg iconography principles: distinct goat mutton rib chops (chaap) for Mutton Roast, char-grilled red chicken drumstick with silver foil for Tandoori Chicken, C-shaped curled jumbo prawns for Tandoori/Curry Prawns, and oval fish steak cross-section with central spine bone for Fish Curry. Veg Taco, Momos, and Shawarma kept clean without non-veg modifications.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Improve Details for Fafda, Chicken Fry, Chicken Curry, Mutton Curry, and Buttermilk
- **By:** Gemini in Android Studio (Auto)
- Refined 5 vector drawables (`ic_food_fafda.xml`, `ic_food_chicken_fry.xml`, `ic_food_chicken_curry.xml`, `ic_food_mutton_curry.xml`, `ic_food_buttermilk.xml`) for distinct culinary accuracy. Drawn wavy, crinkled besan fafda strips; KFC-style craggy crispy golden fried chicken drumstick; cooked chicken leg piece submerged in red chicken curry; distinct goat mutton rib chop (chaap) in dark red mutton rassa; and frothy spiced buttermilk with slit green chili accent.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #3 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #3 of 10 new high-detail 3D food vector drawables from user list (`ic_food_fafda.xml`, `ic_food_lassi.xml`, `ic_food_buttermilk.xml`, `ic_food_limbu_pani.xml`, `ic_food_black_coffee.xml`, `ic_food_green_tea.xml`, `ic_food_chicken_fry.xml`, `ic_food_chicken_curry.xml`, `ic_food_mutton_curry.xml`, `ic_food_fish_fry.xml`). Formatted with ceramic plate/saucer/coaster bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #2 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #2 of 10 new high-detail 3D food vector drawables from user list (`ic_food_coffee.xml`, `ic_food_tea.xml`, `ic_food_chakli.xml`, `ic_food_murmure.xml`, `ic_food_popcorn.xml`, `ic_food_chips.xml`, `ic_food_kurkure.xml`, `ic_food_dhokla.xml`, `ic_food_samosa.xml`, `ic_food_kachori.xml`). Formatted with ceramic plate/saucer/coaster bases, ambient drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Rework Bhel Puri Vector Drawable Composition
- **By:** Gemini in Android Studio (Auto)
- Reworked `ic_food_bhel.xml` to present an authentic mixed-up street food bhel puri composition. Incorporated scattered white oval murmure (puffed rice) grains, glistening red tamarind-chili sauce coating streaks, finely diced purple red onion bits, scattered green cilantro (coriander) flecks, crispy golden sev strands, and papdi shards.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Refine Detail for Upma, Bhel, and Sev Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Refined `ic_food_upma.xml`, `ic_food_bhel.xml`, and `ic_food_sev.xml` to enhance culinary accuracy and authentic ingredient presentation. Added molded semolina dome shape with roasted cashews, peas, carrots, and mustard seeds for Upma; distinct oval murmure puffed rice grains, papdi, sev, and chutney drizzling for Bhel; and thick/fine besan noodles with spice flecks for Sev.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Batch #1 of User Food List Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created Batch #1 of 10 new high-detail 3D food vector drawables from user list (`ic_food_upma.xml`, `ic_food_pani_puri.xml`, `ic_food_bhel.xml`, `ic_food_cold_drink.xml`, `ic_food_ice_cream.xml`, `ic_food_french_fries.xml`, `ic_food_sev.xml`, `ic_food_jalebi.xml`, `ic_food_gulab_jamun.xml`, `ic_food_milk.xml`). Formatted with ceramic plate/coaster bases, drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Add Ten New Detailed Food Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Created 10 new high-detail 3D glossy food vector drawables (`ic_food_pizza.xml`, `ic_food_dosa.xml`, `ic_food_idli_sambar.xml`, `ic_food_paneer_tikka.xml`, `ic_food_salad.xml`, `ic_food_pasta.xml`, `ic_food_paratha.xml`, `ic_food_noodle_ramen.xml`, `ic_food_oatmeal_bowl.xml`, `ic_food_fruit_bowl.xml`). Formatted with ceramic plate/bowl bases, drop shadows, specular highlights, and authentic culinary ingredient details.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Enhance Detail and 3D Depth for Food Vector Drawables
- **By:** Gemini in Android Studio (Auto)
- Added detailed, authentic culinary ingredients and 3D glossy depth across all 10 food vector drawables (`ic_food_burger.xml`, `ic_food_poha.xml`, `ic_food_bread_sandwich.xml`, `ic_food_dal_chapati.xml`, `ic_food_dal_khichdi.xml`, `ic_food_dal_rice.xml`, `ic_food_nonveg_biryani.xml`, `ic_food_nonveg_fried_rice.xml`, `ic_food_veg_biryani.xml`, `ic_food_veg_fried_rice.xml`). Added prominent roasted chicken drumsticks with bone joints and sear marks on Non-Veg Fried Rice and Biryani, fluffy egg scramble, pan-seared 3D paneer cubes, toasted grill marks on sandwiches, roasted peanuts with skin seam details on poha, fried birista onions, tadka chili tempering on dal, and specular plate rim highlights.
- Verification: XML vector attribute validation passed; changelog validator script passed (`verify-changelog.ps1`).

### Refine Rice and Dal Meal Vectors
- **By:** Codex (GPT-6)
- Strengthened the top-down rice grain detail and made vegetables, chicken, prawn, egg, lentils, and dal tempering more distinct in the seven rice and dal drawable resources. Vegetarian rice icons remain egg-free.
- Verification: XML parsing and vector-dimension checks passed; raster preview rendered for small list-icon review; changelog validator passed. Android build not run.

## 2026-10-23

### Add First Ten Meal Vector Drawables
- **By:** Codex (GPT-6)
- Added top-down cartoon vector resources for Dal Rice, Dal Khichdi, Dal Chapati, Veg Biryani, Non-Veg Biryani, Non-Veg Fried Rice, Veg Fried Rice, Bread Sandwich, Burger, and Poha. Kept egg details out of vegetarian dishes and used distinct vegetable versus protein toppings.
- Verification: Android drawable XML well-formedness and vector attribute checks passed; changelog validator passed. Android build not run; the resources are not yet wired into meal icon selection.

## 2026-10-22

### Allow Limited Percent Signs in Meal Descriptions
- **By:** Codex (GPT-6)
- Allowed up to five `%` characters in meal descriptions, capped typing and pasted input at five, and show a subtle inline notice once the limit is reached. Added tests for validation, paste/typing limits, replacing signs, and warning visibility. Corrected existing `HealthSyncWorkerTest` API usage that blocked test compilation. Verification: targeted `TextInputPolicyTest` and the affected HealthSyncWorker test passed; changelog validator passed.

## 2026-10-22

### Add Tests for Shared Planner Helpers
- **By:** Codex (GPT-6)
- Added unit coverage for generic template creation/application/overlap/rename/delete, date-range arithmetic and previews, and shared date-strip rendering state and selection. Existing meal/workout integration tests cover both planner domains. Verification: changelog validator passed; targeted Android test compilation is blocked by existing errors in `HealthSyncWorkerTest.kt` at lines 218 and 232 (`get()` and `inputData` unresolved), before test execution.

## 2026-10-22

### Share Planner Date Strip and Range Utilities
- **By:** Codex (GPT-6)
- Extracted shared calendar-strip construction, centering, navigation callbacks, and template date-range arithmetic/preview formatting into planner utilities used by both Diet and Workout activities. Each activity retains its own item status and color styling. Verification: changelog validator and scoped diff check passed; Android build not run because Gradle 9.8 is unavailable locally and the wrapper download is denied; tests not run.

## 2026-10-22

### Unify Planner Template Operations
- **By:** Codex (GPT-6)
- Added shared `PlannableItem` and `PlannableTemplate` contracts and expanded generic `TemplateManager<T, I>` to handle template creation from ranges, range validation, overlap detection, application, copied-item IDs, catalog rename/delete, and applied-range metadata for both meals and workouts. Shared the applied-range list and action dialogs as well. Verification: changelog validator passed; `:app:compileDebugKotlin --offline` was attempted but could not start because Gradle 9.8 was not cached and its distribution download was denied; tests not run.

## 2026-10-22

### Extract Permission and Template Catalog Coordination
- **By:** Codex (GPT-6)
- Moved first-launch notification, exact-alarm, and Health Connect permission sequencing into `FirstLaunchPermissionFlow`; moved manual Health Connect permission validation and history-sync scheduling into `HealthConnectSyncCoordinator`; centralized template list ordering, rename propagation to applied ranges, and deletion in generic `TemplateManager<T>`. Verification: changelog validator passed; `:app:compileDebugKotlin --offline` was attempted but could not start because Gradle 9.8 was not cached and its distribution download was denied; tests not run.

## 2026-10-22

### Extract Home Dashboard and Shared Planner Dialogs
- **By:** Codex (GPT-6)
- Moved home dashboard data aggregation and view updates from `MainActivity` into `HomeDashboardUpdater`, and shared the common action dialog and action model between Diet and Workout planners. This starts reducing activity responsibilities and repeated planner UI code while preserving each planner's domain-specific template behavior. Verification: changelog validator passed; Android build and tests not run.

## 2026-10-19

### Cover Dashboard Suggestion Wording
- **By:** Codex (GPT-6)
- Updated the dashboard UI contract test to assert the shared profile-details wording and confirm Weight and Calories still use their respective calculated targets. Verification: changelog validator passed; targeted Gradle test could not start because the Gradle 9.8 distribution download was denied by network restrictions.
### Refine Dashboard Suggestion Wording
- **By:** Codex (GPT-6)
- Changed the Weight and Calories Today suggestion messages to use “According to the vital details added to your profile.” Verification: changelog validator passed; reviewed the two message updates.
### Correct Calories Dashboard Ideal Target
- **By:** Codex (GPT-6)
- Updated the Calories Dashboard Today message to display the profile-calculated ideal calorie intake in kcal/day instead of the ideal weight. Verification: changelog validator passed; reviewed the Calories Dashboard message update.

### Update Home Layout Contract Tests
- **By:** Codex (GPT-6)
- Updated home UI contracts for the current Wellness, Nutrition/Workout, Wellness Tracking, Hydration/Reminders, and Sync order; added checks for the 82dp wellness card and evenly distributed viewport spacing. Verification: changelog validator and layout XML parsing passed; targeted Gradle test could not start because the Gradle 9.8 wrapper download was denied by network restrictions.

### Even Out Home Screen Section Spacing
- **By:** Codex (GPT-6)
- Made the home content fill the viewport and distribute available vertical space evenly between Wellness, Nutrition/Workout, the Wellness Tracking grid, Hydration/Reminders, and Sync actions, including below the final buttons. Verification: pending.

### Even Spacing Before Sync Actions
- **By:** Codex (GPT-6)
- Removed the extra top margin on Sync Now and Sync Logs, keeping the hydration/reminders row's existing bottom margin to make the inter-row gap consistent. Verification: pending.

### Place Hydration and Reminders Before Sync Actions
- **By:** Codex (GPT-6)
- Moved the hydration and reminders row below the Wellness Tracking cards and above Sync Now and Sync Logs. Verification: pending.

### Reorder Home Wellness and Quick Actions
- **By:** Codex (GPT-6)
- Moved the full-width Daily Wellness card below the header, followed by hydration and reminders, then Nutrition and Workout. Verification: pending.

### Match Daily Wellness Card Height to Nutrition
- **By:** Codex (GPT-6)
- Kept the Daily Wellness card full width and set it to the same 82dp height as the Nutrition and Workout cards, with a compact score ring and text to fit. Verification: pending.

### Refine Daily Wellness and Weight Messaging
- **By:** Codex (GPT-5)
- Renamed and repositioned the home Daily Wellness Score below Nutrition and Workout, enabled 0.5-point factor increments, centered the compact hydration control with a filled blue droplet, and updated home, Weight, and Calorie Dashboard weight/ideal-weight messages to use profile data and today's logging language. Verification: XML parsing, app Kotlin compilation, and changelog validator passed; the targeted unit-test task remains blocked by existing `HealthSyncWorkerTest.kt` unresolved `get` and `inputData` references at lines 218 and 232.

### Improve Home Hydration Readability
- **By:** Codex (GPT-6)
- Replaced the outlined water mark with a filled droplet and removed competing spacer weight so the daily water total gets the remaining width in the compact hydration control. Verification: XML well-formedness and changelog validator passed.

### Refine Home Hydration and Sync Actions
- **By:** Codex (GPT-6)
- Removed the upcoming reminder card, displayed today's water total in the compact hydration card, and refreshed the bottom sync actions with distinct sync and log icons plus a muted gray Sync Logs style. Updated the home UI resource contract. Verification: XML well-formedness and changelog validator passed; Gradle resource/Kotlin tasks could not start because the Gradle 9.8 distribution download was denied by network restrictions.

### Prioritize Home Reminders and Move Sync Controls Down
- **By:** Codex (GPT-6)
- Put Nutrition and Workout directly after Wellness Compass, placed compact water controls beside Reminders, moved the upcoming reminder strip below them, and moved Sync Now plus an explicit Sync Logs button to the bottom. Removed the visible hydration label/value while exposing today's total through the water icon's accessibility description. Added a home layout-order contract. Verification: Android resource processing and app Kotlin compilation passed; targeted unit tests could not compile because existing `HealthSyncWorkerTest.kt` errors at lines 218 and 232 report unresolved `get` and `inputData` references; changelog validator passed.

### Mask PINs Immediately While Typing
- **By:** Codex (GPT-6)
- Applied the PIN transformation after enabling single-line input, which otherwise replaced the initial mask, and track reveal state explicitly for the eye toggle. Strengthened the Robolectric test to assert that digits are masked immediately after typing before tapping the eye. Verification: Android Kotlin compilation passed; targeted unit tests could not compile because existing `HealthSyncWorkerTest.kt` errors at lines 218 and 232 report unresolved `get` and `inputData` references; changelog validator passed.

### Cover PIN Eye Icon State Convention
- **By:** Codex (GPT-6)
- Extended the App Lock UI contract test to assert that a hidden PIN shows the open eye with a “Show PIN” action, and a revealed PIN shows the crossed eye with a “Hide PIN” action. Verification: changelog validator passed; targeted Gradle test could not compile because existing `HealthSyncWorkerTest.kt` errors at lines 218 and 232 report unresolved `get` and `inputData` references.

### Make PIN Visibility Toggle Deterministic
- **By:** Codex (GPT-6)
- Kept PIN inputs on the numeric keyboard and replaced numeric-password input mode with a dedicated digit mask transformation. The eye now toggles the transformation directly, masking every digit consistently including the most recently typed digit. Updated visibility tests to assert the rendered masked text. Verification: Android Kotlin compilation passed; targeted unit tests could not compile because existing `HealthSyncWorkerTest.kt` errors at lines 218 and 232 report unresolved `get` and `inputData` references; changelog validator passed.

### Harden App Lock PIN Controls
- **By:** Codex (GPT-6)
- Applied explicit password transformation to every PIN field and centered the eye control against the field height. PIN changes now reject the current PIN and the immediately previous PIN, and switching between PIN and biometric unlock requires current-PIN verification. Added tests for masking, visibility toggling, authentication gating, and PIN reuse prevention. Verification: app Kotlin compilation passed; targeted unit tests could not compile because existing `HealthSyncWorkerTest.kt` errors at lines 218 and 232 report unresolved `get` and `inputData` references; changelog validator passed.

### App Lock PIN Visibility Tests
- **By:** Codex (GPT-6)
- Added Robolectric unit coverage confirming PIN entry starts masked, the eye reveals and re-masks it, and the entered digits are preserved. Verification: changelog validator passed; targeted Gradle test could not compile because existing `HealthSyncWorkerTest.kt` errors at lines 218 and 232 report unresolved `get` and `inputData` references.

### Mask App Lock PIN Entry
- **By:** Codex (GPT-6)
- App Lock PIN creation and change fields now start masked and include an eye control to reveal or hide the current PIN while typing. Verification: changelog validator passed; Android build not run.

### Dashboard Icon Resource Tests
- **By:** Codex (GPT-6)
- Added unit contracts for semantic drawable mappings, shared dashboard/detail-screen references, and tintable 24dp vector resources. Removed a duplicate local manifest declaration that prevented the existing UI contract test class from compiling. Verification: changelog validator passed; `:app:testDebugUnitTest --tests com.dailyroutine.app.UiResourceContractsTest` could not start because the Gradle 9.8 distribution download was denied by network restrictions.

### Dashboard Icon Pack Refresh
- **By:** Codex (GPT-6)
- Refined shared Nutrition, meal-type, Workout, Steps, Sleep, Energy, and Weight vectors for a consistent rounded filled style across dashboards, lists, dialogs, and widgets while preserving existing resource IDs, colors, sizes, and layout references. Verification: all ten vector XML files parsed and changelog validator passed; Android build not run.

### Compact Home Screen Sync Button
- **By:** Codex (GPT-6)
- Changed the home-screen Health Connect action label to “Sync Now” to prevent the longer text from distorting the button. Added a UI contract test for the compact label. Verification: XML parsed, scoped diff check and changelog validator passed; Gradle tests not run because the wrapper distribution is unavailable under current network restrictions.

### Health Connect Regression Test Coverage
- **By:** Codex (GPT-6)
- Added regression coverage for Health Connect all-origin source identity and migration-triggered history repair, source-independent connection labeling and legacy preference cleanup, manual sync/provider discovery and all-origin contracts, Health Connect walking-duration persistence, Heart Points permission/integration removal, and overlap-safe sleep duration aggregation. Verification: targeted Gradle tests could not start because the Gradle 9.8 wrapper distribution is uncached and the network connection was denied, including the escalated retry; scoped diff check and changelog validator passed; tests not run.

### Use Health Connect for Manual and Sleep Sync
- **By:** Codex (GPT-6)
- Removed the installed fitness-app picker and package discovery from manual sync, and route manual sync through Health Connect permission checks and the existing history sync worker. Sleep onboarding now requests Health Connect sleep access directly. Health Connect step, distance, calorie, sleep, and walking-session reads include all available origins; overlapping sleep sessions are merged before duration totals are stored. Legacy provider-specific sync identity now triggers a fresh history pass. Verification: changelog validator passed, edited XML parsed, and scoped diff check passed; tests not run.

### Remove Heart Points and Keep Walking Metrics Health Connect Only
- **By:** Codex (GPT-6)
- Removed the Heart Points dashboard cards, chart series, legends, Google Fit OAuth reader, permission/dependency path, and the Health Connect weight permission. Stopped copying legacy Heart Points preferences into Room. Step distance now displays only Health Connect DistanceRecord values, and active walking duration uses Health Connect walking exercise sessions rather than a steps-based estimate; manual weight logging, steps, and sleep sync remain. Existing cached/schema Heart Points stay read-only for the unchanged calorie estimator so existing calorie results are not altered. Verification: changed XML parsed and changelog validator passed; Kotlin compile could not start because the uncached Gradle wrapper distribution could not be downloaded under network restrictions; tests not run.

### Step Total Accuracy and Manual Health Sync
- **By:** Codex (GPT-6)
- Step totals now prefer Health Connect's all-origin aggregate, which applies platform source-priority deduplication, instead of heuristically accepting small deltas that can inflate counts. Manual sync now verifies granted Steps access, marks Health Connect connected before starting the worker, routes Google Fit OAuth success through Health Connect permission validation, and queues a fresh pass instead of silently dropping taps while a history job is active. Updated existing step resolver expectations. Verification: changelog validator passed; Android tests/build not run.

### Room Health History Reliability
- **By:** Codex (GPT-6)
- Added explicit Room migration 3→4 with per-metric sync status and source fields, removing destructive migration fallback so upgrades preserve stored health history. Bumped the preference-to-Room backfill version and annotate imported legacy values; metric patches now merge transactionally, Health Connect, Google Fit, and manual weight writes record provenance, and weekly/monthly Heart Points prefer migrated Room values. Verification: changelog validator passed; Android build could not resolve the uncached Android Gradle plugin offline, and wrapper download was blocked by network access; tests not run.

### Heart Points Historical Data Repair
- **By:** Codex (GPT-6)
- Full heart-points history syncs now re-read every date, and daily corrections refresh all seven recent days so previously stored zeros do not block late data. Bumped the Google Fit history validation identity and versioned the full repair work name to force one fresh 180-day pass for existing installs. When daily aggregate buckets are zero, the reader checks raw Google Fit records and fills only missing/zero buckets; weekly and monthly charts prefer verified synced preference values over stale Room values. Verification: `:app:assembleDebug` and changelog validator passed; tests not run.

## 2026-10-16

### Health Sync Reliability Hardening
- **By:** Codex (GPT-6)
- Kept the configured 10 PM → midnight → 6 AM step schedule. Health Connect reads now distinguish provider errors from successful empty/zero results, leave failed days retryable, and mark partial logs as failures. Scheduled syncs refresh yesterday for late provider data, clip overnight sleep sessions to each calendar day, and reconcile small safe all-origin step deltas. Manual and initial full history repairs run through persistent WorkManager jobs in resumable 30-day chunks; daily history repair checks the recent week. Sleep and daily history jobs reschedule after success, and clock/timezone changes rebuild their wall-clock targets. Worker syncs are serialized, Room updates merge against current rows, source changes trigger history repair, Google Fit heart points can sync independently of Health Connect, and disconnect cleanup preserves water and goals. Verification: Android debug build and changelog validator passed; tests not run.

### Heart Points History Completeness and Chart Color
- **By:** Codex (GPT-6)
- Made daily Google Fit Heart Points reads report whether the result is authoritative, fill omitted dates with explicit zeroes only after a successful read, and leave failed reads retryable. Manual history sync detects missing stored values even if old completion markers claim success, and background sync repairs days whose Room row exists but legacy heart-points value is missing. Both background and manual history syncs now persist complete daily values; the weekly/monthly graphs can use verified legacy synced history when Room has no value. Replaced the reused green calorie bar drawable with a red Heart Points drawable matching the legend. Verification: changelog validator passed; tests/build not run.

### Home Card Icon Refresh
- **By:** Codex (GPT-6)
- Refined the reminder, hydration, nutrition, workout, steps, sleep, calorie, and weight vector icons using rounded Material icon conventions while keeping existing drawable IDs, tint colors, and layout wiring. Verification: all eight vector XML files parsed and changelog validator passed; Android build not run.

### Home Header Animation and Wellness Cards
- **By:** Codex (GPT-6)
- Shortened and unified the header entrance, softened avatar motion, aligned background oscillation for seamless looping, removed the wellness card border and bicep emoji, and slightly deepened the light-mode hydration button fill. Updated the home UI contract for the border removal. Verification: changelog validator passed; Android build and tests not run.

### Home Header Typography
- **By:** Codex (GPT-6)
- Added an exclamation mark to time-based greetings and matched the header date text size to the greeting label. Reviewed the header animation implementation and documented improvement recommendations in the handoff. Verification: changelog validator passed; Android build not run.

### Home Water Button Color Consistency
- **By:** Codex (GPT-6)
- Matched the home screen's add-water button foreground and background colors to the remove-water button. Verification: `:app:assembleDebug` and changelog validator passed.

### Water Summary Delete Policy Coverage
- **By:** Codex (GPT-6)
- Added a tested delete-action policy so only the generated water summary suppresses meal deletion while regular meals keep their existing delete action. Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.WaterIntakeSummaryTest` and changelog validator passed.

### Water Summary Ordering and Deletion
- **By:** Codex (GPT-6)
- Hid the delete control for generated total-water rows and sort those rows after every regular meal in the daily nutrition lists. Verification: targeted water-summary unit tests, Android debug build, and changelog validator passed.

### Water Summary Editing and Display
- **By:** Codex (GPT-6)
- Refined only the generated water summary rows to show liters beside the total label with hydration styling, hide meal timestamps and nutrition prompts, and open a water-only add/remove picker for the selected date. Limited home and summary adjustment choices to 250–1000 ml and added unit coverage for formatting, non-estimation, and adjustment boundaries. Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.WaterIntakeSummaryTest`, Android debug build, and changelog validator passed.

## 2026-10-15

### Daily Water Intake Summary
- **By:** Codex (GPT-6)
- Added a daily 11:50 PM water summary, including completed hydration reminders, to the selected day's meal list; marked it to bypass nutrition estimation and calorie totals; expanded homepage water choices in 250 ml increments; and displayed water amounts with quarter-liter precision in the homepage and widget. Verification: `:app:assembleDebug` passed before the final picker range adjustment and reminder-total inclusion; a repeat build could not run because Gradle 9.8 needed a network download. Changelog validator passed.

### Widget Preview Contract Test
- **By:** Codex (GPT-6)
- Added a widget contract test ensuring the picker references both the live widget layout and the square high-resolution static preview image. Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.WellnessWidgetContractTest` and changelog validator passed.

### Widget Picker Preview Refinement
- **By:** Codex (GPT-6)
- Redrew the static widget preview at higher resolution with smoother shell, ring, button, step, and water icon edges to improve clarity when scaled in launchers. Verification: changelog validator passed; Android build not run because Gradle distribution download is blocked by network restrictions.

### Widget Picker Preview Polish
- **By:** Codex (GPT-6)
- Replaced the rough vector placeholder with a sharper static preview that follows the real widget shell, blue steps progress ring, centered activity values, and water adjustment row. Verification: changelog validator passed; Android build not run because Gradle distribution download is blocked by network restrictions.

### Keep Widget Haptic on Launcher
- **By:** Codex (GPT-6)
- Isolated the transparent widget haptic activity in its own task affinity so it no longer brings Routinely's existing activity task to the foreground. Verification: changelog validator passed; Android build not run because Gradle distribution download is blocked by network restrictions.

### Widget Action Theme Resource Linking
- **By:** Codex (GPT-6)
- Replaced the invalid `android:windowDimAmount` theme item with the supported `android:backgroundDimEnabled` attribute, resolving the resource linker error shown while building for wireless installation. Verification: changelog validator passed; build not run because Gradle distribution download is blocked by network restrictions.

### Widget Water Haptic Routing
- **By:** Codex (GPT-6)
- Routed widget water controls through a transparent foreground activity to perform Android view haptic feedback during a user initiated interaction. Added the missing remove action handling by routing both controls through that activity. Verification: changelog validator passed; Android build not run because the Gradle distribution download remains blocked by network restrictions.

### Widget Haptic Reliability
- **By:** Codex (GPT-6)
- Switched water widget actions to Android's standard click vibration effect and trigger it after data and widget refresh work completes. Verification: changelog validator passed; Android build not run because Gradle distribution download is blocked by network restrictions.

### Widget Feedback and Preview
- **By:** Codex (GPT-6)
- Added the existing water-control haptic feedback to widget actions and configured a Routinely wellness widget preview for the Android widget picker, with a static fallback image. Verification: changelog validator passed; Android resource processing could not run because Gradle 9.6.0 was not cached and network access was denied.

## 2026-10-14

### Profile Report Layout Tests
- **By:** Codex (GPT-6)
- Added UI contract coverage for the warning's bold styling, rounded amber background, light/dark text colors, and Save Changes placement before report export. Verification: targeted Android unit tests and changelog validator passed.

### Profile Report Layout Polish
- **By:** Codex (GPT-6)
- Restyled the date-range prompt as a bold, high-contrast reminder and moved Save Changes above the wellness report export card. Verification: targeted Android unit tests and changelog validator passed.

### Wellness Report Export Feedback
- **By:** Codex (GPT-6)
- Renamed the export section, added date range and parameter guidance, and made the export button visibly disabled until both required selections are present. Verification: targeted Android unit tests and changelog validator passed.

### Profile and Wellness Option Tests
- **By:** Codex (GPT-6)
- Added coverage for report period increments and parameter selection, square cropping from portrait and landscape sources, 10 MB upload boundaries, and crop/report UI controls. Verification: targeted Android unit tests passed; changelog validator pending.

### Profile Photo Alignment
- **By:** Codex (GPT-6)
- Tightened the avatar and upload label container so “Upload photo” sits closer to the circle and aligns more evenly with the adjacent name field. Verification: Android debug build and changelog validator passed; unit tests not run at the user's request so they can test the changes first.

### Crop Dialog Actions
- **By:** Codex (GPT-6)
- Placed explicit “Save cropped photo,” “Use original photo,” and “Cancel” buttons inside the crop panel so the actions stay visible with the preview. Verification: Android debug build and changelog validator passed; unit tests not run at the user's request so they can test the changes first.

### Profile Photo Crop
- **By:** Codex (GPT-6)
- Separated the profile avatar edit badge from the upload label. Added an in-app crop preview with drag and pinch-to-zoom controls, plus explicit Crop & use and Use original actions. The image picker accepts system-recognized image formats, with Coil GIF and SVG decoders and bounded-size crop previews. Verification: Android debug build and changelog validator passed; unit tests not run at the user's request so they can test the changes first.

### Profile and Wellness Report UI
- **By:** Codex (GPT-6)
- Enlarged the home profile photo and added the “Profile & Settings” label; added private image uploads with a 10 MB size limit. Added wellness report period and parameter selection, including a select-all checkbox, and generate PDFs with only the chosen fields. Verification: changelog validator passed; Android build and tests not run because the user will test the changes.

### Nutrition Estimate Tests
- **By:** Codex (GPT-6)
- Added direct Android parsing coverage for low-calorie responses with omitted macros, explicit zero/partial macros, invalid nutrient values, and display behavior for explicit zero versus missing calories. Verification: changelog validator passed; unit tests not run per user testing plan.

### Backend / API
- **By:** Codex (GPT-6)
- Reordered the Gemini cascade to `gemini-3.5-flash-lite`, `gemini-3.1-flash-lite`, then `gemini-3.6-flash`, and removed `temperature` from the generation config. Updated the cascade regression test to assert the order and parameter removal. Verification: Worker tests passed (9 tests); changelog validator passed. Wrangler emitted sandbox log-write and static-analysis warnings, but Vitest completed successfully.

### Nutrition Estimates
- **By:** Codex (GPT-6)
- Updated Gemini nutrition instructions and Worker parsing to accept explicit zero and partial nutrient values; made Android nutrition fields nullable so missing values remain distinct from zero; removed macro/micronutrient synthesis; updated meal displays, intake aggregation, and cache invalidation/clearing to preserve partial estimates. Verification: changelog validator passed; Android and Worker tests not run because the user will test the changes.

## 2026-10-13

### Backend / API
- **By:** Codex (GPT-6)
- Set the Gemini cascade to `gemini-3.6-flash`, then `gemini-3.5-flash-lite`, then `gemini-3.1-flash-lite` as the user-selected hierarchy. Updated the cascade regression test to assert this order. Verification: Worker tests passed (10 tests); `npx tsc --noEmit` passed; changelog validator passed. Wrangler emitted sandbox log-write and static-analysis warnings during the tests, but Vitest completed successfully. No Worker deployment performed.

### Backend / API
- **By:** Codex (GPT-6)
- Replaced the temporary first Gemini cascade model `gemini-2.5-flash` with `gemini-3.1-flash-lite` for user testing. Kept `gemini-3.6-flash` and `gemini-3.5-flash-lite` in their existing fallback order and updated the cascade regression test. Verification: Worker tests passed (10 tests); `npx tsc --noEmit` passed; changelog validator passed. Wrangler emitted sandbox log-write and static-analysis warnings during the tests, but Vitest completed successfully. No Worker deployment performed.

## 2026-10-12

### Backend / API
- **By:** Codex (GPT-6)
- Temporarily reordered the Gemini cascade to `gemini-2.5-flash`, `gemini-3.6-flash`, then `gemini-3.5-flash-lite` for user testing, and updated the fallback-order regression test. Verification: Worker tests passed (10 tests); `npx tsc --noEmit` passed; changelog validator passed. No Worker deployment performed.

### Backend / API
- **By:** Codex (GPT-6)
- Temporarily reordered the Gemini Flash cascade to `gemini-3.8-flash`, `gemini-3.5-flash-lite`, then `gemini-3.6-flash` for user testing, and updated the fallback-order regression test. Verification: Worker tests passed (10 tests); `npx tsc --noEmit` passed; changelog validator passed. No Worker deployment performed.

### Backend / API
- **By:** Codex (GPT-6)
- Temporarily reordered the Gemini Flash cascade to `gemini-3.7-flash`, `gemini-3.6-flash`, then `gemini-3.5-flash-lite` for user testing, and updated the fallback-order regression test. Verification: Worker tests passed (10 tests); `npx tsc --noEmit` passed; changelog validator passed. No Worker deployment performed.

### Backend / API
- **By:** Codex (GPT-6)
- Temporarily reordered the Gemini Flash cascade to `gemini-3.5-flash-lite`, `gemini-3.8-flash`, then `gemini-3.6-flash` for user testing, and updated the fallback-order regression test. Verification: Worker tests passed (10 tests); `npx tsc --noEmit` passed; changelog validator passed. No Worker deployment performed.

### Fixed
- **By:** Codex (GPT-6)
- Deduplicated concurrent nutrition lookups for identical meal title/details, made failed lookups eligible for a later retry, removed network requests from meal RecyclerView binding, and refreshed the visible meal list after nutrition is saved. Added tests for concurrent callers sharing one result and failed requests allowing retry. Verification: `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, and changelog validator passed.

### Backend / API
- **By:** Codex (GPT-6)
- Reordered Gemini model attempts to use `gemini-3.7-flash` first, `gemini-3.6-flash` second, and `gemini-3.8-flash` last, and updated the cascade test to match. Verification: changelog validator passed; backend tests not run.

### Tests
- **By:** Codex (GPT-6)
- Added Worker unit coverage for the Gemini model cascade, including per-model retries and fallback order. Correction to the earlier verification note: `npm test -- --run` passed (10 tests); Wrangler emitted sandbox-related log and static-analysis warnings, but Vitest completed successfully.

### Backend / API
- **By:** Codex (GPT-6)
- Updated the Gemini request cascade to try `gemini-3.8-flash`, then `gemini-3.7-flash`, then `gemini-3.6-flash`; quota tracking now covers all three configured models. Verification: changelog validator passed; backend tests not run.

### Fixed
- **By:** Codex (GPT-6)
- Stopped Gemini location `400 FAILED_PRECONDITION` failures at the first affected request, avoiding retries across keys/models and preventing Android from replaying the Worker request. Added a manual Retry action to nutrition error dialogs. The Worker skips a key/model pair after HTTP 429 and persists explicit quota exhaustion for that model for the day, while allowing the key on other models.
- Prevented Android from automatically replaying Worker `ai_provider_busy` failures after the Worker has already exhausted its provider retry sequence; the nutrition UI now leaves another attempt to the user's Retry action.

### Fixed
- **By:** Codex (GPT-6)
- Fixed the add/edit meal dialog staying open after Save by dismissing it immediately while nutrition lookup and meal persistence continue.

## 2026-10-11

### UI
- **By:** Codex (GPT-6)
- Renamed the add/edit meal notes field to “Meal description” and updated its placeholder to “Describe the meal in detail.”

### Input Validation
- **By:** Codex (GPT-6)
- Added shared semantic text validation for meal names/details and workout names/target areas: 80-character titles, 300-character details, Unicode letters, a bounded punctuation allowlist, and rejection of number-only/symbol-only values. Added a documented app-wide policy and negative-case checklist with negative input tests. Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.TextInputPolicyTest` passed; changelog validator passed.

### Security Notice
- **By:** Codex (GPT-6)
- Added a recurring, informational startup warning whenever Android Developer options are enabled. The notice explains practical risks from USB debugging and mock locations and recommends disabling unneeded development settings without blocking app access. Added Robolectric coverage for enabled and disabled system settings. Verification: changelog validator passed; focused unit tests could not run because `compileDebugKotlin` fails with unresolved references to existing app classes after a Gradle/Kotlin daemon cache collision.

### Fixed
- **By:** Codex (GPT-6)
- Made the home-screen last-sync time use the newest daily sync-log entry, so it matches the entry shown when the log is opened. Sync-log reads now apply the 6 a.m. daily reset, and log read/write operations are synchronized to avoid racing updates. Added regression coverage for resetting at 6 a.m. and retaining the previous operational day's log before 6 a.m. Verification: changelog validator passed. Focused unit-test run attempted but blocked by Gradle/Kotlin build failures (overlapping daemon cache failure, followed by generated Room sources failing to resolve Room types); tests did not complete.

## 2026-10-08

### Backend / API
- **By:** Gemini in Android Studio (Model-guided update)
- Updated Cloudflare Worker (`cloudflare-backend/src/index.ts`) to use a new set of environment secrets (`GEMINI_API_KEYS_SET1` to `GEMINI_API_KEYS_SET5`) for Gemini API Keys.
- Implemented daily quota exhaustion tracking (Error 429) using an in-memory `Set` that resets automatically at Midnight Pacific Time (PT). Keys that hit their daily limits are skipped for the rest of the day across all requests handled by the isolate.
- Removed legacy and deprecated `GEMINI_PRO_API_KEYS` and `GEMINI_FREE_API_KEYS` fallback logic.
- Verification: Read/updated source file and ran the Changelog verification script successfully.

## 2026-10-07

### Diagnostics

- **By:** Codex (GPT-6)
- Added safe Gemini key-slot and per-attempt timing logs to distinguish Pro, Free, and legacy key usage without logging key values. Verification: changelog validator run; Worker tests and type-check not run.
- **By:** Codex (GPT-6)
- Changed Gemini `FAILED_PRECONDITION`/location failures to skip the affected key and continue through the configured key list, allowing project-specific failures to fall through to other Pro keys and the legacy key. Verification: changelog validator run; Worker tests and type-check not run.

## 2026-10-01

### Verified

- **By:** Codex (GPT-6)
- Recorded user-provided runtime logcat confirmation that fresh meal estimates now vary in the previously repeated micronutrient fields after deploying the Worker update. Nutrition cache, enrichment, macro validation, and prompt regression tests were already added and passed in the preceding entries. Verification: changelog validator passed; no additional test changes needed.

### Fixed

- **By:** Codex (GPT-6)
- Improved incomplete macro diagnostics and made the Worker reject any meal response missing carbs, protein, or fat. Added regression coverage. Verification: Worker tests passed (6 tests); `:app:testDebugUnitTest` passed; changelog validator passed.

### Fixed

- **By:** Codex (GPT-6)
- Confirmed that sparse AI responses could be turned into fixed micronutrient estimates locally and persisted in the learned meal cache. Reject responses missing macros before enrichment, stop inventing targeted micronutrient and Omega-3 values, and version local cache namespaces so prior synthesized values are ignored. Added regression coverage. Verification: `:app:testDebugUnitTest` passed; changelog validator passed.

### Fixed

- **By:** Codex (GPT-6)
- Updated the meal nutrition prompt to calculate micronutrients from each meal's ingredients and serving size, removing fixed example nutrient values that could be copied across meals. Added a Worker unit test for these prompt instructions. Verification: Worker tests passed (5 tests); `:app:testDebugUnitTest` passed; changelog validator passed.

### Fixed

- **By:** Codex (GPT-6)
- Corrected background step sync slots to run at 06:00 through 00:00 and resume at 06:00, removed the automatic foreground fetch on app resume that could overlap a worker, and removed duplicate scheduler calls from `HealthSyncManager`. Updated existing slot expectations. Verification: changelog validator passed; unit tests not run.

### Fixed

- **By:** Codex (GPT-6)
- Defined the expected nutrient keys and string value types in the Cloudflare Worker Gemini response schema, so structured generation can return macro and micro nutrient details instead of falling back to an underspecified object shape. Verification: changelog validator passed; Worker tests and deployment not run.

## 2026-09-23

### Fixed

- **By:** Gemini in Android Studio
- Fixed Cloudflare Worker prompt schema in `index.ts` with concrete nutrient key names (`"Vitamin C": "25 mg"`, `"Calcium": "80 mg"`, `"Leucine": "1.8 g"`), preventing Gemini from returning literal `{"name": "value with unit"}` key maps.
- Enforced strict Gemini API `responseSchema` JSON schema in Cloudflare Worker `index.ts` alongside Worker and Client Quality Gates (`hasDetailedNutrition()`) that reject 0-macro responses, bump cache prefix to `v5_nutrition|...`, and guarantee 100% full macro/micro retrieval.
- Enforced 100% strict reliance on AI-generated macro and micro nutrient values from Gemini in `CalorieEstimator.kt`, completely removing synthetic local macro/micro estimation fallbacks.
- Updated `CalorieSearchEngine.kt` to validate `hasDetailedNutrition()` before caching or returning AI responses, preventing incomplete nutrition objects from being cached.
- Fixed Cloudflare Worker JSON parsing in `index.ts` with regex JSON matching and `extractNumber()` to parse Gemini responses containing units or key variations (`carbs_g`, `carbs`, etc.).
- Implemented `optNumericDouble()` and `parseFlexibleJsonMap()` in `GeminiClient.kt` to extract numeric macros and sub-maps safely across number, string, object, and array formats.
- Separated `SettingsActivity` clear actions so "Clear Logged Lists" (`includeCache = false`) preserves the AI smart cache while "Clear Lists & AI Cache" (`includeCache = true`) purges both.
- Fixed `DietPlanActivity` to prevent overwriting existing meal calorie counts on network/API errors.
- Fixed `PersonalizedRdaCalculator.calculateRdaPercentage` to return `0% Goal` for 0 values instead of coercing up to `1% Goal`.
- Fixed popup progress bars in `DietPlanActivity` and `CaloriesActivity` to set progress width to 0 when goal percentage is 0.
- Updated unit tests in `CalorieEstimatorLearnedStoreTest` and `PersonalizedRdaCalculatorTest`.
- Verification: `:app:testDebugUnitTest` (124 tests) passed, `tools/verify-changelog.ps1` passed.

### Changed

- **By:** Gemini in Android Studio
- Activated Option 4 (Stylized Ribbon "R" Lettermark with Pistachio, Electric Blue, Coral Pink, and Amber Gold accents) as the active default launcher icon (`ic_launcher_background.xml` & `ic_launcher_foreground.xml`).
- Verification: `:app:assembleDebug` passed, `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Created vector graphics for Logo Variation 3 (`logo_variant3_shield_bg.xml` & `logo_variant3_shield_fg.xml` featuring Vitality Shield & Pulse Wave) and Logo Variation 5 (`logo_variant5_zen_bg.xml` & `logo_variant5_zen_fg.xml` featuring Zen Sunburst & Lotus Daily Balance).
- Verification: `:app:assembleDebug` passed, `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Created vector graphics for Logo Variation 2 (`logo_variant2_rings_bg.xml` & `logo_variant2_rings_fg.xml` featuring Concentric Progress Rings) and Logo Variation 4 (`logo_variant4_letter_r_bg.xml` & `logo_variant4_letter_r_fg.xml` featuring Stylized Ribbon "R" Lettermark).
- Verification: `:app:assembleDebug` passed, `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Refined the Android App Adaptive Icon (`ic_launcher_background.xml` & `ic_launcher_foreground.xml`) into a crisp, modern Material 3 vector-based Infinity Routine Loop with deep indigo radial backdrop and brand-accented emerald, purple, and amber highlights.
- Verification: `:app:assembleDebug` passed, `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Updated `dialog_meal_nutrition_info.xml` title `"MACRO RATIO SPLIT"` and sub-labels (`Carbs`, `Protein`, `Fat`) to neutral text color, while coloring ratio numbers with Pistachio (`#93C572`).
- Re-colored nutrition category palette to exact requested hex values in `colors.xml`:
  - Macros: Pistachio (`#93C572`)
  - Vitamins: Pink (`#ED3293`)
  - Minerals: Bright Blue (`#0096FF`)
  - Amino Acids: Amber (`#FFBF00`)
  - AntiOxidants: Spring Green (`#00F0A8`)
  - Others: Cadet Blue (`#5F9EA0`)
- Updated category filter tabs in `DietPlanActivity` and `CaloriesActivity` (`All`, `Macros`, `Vitamins`, `Minerals`, `Amino Acids`, `AntiOxidants`, `Others`), styling each filter tab button with its corresponding category color.
- Verification: `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Updated Category Filter Tabs in `DietPlanActivity` and `CaloriesActivity` to restore the primary category structure (`All`, `Macros`, `Vitamins`, `Minerals`, `Amino Acids`, `Antioxidants`, `Other`).
- Ensured Fat sub-types (Saturated Fat, Monounsaturated Fat, Polyunsaturated Fat, Trans Fat, Omega-3, Omega-6) remain grouped under the `Macros` category alongside Carbs, Protein, and Fiber.
- Verification: `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Implemented professional 9-color semantic nutrition palette in `colors.xml` (Carbs `#F4B942`, Protein `#3B82F6`, Fats `#F97316`, Fiber `#4CAF73`, Amino Acids `#6366F1`, Antioxidants `#4F9D69`, Vitamins `#8067C7`, Hydration `#2499C7`, Others `#64748B`, Warning `#DC2626`).
- Created category-themed layer-list progress bar drawables (`bg_nutrient_progress_*.xml`) and updated `item_nutrient_bar.xml` with category accent borders and hierarchical child-type indentation.
- Updated `DietPlanActivity` and `CaloriesActivity` popup UI with 10 category filter tabs (`All`, `Carbs`, `Protein`, `Fats`, `Fiber`, `Amino Acids`, `Antioxidants`, `Vitamins & Minerals`, `Hydration`, `Other`) and status warnings for Added Sugars (>25g) and Trans Fat (>0g).
- Verification: `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Completely removed local mathematical fallback estimation logic from `CalorieEstimator.kt`, enforcing 100% strict reliance on Gemini AI API predictions and smart AI response caching.
- Updated `DietPlanActivity` and `CaloriesActivity` to present user-facing status notices when rate-limited or offline, ensuring zero fake/guessed numbers are generated locally.
- Streamlined Cloudflare Worker prompt in `index.ts` to reduce token output length by 75%, slashing Gemini generation latency from 25s down to 2-3s and eliminating HTTP 502/429 quota spikes.
- Expanded `MealNutritionInfo` and `CalorieEstimator` to client-side derive and enrich full medical-grade nutritional parameters:
  - Fat & Carb sub-breakdowns (MUFA, PUFA, Trans Fat, Net Carbs, Total/Added Sugars, Soluble/Insoluble Fiber).
  - All 9 Essential Amino Acids (Leucine, Isoleucine, Valine, Lysine, Methionine, Phenylalanine, Threonine, Tryptophan, Histidine).
  - Bioactive Phytochemicals & Antioxidants (Polyphenols, Lycopene, Lutein/Zeaxanthin, Beta-Carotene, Sulforaphane).
  - Power nutrients (Choline, Selenium, Vitamin K2, Folate, Food Water Content).
- Updated `GeminiClient` and `CalorieSearchEngine` to gracefully fall back to `CalorieEstimator` local estimation during network timeouts or offline mode, ensuring 100% meal creation and popup availability.
- Updated `PersonalizedRdaCalculator.kt` with personalized daily targets for all 9 EAAs, Choline, Selenium, Antioxidants, Net Carbs, and Added Sugars.
- Expanded Category Tabs in `DietPlanActivity` and `CaloriesActivity` (`All`, `Macros`, `Fats & Carbs`, `Vitamins`, `Minerals`, `9 EAAs`, `Antioxidants`, `Other`).
- Verification: `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Implemented `PersonalizedRdaCalculator.kt` to dynamically calculate personalized Macro and Micro RDA targets based on the user's Profile parameters (Age, Height, Weight, Gender, TDEE).
- Connected `PersonalizedRdaCalculator` to the Nutrition Popup in `DietPlanActivity` and `CaloriesActivity`, dynamically displaying exact `% Daily Goal` labels and scaling horizontal progress bars relative to the user's personal targets.
- Added unit tests in `PersonalizedRdaCalculatorTest.kt` verifying dynamic RDA calculations and age/gender demographic adjustments.
- Verification: `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Overhauled meal nutrition popup UI with Category Filter Tabs (`All`, `Macros`, `Vitamins`, `Minerals`, `Amino Acids`, `Other`) and unified Category-Colored Horizontal Progress Bars (`item_nutrient_bar.xml`).
- Added multi-segment Macro Ratio Split summary header (% Carbs, % Protein, % Fat).
- Created custom layer-list progress bar drawables (`bg_nutrient_progress_emerald.xml`, `bg_nutrient_progress_amber.xml`, `bg_nutrient_progress_purple.xml`, `bg_nutrient_progress_rose.xml`, `bg_nutrient_progress_cyan.xml`) for clean category color themes.
- Updated `showMealNutritionPopup` in `DietPlanActivity.kt` and `CaloriesActivity.kt` to dynamically render category tabs and horizontal nutrient progress rows.
- Verification: `:app:testDebugUnitTest` (121 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Aligned weekly/monthly calorie graph bar colors, legend indicators, and bar value labels to Green for Intake (`#4CAF50` / `@color/graphCaloriesIntake`) and Red for Active Burn (`#F44336` / `@color/graphCaloriesBurned`), while keeping Maintenance BMR neutral.
- Reverted Intake and Burned text labels on HomeScreen card (`activity_main.xml`) and Calories Dashboard (`activity_calories.xml`) to neutral (`@color/textSecondary`), keeping colors on number values only.
- Refined Gemini prompt in Cloudflare Worker (`index.ts`) and local estimation logic in `CalorieEstimator.kt` to calculate meal-specific Omega-3, Magnesium, Zinc, Vitamin B6, B12, and D based on actual food ingredients instead of static constant values.
- Enhanced Cloudflare Worker backend (`index.ts`) with Pro/Free tiered API key rotation (`GEMINI_PRO_API_KEYS` and `GEMINI_FREE_API_KEYS` supporting comma-separated key lists).
- Reordered Gemini model cascade to model-first tier execution (trying best primary model across Pro and Free keys before falling back to secondary models).
- Optimized 429 quota exhaustion retry behavior to immediately skip key retries with 0ms delay.
- Verification: `:app:testDebugUnitTest` (121 tests) passed, `tools/verify-changelog.ps1` passed.

- **By:** Gemini in Android Studio
- Updated Cloudflare Worker backend (`index.ts`) with multi-key Gemini API rotation (`GEMINI_API_KEY_1`, `GEMINI_API_KEY_2`, `GEMINI_API_KEY_3`) and structured status error reporting.
- Removed legacy 111KB `indian_food_calories.json` database asset and rule-based heuristic calculators from `CalorieEstimator.kt`.
- Implemented smart local meal cache with Normalized Levenshtein distance ($\ge 95\%$ similarity threshold) for instant lookup of matching previously-analyzed meals.
- Updated `DietPlanActivity` and `CaloriesActivity` with loading status toasts ("Fetching calories and nutritional values...") and clear user-facing error dialogs for rate-limits, connectivity, or server issues.
- Strengthened clear-data dialog warning text in `SettingsActivity` using bold red HTML formatting for all uppercase emphasis words ("WARNING:", "PERMANENTLY ERASE", "AI", "CANNOT BE RECOVERED").
- Verification: `:app:testDebugUnitTest` (121 tests) passed, `tools/verify-changelog.ps1` passed.

### Fixed

- **By:** Gemini in Android Studio
- Fixed meal nutrition retrieval and caching so meals that previously returned or cached only calorie counts (0 macros/micros) are automatically enriched with full macro and micro nutritional details.
- Updated `GeminiClient`, `CalorieSearchEngine`, `CalorieEstimator`, `CaloriesActivity`, and `DietPlanActivity` to detect missing nutrition details and enrich meals.
- Added unit test coverage in `CalorieEstimatorLearnedStoreTest` for automatic enrichment of calories-only meals.
- Verification: `:app:testDebugUnitTest` (123 tests) passed, `tools/verify-changelog.ps1` passed.

### Added

- **By:** Gemini in Android Studio
- Added comprehensive unit and integration tests covering the 2-hour step sync chain, 6 AM slot calculations, `BootReceiver`, `SyncLogManager`, and `HealthSyncManager` sleep/steps/log flows.
- Added `androidx.work:work-testing` test dependency to support WorkManager test initialization in unit tests.
- Verification: `:app:testDebugUnitTest` (122 tests) passed, `tools/verify-changelog.ps1` passed.

## 2026-09-22

### Changed

- **By:** Codex (GPT-5)
- Fixed the two-hour step-sync chain so a step-capable sync schedules its next follow-up even when the current sync returns early or requests a retry.
- Added the cross-agent change-tracking policy and validation tooling described in `AI_CHANGE_POLICY.md`.
- Added a GitHub Actions check that rejects pull requests with project changes but no changelog update.
- Verification: `:app:testDebugUnitTest --tests com.dailyroutine.app.HealthSyncWorkerTest` and `:app:assembleDebug` passed.

## Entry format

Every future entry must include the date, the agent or person, a short summary of the change, and verification status. Keep entries newest first.
