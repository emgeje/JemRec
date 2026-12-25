package com.jemcik.jemrec.capture

/**
 * What the call service's own notification says (CallMonitorService), from
 * what the service knows at that moment. Pure: which notice it is, as a
 * [Says]; its words, in the app's language, are CallNoticeWords'.
 */
internal object CallNotice {

    data class State(
        /** The recorder's wakes say a call is up. */
        val callUp: Boolean,
        /** The recorder is recording it. */
        val recording: Boolean,
        /** A save failed: the user is told why, by tapping. */
        val notRecording: Boolean,
        /** The recording stopped mid-call, and whether it is tried again. */
        val stopped: Stopped? = null,
        /** The ticket of the message the answering machine is taking, if one is. */
        val messageTicket: String?,
        /** That message is a test call of the answering machine. */
        val testing: Boolean,
        /** Watching the recorder after a USB cable went in or came out. */
        val checkingRecorder: Boolean,
        /** Up only to post the background-kill warning. */
        val warningOnly: Boolean,
        /** Ask first's ticket for the call up, while Record can still be
         *  tapped (RecordPrompt.ticket): not answered, or answered Not now. */
        val recordTicket: String? = null,
        /** A phone call, and phone calls are switched off: up here only once
         *  the user took one the answering machine answered, its message
         *  kept and the rest not recorded, or once a recorder lost during a
         *  recorded one came back to the switch off. */
        val phoneCallsOff: Boolean = false,
        /** The same for a messenger's call, its app switched off since it
         *  began. */
        val messengerOff: Boolean = false,
    )

    data class Notice(
        val says: Says,
        /** Shown after Android's ten seconds, if still up, rather than at once. */
        val deferred: Boolean,
        /** The ticket Talk to them and Hang up carry; no buttons without one. */
        val buttonTicket: String?,
        /** The ticket Record carries; no Record without one. */
        val recordTicket: String? = null,
    )

    /** Which notice: each has its title and text (CallNoticeWords). */
    enum class Says {
        CHECKING_JEMREC,
        CHECKING_RECORDER,
        TESTING_MACHINE,
        TAKING_MESSAGE,
        STOPPED_TRYING,
        STOPPED_FOR_GOOD,
        RECORDING,
        NOT_RECORDING_RECORD,
        NOT_RECORDING_WHY,
        NOT_RECORDING_PHONE_CALLS_OFF,
        NOT_RECORDING_MESSENGER_OFF,
        IN_PROGRESS,
    }

    enum class Stopped {
        /** Being tried again: the recorder's capture, failed too often,
         *  every 10 s (RestartPolicy), or stalled - nothing reached the
         *  recording for 5 s, no read failing (StallWatch) - or the recorder
         *  itself, found gone mid-call, every 30 s or at once on Wi-Fi's
         *  return (RecorderWatch). */
        TRYING,

        /** The encoder or its file ended: nothing more of this call. */
        FOR_GOOD,
    }

    fun of(s: State): Notice {
        val ticket = s.messageTicket
        // Only the cable watch, no call: a check that ends in seconds when the
        // cable changed nothing, and so the one notification here that waits.
        val cableOnly = s.checkingRecorder && !s.callUp && !s.recording && ticket == null
        // The background-kill warning's wake, no call and no cable watch: over
        // as soon as the warning is posted, so it waits, and is never seen.
        val warningWake = s.warningOnly && !s.checkingRecorder && !s.callUp && !s.recording && ticket == null
        // Ask first, the call not recorded: Record here to its end, whatever
        // became of the question - answered Not now, swiped away, or still up.
        // Until 1.8 Not now was the last word on a call, and a user on One UI,
        // where a banner goes by itself, found no way back to it.
        val record = s.recordTicket?.takeIf { s.callUp && !s.recording && ticket == null }
        // This service only exists during a call, so the notification only
        // says what it is doing about THIS call. "Recording call" while it
        // records; "Call in progress" in the gap before recording starts.
        val says = when {
            warningWake -> Says.CHECKING_JEMREC
            cableOnly -> Says.CHECKING_RECORDER
            ticket != null && s.testing -> Says.TESTING_MACHINE
            ticket != null -> Says.TAKING_MESSAGE
            s.recording && s.stopped == Stopped.TRYING -> Says.STOPPED_TRYING
            s.recording && s.stopped == Stopped.FOR_GOOD -> Says.STOPPED_FOR_GOOD
            s.recording -> Says.RECORDING
            record != null -> Says.NOT_RECORDING_RECORD
            s.notRecording -> Says.NOT_RECORDING_WHY
            s.callUp && s.phoneCallsOff -> Says.NOT_RECORDING_PHONE_CALLS_OFF
            s.callUp && s.messengerOff -> Says.NOT_RECORDING_MESSENGER_OFF
            else -> Says.IN_PROGRESS
        }
        return Notice(says, deferred = cableOnly || warningWake, buttonTicket = ticket, recordTicket = record)
    }
}
