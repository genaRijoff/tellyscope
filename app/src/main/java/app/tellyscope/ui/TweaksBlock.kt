// SPDX-License-Identifier: GPL-3.0-only

package app.tellyscope.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.tellyscope.R
import app.tellyscope.adb.Tweak
import app.tellyscope.adb.Tweaks
import app.tellyscope.data.TvSettings
import app.tellyscope.data.TvTweaks
import app.tellyscope.data.resolve
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color

/**
 * Whole-TV settings and housekeeping. The two switches land in History with Undo; clearing
 * caches says up front what it keeps; a screenshot asks where to save it first.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TweaksBlock(ui: DeviceUi, actions: DeviceActions) {
    val tweaks = ui.tweaks
    var askDns by rememberSaveable { mutableStateOf(false) }
    val dnsOn = tweaks?.dnsHost != null
    if (ui.busy in TWEAK_BUSY) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    val dnsOk = tweaks?.dnsSupported != false
    // Short lines: the host while it's on; what it is while it's off. Turning it on explains it in full.
    SwitchRow(
        stringResource(R.string.tweaks_dns_title_short),
        if (!dnsOk) Copy.DNS_TOO_OLD.resolve() else tweaks?.dnsHost ?: stringResource(R.string.tweaks_dns_off_short),
        dnsOn,
        enabled = tweaks != null && dnsOk && ui.busy == null,
    ) { on ->
        if (on) askDns = true else actions.setDns(null)
    }
    val fast = tweaks?.animationScale == TvSettings.FAST
    if (fastAnimationsShown(tweaks)) {
        val animLine = if (fast) Copy.animationsState(tweaks?.animationScale).resolve() else stringResource(R.string.tweaks_animations_off_short)
        SwitchRow(Copy.ANIMATIONS_TITLE.resolve(), animLine, fast, enabled = tweaks != null && ui.busy == null) {
            actions.setFastAnimations(it)
        }
    }
    if (askDns) DnsDialog(onDismiss = { askDns = false }) { host -> askDns = false; actions.setDns(host) }
}

/** On Fire OS the row shows only while it's on, left from an older version, so it can be turned off (#356). */
internal fun fastAnimationsShown(tweaks: TvTweaks?) = tweaks?.fireOs != true || tweaks.animationScale == TvSettings.FAST

@Composable
private fun SwitchRow(title: String, state: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row toggles, not just the thumb: a bigger target, read as one switch by TalkBack.
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(state, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * Screenshot and Cache as two buttons over the Tweaks card, like the actions under the TV's name.
 * Clearing caches asks first, with what it keeps; the line under says protected video comes out black.
 */
@Composable
fun TweakActions(ui: DeviceUi, actions: DeviceActions) {
    val cachesOk = ui.tweaks?.cachesSupported != false
    var askCaches by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroAction(Copy.SCREENSHOT_TITLE.resolve(), TweakIcons.Screenshot, actions.screenshot, Modifier.weight(1f), enabled = ui.busy == null)
            HeroAction(stringResource(R.string.tweaks_cache_short), Icons.Default.Delete, { askCaches = true }, Modifier.weight(1f), enabled = cachesOk && ui.busy == null)
        }
        val note = if (cachesOk) Copy.SCREENSHOT_TEXT.resolve() else Copy.SCREENSHOT_TEXT.resolve() + " " + Copy.CACHES_TOO_OLD.resolve()
        Text(note, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (askCaches) AlertDialog(
        onDismissRequest = { askCaches = false },
        title = { Text(Copy.CACHES_TITLE.resolve()) },
        text = { Text(Copy.CACHES_TEXT.resolve()) },
        confirmButton = { Button(onClick = { askCaches = false; actions.clearCaches() }) { Text(Copy.CACHES_BUTTON.resolve()) } },
        dismissButton = { TextButton(onClick = { askCaches = false }) { Text(stringResource(R.string.screen_cancel)) } },
    )
}

private object TweakIcons {
    // Four corner brackets, a screen being captured. Absolute commands only (see RemoteIcons).
    val Screenshot = ImageVector.Builder("Screenshot", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString("M3 3H9V5H5V9H3Z M15 3H21V9H19V5H15Z M3 15H5V19H9V21H3Z M19 15H21V21H15V19H19Z").toNodes(), fill = SolidColor(Color.Black))
        .build()
}

/** AdGuard is filled in; any other DoT hostname works too. */
@Composable
private fun DnsDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var host by rememberSaveable { mutableStateOf(TvSettings.ADGUARD) }
    val valid = Tweaks.isHostname(host.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Copy.DNS_DIALOG.resolve()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Copy.DNS_TEXT.resolve())
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(Copy.DNS_FIELD.resolve()) },
                    singleLine = true,
                    isError = !valid,
                    supportingText = { if (!valid) Text(Copy.DNS_BAD.resolve()) },
                )
            }
        },
        confirmButton = { Button(onClick = { onConfirm(host.trim()) }, enabled = valid) { Text(Copy.DNS_CONFIRM.resolve()) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.screen_cancel)) } },
    )
}

/** [DeviceUi.busy] values that belong to this block. */
private val TWEAK_BUSY = Tweak.entries.map { it.name } + listOf(CLEARING, SCREENSHOT)
