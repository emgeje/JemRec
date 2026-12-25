package com.jemcik.jemrec.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jemcik.jemrec.R
import com.jemcik.jemrec.Words
import com.jemcik.jemrec.get
import com.jemcik.jemrec.answering.AnswerDiagnostics
import com.jemcik.jemrec.answering.AnsweringMachine
import com.jemcik.jemrec.answering.EmergencyPause
import com.jemcik.jemrec.answering.Greeting
import com.jemcik.jemrec.words
import com.jemcik.jemrec.calls.CallRules
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Which of the answering machine's dialogs is open. Saved by name. */
private enum class AnswerDialog { DELAY, DND, STRANGERS, LONGEST, NO_LIMIT, SIM, TEST, CARRIER, RESUME }

/**
 * THE ANSWERING MACHINE: it answers the phone calls you do not take, plays your own
 * greeting to the caller with your microphone muted, and records their
 * message. Off until switched on, and it can be switched on only once the
 * no-call checks pass and a greeting is recorded. The test call underneath is
 * how a phone goes from "possible" to "works".
 */
@Composable
fun AnsweringMachineScreen(
    state: UiState,
    vm: MainViewModel,
    askForCallLog: () -> Unit,
    pickGreeting: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val a by vm.answer.state.collectAsState()
    // A take holding the microphone, this screen's or another window's: the
    // greeting takes no tap - a preview would go into the take - and Record
    // and Delete wait, as for this screen's own take.
    val holder by Greeting.holder.collectAsState()
    val listening = a.takeListening || holder != null
    // A take being made a greeting of, here or in another window: Record
    // would overwrite the file being read, and the saving undo a Delete.
    val making by Greeting.making.collectAsState()
    val processing = a.processingTake || making != null
    // A take made a greeting of past its screen - closed meanwhile - is
    // shown once saved: the screen opened since said "No greeting yet".
    // How a take ended, kept for the screen in front - this one, if it is
    // (readTakeEnding): a window behind another leaves it for that one.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(making) {
        if (making == null) {
            vm.answer.reload()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) vm.answer.readTakeEnding()
        }
    }
    val haptics = LocalHapticFeedback.current
    var dialog by rememberSaveable { mutableStateOf<AnswerDialog?>(null) }

    LaunchedEffect(Unit) { vm.answeringMachineOpened() }
    // Back at the front: where a test kept when its watch ended unanswered,
    // or still under way, stands; and how a take made past its screen ended.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        vm.answer.readPendingTest()
        vm.answer.readTakeEnding()
    }
    val now = LocalNow.current
    val words = words()

    when (dialog) {
        AnswerDialog.DELAY -> ChoiceDialog(
            title = words.get(R.string.answer_after_title),
            intro = words.get(R.string.answer_after_intro),
            choices = AnsweringMachine.DELAYS,
            selected = a.delay,
            label = { words.plural(R.plurals.answer_seconds, it, it) },
            onChoose = vm.answer::setDelay,
            onDismiss = { dialog = null },
        )
        AnswerDialog.DND -> ChoiceDialog(
            title = words.get(R.string.answer_dnd_title),
            intro = words.get(R.string.answer_dnd_intro) +
                if (strangersAtOnce(a, state)) " " + words.get(R.string.answer_dnd_strangers) else "",
            choices = listOf(true, false),
            selected = a.dndShort,
            label = {
                if (it) words.plural(R.plurals.answer_dnd_two_rings_about, AnsweringMachine.DND_DELAY, AnsweringMachine.DND_DELAY) else words.get(R.string.answer_dnd_same)
            },
            onChoose = vm.answer::setDndShort,
            onDismiss = { dialog = null },
        )
        AnswerDialog.STRANGERS -> StrangersDialog(a, state, vm, allow = askForCallLog, dismiss = { dialog = null })
        AnswerDialog.LONGEST -> ChoiceDialog(
            title = words.get(R.string.answer_longest_title),
            intro = words.get(if (a.beep) R.string.answer_longest_intro else R.string.answer_longest_intro_no_beep),
            choices = AnsweringMachine.LONGEST,
            selected = a.longest,
            label = { longestLabel(it, words) },
            // No limit is asked about first, in a dialog of its own.
            onChoose = {
                if (it == AnsweringMachine.NO_LIMIT) dialog = AnswerDialog.NO_LIMIT else vm.answer.setLongest(it)
            },
            onDismiss = { if (dialog == AnswerDialog.LONGEST) dialog = null },
        )
        AnswerDialog.NO_LIMIT -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(words.get(R.string.answer_no_limit_ask)) },
            text = {
                Text(
                    words.plural(R.plurals.answer_no_limit_why, AnsweringMachine.SILENCE_HANGUP_SECONDS, AnsweringMachine.SILENCE_HANGUP_SECONDS),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    haptics.confirm()
                    vm.answer.setLongest(AnsweringMachine.NO_LIMIT)
                    dialog = null
                }) { Text(words.get(R.string.answer_no_limit)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(words.get(R.string.action_cancel)) } },
        )
        AnswerDialog.SIM -> ChoiceDialog(
            title = words.get(R.string.answer_sim_title),
            choices = a.sims.map { it.first } + AnsweringMachine.SIM_BOTH,
            selected = when (a.sim) {
                AnsweringMachine.SIM_DEFAULT -> a.defaultSim ?: AnsweringMachine.SIM_BOTH
                else -> a.sim
            },
            label = { id -> if (id == AnsweringMachine.SIM_BOTH) words.get(R.string.answer_sim_both) else simLabel(a, id) },
            onChoose = vm.answer::setSim,
            onDismiss = { dialog = null },
        )
        AnswerDialog.TEST -> TestDialog(
            pausedUntil = a.pausedUntil,
            beep = a.beep,
            start = { incoming, number -> dialog = null; vm.answer.startTest(incoming, number) },
            dismiss = { dialog = null },
        )
        AnswerDialog.CARRIER -> CarrierDialog(a, vm, dismiss = { dialog = null })
        AnswerDialog.RESUME -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(words.get(R.string.answer_resume_ask)) },
            text = {
                Text(
                    listOfNotNull(
                        words.get(R.string.answer_resume_why),
                        a.pausedUntil?.let { words.get(R.string.answer_resume_ends, pauseEnd(it, words)) },
                    ).joinToString(" "),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    haptics.confirm()
                    vm.answer.resumeAfterEmergency()
                    dialog = null
                }) { Text(words.get(R.string.answer_resume)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(words.get(R.string.answer_keep_paused)) } },
        )
        null -> Unit
    }

    a.askHeard?.let { type ->
        AlertDialog(
            onDismissRequest = vm.answer::dismissHeard,
            title = { Text(words.get(R.string.answer_heard_ask)) },
            text = { Text(words.get(R.string.answer_heard_what)) },
            confirmButton = {
                TextButton(onClick = { haptics.confirm(); vm.answer.heard(type, true) }) { Text(words.get(R.string.answer_yes)) }
            },
            dismissButton = { TextButton(onClick = { vm.answer.heard(type, false) }) { Text(words.get(R.string.answer_no)) } },
        )
    }

    Column(modifier) {
        SettingsGroup {
            row {
                val blocked = a.blocked
                val paused = a.paused
                SwitchRow(
                    title = words.get(R.string.answering_machine_title),
                    summary = when {
                        blocked != null && !a.enabled -> words.get(blocked)
                        paused != null -> words.get(R.string.answer_paused_until, pauseEnd(paused, words))
                        a.enabled && strangersAtOnce(a, state) ->
                            words.plural(R.plurals.answer_on_summary_strangers, a.delay, a.delay)
                        a.enabled -> words.plural(R.plurals.answer_on_summary, a.delay, a.delay)
                        else -> words.get(R.string.answer_off)
                    },
                    summaryColor = if (blocked != null && a.stageOne?.possible == false || paused != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    // ANS, as on the Settings row that leads here.
                    mark = headerMark(Marked.ANSWERING, rowMarks(state, a.enabled), rowStatus(state)),
                    checked = a.enabled,
                    enabled = a.enabled || blocked == null,
                    onCheckedChange = vm.answer::setEnabled,
                )
            }
            // A day after a call to an emergency number it stands down, so a
            // callback rings on (EmergencyPause). Ending that early is the
            // user's to choose, warned.
            if (a.paused != null) {
                row {
                    SettingsRow(
                        title = words.get(R.string.answer_resume_now),
                        summary = words.get(R.string.answer_resume_now_why),
                        icon = Icons.Filled.Warning,
                        onClick = { dialog = AnswerDialog.RESUME },
                    )
                }
            }
        }

        SettingsGroup(
            words.get(R.string.answer_when_group),
            note = words.get(R.string.answer_when_note),
        ) {
            row {
                SettingsRow(
                    title = words.get(R.string.answer_after_title),
                    summary = listOfNotNull(
                        words.plural(R.plurals.answer_seconds, a.delay, a.delay),
                        a.carrierSeconds?.takeIf { it <= a.delay }?.let { words.get(R.string.answer_carrier_first, it) },
                    ).joinToString(" "),
                    summaryColor = if (a.carrierSeconds?.let { it <= a.delay } == true) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = SettingsIcons.Timer,
                    onClick = { dialog = AnswerDialog.DELAY },
                )
            }
            row {
                SettingsRow(
                    title = words.get(R.string.answer_dnd_title),
                    summary = words.get(if (a.dndShort) R.string.answer_dnd_two_rings else R.string.answer_dnd_same),
                    icon = Icons.Filled.Notifications,
                    onClick = { dialog = AnswerDialog.DND },
                )
            }
            row {
                val strangers = strangersSummary(a, state, words)
                SettingsRow(
                    title = words.get(R.string.answer_strangers_title),
                    summary = strangers.text,
                    summaryColor = if (strangers.problem) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = Icons.Filled.Person,
                    onClick = { dialog = AnswerDialog.STRANGERS },
                )
            }
            if (a.sims.size >= 2) {
                row {
                    SettingsRow(
                        title = words.get(R.string.answer_sim_title),
                        summary = when (a.sim) {
                            AnsweringMachine.SIM_BOTH -> words.get(R.string.answer_sim_both)
                            AnsweringMachine.SIM_DEFAULT -> a.defaultSim?.let { simLabel(a, it) } ?: words.get(R.string.answer_sim_both)
                            else -> simLabel(a, a.sim)
                        },
                        icon = Icons.Filled.Call,
                        onClick = { dialog = AnswerDialog.SIM },
                    )
                }
            }
            row {
                SettingsRow(
                    title = words.get(R.string.answer_longest_title),
                    summary = if (a.longest == AnsweringMachine.NO_LIMIT) {
                        words.plural(R.plurals.answer_longest_no_limit, AnsweringMachine.SILENCE_HANGUP_SECONDS, AnsweringMachine.SILENCE_HANGUP_SECONDS)
                    } else {
                        words.get(R.string.answer_longest_then, seconds(a.longest, words))
                    },
                    icon = SettingsIcons.Timer,
                    onClick = { dialog = AnswerDialog.LONGEST },
                )
            }
        }

        SettingsGroup(words.get(R.string.answer_greeting_group)) {
            row {
                SettingsRow(
                    title = when {
                        a.recordingTake -> words.get(R.string.answer_greeting_recording)
                        a.greetingSeconds != null -> words.get(R.string.answer_greeting_yours)
                        else -> words.get(R.string.answer_greeting_none)
                    },
                    summary = when {
                        a.recordingTake -> words.plural(R.plurals.answer_greeting_speak, com.jemcik.jemrec.answering.Greeting.MAX_SECONDS, com.jemcik.jemrec.answering.Greeting.MAX_SECONDS)
                        // Asked to start, or to stop, and not yet answered:
                        // no "Tap to play it" on a row that takes no tap.
                        listening -> words.get(R.string.answer_waiting_recorder)
                        a.greetingProblem != null -> words.get(a.greetingProblem!!)
                        a.greetingSeconds != null -> words.get(
                            if (a.playing) R.string.answer_greeting_playing else R.string.answer_greeting_play,
                            seconds((a.greetingSeconds ?: 0.0).toInt().coerceAtLeast(1), words),
                        )
                        else -> words.get(R.string.answer_greeting_what)
                    },
                    // Red only for the problem itself: "Waiting for the
                    // recorder..." over an earlier take's problem showed red.
                    summaryColor = if (a.greetingProblem != null && !a.recordingTake && !listening) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = if (a.recordingTake) SettingsIcons.Mic else Icons.Filled.PlayArrow,
                    // Not while the recorder's microphone may be open for a
                    // take: the greeting would go into it.
                    onClick = if (a.greetingSeconds != null && !listening) vm.answer::togglePreview else null,
                )
            }
            row {
                SettingsRow(
                    title = words.get(R.string.answer_file_title),
                    summary = if (a.readingFile) {
                        words.get(R.string.answer_file_reading)
                    } else {
                        words.plural(R.plurals.answer_file_summary, Greeting.MAX_SECONDS, Greeting.MAX_SECONDS)
                    },
                    icon = SettingsIcons.AudioFile,
                    // As Record: not while a take, or another file, is on its
                    // way to being the greeting.
                    enabled = !processing && !listening,
                    onClick = pickGreeting,
                )
            }
            row {
                SwitchRow(
                    title = words.get(R.string.answer_beep_title),
                    checked = a.beep,
                    onCheckedChange = vm.answer::setBeep,
                    summary = words.get(if (a.beep) R.string.answer_beep_on else R.string.answer_beep_off),
                    icon = SettingsIcons.Sound,
                    // As Delete, below: a test under way was armed with it as
                    // it was, and plays the greeting that way.
                    enabled = a.test == null,
                )
            }
        }
        val record = words.get(if (a.greetingSeconds == null) R.string.answer_record else R.string.answer_record_again)
        val stop = words.get(R.string.answer_stop)
        val delete = words.get(R.string.action_delete)
        val labels = when {
            a.recordingTake -> listOf(stop)
            a.greetingSeconds != null -> listOf(record, delete)
            else -> listOf(record)
        }
        ButtonPair(labels, Modifier.padding(top = 8.dp)) { i, modifier ->
            when (labels[i]) {
                stop -> FilledTonalButton(
                    onClick = { haptics.tap(); vm.answer.stopTake() },
                    modifier = modifier,
                ) { ButtonLabel(stop) }
                // Not while a test call is being armed, armed or under way: the
                // test plays this greeting. With it deleted the recorder did
                // not answer an incoming test's caller - the screen waited on,
                // and said no call came - and an outgoing test measured
                // nothing played, and was put down as not working.
                delete -> FilledTonalButton(
                    onClick = { haptics.tap(); vm.answer.deleteGreeting() },
                    enabled = a.test == null && !processing && !listening,
                    modifier = modifier,
                ) { ButtonLabel(delete) }
                else -> FilledTonalButton(
                    onClick = { haptics.tap(); vm.answer.startTake() },
                    // Not while the last take is made a greeting of: tapped
                    // then, it did nothing, with no sign.
                    enabled = state.daemonRunning && !processing && !listening,
                    modifier = modifier,
                ) { ButtonLabel(record) }
            }
        }
        if (a.recordingTake) TakeTimer(a.takeStartedAt)

        SettingsGroup(words.get(R.string.answer_test_group)) {
            row {
                val stage = a.stageOne
                SettingsRow(
                    title = words.get(R.string.answer_checks_title),
                    summary = when {
                        a.checking -> words.get(R.string.memo_checking)
                        stage == null -> words.get(R.string.answer_checks_not_run)
                        stage.possible -> words.get(R.string.answer_checks_passed)
                        else -> stage.problem?.let { words.get(it) }
                    },
                    summaryColor = if (stage?.possible == false) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    icon = Icons.Filled.Build,
                    onClick = vm.answer::runChecks,
                    enabled = !a.checking && state.daemonRunning,
                )
            }
            row {
                SettingsRow(
                    title = words.get(R.string.answer_test_call),
                    summary = when (a.test) {
                        "arming" -> words.get(if (a.testIncoming) R.string.answer_test_getting_ready else R.string.answer_test_calling)
                        "armed" -> when {
                            // Read late, its window over: not "until" a time
                            // gone by.
                            a.testUntil < now() -> words.get(R.string.answer_test_asking)
                            a.testIncoming -> words.get(R.string.answer_test_waiting, timeOfDay(a.testUntil))
                            else -> words.get(R.string.answer_test_calling)
                        }
                        "running" -> words.get(R.string.answer_test_running)
                        else -> testedSummary(a, words)
                    },
                    icon = Icons.Filled.Call,
                    onClick = if (a.test == null) ({ dialog = AnswerDialog.TEST }) else null,
                    enabled = a.stageOne?.possible == true && a.greetingSeconds != null && state.daemonRunning,
                )
            }
            // Only when a test found a message would not be kept: what to
            // try is a switch in Settings, which a tap brings into view.
            AnswerDiagnostics.messagesProblem(a.messages, a.mixer, state.monoCalls, words)?.let { problem ->
                row {
                    SettingsRow(
                        title = words.get(R.string.answer_messages_title),
                        summary = problem.text,
                        summaryColor = MaterialTheme.colorScheme.error,
                        // Not the voicemail mark: Carrier voicemail's, the
                        // row under it. The Calls tab's for a greeting that
                        // failed (CallRows).
                        icon = Icons.Filled.Warning,
                        // Only where the switch is the thing to try: not
                        // through the mixer, nor where mono was refused.
                        onClick = if (problem.trySwitch) {
                            { haptics.tap(); vm.showMonoSwitch() }
                        } else {
                            null
                        },
                    )
                }
            }
            row {
                SettingsRow(
                    title = words.get(R.string.answer_carrier_title),
                    summary = when {
                        a.checkingCarrier -> words.get(R.string.answer_carrier_asking)
                        a.carrier == null -> words.get(R.string.answer_carrier_tap)
                        a.carrier?.startsWith("off") == true -> words.get(R.string.answer_carrier_row_off)
                        a.carrierSeconds != null -> a.carrierSeconds!!.let { words.plural(R.plurals.answer_carrier_after, it, it) }
                        else -> words.get(R.string.answer_carrier_unsaid_row)
                    },
                    icon = SettingsIcons.Voicemail,
                    onClick = { dialog = AnswerDialog.CARRIER },
                    enabled = state.daemonRunning,
                )
            }
            row {
                SettingsRow(
                    title = words.get(R.string.copy_report_title),
                    summary = words.get(R.string.answer_report_summary),
                    icon = Icons.Filled.Share,
                    onClick = { haptics.tap(); vm.answer.copyReport() },
                )
            }
        }

        SettingsFooter(
            words.get(if (a.beep) R.string.answer_footer_how else R.string.answer_footer_how_no_beep),
            words.get(R.string.answer_footer_when),
            words.get(R.string.answer_footer_tested),
        )
    }
}

