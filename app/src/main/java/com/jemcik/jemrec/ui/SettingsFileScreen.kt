package com.jemcik.jemrec.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.jemcik.jemrec.R
import com.jemcik.jemrec.Words
import com.jemcik.jemrec.recordings.FileNames
import com.jemcik.jemrec.words

/**
 * Export or import settings (SettingsFile): the two rows, then - a file
 * picked - what it would change, and after an import what is left to do by
 * hand. One at a time, each in the place of the one before.
 */
@Composable
fun SettingsFileScreen(
    state: UiState,
    vm: MainViewModel,
    askForCallLog: () -> Unit,
    save: () -> Unit,
    pick: () -> Unit,
    pickFolder: (android.net.Uri?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val file = state.settingsFile
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when {
            file.asking -> {
                // Allowed on Android's own page, where its dialog no longer
                // comes: seen as JemRec is back on the screen.
                if (file.needsContacts && state.canReadContacts) LaunchedEffect(Unit) { vm.settingsFile.permissionsAnswered() }
                Asking(file, vm, askForCallLog)
            }
            file.imported != null -> Imported(state, vm, askForCallLog, pickFolder)
            else -> ExportAndImport(state, save, pick)
        }
    }
}

@Composable
private fun ExportAndImport(state: UiState, save: () -> Unit, pick: () -> Unit) {
    val file = state.settingsFile
    val words = words()
    Column {
        SettingsGroup {
            row {
                SettingsRow(
                    title = words.get(R.string.settings_file_export),
                    summary = file.exportProblem ?: exportSummary(state, words),
                    summaryColor = problemColor(file.exportProblem),
                    icon = SettingsIcons.Upload,
                    onClick = save,
                    enabled = !file.working,
                )
            }
            row {
                SettingsRow(
                    title = words.get(R.string.settings_file_import),
                    summary = file.importProblem ?: words.get(R.string.settings_file_import_summary),
                    summaryColor = problemColor(file.importProblem),
                    icon = SettingsIcons.Download,
                    onClick = pick,
                    enabled = !file.working,
                )
            }
        }
        SettingsFooter(words.get(R.string.settings_file_footer))
    }
}

@Composable
private fun problemColor(problem: String?) =
    if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

/** What the file will hold of other people: their numbers, while the rules
 *  name them, or that they cannot be read. With none it says why: "No names,
 *  numbers or recordings" read as never any (the user, on the Honor,
 *  2026-12-22). People chosen before stay on the list while the rules go by
 *  nobody, so "nobody is chosen" is not said of those. */
internal fun exportSummary(state: UiState, words: Words): String = words.get(
    when {
        !SettingsFile.needsPeople(state.ruleContacts) -> R.string.settings_file_export_no_people
        !state.canReadContacts -> R.string.settings_file_export_no_contacts
        state.ruleChosen.isEmpty() -> R.string.settings_file_export_nobody
        // Not how many: one with no number is not in it.
        else -> R.string.settings_file_export_people
    },
)

/** Over the list of an import not made yet. */
internal fun askingWords(file: SettingsFileUi, words: Words): String = when {
    file.lookedAgain -> words.get(R.string.settings_file_looked_again)
    file.changes.isEmpty() -> words.get(R.string.settings_file_nothing_else)
    else -> words.plural(R.plurals.settings_file_would_change, file.changes.size, file.changes.size)
}

