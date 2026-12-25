# Spec Delta

## ADDED Requirements

### Requirement: The store can be corrected
A member with `EditReceipts` SHALL be able to change a receipt's store by sending a name, alone or together with the
grand total and pant. A store left out SHALL be unchanged. The name SHALL be trimmed, non-blank and at most 200
characters. The response SHALL be the updated receipt.

#### Scenario: Correcting a misread store
- **WHEN** a member with `EditReceipts` sends the store name `Netto` for a receipt stored as `NETT0 VESTERBRO`
- **THEN** the returned receipt shows `Netto`, and its totals, lines and coverage are unchanged

#### Scenario: Found under the new name
- **WHEN** a receipt's store has been corrected
- **THEN** searching for the new name finds the receipt, and searching for the old name no longer matches it by store

#### Scenario: Store left out
- **WHEN** only a total is sent
- **THEN** the store is unchanged

#### Scenario: Blank or too long
- **WHEN** the name is only whitespace or longer than 200 characters
- **THEN** the request is rejected with a 400 problem response, and nothing sent with it is stored

#### Scenario: Missing permission
- **WHEN** a member without `EditReceipts` corrects the store
- **THEN** the request is rejected with a 403 response

#### Scenario: Unknown receipt
- **WHEN** the receipt does not exist
- **THEN** the request is rejected with a 404 problem response

#### Scenario: Duplicate flag
- **WHEN** a corrected store now matches, or no longer matches, another receipt with the same day and total
- **THEN** the possible-duplicate flag is not changed

### Requirement: A corrected store reuses the household's stores
Correcting a store SHALL link the receipt to the existing store with that name, ignoring case and keeping that store's
spelling, and SHALL create the store when there is none. It SHALL NOT change the store of any other receipt.

#### Scenario: Existing store in another case
- **WHEN** the household has the store `Netto` and a member sends `netto`
- **THEN** the receipt shows `Netto`, and no second store is created

#### Scenario: New store
- **WHEN** no store has the sent name
- **THEN** the store is created with the name as sent, and a later receipt from it is linked to the same store

#### Scenario: Other receipts from the wrong store
- **WHEN** two receipts share a misread store and one of them is corrected
- **THEN** the other keeps its store

### Requirement: The household's stores can be listed
Any active member SHALL be able to list the stores that at least one receipt belongs to, those with the most receipts
first and equal ones by name. A store without a name SHALL be left out.

#### Scenario: Most used first
- **WHEN** the household has ten receipts from `Netto` and two from `Bilka`
- **THEN** `Netto` is listed before `Bilka`

#### Scenario: Misread store no longer used
- **WHEN** the only receipt from a misread store has been corrected to another store
- **THEN** the misread store is no longer listed

#### Scenario: No receipts
- **WHEN** the household has no receipts
- **THEN** the list is empty

#### Scenario: Member without permissions
- **WHEN** an active member without `EditReceipts` lists the stores
- **THEN** the list is returned
