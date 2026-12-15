package com.example.core.sharing

import android.content.Context
import android.speech.tts.TextToSpeech
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.core.localization.localizedResources
import java.util.Locale

/**
 * Spoken daily work summary using Android TextToSpeech with honest Malayalam availability checking
 * and automatic English / text-only fallback.
 */
class DailyAudioSummary(private val context: Context) {
    private var tts: TextToSpeech? = null

    fun speakDailySummary(
        language: AppLanguage,
        dueTodayCount: Int,
        overdueCount: Int,
        readyCount: Int,
        onResult: (spoken: Boolean, fallbackText: String) -> Unit
    ) {
        val res = context.localizedResources(language)
        val mlText = res.getString(R.string.tts_summary_malayalam, dueTodayCount, overdueCount, readyCount)
        val enText = res.getString(R.string.tts_summary_english, dueTodayCount, overdueCount, readyCount)
        val preferredText = if (language == AppLanguage.MALAYALAM) mlText else enText

        release()
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                onResult(false, preferredText)
                return@TextToSpeech
            }
            val engine = tts ?: return@TextToSpeech
            val targetLocale = if (language == AppLanguage.MALAYALAM) {
                Locale.forLanguageTag("ml-IN")
            } else {
                Locale.forLanguageTag("en-IN")
            }
            val langResult = engine.setLanguage(targetLocale)
            val available = langResult != TextToSpeech.LANG_MISSING_DATA &&
                langResult != TextToSpeech.LANG_NOT_SUPPORTED

            if (available) {
                engine.speak(preferredText, TextToSpeech.QUEUE_FLUSH, null, "nool_daily_summary")
                onResult(true, preferredText)
            } else if (language == AppLanguage.MALAYALAM) {
                // Honest fallback: never pretend Malayalam playback worked when voice pack is missing
                onResult(false, mlText)
            } else {
                onResult(false, enText)
            }
        }
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
