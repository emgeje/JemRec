package com.jemcik.jemrec.capture

import com.jemcik.jemrec.XmlWords
import com.jemcik.jemrec.capture.CallNotice.Says
import org.junit.Assert.assertEquals
import org.junit.Test

/** Each of CallNotice's notices in words: in English as before 1.25, when
 *  CallNotice wrote them itself, and in each translation its own. */
class CallNoticeWordsTest {

    private fun said(says: Says, words: com.jemcik.jemrec.Words) =
        words.get(CallNoticeWords.title(says)) to words.get(CallNoticeWords.text(says))

    @Test fun inEnglishEachSaysWhatItDidBefore() {
        val before = mapOf(
            Says.CHECKING_JEMREC to ("Checking JemRec" to "Making sure it keeps running"),
            Says.CHECKING_RECORDER to ("Checking the recorder" to "A USB cable went in or came out"),
            Says.TESTING_MACHINE to ("Testing the answering machine" to "Your greeting is playing to the caller"),
            Says.TAKING_MESSAGE to ("Taking a message" to "Your greeting is playing; your microphone is muted"),
            Says.STOPPED_TRYING to ("Recording stopped" to "Trying again - this part of the call is not recorded"),
            Says.STOPPED_FOR_GOOD to ("Recording stopped" to "The rest of this call is not recorded"),
            Says.RECORDING to ("Recording call" to "Saving this call"),
            Says.NOT_RECORDING_RECORD to ("Not recording this call" to "Tap Record to record it from now on"),
            Says.NOT_RECORDING_WHY to ("Not recording this call" to "Tap to see why"),
            Says.NOT_RECORDING_PHONE_CALLS_OFF to ("Not recording this call" to "Phone calls are off in Settings"),
            Says.NOT_RECORDING_MESSENGER_OFF to ("Not recording this call" to "This app's calls are off in Settings"),
            Says.IN_PROGRESS to ("Call in progress" to "JemRec is handling this call"),
        )
        assertEquals(Says.entries.toSet(), before.keys)
        Says.entries.forEach { assertEquals(it.name, before.getValue(it), said(it, XmlWords.english)) }
    }

    @Test fun eachTranslationSaysEachNoticeApart() {
        XmlWords.translations.forEach { tag ->
            val words = XmlWords.of(tag)
            val all = Says.entries.map { said(it, words) }
            assertEquals(tag, all.size, all.toSet().size)
            Says.entries.forEach { assert(said(it, words) != said(it, XmlWords.english)) { "$tag: $it is in English" } }
        }
    }
}
