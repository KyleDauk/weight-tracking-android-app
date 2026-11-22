# Weight Tracking (Android)

**Kyle Dauk** · CS 499 Computer Science Capstone ePortfolio: https://kyledauk.github.io/

This repository holds my Weight Tracking Android app across its versions.
Each version is a Git tag, so the code for any version can be browsed on its own.

| Version | Tag | What it is |
|---|---|---|
| 1.0 | [`v1.0`](https://github.com/KyleDauk/weight-tracking-android-app/tree/v1.0) | Original CS 360 final project (August 2026) |
| 2.0 | [`v2.0`](https://github.com/KyleDauk/weight-tracking-android-app/tree/v2.0) | Enhancement One: software design and engineering ([narrative](https://kyledauk.github.io/enhancement-one.html), [changes since 1.0](https://github.com/KyleDauk/weight-tracking-android-app/compare/v1.0...v2.0)) |

The CS 360 deliverables (project zips, launch plan, and course reflection) are in [`cs360/`](cs360/).

Copyright (c) 2026 Kyle Dauk. All rights reserved. See [LICENSE](LICENSE).

---

# Weight Tracking (Android)

**Author:** Kyle Dauk | **Course:** CS 499 Computer Science Capstone, SNHU | **Version:** 2.0 (November 2026)

An Android app for logging body weight, setting a goal weight, and tracking body measurements, BMI, and waist-to-hip ratio. Version 1.0 was my final project for CS 360, Mobile Architecture and Programming (August 2026). Version 2.0 is Enhancement One of my CS 499 ePortfolio: software design and engineering.

## What changed in version 2.0

| Area | Version 1.0 (CS 360) | Version 2.0 (CS 499) |
|---|---|---|
| Architecture | Activities held UI, validation, rules, and SQL | MVVM: Activity → ViewModel (LiveData) → Repository → SQLite |
| Threading | Every query on the main (UI) thread | Background `ExecutorService`; results delivered on the main thread |
| Passwords | Unsalted SHA-256, compared with `String.equals` | PBKDF2-HMAC-SHA256, 16-byte salt, 600,000 iterations, constant-time compare |
| Login abuse | Unlimited guesses | 5 failures lock the account for 15 minutes |
| Existing users | n/a | Legacy hashes are upgraded to PBKDF2 at the next login |
| Sessions | User id passed in Intents, no logout, no timeout | `SessionManager`: 15-minute inactivity timeout, Log out menu item |
| Validation | Repeated per screen; accepted 0.1 lb, 99,999 lb, future dates | One `InputValidator`: 50 to 1,000 lb, plausible measurement ranges, no future dates, password policy |
| Save errors | Ignored; always said "saved" | Failed writes show an error and keep the form open |
| Alerts | SMS through `SEND_SMS` plus a stored phone number | Local notification through `POST_NOTIFICATIONS`; phone number deleted |
| Backups | `allowBackup="true"` | Backups and device-to-device transfer of app data disabled |
| Database upgrade | `onUpgrade` dropped every table | Version 2 migrates in place with `ALTER TABLE` |
| Testing | Template tests only | 87 JUnit and Robolectric tests, Espresso test, GitHub Actions CI |

## Architecture

```
app/src/main/java/com/example/weighttracking/
├── *Activity.java        View layer: binds LiveData to views and forwards taps
├── SecureActivity.java   Base class enforcing the session on every protected screen
├── viewmodel/            One ViewModel per screen, plus ViewModelFactory and Event
├── data/                 TrackerRepository (interface), SqliteTrackerRepository,
│                         DatabaseHelper, AppContainer (dependency wiring), models
├── domain/               Pure Java rules: InputValidator, HealthMetrics,
│                         GoalSummary, DateFormats, Clock
├── security/             PasswordHasher, AuthService, SessionManager, UserStore
└── notify/               GoalNotifier
```

ViewModels depend on the `TrackerRepository` interface, not on SQLite. That is what lets each ViewModel be unit tested with an in-memory fake. It also lets Enhancement Three swap the storage layer to Room without changing any screen.

## Build and test

Requirements: Android Studio (or JDK 21 with the Android SDK), minSdk 26, compileSdk 34.

```bash
./gradlew assembleDebug          # build the APK
./gradlew testDebugUnitTest      # 87 JVM tests (unit + Robolectric UI flows)
./gradlew lintDebug              # Android Lint (fails the build on errors)
./gradlew connectedAndroidTest   # Espresso test on an emulator or device
```

Continuous integration (`.github/workflows/android-ci.yml`) runs lint, the build, and all JVM tests on every push and pull request to `main`.

## Still planned

- **Enhancement Two (algorithms and data structures):** sort weights by date instead of insertion order, store ISO-8601 dates, add trend analysis, and update the list with DiffUtil.
- **Enhancement Three (databases):** migrate to Room with versioned migrations, and encrypt the database at rest.
