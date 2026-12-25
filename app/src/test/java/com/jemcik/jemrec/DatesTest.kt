package com.jemcik.jemrec

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Dates in the strings' language and Latin digits, whatever the phone's. */
class DatesTest {

    private val budapest = TimeZone.getTimeZone("Europe/Budapest")

    /** 12 Oct 2026, 11:00 in Budapest. */
    private val at = Calendar.getInstance(budapest).apply { clear(); set(2026, Calendar.OCTOBER, 12, 11, 0, 0) }.timeInMillis

    private val english = Dates.locale("en-US")
    private val hungarian = Dates.locale("hu")

    @Test fun englishIsWhatTheScreensWroteBefore() {
        // The patterns the lists, the answering machine and the missed-call
        // notification have used since 0.30, in Locale.US.
        assertEquals("12 Oct, 11:00", Dates.format("d MMM, HH:mm", at, english, budapest))
        assertEquals("12 Oct at 11:00", Dates.format("d MMM 'at' HH:mm", at, english, budapest))
        assertEquals("12 Oct 11:00", Dates.format("d MMM HH:mm", at, english, budapest))
        assertEquals("11:00", Dates.format("HH:mm", at, english, budapest))
    }

    @Test fun hungarianTakesItsOwnMonthsAndOrder() {
        assertEquals("okt. 12., 11:00", Dates.format("MMM d., HH:mm", at, hungarian, budapest))
        assertEquals("11:00", Dates.format("HH:mm", at, hungarian, budapest))
    }

    @Test fun thePhonesLanguageChangesNothing() {
        val before = Locale.getDefault()
        try {
            // "ar" and "fa" would give Arabic-Indic digits the looks' fonts
            // lack; "de" a German month among English words.
            for (phone in listOf("de", "uk", "ar", "fa", "hu")) {
                Locale.setDefault(Locale.forLanguageTag(phone))
                assertEquals(phone, "12 Oct, 11:00", Dates.format("d MMM, HH:mm", at, english, budapest))
                assertEquals(phone, "okt. 12., 11:00", Dates.format("MMM d., HH:mm", at, hungarian, budapest))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun digitsStayLatinInAnyLanguage() {
        for (language in listOf("ar", "fa")) {
            assertEquals(language, "11:00", Dates.format("HH:mm", at, Dates.locale(language), budapest))
        }
    }

    @Test fun eachZoneKeepsItsOwnClock() {
        val london = TimeZone.getTimeZone("Europe/London")
        assertEquals("11:00", Dates.format("HH:mm", at, english, budapest))
        assertEquals("10:00", Dates.format("HH:mm", at, english, london))
        assertEquals("11:00", Dates.format("HH:mm", at, english, budapest))
    }
}
