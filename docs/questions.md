# Campus Services Reservation & Operations Manager - Clarification Questions

## 1. Local Password Storage: Hashing Algorithm and Parameters

**Question:** The prompt requires a local username/password login with role-based access control but does not specify how passwords are stored on-device. Storing plaintext or a single unsalted digest would make a stolen DB trivially crackable; reusing a heavyweight algorithm unavailable on AOSP runtimes would pull in native libraries the offline APK should avoid. Which hashing scheme and work factor should be used?

**My Understanding:** A standards-based password KDF must be used with a per-user random salt, an iteration count high enough to make offline brute force expensive on commodity hardware, and constant-time verification to resist timing oracles. PBKDF2-HMAC-SHA256 is available in the JDK without native dependencies, which keeps the APK self-contained.

**Solution:** `domain/security/PasswordHasher.java` uses PBKDF2-HMAC-SHA256 with 120,000 iterations, a 16-byte `SecureRandom` salt, and a 256-bit derived key. Hashes are persisted in the format `pbkdf2$iter$saltB64$hashB64` (see `UserEntity.passwordHash`) so the iteration count and salt travel with the hash and can be rotated without a schema migration. `verify` reconstructs the KDF from the stored parameters and performs a constant-time byte comparison (`constEq`). Plaintext is never written to the database; `CampusApp.seedDemoUser` hashes each seeded password before `db.users().insert(u)`.

---

## 2. Account Lockout on Repeated Failed Logins

**Question:** The prompt mandates RBAC and a freeze rule tied to reservation breaches but does not describe what should happen when a user submits many wrong passwords in a row. A hard lockout could be abused as a denial-of-service against legitimate accounts on a shared tablet; no tracking at all leaves brute force undetectable.

**My Understanding:** Record the failure count so administrators have a signal, but do not introduce a hard lockout that the PRD does not mandate - the only freeze rule the prompt explicitly calls for is the 3-breaches-in-30-days reservation freeze.

**Solution:** `domain/usecase/LoginUseCase.run` increments `UserEntity.failedLoginCount` via `users.setFailedLoginCount(u.id, u.failedLoginCount + 1)` on each failed verification and resets it to zero on a successful login. No authentication-level lockout is applied; the only freeze enforced anywhere in the codebase is the reservation-side freeze driven by `BreachEventEntity` counts (see `CancelReservationUseCase`, which inserts a `FreezeRecordEntity` with `triggerRule = "3_breaches_30d"` when three breaches within 30 days are detected).

---

## 3. Duplicate Submission Window for Draft Reservations

**Question:** The prompt calls for "duplicate-submission prevention within a 3-second window" but does not specify how the window is keyed, whether it runs in-memory or in the database, or how it composes with the transactional reservation placement. An in-memory guard alone would not survive a process restart or a double tap across activity recreations; a post-commit check could race with inventory decrement.

**My Understanding:** The dedup guard must be a database-level UNIQUE constraint inserted inside the same transaction as the reservation so that a double-submit fails atomically without mutating capacity. The key should include the actor, the reservation type, and the target resource so that a user can still create two different reservations within three seconds, just not the same one twice.

**Solution:** `data/entity/ReservationDedupKeyEntity` is a dedicated table with a UNIQUE primary key on `key` and an `expiresAt` index. `CreateReservationUseCase.run` (const `DEDUP_WINDOW_MS = 3_000L`) computes `bucket = now / DEDUP_WINDOW_MS` and inserts a row whose key is `actor.id|reservationType|resourceType|resourceId|bucket` as the first step inside `db.runInTransaction`. If the same tuple appears within the same 3-second bucket, SQLite raises `SQLiteConstraintException`, which is caught at the end of the method (including when Room wraps it in a `RuntimeException`) and surfaced as `RESERVATION_DUPLICATE`. Because the INSERT runs before any capacity mutation, a rejected duplicate never consumes stock, decrements a counter, or flips a parking space.

---

## 4. Optimistic Locking Semantics Across Reservations and Resources

**Question:** The prompt specifies "optimistic locking on space/reservation rows" but does not define what the CAS check compares, how partial contention is surfaced to callers, or whether retry is a caller responsibility or automatic. A naive "increment a version and hope" approach can still lose capacity if the status transition is not also validated.

