/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.receipts.presentation

import dev.jelshoj.kvitteria.core.domain.receipt.Merchant
import dev.jelshoj.kvitteria.core.presentation.PickerRow
import java.util.Locale

/**
 * The store picker's rows: the stores containing [query], in the order given, under a row labelled [useLabel]
 * that takes the typed name itself. That row is left out when a store already has the name. Lower-casing follows
 * the root locale, so `Æ`, `Ø` and `Å` match on every device.
 */
fun storeRows(stores: List<Merchant>, query: String, useLabel: String): List<PickerRow<String>> {
    val typed = query.trim()
    val wanted = typed.lowercase(Locale.ROOT)
    return buildList {
        if (typed.isNotEmpty() && stores.none { it.name.lowercase(Locale.ROOT) == wanted }) {
            add(PickerRow.Option(typed, useLabel))
        }
        stores.filter { wanted in it.name.lowercase(Locale.ROOT) }.forEach { add(PickerRow.Option(it.name, it.name)) }
    }
}
