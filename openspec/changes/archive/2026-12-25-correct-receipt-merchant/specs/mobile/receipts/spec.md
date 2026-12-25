# Spec Delta

## ADDED Requirements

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
