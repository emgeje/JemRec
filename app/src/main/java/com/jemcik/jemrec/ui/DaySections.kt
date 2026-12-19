package com.jemcik.jemrec.ui

import com.jemcik.jemrec.DatePatterns
import com.jemcik.jemrec.Dates
import java.util.Calendar

/*
 * The headings the Recordings and Calls lists are split under: Today,
 * Yesterday, Earlier - the way a phone app's call history reads. Kept out of
 * the screens so they can be tested (DaySectionsTest).
 *
 * With the day said once in a heading, a row needs only the time: "16:02"
 * where it said "Today 16:02", which left the date to be cut off first on a
 * messenger call ("WhatsApp · To...").
 */

/**
 * The headings. OTHER is for a recording whose name carries no time - a file
 * another app named, in the folder: the lists sort it last, and under
 * "Earlier" its row (dated by the file, which can say "Today 16:02") would
 * contradict the heading above it. Their words are the screens' (dayTitle).
 */
internal enum class Day { TODAY, YESTERDAY, EARLIER, OTHER }

/** Which heading a moment goes under: no moment, OTHER; a moment later today
 *  (a clock moved back) is Today. */
internal fun dayOf(at: Long?, now: Long): Day {
    if (at == null) return Day.OTHER
    val day = Calendar.getInstance().apply { timeInMillis = at }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    if (at > now || sameDay(day, today)) return Day.TODAY
    today.add(Calendar.DAY_OF_YEAR, -1)
    return if (sameDay(day, today)) Day.YESTERDAY else Day.EARLIER
}

/**
 * The list cut into runs under their headings, in its own order. The lists are
 * newest first, so each heading is one run; were they not, a heading would
 * repeat rather than reorder anything.
 */
internal fun <T> byDay(items: List<T>, now: Long, at: (T) -> Long?): List<Pair<Day, List<T>>> {
    val runs = mutableListOf<Pair<Day, MutableList<T>>>()
    for (item in items) {
        val day = dayOf(at(item), now)
        if (runs.lastOrNull()?.first == day) runs.last().second += item else runs += day to mutableListOf(item)
    }
    return runs
}

/** Which calendar day [now] is in, as one number: what a remembered
 *  grouping is keyed on, so it is redone when the day turns, not only when
 *  the list changes. */
internal fun dayStamp(now: Long): Int =
    Calendar.getInstance().apply { timeInMillis = now }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

/** When, as a row under [day] shows it: the time alone where the heading
 *  already says the day, the date as well under the others - in the
 *  words' language and Latin digits (Dates). */
internal fun timeUnder(day: Day, at: Long, patterns: DatePatterns): String =
    if (day == Day.TODAY || day == Day.YESTERDAY) {
        Dates.format(patterns.time, at, patterns.locale)
    } else {
        Dates.format(patterns.dayAndTime, at, patterns.locale)
    }

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
