package com.jemcik.jemrec.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import androidx.annotation.PluralsRes
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jemcik.jemrec.R
import com.jemcik.jemrec.Words
import com.jemcik.jemrec.calls.CallRules
import com.jemcik.jemrec.calls.VoipApps
import com.jemcik.jemrec.playback.PlayThrough
import com.jemcik.jemrec.recordings.FileNames
import com.jemcik.jemrec.recordings.RecordingQuality
import com.jemcik.jemrec.recordings.Retention
import com.jemcik.jemrec.recordings.Trash
import com.jemcik.jemrec.setup.Setup
import com.jemcik.jemrec.system.AutoStart
import com.jemcik.jemrec.ui.theme.JemRecColors
import com.jemcik.jemrec.ui.theme.LocalLookChoice
import com.jemcik.jemrec.ui.theme.lookMono
import com.jemcik.jemrec.words

/** Which of Settings' dialogs is open. Saved by name, so a rotation keeps it. */
private enum class SettingsDialog { FOLDER, FILE_NAMES, QUALITY, OLD, SHORT, TRACKING_OFF, PLAY_THROUGH }

/**
 * The things that are not the answer to "would a call be recorded right now".
 *
 * ONE SCREEN THAT CAN BE READ AT A GLANCE. It was fourteen cards, each a
 * paragraph with its control somewhere inside, about eight screens of
 * scrolling with the current values buried in the prose. Now it is Android's
 * settings list (source.android.com/docs/core/settings/settings-guidelines):
 * four groups, every row its name and what it is set to, a switch where on and
 * off is the whole question, and anything longer one tap away - a dialog for a
 * choice, a screen of its own (Whose calls to record, Messenger calls,
 * Diagnostics) where the explanation is worth keeping, in a footer there.
 *
 * Configuration only. Deleting recordings briefly lived here and should not
 * have: settings are where you change how the app behaves, not where you act
 * on its contents. Recently deleted is reached from here, beside the
 * auto-delete rules that fill it, because it is somewhere you go now and then
 * to take something back - not part of the list you use every day.
 */
