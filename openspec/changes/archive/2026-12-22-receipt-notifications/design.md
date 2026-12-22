# Design

## Context

See proposal.md for why. The facts that shape the approach:

- `Receipt.CreatedAt` is stamped with `DateTime.UtcNow` in `ReceiptIngestionService` before the ingestion
  transaction commits. `ReceiptIntake.FailedAt` is stamped by `ReceiptIntakeStore.MarkFailedAsync`, cleared by
  `RequeueFailedAsync`, and put back to its *original* value by `RestoreFailedAsync` when a retry is refused.
  Neither column is indexed.
- Reconciliation is derived on read (`ReceiptReconciliation.Classify` with the tolerance read once per request).
  "Unassigned" means `CanonicalItemId == null`, which is how `GET /receipt-lines/unassigned/count` counts.
- The app holds the session in `SessionManager.session` (DataStore-backed, encrypted) and the server in
  `SessionManager.address`. `member` is only resolved by the gate, so it is null in a process started by
  WorkManager. `GoTrueSessionManager` serializes refreshes with a `Mutex`.
- A share already crosses from `MainActivity` to `MainShell` through `PendingCapture`, which waits until a member is
  resolved. Overview and Receipts get the capture action through a slot the app fills, so features don't depend on
  each other.
- The app has no WorkManager and no notification code. Min SDK is 26, and `POST_NOTIFICATIONS` is a runtime
  permission from API 33.

## Goals / Non-Goals

**Goals:**
- Exactly-once from the member's point of view. A receipt is notified once per phone, even if the process dies
  between posting and saving the cursor.
- No server state per device. The server can't tell how many phones are listening.
- The endpoint is the reusable part. A push path later would call the same query.

**Non-Goals:**
- Delivery faster than WorkManager's periodic floor, or exact timing.
- Notifying about anything other than stored receipts and failed intakes (members, updates, mailbox errors).
- An in-app notification history or per-channel settings inside the app. Android's channel settings cover muting.
- Suppressing notifications for receipts the member uploaded themselves.

## Decisions

### `GET /api/activity`, not a filter on `GET /api/receipts`
The answer mixes receipts and intakes and needs its own cursor semantics, so it gets its own route and file
(`ActivityEndpoints`), as an ungated read like every other read. Named "activity" because the server reports what
happened. Notifying is the client's business. *Alternative:* `GET /receipts?createdAfter=` plus
`GET /pipeline/failures?failedAfter=`. That's two requests, two cursors, and two places for the margin rule.

### The cursor is one trailing timestamp
Both watermarks are server-clock stamps, so one bound serves both. A request computes
`bound = truncate_to_µs(UtcNow) − 30 s` and selects rows with `since < stamp ≤ bound`, then returns `bound` as the
next cursor. On the wire it is an opaque string (`v1.` + ticks), parsed strictly, and a malformed value answers 400.

- **Half-open on one value needs no `Id` tie-breaker.** A row equal to the bound is taken now and excluded next time.
- **Truncated to microseconds** because Postgres stores microseconds. A bound with sub-microsecond ticks would make
  `≤ bound` and `> bound` disagree with what the row actually holds.
- **30 seconds** is far above an ingestion transaction (single reader, milliseconds) and invisible next to a
  15-minute check. It lives as a constant beside the parser and is covered by tests.
- **No `since`** answers `{ cursor: bound }` and nothing else.
- *Alternative:* `(CreatedAt, Id)` and `(FailedAt, Id)` pairs. They're needed only if rows are paged through,
  which the cap below makes unnecessary.

The rule lives in a pure helper (`ActivityCursor`: format, parse, bound) in `Features/Activity`, tested in
`Backend.Tests`. The endpoint only queries.

### Standing failures fall out of the stamps
Selecting `Status == Failed && since < FailedAt ≤ bound` already gives the spec's behaviour. A successful retry or a
dismissal leaves no failed row. A second failure gets a new `FailedAt`. A refused retry restores the old `FailedAt`,
which is behind the cursor. Nothing extra is stored.

### Cap at 20 each, newest first, still advancing
Each list is `ORDER BY stamp DESC, Id DESC LIMIT 20` with a `COUNT` for `ReceiptsOmitted`/`FailuresOmitted`. The
cursor still moves to `bound`, so a phone that was off for a month gets one grouped notification instead of a
flood, and never pages. Reconciliation is classified in memory for at most 20 rows. The unassigned count per
receipt is a correlated count in the projection, and `UnassignedTotal` is the same query as `/unassigned/count`.

### Wire shape
```
ActivityDto(string Cursor,
            List<ActivityReceiptDto> Receipts, int ReceiptsOmitted,
            List<ActivityFailureDto> Failures, int FailuresOmitted,
            int UnassignedTotal)
ActivityReceiptDto(Guid Id, string Merchant, decimal GrandTotal, int UnassignedLines, string Reconciliation)
ActivityFailureDto(Guid IntakeId, string Source, string Subject, string? Error)
```
`Source` is `IntakeSource` by name (`Mail`/`Upload`), so the app writes "upload" in its own language rather than the
server sending a label. Records go in `Contracts`, with `ToDto` extensions where a model maps directly, per
convention. `docs/openapi/kvitteria.json` is regenerated.

