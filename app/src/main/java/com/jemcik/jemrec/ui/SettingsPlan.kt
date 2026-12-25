package com.jemcik.jemrec.ui

import android.content.Context
import androidx.annotation.StringRes
import com.jemcik.jemrec.R
import com.jemcik.jemrec.Words
import com.jemcik.jemrec.calls.CallLogLookup
import com.jemcik.jemrec.calls.CallRules
import com.jemcik.jemrec.capture.PhoneCallsSetting
import com.jemcik.jemrec.capture.RecordingMode
import com.jemcik.jemrec.recordings.FileNames
import com.jemcik.jemrec.ui.SettingsFile.Outcome
import com.jemcik.jemrec.words

/** One line of what an import would change; [alarm] in red. */
data class SettingsChange(
    val title: String,
    val from: String,
    val to: String,
    val note: String? = null,
    val alarm: Boolean = false,
)

/** Someone in the file, by the name in this phone's contacts - or, not among
 *  them, a number - with what else there is to say; or someone chosen here
 *  whom the file does not have. */
data class FilePerson(val name: String, val note: String? = null)

/** What a phone had that does not travel, by its [word] in the file: the
 *  user of the next one has it to do by hand. */
enum class ByHand(val word: String) {
    FOLDER("folder"),
    MACHINE("answering_machine"),
    RECORD_BUTTON("record_button"),
    CALLER_NAMES("caller_names"),
    START_WITHOUT_WIFI("start_without_wifi"),
    MONO("mono"),
}

/** What an import leaves to the user, as the file has it: which of it is
 *  still to do is [leftToDo]'s to say. */
data class LeftByHand(
    val had: Set<ByHand> = emptySet(),
    /** The rules ask for people, and none could be put in. */
    val nobodyChosen: Boolean = false,
    /** How many people the file has, and the numbers of those not among
     *  this phone's contacts. */
    val people: Int = 0,
    val missing: List<String> = emptyList(),
    /** The links to those chosen here once the import was done: the missing
     *  are in once as many others are. */
    val chosen: Set<String> = emptySet(),
)

/**
 * What a settings file comes to on this phone, worked out before anything is
 * changed: the lines the user is shown and the saves an import makes, from
 * one look, so that what is done is what was said.
 */
internal class SettingsPlan(
    val changes: List<SettingsChange>,
    /** What of the file cannot be used here, and why. */
    val notUsed: List<String>,
    /** The file's people wait for the contacts to be allowed. */
    val needsContacts: Boolean,
    /** And imported without them, what is said of it. */
    val withoutContacts: String?,
    val left: LeftByHand,
    val saves: List<(SettingsFile.Switches) -> Unit>,
    /** The rules to put in, and the people for them, if they change. */
    val rules: SettingsFile.Rules?,
    val people: List<ChosenPeople.Person>,
    /** Them, those not found and those no longer chosen, as shown, under
     *  what the list is for. */
    val peopleShown: List<FilePerson>,
    val peopleLine: String?,
) {
    companion object {
        /** Blocking: the contacts are asked about each number. */
        fun of(context: Context, file: SettingsFile.Contents): SettingsPlan {
            val words = context.words
            val changes = mutableListOf<SettingsChange>()
            val notUsed = mutableListOf<String>()
            val saves = mutableListOf<(SettingsFile.Switches) -> Unit>()
            var unusable = file.unknown
            for (setting in SettingsFile.SETTINGS) {
                val value = file.values[setting.name] ?: continue
                unusable += setting.leftOut(value)
                when (val outcome = setting.outcome(context, value)) {
                    Outcome.Unusable -> unusable++
                    Outcome.Same -> Unit
                    is Outcome.NotHere -> notUsed += outcome.why
                    is Outcome.Changes -> {
                        changes += outcome.change
                        saves += outcome.save
                    }
                }
            }
            val rules = file.rules?.let { rules(context, it, notForRecording(context, file), words) } ?: RulesPlan()
            rules.change?.let { changes.add(0, it) }
            if (!rules.needsContacts) rules.held?.let { notUsed += it }
            if (unusable > 0) {
                notUsed += words.plural(R.plurals.settings_file_unusable, unusable, unusable)
            }
            return SettingsPlan(
                changes, notUsed, rules.needsContacts,
                withoutContacts = rules.held.takeIf { rules.needsContacts },
                left = LeftByHand(file.byHand, rules.held != null, file.rules?.people.orEmpty().size, rules.missing),
                saves = saves,
                rules = file.rules.takeIf { rules.change != null },
                people = rules.people,
                peopleShown = rules.shown,
                peopleLine = rules.line,
            )
        }
    }
}

