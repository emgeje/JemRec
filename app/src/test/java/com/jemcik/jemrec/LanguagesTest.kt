package com.jemcik.jemrec

import android.content.res.Configuration
import android.os.LocaleList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * The languages the app speaks: the locale config Android 13 builds its
 * per-app language list from (AGP writes it from the values-* folders and
 * res/resources.properties), and the strings each language gets.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [36])
class LanguagesTest {

    private val context = RuntimeEnvironment.getApplication()

    /** English, and every translation the res folder holds: Android 13's
     *  App languages offers each. */
    @Test fun theLocaleConfigListsEveryTranslation() {
        val id = context.resources.getIdentifier("_generated_res_locale_config", "xml", context.packageName)
        assertNotEquals("no locale config: generateLocaleConfig is off?", 0, id)
        val names = mutableListOf<String>()
        context.resources.getXml(id).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                    names += xml.getAttributeValue(ANDROID, "name")
                }
            }
        }
        assertEquals((listOf("en-US") + XmlWords.translations).sorted(), names.sorted())
        assertTrue("Hungarian, the first translation", "hu" in names)
    }

    @Test fun hungarianGetsItsOwnStringsAndOthersEnglish() {
        assertEquals("Felvétel lejátszása", stringIn("hu", R.string.playback_channel))
        assertEquals("Playing a recording", stringIn("en", R.string.playback_channel))
        // A language with no translation: English.
        val untranslated = listOf("de", "fr", "sw", "is").first { it !in XmlWords.translations }
        assertEquals("Playing a recording", stringIn(untranslated, R.string.playback_channel))
        assertEquals("JemRec", stringIn("hu", R.string.app_name))
    }

    /** The date patterns DaySectionsTest stands in for, as each language's
     *  strings give them. */
    @Test fun eachLanguageWritesItsOwnDates() {
        for ((language, patterns) in listOf(
            "en" to DatePatterns("HH:mm", "d MMM, HH:mm", Dates.locale("en-US")),
            "hu" to DatePatterns("HH:mm", "MMM d., HH:mm", Dates.locale("hu")),
        )) {
            val config = Configuration(context.resources.configuration)
            config.setLocales(LocaleList(Locale.forLanguageTag(language)))
            assertEquals(language, patterns, context.createConfigurationContext(config).words.datePatterns)
        }
    }

    private fun stringIn(language: String, id: Int): String {
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(language)))
        return context.createConfigurationContext(config).getString(id)
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