**My Understanding:** Every mutation touching a contended row must CAS on both `optimisticLockVersion` and the expected prior state (or expected status). A zero-row UPDATE must be returned as a dedicated, typed error so callers can retry from a fresh read rather than silently retrying internally - silent retry can resurrect stale intents.

**Solution:** `ReservationEntity`, `ParkingSpaceEntity`, `InventoryResourceEntity`, and `ServiceCounterEntity` each carry an `optimisticLockVersion` column. Every mutating use case uses CAS-style updates: `db.reservations().casState(r.id, r.state, r.optimisticLockVersion, newState, now)`, `db.parking().casSpaceStatus(space.id, "available", space.optimisticLockVersion, "reserved")`, `db.inventory().casDecrement(...)`, `db.inventory().casIncrementOccupancy(...)`. A zero-row result is thrown as `StateError(ErrorCodes.OPTIMISTIC_LOCK, ...)` inside the transaction (see `CreateReservationUseCase` and `CancelReservationUseCase`) and surfaced to the caller as `OPTIMISTIC_LOCK`. No automatic retry is attempted; callers retry from a fresh read.

---

## 5. Idempotent Reservation Confirmation

**Question:** The prompt requires "idempotent handling of local 'payment-like' confirmations (no online payments) by enforcing a unique confirmation token per reservation." It does not state what happens if the confirmation action is replayed - for example if the user double-taps Confirm or if the UI retries after a transient DB exception.

**My Understanding:** The second confirmation of an already-confirmed reservation must return success with the existing row - not perform a second lifecycle transition, not double-emit history, and not raise a user-visible error. The token must be generated up front (at draft creation) so confirmation can be looked up by token without round-tripping another UUID.

**Solution:** `CreateReservationUseCase.buildDraft` sets `r.confirmationToken = UUID.randomUUID().toString()` at draft time and `r.optimisticLockVersion = 1`. The confirmation path in `ConfirmReservationUseCase` performs a CAS on the token and prior state, and when the reservation is already `confirmed` it short-circuits with the existing row - so a replay returns the same confirmation without emitting a duplicate `reservation_history` row or a duplicate audit entry. The `confirmation_token` column is indexed to keep the lookup O(log n).

---

## 6. Late-Cancellation Window Applies to Rescheduled Reservations Too

**Question:** The prompt says "late cancellation within 2 hours of start deducts 10 points," but the reservation lifecycle includes a distinct `rescheduled` state. If the late-window rule only triggered when the state was `confirmed`, a user could reschedule a confirmed reservation (a free operation) moments before canceling it and skip the penalty entirely. Should `rescheduled` reservations count as late cancellations?

**My Understanding:** Yes. The spirit of the rule is that any scheduled future commitment within two hours of its start time should incur the penalty when canceled. Treating `rescheduled` differently from `confirmed` would create a trivial policy-evasion path.

**Solution:** `CancelReservationUseCase.run` defines `late` as `(r.startTime - now) <= LATE_WINDOW_MS && ("confirmed".equals(r.state) || "rescheduled".equals(r.state))` (see the inline comment about "reschedule-then-cancel to dodge the penalty"). Both state values drive the 10-point deduction via `db.governance().deduct(r.requesterUserId, LATE_PENALTY_PTS, now)`, the `BreachEventEntity` insert, and the conditional 7-day `FreezeRecordEntity` when `breachCount >= 3` within 30 days.

---

## 7. Breach Representation in the Reservation Lifecycle

**Question:** The prompt lists both `canceled` and `breach` as lifecycle states but does not describe how they coexist. If a late cancel flips the primary state to `breach`, filters that target "all cancellations" would miss breach rows and vice-versa; if it flips only to `canceled`, breach reporting has no first-class handle.

**My Understanding:** Keep the primary state `canceled` so existing "cancellations" queries continue to work, but additionally set a first-class `breachFlag` column and emit a separate history row with `newState = "breach"` so the audit log and breach reports can surface the event consistently.

**Solution:** `CancelReservationUseCase.run` CAS-transitions the reservation to `canceled`, then when `late` is true it calls `db.reservations().setBreachFlag(r.id, true, now)` and inserts a second `ReservationHistoryEntity` whose `oldState = "canceled"`, `newState = "breach"`, `reason = "late_cancel"`. Freeze / points rules continue to fire from the same path, so breach bookkeeping stays in lockstep with the lifecycle change. This is the "Option B" behavior referenced in the codebase comments.

