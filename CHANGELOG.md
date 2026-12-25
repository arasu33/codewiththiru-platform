# Changelog

All notable changes to the CodeWithThiru Platform SDK will be documented in this file.

## [1.6.1] - 2026-12-25

### Added
- **`EncryptedPrefsMigration` (`:core-android`)**: One-time, zero-dependency migration helper that copies legacy `androidx.security:security-crypto` `EncryptedSharedPreferences` entries into `KeystoreEncryptedStore` via optional classpath reflection or an injectable `legacyPrefsProvider` (idempotent sentinel, skips Tink keyset metadata, preserves existing keys, deletes legacy XML, soft-fails cleanly).

### Changed
- **Collision-free storage backing file**: `KeystoreEncryptedStore` writes to `"${prefsName}_v2"` by default and triggers lazy one-time legacy migration before first access.
- **Dokka `1.9.20` → `2.3.0` (DGPv2)**: Migrated all 16 `tasks.dokkaHtml` blocks to the `dokka { dokkaPublications.html { ... } }` DSL.

## [1.6.0] - 2026-12-25

### Added
- **`KeystoreEncryptedStore` (`:core-android`)**: Zero-dependency Android Keystore AES-256-GCM encrypted key-value store with Base64 `[IV][ciphertext + tag]` format, automatic corrupted-entry recovery, and unit tests.
- **`GooglePlayBillingProvider.purchases` (`:billing`)**: Exposed verified purchase flow from `BillingClientWrapper`.
- **Explicit `installGitHooks` task**: Replaced configuration-time git hook copying in root `build.gradle.kts`.

### Changed
- **Eliminated deprecated `androidx.security:security-crypto`**: Migrated `EncryptedSecureStorage` (`:security`), `EncryptedDraftStorage` (`:feedback`), and `EncryptedCouponStorageProvider` (`:coupons`) onto `KeystoreEncryptedStore` while keeping public APIs unchanged.
- **Major library upgrades**: `kotlin` `2.5.0`, `kotlinx-serialization-json` `1.13.0`, `play-services-ads` `25.6.0`, `user-messaging-platform` `4.0.0`, `firebase-bom` `35.3.0`, `okhttp` `5.5.1`, `play-billing-ktx` `9.2.1`, `androidx.core-ktx` `1.20.0`, `activity-compose` `1.13.1`, `lifecycle` `2.11.1`, `datastore` `1.3.0`, `work-runtime-ktx` `2.12.0`, `startup-runtime` `1.2.0`, `navigation3` `1.2.0`, `mockk` `1.14.13`, `binary-compatibility-validator` `0.18.2`, `dependency-analysis` `3.21.0`, `io.github.ben-manes.versions` `0.67.0`.
- **Build & CI standardization**: Migrated all 14 remaining Android library modules and `:rating` to `codewiththiru.android-library` (consistent `compileSdk 37`, `minSdk 24`, JVM/Java 21), removed obsolete `composeOptions`, moved hardcoded dependencies into `libs.versions.toml`, cleaned `codewiththiru.publishing.gradle.kts`, added CI `concurrency:` groups, tightened workflow permissions, and fixed `gh-pages.yml` double caching.

### Fixed
- **Duplicate Android namespace**: Renamed `:security-platform` namespace to `com.codewiththiru.security.platform` to avoid collision with `:security`.
- **Remote Config (`:remote-config`)**: Cleared `inMemoryValues` on successful fetch, replaced unmanaged `CoroutineScope(Dispatchers.IO)` with injectable `backgroundScope`, guarded typed cache reads, and marked `lastFetchTime` `@Volatile`.
- **Analytics (`:analytics`)**: Added `flushMutex` against duplicate concurrent dispatch, fixed exponential backoff shift overflow, and enforced backoff scheduling.
- **Billing (`:billing`)**: Used `applicationContext`, enabled `enableAutoServiceReconnection()`, replaced recursive uncapped retry with bounded loop, made `disconnect()` always end connection, avoided emitting empty purchase lists on signature failures, and cached parsed RSA key in `ReceiptVerifier` with `Charsets.UTF_8`.
- **Notifications (`:notifications`)**: Replaced `runBlocking` in `FirebaseNotificationService` with lifecycle-cancelled `serviceScope`, removed `!!` and lowercased custom schemes in `DeepLinkManager`.
- **Ads (`:ads`)**: Awaited `MobileAds.initialize` properly, preserved existing `RequestConfiguration`, used `applicationContext` and API 33+ metadata flags, and guarded `continuation.isActive` in `UMPConsentManager`.
- **Security (`:security-platform`)**: Synchronized Keystore initialization, added safe `SecretKey` cast and 12-byte GCM IV validation in `AndroidKeystoreEncryptionProvider`, and made `OkHttpCertificatePinningProvider` thread-safe with pin validation.
- **Misc**: API 33+ `PackageInfoFlags` in `:core-android`, `idempotencyKey` enforcement in `FakeRewardManager`, removed `!!` in fakes and `AboutModels`, edge-to-edge padding in `sample-app`, collapsed redundant `CancellationException` catch blocks across 25 files, and removed leftover `detekt_output.txt`.

## [1.0.0] - 2026-06-28

### Added
- **Core Platform:** Initial production release of the entire CodeWithThiru Platform SDK.
- **Developer Platform (`developer/`)**: Introduced test-utils, game-testing fixtures, benchmark helpers, and architectural inspection tools.
- **Event Bus (`game-events`)**: Replaced tightly-coupled singleton dispatching with reactive `SharedFlow` mechanisms.
- **Save Engine (`game-save`)**: Built-in encrypted storage and conflict resolution interfaces.
- **Statistics & Leaderboards (`game-statistics`, `game-leaderboard`)**: Generic configurable trackers for streaks, xp, time, and wins/losses.
- **Profile System (`game-profile`)**: Standardized representations for identities (Guest, Cloud, Local).
- **Rewards & Achievements (`game-rewards`, `game-achievements`)**: Configurable mechanics to drive engagement.
- **Sensory (`game-audio`, `game-haptics`)**: Device-level abstractions for feedback.
- **Sync Engine (`game-sync`)**: High-level provider interfaces (e.g. Firebase, REST) to serialize off-device.

### Removed
- Removed the legacy `GameManager` and `DefaultGameManager` from `:game-common`.
- Removed `GameEvent.kt` and `LeaderboardManager.kt` from `:game-common` in favor of `:game-events` and `:game-leaderboard` modules.
- Removed legacy `StatisticsManager.kt` from `:game-common`.