/**
 * When callers the user does not know are answered (KnownCallers). Without the
 * call log and the contacts nobody can be told from a contact, so the dialog
 * then stays open after a choice, and offers them - as File names does.
 */
@Composable
private fun StrangersDialog(
    a: AnswerUi,
    state: UiState,
    vm: MainViewModel,
    allow: () -> Unit,
    dismiss: () -> Unit,
) {
    // Left out of what is recorded, they are not answered whatever is chosen
    // here, and allowing nothing would change that.
    val leftOut = !state.ruleOtherNumbers
    val needs = needsToTellStrangers(a, state) && !leftOut
    // As the dialog opened: allowed while it is up, it keeps Done, the choice
    // made already, and not a lone Cancel.
    val closes = rememberSaveable { canTellStrangers(state) }
    val words = words()
    ChoiceDialog(
        title = words.get(R.string.answer_strangers_title),
        intro = words.get(R.string.answer_strangers_intro),
        choices = listOf(false, true),
        selected = a.strangersAtOnce,
        label = { words.get(if (it) R.string.answer_strangers_at_once else R.string.answer_strangers_same_delay) },
        onChoose = vm.answer::setStrangersAtOnce,
        onDismiss = dismiss,
        closeOnChoose = closes,
        footer = if (needs || leftOut) {
            {
                Text(
                    words.get(
                        when {
                            leftOut -> R.string.answer_strangers_left_out
                            state.ruleContacts == CallRules.Contacts.ALL -> R.string.answer_strangers_needs_same
                            // As in strangersSummary.
                            else -> R.string.answer_strangers_needs_nobody
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (leftOut) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        } else {
            null
        },
        action = if (needs) {
            { TextButton(onClick = allow) { Text(words.get(R.string.action_allow)) } }
        } else {
            null
        },
    )
}

@Composable
private fun TakeTimer(since: Long) {
    // The app's clock, which the screen tests fix.
    val clock = LocalNow.current
    var now by androidx.compose.runtime.remember { mutableLongStateOf(clock()) }
    LaunchedEffect(since) {
        while (true) {
            now = clock()
            delay(250)
        }
    }
    Text(
        takeSeconds(now - since),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(16.dp),
    )
}

@Composable
private fun TestDialog(pausedUntil: Long?, beep: Boolean, start: (Boolean, String) -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf("") }
    // Sent as a USSD code, not dialled: no call would come of it, and the
    // next call the user made would be taken as the test.
    val code = number.endsWith("#")
    // Never dialled for a test: the call it made would be an emergency call.
    val emergency = remember(number) { EmergencyPause.isEmergencyNumber(context, number) }
    val words = words()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(words.get(R.string.answer_test_call)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (pausedUntil == null) {
                        // A test's caller hears two sounds: the check tone
                        // before the greeting and the beep after it. "After the
                        // beep" alone was taken for the tone: the caller spoke
                        // over the greeting (the user's account) and the call
                        // was over before the beep had finished - the recorder
                        // logged no "greeting played" (the Honor, 2026-12-08).
                        // So the text names which one.
                        words.get(if (beep) R.string.answer_test_best else R.string.answer_test_best_no_beep)
                    } else {
                        // Whoever calls in its three minutes is answered: in
                        // the day after an emergency call, that may be them.
                        words.get(R.string.answer_test_paused_until, pauseEnd(pausedUntil, words))
                    },
                )
                Text(
                    words.get(R.string.answer_test_or_call),
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { v -> number = v.filter { it.isDigit() || it in "+*#" }.take(32) },
                    label = { Text(words.get(R.string.answer_test_number)) },
                    singleLine = true,
                    isError = code || emergency,
                    supportingText = when {
                        code -> {
                            { Text(words.get(R.string.answer_test_code)) }
                        }
                        emergency -> {
                            { Text(words.get(R.string.answer_test_no_emergency)) }
                        }
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { start(true, "") }, enabled = pausedUntil == null) {
                Text(words.get(R.string.answer_test_someone_calls))
            }
        },
        dismissButton = {
            TextButton(onClick = { start(false, number) }, enabled = number.length >= 3 && !code && !emergency) {
                Text(words.get(R.string.answer_test_call_number))
            }
        },
    )
}

@Composable
private fun CarrierDialog(a: AnswerUi, vm: MainViewModel, dismiss: () -> Unit) {
    val longer = a.carrierSeconds?.let { it < 30 } == true
    val words = words()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(words.get(R.string.answer_carrier_title)) },
        text = { Text(words.get(if (longer) R.string.answer_carrier_dialog_longer else R.string.answer_carrier_dialog_ask)) },
        confirmButton = {
            if (longer) {
                TextButton(onClick = { dismiss(); vm.answer.carrierWaitLonger() }) { Text(words.get(R.string.answer_carrier_wait)) }
            } else {
                TextButton(onClick = { dismiss(); vm.answer.checkCarrier() }) { Text(words.get(R.string.answer_carrier_ask)) }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(words.get(R.string.answer_close)) } },
    )
}