---

## 8. Auto-Timeout After 15 Minutes Without Check-In

**Question:** The prompt mandates "reservations auto-timeout after 15 minutes without check-in," but Android background execution is best-effort - a device that is asleep will not run periodic work on a fixed cadence. What guarantees that a reservation whose timeout fires while the app is suspended is eventually caught up?

**My Understanding:** Periodic WorkManager at a 15-minute cadence is the primary trigger, but because Doze and App Standby can delay workers arbitrarily, a second, less-frequent run under charging+idle constraints should catch up stragglers, and the enforcer should be re-entrant and deterministic so running it twice against the same reservation is a no-op after the first transition.

**Solution:** `ReservationTimeoutEnforcer.runOnce(now)` selects `findConfirmedPastStart(cutoff)` with `cutoff = now - TIMEOUT_MS` (15 minutes) and, for each stale row, CAS-transitions `state -> "timed_out"` on `optimisticLockVersion`. The CAS is the idempotency boundary: a second concurrent run gets zero rows and a no-op. It is wired twice in `CampusApp.scheduleWorkers`: `ReservationTimeoutWorker` runs every 15 minutes with no constraints, and `ReconciliationWorker` runs every 6 hours under charging+idle as a deterministic catch-up. Inside the transaction, parking space status is CAS-returned to `available`, inventory stock is incremented, and counter occupancy is decremented so capacity is released in lockstep with the lifecycle flip.

---

## 9. Organization Scoping of the Ops Board

**Question:** The prompt requires "role-based access control... limited by organization boundaries such as school, department, and class" and separately describes a kitchen-style operational task board. It does not explicitly say the ops board should also respect school/department/class - and if it silently did not, a non-admin who obtained a task id out of band could bypass isolation on reads even if mutations were blocked.

**My Understanding:** Ops tasks must carry the same school/department/class columns reservations do, and both the read path (`board`) and the mutation path must use the same `ScopePolicy` checks so visibility cannot drift out of sync with authorization. Tasks spawned from a linked reservation should inherit its organization scope.

**Solution:** Migration `MIGRATION_4_5` (AppDatabase.java:103) adds `schoolId TEXT NOT NULL DEFAULT ''`, `departmentId TEXT`, `classId TEXT` to `operation_tasks`, with matching indexes on each column. `OpsBoardUseCase.board(actor)` returns every active task for `ADMINISTRATOR` and otherwise applies the same `ScopePolicy` check stack used on mutations (school + department + class). Legacy pre-migration rows default to an empty `schoolId` which is invisible to every non-admin - a deliberate fail-closed default rather than silently exposing unscoped history.

---

## 10. Reservation Detail Reads Are Also Scope-Checked

**Question:** The prompt covers scoped reservation creation and mutation, but a "detail view" read is easy to overlook. If `GetReservationDetailUseCase` only checked existence, a student who learned a sibling's reservation id from a shared screen could fetch that record directly even though the list query would never surface it.

**My Understanding:** Detail reads must also go through `ScopePolicy`. The same ownership-or-admin rule that gates cancel / confirm / reschedule / check-in / check-out must gate the read, so obtaining an id out of band does not bypass isolation.

**Solution:** `GetReservationDetailUseCase` resolves the reservation then invokes `ScopePolicy.assertReservationMutation(actor, r)` - the same check used on every mutating path - before returning the entity. `ScopePolicy.assertReservationMutation` admits admin globally, otherwise requires `actor.schoolId.equals(r.schoolId)` and `actor.id.equals(r.requesterUserId)`; a foreign student gets `SCOPE_DENIED` ("object-level authorization: not owner").

---

## 11. Parking Chargeback Rounding

**Question:** The prompt specifies a chargeback rule (`$2.00 per hour after the first 30 minutes`) but not how fractional hours are billed or how the final USD value is rounded. Rounding to the nearest minute would penalize users for seconds; billing fractional hours pro-rata complicates reconciliation; integer truncation would let heavy users ride the free window indefinitely.

**My Understanding:** Billable minutes should be rounded up to the next whole hour before multiplication, and the final USD amount rounded `HALF_UP` to 2 decimals - this matches how operational chargebacks are typically stated in human-readable policy without requiring fractional-hour tracking in the ledger.

