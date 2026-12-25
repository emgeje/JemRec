package com.jemcik.jemrec.ui

import android.app.Application
import android.content.IntentSender
import androidx.annotation.PluralsRes
import com.jemcik.jemrec.R
import com.jemcik.jemrec.Words
import com.jemcik.jemrec.recordings.BulkDeleteResult
import com.jemcik.jemrec.recordings.DeleteResult
import com.jemcik.jemrec.recordings.MediaStoreRecordings
import com.jemcik.jemrec.recordings.Recording
import com.jemcik.jemrec.recordings.RecordingLibrary
import com.jemcik.jemrec.recordings.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Recently deleted's buttons, and Android's question for what it wants
 * confirmed before JemRec moves, restores or deletes it - asked here for
 * the list's delete and auto-delete too.
 */
internal class TrashActions(
    private val app: Application,
    private val state: MutableStateFlow<UiState>,
    private val log: ActionLog,
    private val actions: Actions,
    private val reading: Reading,
) {
    /** What the question Android is asking is moving or deleting, null when
     *  none is out: the answer says only yes or no, and a yes takes their
     *  notifications with them. Empty for a restore. */
    private var asking: List<String>? = null

    /** What the question out deletes for good: a yes marks the calls of
     *  those gone since gone in the call ledger (Trash.leftUnlessListed).
     *  Empty for a move to the trash or back. */
    private var askingGone: List<Recording> = emptyList()

    /** What a no to the question out is said as: a restore's was "deletion
     *  cancelled". */
    private var refusedAs = DELETION_CANCELLED

    /** Questions waiting for the one out to be answered, each with what it
     *  moves and how a no is said: two deletes, each with its own, held one
     *  between them - the first was never asked, or its yes took the other's
     *  notifications. */
    private val questions = ArrayDeque<Question>()

    private data class Question(val request: IntentSender, val leaving: List<String>, val refused: String, val gone: List<Recording>)

    /** Back out of the trash, as it was. */
    fun restore(recording: Recording) = actions.run(Action.RESTORE) {
        when (val result = withContext(Dispatchers.IO) { Trash.restore(app, recording) }) {
            is DeleteResult.Deleted -> log.say("restored ${recording.name}")
            is DeleteResult.NeedsConsent -> askAndroid(result.request, refused = RESTORE_CANCELLED)
            // A snackbar too, as Restore all's: the row stayed, and only
            // Diagnostics said why.
            is DeleteResult.Failed -> log.tell(
                "could not restore ${recording.name}: ${result.error.message}",
                R.string.said_could_not_restore, recording.name, result.error.message.orEmpty(),
            )
        }
        reading.now()
    }

    /** Recently deleted's Restore all: every recording in it back in the list. */
    fun restoreAll() = actions.run(Action.RESTORE_ALL) {
        val all = state.value.trashed
        if (all.isEmpty()) return@run
        val result = withContext(Dispatchers.IO) { Trash.restoreAll(app, all) }
        report(result, done = Counted({ "restored $it" }, R.plurals.said_restored), refused = RESTORE_CANCELLED)
        reading.now()
    }

    fun askEmptyTrash() = state.update { it.copy(confirmingEmptyTrash = true) }

    fun cancelEmptyTrash() = state.update { it.copy(confirmingEmptyTrash = false) }

    /** Delete all for good, once asked: what is in Recently deleted is gone,
     *  and cannot be restored. When free, as the dialog's yes is not a tap
     *  to drop. */
    fun confirmEmptyTrash() {
        state.update { it.copy(confirmingEmptyTrash = false) }
        // What the question counted, read as it is answered: read after the
        // wait for busy, a recording trashed meanwhile went for good unasked.
        // Less what a yes still waiting its turn has: said yes to again
        // while busy, the second deleted the files again - "could not" for
        // those gone, or a second "deleted for good" (Claims).
        val all = claims.take(state.value.trashed)
        if (all.isEmpty()) return
        actions.run(Action.DELETE_FOR_GOOD) {
            try {
                // Those still in Recently deleted once its turn comes: one
                // gone meanwhile was "could not" after it had gone. By where
                // each is: a name is listed once for each place it is in.
                val listed = state.value.trashed.associateBy { it.uri }
                val still = all.mapNotNull { listed[it.uri] }
                val result = withContext(Dispatchers.IO) { Trash.deleteForGood(app, still) }
                // Any list open reads it again (RecordingsList's delete).
                if (result.deleted > 0) RecordingLibrary.announce("deleted for good")
                report(result, done = Counted({ "deleted for good $it" }, R.plurals.said_deleted_for_good), leaving = true, forGood = true)
                reading.now()
            } finally {
                claims.letGo(all)
            }
        }
    }

    private val claims = Claims()

    /** How a bulk restore or delete went - Recently deleted's and the list's
     *  own Delete - in the log, a failure in a snackbar too, and Android's
     *  question next for what it wants confirmed: counted as asked, not as
     *  failed. [done] and [couldNot] word each count, in the log's English
     *  and the snackbar's words; [leaving], the question takes their
     *  notifications with a yes. */
    fun report(
        result: BulkDeleteResult,
        done: Counted,
        couldNot: Counted = COULD_NOT_DO,
        leaving: Boolean = false,
        refused: String = DELETION_CANCELLED,
        forGood: Boolean = false,
    ) {
        // What Android is asked about, as named: not what was left over of
        // the count asked to act on, where one found back in the list
        // (Trash.deleteForGood) was counted as asked about (1.19's lows, G4).
        val asked = result.disputed.size
        val parts = listOfNotNull(
            (done to result.deleted).takeIf { result.deleted > 0 },
            (ASKING to asked).takeIf { result.needsConsent != null && asked > 0 },
            (couldNot to result.failed).takeIf { result.failed > 0 },
        )
        val summary = Counted.logged(parts)
        if (result.failed > 0) {
            log.tell(summary) { Counted.shown(parts, it) }
        } else if (summary.isNotEmpty()) {
            log.say(summary)
        }
        result.needsConsent?.let {
            askAndroid(it, if (leaving) result.disputed else emptyList(), refused, if (forGood) result.disputedRecordings else emptyList())
        }
    }

    /** Android's question for [request], over whichever screen is up
     *  (MainScreen launches it); a yes takes [leaving]'s notifications, and
     *  marks the calls of [gone]'s rows deleted for good. */
    fun askAndroid(
        request: IntentSender,
        leaving: List<String> = emptyList(),
        refused: String = DELETION_CANCELLED,
        gone: List<Recording> = emptyList(),
    ) {
        if (asking != null) {
            questions.addLast(Question(request, leaving, refused, gone))
            return
        }
        asking = leaving
        askingGone = gone
        refusedAs = refused
        state.update { it.copy(deleteConsent = request) }
    }

    /** Android's dialog is up: the request is spent. Left set, a new screen -
     *  rotated, re-themed behind the dialog - launched it a second time. */
    fun onDeleteConsentShown() = state.update { it.copy(deleteConsent = null) }

    /** The system delete dialog has closed, one way or the other. */
    fun onDeleteConsentResult(granted: Boolean) {
        state.update { it.copy(deleteConsent = null) }
        if (!granted) log.say(refusedAs)
        reading.refresh()
        val left = asking.orEmpty()
        val gone = askingGone
        asking = null
        askingGone = emptyList()
        // Each that left the list with the yes; one by the same name still
        // listed keeps its notice (Trash.leftUnlessListed). Off the main
        // thread: the list is read for it.
        if (granted && (left.isNotEmpty() || gone.isNotEmpty())) {
            OUTLIVING.launch(Dispatchers.IO) {
                // Each whose row is gone: a yes is no proof (isGone).
                Trash.leftUnlessListed(app, left.toSet(), gone.filter { MediaStoreRecordings.isGone(app, it.uri) })
            }
        }
        questions.removeFirstOrNull()?.let { askAndroid(it.request, it.leaving, it.refused, it.gone) }
    }

    /** A count in words: [logged] in English for the log, [shown] for the
     *  snackbar (report). */
    class Counted(val logged: (Int) -> String, @param:PluralsRes val shown: Int) {
        companion object {
            /** Each count in the log's English, joined. */
            fun logged(parts: List<Pair<Counted, Int>>): String = parts.joinToString(", ") { (c, n) -> c.logged(n) }

            /** Each count in [words], joined as they join a list. */
            fun shown(parts: List<Pair<Counted, Int>>, words: Words): String =
                parts.joinToString(words.get(R.string.list_separator)) { (c, n) -> words.plural(c.shown, n, n) }
        }
    }

    private companion object {
        val COULD_NOT_DO = Counted({ "could not do $it" }, R.plurals.said_could_not_do)
        val ASKING = Counted({ "asking Android about $it" }, R.plurals.said_asking_android)
        const val DELETION_CANCELLED = "deletion cancelled"
        const val RESTORE_CANCELLED = "restore cancelled"
    }
}