/** Why the rules on whose calls to record decide only whom the answering
 *  machine answers once [file] is imported - phone calls switched off, or
 *  JemRec asking about each - as the note that says so, or null where they
 *  decide the recording too. */
@StringRes
private fun notForRecording(context: Context, file: SettingsFile.Contents): Int? {
    val mode = RecordingMode.entries.firstOrNull { it.name == file.values["recording_mode"] } ?: RecordingMode.of(context)
    val phoneCalls = file.values[PhoneCallsSetting.KEY] as? Boolean ?: PhoneCallsSetting.of(context)
    return when {
        !phoneCalls -> R.string.settings_file_note_phone_calls_off
        mode == RecordingMode.ON_DEMAND -> R.string.settings_file_note_ask_first
        else -> null
    }
}

/** What the file's rules on whose calls to record come to here. */
private class RulesPlan(
    val change: SettingsChange? = null,
    val people: List<ChosenPeople.Person> = emptyList(),
    val shown: List<FilePerson> = emptyList(),
    val line: String? = null,
    val missing: List<String> = emptyList(),
    val needsContacts: Boolean = false,
    /** Why the file's rules do not go in, in words: this phone's stay. */
    val held: String? = null,
)

/** Said wherever the file's rules on whose calls to record are not used: with
 *  nothing said, an import that left them out read as one that had nothing to
 *  change (1.23's review). */
internal fun rulesHeld(words: Words, @StringRes why: Int, vararg args: Any): String =
    words.get(R.string.settings_file_held, words.get(why, *args))

/**
 * "Only these people" with nobody chosen records no contact at all, so rules
 * that ask for people go in with at least one of them, or not at all: the
 * file's choice, its other-numbers switch and its people together.
 */
private fun rules(context: Context, wanted: SettingsFile.Rules, @StringRes notRecording: Int?, words: Words): RulesPlan {
    val now = SettingsFile.Rules(CallRules.contacts(context), CallRules.otherNumbers(context), null)
    if (!wanted.needsPeople) {
        val change = ruleChange(now, wanted, ChosenPeople.count(context), people = 0, notRecording, words)
        // All but nobody and all are one rule in two settings, in their words too.
        return RulesPlan(change.takeUnless { it.from == it.to })
    }
    if (wanted.people.isNullOrEmpty()) {
        val whom = when (wanted.leftOut) {
            0 -> rulesHeld(words, R.string.settings_file_held_nobody)
            1 -> rulesHeld(words, R.string.settings_file_held_one_unread)
            else -> words.get(R.string.settings_file_held, words.plural(R.plurals.settings_file_held_unread, wanted.leftOut, wanted.leftOut))
        }
        return RulesPlan(held = whom)
    }
    if (!CallLogLookup.photosGranted(context)) {
        return RulesPlan(needsContacts = true, held = rulesHeld(words, R.string.settings_file_held_contacts_denied))
    }
    val looked = ChosenPeople.find(context, wanted.people)
    val here = ChosenPeople.here(context)
    if (looked == null || here == null) return RulesPlan(held = rulesHeld(words, R.string.settings_file_held_contacts_silent))
    if (looked.found.isEmpty()) {
        val nobody = if (looked.missing.size == 1) R.string.settings_file_held_one_missing else R.string.settings_file_held_none_found
        return RulesPlan(held = rulesHeld(words, nobody), missing = looked.missing)
    }
    val ids = looked.found.map { it.id }.toSet()
    if (wanted.contacts == now.contacts && wanted.others == now.others && here.map { it.id }.toSet() == ids) {
        return RulesPlan(missing = looked.missing)
    }
    // A number in no contact is one of the other numbers to the rules
    // (CallRules.keeps), whoever it is.
    val stranger = words.get(
        when {
            notRecording != null ->
                if (wanted.others) R.string.settings_file_stranger_answered else R.string.settings_file_stranger_not_answered
            else -> if (wanted.others) R.string.settings_file_stranger_recorded else R.string.settings_file_stranger_not_recorded
        },
    )
    val shown = looked.found.map { FilePerson(it.name, looked.apart[it.id]?.let { numbers -> apart(numbers, words) }) } +
        looked.missing.map { FilePerson(it, stranger) } +
        here.filterNot { it.id in ids }.map { FilePerson(it.name, words.get(R.string.settings_file_taken_off)) }
    return RulesPlan(
        ruleChange(now, wanted, here.size, looked.found.size, notRecording, words), looked.found, shown,
        line = rulesListLine(rulesState(wanted, looked.found.size, recording = notRecording == null), words),
        missing = looked.missing,
    )
}

