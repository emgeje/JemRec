package com.jemcik.jemrec

import android.content.res.Configuration
import android.os.LocaleList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.Locale

/**
 * XmlWords, which the plain tests read the app's sentences with, says every
 * string and plural exactly as Android's resources do, in both languages:
 * else a test of a sentence would pass on words the phone never shows.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [36])
class WordsFidelityTest {

    private val context = RuntimeEnvironment.getApplication()

    private fun android(language: String): Words {
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return context.createConfigurationContext(config).words
    }

    /** English, and every translation the res folder holds. */
    private val languages = listOf("en" to XmlWords.english) + XmlWords.translations.map { it to XmlWords.of(it) }

    @Test fun everyStringReadsAsAndroidReadsIt() {
        val ids = R.string::class.java.fields.map { it.getInt(null) }
        assertTrue(ids.size >= 3)
        for ((language, xml) in languages) {
            val real = android(language)
            for (id in ids) {
                assertEquals("$language ${context.resources.getResourceEntryName(id)}", real.get(id), xml.get(id))
            }
        }
    }

    @Test fun everyPluralReadsAsAndroidReadsIt() {
        val ids = R.plurals::class.java.fields.map { it.getInt(null) }
        for ((language, xml) in languages) {
            val real = android(language)
            for (id in ids) for (count in listOf(0, 1, 2, 3, 5, 11, 21, 22, 25, 101)) {
                assertEquals(
                    "$language ${context.resources.getResourceEntryName(id)} $count",
                    // A second number for those that have one (the days
                    // Recently deleted keeps), and a third (the seconds
                    // between a call's parts), unused by the rest.
                    real.plural(id, count, count, 30, 7),
                    xml.plural(id, count, count, 30, 7),
                )
            }
        }
    }
}
