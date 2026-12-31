package dev.cairn.agent.domains.chat

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.longDayLabel
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.kitchenPreview
import dev.cairn.agent.domains.modules.line
import java.time.LocalDate
import java.util.Locale

/** Ce que Cairn dit à voix haute : sa réponse, puis ses propositions. */
internal fun spokenReply(message: ChatMessage, kitchen: KitchenState, today: LocalDate): String {
    val proposals = message.proposals.map { it.form }.joinToString(" ") { spoken(it, kitchen, today) }
    val text = message.text.replace("• ", "").replace(Regex("\\s*\\n+\\s*"), ". ").replace(Regex("([:.!?])\\. "), "$1 ")
    // La question vient en dernier : c'est à elle qu'il faut répondre.
    val question = if (message.proposals.isEmpty()) null else Regex("[^.?!]*\\?$").find(text)?.value?.trim()
    val start = if (question == null) text else text.removeSuffix(question).trim()
    return listOfNotNull(start, proposals, question).filter { it.isNotBlank() }.joinToString(" ").replace(CLOCK) {
        val (hour, minute) = it.destructured
        "${hour.toInt()} heures" + if (minute == "00") "" else " ${minute.toInt()}"
    }
}

private val CLOCK = Regex("(?<!\\d)(\\d{2}):(\\d{2})(?!\\d)")

private fun spoken(form: EntryForm, kitchen: KitchenState, today: LocalDate): String {
    val what = form.kind.kitchen?.let { kitchenPreview(it, form.text, kitchen) } ?: form.title
    val day = when (form.date) {
        null -> null
        today -> "aujourd'hui"
        today.plusDays(1) -> "demain"
        else -> longDayLabel(form.date).lowercase()
    }
    if (form.card != null) return listOf("Dans ${form.app.label} : $what", form.card.line(today).replace(" · ", ", ")).filter { it.isNotEmpty() }.joinToString(", ") + "."
    return "Dans ${form.app.label} : " + listOfNotNull(what, form.repeat?.label()?.lowercase(), day, form.time?.let { "à $it" }).joinToString(", ") + "."
}

/** Lit une réponse avec la voix d'Android, en baissant la musique. Sans voix disponible, la réponse reste écrite. */
internal class ReplyVoice(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes).build()

    private var engine: TextToSpeech? = null
    private var ready = false
    /** Texte demandé avant que la voix soit prête. */
    private var waiting: String? = null
    private var utterance = 0

    fun say(text: String) {
        waiting = text
        if (engine == null) engine = TextToSpeech(app) { status -> main.post { started(status == TextToSpeech.SUCCESS) } }
        else if (ready) speakWaiting()
    }

    private fun started(success: Boolean) {
        val voice = engine ?: return
        if (!success) return release()
        voice.language = Locale.FRANCE
        voice.setAudioAttributes(attributes)
        voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = ended(utteranceId)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = ended(utteranceId)
        })
        ready = true
        speakWaiting()
    }

    private fun speakWaiting() {
        val text = waiting ?: return
        waiting = null
        audio.requestAudioFocus(focus)
        if (engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "${++utterance}") != TextToSpeech.SUCCESS) {
            audio.abandonAudioFocusRequest(focus)
        }
    }

    /** Une réponse remplacée par une plus récente ne rend pas le son à la musique. */
    private fun ended(id: String?) {
        main.post { if (id == "$utterance") audio.abandonAudioFocusRequest(focus) }
    }

    fun stop() {
        waiting = null
        engine?.stop()
        audio.abandonAudioFocusRequest(focus)
    }

    fun release() {
        stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
