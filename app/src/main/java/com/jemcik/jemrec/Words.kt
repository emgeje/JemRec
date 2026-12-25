package com.jemcik.jemrec

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import java.util.Locale

/**
 * The app's words, by resource id: what code that builds a sentence out of
 * the screen's state (headerSpeech, a notification's text) takes, instead
 * of a Context, so that its tests can hand it the same strings without
 * Android: the app's tests read the strings.xml files themselves (XmlWords), and
 * the screen tests, which draw with Android's resources, look at the result.
 *
 * Composables that only show a string use stringResource as usual.
 */
interface Words {
    /** The string [id], with [args] put in its %1$s, %2$d, ... */
    fun get(@StringRes id: Int, vararg args: Any): String

    /** The plural [id] for [count], with [args] put in. */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String

    /** The language the words are in (the date_language string): dates
     *  stand among them in it (Dates). */
    val dateLocale: Locale get() = Dates.locale(get(R.string.date_language))

    /** The patterns dates are written in, in the words' language. */
    val datePatterns: DatePatterns
        get() = DatePatterns(get(R.string.date_time), get(R.string.date_day_and_time), dateLocale)
}

/** A string by its id, with what goes in it: words kept for later, in
 *  whatever language the screen is in when they are shown (the greeting's
 *  problem, kept past its screen). */
data class Said(@StringRes val id: Int, val args: List<Any> = emptyList(), @PluralsRes val plural: Int = 0, val count: Int = 0) {
    constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())

    companion object {
        /** A plural's words, by [count]: "%d seconds" is one in English, not
         *  in every language. */
        fun counted(@PluralsRes plural: Int, count: Int, vararg args: Any) = Said(0, args.toList(), plural, count)
    }
}

/** [said] in these words. */
fun Words.get(said: Said): String =
    if (said.plural != 0) plural(said.plural, said.count, *said.args.toTypedArray()) else get(said.id, *said.args.toTypedArray())

/** Android's resources: the language the user chose for JemRec, or the
 *  phone's. */
internal class ResourceWords(private val resources: Resources) : Words {
    // Without arguments getString is not run through String.format: a "%"
    // in a string with nothing to put in it stays a "%".
    override fun get(id: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getQuantityString(id, count) else resources.getQuantityString(id, count, *args)
}

internal val Context.words: Words get() = ResourceWords(resources)

/** The same words in English, whatever language JemRec is in: for what a
 *  log or a report copied for GitHub says, as Diagnostics stays English
 *  (the user's choice, 2026-12-17), where the screen shows the same thing
 *  in [words]. */
internal val Context.englishWords: Words
    get() = ResourceWords(
        createConfigurationContext(Configuration(resources.configuration).apply { setLocale(Locale.ENGLISH) }).resources,
    )

/** A failure the user is shown: its message, [logged], in English for the
 *  log and the setup report, and [shown] in the app's words. */
internal class Told(logged: String, val shown: String) : Exception(logged)

/** The words for a composable: new ones when the configuration (the
 *  language) changes - LocalResources is the configuration-aware way to
 *  them (lint's LocalContextResourcesRead). */
@Composable
internal fun words(): Words {
    val resources = LocalResources.current
    return remember(resources) { ResourceWords(resources) }
}
