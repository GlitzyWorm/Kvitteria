/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.navigation

import androidx.navigation3.runtime.NavKey
import assertk.assertThat
import assertk.assertions.containsExactly
import org.junit.jupiter.api.Test

class PopToTest {
    private data class Above(val name: String) : NavKey

    @Test
    fun `closes everything above the route`() {
        val stack = mutableListOf<NavKey>(MainRoute, Above("settings"), Above("licenses"))
        stack.popTo(MainRoute)
        assertThat(stack).containsExactly(MainRoute)
    }

    @Test
    fun `leaves a stack without the route alone`() {
        val stack = mutableListOf<NavKey>(Above("gate"))
        stack.popTo(MainRoute)
        assertThat(stack).containsExactly(Above("gate"))
    }
}
