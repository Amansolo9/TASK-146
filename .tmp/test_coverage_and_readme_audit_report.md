# Test Coverage Audit

## Project Type Detection
- Declared at top of README: `Project type: android`.
- Evidence: `repo/README.md:1`.
- Effective project type: **android**.

## Backend Endpoint Inventory
Strict endpoint definition requires HTTP `METHOD + PATH` routes.

- HTTP routes discovered: **none**.
- Total endpoints: **0**.
- Evidence:
  - Offline/no-server architecture declared: `repo/README.md:7-11`.
  - Static scan shows no route/controller HTTP definitions.

## API Test Mapping Table

| Endpoint (METHOD + PATH) | Covered | Test Type | Test Files | Evidence |
|---|---|---|---|---|
| _None discovered_ | no | non-HTTP integration/UI | `tests/api_tests/**/*.java` | Use-cases/Room/UI are tested directly (e.g., `ReservationFlowTest.java:47-53`, `ui/CreateReservationUiTest.java:30-40`) |

## API Test Classification

### 1) True No-Mock HTTP
- **None** (no HTTP API surface).

### 2) HTTP with Mocking
- **None**.

### 3) Non-HTTP (unit/integration without HTTP)
- **33/33 API test files** are Android instrumentation/integration/UI tests.
- Evidence: AndroidJUnit4 across suite; ActivityScenario/Espresso and Room-backed tests present, e.g.:
  - `repo/tests/api_tests/com/eaglepoint/campus/ui/LoginActivityE2ETest.java:25,32-41`
  - `repo/tests/api_tests/com/eaglepoint/campus/ui/CreateReservationUiTest.java:24,30-40`
  - `repo/tests/api_tests/com/eaglepoint/campus/ReservationFlowTest.java:29,47-53`

## Mock Detection (Strict)
Detected test double usage:
- Manual in-memory DAO stub in unit tests:
  - `repo/tests/unit_tests/com/eaglepoint/campus/ScopePolicyTest.java:24-41`

Not detected:
- No Mockito / `jest.mock` / `vi.mock` / `sinon.stub` in test tree scan.
- UI helper explicitly states real DB/no mocking:
  - `repo/tests/api_tests/com/eaglepoint/campus/ui/UiTestBase.java:8`.

## Coverage Summary
- Total endpoints: **0**
- Endpoints with HTTP tests: **0**
- Endpoints with true no-mock HTTP tests: **0**
- HTTP coverage %: **N/A (offline app, no HTTP API)**
- True API coverage %: **N/A (offline app, no HTTP API)**

## Unit Test Summary

### Backend Unit Tests
Files:
- `tests/unit_tests/com/eaglepoint/campus/CsvTest.java`
- `tests/unit_tests/com/eaglepoint/campus/AesExporterTest.java`
- `tests/unit_tests/com/eaglepoint/campus/ChargebackCalculatorTest.java`
- `tests/unit_tests/com/eaglepoint/campus/FuzzySearchTest.java`
- `tests/unit_tests/com/eaglepoint/campus/ScopePolicyTest.java`

Covered backend modules (unit + instrumentation):
- Reservation lifecycle/auth/security/scope/query flows.
- Asset governance/query, parking query, reporting/KPI, ops board, print queue, settlement, sensitive export, space history.
- Evidence for key modules:
  - `KpiUseCaseTest.java:35-40,59-64`
  - `AssetGovernanceTest.java:42-57`
  - `ParkingQueryTest.java:35-57`
  - `SpaceHistoryRecorderTest.java:30-56`

Important backend modules not tested:
- No clear critical untested core use-case module found by static evidence.

### Frontend Unit Tests (Android UI/VM)
- Frontend/mobile tests are **present**.
- Framework/tools detected: AndroidJUnit4, ActivityScenario, Espresso.
- Files include:
  - `ui/LoginActivityE2ETest.java`
  - `ui/MainActivitySessionGateTest.java`
  - `ui/MainActivityNavTest.java`
  - `ui/ReservationListUiTest.java`
  - `ui/ReservationDetailUiTest.java`
  - `ui/CreateReservationUiTest.java`
  - `ui/ParkingActivityUiTest.java`
  - `ui/MasterDataActivityUiTest.java`
  - `ui/OpsBoardActivityUiTest.java`
  - `ui/ReportsActivityUiTest.java`
  - `ui/ReservationsViewModelTest.java`

Covered components/modules:
- `LoginActivity`, `MainActivity`, `ReservationListActivity`, `ReservationDetailActivity`, `CreateReservationActivity`, `ParkingActivity`, `MasterDataActivity`, `OpsBoardActivity`, `ReportsActivity`, `ReservationsViewModel`.

Mandatory verdict:
- **Frontend unit tests: PRESENT**.

Important frontend components/modules not tested:
- No major UI module from the primary activity/viewmodel surface appears untested.

### Cross-Layer Observation
- Testing is now balanced: strong domain/integration coverage plus broad UI instrumentation coverage.

## API Observability Check
- HTTP observability (method/path/request/response): **N/A** (no HTTP layer).
- Non-HTTP observability is strong: tests show concrete inputs and assertions on state/results.

## Test Quality & Sufficiency
- Success/failure/edge/validation/authz/concurrency paths are well represented.
- Assertions are meaningful (error codes, persisted state, transitions, UI element visibility).
- Over-mocking risk is low.

`run_tests.sh` check:
- Docker path present: `repo/run_tests.sh:111-130`.
- Local SDK/Gradle path still present: `repo/run_tests.sh:65-96,139-143`.
- Per strict rule: local dependency path remains a flagged item.

## End-to-End Expectations
- Fullstack FE↔BE requirement: not applicable.
- Android E2E expectation: substantially met via expanded Activity/UI tests.

## Tests Check
- Static inspection only: yes.
- No code/tests/scripts executed: yes.

## Test Coverage Score (0-100)
**95/100**

## Score Rationale
- No HTTP-related deduction applied (offline architecture, no HTTP API by design).
- Major prior gaps are closed: broad UI coverage and previously missing use-case coverage are now present.
- Remaining deduction is primarily for mixed Docker/local execution mode in `run_tests.sh` under strict Docker-contained preference.

## Key Gaps
1. `run_tests.sh` still allows local SDK execution path in addition to Docker under strict mode.

## Confidence & Assumptions
- Confidence: **high**.
- Assumption: endpoint coverage metrics are not applicable where no HTTP API exists by design.

---

# README Audit

## README Location
- `repo/README.md` exists: **PASS**.

## High Priority Issues
- None.

## Medium Priority Issues
- README still documents optional local build path (`./gradlew assembleDebug`) alongside Docker, which may conflict with strictest Docker-only interpretations.

## Low Priority Issues
- None material.

## Hard Gate Failures
- **None detected**.

## Hard Gates Status
- Formatting/readability: PASS.
- Startup instructions (Android): PASS.
  - Docker build: `repo/README.md:19-24`
  - Emulator/device/app launch: `repo/README.md:38-70`
- Access method: PASS (`repo/README.md:38-70`).
- Verification method: PASS (`repo/README.md:98-126`).
- Environment rules: PASS (no npm/pip/apt/manual DB setup instructions in README).
- Demo credentials with auth roles: PASS (`repo/README.md:85-90`), aligned to seeded users in code (`repo/app/src/main/java/com/eaglepoint/campus/CampusApp.java:42-45`).

## README Verdict
**PASS**