@Composable
fun SettingsScreen(
    state: UiState,
    vm: MainViewModel,
    askForCallLog: () -> Unit,
    pickFolder: (android.net.Uri?) -> Unit,
    modifier: Modifier = Modifier,
) {

    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val words = words()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    // Read with the rest of the state, on IO (Reading): both mean resolving
    // a dozen activities through the package manager.
    val autoStart = state.autoStartLabel
    // The row a tap elsewhere sends the user to brought into view: at its
    // top Settings showed nothing of it (review round 9).
    val spots = remember { SettingsSpot.entries.associateWith { BringIntoViewRequester() } }
    // Once the row is drawn - the background's only on a phone with such a
    // screen, its name read on IO, which may land after the tap - and laid
    // out: asked before the first layout, the request does nothing (review
    // round 10; the narrowing row waits a frame the same way).
    androidx.compose.runtime.LaunchedEffect(state.settingsSpot, autoStart) {
        val spot = state.settingsSpot
        if (spot != null && (spot != SettingsSpot.BACKGROUND || autoStart != null)) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { spots.getValue(spot).bringIntoView() }
            vm.spotShown()
        }
    }
    // Left before then - no such screen on this phone: not revealed the
    // next time Settings opens.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.spotShown() } }


    if (state.confirmingReset) {
        AlertDialog(
            onDismissRequest = vm::cancelReset,
            title = { Text(stringResource(R.string.start_fresh_title)) },
            text = {
                Text(startFreshWords(handsBack = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU, words))
            },
            confirmButton = {
                TextButton(onClick = { haptics.confirm(); vm.confirmReset() }) { Text(stringResource(R.string.start_fresh)) }
            },
            dismissButton = { TextButton(onClick = vm::cancelReset) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    when (dialog) {
        SettingsDialog.FOLDER -> FolderDialog(
            state,
            change = { dialog = null; pickFolder(vm.folderPickerStart()) },
            useDefault = { dialog = null; vm.useDefaultFolder() },
            dismiss = { dialog = null },
        )
        SettingsDialog.FILE_NAMES -> FileNamesDialog(
            state, vm,
            allow = askForCallLog,
            chooseHonorFolder = { pickFolder(FileNames.honorFolderUri) },
            dismiss = { dialog = null },
        )
        SettingsDialog.QUALITY -> ChoiceDialog(
            title = stringResource(R.string.quality_title),
            intro = stringResource(R.string.quality_intro),
            choices = RecordingQuality.entries,
            selected = state.quality,
            label = { qualityLabel(it, words) },
            detail = { qualityDetail(it, words) },
            detailIsExample = false,
            onChoose = vm::setQuality,
            onDismiss = { dialog = null },
        )
        SettingsDialog.OLD -> ChoiceDialog(
            title = stringResource(R.string.auto_delete_old_title),
            intro = pluralStringResource(R.plurals.kept_and_trash, Trash.DAYS, Trash.DAYS),
            choices = Retention.AGE_CHOICES,
            selected = state.autoDeleteAfterDays,
            label = { ageChoice(it, words) },
            onChoose = { vm.setAutoDelete(afterDays = it) },
            onDismiss = { dialog = null },
            enabled = !state.busy,
        )
        SettingsDialog.SHORT -> ChoiceDialog(
            title = stringResource(R.string.auto_delete_short_title),
            intro = pluralStringResource(R.plurals.kept_and_trash, Trash.DAYS, Trash.DAYS),
            choices = Retention.SHORT_CHOICES,
            selected = state.autoDeleteShorterThan,
            label = { shortSummary(it, words) },
            onChoose = { vm.setAutoDelete(shorterThan = it) },
            onDismiss = { dialog = null },
            enabled = !state.busy,
        )
        SettingsDialog.PLAY_THROUGH -> ChoiceDialog(
            title = stringResource(R.string.play_recordings_title),
            intro = stringResource(R.string.play_recordings_intro),
            choices = PlayThrough.entries.filter { it != PlayThrough.LOUDSPEAKER_AND_EAR || state.raiseAvailable },
            selected = state.playThrough.takeIf { it != PlayThrough.LOUDSPEAKER_AND_EAR || state.raiseAvailable }
                ?: PlayThrough.LOUDSPEAKER,
            label = { playThroughLabel(it, state.raiseAvailable, words) },
            detail = { playThroughDetail(it, words) },
            detailIsExample = false,
            onChoose = vm::setPlayThrough,
            onDismiss = { dialog = null },
        )
        // Exact call tracking switched off with the answering machine on: the
        // machine goes off with it, and did without a word (the user found it,
        // 2026-10-24). Asked first - Material's dialog "to provide
        // confirmation of a choice before committing to it" - with the
        // question itself as the headline and a confirm named for what it
        // does. Cancel leaves both on.
        SettingsDialog.TRACKING_OFF -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.tracking_off_title)) },
            text = {
                Text(stringResource(R.string.tracking_off_text))
            },
            confirmButton = {
                TextButton(onClick = { haptics.confirm(); dialog = null; vm.setCallTracking(false) }) { Text(stringResource(R.string.tracking_off_both)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
        null -> Unit
    }

    Column(modifier) {

        // Only while it is worth offering. Once granted there is nothing to
        // do here, and the recordings list shows the result better than a
        // settings row saying "on" ever could.
        if (!state.canReadCallLog) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.call_log_offer_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.settings_call_log_offer),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FilledTonalButton(
                        onClick = { haptics.tap(); askForCallLog() },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text(stringResource(R.string.action_allow)) }
                }
            }
        }

        // The four settings the header marks carry its mark here, where their
        // icon would be: one function decides both (headerMark).
        val answer by vm.answer.state.collectAsState()
        // Phone calls off is said by its own row, not in the messengers' mark
        // ("MSG ONLY", too wide for it) nor by the mode's, set all the same.
        val headerFacts = rowMarks(state, answer.enabled)
        val status = rowStatus(state)
        SettingsGroup(stringResource(R.string.group_recording)) {
            row {
                SwitchRow(
                    title = stringResource(R.string.automatic_title),
                    summary = stringResource(if (state.automatic) R.string.automatic_on else R.string.automatic_off),
                    mark = headerMark(Marked.MODE, headerFacts, status),
                    checked = state.automatic,
                    onCheckedChange = vm::setAutomatic,
                )
            }
            // Ask first's, under what turns it on (CallButton). With Android's
            // permission gone it reads on, and says it is not shown: off puts
            // the words away, and on again asks for it. On, it is here in
            // Automatic recording too: its permission is, until it is off.
            if (!state.automatic || state.callButton) {
                val refused = state.callButton && !state.automatic && state.overlayAllowed == false
                row {
                    Box(Modifier.bringIntoViewRequester(spots.getValue(SettingsSpot.RECORD_BUTTON))) {
                        SwitchRow(
                            title = stringResource(R.string.call_button_title),
                            summary = stringResource(
                                when {
                                    !state.callButton -> R.string.call_button_off
                                    state.automatic -> R.string.call_button_automatic
                                    refused -> R.string.call_button_refused
                                    else -> R.string.call_button_on
                                },
                            ),
                            summaryColor = if (refused) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            icon = SettingsIcons.RecordButton,
                            checked = state.callButton,
                            onCheckedChange = vm::setCallButton,
                        )
                    }
                }
            }
            row {
                val phone = phoneCallsSummary(state, answer.enabled, words)
                Box(Modifier.bringIntoViewRequester(spots.getValue(SettingsSpot.PHONE_CALLS))) {
                    SwitchRow(
                        title = stringResource(R.string.phone_calls_title),
                        summary = phone.text,
                        summaryColor = if (phone.nothing) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        icon = SettingsIcons.Dialpad,
                        checked = state.phoneCalls,
                        onCheckedChange = vm::setPhoneCalls,
                    )
                }
            }
            row {
                val rules = rulesSummary(state, words)
                SettingsRow(
                    title = stringResource(R.string.whose_calls_title),
                    summary = rules.text,
                    summaryColor = if (rules.nothing) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = Icons.Filled.Person,
                    onClick = { vm.showScreen(Screen.WHOSE_CALLS) },
                )
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.answering_machine_title),
                    summary = answerSummary(answer, words, strangersAtOnce(answer, state)),
                    mark = headerMark(Marked.ANSWERING, headerFacts, status),
                    onClick = { vm.showScreen(Screen.ANSWERING_MACHINE) },
                )
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.messenger_calls_title),
                    summary = messengerSummary(state, words),
                    mark = headerMark(Marked.MESSENGERS, headerFacts, status),
                    onClick = { vm.showScreen(Screen.MESSENGER_CALLS) },
                )
            }
            // Telecom's own account of each call. Its switch is on unless turned
            // off, and off is exactly how JemRec worked before it. See CallTracking.
            row {
                SwitchRow(
                    title = stringResource(R.string.tracking_title),
                    summary = stringResource(if (state.callTracking) R.string.tracking_on else R.string.tracking_off),
                    icon = Icons.Filled.Phone,
                    checked = state.callTracking,
                    // Off with the answering machine on turns that off too:
                    // asked first (SettingsDialog.TRACKING_OFF).
                    onCheckedChange = { on ->
                        if (!on && vm.trackingOffTakesTheMachine()) dialog = SettingsDialog.TRACKING_OFF else vm.setCallTracking(on)
                    },
                )
            }
        }

        SettingsGroup(stringResource(R.string.group_look)) {
            row {
                SettingsRow(
                    title = stringResource(R.string.theme_title),
                    summary = LocalLookChoice.current.let { "${lookName(it.look)} · ${lightDarkSummary(it.lightDark, words)}" },
                    icon = SettingsIcons.Palette,
                    onClick = { vm.showScreen(Screen.THEME) },
                )
            }
        }

        // Where recordings play (AtTheEar): only on a phone with an earpiece -
        // a tablet has none - and the earpiece at the ear only with a
        // proximity sensor to know when it is there. Both sides in both ears
        // everywhere: headphones are everywhere.
        SettingsGroup(stringResource(R.string.group_playing)) {
            if (state.earpieceAvailable) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.play_recordings_title),
                        summary = playThroughLabel(state.playThrough, state.raiseAvailable, words),
                        icon = EarpieceIcons.Ear,
                        onClick = { dialog = SettingsDialog.PLAY_THROUGH },
                    )
                }
            }
            row {
                SwitchRow(
                    title = stringResource(R.string.both_ears_title),
                    summary = stringResource(if (state.bothEars) R.string.both_ears_on else R.string.both_ears_off),
                    icon = SettingsIcons.Headset,
                    checked = state.bothEars,
                    onCheckedChange = vm::setBothEars,
                )
            }
        }

        SettingsGroup(stringResource(R.string.group_saving)) {
            row {
                SettingsRow(
                    title = stringResource(R.string.saving_to_title),
                    summary = state.folder,
                    icon = SettingsIcons.Folder,
                    onClick = { dialog = SettingsDialog.FOLDER },
                )
            }
            row {
                val problem = fileNamesProblem(state, words)
                SettingsRow(
                    title = stringResource(R.string.file_names_title),
                    summary = problem ?: fileNamesLabel(state.fileNames, words),
                    summaryColor = if (problem != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = Icons.Filled.Edit,
                    onClick = { dialog = SettingsDialog.FILE_NAMES },
                )
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.quality_title),
                    summary = stringResource(R.string.quality_summary, qualityLabel(state.quality, words), state.quality.mbPerHour),
                    icon = SettingsIcons.GraphicEq,
                    onClick = { dialog = SettingsDialog.QUALITY },
                )
            }
            // Both rules off until chosen. Nothing they remove is gone: it waits
            // in Recently deleted, said in their dialogs so nobody picks a rule
            // fearing it.
            row {
                SettingsRow(
                    title = stringResource(R.string.auto_delete_old_title),
                    summary = oldSummary(state.autoDeleteAfterDays, words),
                    mark = headerMark(Marked.AUTO_DELETE, headerFacts, status),
                    onClick = { dialog = SettingsDialog.OLD },
                )
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.auto_delete_short_title),
                    summary = shortSummary(state.autoDeleteShorterThan, words),
                    icon = SettingsIcons.Timer,
                    onClick = { dialog = SettingsDialog.SHORT },
                )
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.trash_title),
                    summary = when (val count = state.trashed.size) {
                        0 -> stringResource(R.string.trash_summary_empty)
                        else -> pluralStringResource(R.plurals.trash_summary, count, count, Trash.DAYS)
                    },
                    icon = Icons.Filled.Delete,
                    onClick = vm::showTrash,
                )
            }
        }

        SettingsGroup(stringResource(R.string.group_notifications)) {
            // The notification that follows each call. Its switch is only about
            // the everyday one: a recording that came out silent is reported
            // either way, because that is the news nobody should miss.
            row {
                SwitchRow(
                    title = stringResource(R.string.after_call_title),
                    summary = stringResource(if (state.afterCallNotice) R.string.after_call_on else R.string.after_call_off),
                    icon = Icons.Filled.Notifications,
                    checked = state.afterCallNotice,
                    onCheckedChange = vm::setAfterCallNotice,
                )
            }
            // The tile is the same switch as the one in the header. Android 13
            // and later can add it for the user; before that, all this row can
            // do is say where it is. Once it is in the panel the row says so -
            // it used to go on offering to add it, and a tap then met nothing,
            // because Android answers a tile already added without a word. The
            // row stays tappable: if the tile was taken out since, Android asks
            // again; if not, its answer is said back.
            row {
                SettingsRow(
                    title = stringResource(R.string.tile_title),
                    summary = stringResource(
                        when {
                            state.tileAdded -> R.string.tile_added
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> R.string.tile_add
                            else -> R.string.tile_drag
                        },
                    ),
                    icon = SettingsIcons.Tile,
                    onClick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        { addTile(context, vm::onTileAddAnswer) }
                    } else {
                        null
                    },
                )
            }
        }

        // Debugging, and what JemRec does with it: Android's reminder that it is
        // on, and what else goes off when JemRec does (issue #37).
        SettingsGroup(stringResource(R.string.group_debugging)) {
            row {
                SettingsRow(
                    title = stringResource(R.string.when_off_title),
                    summary = offModeTitle(state.offMode, words),
                    icon = SettingsIcons.Power,
                    onClick = { vm.showScreen(Screen.WHEN_OFF) },
                )
            }
            // StartWithoutWifi. What it costs is in the summary whichever way
            // it is set: an open port is not a detail to find out later.
            row {
                Box(Modifier.bringIntoViewRequester(spots.getValue(SettingsSpot.START_WITHOUT_WIFI))) {
                    SwitchRow(
                        title = stringResource(R.string.start_without_wifi_title),
                        summary = startWithoutWifiSummary(state, words),
                        summaryColor = if (startWithoutWifiFailed(state)) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        icon = SettingsIcons.WifiOff,
                        checked = state.startWithoutWifi,
                        onCheckedChange = vm::setStartWithoutWifi,
                    )
                }
            }
            // Setup's debugging question, answerable again. USB debugging is
            // not a choice while JemRec is on - the recorder needs it - so the
            // summary says what stays on whichever way the switch is set, and
            // the switch is only about Android's reminder of it. Wireless
            // debugging is on only while a start needs it (Revive.askWirelessOff).
            // See DebugNotificationCleaner.
            row {
                SwitchRow(
                    title = stringResource(R.string.hide_debug_title),
                    summary = state.debugNotificationProblem?.let { grantProblem(it, words) }
                        ?: stringResource(R.string.hide_debug_summary),
                    summaryColor = if (state.debugNotificationProblem != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = SettingsIcons.Hidden,
                    checked = state.debugNotificationHidden,
                    onCheckedChange = vm::setHideDebugNotification,
                )
            }
            // Setup's pairing question, answerable again (KeepPaired). The
            // switch shows Android's setting as read, whoever set it.
            row {
                SwitchRow(
                    title = stringResource(R.string.keep_paired_title),
                    summary = keepPairedSummary(state, words),
                    summaryColor = if (state.keepPairedRefused) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = SettingsIcons.Link,
                    checked = state.pairingKept,
                    onCheckedChange = vm::setKeepPaired,
                )
            }
        }

        // The settings themselves, taken to another phone or past a reinstall
        // (SettingsFile). With an import's list not done, how much of it is
        // left: the screen is where the user comes back to it.
        SettingsGroup(stringResource(R.string.group_your_settings)) {
            row {
                val left = if (state.settingsFile.imported != null) leftToDo(state.settingsFile.left, state, answer, words).size else 0
                SettingsRow(
                    title = stringResource(R.string.settings_file_title),
                    summary = if (left == 0) {
                        stringResource(R.string.settings_file_summary)
                    } else {
                        pluralStringResource(R.plurals.settings_file_left, left, left)
                    },
                    icon = SettingsIcons.Transfer,
                    onClick = { vm.showScreen(Screen.SETTINGS_FILE) },
                )
            }
        }

        SettingsGroup(stringResource(R.string.group_troubleshooting)) {
            // ONLY WHERE THERE IS SOMETHING TO OPEN. On a phone with no launch
            // manager this row would be an offer to fix something that is not
            // broken, which is worse than saying nothing - so AutoStart answers
            // whether the screen exists before the row is drawn at all.
            if (autoStart != null) {
                row {
                    SettingsRow(
                        title = stringResource(R.string.survive_title),
                        summary = surviveSummary(autoStart, words),
                        icon = Icons.Filled.Refresh,
                        onClick = { AutoStart.open(context) },
                        modifier = Modifier.bringIntoViewRequester(spots.getValue(SettingsSpot.BACKGROUND)),
                    )
                }
            }
            // For a phone whose calls come out with only its owner's voice
            // (issue #145): off is how every call was recorded before 1.13.
            // And for the answering machine: on a Redmi Note 10T it worked
            // only with this on, while calls answered by hand recorded both
            // voices in stereo (discussion #74, 2026-12-01 to 12-04;
            // ARCHITECTURE) - its test call names this switch since 1.15.
            // See MonoCallsSetting for why it is a choice.
            row {
                Box(Modifier.bringIntoViewRequester(spots.getValue(SettingsSpot.MONO))) {
                    SwitchRow(
                        title = stringResource(R.string.mono_title),
                        summary = stringResource(if (state.monoCalls) R.string.mono_on else R.string.mono_off),
                        icon = SettingsIcons.CallMerge,
                        checked = state.monoCalls,
                        onCheckedChange = vm::setMonoCalls,
                    )
                }
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.diagnostics_title),
                    summary = recorderLine(state, words()),
                    summaryColor = if (state.daemonRunning || state.recorderUnread) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    icon = Icons.Filled.Build,
                    onClick = { vm.showScreen(Screen.DIAGNOSTICS) },
                )
            }
            // In the destructive colour, so a glance tells it apart, and it
            // still asks before doing anything.
            row {
                SettingsRow(
                    title = stringResource(R.string.start_fresh),
                    summary = stringResource(R.string.start_fresh_summary),
                    titleColor = MaterialTheme.colorScheme.error,
                    iconTint = MaterialTheme.colorScheme.error,
                    icon = SettingsIcons.Restore,
                    // Live while the app checks: it only asks, and the
                    // yes waits its turn (START_FRESH, QUEUED).
                    onClick = vm::askReset,
                )
            }
        }

        // What is installed, and the way to the newest beside it (discussion
        // #91): JemRec asks no server itself.
        SettingsGroup(stringResource(R.string.group_about)) {
            row {
                SettingsRow(
                    title = stringResource(R.string.version_title),
                    summary = state.appVersion,
                    icon = Icons.Filled.Info,
                )
            }
            row {
                SettingsRow(
                    title = stringResource(R.string.newest_title),
                    summary = stringResource(R.string.newest_summary),
                    icon = SettingsIcons.OpenInNew,
                    onClick = vm::openNewestVersion,
                )
            }
        }
    }
}


