# pipeline/activity-feed Specification

## Purpose

Tells a client what the pipeline produced since the client last asked, new receipts and failures still standing,
so a phone can notify the household without the server tracking any device.

## Requirements

### Requirement: Activity is read since a cursor
The system SHALL answer any active member with the receipts stored and the intakes that failed after a given cursor,
together with a new cursor that the next request continues from. A cursor SHALL be opaque to the client and SHALL
depend only on the server's clock.

#### Scenario: Something new
- **WHEN** a member asks with a cursor and a receipt was stored since
- **THEN** that receipt is in the answer, along with a new cursor

#### Scenario: Asking again with the new cursor
- **WHEN** a member asks again with the cursor from that answer
- **THEN** the same receipt is not returned a second time

#### Scenario: Nothing new
- **WHEN** nothing was stored and nothing failed since the cursor
- **THEN** the answer has no receipts and no failures, and carries a cursor

#### Scenario: Malformed cursor
- **WHEN** the cursor can't be read
- **THEN** the system answers 400

### Requirement: The first request starts from now
A request without a cursor SHALL return only a cursor for the present, with no receipts and no failures, so a client
that starts listening is never told about the backlog.

#### Scenario: Turning on
- **WHEN** a member asks without a cursor in a household with existing receipts and failures
- **THEN** the answer has a cursor and nothing else

### Requirement: Each new receipt carries its summary
Each returned receipt SHALL carry its id, merchant, grand total, the number of its lines with no canonical item, and
its reconciliation state as derived when the request is read.

#### Scenario: Lines to sort
- **WHEN** a new receipt has four lines that alias linking did not assign
- **THEN** it is returned with four unassigned lines

#### Scenario: Mismatched total
- **WHEN** a new receipt's figures do not reconcile and no difference is accepted
- **THEN** it is returned as `Unreconciled`

#### Scenario: Corrected before it was read
- **WHEN** a new receipt was corrected so it reconciles before the client asked
- **THEN** it is returned as `Reconciled`

### Requirement: Only standing failures are returned
A returned failure SHALL be an intake that failed after the cursor and is still failed when the request is read,
carrying its id, its label (the mail subject, or a marker that it was an upload) and its error.

#### Scenario: Retried successfully meanwhile
- **WHEN** an intake failed after the cursor and was retried into a receipt before the client asked
- **THEN** it is not returned as a failure

#### Scenario: Dismissed meanwhile
- **WHEN** an intake failed after the cursor and was dismissed before the client asked
- **THEN** it is not returned

#### Scenario: Failing again after a retry
- **WHEN** an intake already reported as failed is retried and fails again
- **THEN** the next request after that failure returns it again

#### Scenario: Retry refused by a full queue
- **WHEN** a retry is refused and the intake returns to failed with its original failure time
- **THEN** it is not returned again

### Requirement: The cursor trails the present
The cursor a response returns SHALL lie a fixed margin before the server's present, and a response SHALL include only
rows stamped at or before it. A row stored or failed during a slow transaction is then still returned by a later
request.

#### Scenario: Committed just after a request
- **WHEN** a receipt is stamped shortly before a request but committed just after it
- **THEN** a later request returns it

### Requirement: A long absence is capped
An answer SHALL contain at most the 20 newest receipts and the 20 newest failures, with how many of each were left
out, and its cursor SHALL still pass everything that was left out.

#### Scenario: Phone off for a month
- **WHEN** 45 receipts were stored since the cursor
- **THEN** the 20 newest are returned, 25 are reported as left out, and the next request starts after all 45

### Requirement: The household's sorting total is included
Every answer SHALL include how many lines in the household have no canonical item, counted the same way as the
unassigned line count.

#### Scenario: Total beside the new lines
- **WHEN** a new receipt adds four unassigned lines to eight already waiting
- **THEN** the answer reports 12
