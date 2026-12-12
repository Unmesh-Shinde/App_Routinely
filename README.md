# Routinely — Local-First AI Wellness, Nutrition & Routine Companion

**Routinely** is a local-first, privacy-focused Android wellness application (`com.dailyroutine.app`) that brings together **AI-assisted nutrition & workout estimation**, **Health Connect synchronization**, **a customizable 0–10 Holistic Wellness Score**, **smart reminders**, **PDF wellness reports**, **PIN/Biometric App Lock**, and **manual Google Drive app-folder backup**.

User plans, templates, and 180-day health history live on-device in **Room** (`routinely.db`), while a lightweight **Cloudflare Worker** (`cloudflare-backend/`) acts strictly as a stateless, authenticated proxy to Google's Gemini API and enforces fair-use AI quotas via Durable Objects.

---

## Table of Contents

- [Core Features](#-core-features)
  - [1. Dashboard, Onboarding & Visual Design](#1-dashboard-onboarding--visual-design)
  - [2. Holistic Wellness Score (0–10)](#2-holistic-wellness-score-010)
  - [3. AI-Powered Diet & Nutrition Planner](#3-ai-powered-diet--nutrition-planner)
  - [4. Workout Planner & MET Calorie Burn](#4-workout-planner--met-calorie-burn)
  - [5. Health Connect Sync & 180-Day Metric Trackers](#5-health-connect-sync--180-day-metric-trackers)
  - [6. Hydration Tracking & Home Screen Widget](#6-hydration-tracking--home-screen-widget)
  - [7. Smart Reminders & Interactive Notifications](#7-smart-reminders--interactive-notifications)
  - [8. Profile, Body Metrics & PDF Wellness Reports](#8-profile-body-metrics--pdf-wellness-reports)
  - [9. Security, Privacy & Backup](#9-security-privacy--backup)
- [Cloudflare AI Backend Architecture](#-cloudflare-ai-backend-architecture)
- [Tech Stack](#-tech-stack)
- [Project Structure](#-project-structure)
- [Setup & Configuration](#-setup--configuration)
- [Testing & Verification](#-testing--verification)
- [Contribution & Changelog Policy](#-contribution--changelog-policy)

---

## Core Features

### 1. Dashboard, Onboarding & Visual Design
* **Guided Onboarding (`SignupActivity`, `FeatureTourActivity`, `FirstLaunchPermissionFlow`):**
  * Captures the user's name on first launch and presents a 4-slide interactive **Feature Tour** (*Routines & Reminders*, *Workouts & Movement*, *Meals & Hydration*, *Health Connect & Insights*) that can also be revisited anytime from Profile or Settings.
  * Walks users sequentially through runtime permissions: Notifications (`POST_NOTIFICATIONS` on Android 13+), Exact Alarms (`SCHEDULE_EXACT_ALARM` on Android 12+), and Health Connect access, plus an advisory check if Developer Options are enabled (`DeveloperOptionsWarning`).
* **Time-of-Day Animated Dashboard (`MainActivity`, `HomeDashboardUpdater`, `AnimatedHeaderBackgroundDrawable`):**
  * Edge-to-edge Material 3 dashboard with a live animated gradient-and-wave header that adapts to **Morning**, **Afternoon**, **Evening**, and **Night** palettes across both Light and Dark themes.
  * Displays today's Habit Score, Step progress, Sleep duration, Energy Balance (`Intake` vs `Burned`), Weight, Water intake with haptic `+0.25 L` / `-0.25 L` controls (`HapticHelper`), and a live Health Connect sync indicator with a daily **Sync Logs** viewer (`SyncLogManager`, keeping the latest 50 entries and resetting daily after 6:00 AM).
* **Theme Support (`UserSettingsStore`):** Switch between **System Default**, **Light**, and **Dark** modes.

---

### 2. Holistic Wellness Score (0–10)
* **Dynamic Habit Scoring (`WellnessScoreManager`):**
  * Computes a daily 0–10 score across four weighted pillars:
    1. **Sleep** (progress toward an 8.0-hour daily target)
    2. **Workouts** (completed vs. planned exercises)
    3. **Nutrition** (completed vs. planned meals)
    4. **Steps** (progress toward the user's daily step goal, defaulting to `10,000`)
  * Automatically normalizes across only the factors that have tracked data on a given day, so untracked categories do not unfairly penalize the score.
* **Custom Weights & Trends (`WellnessScoreActivity`):**
  * Default weights are **Sleep 35%**, **Workout 25%**, **Nutrition 25%**, **Steps 15%** (`UserPreferencesStore`).
  * Users can rebalance the sliders (total weight constrained to `10.0`) with a live `WeightMixRingView` preview, view Weekly and Monthly score charts, and inspect today's per-factor breakdown from the dashboard.

---

### 3. AI-Powered Diet & Nutrition Planner
* **Date-Based Meal Planning (`DietPlanActivity`, `PlannerDateStrip`):**
  * 61-day scrollable date strip (30 days past + today + 30 days forward) plus a calendar date picker.
  * Supports **Breakfast**, **Lunch**, **Dinner**, and **Snack** slots with up to **2 active meals per category per date**.
  * Contextual multi-select deletion, meal reminders, and inline calorie totals linking directly to energy balance details.
* **Comprehensive Micro & Macro Estimation (`GeminiClient`, `MealNutritionInfo`, `PersonalizedRdaCalculator`):**
  * Natural-language meal titles and portion notes are estimated via Gemini into calories (`kcal`), macronutrients (`carbs_g`, `protein_g`, `fat_g`, `fiber_g`), macro percentage ratios, and detailed nutrient maps:
    * **Fat Breakdown** (Saturated, Monounsaturated, Polyunsaturated, Omega-3)
    * **Carb Breakdown** (Net Carbs, Total Sugars)
    * **Vitamins** (9 personalized RDA targets including A, C, D, B12, B6, Folate, Choline, K2)
    * **Minerals** (8 personalized RDA targets including Calcium, Iron, Potassium, Sodium, Zinc, Magnesium, Selenium, Phosphorus)
    * **Essential Amino Acids** (9 targets scaled to protein goal)
    * **Antioxidants & Other Nutrients** (Polyphenols, Lycopene, Lutein & Zeaxanthin, Beta-Carotene, Sulforaphane, Cholesterol, Omega-6, Food Water Content)
  * Nutrient popups include category filter tabs (*All, Macros, Vitamins, Minerals, Amino Acids, Antioxidants, Other*), personalized `% Goal` progress bars derived from the user's age, gender, weight, and ideal calories, and highlights for high **Added Sugars (`> 25 g`)** or **Trans Fat (`> 0 g`)**.
* **Multi-Item Food Icon Resolver (`FoodIconResolver`):**
  * Resolves meal icons using a 3-tier matcher covering **105+ specific dish drawables**, **30+ culinary category drawables**, and meal-slot fallbacks.
  * Splits multi-item descriptions (e.g., `"2 rotis with dal and salad"`) into up to **3 icons** weighted by gram/ml amounts, counts, and prominence modifiers, while keeping predefined Indian/combo dishes (e.g., *Idli Sambar*, *Rajma Chawal*, *Pav Bhaji*) as unified icons.
* **Offline Caching & Fuzzy Lookup (`CalorieSearchEngine`, `CalorieEstimator`):**
  * Checks a local exact cache (`calorie_cache_pref_v7`) and a learned offline store (`learned_meal_nutrition_store`) using normalized Levenshtein similarity (`>= 0.95`, requiring exact detail matches when descriptions are provided) before making a network request, plus in-flight request deduplication (`InFlightRequestRegistry`).
* **Reusable Multi-Day Meal Templates (`TemplateManager`, `PlanManager`):**
  * Save any date range as a named multi-day `MealTemplate`, rename/inspect/delete templates, apply them across future dates with conflict resolution (**Replace existing** vs. **Keep existing**), and jump to or remove applied template ranges.
  * Future template meals (`date > today`) defer AI estimation until their scheduled date arrives.
* **Fair Use Policy, Fixed Quotas & Self-Healing Retries (`NutritionPolicyActivity`, `NutritionPdfExporter`, `NutritionRetryPolicy`, `OvernightMealRetryWorker`):**
  * First-time Diet Plan visitors acknowledge the **Nutrition Fair Use Policy** (viewable anytime in Profile/Settings and exportable to Downloads as `Routinely_Nutrition_Fair_Use_Guide.pdf`).
  * **Manual AI Allowance:** **9 requests per `(date, category)`** — **2** initial additions, **1** replacement estimate, and **6** edits (capped at **2** lifetime AI-field edits per meal; editing meal time or reminder switches is unlimited, and deleting a meal consumes and restores 0 quota).
  * **Automatic Retry Allowance & Queue:** Transient failures are queued into a separate **8 retries per `(date, category)`** budget. `NutritionRetryPolicy` schedules day retries at **30m, 45m, 60m**, then overnight/morning slots at **12:00 AM, 2:00 AM, 6:00 AM, 8:00 AM**, processed sequentially (up to 4 due meals per run) by `OvernightMealRetryWorker` when network is available.
  * Surfaces clear guidance for input-level issues (`ai_payload_too_large`, `ai_content_blocked`).

---

### 4. Workout Planner & MET Calorie Burn
* **7 Exercise Categories (`WorkoutPlanActivity`):**
  * Dynamic forms adapt to **Strength / Bodyweight** (sets, reps, rest), **Strength / Weighted** (+ added kg), **Cardio** (duration, optional distance km, live pace `min/km` & speed `km/h`), **HIIT / Circuit** (rounds, work/rest seconds), **Timed Hold / Isometric**, **Mobility / Stretching / Yoga**, and **Warmup / Cooldown**.
  * Includes **5 effort levels** (*Light 25%*, *Moderate 50%*, *Hard 75%*, *Very Hard 90%*, *Max 100%*) and **18 built-in autocomplete presets** (*Push Ups, Pull Ups, Squats, Running, Cycling, Burpees, Plank, Yoga Flow*, etc.).
* **Hybrid Local + AI MET Calculation (`WellnessEngine`, `WorkoutMetSearchEngine`):**
  * Computes live estimated calorie burn using a local 36+ activity MET lookup table, cardio distance/speed MET overrides, effort scaling, rest-interval METs, and body weight.
  * Unknown or custom exercises are asynchronously enriched via `/v1/ai/workout-met` (cached in `workout_met_cache_pref`, validated in `1.0..15.0` MET) with graceful local fallback.
* **Templates & Reminders:** Save/apply multi-day `WorkoutTemplate` ranges with automatic conflict-shift suggestions (*Start after conflict*), sync per-exercise reminders, and mark workouts done toward the daily Wellness Score.

---

### 5. Health Connect Sync & 180-Day Metric Trackers
* **Health Connect Integration (`HealthConnectManager`, `HealthSyncManager`, `HealthSyncWorker`, `HealthMetricsBackfillManager`):**
  * Reads **Steps**, **Sleep Sessions**, **Active & Total Calories Burned**, **Basal Metabolic Rate**, **Distance**, **Weight**, and **Exercise Sessions** (including `READ_HEALTH_DATA_HISTORY` and `READ_HEALTH_DATA_IN_BACKGROUND`).
  * Runs chunked 30-day historical backfills across a **180-day** retention window, **2-hour step syncs** (at `00:00, 06:00, 08:00, 10:00, 12:00, 14:00, 16:00, 18:00, 20:00, 22:00`), **twice-daily sleep syncs** (`07:00` and `19:00`), and a **daily 7-day correction sync** (`03:00`), serialized via an in-process mutex (`HealthSyncCoordinator`).
  * Persists daily metrics and per-field provenance (`*SyncStatus`, `*Source`) in Room (`DailyHealthMetricEntity`) and prunes records older than 180 days.
  * *Note:* Heart Points are intentionally retired and excluded from Health Connect permissions, ingestion, UI, and calorie formulas.
* **Dedicated Tracker Screens (Today / Weekly / Monthly):**
  * **Steps (`WalkingDataActivity`):** Editable daily step goal, 20k weekly / 140k monthly bar charts, and quick navigation to Distance.
  * **Distance (`DistanceActivity`):** Editable daily km goal, dynamic weekly scaling, steps & walking duration summary.
  * **Sleep (`SleepTrackingActivity`):** In-screen Health Connect onboarding, interval-merged sleep duration, 7h/8h daily and 49h/56h weekly goal overlays, and low-sleep warnings.
  * **Weight (`WeightActivity`):** Manual daily weight entry (synced to Room and profile), ideal weight guidance, weekly and monthly average charts.
  * **Calories & Energy Balance (`CaloriesActivity`, `WellnessEngine`):** Breaks down **Intake**, **Maintenance (Mifflin-St Jeor BMR)**, **Active Burn** (Health Connect active calories, `total - BMR`, or ACSM walking equation + completed workouts), **TEF** (`10%` of intake), and **Net Balance** with ±50 kcal goal color-coding, stacked weekly/monthly bars, and **Adaptive Calorie Insights** based on 21-day weight trends (`>= 10` logged weight points).

---

### 6. Hydration Tracking & Home Screen Widget
* **Hydration Tracking (`WaterIntakeSummary`, `WaterIntakeSummaryWorker`):**
  * Adjust water intake directly on the dashboard (`±0.25 L`), via preset adjustment dialogs (`±250, ±500, ±750, ±1000 ml`), or by completing Hydration reminders (automatically adding `0.25 L` per completed reminder).
  * A scheduled daily worker runs at `23:50` to record a non-deletable `"Total water intake"` summary row in the Diet Plan.
* **Interactive Home Screen Widget (`WellnessWidget`, `WidgetWaterActionActivity`, `wellness_widget_info.xml`):**
  * Resizable `2×2` home screen widget showing today's steps, step-goal progress bar, distance (`km`), and total water intake (`L`), with direct `+` / `-` (`0.25 L`) hydration buttons that deliver haptic feedback and immediately refresh the widget and app dashboard.

---

### 7. Smart Reminders & Interactive Notifications
* **9 Reminder Categories (`Reminder`, `RemindersActivity`, `ReminderManager`):**
  * *Meal Time*, *Exercise*, *Hydration*, *Sleep*, *Meditation*, *Daily To Do's*, *Weekend Tasks*, *Monthly Tasks*, and *Custom*.
* **Scheduling & Reliability (`ReminderReceiver`, `ReminderActionReceiver`, `BootReceiver`, `ReminderToneHelper`):**
  * Supports fixed-time (daily, custom weekdays, or monthly day-of-month) and interval-based schedules using exact alarms (`setExactAndAllowWhileIdle` with safe fallback).
  * Automatically restores alarms after device reboot, time changes, timezone shifts, or date changes (`BootReceiver`).
  * Supports preloaded system notification tones or custom device audio files validated to **≤ 6 seconds** (`MediaMetadataRetriever`).
  * Notifications include direct **Done** (updates daily habit progress) and **Snooze 10m** action buttons.

---

### 8. Profile, Body Metrics & PDF Wellness Reports
* **Profile & Health Calculators (`ProfileActivity`, `ProfileHealthMetricsCalculator`):**
  * Manages Name, Age (`15–75`), Height (`ft/in` converted to `cm`), Weight (`kg`), Gender (*Male / Female / Other*), and Weight Goal (*Maintain / Lose / Gain Weight*).
  * Calculates **BMI & category**, **BMR** (Mifflin-St Jeor), **Ideal Weight**, and **Ideal Daily Calories** (`roundToNearest50(BMR × 1.375)`).
* **Avatars & Custom Photos (`AvatarHelper`, `AvatarSelectionActivity`, `AvatarCropView`):**
  * Choose from **16 built-in avatars** or upload and crop a custom photo (up to **10 MB**, stored atomically in app-private storage, rendered via Coil with SVG/GIF support).
* **Configurable PDF Wellness Reports (`WellnessReportManager`, `WellnessReportOptions`):**
  * Generate and share multi-page A4 PDF reports covering **15 to 180 days** (in 15-day increments) with selectable daily columns (Steps, Intake, Burned, Net, Sleep, Weight, BMI, Notes), summary totals/averages, and profile metrics via `FileProvider`.

---

### 9. Security, Privacy & Backup
* **App Lock (`AppLockCoordinator`, `AppLockActivity`, `UserSettingsStore`):**
  * Locks the app immediately on exit or after **10**, **30**, or **60 minutes** in the background.
  * Supports **BiometricPrompt** (fingerprint/face) or a **6-digit PIN** hashed with **`PBKDF2WithHmacSHA256`** (`180,000` iterations, 256-bit key, 32-byte `SecureRandom` salt, constant-time verification, optional hint, and checks blocking obvious/reused PINs).
* **Private Google Drive Backup & Restore (`GoogleDriveBackupManager`, `SettingsActivity`):**
  * User-triggered backup and restore via Google Sign-In/Authorization (`https://www.googleapis.com/auth/drive.appdata`).
  * Uploads a gzip-compressed v2 JSON archive (`routinely-backup-*.json.gz`) to the app's hidden private Drive `appDataFolder`, containing preferences, Room 180-day health metrics, and Room meal/workout plans & templates.
  * Android Auto Backup (`backup_rules.xml`) and device-to-device transfer (`data_extraction_rules.xml`) explicitly exclude `routinely.db` and all sensitive preference files.
* **Selective Data Clearing & Input Validation (`SettingsActivity`, `TextInputPolicy`):**
  * Independently clear Nutrition, Workouts, Health Logs, or Reminders—either preserving AI caches or erasing caches as well.
  * Semantic text inputs enforce length limits (`80` chars for titles, `300` chars for descriptions), Unicode letter presence, a 5-character `%` cap, and reject control characters and consecutive/unsupported punctuation (see [text-input-validation-policy.md](docs/text-input-validation-policy.md)).

---

## Cloudflare AI Backend Architecture

The `cloudflare-backend/` service (`src/index.ts`) protects Gemini API keys and enforces authoritative AI quotas without storing user meal or workout plans:

* **Endpoints:**
  * `GET /health` — Service health check
  * `POST /v1/ai/meal-calories` — Structured JSON nutrition estimation (calories, macros, vitamins, minerals, amino acids, antioxidants, breakdowns)
  * `POST /v1/ai/workout-met` — Base MET estimation (`1.0–15.0`)
* **Request Authentication:** Verifies both a **Firebase Auth ID token** (`Authorization: Bearer <token>`) and a **Firebase App Check token** (`X-Firebase-AppCheck`) using Google JWKS (`RS256`).
* **Model Cascade & Key Rotation:** Rotates across configured key sets (`GEMINI_API_KEYS_SET1..5`) and cascades through `gemini-3.5-flash-lite` → `gemini-3.1-flash-lite` → `gemini-3.6-flash` with structured schema + compatibility fallback and per-day key/model exhaustion tracking.
* **Durable Object Quotas (`NutritionBudgetDurableObject`):** SQLite-backed transactional counters enforce the daily provider ceiling (`GEMINI_MAX_UPSTREAM_ATTEMPTS_PER_DAY`, default `300`), per-user/category/date manual limits (`9` requests: `2` add, `1` replacement, `6` edits; max `2` per meal ID), and separate automatic retry limits (`8` per category/date), releasing reservations if no upstream Gemini call is dispatched.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Android App** | Kotlin `2.2.10`, Android Gradle Plugin `9.5.3`, `minSdk 26`, `compileSdk` / `targetSdk 37` |
| **UI & Graphics** | Material 3 (`1.11.0`), XML layouts, ConstraintLayout, custom `View` & `Drawable` animations, Coil `2.5.0` (SVG & GIF) |
| **Local Storage** | Room `2.8.4` (`routinely.db` v5: `DailyHealthMetricEntity`, `PlanRecordEntity`), SharedPreferences, Gson `2.10.1` |
| **Background Work** | WorkManager `2.9.0`, `AlarmManager`, `BroadcastReceiver` |
| **Health & Auth** | Health Connect SDK `1.1.0`, Firebase Auth & App Check (Play Integrity / Debug via BoM `34.18.0`), Play Services Auth `21.6.0`, Biometric `1.1.0` |
| **Networking & PDF** | OkHttp `4.12.0`, Android `PdfDocument`, `FileProvider` |
| **Backend** | Cloudflare Workers, Durable Objects (SQLite), TypeScript `^5.5.2`, Wrangler `^4.129.1` |
| **Testing** | JUnit 4, Robolectric `4.16.1`, Room Testing, WorkManager Testing, Mockito-Kotlin, MockWebServer, Cloudflare Vitest `~4.1.0` |

---

## Project Structure

```text
App_Routinely/
├── app/
│   ├── build.gradle                         # Android dependencies & AI_BACKEND_URL BuildConfig
│   ├── google-services.json                 # Firebase client configuration
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml          # Activities, receivers, widget, Health Connect aliases, FileProvider
│       │   ├── java/com/dailyroutine/app/   # 93 Kotlin files (activities, managers, Room, workers, views)
│       │   └── res/                         # Layouts, light/dark colors, themes, 100+ food/category drawables, XML rules
│       └── test/                            # 47 Robolectric & unit test suites
├── cloudflare-backend/
│   ├── src/index.ts                         # Worker routes, Firebase JWT/AppCheck verification, Gemini cascade, DO quotas
│   ├── test/index.spec.ts                   # Vitest unit & Durable Object tests
│   ├── wrangler.jsonc                       # Worker & Durable Object configuration
│   └── package.json
├── docs/
│   ├── text-input-validation-policy.md      # Shared text & numeric validation rules
│   └── Routinely_App_Feature_Guide.html     # Printable HTML feature guide (historical reference)
├── tools/
│   └── verify-changelog.ps1                 # Enforces CHANGELOG.md updates on code/config/doc changes
├── AI_CHANGE_POLICY.md                      # Contributor & AI assistant policy
├── CHANGELOG.md                             # Newest-first repository changelog
└── README.md
```

---

## Setup & Configuration

### 1. Prerequisites
* **Android Studio** supporting AGP `9.5.3` and **Gradle `9.9.1`** (JDK 11+ / toolchain configured).
* Android device or emulator running **API 26 (Android 8.0)** or higher (with **Health Connect** installed/enabled for step, sleep, distance, weight, and calorie sync).
* **Node.js** & **Wrangler** (if deploying or testing `cloudflare-backend/`).

### 2. Configure the AI Backend
The Android app never embeds a Gemini API key. Instead, it authenticates with Firebase Auth + App Check and calls your Cloudflare Worker URL.

1. Deploy or run the Worker from `cloudflare-backend/`:
   ```bash
   cd cloudflare-backend
   npm install
   npx wrangler secret put GEMINI_API_KEYS_SET1
   npm run deploy
   ```
2. Add the deployed HTTPS Worker URL to root `local.properties` (or set the `AI_BACKEND_URL` environment variable):
   ```properties
   AI_BACKEND_URL=https://your-worker.your-subdomain.workers.dev
   ```
   > Never place `GEMINI_API_KEY` inside the Android project or `local.properties`.

### 3. Firebase & Google Drive Setup
* Ensure `app/google-services.json` matches your Firebase project (`FIREBASE_PROJECT_ID`, `FIREBASE_PROJECT_NUMBER`, `FIREBASE_APP_ID` in `cloudflare-backend/wrangler.jsonc`), with **Anonymous Sign-In** and **App Check (Play Integrity / Debug)** enabled.
* For manual Google Drive backups, ensure your Android package name and SHA-1 signing certificate are registered in Google Cloud OAuth with the `drive.appdata` scope.

### 4. Grant Health Connect Permissions
1. Open Routinely and complete onboarding, or tap **Sync Now** on the dashboard.
2. Grant Health Connect read permissions for **Steps**, **Sleep**, **Distance**, **Active/Total Calories**, **BMR**, **Weight**, and **Exercise**.
3. Ensure your fitness source app (e.g., Google Fit, Fitbit, Samsung Health, or Health Connect-compatible tracker) writes data to Health Connect.

---

## Testing & Verification

### Android Unit & Robolectric Tests
```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

### Cloudflare Worker Tests & Typecheck
```powershell
cd cloudflare-backend
npm test
npx tsc --noEmit
```

### Changelog Validation
```powershell
powershell -ExecutionPolicy Bypass -File tools/verify-changelog.ps1
```

---

## Contribution & Changelog Policy

Before modifying this repository, read [AI_CHANGE_POLICY.md](AI_CHANGE_POLICY.md) and [CHANGELOG.md](CHANGELOG.md). Every code, resource, configuration, or documentation change must add a newest-first entry in `CHANGELOG.md` and pass `tools/verify-changelog.ps1` before handoff.