/** An age to choose, in the header's words for it (ageWords) - or Never. */
private fun ageChoice(days: Int, words: Words): String = if (days == 0) words.get(R.string.auto_delete_never) else ageWords(days, words)

/** The two auto-delete rows' summaries. */
internal fun oldSummary(days: Int, words: Words): String =
    if (days == 0) words.get(R.string.auto_delete_never) else words.get(R.string.auto_delete_older_than, ageChoice(days, words))

internal fun shortSummary(seconds: Int, words: Words): String =
    if (seconds == 0) words.get(R.string.choice_off) else words.plural(R.plurals.shorter_than_seconds, seconds, seconds)

/** "Play recordings" in Settings' words. Without a proximity sensor the
 *  earpiece at the ear is not offered, and the default reads as the
 *  loudspeaker it is there (AtTheEar watches no sensor). */
internal fun playThroughLabel(playThrough: PlayThrough, raiseAvailable: Boolean, words: Words): String = words.get(
    when (playThrough) {
        PlayThrough.LOUDSPEAKER -> R.string.play_loudspeaker
        PlayThrough.LOUDSPEAKER_AND_EAR -> if (raiseAvailable) R.string.play_loudspeaker_and_ear else R.string.play_loudspeaker
        PlayThrough.EARPIECE -> R.string.play_earpiece
    },
)

