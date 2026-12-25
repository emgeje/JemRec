package com.jemcik.jemrec

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** How the tests' own reading of the strings files names a translation
 *  and picks a plural's form - for languages the app may get, not only
 *  the ones it has. */
class XmlWordsTest {

    @Test fun aFoldersQualifierIsItsLanguageTag() {
        assertEquals("hu", XmlWords.tagOf("hu"))
        assertEquals("pt-BR", XmlWords.tagOf("pt-rBR"))
        assertEquals("sr-Latn", XmlWords.tagOf("b+sr+Latn"))
    }

    /** CLDR's forms, as Android picks them: not "one for 1, other for the
     *  rest" in every language. */
    @Test fun aPluralsFormIsTheLanguagesOwn() {
        val hungarian = Locale.forLanguageTag("hu")
        assertEquals("one", XmlWords.formFor(hungarian, 1))
        assertEquals("other", XmlWords.formFor(hungarian, 2))
        val polish = Locale.forLanguageTag("pl")
        assertEquals("one", XmlWords.formFor(polish, 1))
        assertEquals("few", XmlWords.formFor(polish, 3))
        assertEquals("many", XmlWords.formFor(polish, 5))
        assertEquals("few", XmlWords.formFor(polish, 22))
        assertEquals("one", XmlWords.formFor(Locale.FRENCH, 0))
    }

    @Test fun hungarianIsATranslation() {
        assertEquals(true, "hu" in XmlWords.translations)
    }
}
