/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.navigation

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationTarget
import org.junit.jupiter.api.Test

class PendingNotificationTargetTest {
    private val pending = PendingNotificationTarget()

    @Test
    fun `nothing pending opens nothing`() {
        assertThat(pending.consume("u1")).isNull()
    }

    @Test
    fun `the same account opens it, once`() {
        pending.set(NotificationTarget.Receipt("r1"), "u1")

        assertThat(pending.consume("u1")).isEqualTo(NotificationTarget.Receipt("r1"))
        assertThat(pending.consume("u1")).isNull()
    }

    @Test
    fun `it waits while nobody is resolved`() {
        pending.set(NotificationTarget.Sort, "u1")

        assertThat(pending.consume(null)).isNull()
        assertThat(pending.pending.value).isNotNull()
        assertThat(pending.consume("u1")).isEqualTo(NotificationTarget.Sort)
    }

    @Test
    fun `another account drops it`() {
        pending.set(NotificationTarget.Failures, "u1")

        assertThat(pending.consume("u2")).isNull()
        assertThat(pending.pending.value).isNull()
        assertThat(pending.consume("u1")).isNull()
    }

    @Test
    fun `a newer tap replaces an older one`() {
        pending.set(NotificationTarget.Sort, "u1")
        pending.set(NotificationTarget.Receipts, "u1")

        assertThat(pending.consume("u1")).isEqualTo(NotificationTarget.Receipts)
    }
}
