/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import dev.jelshoj.kvitteria.core.domain.ApiError
import dev.jelshoj.kvitteria.core.domain.DataError
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.receipt.ReconciliationState
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityReceipt
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationBinding
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class ActivityCheckTest {
    private val binding = NotificationBinding("v1.100", ADDRESS, "u1")
    private val activity = Activity(
        cursor = "v1.200",
        receipts = listOf(ActivityReceipt("r1", "Netto", BigDecimal("284.50"), 4, ReconciliationState.Reconciled)),
        receiptsOmitted = 0,
        failures = emptyList(),
        failuresOmitted = 0,
        unassignedTotal = 4,
    )

    private val sessions = FakeSessions(sessionFor("u1"))
    private val settings = FakeSettings()
    private val feed = FakeFeed(Result.Success(activity))
    private val prefs = FakePrefs(binding)
    private val notifications = FakeNotifications()
    private val poster = FakePoster().also { it.prefs = prefs }

    private fun check() = ActivityCheck(sessions, settings, feed, prefs, notifications, poster)

    @Test
    fun `reads since the stored cursor, posts, then saves the new cursor`() = runTest {
        assertThat(check().run()).isEqualTo(CheckOutcome.Done)

        assertThat(feed.asked).containsExactly("v1.100")
        assertThat(poster.posted.single().second).isEqualTo("u1")
        assertThat(poster.posted.single().first.single().tag).isEqualTo("r1")
        // Still the old cursor while posting: a crash before saving reads the same activity again.
        assertThat(poster.cursorWhenPosted).isEqualTo("v1.100")
        assertThat(prefs.binding?.cursor).isEqualTo("v1.200")
    }

    @Test
    fun `off does nothing at all`() = runTest {
        prefs.binding = null

        assertThat(check().run()).isEqualTo(CheckOutcome.Done)
        assertThat(feed.asked).isEmpty()
    }

    @Test
    fun `a fresh process loads the session and the address first`() = runTest {
        val fresh = FakeSessions(initial = null, stored = sessionFor("u1"))
        val freshSettings = FakeSettings(initial = null, stored = ADDRESS)

        ActivityCheck(fresh, freshSettings, feed, prefs, notifications, poster).run()

        assertThat(fresh.loads).isEqualTo(1)
        assertThat(feed.asked).containsExactly("v1.100")
    }

    @Test
    fun `a cursor for another server, another account or no session is left alone`() = runTest {
        ActivityCheck(sessions, FakeSettings("http://elsewhere"), feed, prefs, notifications, poster).run()
        ActivityCheck(FakeSessions(sessionFor("u2")), settings, feed, prefs, notifications, poster).run()
        ActivityCheck(FakeSessions(null), settings, feed, prefs, notifications, poster).run()

        assertThat(feed.asked).isEmpty()
        assertThat(notifications.disabled).isEmpty()
        assertThat(prefs.binding).isEqualTo(binding)
    }

    @ParameterizedTest
    @EnumSource(names = ["NO_INTERNET", "REQUEST_TIMEOUT", "TOO_MANY_REQUESTS", "SERVER_ERROR", "BAD_GATEWAY", "SERVICE_UNAVAILABLE"])
    fun `no connection or a failing server retries with the cursor unchanged`(kind: DataError.Network) = runTest {
        feed.answer = Result.Error(ApiError(kind))

        assertThat(check().run()).isEqualTo(CheckOutcome.Retry)
        assertThat(poster.posted).isEmpty()
        assertThat(prefs.binding).isEqualTo(binding)
    }

    @ParameterizedTest
    @EnumSource(names = ["UNAUTHORIZED", "NOT_FOUND"])
    fun `a rejected session or a server without the endpoint ends quietly`(kind: DataError.Network) = runTest {
        feed.answer = Result.Error(ApiError(kind))

        assertThat(check().run()).isEqualTo(CheckOutcome.Done)
        assertThat(poster.posted).isEmpty()
        assertThat(notifications.disabled).isEmpty()
        assertThat(prefs.binding).isEqualTo(binding)
    }

    @Test
    fun `no longer a member turns notifications off and forgets`() = runTest {
        feed.answer = Result.Error(ApiError(DataError.Network.FORBIDDEN))

        assertThat(check().run()).isEqualTo(CheckOutcome.Done)
        assertThat(notifications.disabled).containsExactly(true)
        assertThat(poster.posted).isEmpty()
    }

    @Test
    fun `switched off while the request was out posts nothing and saves nothing`() = runTest {
        prefs.duringNextLoad = { prefs.binding = null }

        assertThat(check().run()).isEqualTo(CheckOutcome.Done)
        assertThat(poster.posted).isEmpty()
        assertThat(prefs.binding).isNull()
    }

    @Test
    fun `nothing new still moves the cursor`() = runTest {
        feed.answer = Result.Success(activity.copy(receipts = emptyList(), unassignedTotal = 0))

        check().run()

        assertThat(poster.posted.single().first).isEmpty()
        assertThat(prefs.binding?.cursor).isEqualTo("v1.200")
    }
}