/** Each choice's line in the dialog: what holding the phone does. */
private fun playThroughDetail(playThrough: PlayThrough, words: Words): String = words.get(
    when (playThrough) {
        PlayThrough.LOUDSPEAKER -> R.string.play_loudspeaker_detail
        PlayThrough.LOUDSPEAKER_AND_EAR -> R.string.play_loudspeaker_and_ear_detail
        PlayThrough.EARPIECE -> R.string.play_earpiece_detail
    },
)

/** Survive a restart's line, in the phone's own name for the screen it opens
 *  (AutoStart.label) - the longest, "the app's start-up settings", within
 *  three lines too (SettingsLinesTest). */
internal fun surviveSummary(autoStart: String, words: Words): String = words.get(R.string.survive_summary, autoStart)

/**
 * Why a switch that needs notification access was not turned on
 * (Setup.grantNotificationAccess), in one wording for both. It said "it
 * needs Wi-Fi" for every failure, on Wi-Fi too, where what was missing was
 * Wireless debugging, and the recorder grants it now without either.
 */
internal fun grantProblem(problem: Setup.GrantProblem, words: Words): String = words.get(
    when (problem) {
        Setup.GrantProblem.NO_ANSWER -> R.string.grant_no_answer
        Setup.GrantProblem.REFUSED -> R.string.grant_refused
    },
)

/**
 * Keep JemRec paired's summary: what Android does with the pairing as the
 * switch stands, and what keeping it costs - a computer's approval is kept
 * too, and turning it off can cost the pairing at once. A choice no recorder
 * has carried out says when it will be; one the recorder could not, says so,
 * in red, until a try works.
 */
internal fun keepPairedSummary(state: UiState, words: Words): String = when {
    state.keepPairedRefused -> words.get(R.string.keep_paired_refused)
    state.keepPairedWaiting == true && !state.pairingKept -> words.get(R.string.keep_paired_turns_on)
    state.keepPairedWaiting == false && state.pairingKept -> words.get(R.string.keep_paired_turns_off)
    // Turned off, Android deletes a pairing older than its days at once:
    // its own check runs as the setting changes (AdbDebuggingManager).
    state.pairingKept -> words.get(R.string.keep_paired_on)
    else -> words.plural(R.plurals.keep_paired_off, state.pairingDays, state.pairingDays)
}

/** Settings' names for [RecordingQuality]: plain words, the rate in the detail. */
internal fun qualityLabel(quality: RecordingQuality, words: Words): String = words.get(
    when (quality) {
        RecordingQuality.SMALLEST -> R.string.quality_smallest
        RecordingQuality.STANDARD -> R.string.quality_standard
        RecordingQuality.HIGH -> R.string.quality_high
        RecordingQuality.HIGHEST -> R.string.quality_highest
    },
)

/** What each choice costs, and the one thing the smallest gives up: in a
 *  blind test its messenger call "sounds in mono" (RecordingQuality). */
private fun qualityDetail(quality: RecordingQuality, words: Words): String = words.get(
    when (quality) {
        RecordingQuality.SMALLEST -> R.string.quality_detail_smallest
        RecordingQuality.HIGHEST -> R.string.quality_detail_highest
        else -> R.string.quality_detail
    },
    quality.bitRate / 1000,
    quality.mbPerHour,
)

/** A format's name - the same words in the dialog and on the row, so the row
 *  shows the option that was picked. */
internal fun fileNamesLabel(format: FileNames.Format, words: Words): String = words.get(
    when (format) {
        FileNames.Format.DATE -> R.string.file_names_date
        FileNames.Format.DATE_AND_CALLER -> R.string.file_names_caller
        FileNames.Format.DATE_AND_NUMBER -> R.string.file_names_number
        FileNames.Format.HONOR -> R.string.file_names_honor
    },
)