**Solution:** `ChargebackCalculator.compute` (domain/usecase/ChargebackCalculator.java) subtracts `rule.freeMinutes` from total minutes, returns `BigDecimal.ZERO.setScale(2, HALF_UP)` if the result is non-positive (so free minutes are never billed fractionally), ceils the remainder via `(billable + 59) / 60`, multiplies by `rule.hourlyRateUsd` as `BigDecimal.valueOf`, and returns `total.setScale(2, RoundingMode.HALF_UP)`. These are local operational records only; `ChargebackRuleEntity.hourlyRateUsd` is a policy rate, not a gateway parameter, and the app makes no payment calls anywhere.

---

## 12. Fuzzy Search Without SQLite FTS

**Question:** The prompt calls for "optional fuzzy search on titles/asset names" but SQLite FTS requires a virtual-table migration that complicates versioning, and third-party fuzzy libraries would bloat the APK. What implementation satisfies the requirement without either?

**My Understanding:** A deterministic, in-process bounded Levenshtein over lower-cased strings is adequate for the expected row counts and avoids FTS entirely. The distance threshold should scale with query length so short queries stay precise and long queries stay forgiving.

**Solution:** `search/FuzzySearch.rank` lowers and trims the query, computes `threshold = max(2, q.length()/3)`, and scores each `AssetEntity` by the minimum of a bounded-substring Levenshtein against `title` and `assetTag`. Matches with `distance <= threshold` are returned ascending by distance. `bestSubstringDistance` short-circuits to zero on exact containment, then slides an `n+2` window to cap the inner Levenshtein cost. Search runs off the main thread over paged DAO results; no FTS dependency is added.

---

## 13. Audit Compaction Without Destructive Deletion

**Question:** The prompt lists "audit compaction" among periodic reconciliation tasks but does not say whether old audit rows should be deleted. Deleting them saves storage; keeping them forever preserves legal and operational traceability but grows the DB indefinitely.

**My Understanding:** Compaction should mark old rows rather than delete them, because the audit log is both a compliance artifact and the source of truth for history-dependent features (breach windows, KPI review-cycle time). A flag lets reporting surfaces show "summary only" for older rows without losing them.

**Solution:** `AuditCompactionWorker` runs once per day under charging+idle and marks `AuditLogEntity` rows older than 90 days with `compacted = 1`; it never issues a DELETE. Destructive deletion would require a separately-authorized flow that is not implemented. The preserved rows continue to back `KpiUseCase`'s `avgReviewCycleMs` derivation from `reservation_history`.

---

## 14. Printer Adapters: Local Only, Paired Only

**Question:** The prompt restricts printing to "paired Bluetooth/USB printers only" with a local print queue and retry. It does not specify the payload format, which could be anything from raw bytes to a proprietary vendor protocol.

**My Understanding:** Adapters should accept opaque `byte[]` payloads so the caller can prepare the right escape sequence for whatever paired device is in use (ESC/POS thermal is the common case). This keeps the queue agnostic to printer dialect and avoids shipping vendor-specific libraries.

**Solution:** `print/PrinterAdapter.print(byte[])` is the single adapter contract. `BluetoothPrinterAdapter` opens an SPP RFCOMM socket to a paired device; `UsbPrinterAdapter` uses USB bulk-out transfers. `PrintQueueService.enqueue` rejects any `connectionType` other than `"bluetooth"` or `"usb"` with `VALIDATION`. Callers prepare their own payloads (e.g., ESC/POS) and enqueue them by `payloadRef`. No network printing codepath exists.

---

## 15. Print Retry Policy

**Question:** The prompt specifies "up to 5 attempts, exponential backoff" for print retries but does not give the backoff schedule or say what happens after the final attempt. Indefinite retention of failed jobs pollutes the queue; silent deletion discards operational evidence.

**My Understanding:** Attempts 1..5 should use roughly-doubling delays starting in the minute range, and the sixth state transition should be a terminal `abandoned` status that is retained for auditability rather than deleted.

**Solution:** `PrintQueueService` (`MAX_ATTEMPTS = 5`) computes `backoffMs = (2^attempts) * 30_000L`, giving `60s, 120s, 240s, 480s, 960s`. On each failure the job is updated with the next `nextRetryAt`; once `attempts >= MAX_ATTEMPTS` the job transitions to `"abandoned"` with `nextRetryAt = 0` and is retained in the `print_jobs` table. Every transition (`printed`, `failed`, `abandoned`) writes an `AuditLogEntity` row so there is a full forensic trail even for abandoned jobs.

