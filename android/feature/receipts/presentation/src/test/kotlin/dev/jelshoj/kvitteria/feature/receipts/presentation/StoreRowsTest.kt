/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.receipts.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import dev.jelshoj.kvitteria.core.domain.receipt.Merchant
import dev.jelshoj.kvitteria.core.presentation.PickerRow
import org.junit.jupiter.api.Test

class StoreRowsTest {
    private val stores = listOf("Netto", "Bilka", "FØTEX").map { Merchant("id-$it", it) }

    private fun store(name: String) = PickerRow.Option(name, name)

    private fun use(name: String) = PickerRow.Option(name, "use")

    @Test
    fun `an empty query lists every store in the order given`() {
        assertThat(storeRows(stores, "", "use")).containsExactly(store("Netto"), store("Bilka"), store("FØTEX"))
    }

    @Test
    fun `a whitespace query lists every store and offers nothing`() {
        assertThat(storeRows(stores, "  ", "use")).containsExactly(store("Netto"), store("Bilka"), store("FØTEX"))
    }

    @Test
    fun `typing narrows the list under the offer to use the text`() {
        assertThat(storeRows(stores, "net", "use")).containsExactly(use("net"), store("Netto"))
    }

    @Test
    fun `a known store in another case and with spaces around it is not offered twice`() {
        assertThat(storeRows(stores, " nETTO ", "use")).containsExactly(store("Netto"))
    }

    @Test
    fun `Danish letters match in either case`() {
        assertThat(storeRows(stores, "føtex", "use")).containsExactly(store("FØTEX"))
    }

    @Test
    fun `no match leaves only the trimmed text`() {
        assertThat(storeRows(stores, " Løvbjerg ", "use")).containsExactly(use("Løvbjerg"))
    }

    @Test
    fun `without stores a typed name can still be used`() {
        assertThat(storeRows(emptyList(), "", "use")).isEmpty()
        assertThat(storeRows(emptyList(), "Netto", "use")).containsExactly(use("Netto"))
    }
}
