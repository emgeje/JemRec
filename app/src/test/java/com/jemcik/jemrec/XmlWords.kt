package com.jemcik.jemrec

import com.ibm.icu.text.PluralRules
import com.jemcik.jemrec.contract.Repo
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app's words for plain JVM tests: read from the strings.xml files
 * themselves, as Android's resources would give them, so a test of a
 * sentence the code builds (headerSpeech) asserts the real English - and
 * each translation - with no Android. WordsFidelityTest holds it to
 * Android's own reading of every string and plural, in every language.
 */
internal class XmlWords private constructor(
    private val locale: Locale,
    private val strings: Map<String, String>,
    private val plurals: Map<String, Map<String, String>>,
) : Words {

    override fun get(id: Int, vararg args: Any): String {
        val text = strings[name(id, R.string::class.java)] ?: error("no string ${name(id, R.string::class.java)}")
        return if (args.isEmpty()) text else String.format(locale, text, *args)
    }

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val name = name(id, R.plurals::class.java)
        val forms = plurals[name] ?: error("no plurals $name")
        // The form the language's CLDR rules pick for [count], as Android's
        // getQuantityString picks it through ICU: English and Hungarian have
        // one and other, Polish one, few, many and other, French one for 0
        // too. A form the file does not give falls back to other, as there.
        val text = forms[formFor(locale, count)] ?: forms.getValue("other")
        return if (args.isEmpty()) text else String.format(locale, text, *args)
    }

    /** Every text by its name, a plural's forms as "name/one",
     *  "name/other" and so on: for TranslatedScreens, to tell English left
     *  on a translated screen. */
    val texts: Map<String, String>
        get() = strings + plurals.flatMap { (name, forms) -> forms.map { (q, text) -> "$name/$q" to text } }

    companion object {
        val english: XmlWords by lazy { read("values", Locale.US) }
        val hungarian: XmlWords get() = of("hu")

        /** The languages the app is translated into, by their language tags
         *  ("hu", "pt-BR", "sr-Latn"): every res/values-* folder with a
         *  strings.xml, so a new translation is tested with no test told of
         *  it. English, the default (res/values), is not among them. */
        val translations: List<String> by lazy {
            Repo.file("app/src/main/res").listFiles().orEmpty()
                .filter { it.isDirectory && it.name.startsWith("values-") && File(it, "strings.xml").isFile }
                .map { tagOf(it.name.removePrefix("values-")) }
                .sorted()
        }

        private val read = mutableMapOf<String, XmlWords>()

        /** A translation's words, by its language tag, English where it has none. */
        fun of(tag: String): XmlWords = synchronized(read) {
            read.getOrPut(tag) { read("values-${qualifierOf(tag)}", Locale.forLanguageTag(tag), fallback = english) }
        }

        /** The plural form CLDR's rules pick for [count] in [locale]. */
        fun formFor(locale: Locale, count: Int): String = PluralRules.forLocale(locale).select(count.toDouble())

        /** A values folder's language qualifier as a language tag: "hu",
         *  "pt-rBR" to "pt-BR", "b+sr+Latn" to "sr-Latn" (Android's
         *  "Providing resources", the language and region qualifiers). */
        fun tagOf(qualifier: String): String = when {
            qualifier.startsWith("b+") -> qualifier.removePrefix("b+").replace('+', '-')
            else -> qualifier.replace("-r", "-")
        }

        private fun qualifierOf(tag: String): String {
            val parts = tag.split('-')
            return when {
                parts.size == 1 -> tag
                parts.size == 2 && parts[1].length == 2 && parts[1].all { it.isUpperCase() } -> "${parts[0]}-r${parts[1]}"
                else -> "b+" + parts.joinToString("+")
            }
        }

        private fun name(id: Int, of: Class<*>): String =
            of.fields.firstOrNull { it.getInt(null) == id }?.name ?: error("no resource $id in ${of.simpleName}")

        private fun read(folder: String, locale: Locale, fallback: XmlWords? = null): XmlWords {
            val file = Repo.file("app/src/main/res/$folder/strings.xml")
            val root = parse(file)
            val strings = (fallback?.strings ?: emptyMap()).toMutableMap()
            val plurals = (fallback?.plurals ?: emptyMap()).toMutableMap()
            root.children("string").forEach { strings[it.getAttribute("name")] = unescape(it.textContent) }
            root.children("plurals").forEach { p ->
                plurals[p.getAttribute("name")] = p.children("item").associate { it.getAttribute("quantity") to unescape(it.textContent) }
            }
            return XmlWords(locale, strings, plurals)
        }

        private fun parse(file: File): Element =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

        private fun Element.children(tag: String): List<Element> {
            val nodes = getElementsByTagName(tag)
            return (0 until nodes.length).map { nodes.item(it) as Element }.filter { it.parentNode == this }
        }

        /**
         * A string resource's text as aapt2 compiles it: runs of white space
         * outside double quotes become one space, and the ends are trimmed;
         * the quotes themselves go; \n, \t, \', \", \\ and \@ stand for
         * their character.
         */
        internal fun unescape(raw: String): String {
            val out = StringBuilder()
            var quoted = false
            var i = 0
            var spaceOwed = false
            while (i < raw.length) {
                val c = raw[i]
                when {
                    c == '\\' && i + 5 < raw.length && raw[i + 1] == 'u' -> {
                        // \u00A0: a character by its code, as aapt2 reads it.
                        if (spaceOwed) { out.append(' '); spaceOwed = false }
                        out.append(raw.substring(i + 2, i + 6).toInt(16).toChar())
                        i += 6
                        continue
                    }
                    c == '\\' && i + 1 < raw.length -> {
                        if (spaceOwed) { out.append(' '); spaceOwed = false }
                        out.append(
                            when (val e = raw[i + 1]) {
                                'n' -> '\n'
                                't' -> '\t'
                                else -> e
                            },
                        )
                        i += 2
                        continue
                    }
                    c == '"' -> quoted = !quoted
                    c.isWhitespace() && !quoted -> spaceOwed = out.isNotEmpty()
                    else -> {
                        if (spaceOwed) { out.append(' '); spaceOwed = false }
                        out.append(c)
                    }
                }
                i++
            }
            return out.toString()
        }
    }
}
