package com.jemcik.jemrec

import android.content.res.Configuration
import android.os.LocaleList
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.Locale

/**
 * What a log or a setup report says stays English in a Hungarian JemRec
 * (Context.englishWords), while the screen says the same in Hungarian
 * (Context.words): a setup step that fails is told both ways (Told).
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [36])
class EnglishWordsTest {

    private val hungarian = RuntimeEnvironment.getApplication().let { app ->
        val config = Configuration(app.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag("hu")))
        app.createConfigurationContext(config)
    }

    @Test fun aHungarianJemRecLogsInEnglish() {
        assertEquals("Újra", hungarian.words.get(R.string.action_try_again))
        assertEquals("Try again", hungarian.englishWords.get(R.string.action_try_again))
        // With its arguments, and in a plural.
        assertEquals(
            "JemRec lost its connection to this phone (gone). Check that Wireless debugging is still on, then tap Try again.",
            hungarian.englishWords.get(R.string.setup_lost_connection, "gone"),
        )
        assertEquals(
            XmlWords.english.plural(R.plurals.bg_held_text, 3, 3),
            hungarian.englishWords.plural(R.plurals.bg_held_text, 3, 3),
        )
    }

    @Test fun aToldFailureCarriesBoth() {
        val told = Told(
            hungarian.englishWords.get(R.string.daemon_no_adb),
            hungarian.words.get(R.string.daemon_no_adb),
        )
        assertEquals(XmlWords.english.get(R.string.daemon_no_adb), told.message)
        assertEquals(XmlWords.hungarian.get(R.string.daemon_no_adb), told.shown)
    }
}
