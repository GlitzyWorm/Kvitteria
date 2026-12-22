# Proposal

## Why

A receipt arrives minutes after its mail, through a pipeline nobody watches, so the household only learns about it,
or about a failed or mismatched one, by opening the app. A notification on each member's phone closes that gap. Its
count of lines to sort turns it into a prompt to do the work.

## What Changes

- A new read endpoint, `GET /api/activity?since=<cursor>`, answers what happened since a cursor: new receipts
  with merchant, total, how many of their lines are unassigned and their reconciliation state; intakes that failed
  and are still failed; and the household's unassigned line total. The cursor is opaque and comes from the server,
  so the phone's clock never matters. Without `since` the endpoint answers only a cursor, so switching
  notifications on never announces the backlog. The server keeps no state per device.
- The Android app checks that endpoint in the background with WorkManager (periodic, at least 15 minutes,
  network required). It posts local notifications on two channels, new receipts and problems, grouped when one
  check finds several. Tapping one goes through the gate to Sort, the receipt, or the Pipeline failures.
- Every signed-in phone notifies on its own and keeps its own cursor. Every member with notifications on hears
  about every receipt in the household.
- Konto gets a notifications switch. Turning it on asks for the notification permission where Android requires
  it.
- The app-shell rule that the app never polls in the background is narrowed to allow this one check.
- Real push (UnifiedPush/ntfy) is out of scope. The endpoint is shaped so that a push path could reuse it later.

## Capabilities

### New Capabilities
- `pipeline/activity-feed`: the server's answer to what the pipeline produced since a cursor (new receipts,
  failures still standing, the unassigned total), including how the cursor behaves and its limits.
- `mobile/notifications`: the app's background check, what it notifies about, the channels and grouping, where a
  tap leads, and how it starts and stops with the session.

### Modified Capabilities
- `mobile/app-shell`: "Data is refreshed explicitly" no longer forbids all background polling. The notification
  check is the one exception.
- `mobile/settings`: Konto also shows the notifications switch.

## Impact

- **Backend**: a new `ActivityEndpoints` under `/api`, new DTOs in `Contracts`, an index on
  `Receipt.CreatedAt` (and on `ReceiptIntake.FailedAt`), one migration. `docs/openapi/kvitteria.json` is
  regenerated.
- **Android**: a new `feature/notifications` (domain, data, presentation), the `androidx.work` dependency,
  `POST_NOTIFICATIONS` in the manifest, a tap destination handed to `MainShell` the way `PendingCapture` hands
  over a share, a Konto row, Danish and English strings, and a `ContractTest` entry for the new wire models.
- **Docs**: README/`docs/` mention the notification and its delivery limits (Doze, standby buckets, manufacturer
  battery savers).
- No new service, environment variable, or permission on the server.
