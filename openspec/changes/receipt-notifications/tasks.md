# Tasks

## 1. Backend: activity cursor and endpoint

- [x] 1.1 Add `ActivityCursor` in `Features/Activity` (format `v1.`+ticks, strict parse, `Bound(now)` = now truncated to µs minus 30 s) with `Backend.Tests` covering round-trip, malformed values, truncation and the margin; verify `dotnet test Backend.Tests/Backend.Tests.csproj` passes
- [x] 1.2 Add `ActivityDto`, `ActivityReceiptDto` and `ActivityFailureDto` in `Backend/Contracts` (plus `ToDto` extensions where a model maps directly); verify the backend builds under `TreatWarningsAsErrors`
- [x] 1.3 Index `Receipt.CreatedAt` and `ReceiptIntake.FailedAt` in `KvitteriaDbContext` and add the migration with `dotnet ef migrations add ActivityIndexes --project Backend`; verify the migration contains only the two `CreateIndex` calls
- [x] 1.4 Add `ActivityEndpoints` with `GET /api/activity?since=`: no `since` → cursor only; 400 on a malformed cursor; receipts and still-failed intakes in `(since, bound]`, newest 20 each with omitted counts; per-receipt unassigned count and `Classify` with the tolerance read once; `UnassignedTotal`. Map it from `MapReceiptEndpoints` with `.WithName`, `.Produces<ActivityDto>` and `.ProducesProblem(400)`; verify the build
- [x] 1.5 Regenerate `docs/openapi/kvitteria.json` with `dotnet build Backend/Backend.csproj -p:GenerateOpenApi=true`; verify the diff shows only the new path and schemas
- [x] 1.6 Check the endpoint by hand against the compose stack with a token from `scripts/token.sh`: no `since` returns only a cursor; a new receipt (synthetic intake row) appears once and not again with the returned cursor; a failed intake appears, disappears after dismissal, and reappears after a retry that fails again; a garbage cursor answers 400
- [x] 1.7 Document the endpoint's purpose and the cursor rule (trailing margin, why one timestamp suffices, standing failures falling out of the stamps) in a new "Activity and notifications" section of `CLAUDE.md`; verify the section names `ActivityCursor` and the 30 s margin

## 2. Android: module, wire models and preferences

- [x] 2.1 Add `androidx.work:work-runtime-ktx` and `koin-androidx-workmanager` to `gradle/libs.versions.toml`, and create `feature/notifications/{domain,data,presentation}` with the convention plugins and MPL headers; verify `./gradlew spotlessCheck assembleDebug` passes
- [x] 2.2 In `domain`: `Activity` models, `ActivityFeed`, `NotificationPrefs` (enabled, cursor, address and auth user id binding) and the `Notifications` controller interface with `NotificationState` Off/On/Blocked; verify the module compiles
- [x] 2.3 In `data`: hand-written `@Serializable` DTOs with money through `MoneySerializer`, a `KtorActivityFeed` on `ApiHttpClient`, and DataStore-backed `NotificationPrefs`; add the three DTOs to `ContractTest`; verify `./gradlew test testDebugUnitTest` passes, including `ContractTest`
- [x] 2.4 Unit-test `KtorActivityFeed` with `MockEngine` (cursor passed through, 400/401/403/404 mapped to `ApiError`, decimal totals exact); verify the tests pass

## 3. Android: background check and notifications

- [x] 3.1 Create the `receipts` and `problems` channels in `KvitteriaApp.onCreate` with Danish names in `values/strings.xml` and English in `values-en/strings.xml`; verify both channels appear in the app's system notification settings on the AVD
- [x] 3.2 Write the notification builder: receipt text (merchant, `KrFormat` total, sort count omitted at zero), `Unreconciled` receipts and failures on `problems` (upload label localized from `Source`), ids derived from the receipt or intake id, a fixed summary id per channel with group counts including omitted items and `UnassignedTotal`. Put the text decisions in a pure function and test it on the JVM, covering zero lines, unreconciled routing, upload label and omitted counts
- [x] 3.3 Write `ActivityCheckWorker` (`CoroutineWorker` through Koin's `WorkerFactory`): skip when off or the binding mismatches, await the session store, read, then retry on network or 5xx, succeed silently on 401/404, disable and forget on 403, otherwise post and then save the cursor. Test it with fakes for each branch, including that the cursor is unchanged on failure and saved only after posting
- [x] 3.4 Implement the `Notifications` controller: `enable()` takes a fresh cursor with `read(null)`, stores it with the current address and auth user id, and enqueues unique periodic work (15 min, `CONNECTED`, `UPDATE`). `disable(forget)` cancels the work, clears prefs and cancels posted notifications. `state` derives Blocked from `areNotificationsEnabled()`. Test enable failure (switch stays off, 404 reads as server too old) and disable clearing everything

## 4. Android: app wiring, Konto and taps

- [x] 4.1 Add `POST_NOTIFICATIONS` to the manifest, and register the Koin modules and `KoinWorkerFactory` in `KvitteriaApp` (disabling WorkManager's default initializer); verify `assembleDebug` and that the worker is constructed on the AVD (`adb shell cmd jobscheduler run` or WorkManager's diagnostics broadcast)
- [x] 4.2 Add an app-scoped collector that calls `disable(forget = true)` when the session becomes null, the address changes, or the gate reaches its rejected state; unit-test it with fake flows
- [x] 4.3 Add a notifications slot to Konto in `feature/settings`, filled by the app with the switch: permission request on API 33+, the blocked state with a way to the app's notification settings, the failure message when enabling fails, and a state refresh on resume. Update its strings in both languages, and verify the Konto ViewModel tests still pass
- [x] 4.4 Add `PendingNotificationTarget` in `app`: `MainActivity` reads the target and auth user id from the intent (`onCreate` for a fresh start, and `onNewIntent`), and `MainShell` consumes it after a member resolves, dropping it for a different auth user and opening Sortér, the receipt, Pipeline failures or Kvitteringer. Unit-test the consume-and-drop rule

## 5. Integration check and documentation

- [x] 5.1 Run the end-to-end check on the AVD against a throwaway compose stack (per the Android e2e recipe): enable with a backlog (nothing posted); deliver a receipt by mail and force the check with `adb shell cmd jobscheduler run -f dev.jelshoj.kvitteria <job id>`; see one notification with the sort count, tap it to open Sortér; produce a failure and an unreconciled receipt and see both on `problems`; sign out and see notifications cleared and the work cancelled; deny the permission and see Konto blocked
- [x] 5.2 Document notifications for users in `README.md` (what is notified, that each phone opts in from Konto) and the delivery limits in `docs/troubleshooting.md` (up to 15 min or longer under Doze and standby buckets, manufacturer battery savers, and how to exempt the app); verify both files render and link correctly
- [x] 5.3 Add a "Notifications" subsection to the Android part of `CLAUDE.md` covering the read-post-save order and id-derived idempotency, the lifecycle collector, the pending target, and the Konto slot; verify the build-time checks (`spotlessCheck testDebugUnitTest test`, `dotnet test`, the OpenAPI check) all pass

## Workflow follow-up

- Archive the change once it is merged and the end-to-end check is recorded.
