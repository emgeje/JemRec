package com.jemcik.jemrec.ui

import com.jemcik.jemrec.R
import com.jemcik.jemrec.XmlWords
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A snackbar in the app's words, its line in Diagnostics' log in English:
 * the log is what a report copies, the same in any language (the user's
 * choice, 2026-12-17).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActionLogTest {

    @Test fun theSnackbarIsInTheAppsWordsAndTheLogInEnglish() = runTest(UnconfinedTestDispatcher()) {
        val state = MutableStateFlow(UiState())
        val log = ActionLog(state) { XmlWords.hungarian }
        val heard = mutableListOf<String>()
        val listening = launch { log.notices.collect { heard += it } }
        log.tell("could not play that recording", R.string.said_could_not_play)
        assertEquals(listOf("Nem sikerült lejátszani a felvételt"), heard)
        assertTrue(state.value.log, state.value.log.contains("] could not play that recording"))
        listening.cancel()
    }

    @Test fun aBulkFailureIsCountedInEach() = runTest(UnconfinedTestDispatcher()) {
        val state = MutableStateFlow(UiState())
        for ((words, shown) in listOf(
            XmlWords.english to "Moved 2 to Recently deleted, could not move 1",
            XmlWords.hungarian to "2 felvétel a Nemrég töröltek közé került, 1 felvételt nem sikerült áthelyezni",
        )) {
            val log = ActionLog(state) { words }
            val heard = mutableListOf<String>()
            val listening = launch { log.notices.collect { heard += it } }
            val parts = listOf(
                TrashActions.Counted({ "moved $it to Recently deleted" }, R.plurals.said_moved_to_trash) to 2,
                TrashActions.Counted({ "could not move $it" }, R.plurals.said_could_not_move) to 1,
            )
            log.tell(TrashActions.Counted.logged(parts)) { TrashActions.Counted.shown(parts, it) }
            assertEquals(listOf(shown), heard)
            assertTrue(state.value.log.contains("] moved 2 to Recently deleted, could not move 1"))
            listening.cancel()
        }
    }
}
