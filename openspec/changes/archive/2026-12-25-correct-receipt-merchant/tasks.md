# Tasks

## 1. Backend

- [x] 1.1 Move `ResolveMerchantIdAsync` out of `ReceiptIngestionService` to a static `Merchants.ResolveAsync(dbContext, name, ct)` in `Features/Receipts` that returns the tracked or newly added `Merchant` without saving, and use it from ingestion, keeping the transaction, the duplicate check and the "Registered new merchant" log line; verify `dotnet build` passes and that, on a running stack, ingesting one receipt from a new store and one from an existing store links both correctly and creates one merchant
- [x] 1.2 Add `string? Merchant` to `PatchReceiptDto` and a public `KvitteriaDbContext.MerchantNameMaxLength`; in `PATCH /receipts/{id}` answer 400 for a blank or over-200-character name before assigning anything, set the merchant through `Merchants.ResolveAsync`, save with `TrySaveChangesAsync` and answer 409 when it returns false, and declare `ProducesProblem` for 400 and 409; verify `dotnet build` and `dotnet test Backend.Tests/Backend.Tests.csproj` pass
- [x] 1.3 Verify by hand against a running stack with a token from `scripts/token.sh`: a new name creates a store; `netto` links to an existing `Netto` with its spelling; another receipt from the wrong store keeps it; a blank name sent with a new total answers 400 and leaves the total; a total alone keeps the store; `search` finds the receipt by the new name; a member without `EditReceipts` gets 403; an unknown receipt gets 404
- [x] 1.4 Add `MerchantDto(Guid Id, string Name)` with its `ToDto` extension and `GET /merchants` in a new `MerchantEndpoints`, mapped from `MapReceiptEndpoints`: merchants with a receipt and a non-empty name, by receipt count descending and then name, with `WithName` and `Produces`; verify by hand that the most used store comes first, that a misread store disappears once its only receipt is corrected, and that a member without `EditReceipts` gets the list
- [x] 1.5 Regenerate `docs/openapi/kvitteria.json` with `dotnet build Backend/Backend.csproj -p:GenerateOpenApi=true`; verify the diff shows only the `merchant` field and the 400 and 409 responses on `PatchReceipt`, and `GetMerchants` with `MerchantDto`
- [x] 1.6 Update the corrections paragraph in `CLAUDE.md`: `PATCH /receipts/{id}` also takes the store, which moves the receipt to another `Merchant` row rather than renaming the shared one, `Merchants.ResolveAsync` is shared with ingestion, and `GET /merchants` lists only stores a receipt uses; verify the named types and files exist

## 2. App data layer

- [x] 2.1 Add `merchants()` and `correctMerchant(receiptId, name)` to `ReceiptRepository`, a `Merchant` model in `core:domain`, `MerchantDto` and `merchant` on `PatchReceiptDto` in `core:data`, and the implementations in `KtorReceiptRepository`, with `correctMerchant` updating the cache from the response; add `MerchantDto` to `ContractTest` and update the fakes in `ReceiptsViewModelsTest` and `PipelineViewModelTest`; verify with `MockEngine` tests that a store correction sends only the merchant, that `correctTotals` sends a null merchant, that the cached receipt has the new store, and that a 409 keeps the old one, and that `ContractTest` passes

## 3. App screen

- [x] 3.1 Add the pure `storeRows(stores, query, useLabel)` in `feature/receipts`; verify with unit tests for an empty and a whitespace query, narrowing, a match that differs in case or surrounding spaces, `føtex` finding `FØTEX`, no match, and no stores
- [x] 3.2 Add the store picker's state and its open, query, pick and dismiss actions to `ReceiptDetailViewModel`, for `EditReceipts` only, loading the stores on open, saving optimistically and rolling back on failure; verify with ViewModel tests for choosing a store, using a typed name, choosing the current store sending nothing, a failed save restoring the old store with a message, a failed load still allowing a typed name, and no picker without the permission
- [x] 3.3 Add the pencil beside the store heading and the `PickerSheet` to `ReceiptDetailScreen`, with the strings in `values/strings.xml` (Danish) and `values-en/strings.xml`, including the empty text for no match and for stores that couldn't be loaded; verify `./gradlew spotlessCheck testDebugUnitTest test` passes

## 4. End to end

- [x] 4.1 On the AVD against a throwaway compose stack, correct one receipt by choosing a known store and another by typing a new name; verify that detail shows each at once, that the new name is offered the next time the picker opens, that the list, Overview and Sort show the corrected stores when opened again, that the rows stay reachable with the keyboard open, and that a long store name doesn't push the pencil off the screen

## Workflow follow-up

- After archiving, add the store to the Purpose sentence of `openspec/specs/receipts/correction/spec.md`, which lists what can be corrected.
