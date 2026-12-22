# mobile/notifications Specification

## Purpose

Tells each member on their phone when a receipt has arrived, how much of it is left to sort, and when one failed
or doesn't add up, without the app being open and without a push service.

## Requirements

### Requirement: The app checks for activity in the background
While notifications are on and a session exists, the app SHALL check the server's activity in the background about
every 15 minutes, only with a network connection, and continue from the cursor it stored last. The check SHALL work
when the app has been closed, and after the phone restarts.

#### Scenario: Receipt arrives while the app is closed
- **WHEN** a receipt is stored while the app is closed and the phone has a connection
- **THEN** a later background check notifies about it without the app being opened

#### Scenario: No connection
- **WHEN** the phone is offline at check time
- **THEN** the check waits for a connection, and nothing is skipped when it runs

### Requirement: Each phone keeps its own place
The cursor SHALL be stored per installation, and only after the check's notifications were posted. A failed check
SHALL leave it unchanged, so nothing is announced twice or lost.

#### Scenario: Two phones
- **WHEN** a member has the app signed in on two phones with notifications on
- **THEN** both notify about the same new receipt

#### Scenario: Server unreachable
- **WHEN** a check fails because the server can't be reached
- **THEN** the next successful check notifies about everything since the stored cursor

### Requirement: New receipts are announced
A new receipt SHALL be notified on a "new receipts" channel with its merchant, its total, and how many of its lines
are left to sort, omitting the count when it is zero.

#### Scenario: Lines to sort
- **WHEN** a check finds a Netto receipt of 284,50 kr with four unassigned lines
- **THEN** a notification shows the merchant, the amount and that four lines are left to sort

#### Scenario: Fully sorted by aliases
- **WHEN** every line of a new receipt was assigned through aliases
- **THEN** the notification shows the merchant and amount without a sort count

### Requirement: Problems are announced separately
A new receipt that is `Unreconciled`, and a failure, SHALL be notified on a separate "problems" channel. A failure
SHALL show its label and say it could not be read; an unreconciled receipt SHALL say its total does not match.

#### Scenario: Mismatched total
- **WHEN** a check finds a new receipt in the `Unreconciled` state
- **THEN** it is notified on the problems channel and not on the new receipts channel

#### Scenario: Failed extraction
- **WHEN** a check finds a failure for the mail "Din kvittering fra Føtex"
- **THEN** the problems channel shows that this mail could not be read

#### Scenario: Muting one kind
- **WHEN** a member turns off the new receipts channel in Android's settings
- **THEN** problems are still notified

### Requirement: Several at once are grouped
When one check finds more than one item for a channel, the app SHALL group them with a summary. The summary SHALL
count the new receipts and include the household's total of lines to sort. Items the server left out SHALL be
counted in the summary.

#### Scenario: A mail poll brings three receipts
- **WHEN** a check finds three new receipts and the household has twelve lines to sort
- **THEN** one group summarizes three new receipts and twelve lines to sort, with each receipt expandable

### Requirement: A tap opens where the work is
Tapping a notification SHALL open the app through the usual gate and then show: Sortér for a new receipt with lines to
sort, the receipt for one without, the receipt for a mismatched total, and the Pipeline failures for a failure. A tap
on a group summary SHALL open Sortér when lines are waiting and Kvitteringer otherwise.

#### Scenario: Tapped while signed out
- **WHEN** a notification is tapped after the session ended
- **THEN** the app shows sign-in, and does not open the destination after a different member signs in

#### Scenario: Receipt deleted meanwhile
- **WHEN** the tapped receipt no longer exists
- **THEN** the receipt screen shows its not-found state

### Requirement: Notifications start and stop with the member
Turning notifications on SHALL take a fresh cursor from the server before the first check. Signing out, being
rejected by the household, or changing server SHALL stop the checks and forget the cursor.

#### Scenario: Turning on with a backlog
- **WHEN** a member turns notifications on in a household with receipts and failures
- **THEN** nothing is notified until something new happens

#### Scenario: Signing out
- **WHEN** a member signs out
- **THEN** no further checks run and no notification appears for that household

#### Scenario: Session expired in the background
- **WHEN** a background check finds the session rejected
- **THEN** the check stops without notifying, and the app asks for sign-in on its next open

### Requirement: Notifications need permission
Where Android requires permission to post notifications, turning notifications on SHALL ask for it. If it is denied,
notifications SHALL stay off, with the reason and a way to the system setting.

#### Scenario: Permission denied
- **WHEN** a member turns notifications on and denies the permission
- **THEN** the switch stays off and Konto says notifications are blocked in Android's settings

#### Scenario: Permission revoked later
- **WHEN** notifications are on and the permission is later revoked in Android's settings
- **THEN** Konto shows notifications as blocked
