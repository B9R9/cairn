package dev.cairn.agent.domains.agenda

import android.util.Log
import dev.cairn.agent.shared.db.PendingActionDao
import dev.cairn.agent.shared.db.PendingActionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Écrit l'événement dans l'agenda, et ne confirme l'action que si l'écriture a réussi. */
class ConfirmCalendarEvent(
    private val dao: PendingActionDao,
    /** Retourne false si l'événement n'a pas été créé. */
    private val insert: (CalendarEventDraft) -> Boolean,
) {
    /** Un double tap ne doit pas créer deux événements. */
    private val mutex = Mutex()

    /** Retourne un message d'erreur, ou null si l'événement est dans l'agenda. L'action échouée reste à valider. */
    suspend fun confirm(actionId: Long, draft: CalendarEventDraft): String? = mutex.withLock {
        if (dao.statusOf(actionId) != PendingActionStatus.PENDING) return@withLock null
        val created = try {
            withContext(Dispatchers.IO) { insert(draft) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Cairn", "Insertion dans l'agenda échouée", e)
            false
        }
        if (!created) return@withLock "Événement non créé : aucun agenda modifiable sur ce téléphone."
        dao.updateStatus(actionId, PendingActionStatus.CONFIRMED)
        null
    }
}
