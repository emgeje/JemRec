package com.jemcik.jemrec.capture

import androidx.annotation.StringRes
import com.jemcik.jemrec.R
import com.jemcik.jemrec.capture.CallNotice.Says

/**
 * The words of each of CallNotice's notices. Apart from CallNotice, which
 * app/pure-tests compiles with no Android, so that its decisions stay
 * plain Kotlin.
 */
internal object CallNoticeWords {

    @StringRes fun title(says: Says): Int = when (says) {
        Says.CHECKING_JEMREC -> R.string.notice_checking_jemrec
        Says.CHECKING_RECORDER -> R.string.notice_checking_recorder
        Says.TESTING_MACHINE -> R.string.notice_testing_machine
        Says.TAKING_MESSAGE -> R.string.notice_taking_message
        Says.STOPPED_TRYING, Says.STOPPED_FOR_GOOD -> R.string.notice_stopped
        Says.RECORDING -> R.string.notice_recording
        Says.NOT_RECORDING_RECORD, Says.NOT_RECORDING_WHY, Says.NOT_RECORDING_PHONE_CALLS_OFF, Says.NOT_RECORDING_MESSENGER_OFF ->
            R.string.notice_not_recording
        Says.IN_PROGRESS -> R.string.notice_in_progress
    }

    @StringRes fun text(says: Says): Int = when (says) {
        Says.CHECKING_JEMREC -> R.string.notice_checking_jemrec_text
        Says.CHECKING_RECORDER -> R.string.notice_checking_recorder_text
        Says.TESTING_MACHINE -> R.string.notice_testing_machine_text
        Says.TAKING_MESSAGE -> R.string.notice_taking_message_text
        Says.STOPPED_TRYING -> R.string.notice_stopped_trying_text
        Says.STOPPED_FOR_GOOD -> R.string.notice_stopped_for_good_text
        Says.RECORDING -> R.string.notice_recording_text
        Says.NOT_RECORDING_RECORD -> R.string.notice_not_recording_record
        Says.NOT_RECORDING_WHY -> R.string.notice_not_recording_why
        Says.NOT_RECORDING_PHONE_CALLS_OFF -> R.string.notice_phone_calls_off
        Says.NOT_RECORDING_MESSENGER_OFF -> R.string.notice_messenger_off
        Says.IN_PROGRESS -> R.string.notice_in_progress_text
    }
}