### Indexes on `Receipt.CreatedAt` and `ReceiptIntake.FailedAt`
They're cheap and make every check a range scan. They need one migration and no data change.

### App: `feature/notifications` with domain, data and presentation
- **domain**: `ActivityFeed` (`suspend fun read(since: String?): Result<Activity, ApiError>`), `NotificationPrefs`
  (enabled flag, cursor, and the server address and auth user id the cursor belongs to), and a `Notifications`
  controller interface (`enable()`, `disable()`, `state: StateFlow<NotificationState>`, where the state is
  Off/On/Blocked).
- **data**: the Ktor source on `ApiHttpClient`, hand-written DTOs added to `ContractTest`, and DataStore prefs.
- **presentation**: `ActivityCheckWorker` (`CoroutineWorker`), the notification builder, channel creation, and the
  Konto switch composable. Konto gets the switch through a slot the app fills, the way Overview gets the capture
  action, so `feature/settings` does not depend on `feature/notifications`.

### WorkManager: unique periodic work, Koin via `koin-androidx-workmanager`
`enqueueUniquePeriodicWork("activity-check", UPDATE, 15 min, NetworkType.CONNECTED)`. WorkManager persists the work
across reboots, which covers the "after restart" requirement with no boot receiver. Koin's `WorkerFactory` lets the
worker take `SessionManager`, `ActivityFeed` and prefs by constructor, keeping it testable with fakes.

### The worker's order: read, post, then save
1. If prefs are off, or the session or address doesn't match what the cursor belongs to, return success with no
   effect. The lifecycle below cleans up.
2. Wait for the session store's first value, since the process may be fresh, then `read(cursor)`.
3. On a network failure or 5xx, `Result.retry()` with the cursor untouched. On a 401, return success without
   notifying (the session manager has already decided whether the session lives). On a 403, disable and forget. On
   a 404 (a server rolled back to before this endpoint), return success without notifying.
4. Post the notifications, **then** save the cursor.

Notification ids derive from the receipt or intake id, so a crash between steps 4a and 4b reposts the same ids,
replacing rather than duplicating. That's how at-least-once delivery becomes exactly-once on screen.

### Channels, grouping and text
There are two channels, `receipts` and `problems`, created in `KvitteriaApp.onCreate` with localized names
(re-creating a channel updates its name after a language change). An `Unreconciled` receipt goes to `problems`
only. Each channel has a group key and a summary whose id is fixed per channel, so a new summary replaces the old
one. Amounts go through `KrFormat`, and merchant and subject are shown as household data, untranslated. Danish
strings live in `values/`, English in `values-en/`.

### Taps go through a pending target, like a share
The `PendingIntent` (immutable, one request code per target) opens `MainActivity` with a target (kind plus id) and
the auth user id it was posted for. `MainActivity` hands it to `PendingNotificationTarget` in `app`, and `MainShell`
consumes it once a member is resolved. It is dropped when the member's auth user differs. Kinds: `Sort`,
`Receipt(id)`, `Failures`, `Receipts`. These map onto the existing tab back stacks, and routes still carry IDs only.

### Lifecycle lives in the app, observing the session
An app-scoped collector on `SessionManager.session` and `address` calls `Notifications.disable(forget = true)`
whenever the session becomes null or the address changes. That cancels the unique work, clears cursor and binding,
and cancels posted notifications (`NotificationManagerCompat.cancelAll`). Sign-out, a rejected refresh and a server
change all pass through those flows, so no screen has to remember. The gate's 403 "rejected" state does the same.

### Enabling
`enable()` asks for permission on API 33+ through the Konto slot's launcher. When granted, it reads `read(null)` for a
fresh cursor, stores it with the current address and auth user id, and enqueues the work. If the fresh-cursor read
fails, the switch stays off and the failure is shown. `Blocked` is derived from
`NotificationManagerCompat.areNotificationsEnabled()` each time Konto resumes, so a revocation in system settings
shows up.

## Risks / Trade-offs

- **[Standby buckets and Doze stretch the interval, up to about a day for a rarely opened app]** → This is
  documented as a known limit. A notification tap moves the app back to an active bucket, so a household that
  sorts stays responsive.
- **[Manufacturer battery savers can stop WorkManager entirely]** → It's documented in `docs/troubleshooting.md`
  with the usual setting. Nothing in the app can fix it.
- **[The server clock jumps backwards past the cursor]** → Rows stamped before the jump catches up are skipped. That's
  rare on an NTP host. Accepted.
- **[A receipt stored in the 30 s before enabling is announced]** → It is genuinely new. Accepted.
- **[The worker refreshing a token in the background races a foreground refresh]** → Same process, same
  `GoTrueSessionManager` instance and `Mutex`. A worker in a fresh process has no foreground to race.
- **[Every check is an authenticated request against the 300/min API limit]** → It's one request per phone every 15+
  minutes. Negligible.
- **[`ContractTest` misses the new DTOs]** → Adding them to its list is a task.

## Migration Plan

The backend ships first and is additive. An older server answers 404 on `/api/activity`, and the app treats that like
the fresh-cursor read failing: the switch stays off, with a message that the server is too old. The migration only
adds indexes. Rolling back the server leaves the app's switch failing its checks quietly (404 → success, no
notification) until the server is updated again.
