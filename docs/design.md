# Campus Services Reservation & Operations Manager — Design

## 1. Overview

Campus Services Reservation & Operations Manager is a fully offline Java Android application
(min SDK 26, target SDK 34) for school-district shared-resource scheduling. The app supports
reservations for three resource families — parking spaces, inventory-controlled assets
(textbooks / products / properties / content assets), and fixed-capacity service counters — and
layers an operational "front-desk / back-room" task board on top of them. A multi-role RBAC
model (Student / Teacher / Counselor / Administrator) bounds every read and mutation to an
organization scope (school → department → class).

There is no server, no cloud sync, no network calls, no online payments, and no remote
printing. All business logic, persistence, and reconciliation run on-device against Room/SQLite
with WorkManager for periodic background jobs.

## 2. High-level architecture

```
┌────────────────────────────────────────────────────────────────────────┐
│  UI layer (Activities + ViewModels, ui/*)                              │
│  - LoginActivity, MainActivity                                         │
│  - Reservations / Parking / Master data / Ops board / Reports          │
└──────────────┬─────────────────────────────────────────────────────────┘
               │ ServiceLocator (ui/ServiceLocator.java)
               ▼
┌────────────────────────────────────────────────────────────────────────┐
│  Domain / use-case layer (domain/usecase/*)                            │
│  CreateReservation, Confirm, Cancel, Reschedule, CheckInOut,           │
│  ReservationTimeoutEnforcer, WorkloadSettlement, AssetGovernance,      │
│  AssetQuery, Kpi, Report, OpsBoard, SpaceStatus, Login, FreezeOverride,│
│  SensitiveExport, ChargebackCalculator, SpaceHistoryRecorder           │
└──────────────┬─────────────────────────────────────────────────────────┘
               │ Result<T> / ErrorCodes / ScopePolicy
               ▼
┌────────────────────────────────────────────────────────────────────────┐
│  Data layer (data/db, data/dao, data/entity)                           │
│  AppDatabase (Room, v5) — 25+ entities, explicit migrations 1→5        │
└──────────────┬─────────────────────────────────────────────────────────┘
               │
     ┌─────────┼──────────────┬──────────────┬──────────────┐
     ▼         ▼              ▼              ▼              ▼
 io (CSV) print (BT/USB)  preview (LRU)  search (Fuzzy)  work (WM)
```

Entry points: `CampusApp` (Application) boots the DB, seeds demo users, schedules four
WorkManager jobs; `LoginActivity` is the launcher.

## 3. Module map

| Package                         | Responsibility                                                            |
|---------------------------------|---------------------------------------------------------------------------|
| `data/entity`                   | Room entity types (reservations, parking, assets, inventory, ops, audit)  |
| `data/dao`                      | DAO interfaces with composite-index-friendly queries and CAS updates      |
| `data/db/AppDatabase`           | `@Database(version=5)`, explicit migrations, no destructive fallback      |
| `domain/security`               | `PasswordHasher` (PBKDF2), `AesExporter` (AES-256-GCM), `Session`, `ScopePolicy`, `RbacGuard` |
| `domain/usecase`                | All business rules and transactions                                       |
| `io`                            | CSV import/export with per-field selection + masking                      |
| `search/FuzzySearch`            | Bounded-Levenshtein fuzzy search over titles / asset tags                 |
| `preview/PreviewLoader`         | Bounds-first downsample + bounded `LruCache` (20 MB cap)                  |
| `print`                         | `PrintQueueService` + Bluetooth SPP and USB bulk-out adapters             |
| `work`                          | `ReservationTimeoutWorker`, `PrintRetryWorker`, `ReconciliationWorker`, `AuditCompactionWorker` |
| `ui`                            | Activities, ViewModels, `ServiceLocator`                                  |

## 4. Data model (highlights)

- **UserEntity / UserClassAssignmentEntity** — local accounts (PBKDF2 hash, role, school,
  department) and teacher-class assignments driving `ScopePolicy.assertClass`.
- **ReservationEntity** — state machine (`draft → confirmed → rescheduled → checked_in →
  checked_out` / `canceled` / `timed_out`) plus `breachFlag`, `optimisticLockVersion`, unique
  `confirmationToken`, and `settledFlag/settledAt` (added in migration 3→4).
- **ReservationDedupKeyEntity** — unique `(user, type, resource, 3-second bucket)` rows inserted
  inside the reservation transaction; the UNIQUE constraint is the duplicate-submission guard.
- **ReservationLockEntity** — exclusive held-lock rows for parking spaces (one-to-one); not used
  for counted-capacity resources.
