package dev.cairn.agent.domains.modules

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.MediaStore
import android.view.KeyEvent

/** Exécute un ordre de musique. Cairn ne se connecte à rien : il passe la main à l'app de musique du téléphone. Renvoie un message d'erreur, ou null. */
internal fun playMusic(context: Context, order: Card): String? {
    val key = when (order["ordre"]) {
        MusicModule.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
        MusicModule.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
        MusicModule.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
        MusicModule.BACK -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        else -> null
    }
    if (key != null) {
        val audio = context.getSystemService(AudioManager::class.java)
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(action, key))
        return null
    }
    val search = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
        .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*").putExtra(SearchManager.QUERY, order["cherche"])
    return if (runCatching { context.startActivity(search) }.isSuccess) null else "Aucune app de musique ne répond sur ce téléphone."
}
