package com.jemcik.jemrec.ui.screens

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToIndex
import com.jemcik.jemrec.R
import com.jemcik.jemrec.XmlWords
import com.jemcik.jemrec.answering.AnswerDiagnostics
import com.jemcik.jemrec.recordings.Waveforms
import com.jemcik.jemrec.setup.SetupStep
import com.jemcik.jemrec.ui.AnswerUi
import com.jemcik.jemrec.ui.AppScaffold
import com.jemcik.jemrec.ui.HomeTab
import com.jemcik.jemrec.ui.Screen
import com.jemcik.jemrec.ui.UiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * The app in a translation, as a phone set to its language draws it: a few
 * screens against PNGs of their own (named by the language tag, hu-home and
 * so on), and every screen read for English left in it - its text, what
 * TalkBack says for it, and its states. Each translation has a class of its
 * own on this one (HungarianScreens), with its language in its @Config;
 * TranslationsTest holds Translations.SCREENS to the res folder.
 *
 * English left is a text that is one of the app's English strings whose
 * translation is not chosen to be the same ([sameAsEnglish]), or one with a
 * common English word in it ([ENGLISH], less the language's own words that
 * look English, [alsoOurs]). Names (JemRec, WhatsApp, the demo's people)
 * pass.
 */
abstract class TranslatedScreens(
    /** The language tag, as XmlWords.translations names it ("hu"). */
    val tag: String,
    /** The texts the same in English and this language, by name: chosen,
     *  not found - a translation left English shows on a translated screen,
     *  and sameAsEnglishIsChosen holds this list to the files. */
    private val sameAsEnglish: Set<String>,
    /** Words of this language that [ENGLISH] holds too. */
    private val alsoOurs: Set<String> = emptySet(),
) : ScreenTest() {

    companion object {
        /** Words that are English. Not "a", "is", "be", "most", "mind",
         *  "hat" or "van": Hungarian words too, and short enough to be
         *  another language's. */
        private val ENGLISH = setOf(
            "the", "and", "or", "of", "to", "in", "on", "off", "with", "your", "you", "this", "that", "it", "its",
            "for", "from", "when", "all", "none", "not", "no", "yes", "can", "cannot", "will", "was", "are", "has",
            "have", "call", "calls", "called", "record", "recording", "recordings", "recorded", "settings", "delete",
            "deleted", "share", "cancel", "turn", "open", "close", "play", "pause", "stop", "keep", "kept", "test",
            "today", "yesterday", "missed", "incoming", "outgoing", "unknown", "number", "message", "messages",
            "answering", "machine", "phone", "only", "after", "before", "days", "day", "seconds", "minutes",
            "selected", "select", "search", "back", "more", "less", "about", "help", "allow", "allowed", "set", "up",
        )

        /** A word on its own: not a suffix after a hyphen, as Hungarian
         *  writes one on a name ("Galaxy S23-on", "WhatsApp-hívás"). */
        private val WORD = Regex("(?<![\\p{L}\\d-])[A-Za-z']+(?![\\p{L}\\d-])")

        /** Data, not words: the folder the fixture records to, named as
         *  Android names it (Environment.DIRECTORY_RECORDINGS) in every
         *  language. */
        private val DATA = setOf("Recordings/JemRec")
    }

    private val englishOnly: Set<String> by lazy {
        XmlWords.english.texts.filterKeys { it.substringBefore('/') !in sameAsEnglish }.values.map { it.trim() }.toSet()
    }

    /** The English among [texts], each once. */
    fun english(texts: Collection<String>): List<String> = texts.filter { it.trim() !in DATA }.filter { text ->
        text.trim() in englishOnly ||
            WORD.findAll(text).any { it.value.lowercase().let { w -> w in ENGLISH && w !in alsoOurs } }
    }.distinct()

    @Test fun sameAsEnglishIsChosen() {
        val ours = XmlWords.of(tag).texts
        val same = XmlWords.english.texts.filter { (name, text) -> ours[name] == text }.keys.map { it.substringBefore('/') }.toSet()
        assertEquals(sameAsEnglish, same)
    }

    @Before fun language() {
        Locale.setDefault(Locale.forLanguageTag(tag))
    }

    @Before fun rowWaveforms() {
        Waveforms.override = { name -> Fixtures.waveform(name.hashCode().toLong()) }
    }

    @After fun noRowWaveforms() {
        Waveforms.override = null
    }

    protected fun app(state: UiState, answer: AnswerUi = AnswerUi(enabled = true), fontScale: Float = 1f) {
        val vm = viewModel(state, answer)
        show(fontScale) { AppScaffold(state, vm) }
    }

    /** Every text on screen now: shown, said, and the states said. */
    private fun shown(): List<String> =
        compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
            val c = node.config
            c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                c.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(c.getOrNull(SemanticsProperties.StateDescription), c.getOrNull(SemanticsProperties.PaneTitle))
        }

    protected fun assertNoEnglish(where: String) {
        assertEquals("$where: English left", emptyList<String>(), english(shown()))
    }

    /** The screen's list scrolled through, read at each step. */
    protected fun assertNoEnglishDown(where: String, rows: Int = 60) {
        assertNoEnglish(where)
        val list = compose.onAllNodes(hasScrollAction()).onFirst()
        for (i in 1 until rows) {
            runCatching { list.performScrollToIndex(i) }.onFailure { return }
            compose.waitForIdle()
            assertNoEnglish("$where, row $i")
        }
    }

    // The detector itself: it must catch what it is for, and pass this
    // language's own word for it and the names that are the same in all.
    @Test fun theDetectorCatchesEnglish() {
        val shared = XmlWords.of(tag).get(R.string.row_share)
        assertEquals(listOf("Share", "Calls not recorded"), english(listOf("Share", shared, "Calls not recorded", "JemRec", "WhatsApp")))
    }

    @Test fun home() {
        app(Fixtures.ready())
        snap("$tag-home")
        assertNoEnglishDown("home")
    }

    @Test fun homeLargeText() {
        app(Fixtures.ready(), fontScale = 2f)
        snap("$tag-home-large-text")
    }

    @Test fun calls() {
        app(Fixtures.ready().copy(homeTab = HomeTab.CALLS))
        snap("$tag-calls")
        assertNoEnglishDown("calls")
    }

    @Test fun playing() {
        app(Fixtures.playing())
        snap("$tag-playing")
        assertNoEnglish("playing")
    }

    @Test fun settings() {
        app(Fixtures.ready().copy(screen = Screen.SETTINGS))
        snap("$tag-settings")
        assertNoEnglishDown("settings")
    }

    @Config(qualifiers = "+night")
    @Test fun settingsDark() {
        app(Fixtures.ready().copy(screen = Screen.SETTINGS))
        snap("$tag-settings-dark")
    }

    private fun under(screen: Screen) {
        app(Fixtures.ready().copy(screen = screen, trashed = Fixtures.trashed()))
        assertNoEnglishDown(screen.name)
    }

    @Test fun whoseCalls() = under(Screen.WHOSE_CALLS)
    @Test fun messengerCalls() = under(Screen.MESSENGER_CALLS)
    @Test fun trash() = under(Screen.TRASH)
    @Test fun theme() = under(Screen.THEME)
    @Test fun whenOff() = under(Screen.WHEN_OFF)

    @Test fun setupSteps() {
        app(Fixtures.ready().copy(step = SetupStep.NEEDS_PERMISSIONS))
        snap("$tag-setup-permissions")
        assertNoEnglishDown("setup")
    }

    @Test fun debuggingChoice() {
        app(Fixtures.ready().copy(step = SetupStep.NEEDS_DEBUGGING_CHOICE))
        assertNoEnglishDown("debugging choice")
    }

    // Taller than a phone: the whole screen, as AnswerScreenshots.readyAndOn.
    @Config(qualifiers = "+h1700dp")
    @Test fun answeringMachine() {
        val answer = AnswerUi(
            enabled = true,
            stageOne = AnswerDiagnostics.StageOne(
                permissions = true, inCallMusic = true, screening = true, describe = "HONOR BKQ-N49 (SM8850) Android API 37",
            ),
            greetingSeconds = 6.4,
            results = mapOf("2G" to AnswerDiagnostics.Verdict.WORKS),
            carrier = "off 0",
        )
        app(Fixtures.ready().copy(screen = Screen.ANSWERING_MACHINE), answer)
        snap("$tag-answering")
        assertNoEnglishDown("answering machine")
    }
}
