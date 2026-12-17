package com.jemcik.jemrec.capture

import com.jemcik.jemrec.capture.CallNotice.Notice
import com.jemcik.jemrec.capture.CallNotice.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** What the call service's notification says, in its order of precedence. */
class CallNoticeTest {

    private val idle = State(
        callUp = false, recording = false, notRecording = false, messageTicket = null,
        testing = false, checkingRecorder = false, warningOnly = false,
    )

    private val call = Notice(com.jemcik.jemrec.R.string.notice_in_progress, com.jemcik.jemrec.R.string.notice_in_progress_text, false, null)
    private val recording = Notice(com.jemcik.jemrec.R.string.notice_recording, com.jemcik.jemrec.R.string.notice_recording_text, false, null)
    private val notRecording = Notice(com.jemcik.jemrec.R.string.notice_not_recording, com.jemcik.jemrec.R.string.notice_not_recording_why, false, null)
    private val message = Notice(com.jemcik.jemrec.R.string.notice_taking_message, com.jemcik.jemrec.R.string.notice_taking_message_text, false, "t")
    private val test = Notice(com.jemcik.jemrec.R.string.notice_testing_machine, com.jemcik.jemrec.R.string.notice_testing_machine_text, false, "t")
    private val cable = Notice(com.jemcik.jemrec.R.string.notice_checking_recorder, com.jemcik.jemrec.R.string.notice_checking_recorder_text, true, null)
    private val warning = Notice(com.jemcik.jemrec.R.string.notice_checking_jemrec, com.jemcik.jemrec.R.string.notice_checking_jemrec_text, true, null)

    @Test fun eachOnItsOwn() {
        assertEquals(call, CallNotice.of(idle))
        assertEquals(call, CallNotice.of(idle.copy(callUp = true)))
        assertEquals(recording, CallNotice.of(idle.copy(recording = true)))
        assertEquals(notRecording, CallNotice.of(idle.copy(notRecording = true)))
        assertEquals(message, CallNotice.of(idle.copy(messageTicket = "t")))
        assertEquals(test, CallNotice.of(idle.copy(messageTicket = "t", testing = true)))
        assertEquals(cable, CallNotice.of(idle.copy(checkingRecorder = true)))
        assertEquals(warning, CallNotice.of(idle.copy(warningOnly = true)))
        // Testing without a message being taken says nothing of it.
        assertEquals(call, CallNotice.of(idle.copy(testing = true)))
    }

    @Test fun aNoticeReadsOutAsItIs() {
        val notice = CallNotice.of(idle.copy(messageTicket = "t"))
        assertEquals(com.jemcik.jemrec.R.string.notice_taking_message, notice.title)
        assertEquals(com.jemcik.jemrec.R.string.notice_taking_message_text, notice.text)
        assertEquals(false, notice.deferred)
        assertEquals("t", notice.buttonTicket)
        assertEquals(true, CallNotice.of(idle.copy(checkingRecorder = true)).deferred)
    }

    @Test fun aRecordingStoppedMidCallSaysSoAndWhetherItIsTriedAgain() {
        val trying = CallNotice.of(idle.copy(callUp = true, recording = true, stopped = CallNotice.Stopped.TRYING))
        assertEquals(com.jemcik.jemrec.R.string.notice_stopped, trying.title)
        assertEquals(com.jemcik.jemrec.R.string.notice_stopped_trying_text, trying.text)
        val forGood = CallNotice.of(idle.copy(callUp = true, recording = true, stopped = CallNotice.Stopped.FOR_GOOD))
        assertEquals(com.jemcik.jemrec.R.string.notice_stopped, forGood.title)
        assertEquals(com.jemcik.jemrec.R.string.notice_stopped_for_good_text, forGood.text)
        assertFalse(forGood.deferred)
        // A message's notice keeps its buttons over it: the machine hangs up.
        assertEquals(message, CallNotice.of(idle.copy(messageTicket = "t", recording = true, stopped = CallNotice.Stopped.TRYING)))
        // Not recording at all, nothing stopped.
        assertEquals(call, CallNotice.of(idle.copy(callUp = true, stopped = CallNotice.Stopped.TRYING)))
    }

    @Test fun aMessageOutranksARecordingWhichOutranksNotRecording() {
        assertEquals(message, CallNotice.of(idle.copy(messageTicket = "t", recording = true, notRecording = true)))
        assertEquals(recording, CallNotice.of(idle.copy(recording = true, notRecording = true)))
    }

    @Test fun aCallNotRecordedInAskFirstSaysSoAndOffersRecord() {
        val asking = idle.copy(callUp = true, recordTicket = "r")
        assertEquals(
            Notice(com.jemcik.jemrec.R.string.notice_not_recording, com.jemcik.jemrec.R.string.notice_not_recording_record, false, null, "r"),
            CallNotice.of(asking),
        )
        // Recorded, or a message taken: nothing to offer, whatever ticket is live.
        assertEquals(recording, CallNotice.of(asking.copy(recording = true)))
        assertEquals(message, CallNotice.of(asking.copy(messageTicket = "t")))
        // No call up, a ticket left behind: none offered.
        assertEquals(call, CallNotice.of(idle.copy(recordTicket = "r")))
        assertEquals(notRecording, CallNotice.of(idle.copy(recordTicket = "r", notRecording = true)))
        // The recorder lost with the call not recorded: still not recorded.
        assertEquals("r", CallNotice.of(asking.copy(stopped = CallNotice.Stopped.TRYING)).recordTicket)
    }

    @Test fun theChecksAreTheirOwnOnlyWithNothingElseUp() {
        val ups = listOf(idle.copy(callUp = true), idle.copy(recording = true), idle.copy(messageTicket = "t"))
        ups.forEach { up ->
            assertEquals(CallNotice.of(up), CallNotice.of(up.copy(checkingRecorder = true)))
            assertEquals(CallNotice.of(up), CallNotice.of(up.copy(warningOnly = true)))
        }
        // A cable watch's notice comes before the warning's.
        assertEquals(cable, CallNotice.of(idle.copy(checkingRecorder = true, warningOnly = true)))
        // And both before a failed save's com.jemcik.jemrec.R.string.notice_not_recording.
        assertEquals(warning, CallNotice.of(idle.copy(warningOnly = true, notRecording = true)))
        assertEquals(cable, CallNotice.of(idle.copy(checkingRecorder = true, notRecording = true)))
    }
}