- **ReservationHistoryEntity** — append-only state transitions (powers KPIs, breach audit).
- **ParkingLotEntity / ParkingSpaceEntity / SpaceStatusHistoryEntity / ChargebackRuleEntity** —
  lot hours, capacity, space status (`available/occupied/reserved/unavailable`), audited
  transitions, and chargeback policy rows.
- **AssetEntity / AssetVersionEntity / ImportBatch / ImportRow** — master data with
  `(assetTag, schoolId)` uniqueness, version history, human-readable diff summaries, CSV batches.
- **InventoryResourceEntity / ServiceCounterEntity** — counted-capacity resources with
  `availableStock` / `currentOccupancy` + `optimisticLockVersion` CAS columns.
- **OperationTaskEntity / OperationTaskHistoryEntity** — ops board tasks; migration 4→5 adds
  `schoolId/departmentId/classId` so ops board obeys the same RBAC rules as reservations.
- **PrintJobEntity / PrinterDeviceEntity** — print queue with `idempotencyKey`, `attemptCount`,
  `nextRetryAt`, and status (`queued/printing/printed/failed/abandoned`).
- **ReportRunEntity / ExportJobEntity** — report runs and export-job bookkeeping (admin
  re-auth, masked flag, encrypted flag, output URI).
- **AccountBalanceEntity / BreachEventEntity / FreezeRecordEntity / AuditLogEntity** —
  governance: points, breaches, freezes, and the global audit log.

Composite indexes (via Room `@Index`) include `schoolId+status+startTime` on reservations to
keep filtered list queries under 50 ms.

## 5. Key flows

### 5.1 Reservation creation (`CreateReservationUseCase`)

1. Input validation + `ScopePolicy.assertReservationCreate` (school + department + class).
2. Governance check: active `FreezeRecord` → `RESERVATION_FROZEN_USER`.
3. `db.runInTransaction`:
   - Insert `ReservationDedupKey` (`user|type|resourceType|resourceId|bucket`). UNIQUE
     constraint fires as `SQLiteConstraintException` → `RESERVATION_DUPLICATE`.
   - Resource-specific allocation:
     - Inventory → CAS-decrement `availableStock` on version → `OPTIMISTIC_LOCK` on mismatch.
     - Service counter → CAS-increment `currentOccupancy` up to `capacity`.
     - Parking space → enforce lot hours, lot capacity, and CAS space status
       `available → reserved`; insert exclusive `ReservationLock`.
   - Insert reservation, history row (`newState=draft`), and audit row.

### 5.2 Cancellation + breach (`CancelReservationUseCase`)

- CAS state transition to `canceled` on `optimisticLockVersion`.
- Release resource (parking space CAS to `available`, inventory increment, counter decrement).
- Late cancel = reservation in `confirmed`/`rescheduled` AND `startTime - now <= 2h`:
  - Set `breachFlag = true` (lifecycle state stays `canceled`).
  - Emit second history row with `newState = "breach"` for audit readability.
  - Deduct 10 points via `AccountBalanceEntity`.
  - Insert `BreachEventEntity`; if 3 breaches within 30 days exist, insert a 7-day
    `FreezeRecordEntity`.

### 5.3 Auto-timeout (`ReservationTimeoutEnforcer`)

Finds confirmed/rescheduled reservations whose `startTime <= now - 15 min` and CAS-transitions
them to `timed_out`, releasing the underlying resource and writing history + audit rows. Called
by `ReservationTimeoutWorker` (15-minute cadence) and by `ReconciliationWorker` every 6 hours
under charging + idle constraints.

### 5.4 Parking chargeback (`ChargebackCalculator`)

Local operational record only (no real payment). Free minutes subtracted, billable minutes
rounded up to the next whole hour, multiplied by the active rule's hourly rate, `HALF_UP` to
two decimals.

### 5.5 Print queue (`PrintQueueService`)

- `enqueue(idemKey,...)` is idempotent — an existing job with the same key is returned.
- `pumpOnce` drains due jobs. Max 5 attempts; backoff schedule `60s, 120s, 240s, 480s, 960s`
  (`2^attempts * 30s`). Exhausted jobs move to `abandoned` (retained for traceability, not
  deleted). Bluetooth SPP + USB bulk-out adapters only.

### 5.6 Sensitive export (`SensitiveExportUseCase`)

