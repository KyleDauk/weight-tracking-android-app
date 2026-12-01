# Weight Tracking (Android)

**Kyle Dauk** · CS 499 Computer Science Capstone ePortfolio: https://kyledauk.github.io/

This repository holds my Weight Tracking Android app across its versions.
Each version is a Git tag, so the code for any version can be browsed on its own.

| Version | Tag | What it is |
|---|---|---|
| 1.0 | [`v1.0`](https://github.com/KyleDauk/weight-tracking-android-app/tree/v1.0) | Original CS 360 final project (August 2026) |
| 2.0 | [`v2.0`](https://github.com/KyleDauk/weight-tracking-android-app/tree/v2.0) | Enhancement One: software design and engineering ([narrative](https://kyledauk.github.io/enhancement-one.html), [changes since 1.0](https://github.com/KyleDauk/weight-tracking-android-app/compare/v1.0...v2.0)) |
| 3.0 | [`v3.0`](https://github.com/KyleDauk/weight-tracking-android-app/tree/v3.0) | Enhancement Two: algorithms and data structures ([narrative](https://kyledauk.github.io/enhancement-two.html), [changes since 2.0](https://github.com/KyleDauk/weight-tracking-android-app/compare/v2.0...v3.0)) |

The CS 360 deliverables (project zips, launch plan, and course reflection) are in [`cs360/`](cs360/).

Copyright (c) 2026 Kyle Dauk. All rights reserved. See [LICENSE](LICENSE).

---

# Weight Tracking (Android)

**Author:** Kyle Dauk | **Course:** CS 499 Computer Science Capstone, SNHU | **Version:** 3.0 (November 2026)

An Android app for logging body weight, setting a goal weight, and tracking body measurements, BMI, and waist-to-hip ratio. Version 1.0 was my final project for CS 360, Mobile Architecture and Programming (August 2026). Version 2.0 is Enhancement One of my CS 499 ePortfolio (software design and engineering), and version 3.0 is Enhancement Two (algorithms and data structures).

## What changed in version 3.0: algorithms and data structures

Version 2.0 still listed weights in insertion order, so a back-dated entry showed up as the newest row, the Change column compared the wrong neighbors, and the goal card treated it as the latest weight. Every return to the main screen re-read the whole table and redrew every row. Version 3.0 adds a trend analytics engine in `domain/analytics`:

| Operation (n = entries, k = entries in range, w = window) | Version 2.0 | Version 3.0 |
|---|---|---|
| Keep entries in date order | Insertion order (wrong after back-dating) | `WeightHistory`: red-black tree (`TreeMap`) keyed by (date, id), O(log n) insert, delete, move |
| Find a row to edit or delete | n/a | `HashMap` id index, O(1), then O(log n) tree update |
| Latest weight | SQL `ORDER BY _id` (insertion order) | `lastEntry()`, O(log n), by date |
| Block a second entry on the same date | Not supported | `ceilingEntry`, O(log n) |
| 7, 30, 90-day views | Not supported | `subMap` range query, O(log n + k) |
| 7-day moving average | Not supported (naive O(n·w)) | Two-pointer sliding window, O(n) time, O(1) extra space |
| Projected goal date | Not supported | One-pass least-squares regression on the last 30 days, O(k) time, O(1) space |
| Catch typos such as 158 for 185 | Not supported | Welford's online mean and variance, 3-sigma rule, O(1) per value |
| Return to the main screen | Re-read table, redraw every row, O(n) | Served from the in-memory tree; `ListAdapter` + DiffUtil (Myers' algorithm) redraws only changed rows |

### Benchmark (100,000 entries, median of repeated runs)

| Operation | Before | After | Speed-up |
|---|---:|---:|---:|
| Insert a back-dated entry and keep order | 1.8 ms | 1.7 µs | about 1,000× |
| Entries in the last 30 days | 687 µs | 8.2 µs | about 84× |
| Moving average, 7-day window | 1.9 ms | 1.6 ms | about 1× |
| Moving average, 30-day window | 6.2 ms | 2.2 ms | about 3× |
| Moving average, 365-day window | 52.1 ms | 2.4 ms | about 22× |

The sliding window's cost stays near 2 ms whatever the window size, while the from-scratch method grows with it, which is the O(n) versus O(n·w) difference measured directly. For a 7-day window the two are about equal, so the gain there is predictability rather than raw speed. Run `./gradlew testDebugUnitTest --tests "*AnalyticsBenchmarkTest*"` to regenerate the full table at `app/build/reports/benchmark/analytics-benchmark.md`. A rerun on December 1, 2026 gave the same pattern with different absolute times: about 494× for the back-dated insert (329.7 µs to 0.7 µs), 86× for the 30-day range, and 1.3×, 3.3×, and 29× for the 7-, 30-, and 365-day windows. Timings vary by machine; the test asserts that both methods give identical results, not how fast they are.

## What changed in version 2.0: software design and engineering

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
│   │                     GoalSummary, DateFormats, Clock
│   └── analytics/        WeightHistory (tree index), TrendAnalyzer,
│                         TrendReport, OutlierDetector
├── security/             PasswordHasher, AuthService, SessionManager, UserStore
└── notify/               GoalNotifier
```

ViewModels depend on the `TrackerRepository` interface, not on SQLite. That is what lets each ViewModel be unit tested with an in-memory fake. It also lets Enhancement Three swap the storage layer to Room without changing any screen.

## Build and test

Requirements: Android Studio (or JDK 21 with the Android SDK), minSdk 26, compileSdk 34.

```bash
./gradlew assembleDebug          # build the APK
./gradlew testDebugUnitTest      # 121 JVM tests (unit, Robolectric UI flows, benchmark)
./gradlew lintDebug              # Android Lint (fails the build on errors)
./gradlew connectedAndroidTest   # Espresso test on an emulator or device
```

Continuous integration (`.github/workflows/android-ci.yml`) runs lint, the build, and all JVM tests on every push and pull request to `main`.

## Still planned

- **Enhancement Three (databases):** migrate to Room with versioned migrations, store dates as ISO-8601 with indexes, add SQL reports, and encrypt the database at rest.
