# Project type: android

Campus Services Reservation & Operations Manager - a fully offline Java Android application for
school-district shared-resource scheduling, reservations, operational task coordination, and
on-device reporting.

## Offline-only architecture

No server, no network, no cloud sync, no remote printing, no online payments. All business logic
runs locally against Room / SQLite. WorkManager handles periodic reconciliation and print retry
under charging/idle constraints.

---

## 1. Build

### One-command APK (reproducible in CI / CodeBuild)

```
docker compose up --build
```

The APK is written to `./outputs/campus-debug.apk`. This path installs Gradle 8.5, the Android SDK,
accepts licenses, bootstraps the Gradle wrapper, and runs `assembleDebug` inside the container.

### Local build (requires JDK 17 + Android SDK with `platform-34` and `build-tools;34.0.0`)

```
./gradlew assembleDebug
```

Both `gradlew` (POSIX) and `gradlew.bat` (Windows) self-bootstrap `gradle-wrapper.jar` on first
run if the jar is absent (text-only repositories cannot commit the binary). The POSIX script uses
`curl`/`wget`; the batch script uses PowerShell's `Invoke-WebRequest` + `Expand-Archive`.

---

## 2. Access method - installing and launching the app

### Option A: Android Emulator

```
# 1. Start an Android Virtual Device
emulator -avd <your_avd_name>             # or use Android Studio's Device Manager

# 2. Wait for boot, then install the APK built above
adb install -r ./outputs/campus-debug.apk

# 3. Launch the app
adb shell am start -n com.eaglepoint.campus/.ui.login.LoginActivity
```

### Option B: Physical Android device

```
# 1. Enable USB debugging on the device (Settings > Developer options)
# 2. Verify the device is visible
adb devices

# 3. Install
adb install -r ./outputs/campus-debug.apk

# 4. Open from the launcher, or via adb:
adb shell am start -n com.eaglepoint.campus/.ui.login.LoginActivity
```

### Option C: Android Studio

Open the repository root, allow Gradle sync, select a device/emulator from the toolbar, and press
**Run**. The launcher activity is `com.eaglepoint.campus.ui.login.LoginActivity`.

### Minimum device requirements

- Android 8.0 (API 26) or newer.
- Scoped-storage exports require Android 10+ (API 29).
- ~15 MB free storage for the APK plus the local Room DB.

---

## 3. Demo credentials

First launch seeds the following local accounts (one per role in the RBAC matrix). Change them
after first sign-in by editing the user record or wiring a password-change flow.

| Role            | Username    | Password    | School scope | Department scope |
|-----------------|-------------|-------------|--------------|------------------|
| Administrator   | `admin`     | `admin`     | all schools  | all              |
| Teacher         | `teacher`   | `teacher`   | `school-a`   | `dept-1`         |
| Counselor       | `counselor` | `counselor` | `school-a`   | `dept-1`         |
| Student         | `student`   | `student`   | `school-a`   | -                |

Passwords are stored locally using PBKDF2-HMAC-SHA256 (120,000 iterations, 16-byte salt,
256-bit key) - never in plaintext. Administrator-only sensitive exports require re-authentication
before AES-256-GCM encrypted output is written to `Downloads/Campus/`.

---

## 4. Verification walkthrough

Follow this flow after install to confirm the system is healthy end-to-end:

1. **Sign-in as admin.** Open the app. Enter `admin` / `admin`. The main menu should display
   `Welcome, admin (ADMINISTRATOR)` and the five navigation buttons: Reservations, Parking,
   Master data, Operations board, Reports.
2. **Create a reservation (happy path).** Tap **Reservations > New**. Choose `parking` from the
   first spinner. Select any available space. Tap **Submit**. The activity closes; the list now
   shows the new reservation in state `draft`.
3. **Confirm and check in / check out.** Open the reservation. Tap **Confirm** - state flips to
   `confirmed`. Tap **Check in** - state flips to `checked_in` and the parking space becomes
   `occupied` on the Parking screen. Tap **Check out** - state becomes `checked_out` and the
   space returns to `available`.
4. **Verify role scoping.** Sign out (clear app data or relaunch a fresh install) and sign in as
   `student`. The student may only see/act on reservations they created within `school-a`.
   Attempting to open another user's reservation id directly is rejected by the scope-checked
   read path.
5. **Admin report export.** Sign in as `admin`. Go to **Reports**. Set filters (role =
   `STUDENT`, last 30 days) and tap **Run**. Results render in the list below the filters. Tap
   **Export CSV** - a new file appears under `Downloads/Campus/report_<timestamp>.csv`. Tap
   **Admin Encrypted** to exercise the sensitive-export flow: enter the admin password in the
   re-auth dialog, then enter a passphrase (>= 8 chars); an AES-256-GCM encrypted CSV is written
   to the same folder.
6. **Session gate.** Clear the session via `adb shell pm clear com.eaglepoint.campus` and
   relaunch; you should be sent straight to the login screen rather than seeing a blank main
   menu.
7. **Offline behavior.** Put the device in airplane mode. All of the above must continue to work
   - the app performs no network calls by design.

---

## 5. Test runner

```
./run_tests.sh
```

The script is Docker-first: if no local Android SDK is detected it builds the Docker image and
runs unit tests there. If a local SDK is present, it runs `./gradlew testDebugUnitTest`. UI /
end-to-end instrumentation tests require a connected device or emulator and are invoked with
`./gradlew connectedAndroidTest`.

Test layout:

- `tests/unit_tests/` - JVM unit tests (no Android deps): CSV, fuzzy search, AES export,
  chargeback rounding, scope policy.
- `tests/api_tests/` - Room-backed integration tests plus Espresso UI tests. All tests are
  no-mock: they exercise the real use-cases, Room database, and (for UI tests) real activities.

---

## 6. Module map

- `data/entity`, `data/dao`, `data/db` - Room schema, DAOs, explicit migrations (no destructive
  fallback).
- `domain/usecase` - reservations (create/confirm/cancel/reschedule/check-in/check-out/
  timeout/settle/detail-read), parking, assets (governance, query), inventory and service
  counter, ops board, reports, KPIs, space-status history recorder.
- `domain/security` - PBKDF2 password hasher, AES-GCM export, `Session`, `ScopePolicy`.
- `io`, `search` - CSV import/export, deterministic fuzzy search.
- `preview` - bounds-first downsampling plus bounded LruCache (20 MB cap).
- `print` - Bluetooth / USB adapters plus retry queue (5 attempts, exponential backoff).
- `work` - WorkManager workers (timeout, print retry, reconciliation, audit compaction).
- `ui` - login, main, reservations (list/detail/create), parking, master data, ops, reports,
  ViewModels, `ServiceLocator`.

---

## 7. Authorization model

All protected reads and mutations go through `ScopePolicy`:

- Administrator has global on-device scope.
- Non-admin reads/writes are bounded by school (and department where applicable).
- Teachers may reserve only for classes they are assigned to.
- Reservation mutations (confirm/cancel/reschedule/check-in/check-out) require ownership or
  admin.
- Reservation *detail reads* are also scope-checked - another student cannot fetch a foreign
  reservation by id.
- Sensitive export requires admin re-authentication and AES-256 encryption.

UI layers call use-cases via `ServiceLocator`/`ViewModel`; DAOs are never invoked from activities
for protected flows.

---

## 8. Documents

- `ASSUMPTIONS.md` - PRD section 22 resolutions and non-trivial decisions.
