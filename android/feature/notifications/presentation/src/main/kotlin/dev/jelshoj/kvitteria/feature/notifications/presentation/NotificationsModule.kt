/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import dev.jelshoj.kvitteria.feature.notifications.domain.Notifications
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The lifecycle collector is the app's to wire, because the gate's rejections come from there. */
val notificationsPresentationModule = module {
    single<NotificationPoster> { AndroidNotificationPoster(androidContext()) }
    single<CheckScheduler> { WorkManagerCheckScheduler(androidContext()) }
    singleOf(::NotificationController) { bind<Notifications>() }
    factoryOf(::ActivityCheck)
    workerOf(::ActivityCheckWorker)
    viewModelOf(::NotificationsViewModel)
}
