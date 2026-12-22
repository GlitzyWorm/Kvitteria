/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.jelshoj.kvitteria.core.designsystem.KvButton
import dev.jelshoj.kvitteria.core.designsystem.KvButtonStyle
import dev.jelshoj.kvitteria.core.designsystem.KvCheckbox
import dev.jelshoj.kvitteria.core.designsystem.KvColors
import dev.jelshoj.kvitteria.core.designsystem.KvType
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.presentation.OnStart
import dev.jelshoj.kvitteria.core.presentation.UiText
import dev.jelshoj.kvitteria.core.presentation.toUiText
import dev.jelshoj.kvitteria.feature.notifications.domain.EnableError
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationState
import dev.jelshoj.kvitteria.feature.notifications.domain.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** Why enabling failed, or null when the blocked state already says it. */
fun EnableError.toUiText(): UiText? = when (this) {
    EnableError.Blocked -> null
    EnableError.NotSignedIn -> UiText.StringResource(R.string.notifications_not_signed_in)
    EnableError.ServerTooOld -> UiText.StringResource(R.string.notifications_server_too_old)
    is EnableError.Failed -> error.toUiText()
}

class NotificationsViewModel(private val notifications: Notifications) : ViewModel() {
    val state = notifications.state

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _error = MutableStateFlow<UiText?>(null)
    val error = _error.asStateFlow()

    fun refresh() {
        viewModelScope.launch { notifications.refreshState() }
    }

    fun enable() {
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            val result = notifications.enable()
            _error.value = (result as? Result.Error)?.error?.toUiText()
            _busy.value = false
        }
    }

    /** Turning the switch off leaves what is already posted for the member to dismiss. */
    fun disable() {
        viewModelScope.launch {
            _error.value = null
            notifications.disable(forget = false)
        }
    }

    fun onPermissionDenied() = notifications.onPermissionDenied()
}

private fun Context.mayPost(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/**
 * The switch Konto shows through its slot. It asks for the permission where Android requires it, and reads
 * the state again whenever the screen starts, so a change made in the system settings shows on return.
 */
@Composable
fun NotificationsSwitch(viewModel: NotificationsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val note = KvType.label.copy(color = KvColors.neutral500)

    OnStart(viewModel::refresh)

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.enable() else viewModel.onPermissionDenied()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KvCheckbox(
            checked = state == NotificationState.On,
            enabled = !busy,
            onCheckedChange = { on ->
                when {
                    !on -> viewModel.disable()
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.mayPost() ->
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> viewModel.enable()
                }
            },
        ) {
            BasicText(stringResource(R.string.notifications_switch), style = KvType.small)
        }

        if (state == NotificationState.Blocked) {
            BasicText(stringResource(R.string.notifications_blocked), style = KvType.small)
            KvButton(
                text = stringResource(R.string.notifications_open_settings),
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
                style = KvButtonStyle.Ghost,
            )
        }

        error?.let { BasicText(it.asString(), style = KvType.small) }
        BasicText(stringResource(R.string.notifications_note), style = note)
    }
}
