package com.jemcik.jemrec.ui.screens

import com.jemcik.jemrec.XmlWords
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.reflect.KClass

/** Each translation's screens (TranslatedScreens), by its language tag:
 *  apart from them, as this test reads it with no Android to load them on. */
internal object Translations {
    val SCREENS: Map<String, KClass<out TranslatedScreens>> = mapOf("hu" to HungarianScreens::class)
}

/** Every translation in the res folder has its screens drawn and read
 *  (Translations.SCREENS), each class in its own language. */
class TranslationsTest {

    @Test fun everyTranslationHasItsScreens() {
        assertEquals(XmlWords.translations.toSet(), Translations.SCREENS.keys)
    }

    @Test fun eachScreensClassIsInItsLanguage() {
        for ((tag, screens) in Translations.SCREENS) {
            val qualifiers = screens.java.getAnnotation(org.robolectric.annotation.Config::class.java)?.qualifiers.orEmpty()
            assertEquals("$tag's screens are drawn in $tag", tag, XmlWords.tagOf(qualifiers.substringBefore("-w")))
        }
    }
}
