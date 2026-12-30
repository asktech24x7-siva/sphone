# AGENTS.md — SPhone (Fossify Phone Fork)

## 1. Project Overview
- **Origin:** Fork of [FossifyOrg/Phone](https://github.com/FossifyOrg/Phone)
- **App Name (`app_launcher_name`):** `SPhone` (in `app/src/main/res/values/strings.xml`)
- **Application ID (`APP_ID`):** `in.asktech.android.mycalllog` (in `gradle.properties`)
- **Namespace:** Hardcoded to `org.fossify.phone` in `app/build.gradle.kts` to avoid build issues and keep upstream merges easy.
- **Version:** `VERSION_NAME=4.0`, `VERSION_CODE=8` (in `gradle.properties`)
- **Module structure:** Single-module Android app (`:app`).

## 2. Build & Tooling Configuration
Defined in `app/build.gradle.kts`, `gradle.properties`, and `gradle/libs.versions.toml`:
- **SDKs:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`
- **Toolchain:** AGP `9.5.3`, Kotlin `2.4.20`, Java/JVM target `17`
- **Build features:** `viewBinding = true`, `buildConfig = true` (no Jetpack Compose)
- **Flavors (dimension `"variants"`):** `foss`, `gplay`
- **Build types:**
  - `debug`: adds `applicationIdSuffix = ".debug"` (`in.asktech.android.mycalllog.debug`)
  - `release`: `isMinifyEnabled = true`, `isShrinkResources = true`, ProGuard (`app/proguard-rules.pro`)
- **Signing:** Release signing reads either `keystore.properties` at the repo root (see `keystore.properties_sample`) or environment variables (`SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`, `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`). If neither exists, Gradle logs a warning and produces an **unsigned** release APK.
- **Code quality:**
  - `detekt` (`1.23.8`, config `detekt.yml`, baseline `app/detekt-baseline.xml`)
  - Android Lint (config `lint.xml`, baseline `app/lint-baseline.xml`, `checkReleaseBuilds = false`)
- **Output archive name:** `phone-${VERSION_CODE}` (via `base.archivesName`)

## 3. Key Dependencies
- `org.fossify:commons:7.1.4` — shared Fossify base activities, dialogs, theming, `FossifyApp`, `AboutActivity`, `CustomizationActivity`, `ManageBlockedNumbersActivity`
- `org.fossify:IndicatorFastScroll:c7873f7168` — fast scroll indexing in lists
- `me.grantland:autofittextview:0.2.1` — auto-sizing text views
- `org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0` — serialization
- `org.greenrobot:eventbus:3.3.1` — event bus (`models/Events.kt`)
- `com.googlecode.libphonenumber:libphonenumber:9.0.40` & `geocoder:3.40` — phone number formatting/geocoding

## 4. Source Architecture (`app/src/main/kotlin/org/fossify/phone/`)
An empty package directory `in/asktech/android/mycalllog/` also exists under `app/src/main/kotlin/`, while all active code lives under `org.fossify.phone`:

- **`activities/`**
  - `SplashActivity.kt` — entry point extending `BaseSplashActivity`; launches `MainActivity`
  - `MainActivity.kt` — main tabbed UI (Recents, Contacts, Favorites), permissions, default dialer prompt
  - `CallActivity.kt` — ongoing/incoming/outgoing call UI (`singleTask`, `showOnLockScreen="true"`)
  - `DialpadActivity.kt` — dialpad screen handling `ACTION_DIAL` and `tel:` intents
  - `DialerActivity.kt` — transparent handler for `ACTION_CALL` (`tel:` intents)
  - `ConferenceActivity.kt` — conference call participant management
  - `ManageSpeedDialActivity.kt` — speed dial slot configuration
  - `SettingsActivity.kt` — app settings (including links to Fossify Commons activities)
  - `SimpleActivity.kt` — base activity providing launcher icon IDs, app name, and repository name (`"Phone"`)
- **`fragments/`**
  - `MyViewPagerFragment.kt` — base fragment for main tabs
  - `RecentsFragment.kt`, `ContactsFragment.kt`, `FavoritesFragment.kt`
- **`adapters/`**
  - `ViewPagerAdapter.kt`, `RecentCallsAdapter.kt`, `ContactsAdapter.kt`, `ConferenceCallsAdapter.kt`, `SpeedDialAdapter.kt`, `FilterContactSourcesAdapter.kt`
- **`dialogs/`**
  - `SelectSIMDialog.kt`, `ChangeSortingDialog.kt`, `SelectContactDialog.kt`, `ShowGroupedCallsDialog.kt`, `ExportCallHistoryDialog.kt`, `ManageVisibleTabsDialog.kt`, `FilterContactSourcesDialog.kt`, `DynamicBottomSheetChooserDialog.kt`
- **`services/`**
  - `CallService.kt` — `InCallService` (`BIND_INCALL_SERVICE`)
  - `SimpleCallScreeningService.kt` — `CallScreeningService` (`BIND_SCREENING_SERVICE`)
- **`receivers/`**
  - `CallActionReceiver.kt` — handles call notification actions
- **`helpers/`**
  - `CallManager.kt`, `CallNotificationManager.kt`, `CallContactHelper.kt`, `CallContactAvatarHelper.kt`, `RecentsHelper.kt`, `ToneGeneratorHelper.kt`, `Config.kt`, `Constants.kt`, `Converters.kt`
- **`extensions/`**
  - `Call.kt`, `CallExt.kt`, `Context.kt`, `ActivityExt.kt`, `EditText.kt`, `Long.kt`, `View.kt`, `RecyclerView.kt`, `FastScrollerView.kt`, `SharedPreferences.kt`
- **`models/`**
  - `Events.kt`, `SpeedDial.kt`, `AudioRoute.kt`, `RecentCall.kt`, `SIMAccount.kt`, `CallContact.kt`, `CallLogItem.kt`, `PhoneAccountHandleModel.kt`
- **`interfaces/`**
  - `RefreshItemsListener.kt`, `RemoveSpeedDialListener.kt`

## 5. Manifest Highlights (`app/src/main/AndroidManifest.xml`)
- **Application class:** `org.fossify.commons.FossifyApp`
- **Launcher icons:** Uses `activity-alias` entries targeting `.activities.SplashActivity` (one per color theme). `.activities.SplashActivity.Green` is `android:enabled="true"` by default; all others are `false`.
- **Key permissions:** `READ_CONTACTS`, `WRITE_CONTACTS`, `READ_PHONE_STATE`, `CALL_PHONE`, `CALL_PRIVILEGED`, `READ_CALL_LOG`, `WRITE_CALL_LOG`, `ANSWER_PHONE_CALLS`, `MANAGE_OWN_CALLS`, `FOREGROUND_SERVICE`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK`, `VIBRATE`, `READ_SYNC_SETTINGS`.
- **Queries:** `org.fossify.contacts`, `org.fossify.contacts.debug`, and `android.accounts.AccountAuthenticator`.

## 6. Known Issue: Exported APK Not Installing
*Diagnosis only — no code modified yet.*
- **Most likely cause (unsigned release APK):** `keystore.properties` does not exist in the project root. In `app/build.gradle.kts`, if neither `keystore.properties` nor the `SIGNING_*` environment variables are present, the `release` build type is built **unsigned**, which Android refuses to install.
- **Other things to check when troubleshooting:**
  - Verify the exported APK is signed (`apksigner verify --print-certs <apk>` or Build > Generate Signed Bundle / APK).
  - Check if an older build with the same `applicationId` (`in.asktech.android.mycalllog`) is already installed with a different signature.
  - Note that `debug` builds use `in.asktech.android.mycalllog.debug`, while `release` builds use `in.asktech.android.mycalllog`.
  - If installing on a device, capture `adb install <apk>` output or `logcat` during install to get the exact `INSTALL_FAILED_*` error code.

## 7. Planned Changes (To Be Updated)
- *(Placeholder — to be filled in after user shares upcoming plans.)*
