/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import dev.jelshoj.kvitteria.core.domain.ApiError
import dev.jelshoj.kvitteria.core.domain.DataError
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.EnableError
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationBinding
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationState
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class NotificationControllerTest {
    private val fresh = Activity("v1.500", emptyList(), 0, emptyList(), 0, 0)
    private val feed = FakeFeed(Result.Success(fresh))
    private val prefs = FakePrefs()
    private val sessions = FakeSessions(sessionFor("u1"))
    private val settings = FakeSettings()
    private val scheduler = FakeScheduler()
    private val poster = FakePoster()

    private val controller = NotificationController(feed, prefs, sessions, settings, scheduler, poster)

    @Test
    fun `enabling takes a fresh cursor, binds it and starts the check`() = runTest {
        assertThat(controller.enable()).isEqualTo(Result.Success(Unit))

        assertThat(feed.asked).containsExactly(null)
        assertThat(prefs.binding).isEqualTo(NotificationBinding("v1.500", ADDRESS, "u1"))
        assertThat(scheduler.scheduled).isEqualTo(1)
        assertThat(controller.state.value).isEqualTo(NotificationState.On)
    }

    @Test
    fun `a server without the endpoint reads as too old, and the switch stays off`() = runTest {
        feed.answer = Result.Error(ApiError(DataError.Network.NOT_FOUND))

        assertThat(controller.enable()).isEqualTo(Result.Error(EnableError.ServerTooOld))
        assertThat(prefs.binding).isNull()
        assertThat(scheduler.scheduled).isEqualTo(0)
        assertThat(controller.state.value).isEqualTo(NotificationState.Off)
    }

    @Test
    fun `any other failure is reported and stores nothing`() = runTest {
        val error = ApiError(DataError.Network.NO_INTERNET)
        feed.answer = Result.Error(error)

        assertThat(controller.enable()).isEqualTo(Result.Error(EnableError.Failed(error)))
        assertThat(prefs.binding).isNull()
        assertThat(scheduler.scheduled).isEqualTo(0)
    }

    @Test
    fun `without a session there is nothing to bind to`() = runTest {
        val signedOut = NotificationController(feed, prefs, FakeSessions(null), settings, scheduler, poster)

        assertThat(signedOut.enable()).isEqualTo(Result.Error(EnableError.NotSignedIn))
        assertThat(feed.asked).containsExactly()
    }

    @Test
    fun `android refusing to post blocks enabling`() = runTest {
        poster.allowed = false

        assertThat(controller.enable()).isEqualTo(Result.Error(EnableError.Blocked))
        assertThat(prefs.binding).isNull()
        assertThat(controller.state.value).isEqualTo(NotificationState.Blocked)
    }

    @Test
    fun `disabling cancels the check, forgets the cursor and clears what was posted`() = runTest {
        controller.enable()

        controller.disable(forget = true)

        assertThat(scheduler.cancelled).isEqualTo(1)
        assertThat(prefs.binding).isNull()
        assertThat(poster.cancelled).isEqualTo(1)
        assertThat(controller.state.value).isEqualTo(NotificationState.Off)
    }

    @Test
    fun `switching off leaves what was posted`() = runTest {
        controller.enable()

        controller.disable(forget = false)

        assertThat(prefs.binding).isNull()
        assertThat(poster.cancelled).isEqualTo(0)
    }

    @Test
    fun `never asked is off, not blocked`() = runTest {
        poster.allowed = false

        controller.refreshState()

        assertThat(controller.state.value).isEqualTo(NotificationState.Off)
    }

    @Test
    fun `a refused permission is blocked until Android allows it`() = runTest {
        poster.allowed = false
        controller.onPermissionDenied()
        controller.refreshState()
        assertThat(controller.state.value).isEqualTo(NotificationState.Blocked)

        poster.allowed = true
        controller.refreshState()
        assertThat(controller.state.value).isEqualTo(NotificationState.Off)
    }

    @Test
    fun `a permission revoked while on reads as blocked`() = runTest {
        controller.enable()
        poster.allowed = false

        controller.refreshState()

        assertThat(controller.state.value).isEqualTo(NotificationState.Blocked)
    }
}
