# Proposal

## Why

A receipt's store can't be corrected. When no known chain is printed, extraction falls back to the name the model
read, which can be garbled, a street name or empty. A chain name printed elsewhere on the receipt can also win.
Totals and lines can already be corrected by hand; the store is stuck unless the receipt is deleted and read again,
and a wrong store makes the receipt hard to find and hides duplicates.

## What Changes

- **The store can be corrected** through `PATCH /api/receipts/{id}`, which gains an optional `merchant` name beside
  the grand total and pant. It needs `EditReceipts`, like the other corrections.
- **A correction moves one receipt.** The receipt is linked to the store with that name, ignoring case, and the store
  is created if the household has none. Other receipts keep the store they have.
- **The household's stores can be listed** through a new `GET /api/merchants`: the stores that have a receipt, most used
  first. It is a read, so it needs no permission.
- **The app** offers a store picker beside the name in receipt detail, for members with `EditReceipts`. It lists the
  known stores, narrows them as the member types, and accepts a typed name that isn't among them.

Out of scope:

- Renaming or merging a store across all its receipts.
- Teaching extraction the correction, so a later receipt with the same misreading needs its own.
- Offering chains the household has no receipt from. They can be typed.
- Correcting the purchase date.
- Changing the possible-duplicate flag, which stays as set when the receipt was stored, as for a corrected total.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `receipts/correction`: a stored receipt's store can be corrected, reusing an existing
  store or creating one, and the household's stores can be listed.
- `mobile/receipts`: receipt detail offers a picker for the store, which also takes a typed name.

## Impact

- **Backend:** `PatchReceiptDto`, `PATCH /receipts/{id}` in `ReceiptEndpoints`, a new `MerchantEndpoints` with
  `MerchantDto`, and the store lookup now private to
  `ReceiptIngestionService`, which moves out so both use it. No schema change, so no migration.
- **Contract:** `docs/openapi/kvitteria.json` regenerated: one new optional request field, 400 and 409 on the
  route, and the new `GET /api/merchants`. Existing clients are unaffected.
- **Android:** `core:domain` and `core:data` receipt repository, `feature/receipts` detail, Danish and English strings.
- **Docs:** the corrections paragraph in `CLAUDE.md`.