/** Of someone found, whose contact here has not every number the file has for
 *  them - or is someone else, of the same landline. Calls with those numbers
 *  go by whoever has them here, a contact not chosen or the switch for other
 *  numbers, and the name alone would not say so. */
private fun apart(numbers: List<String>, words: Words): String {
    val more = numbers.size - 1
    return if (more == 0) {
        words.get(R.string.settings_file_apart, numbers.first())
    } else {
        words.plural(R.plurals.settings_file_apart_more, more, numbers.first(), more)
    }
}

/** [rules] with [chosen] people in their list, for Settings' own words of
 *  them: as if JemRec could tell who calls - what they are without that is in
 *  what is left to do. */
private fun rulesState(rules: SettingsFile.Rules, chosen: Int, recording: Boolean) = UiState(
    automatic = recording, canReadCallLog = true, canReadContacts = true,
    ruleContacts = rules.contacts, ruleOtherNumbers = rules.others,
    ruleChosen = List(chosen) { CallRules.Chosen("$it", "", null) },
)

private fun ruleChange(
    now: SettingsFile.Rules,
    wanted: SettingsFile.Rules,
    here: Int,
    people: Int,
    @StringRes notRecording: Int?,
    words: Words,
): SettingsChange {
    // Settings says no more of the rules in Ask first, or with phone calls
    // off, than that they are not used for recording; what they are changed to is said all the same.
    fun said(rules: SettingsFile.Rules, chosen: Int) = rulesSummary(rulesState(rules, chosen, recording = true), words).let {
        if (it.nothing && notRecording != null) RulesSummary(words.get(R.string.settings_file_nobody)) else it
    }
    val to = said(wanted, people)
    val from = said(now, here)
    return SettingsChange(
        words.get(R.string.whose_calls_title), from.text,
        // As many people, and not the same ones.
        if (wanted.needsPeople && to.text == from.text) words.get(R.string.settings_file_not_same, to.text) else to.text,
        note = notRecording?.let { words.get(it) },
        alarm = to.nothing,
    )
}

/** As many numbers as a row's three lines have room for, and how many more. */
private const val NUMBERS_SHOWN = 2

private fun numbers(all: List<String>, words: Words): String {
    val shown = all.take(NUMBERS_SHOWN).joinToString(words.get(R.string.list_separator))
    val more = all.size - NUMBERS_SHOWN
    return if (more > 0) words.plural(R.plurals.settings_file_numbers_more, more, shown, more) else shown
}

/** One thing still to do by hand after an import, and where it is done. */
internal data class LeftToDo(val place: Place, val title: String, val summary: String) {
    enum class Place { FOLDER, HONOR_FOLDER, WHOSE_CALLS, MACHINE, RECORD_BUTTON, CALLER_NAMES, START_WITHOUT_WIFI, MONO, PERMISSIONS }
}

/**
 * What is still to do of [left], as the settings are now: a line goes once
 * its thing is done, wherever the user did it.
 */
