package com.jemcik.jemrec

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Dates and times as the screens and notifications write them: one place,
 * so every list, row and notification says a date the same way. Pure:
 * compiled and tested on its own in app/pure-tests.
 *
 * The pattern and the language come from the strings the date stands among
 * (the date_* resources), never from the phone's language alone: a German
 * phone reading JemRec in English got "12 Okt" among English words until
 * 0.30. A Hungarian one reading it in Hungarian gets "okt. 12.".
 *
 * Always in Latin digits (the nu-latn keyword): in Arabic or Persian the
 * phone's own are Arabic-Indic, which the looks' fonts do not have.
 */
internal object Dates {

    /** The locale for a resource's language tag ("en-US", "hu"), with
     *  Latin digits whatever the language. */
    fun locale(languageTag: String): Locale =
        Locale.Builder()
            .setLanguageTag(languageTag)
            .setUnicodeLocaleKeyword("nu", "latn")
            .build()

    /** [millis] in [pattern] (SimpleDateFormat's letters), in [locale]'s
     *  month and day names and [zone]'s clock. */
    fun format(pattern: String, millis: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()): String =
        formatter(pattern, locale, zone).format(Date(millis))

    /**
     * One formatter per thread for each pattern, language and zone: rows
     * compose three times a second while a recording plays, and a
     * SimpleDateFormat is not cheap to build - nor safe to share across
     * threads. A zone change makes a new one (TimeZone.getDefault() hands
     * back a fresh copy each time, so zones are compared by id).
     */
    private fun formatter(pattern: String, locale: Locale, zone: TimeZone): SimpleDateFormat {
        val key = Key(pattern, locale, zone.id)
        val made = madeHere.get()
        return made[key] ?: SimpleDateFormat(pattern, locale).apply { timeZone = zone }.also {
            // A handful of patterns in one or two languages: a cap only so
            // that a zone moved back and forth cannot grow it without end.
            if (made.size >= MOST_KEPT) made.clear()
            made[key] = it
        }
    }

    private data class Key(val pattern: String, val locale: Locale, val zone: String)

    private const val MOST_KEPT = 32

    private val madeHere = ThreadLocal.withInitial { HashMap<Key, SimpleDateFormat>() }
}

/** The patterns one language writes its dates in (the date_* strings). */
data class DatePatterns(
    /** A time of day: "16:02". */
    val time: String,
    /** A day and its time, for a date not said by a heading: "12 Oct, 11:00". */
    val dayAndTime: String,
    /** The words' language, with Latin digits ([Dates.locale]). */
    val locale: Locale,
)
