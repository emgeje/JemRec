package com.jemcik.jemrec.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

/** The app in Hungarian (TranslatedScreens), the first translation (1.19). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [36], qualifiers = "hu-" + ScreenTest.PHONE)
class HungarianScreens : TranslatedScreens(
    tag = "hu",
    sameAsEnglish = setOf("app_name", "list_separator", "date_time", "mark_automatic", "mark_messengers"),
) {
    /** A suffix after a hyphen on a name is Hungarian, not an English "on". */
    @Test fun aSuffixOnANameIsNotEnglish() {
        assertEquals(emptyList<String>(), english(listOf("WhatsApp-hívás", "Galaxy S23-on")))
    }
}