/** What stops the chosen format from working yet, or null. */
internal fun fileNamesProblem(state: UiState, words: Words): String? = when {
    state.fileNames != FileNames.Format.DATE && !state.canReadCallLog -> words.get(R.string.file_names_needs_call_log)
    state.fileNames == FileNames.Format.HONOR && !state.inHonorFolder ->
        words.get(R.string.file_names_not_in_honor, FileNames.HONOR_FOLDER)
    else -> null
}

/** The rules in a few words, for the row, or as a sentence for the top of
 *  their screen; [nothing] when no call would be recorded. Tested, with the
 *  others below, in SettingsSummaryTest. */
internal class RulesSummary(val text: String, val nothing: Boolean = false)

/**
 * What the rules come to, decided once for both the row and the sentence, so
 * the two cannot disagree - they were two copies of this, and a fix to one
 * (all but nobody read "except calls with 0 contacts") had to be made twice.
 */
private enum class RulesCase { PHONE_CALLS_OFF, ASKS, EVERY, CONTACTS, ALL_BUT, CONTACTS_BUT, STRANGERS, SOME_AND_STRANGERS, SOME, NOTHING }

/** The rules decide only whom the answering machine answers: phone calls are
 *  not recorded, or JemRec asks about each (CallRules.applies). */
private fun rulesForMachineOnly(state: UiState): Boolean = !state.phoneCalls || !state.automatic

private fun rulesCase(state: UiState): RulesCase {
    if (!state.phoneCalls) return RulesCase.PHONE_CALLS_OFF
    // Ask first asks about every call, whoever it is with (CallRules.applies):
    // none of what follows is true of it, "no call" least of all.
    if (!state.automatic) return RulesCase.ASKS
    // They cannot apply without knowing who called.
    if (!state.canReadCallLog || !state.canReadContacts) return RulesCase.EVERY
    val n = state.ruleChosen.size
    val other = state.ruleOtherNumbers
    when (CallRules.lets(state.ruleContacts, other, n)) {
        CallRules.Lets.ALL -> return RulesCase.EVERY
        CallRules.Lets.NONE -> return RulesCase.NOTHING
        CallRules.Lets.SOME -> Unit
    }
    return when (state.ruleContacts) {
        // All but nobody - until someone is added - is all, and is said so.
        CallRules.Contacts.ALL -> RulesCase.CONTACTS
        CallRules.Contacts.ALL_BUT -> when {
            n == 0 -> RulesCase.CONTACTS
            other -> RulesCase.ALL_BUT
            else -> RulesCase.CONTACTS_BUT
        }
        CallRules.Contacts.ONLY -> when {
            n == 0 -> RulesCase.STRANGERS
            other -> RulesCase.SOME_AND_STRANGERS
            else -> RulesCase.SOME
        }
        CallRules.Contacts.NONE -> RulesCase.STRANGERS
    }
}

/** Phone calls' row: on, what is done with them and what the switch is for,
 *  and off what is still
 *  recorded - in red where nothing is, as the header then says it cannot
 *  record (Marks.nothingOn). */
internal fun phoneCallsSummary(state: UiState, answering: Boolean, words: Words): RulesSummary = when {
    state.phoneCalls -> RulesSummary(words.get(if (state.automatic) R.string.phone_calls_recorded else R.string.phone_calls_asked))
    // The messengers installed come with the first reading.
    state.listUnread -> RulesSummary(words.get(R.string.phone_calls_not_recorded))
    marks(state, answering).messengers -> RulesSummary(words.get(R.string.phone_calls_off_messengers))
    answering -> RulesSummary(words.get(R.string.phone_calls_off_answering))
    else -> RulesSummary(words.get(R.string.rules_nothing), nothing = true)
}

/** The rules in a few words ([short]) or as a sentence: each case's
 *  words, by how many contacts are chosen where it names them. */
private fun rulesWords(state: UiState, words: Words, short: Boolean): RulesSummary {
    val n = state.ruleChosen.size
    fun said(@StringRes row: Int, @StringRes sentence: Int) = words.get(if (short) row else sentence)
    fun counted(@PluralsRes row: Int, @PluralsRes sentence: Int) = words.plural(if (short) row else sentence, n, n)
    return when (rulesCase(state)) {
        RulesCase.PHONE_CALLS_OFF -> RulesSummary(said(R.string.rules_phone_calls_off, R.string.rules_phone_calls_off_sentence))
        RulesCase.ASKS -> RulesSummary(said(R.string.rules_asks, R.string.rules_asks_sentence))
        RulesCase.EVERY -> RulesSummary(said(R.string.rules_every, R.string.rules_every_sentence))
        RulesCase.CONTACTS -> RulesSummary(said(R.string.rules_contacts, R.string.rules_contacts_sentence))
        RulesCase.ALL_BUT -> RulesSummary(counted(R.plurals.rules_all_but, R.plurals.rules_all_but_sentence))
        RulesCase.CONTACTS_BUT -> RulesSummary(counted(R.plurals.rules_contacts_but, R.plurals.rules_contacts_but_sentence))
        RulesCase.STRANGERS -> RulesSummary(said(R.string.rules_strangers, R.string.rules_strangers_sentence))
        RulesCase.SOME_AND_STRANGERS ->
            RulesSummary(counted(R.plurals.rules_some_and_strangers, R.plurals.rules_some_and_strangers_sentence))
        RulesCase.SOME -> RulesSummary(counted(R.plurals.rules_some, R.plurals.rules_some_sentence))
        RulesCase.NOTHING -> RulesSummary(said(R.string.rules_nothing, R.string.rules_nothing_sentence), nothing = true)
    }
}

internal fun rulesSummary(state: UiState, words: Words): RulesSummary = rulesWords(state, words, short = true)

/** The rules as a sentence, at the top of their screen. */
internal fun rulesSentence(state: UiState, words: Words): RulesSummary = rulesWords(state, words, short = false)

/** What is asked for, or said, over the chosen contacts. In Ask first, or with
 *  phone calls off, what the list still decides: whom the answering machine answers. */
internal fun rulesListLine(state: UiState, words: Words): String {
    val leaveOut = state.ruleContacts == CallRules.Contacts.ALL_BUT
    return words.get(
        when {
            rulesForMachineOnly(state) -> when {
                state.ruleChosen.isEmpty() && leaveOut -> R.string.rules_list_add_unanswered
                state.ruleChosen.isEmpty() -> R.string.rules_list_add_answered
                leaveOut -> R.string.rules_list_unanswered
                else -> R.string.rules_list_answered
            }
            state.ruleChosen.isEmpty() && leaveOut -> R.string.rules_list_add_left_out
            state.ruleChosen.isEmpty() -> R.string.rules_list_add_recorded
            leaveOut -> R.string.rules_list_left_out
            else -> R.string.rules_list_recorded
        },
    )
}

