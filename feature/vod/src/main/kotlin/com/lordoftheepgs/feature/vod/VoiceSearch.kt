package com.lordoftheepgs.feature.vod

import android.content.Intent
import android.speech.RecognizerIntent

/**
 * Voice query helper. Launch [intent] with startActivityForResult (or an ActivityResultContracts
 * StartActivityForResult launcher) and give the result data to [parseResult]. Check
 * [isAvailable]'s result first: many TV boxes ship no recognizer, and then the mic button should hide.
 */
object VoiceSearch {
    fun intent(prompt: String = "Search channels and shows"): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

    /** True when some app on the device can handle [intent]. Needs a `<queries>` entry on API 30+. */
    fun isAvailable(pm: android.content.pm.PackageManager): Boolean =
        intent().resolveActivity(pm) != null

    /** The best transcription in a recognizer result, trimmed, or null when there is none. */
    fun parseResult(data: Intent?): String? =
        data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
}
