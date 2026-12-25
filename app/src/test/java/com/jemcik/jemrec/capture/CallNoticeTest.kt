package com.jemcik.jemrec.capture

import com.jemcik.jemrec.capture.CallNotice.Notice
import com.jemcik.jemrec.capture.CallNotice.Says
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

    private val call = Notice(Says.IN_PROGRESS, false, null)
    private val recording = Notice(Says.RECORDING, false, null)
    private val notRecording = Notice(Says.NOT_RECORDING_WHY, false, null)
    private val message = Notice(Says.TAKING_MESSAGE, false, "t")
    private val test = Notice(Says.TESTING_MACHINE, false, "t")
    private val cable = Notice(Says.CHECKING_RECORDER, true, null)
    private val warning = Notice(Says.CHECKING_JEMREC, true, null)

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
        assertEquals(Says.TAKING_MESSAGE, notice.says)
        assertEquals(false, notice.deferred)
        assertEquals("t", notice.buttonTicket)
        assertEquals(true, CallNotice.of(idle.copy(checkingRecorder = true)).deferred)
    }

    @Test fun aRecordingStoppedMidCallSaysSoAndWhetherItIsTriedAgain() {
        val trying = CallNotice.of(idle.copy(callUp = true, recording = true, stopped = CallNotice.Stopped.TRYING))
        assertEquals(Says.STOPPED_TRYING, trying.says)
        val forGood = CallNotice.of(idle.copy(callUp = true, recording = true, stopped = CallNotice.Stopped.FOR_GOOD))
        assertEquals(Says.STOPPED_FOR_GOOD, forGood.says)
        assertFalse(forGood.deferred)
        // A message's notice keeps its buttons over it: the machine hangs up.
        assertEquals(message, CallNotice.of(idle.copy(messageTicket = "t", recording = true, stopped = CallNotice.Stopped.TRYING)))
        // Not recording at all, nothing stopped.
        assertEquals(call, CallNotice.of(idle.copy(callUp = true, stopped = CallNotice.Stopped.TRYING)))
    }

    /** Taken over from the answering machine with phone calls switched off:
     *  the rest is not recorded, by the user's own setting. */
    @Test fun aCallTakenOverWithPhoneCallsOffSaysWhyItIsNotRecorded() {
        val off = idle.copy(callUp = true, phoneCallsOff = true)
        assertEquals(Notice(Says.NOT_RECORDING_PHONE_CALLS_OFF, false, null), CallNotice.of(off))
        // A recording under way when they were switched off goes on, a Record
        // on offer still records, and a message is being taken all the same.
        assertEquals(recording, CallNotice.of(off.copy(recording = true)))
        assertEquals("r", CallNotice.of(off.copy(recordTicket = "r")).recordTicket)
        assertEquals(message, CallNotice.of(off.copy(messageTicket = "t")))
        assertEquals(cable, CallNotice.of(off.copy(callUp = false, checkingRecorder = true)))
        // A messenger's call, its app switched off since it began.
        val messenger = idle.copy(callUp = true, messengerOff = true)
        assertEquals(Notice(Says.NOT_RECORDING_MESSENGER_OFF, false, null), CallNotice.of(messenger))
        assertEquals(recording, CallNotice.of(messenger.copy(recording = true)))
    }

    @Test fun aMessageOutranksARecordingWhichOutranksNotRecording() {
        assertEquals(message, CallNotice.of(idle.copy(messageTicket = "t", recording = true, notRecording = true)))
        assertEquals(recording, CallNotice.of(idle.copy(recording = true, notRecording = true)))
    }

    @Test fun aCallNotRecordedInAskFirstSaysSoAndOffersRecord() {
        val asking = idle.copy(callUp = true, recordTicket = "r")
        assertEquals(
            Notice(Says.NOT_RECORDING_RECORD, false, null, "r"),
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
        // And both before a failed save's "Not recording this call".
        assertEquals(warning, CallNotice.of(idle.copy(warningOnly = true, notRecording = true)))
        assertEquals(cable, CallNotice.of(idle.copy(checkingRecorder = true, notRecording = true)))
    }
}