/**
 * How it is done, at the foot of the rules' screen: not recorded at all with
 * exact call tracking, which names the caller as the phone rings, and deleted
 * at the call's end without it. One footer said the second of both from 0.14,
 * when tracking came, to 1.17.
 */
internal fun rulesFooter(state: UiState, words: Words): String = words.get(
    when {
        !state.phoneCalls && !state.automatic -> R.string.rules_footer_phone_calls_off_ask_first
        !state.phoneCalls -> R.string.rules_footer_phone_calls_off
        !state.automatic -> R.string.rules_footer_ask_first
        state.callTracking -> R.string.rules_footer_tracking
        else -> R.string.rules_footer_call_log
    },
)

/** What the rules' screen says without the call log and the contacts, over
 *  the button that asks for them. With a choice made before they were taken
 *  back, the answering machine answers nobody: it cannot tell who is calling
 *  (AnsweringMachine.decide). */
internal fun rulesWithoutPermission(state: UiState, words: Words): String {
    val needs = if (!rulesForMachineOnly(state)) {
        words.get(R.string.rules_without_permission)
    } else {
        words.get(R.string.rules_without_permission_ask_first, rulesSentence(state, words).text)
    }
    val chosenBefore = state.ruleContacts != CallRules.Contacts.ALL || !state.ruleOtherNumbers
    return if (chosenBefore) words.get(R.string.rules_without_permission_nobody, needs) else needs
}

/**
 * Start without Wi-Fi, as Settings says it: what it does while off, where it
 * stands while on - the port open, or waiting for the Wi-Fi it is opened over
 * - and, open or waiting, that the port is open to every network the phone
 * joins (StartWithoutWifi). Switched off with the port it opened still open
 * - the close waits for a Wi-Fi that allows Wireless debugging, a call's end, and
 * JemRec back on if its off switched debugging off (CaptureDaemon
 * .portChangeDue, portChangeOver) - it says that, not
 * the off text. An ask that left the port unopened is said too, unless the port is
 * open after all: the switch would otherwise claim a door that is not there,
 * or deny one that is. And while JemRec is off with all debugging, adbd is
 * stopped and nothing listens: a set port is closed until On, which is the
 * point of that choice for a bank. First of all, switched off with a close
 * that did not take (StartWithoutWifi.closeFailedThisBoot), in red: the port
 * stays open until a restart, which no other text would say.
 *
 * A port JemRec did not open - a computer's `adb tcpip`, or Tasker's ADB
 * Wifi, which its guide sets up that way - is said too, the switch on or off,
 * the port's state first as the other lines do. JemRec leaves it to whoever
 * opened it (StartWithoutWifi.portStep), but it is open to every network all
 * the same, and JemRec starts over it with no Wi-Fi (Revive: overPort).
 * Before 1.10 this said the plain off text, as if the port were shut, while
 * When JemRec is off said "Back on: anywhere" for the same port (the Honor,
 * 2026-11-26, discussion #144).
 *
 * Every line names the port's own number ([UiState.portNumber]): since 1.11
 * JemRec's is one picked for this phone, not 5555, and someone else's can be
 * any. Before a port exists, no number: "a debugging port". Since 1.14 "Port
 * 62817", not "Debugging port 62817": the row is under the Debugging heading,
 * and the word took a line in Deck's type.
 *
 * Each within Material's three lines at 360 dp in every look, the number at
 * its longest (SettingsLinesTest): they ran to seven before 1.14. What that left out is
 * in the manual's Start without Wi-Fi section - that the Wi-Fi which closes
 * the port is one that allows Wireless debugging, and that JemRec starts over
 * someone else's port with no Wi-Fi.
 */
internal fun startWithoutWifiSummary(state: UiState, words: Words): String {
    val port = portName(state.portNumber, words)
    val theirs = state.portSet && !state.portOurs
    fun port(@StringRes id: Int) = words.get(id, port)
    return when {
        !state.startWithoutWifi && state.portSet && state.portOurs && state.portCloseFailed ->
            port(if (state.debuggingOff) R.string.port_not_closed_debugging else R.string.port_not_closed)
        !state.startWithoutWifi && state.portSet && state.portOurs && state.debuggingOff ->
            port(R.string.port_opens_with_debugging)
        !state.startWithoutWifi && state.portSet && state.portOurs -> port(R.string.port_stays_open)
        theirs && state.debuggingOff -> port(R.string.port_theirs_debugging)
        theirs -> port(R.string.port_theirs)
        !state.startWithoutWifi -> words.get(R.string.start_without_wifi_off)
        state.portSet && state.debuggingOff -> port(R.string.port_opens_again)
        state.portSet -> port(R.string.port_open)
        state.portFailed -> words.get(R.string.port_not_opened, portName(state.ownPort, words))
        else -> words.get(R.string.start_without_wifi_waiting)
    }
}

/** A port as Start without Wi-Fi's lines name it, under the Debugging
 *  heading: by its number - "Port 62817" - or, none known, "The port". */
private fun portName(number: Int?, words: Words): String =
    number?.let { words.get(R.string.port_named, it) } ?: words.get(R.string.port_unnamed)

/** A port as When JemRec is off's footer names it: by its number, or -
 *  none known - "the debugging port". */
internal fun portWords(number: Int?, words: Words): String =
    number?.let { words.get(R.string.port_words, it) } ?: words.get(R.string.port_words_unnamed)

/** The summaries said as an error: switched on and the port not opened, or
 *  switched off and JemRec's port not closed. */
internal fun startWithoutWifiFailed(state: UiState): Boolean =
    if (state.startWithoutWifi) {
        state.portFailed && !state.portSet
    } else {
        state.portCloseFailed && state.portSet && state.portOurs
    }

internal fun messengerSummary(state: UiState, words: Words): String = when {
    !state.voipSupported -> words.get(R.string.messengers_need_14)
    state.voipInstalled.isEmpty() -> words.get(R.string.messengers_none_installed)
    else -> state.voipInstalled.filter { it.pkg in state.voipEnabled }
        .joinToString(words.get(R.string.list_separator)) { it.settingsName }
        .ifEmpty { words.get(R.string.choice_off) }
}

