package com.jemcik.jemrec.playback

import com.jemcik.jemrec.XmlWords
import com.jemcik.jemrec.playback.PlaybackRules.Titles
import org.junit.Assert.assertEquals
import org.junit.Test

/** PlaybackRules' words, from the strings. */
class PlaybackWordingTest {

    @Test fun inEnglishTheWordsAreWhatPlaybackRulesTestUses() {
        val w = playbackWording(XmlWords.english)
        assertEquals("Message", w.message)
        assertEquals("Phone call", w.phoneCall)
        assertEquals("WhatsApp call", w.appCall("WhatsApp"))
        assertEquals("Call recording", w.locked)
    }

    @Test fun inHungarianTheControlsSayItInHungarian() {
        val hu = playbackWording(XmlWords.hungarian)
        assertEquals(Titles("Marcus Chen", "WhatsApp-hívás · ma 14:05"), PlaybackRules.titles("Marcus Chen", "WhatsApp", false, "ma 14:05", hu))
        assertEquals(Titles("Telefonhívás", "ma 14:05"), PlaybackRules.titles(null, null, false, "ma 14:05", hu))
        assertEquals(Titles("Hívásfelvétel", null), PlaybackRules.shown(Titles("Marcus Chen", null), locked = true, hu))
    }
}