Administrator only. Requires fresh `Session.hasFreshReauth()` and a per-export passphrase
(≥ 8 chars). Asset CSV is rendered with per-field selection and masking, then AES-256-GCM
encrypted via `AesExporter` (PBKDF2 200k / 256-bit / 12-byte IV / "CSRM1" magic), and written
to `Downloads/Campus/` through `MediaStore.Downloads` (API ≥ 29). Passphrase buffer is zeroed
in `finally`.

## 6. Security model

- **Password hashing** — PBKDF2-HMAC-SHA256, 120,000 iterations, 16-byte salt, 256-bit key.
  Format: `pbkdf2$iter$saltB64$hashB64`. Constant-time verify.
- **Session** — in-memory current user + fresh-reauth timestamp (5-minute TTL) gating sensitive
  exports.
- **Authorization** — every protected read and mutation routes through `ScopePolicy`:
  - Admin = global on-device scope.
  - Non-admin reads/writes bounded by school (and department where applicable).
  - Teachers may only reserve for classes in `user_class_assignments`.
  - Reservation mutations require ownership or admin — detail reads are scope-checked too, so
    an out-of-band reservation id cannot be fetched by a foreign student.
- **Export encryption** — AES-256-GCM, PBKDF2-HMAC-SHA256 200k, 128-bit auth tag, "CSRM1" magic,
  16-byte salt, 12-byte IV.
- **Scoped storage** — Android 10+ `MediaStore.Downloads` under `Downloads/Campus/`, never
  legacy external storage.

## 7. Concurrency and consistency

- **Transactional boundaries** — reservation placement, cancel, reschedule, check-in/out, and
  timeout all run inside `db.runInTransaction` alongside the inventory/space mutation so
  capacity and lifecycle can never drift.
- **Optimistic locking** — every CAS update is keyed on `optimisticLockVersion` + expected
  prior state. A zero-row result surfaces as `OPTIMISTIC_LOCK` and is safe to retry after a
  fresh read.
- **Duplicate submission guard** — UNIQUE `ReservationDedupKey` row inserted inside the
  transaction; bucket width = 3 seconds.
- **Idempotent confirmation** — `confirmationToken` is unique per reservation; re-confirming a
  confirmed row returns the existing row, not a duplicate transition.
- **Print idempotency** — `idempotencyKey` unique per print job.

## 8. Performance

- Composite indexes (`schoolId+status+startTime`, etc.) keep filtered queries under the 50 ms
  target.
- RecyclerView + DiffUtil on all long lists (master data, reservations, ops board, reports)
  sustain 60 fps at 10k rows.
- `PreviewLoader` decodes bounds first, uses `inSampleSize`, `RGB_565`, and a bounded `LruCache`
  (default `min(maxMemory/8, 20 MB)`, hard cap `MAX_CACHE_BYTES = 20 MB`) to hold incremental
  preview memory under 20 MB.
- All IO and heavy compute runs off the main thread via ViewModel/use-case layers + a shared
  `CampusApp.io()` executor.

## 9. Background workers (`work/*`)

| Worker                         | Cadence             | Constraints              | Purpose                                         |
|--------------------------------|---------------------|--------------------------|-------------------------------------------------|
| `ReservationTimeoutWorker`     | 15 min              | none                     | Deterministic auto-timeout sweep                |
| `PrintRetryWorker`             | 15 min              | none                     | Drain due print jobs with exponential backoff   |
| `ReconciliationWorker`         | 6 hours             | charging + idle          | Timeout sweep + workload settlement             |
| `AuditCompactionWorker`        | 1 day               | charging + idle          | Mark audit rows older than 90 days `compacted=1`|

All workers emit structured telemetry via `WorkerTelemetry`.

## 10. Reporting and KPIs

- `ReportUseCase` runs multi-dimensional filters (school, role, date range, status) with
  fuzzy-title / asset-tag search via `FuzzySearch` (bounded Levenshtein, ≤ `max(2, q/3)`).
- `KpiUseCase` computes draft→confirmed conversion rate, average review cycle time (sample of
  up to 500 matching reservations, mean of `first(confirmed) - first(draft)` from
  `reservation_history`), and quota utilization.
- Non-sensitive exports write plain CSV under `Downloads/Campus/`; sensitive exports go through
  `SensitiveExportUseCase`.

## 11. Build and distribution

- Gradle 8.5, AGP, Java 17.
- Reproducible container build: `docker compose up --build` emits `./outputs/campus-debug.apk`.
- Local build: `./gradlew assembleDebug` (wrapper self-bootstraps `gradle-wrapper.jar`).
- Tests: `./run_tests.sh` (Docker-first for JVM unit tests); Espresso UI tests via
  `./gradlew connectedAndroidTest`.
