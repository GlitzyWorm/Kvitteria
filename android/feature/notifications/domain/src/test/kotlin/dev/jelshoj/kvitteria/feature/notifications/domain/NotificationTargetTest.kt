/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.jupiter.api.Test

class NotificationTargetTest {
    @Test
    fun `every target survives the round trip`() {
        listOf(NotificationTarget.Sort, NotificationTarget.Receipt("r1"), NotificationTarget.Failures, NotificationTarget.Receipts)
            .forEach { target ->
                val (kind, id) = target.encode()
                assertThat(NotificationTarget.decode(kind, id)).isEqualTo(target)
            }
    }

    @Test
    fun `an unknown kind or a receipt without an id is nothing`() {
        assertThat(NotificationTarget.decode("elsewhere", null)).isNull()
        assertThat(NotificationTarget.decode(null, null)).isNull()
        assertThat(NotificationTarget.decode("receipt", null)).isNull()
        assertThat(NotificationTarget.decode("receipt", "")).isNull()
    }
}