private fun simLabel(a: AnswerUi, id: String): String =
    a.sims.firstOrNull { it.first == id }?.second ?: "SIM"

private fun seconds(s: Int, words: Words): String =
    if (s >= 60 && s % 60 == 0) words.plural(R.plurals.answer_minutes, s / 60, s / 60) else words.plural(R.plurals.answer_seconds, s, s)

internal fun longestLabel(s: Int, words: Words): String =
    if (s == AnsweringMachine.NO_LIMIT) words.get(R.string.answer_no_limit) else seconds(s, words)

/** How long the take has run, in whole seconds. */
internal fun takeSeconds(elapsedMs: Long): String = "%d s".format(Locale.US, (elapsedMs / 1000).coerceAtLeast(0))

/** A time of day, as the screen writes it: in Latin digits in any
 *  language, as the rest of the app's times are (clock) - the phone's own
 *  made Arabic-Indic digits in Arabic or Persian, which the looks' fonts do
 *  not have. */
internal fun timeOfDay(millis: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

/** When a pause ends, with its day: a pause is a day long, so "14:30" alone
 *  would read as today. The month in English, as the words around it are,
 *  and Latin digits (timeOfDay). */
internal fun pauseEnd(millis: Long, words: Words): String =
    SimpleDateFormat(words.get(R.string.date_day_at_time), words.datePatterns.locale).format(Date(millis))

/** The Test call row with no test under way: how the tests came out, and
 *  why an update cleared any (AnswerDiagnostics.Cleared), until a test is
 *  filed again. Tested in AnswerSummaryTest. */
internal fun testedSummary(a: AnswerUi, words: Words): String {
    val results = AnswerDiagnostics.summary(a.results, words)
    val why = when (a.cleared) {
        AnswerDiagnostics.Cleared.VOLTE -> words.get(R.string.answer_cleared_volte)
        AnswerDiagnostics.Cleared.ROUTES -> words.get(R.string.answer_cleared_routes)
        null -> null
    }
    return when {
        why == null -> results ?: words.get(R.string.answer_untested)
        results == null -> why
        else -> "$results. $why"
    }
}

private fun canTellStrangers(state: UiState): Boolean = state.canReadCallLog && state.canReadContacts

/** Chosen, and waiting for the call log or the contacts. */
private fun needsToTellStrangers(a: AnswerUi, state: UiState): Boolean = a.strangersAtOnce && !canTellStrangers(state)

/** Whether callers the user does not know are answered at once as things
 *  are: chosen, able to be told, and not left out of what is recorded - and
 *  so answered - altogether. */
internal fun strangersAtOnce(a: AnswerUi, state: UiState): Boolean =
    a.strangersAtOnce && canTellStrangers(state) && state.ruleOtherNumbers

internal class StrangersSummary(val text: String, val problem: Boolean = false)

/** The row *Numbers not in your contacts*: what happens to them now, which
 *  is not always what was chosen. Tested in AnswerSummaryTest. */
internal fun strangersSummary(a: AnswerUi, state: UiState, words: Words): StrangersSummary = when {
    // Whatever is chosen here: the rules decide who is answered at all.
    !state.ruleOtherNumbers -> StrangersSummary(words.get(R.string.answer_strangers_not_answered))
    // With some contacts left out there, nobody can be answered until then:
    // any caller may be one of them (CallRules.verdict).
    needsToTellStrangers(a, state) -> StrangersSummary(
        words.get(
            if (state.ruleContacts == CallRules.Contacts.ALL) R.string.answer_strangers_needs_same_short else R.string.answer_strangers_needs_nobody_short,
        ),
        problem = true,
    )
    a.strangersAtOnce -> StrangersSummary(words.get(R.string.answer_strangers_at_once))
    else -> StrangersSummary(words.get(R.string.answer_strangers_same_delay))
}

/** The answering machine in a few words, for its row in Settings;
 *  [strangersAtOnce] as the function of that name has it. Tested in
 *  AnswerSummaryTest. */
internal fun answerSummary(a: AnswerUi, words: Words, strangersAtOnce: Boolean = false): String = when {
    a.paused != null -> words.get(R.string.answer_paused)
    a.enabled -> words.plural(
        when {
            a.cleared != null -> if (strangersAtOnce) R.plurals.answer_after_strangers_cleared else R.plurals.answer_after_cleared
            a.results.isEmpty() -> if (strangersAtOnce) R.plurals.answer_after_strangers_untested else R.plurals.answer_after_untested
            else -> if (strangersAtOnce) R.plurals.answer_after_strangers else R.plurals.answer_after
        },
        a.delay, a.delay,
    )
    a.stageOne?.possible == false -> words.get(R.string.answer_not_available)
    // Why it is off, where the user looks: Android's settings guide, a
    // dependent setting with "a brief explanation of why" it is unavailable.
    !a.callTracking -> words.get(R.string.answer_off_tracking)
    else -> words.get(R.string.answer_off)
}

/** The icon the row and the list share. */
internal val messageIcon = SettingsIcons.Voicemail