/** Where recordings go, and the way to change it. */
@Composable
private fun FolderDialog(state: UiState, change: () -> Unit, useDefault: () -> Unit, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.saving_to_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    state.folder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    when {
                        state.usingDefaultFolder -> stringResource(R.string.folder_standard)
                        state.folderLost ->
                            stringResource(R.string.folder_chosen_lost, stringResource(com.jemcik.jemrec.recordings.FolderAccess.WHY_LOST))
                        else -> stringResource(R.string.folder_chosen)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            // Live while the screen is busy: the folder picked is taken at
            // once (FOLDER_CHOSEN bypasses it), as the busy table has it.
            TextButton(onClick = change) { Text(stringResource(R.string.folder_change)) }
        },
        dismissButton = {
            Row {
                if (!state.usingDefaultFolder) {
                    TextButton(onClick = useDefault, enabled = !state.busy) { Text(stringResource(R.string.folder_use_default)) }
                }
                TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/**
 * How new recordings are named (see FileNames), with an example under each so
 * nobody has to imagine it. The Honor format only on a phone with Honor's
 * Phone app, and with the one folder that app looks in a tap away.
 *
 * It stays open after a choice: what the choice needs - the call log, Honor's
 * folder - appears under it, with the button that gives it.
 */
@Composable
private fun FileNamesDialog(
    state: UiState,
    vm: MainViewModel,
    allow: () -> Unit,
    chooseHonorFolder: () -> Unit,
    dismiss: () -> Unit,
) {
    val formats = FileNames.Format.entries.filter {
        it != FileNames.Format.HONOR || state.honorDialer || state.fileNames == FileNames.Format.HONOR
    }
    val needsCallLog = state.fileNames != FileNames.Format.DATE && !state.canReadCallLog
    val needsHonorFolder = state.fileNames == FileNames.Format.HONOR && !state.inHonorFolder
    val words = words()
    ChoiceDialog(
        title = stringResource(R.string.file_names_title),
        choices = formats,
        selected = state.fileNames,
        label = { fileNamesLabel(it, words) },
        detail = { format ->
            val example = when (format) {
                FileNames.Format.DATE -> "20261020_165705_out.ogg"
                FileNames.Format.DATE_AND_CALLER -> "20261020_165705_out_Priya Raman.ogg"
                FileNames.Format.DATE_AND_NUMBER -> "20261020_165705_out_+447700900123.ogg"
                FileNames.Format.HONOR -> "Priya Raman@+447700900123_20261020165705.ogg"
            }
            // Free to wrap after a _ or an @, between the name's parts: with
            // no space in it, the number's example broke as "...123.o" over
            // "gg" (the screen tests, 360 dp, 2026-11-01).
            example.replace("_", "_\u200B").replace("@", "@\u200B")
        },
        onChoose = vm::setFileNames,
        onDismiss = dismiss,
        closeOnChoose = false,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when (state.fileNames) {
                        FileNames.Format.DATE -> stringResource(R.string.file_names_date_detail)
                        FileNames.Format.DATE_AND_CALLER -> stringResource(R.string.file_names_caller_detail)
                        FileNames.Format.DATE_AND_NUMBER -> stringResource(R.string.file_names_number_detail)
                        FileNames.Format.HONOR -> stringResource(R.string.file_names_honor_detail, FileNames.HONOR_FOLDER)
                    } + " " + stringResource(R.string.file_names_new_only),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (needsCallLog) {
                    Text(
                        stringResource(R.string.file_names_needs_call_log_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (needsHonorFolder) {
                    Text(
                        stringResource(R.string.file_names_choose_honor, FileNames.HONOR_FOLDER),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        action = when {
            needsCallLog -> {
                { TextButton(onClick = allow) { Text(stringResource(R.string.action_allow)) } }
            }
            needsHonorFolder -> {
                { TextButton(onClick = chooseHonorFolder) { Text(stringResource(R.string.file_names_choose_folder)) } }
            }
            else -> null
        },
    )
}

/**
 * Whose calls to record (see CallRules): which contacts, and other numbers.
 *
 * Both questions need to know who a call was with, which only the call log
 * and the contacts can say - so without them the screen says what it would do
 * and offers the permission, rather than showing switches that cannot work.
 */
@Composable
fun WhoseCallsScreen(
    state: UiState,
    vm: MainViewModel,
    askForCallLog: () -> Unit,
    pickContact: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val words = words()

    Column(modifier) {
        if (!state.canReadCallLog || !state.canReadContacts) {
            Text(
                rulesWithoutPermission(state, words),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            FilledTonalButton(
                onClick = { haptics.tap(); askForCallLog() },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) { Text(stringResource(R.string.action_allow)) }
            return@Column
        }

        val sentence = rulesSentence(state, words)
        Text(
            sentence.text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (sentence.nothing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        SettingsHeading(stringResource(R.string.rules_your_contacts), top = 8.dp)
        ConnectedChoices(
            choices = CallRules.Contacts.entries,
            selected = state.ruleContacts,
            label = { contacts ->
                words.get(
                    when (contacts) {
                        CallRules.Contacts.ALL -> R.string.rules_contacts_all
                        CallRules.Contacts.ALL_BUT -> R.string.rules_contacts_all_but
                        CallRules.Contacts.ONLY -> R.string.rules_contacts_only
                        CallRules.Contacts.NONE -> R.string.rules_contacts_none
                    },
                )
            },
            onChoose = vm::setRuleContacts,
        )

        if (state.ruleContacts == CallRules.Contacts.ALL_BUT || state.ruleContacts == CallRules.Contacts.ONLY) {
            Text(
                rulesListLine(state, words),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            )
            SettingsGroup {
                state.ruleChosen.forEach { chosen ->
                    row(key = chosen.key) {
                        SettingsRow(
                            title = chosen.name,
                            leading = { CallerAvatar(caller = chosen.name, photo = chosen.photo) },
                            trailing = {
                                IconButton(
                                    onClick = { haptics.tap(); vm.removeRuleContact(chosen.key) },
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.rules_remove, chosen.name))
                                }
                            },
                        )
                    }
                }
                row {
                    SettingsRow(
                        title = stringResource(R.string.rules_add_contact),
                        titleColor = MaterialTheme.colorScheme.primary,
                        iconTint = MaterialTheme.colorScheme.primary,
                        icon = Icons.Filled.Person,
                        onClick = { pickContact() },
                    )
                }
            }
        }

        SettingsGroup(stringResource(R.string.rules_everyone_else)) {
            row {
                SwitchRow(
                    title = stringResource(R.string.rules_other_numbers),
                    summary = stringResource(R.string.rules_hidden_numbers),
                    checked = state.ruleOtherNumbers,
                    onCheckedChange = vm::setRuleOtherNumbers,
                )
            }
        }

        SettingsFooter(rulesFooter(state, words))
    }
}

/**
 * Messenger calls (see VoipApps): one switch per supported app that is
 * installed, all off until turned on - with a line under it where the app's
 * own code shows why a recording may fail - and caller names from their call
 * notifications - which needs notification access, said plainly.
 */
@Composable
fun MessengerCallsScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    Column(modifier) {
        if (!state.voipSupported) {
            Text(
                stringResource(R.string.messengers_not_here, VoipApps.names(stringResource(R.string.list_and))),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            return@Column
        }
        if (state.voipInstalled.isEmpty()) {
            Text(
                stringResource(R.string.messengers_none_here, VoipApps.names(stringResource(R.string.list_or))),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            return@Column
        }

        SettingsGroup(stringResource(R.string.messengers_record_in)) {
            state.voipInstalled.forEach { app ->
                row {
                    SwitchRow(
                        title = app.settingsName,
                        summary = app.note?.let { stringResource(it) },
                        checked = app.pkg in state.voipEnabled,
                        onCheckedChange = { vm.setVoipApp(app.pkg, it) },
                        leading = { AppIcon(app.pkg) },
                    )
                }
            }
        }

        if (state.voipEnabled.isNotEmpty()) {
            SettingsGroup(stringResource(R.string.messengers_caller_names)) {
                row {
                    SwitchRow(
                        title = stringResource(R.string.call_log_offer_title),
                        summary = state.voipNamesProblem?.let { grantProblem(it, words()) }
                            ?: stringResource(R.string.messengers_names_from),
                        summaryColor = if (state.voipNamesProblem != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        checked = state.voipNames,
                        enabled = !state.busy,
                        onCheckedChange = vm::setVoipNames,
                    )
                }
            }
        }

        SettingsFooter(
            stringResource(R.string.messengers_footer_recorded),
            stringResource(R.string.messengers_footer_names),
        )
    }
}

/**
 * The installed app's own icon, so each switch is recognisable at a glance.
 * Falls back to a blank tile of the same size if the icon cannot be read.
 */
@Composable
private fun AppIcon(pkg: String) {
    val bitmap = rememberAppIcon(listOf(pkg), 40.dp)
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
    } else {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }
}

/** The recorder's state in words, on Settings' Diagnostics row and at the top
 *  of Diagnostics. Asked and not yet answered, that: both screens are up
 *  before the recorder is found to be down (UiState.recorderUnread). */
private fun recorderLine(state: UiState, words: Words): String = words.get(
    when {
        state.recorderUnread -> R.string.recorder_checking
        state.daemonRunning -> R.string.recorder_running
        else -> R.string.recorder_not_running
    },
)

/**
 * What a bug report needs, and nothing that only looks like it.
 *
 * This was the whole app while the transport was being proven, and it kept the
 * shape of that: two text fields for a pairing port and code, a Disconnect
 * button, and a line reading "ADB not connected" above all of it.
 *
 * Every one of those was misleading by the time anyone else saw it.
 *
 * "ADB NOT CONNECTED" was the worst, because it is the NORMAL state and it read
 * as a fault. ADB is a bootstrap here, not a transport: it exists to start the
 * shell-side daemon, and once that daemon is up it serves loopback and needs no
 * adbd, no mDNS and no Wi-Fi. A phone recording calls perfectly well on mobile
 * data has no ADB session and should not be told it is missing one. So the
 * screen answers the question that matters - is the recorder running - and
 * describes the ADB session as what it is.
 *
 * THE PORT AND CODE FIELDS ARE GONE. Typing a code into the app cannot work:
 * leaving Settings closes the pairing dialog, which is what generates the code
 * and listens for it. That is exactly why pairing moved to the notification
 * shade. A control that cannot work is worse than no control, and worse still
 * on a screen people open when something is already wrong.
 *
 * What is left is what someone would actually use: the state, the things that
 * test and repair it, and the log. Its own screen now, reached from Settings'
 * Troubleshooting group, where it used to sit at the foot of the one long page.
 */
@Composable
fun DiagnosticsScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup {
            row {
                SettingsRow(
                    title = recorderLine(state, words()),
                    titleColor = if (state.daemonRunning || state.recorderUnread) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    summary = stringResource(if (state.connected) R.string.adb_session_open else R.string.adb_session_none),
                    leading = {
                        StatusDot(
                            when {
                                state.recorderUnread -> MaterialTheme.colorScheme.outline
                                state.daemonRunning -> JemRecColors.play
                                else -> MaterialTheme.colorScheme.error
                            },
                        )
                    },
                )
            }
        }

        // Two related actions, one language: tonal buttons sharing the row at
        // equal width, not a loud one beside a faint one.
        val selfTest = stringResource(R.string.self_test)
        val startRecorder = stringResource(R.string.start_recorder)
        ButtonPair(listOf(selfTest, startRecorder)) { i, modifier ->
            if (i == 0) {
                FilledTonalButton(
                    onClick = { haptics.tap(); vm.selfTest() },
                    enabled = !state.busy,
                    modifier = modifier,
                ) { ButtonLabel(selfTest) }
            } else {
                // Off when there is nothing to start: against a running
                // recorder it short-circuits on the first ping and reports
                // success, which is indistinguishable from doing nothing -
                // because it is.
                FilledTonalButton(
                    onClick = { haptics.tap(); vm.bootstrapDaemon() },
                    enabled = !state.busy && !state.daemonRunning && !state.recorderUnread,
                    modifier = modifier,
                ) { ButtonLabel(startRecorder) }
            }
        }

        // The answering machine's report row, for the last call: on when the
        // recorder is not, as that one is, and saying so in the report.
        SettingsGroup {
            row {
                SettingsRow(
                    title = stringResource(R.string.copy_report_title),
                    summary = stringResource(R.string.copy_report_summary),
                    icon = Icons.Filled.Share,
                    onClick = { haptics.tap(); vm.copyCallReport() },
                )
            }
        }

        if (state.log.isNotEmpty()) {
            // A block of its own: the log is output, set apart on the rows'
            // tone the way a code block is. Not the lowest container it wore
            // inside the old card: on the bare screen that is white on white.
            Text(
                text = state.log,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        RoundedCornerShape(20.dp),
                    )
                    .padding(12.dp),
                fontFamily = lookMono(),
                style = MaterialTheme.typography.bodySmall,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

/** Android 13 and later: ask the system to add the tile, in its own dialog,
 *  and hand its answer to [answered]. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun addTile(context: Context, answered: (Int) -> Unit) {
    runCatching {
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(context, RecorderTile::class.java),
            "JemRec",
            Icon.createWithResource(context, R.drawable.ic_tile),
            context.mainExecutor,
        ) { result ->
            Log.i("JemRec", "tile: add request answered $result")
            answered(result)
        }
    }.onFailure { Log.w("JemRec", "tile: could not ask to add it", it) }
}

/**
 * What Start fresh does, and what it cannot: the permissions allowed are
 * handed back where Android lets an app do that ([handsBack]: Android 13 and
 * later), and what setup granted over debugging stays (Setup.reset says why).
 * It used to promise the permissions back on every version, and handed back
 * one.
 */
internal fun startFreshWords(handsBack: Boolean, words: Words): String =
    words.get(if (handsBack) R.string.start_fresh_hands_back else R.string.start_fresh_android_12, words.get(R.string.start_fresh_rest))
