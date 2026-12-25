# mobile/receipts Specification

## Purpose

Lets the household find any receipt, see what was bought, assign lines, record day coverage and correct
what extraction got wrong.

## Requirements

### Requirement: Receipts are listed newest first
The Kvitteringer tab SHALL show receipts newest first with date, merchant and total, loading more as the
list scrolls, and SHALL mark receipts in the `Unreconciled` state.

#### Scenario: Scrolling
- **WHEN** a member scrolls near the end of the list
- **THEN** the next page loads and is appended

#### Scenario: Unreconciled receipt
- **WHEN** a receipt did not reconcile
- **THEN** its row shows an unreconciled tag

#### Scenario: Accepted receipt
- **WHEN** a receipt's difference has been accepted
- **THEN** its row shows no unreconciled tag

### Requirement: Receipts can be searched and filtered
A search field SHALL query the server after typing pauses for 300 ms, and a segmented filter SHALL choose All
or Unreconciled. Both SHALL combine. Unreconciled SHALL show only receipts that still need attention.

#### Scenario: Searching
- **WHEN** a member types and pauses
- **THEN** one request is sent, and the list shows its results

#### Scenario: No matches
- **WHEN** nothing matches
- **THEN** the no-results message is shown

#### Scenario: Out-of-order responses
- **WHEN** an older search answers after a newer one
- **THEN** only the newest result is shown

#### Scenario: Accepted receipts filtered
- **WHEN** a member chooses Unreconciled
- **THEN** receipts whose difference was accepted are not shown

### Requirement: Detail shows the whole receipt
Detail SHALL show date, merchant, member, line count, total, pant, reconciliation state, a possible-duplicate mark
when flagged, the receipt's image when it has one, then the lines, then coverage. The state SHALL be Reconciled,
Accepted with its amount, member and time, or Unreconciled with the current difference. It SHALL paint at once from
the list's data and then refresh.

#### Scenario: Opening from the list
- **WHEN** a member opens a receipt
- **THEN** its content appears immediately and is replaced by the refreshed copy

#### Scenario: Line without an item
- **WHEN** a line has no canonical item
- **THEN** it says so, distinguishably from assigned lines

#### Scenario: Member unknown
- **WHEN** the receipt has no known member
- **THEN** the member part of the line is left out

#### Scenario: Opened by ID
- **WHEN** detail is opened from Overview or Pipeline with only an ID
- **THEN** it loads the receipt, with a loading state

#### Scenario: Receipt with an image
- **WHEN** a receipt came from an uploaded image
- **THEN** detail shows a thumbnail that opens the image full screen with zoom

#### Scenario: Image fails to load
- **WHEN** the image request fails
- **THEN** the thumbnail shows a retry, and the rest of detail is unaffected

#### Scenario: Possible duplicate
- **WHEN** a receipt is flagged as a possible duplicate
- **THEN** detail says so and opens the matching receipt on tap

#### Scenario: Accepted receipt
- **WHEN** a receipt's difference has been accepted
- **THEN** detail shows an Accepted tag distinct from Reconciled, with the amount, who accepted it, when, and the
  note if there is one

#### Scenario: Extraction warning
- **WHEN** an unreconciled receipt has a stored extraction warning
- **THEN** it is shown labelled as what extraction reported, not as the current difference

### Requirement: Lines can be assigned from detail
With `CategorizeLines`, each line SHALL have category and meal pickers, each with an explicit clear option.
A change SHALL show at once and roll back with a message if it fails.

#### Scenario: Assigning a category
- **WHEN** a member picks a category
- **THEN** the line shows it before the response arrives

#### Scenario: Request fails
- **WHEN** the request fails
- **THEN** the previous value returns and the failure is shown

#### Scenario: Meal cleared
- **WHEN** clearing a meal removes the last line carrying it
- **THEN** the receipt refreshes, so its coverage matches the server

#### Scenario: No permission
- **WHEN** a member lacks `CategorizeLines`
- **THEN** line values are shown read-only

### Requirement: Day coverage can be set
For meals that track days and appear on a line, coverage SHALL offer steppers from 0 to 31 and show the cost
per day. Tracking meals with no line SHALL be listed as blocked with the reason.

#### Scenario: Increasing days
- **WHEN** a member increases a meal's days
- **THEN** the new set is saved and the receipt refreshes

#### Scenario: Blocked meal
- **WHEN** a tracking meal has no line on the receipt
- **THEN** it has no stepper and the reason is shown

#### Scenario: Rapid taps
- **WHEN** a member taps a stepper several times quickly
- **THEN** the final value is what the server holds

### Requirement: Extracted figures can be corrected
With `EditReceipts`, a line SHALL open an editor for raw name, quantity, unit price and line total, accepting
a decimal comma. It SHALL also show the receipt's remaining difference once saved.

#### Scenario: Correcting a line
- **WHEN** a member corrects a line total on an unreconciled receipt
- **THEN** the line and the shown difference update