@Composable
private fun Asking(file: SettingsFileUi, vm: MainViewModel, askForCallLog: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val words = words()
    Said(askingWords(file, words))
    if (file.needsContacts) {
        SettingsGroup {
            row {
                SettingsRow(
                    title = words.get(R.string.settings_file_allow_permissions),
                    summary = words.plural(R.plurals.settings_file_to_find, file.left.people, file.left.people),
                    icon = Icons.Filled.Person,
                    onClick = askForCallLog,
                    enabled = !file.working,
                )
            }
        }
    }
    if (file.changes.isNotEmpty()) {
        SettingsGroup {
            file.changes.forEach { change ->
                row(key = change.title) {
                    SettingsRow(
                        title = change.title,
                        summary = "${change.from} → ${change.to}" + change.note?.let { "\n$it" }.orEmpty(),
                        summaryColor = if (change.alarm) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    // Each by name, however many: a number is matched as Android matches a
    // caller's, and the user is the one who can tell who it should be.
    if (file.people.isNotEmpty()) {
        SettingsGroup(file.peopleLine) {
            file.people.forEachIndexed { i, person ->
                row(key = "$i ${person.name}") {
                    SettingsRow(
                        title = person.name,
                        summary = person.note,
                        leading = { CallerAvatar(caller = person.name, photo = null) },
                    )
                }
            }
        }
    }
    NotUsed(file.notUsed)
    if (file.changes.isEmpty()) {
        ButtonPair(listOf(words.get(R.string.action_cancel))) { _, modifier -> CancelButton(file, vm, modifier) }
    } else {
        ButtonPair(listOf(words.get(R.string.action_cancel), words.get(R.string.settings_file_import_button))) { i, modifier ->
            if (i == 0) {
                CancelButton(file, vm, modifier)
            } else {
                Button(
                    onClick = { haptics.confirm(); vm.settingsFile.import() },
                    enabled = !file.working,
                    modifier = modifier,
                ) { ButtonLabel(words.get(R.string.settings_file_import_button)) }
            }
        }
    }
}

@Composable
private fun CancelButton(file: SettingsFileUi, vm: MainViewModel, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    FilledTonalButton(
        onClick = { haptics.tap(); vm.settingsFile.cancel() },
        enabled = !file.working,
        modifier = modifier,
    ) { ButtonLabel(words().get(R.string.action_cancel)) }
}

@Composable
private fun Said(words: String) {
    Text(words, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun NotUsed(notUsed: List<String>) {
    notUsed.forEach { TipCard(it) }
}

@Composable
private fun Imported(state: UiState, vm: MainViewModel, askForCallLog: () -> Unit, pickFolder: (android.net.Uri?) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val answer by vm.answer.state.collectAsState()
    val file = state.settingsFile
    val words = words()
    val imported = file.imported ?: 0
    Said(
        when {
            // Not where some of the file was not used, or somebody in it is not
            // here: that is said below.
            imported == 0 && file.notUsed.isEmpty() && file.left.missing.isEmpty() -> words.get(R.string.settings_file_had_all)
            imported == 0 -> words.get(R.string.settings_file_nothing_changed)
            else -> words.plural(R.plurals.settings_file_changed, imported, imported)
        },
    )
    NotUsed(file.notUsed)
    val left = leftToDo(file.left, state, answer, words)
    if (left.isNotEmpty()) {
        SettingsGroup(words.get(R.string.settings_file_left_title)) {
            left.forEach { line ->
                row(key = line.title) {
                    SettingsRow(
                        title = line.title,
                        summary = line.summary,
                        onClick = {
                            when (line.place) {
                                LeftToDo.Place.PERMISSIONS -> askForCallLog()
                                LeftToDo.Place.FOLDER -> pickFolder(vm.folderPickerStart())
                                LeftToDo.Place.HONOR_FOLDER -> pickFolder(FileNames.honorFolderUri)
                                LeftToDo.Place.WHOSE_CALLS -> vm.showScreen(Screen.WHOSE_CALLS)
                                LeftToDo.Place.MACHINE -> vm.showScreen(Screen.ANSWERING_MACHINE)
                                LeftToDo.Place.CALLER_NAMES -> vm.showScreen(Screen.MESSENGER_CALLS)
                                LeftToDo.Place.RECORD_BUTTON -> vm.showSettingsAt(SettingsSpot.RECORD_BUTTON)
                                LeftToDo.Place.START_WITHOUT_WIFI -> vm.showSettingsAt(SettingsSpot.START_WITHOUT_WIFI)
                                LeftToDo.Place.MONO -> vm.showSettingsAt(SettingsSpot.MONO)
                            }
                        },
                    )
                }
            }
        }
    }
    ButtonPair(listOf(words.get(R.string.action_done))) { _, modifier ->
        FilledTonalButton(onClick = { haptics.tap(); vm.settingsFile.cancel() }, modifier = modifier) { ButtonLabel(words.get(R.string.action_done)) }
    }
}