internal fun leftToDo(left: LeftByHand, state: UiState, answer: AnswerUi, words: Words): List<LeftToDo> = buildList {
    fun line(place: LeftToDo.Place, title: String, summary: String) = add(LeftToDo(place, title, summary))
    fun line(place: LeftToDo.Place, @StringRes title: Int, @StringRes summary: Int) = line(place, words.get(title), words.get(summary))
    val honorNames = state.fileNames == FileNames.Format.HONOR
    if (!state.canReadCallLog || !state.canReadContacts) {
        val rulesSet = state.ruleContacts != CallRules.Contacts.ALL || !state.ruleOtherNumbers
        val fileNames = state.fileNames != FileNames.Format.DATE && !state.canReadCallLog
        val waiting = listOfNotNull(
            words.get(R.string.whose_calls_title).takeIf { rulesSet || left.nobodyChosen },
            // A number is the call log's to give, a name too: the contacts
            // only add to it.
            words.get(R.string.file_names_title).takeIf { fileNames },
            words.get(R.string.settings_file_the_machine)
                .takeIf { (answer.enabled || ByHand.MACHINE in left.had) && strangersSummary(answer, state, words).problem },
        )
        if (waiting.isNotEmpty()) {
            // "File names" is a plural in English: it needs them as more than one does.
            val one = waiting.size == 1 && !fileNames
            val whatWaits = if (waiting.size == 1) {
                waiting[0]
            } else {
                words.get(R.string.settings_file_list_and, waiting.dropLast(1).joinToString(words.get(R.string.list_separator)), waiting.last())
            }
            line(
                LeftToDo.Place.PERMISSIONS,
                words.get(R.string.settings_file_allow_permissions),
                words.get(if (one) R.string.settings_file_needs_them else R.string.settings_file_need_them, whatWaits).replaceFirstChar(Char::uppercase),
            )
        }
    }
    if (honorNames && state.honorDialer && !state.inHonorFolder) {
        line(LeftToDo.Place.HONOR_FOLDER, words.get(R.string.settings_file_choose_folder_named, FileNames.HONOR_FOLDER), words.get(R.string.settings_file_honor_folder))
    } else if (ByHand.FOLDER in left.had && state.usingDefaultFolder) {
        line(LeftToDo.Place.FOLDER, R.string.settings_file_choose_folder, R.string.settings_file_choose_folder_summary)
    }
    val peopleIn = SettingsFile.needsPeople(state.ruleContacts) && state.ruleChosen.isNotEmpty()
    if (left.nobodyChosen && left.missing.isEmpty() && !peopleIn) {
        line(LeftToDo.Place.WHOSE_CALLS, R.string.settings_file_choose_people, R.string.settings_file_choose_people_summary)
    }
    if (left.missing.isNotEmpty() && state.ruleChosen.count { it.key !in left.chosen } < left.missing.size) {
        line(
            LeftToDo.Place.WHOSE_CALLS,
            words.plural(R.plurals.settings_file_add_missing, left.missing.size, left.missing.size),
            words.get(R.string.settings_file_add_missing_summary, numbers(left.missing, words)),
        )
    }
    if (ByHand.MACHINE in left.had && !answer.enabled) {
        line(
            LeftToDo.Place.MACHINE, R.string.settings_file_turn_on_machine,
            if (answer.greetingSeconds == null) R.string.settings_file_greeting_first else R.string.settings_file_greeting_here,
        )
    }
    if (ByHand.RECORD_BUTTON in left.had && !state.callButton && !state.automatic) {
        line(LeftToDo.Place.RECORD_BUTTON, R.string.settings_file_turn_on_button, R.string.settings_file_allow_each_phone)
    }
    if (ByHand.CALLER_NAMES in left.had && !state.voipNames && state.voipSupported && state.voipEnabled.isNotEmpty() && state.voipInstalled.isNotEmpty()) {
        line(LeftToDo.Place.CALLER_NAMES, R.string.settings_file_turn_on_names, R.string.settings_file_names_each_phone)
    }
    if (ByHand.START_WITHOUT_WIFI in left.had && !state.startWithoutWifi) {
        line(LeftToDo.Place.START_WITHOUT_WIFI, R.string.settings_file_turn_on_no_wifi, R.string.settings_file_no_wifi_summary)
    }
    if (ByHand.MONO in left.had && !state.monoCalls) {
        line(LeftToDo.Place.MONO, R.string.settings_file_mono, R.string.settings_file_mono_summary)
    }
}
