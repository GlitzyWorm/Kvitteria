# Design

## Context

See proposal.md for why. What shapes the approach:

- A receipt has no store name of its own. `Receipt.MerchantId` points to a `Merchant` row (`Id`, `Name`) shared by
  every receipt from that store. `Name` is `citext`, at most 200 characters, with a unique index, so `Netto` and
  `NETTO` are one store.
- `ReceiptIngestionService.ResolveMerchantIdAsync` is the only code that finds or creates a merchant. It is private,
  and saves the new row inside ingestion's transaction.
- `PATCH /receipts/{id}` already corrects `GrandTotal` and `PantTotal`, treats null as "unchanged" and returns the
  reloaded `ReceiptDto`. `MerchantId` is read by the duplicate check at ingestion and the `merchantId` list filter;
  everything else reads `Merchant.Name` through the navigation.
- In the app, `PickerSheet` in `core:presentation` already takes a `PickerSearch`: a text field above the rows, where the
  caller owns the query and filters. `ReceiptDetailViewModel` saves a picked category optimistically and rolls back on
  failure. The receipt list, Overview and Sort all reload on start.

## Goals / Non-Goals

**Goals:**
- One rule for turning a name into a merchant, shared by ingestion and correction.
- A rejected request changes nothing, whatever else it carried.

**Non-Goals:**
- Managing stores: renaming, merging or deleting them.
- Removing merchants that no receipt uses any more.

## Decisions

### The receipt is pointed at another merchant; the merchant is not renamed

Setting `Merchant.Name` would be simpler, but the row is shared: correcting one receipt that was misread as `Bilka`
would rename every correct Bilka receipt, and renaming to an existing store would break the unique index. So the
correction finds or creates a merchant and changes `Receipt.MerchantId`.

The consequence is that a spelling can't be changed by case alone: sending `netto` for a receipt at `NETTO` finds the
same row and leaves it as it is. Respelling a store is a change to every receipt it has, which is out of scope here.

### The existing PATCH is extended

`PatchReceiptDto` gains `string? Merchant`, named as in `ReceiptDto`. A separate `PUT /receipts/{id}/merchant` would add
a route with the same permission, response and errors. The rule stays "null is unchanged", so an older app that never
sends the field is unaffected.

The handler validates the name before assigning anything: trimmed, not empty, at most
`KvitteriaDbContext.MerchantNameMaxLength`, a public alias of `NameLength` like the existing `RawNameMaxLength`.

### The merchant lookup is shared and doesn't save

`ResolveMerchantIdAsync` becomes a static `Merchants.ResolveAsync(dbContext, name, ct)` in `Features/Receipts`, beside
`AliasLinking`, which was moved out of ingestion for the same reason. It returns the tracked existing `Merchant` or adds
a new one, and leaves saving to the caller.

- The endpoint then inserts the merchant and updates the receipt in one `SaveChanges`, which is one transaction, so a
  failure can't leave an unused merchant behind.
- Ingestion keeps its explicit transaction and its log line for a new merchant. EF generates the `Guid` key when the
  row is added, so the duplicate check can use the ID before anything is saved.

### A race on a new name is a 409

Two writers can both find no merchant and both insert it. The unique index decides, as for every other name here: the
endpoint uses `TrySaveChangesAsync` and answers 409, asking the member to try again, and the second attempt finds the
row. Retrying on the server would need the change tracker cleaned up, for a case a household will almost never hit.

### Stores are listed only while a receipt uses them

`GET /api/merchants` (`MerchantEndpoints`, mapped with the others) returns `List<MerchantDto(Guid Id, string Name)>` for
merchants with at least one receipt and a non-empty name, ordered by receipt count and then name.

- Merchant rows outlive their receipts, so listing the whole table would keep offering every misread name after it was
  corrected. The `Any` condition makes a misread store disappear by itself, with no cleanup job.
- Misread stores that receipts still use are listed. Ordering by use puts the real ones on top.
- It isn't paged: a household has tens of stores, and the picker filters them on the phone. It is ungated, like every
  other read.
- The correction still sends a name, not the chosen ID. A chosen store and a typed one then take the same path, and the
  name resolves to the same row either way.

### One picker for choosing and typing

A pencil beside the store heading opens `PickerSheet` with its search field. Typing narrows the list, and a row on top
offers the typed name when no store equals it. A dialog with a text field and suggestions below it was considered, but
it would build a second version of a component the app has, with a scrolling list inside a scrolling dialog.

- The rows come from a pure function, `storeRows(stores, query, useLabel)`, so the matching rules are tested on the JVM:
  trimmed, contains, root-locale lower-casing so `Æ`, `Ø` and `Å` match.
- Tapping a row saves, as in the category and meal pickers: the sheet closes, detail shows the name at once, and a
  failure restores the previous store with a message. A typed name is lost if saving fails; keeping the sheet open for
  it would need an error slot that `PickerSheet` doesn't have.
- `ReceiptRepository` gains `merchants()` and `correctMerchant(receiptId, name)`. The latter sends `PatchReceiptDto` with
  only the merchant set and updates the cache from the response, like `correctTotals`.
- Stores are fetched each time the picker opens rather than cached for the session, because corrections and new receipts
  change them. A failed fetch only changes the picker's empty text; typing doesn't depend on it.

## Risks / Trade-offs

- [A typo creates another store] → It is corrected the same way, and stops being listed once no receipt uses it.
- [Misread merchants stay in the table once no receipt uses them] → Accepted. Deleting a receipt leaves them too, and
  the list leaves them out.
- [Ingestion can now lose the race for a new merchant, which fails that intake] → The window is between one query and
  one insert of the same new name. The intake is recorded as failed and can be retried from Pipeline.
- [A new app against an older server: the unknown field is ignored and the PATCH answers 200 with the old store] → The
  app shows what the server returned, so the old name stays visible rather than a false success.