---

## 16. Sensitive Export: Re-Authentication, Encryption, and Scoped Storage

**Question:** The prompt requires Administrator re-authentication before sensitive export, AES-256 encryption at rest with optional masking, and compatibility with Android 10+ scoped storage. It does not specify the re-auth TTL, whether the export passphrase should be the admin's login password, or the file format for downstream decryption.

**My Understanding:** Re-auth should be time-bounded (around 5 minutes) so the window of elevated privilege is small; the export passphrase must not be the login password, because rotating the login password would invalidate old encrypted exports; the file format needs a magic, a per-file salt, and an IV so the exports are self-describing and verifiable.

**Solution:** `LoginUseCase.reauthenticateAdmin(password)` verifies the current session user's password (Administrator-only) and calls `Session.markReauth()` which stamps a fresh-reauth timestamp with a 5-minute TTL. `SensitiveExportUseCase.exportAssetsEncrypted` checks `Session.hasFreshReauth()`, then requires a per-export passphrase of at least 8 chars (zeroed from memory in `finally`). The payload is AES-256-GCM encrypted via `AesExporter.encryptTo` - file format: 5-byte magic `CSRM1` | 16-byte salt | 12-byte GCM IV | ciphertext‖128-bit tag, PBKDF2-HMAC-SHA256 / 200,000 iters / 256-bit key. Output is written via `MediaStore.Downloads` under `Downloads/Campus/` (API ≥ 29); legacy storage paths are not used. `minSdk = 26` with a runtime `SDK_INT >= Q` guard.

---

## 17. Average Review Cycle Time KPI

**Question:** The prompt lists "average review cycle time" among KPIs but does not define what constitutes a cycle. Wall-clock time from creation to confirmation? From first modification to approval? Only for reservations confirmed within the filter window, or all reservations touched in it?

**My Understanding:** The most useful definition is the mean wall-clock milliseconds between the first `draft` history row and the first `confirmed` history row, scoped to reservations whose `startTime` falls inside the filter window. Sampling bounds the query cost on a device dataset that can reach tens of thousands of rows.

**Solution:** `KpiUseCase.compute` pages up to 500 confirmed reservations in `[from, to]` via `db.reservations().pageByFilter(...)`, and for each reads `reservation_history` and captures `draftAt = first(newState="draft")`, `confirmedAt = first(newState="confirmed")`. The mean of `(confirmedAt - draftAt)` across samples where both exist and `confirmedAt >= draftAt` is returned as `avgReviewCycleMs`. The 500-row sample cap bounds DAO work regardless of how many historical reservations exist.

---

## 18. Non-Parking Resource Types: Counted Capacity Instead of Single-Slot Locks

**Question:** The prompt names textbooks, products, properties, content assets, and service counters as reservable resources alongside parking. These are not single-slot - a textbook may have many copies; a service counter may serve multiple concurrent patrons. A single-slot exclusive lock model would wrongly reject valid concurrent reservations.

**My Understanding:** Inventory resources (textbook/product/property/content-asset) need a per-school stock count with an optimistic-lock decrement; service counters need an explicit capacity and current-occupancy pair. Only parking spaces should use an exclusive-lock row. The use case must validate `(reservationType, resourceType)` pairs so a caller cannot reserve a "parking" reservation against a textbook.

**Solution:** `data/entity/InventoryResourceEntity` carries `totalStock`, `availableStock`, `optimisticLockVersion` with a unique `(assetId, schoolId)` index; `ServiceCounterEntity` carries `capacity`, `currentOccupancy`, `optimisticLockVersion`. `CreateReservationUseCase.run` branches on `resourceType`: inventory paths call `db.inventory().casDecrement(...)`, service-counter paths call `casIncrementOccupancy(...)`, and only `"parking_space"` goes through the `ReservationLockEntity` held-lock check (`isExclusiveResourceType`). Incompatible `(reservationType, resourceType)` tuples are rejected at the use-case boundary with `VALIDATION` via `isCompatible(...)`. Cancel / timeout paths mirror the allocation: `db.inventory().increment(...)`, `db.inventory().decrementOccupancy(...)`, `parking.casSpaceStatus(..., "available")`.
