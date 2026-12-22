/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationLifecycleTest {
    private val sessions = FakeSessions(null)
    private val settings = FakeSettings(initial = null)
    private val notifications = FakeNotifications()
    private val rejections = MutableSharedFlow<Unit>()

    private fun TestScope.start() =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            NotificationLifecycle(sessions, settings, notifications, rejections).run()
        }

    @Test
    fun `loading the session and the address is not a change`() = runTest {
        start()

        settings.address.value = ADDRESS
        sessions.session.value = sessionFor("u1")

        assertThat(notifications.disabled).isEmpty()
    }

    @Test
    fun `signing out forgets`() = runTest {
        sessions.session.value = sessionFor("u1")
        start()

        sessions.session.value = null

        assertThat(notifications.disabled).containsExactly(true)
    }

    @Test
    fun `a refreshed token for the same account is not a change`() = runTest {
        sessions.session.value = sessionFor("u1")
        start()

        sessions.session.value = sessionFor("u1").copy(refreshToken = "rotated")

        assertThat(notifications.disabled).isEmpty()
    }

    @Test
    fun `another account forgets`() = runTest {
        sessions.session.value = sessionFor("u1")
        start()

        sessions.session.value = sessionFor("u2")

        assertThat(notifications.disabled).containsExactly(true)
    }

    @Test
    fun `changing server forgets`() = runTest {
        settings.address.value = ADDRESS
        start()

        settings.address.value = "http://elsewhere"

        assertThat(notifications.disabled).containsExactly(true)
    }

    @Test
    fun `the gate's rejection forgets`() = runTest {
        start()

        rejections.emit(Unit)

        assertThat(notifications.disabled).containsExactly(true)
    }
}