#### Scenario: Correction makes it add up
- **WHEN** a correction brings the difference within the tolerance
- **THEN** the refreshed receipt shows Reconciled

#### Scenario: Renaming links the line
- **WHEN** a member renames an unassigned line to a name the household has an alias for
- **THEN** the refreshed line shows its item, and the Sort badge updates

#### Scenario: Invalid number
- **WHEN** a field isn't a valid number
- **THEN** the field shows a localized error and nothing is sent

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** no editor is offered

### Requirement: Receipts can be deleted from detail
With `EditReceipts`, detail SHALL offer delete, which asks for confirmation because it can't be undone. A
successful delete SHALL return to the list without the receipt.

#### Scenario: Deleting a duplicate
- **WHEN** a member with `EditReceipts` confirms deleting a receipt
- **THEN** the app returns to the list and the receipt is gone from it

#### Scenario: Already deleted
- **WHEN** the delete answers 404
- **THEN** the server's message is shown and the app returns to the reloaded list

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** no delete is offered

### Requirement: Total and pant can be corrected from detail
With `EditReceipts`, detail SHALL offer an editor for the grand total and pant, accepting a decimal comma. A
successful save SHALL refresh the receipt.

#### Scenario: Correcting the pant
- **WHEN** a member corrects the pant on an unreconciled receipt
- **THEN** the receipt refreshes with the new pant and state

#### Scenario: Invalid number
- **WHEN** a field isn't a valid number
- **THEN** the field shows a localized error and nothing is sent

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** no editor is offered

### Requirement: Lines can be added from detail
With `EditReceipts`, detail SHALL offer adding a line with the line editor's fields. A successful add SHALL refresh
the receipt and the Sort badge.

#### Scenario: Adding a missed line
- **WHEN** a member adds a line
- **THEN** the receipt refreshes with the line, and the badge counts it if it is unassigned

#### Scenario: Blank name
- **WHEN** the name is empty
- **THEN** the field shows a localized error and nothing is sent

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** no add is offered

### Requirement: Lines can be deleted from detail
With `EditReceipts`, the line editor SHALL offer delete, which asks for confirmation because it can't be undone. A
successful delete SHALL refresh the receipt and the Sort badge.

#### Scenario: Deleting an invented line
- **WHEN** a member confirms deleting a line
- **THEN** the receipt refreshes without the line, with its coverage as the server holds it

#### Scenario: Only line
- **WHEN** the delete answers 409
- **THEN** the server's message is shown and the line stays

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** no delete is offered

### Requirement: A difference can be accepted from detail
With `EditReceipts`, an unreconciled receipt SHALL offer accepting its difference beside the difference, behind a
confirmation that names the amount and takes an optional note. An accepted receipt SHALL offer withdrawing it.

#### Scenario: Accepting
- **WHEN** a member confirms accepting a difference of 0,25 kr
- **THEN** the receipt shows Accepted, with the amount, the member and the time

#### Scenario: Difference changed meanwhile
- **WHEN** accepting answers 409
- **THEN** the server's message is shown and the receipt refreshes

#### Scenario: Withdrawing
- **WHEN** a member withdraws an acceptance
- **THEN** the receipt shows Unreconciled with its difference

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** neither action is offered

### Requirement: The store can be corrected from detail
With `EditReceipts`, detail SHALL offer a store picker, opened beside the store name, where a member either chooses one
of the household's stores or types a name. The choice SHALL show at once and roll back with a message if saving fails.

#### Scenario: Choosing a known store
- **WHEN** a member opens the picker and taps a store
- **THEN** the picker closes, detail shows that store, and the list shows it when the member returns

#### Scenario: Typing a new name
- **WHEN** a member types a name the household has no store for
- **THEN** the picker offers using the typed name, and tapping that corrects the receipt to it

#### Scenario: Choosing the current store
- **WHEN** a member taps the store the receipt already has
- **THEN** the picker closes and nothing is sent

#### Scenario: Save fails
- **WHEN** the request fails
- **THEN** the previous store returns and the failure is shown

#### Scenario: No permission
- **WHEN** a member lacks `EditReceipts`
- **THEN** no picker is offered

### Requirement: The store picker narrows as the member types
The picker SHALL open with every known store, the current one marked, and SHALL narrow to the stores containing the typed
text, ignoring case. Typing SHALL work when the stores can't be loaded.

#### Scenario: Narrowing
- **WHEN** a member types `net` and the household has `Netto` and `Bilka`
- **THEN** only `Netto` is listed, beside the offer to use `net`

#### Scenario: Typed name is a known store
- **WHEN** the typed text equals a known store, ignoring case and surrounding spaces
- **THEN** the store is listed and using the typed text is not offered separately

#### Scenario: Nothing typed
- **WHEN** the field is empty or only whitespace
- **THEN** every store is listed and using the typed text is not offered

#### Scenario: Stores can't be loaded
- **WHEN** loading the stores fails
- **THEN** the picker says so, and a typed name can still be used
