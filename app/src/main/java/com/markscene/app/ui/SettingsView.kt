package com.markscene.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.markscene.app.BuildConfig
import com.markscene.app.R
import com.markscene.app.data.SettingsState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val PRIVACY_URL = "https://jeiel85.github.io/markscene-android/privacy/"

@Composable
fun SettingsView(model: DiaryViewModel, host: Host, onClose: () -> Unit) {
    val context = LocalContext.current
    val state by model.settings.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(model::export)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::restore)
    }
    fun leave(open: () -> Unit) {
        host.leavingForPicker()
        try {
            open()
        } catch (e: ActivityNotFoundException) {
            model.tell(R.string.no_app)
        }
    }
    SettingsPage(
        state, busy, onClose,
        // 켤 때와 끌 때 모두 본인인지 먼저 확인한다.
        onLock = { on -> host.checkLock { model.setLock(on) } },
        onHide = model.settings::setHideScreen,
        onExport = { leave { export.launch("MarkScene-${LocalDate.now()}.zip") } },
        onRestore = { leave { restore.launch(arrayOf("application/zip", "application/octet-stream")) } },
        onPrivacy = { leave { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) } }
    )
}

@Composable
fun SettingsPage(
    state: SettingsState,
    busy: Boolean,
    onClose: () -> Unit,
    onLock: (Boolean) -> Unit,
    onHide: (Boolean) -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onPrivacy: () -> Unit
) {
    val sheet = LocalSheet.current
    val last = state.lastBackupAt?.let { longDate(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()) }
    Box(Modifier.fillMaxSize().background(sheet.paper).testTag("settings"), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .statusBarsPadding().navigationBarsPadding().padding(bottom = 96.dp)
        ) {
            Row(Modifier.padding(start = 20.dp, end = 4.dp, top = 16.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings), Modifier.weight(1f).semantics { heading() }, style = Type.day, color = sheet.ink)
                PlainIcon(Icons.Rounded.Close, stringResource(R.string.close), onClose)
            }
            Toggle(stringResource(R.string.lock), stringResource(R.string.lock_about), state.lock, onLock)
            Toggle(stringResource(R.string.hide_screen), stringResource(R.string.hide_screen_about), state.hideScreen, onHide)
            Entry(
                stringResource(R.string.backup),
                if (last == null) stringResource(R.string.backup_never) else stringResource(R.string.backup_last, last),
                !busy, onExport
            )
            Entry(stringResource(R.string.restore), stringResource(R.string.restore_about), !busy, onRestore)
            Entry(stringResource(R.string.privacy), stringResource(R.string.privacy_about), true, onPrivacy)
            Text(
                "MarkScene ${BuildConfig.VERSION_NAME}", Modifier.padding(20.dp),
                style = Type.small, color = sheet.quiet
            )
        }
    }
}

@Composable
private fun Toggle(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val sheet = LocalSheet.current
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Words(title, about, Modifier.weight(1f).padding(end = 16.dp))
        Switch(
            on, null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = sheet.ink, checkedThumbColor = sheet.paper,
                uncheckedTrackColor = sheet.raised, uncheckedThumbColor = sheet.quiet, uncheckedBorderColor = sheet.quiet
            )
        )
    }
}

@Composable
private fun Entry(title: String, about: String, enabled: Boolean, onClick: () -> Unit) {
    Words(
        title, about,
        Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp)
    )
}

@Composable
private fun Words(title: String, about: String, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = Type.label, color = LocalSheet.current.ink)
        Text(about, Modifier.padding(top = 3.dp), style = Type.caption, color = LocalSheet.current.quiet)
    }
}
