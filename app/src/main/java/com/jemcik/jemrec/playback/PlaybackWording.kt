package com.jemcik.jemrec.playback

import com.jemcik.jemrec.R
import com.jemcik.jemrec.Words
import com.jemcik.jemrec.calls.VoipApps

/** PlaybackRules' words from the app's strings, in [words]' language. */
internal fun playbackWording(words: Words) = PlaybackRules.Wording(
    message = words.get(R.string.row_message),
    phoneCall = words.get(R.string.row_phone_call),
    appCall = { app -> words.get(R.string.messenger_call, VoipApps.shown(app, words)) },
    locked = words.get(R.string.playback_locked),
)
