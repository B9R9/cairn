package dev.cairn.agent.domains.items

import dev.cairn.agent.domains.departure.ManageDepartures
import dev.cairn.agent.shared.db.PendingActionDao
import dev.cairn.agent.shared.db.PendingActionEntity
import dev.cairn.agent.shared.db.PendingActionType
import java.time.ZoneId

/** Envoie chaque type d'entrée vers son propre stockage. */
internal class SaveEntry(
    private val items: ItemRepository,
    private val pending: PendingActionDao,
    private val departures: ManageDepartures,
    private val now: () -> Long = System::currentTimeMillis,
) {
    sealed interface Result {
        data object Saved : Result
        /** Rendez-vous enregistré dans Cairn, à écrire dans l'agenda. */
        data class ToConfirm(val actionId: Long) : Result
        data class Failed(val message: String) : Result
    }

    /** [target] null : nouvelle entrée, rattachée à la note [parentId] si elle est donnée. */
    suspend fun save(form: EntryForm, target: FeedEntry?, parentId: Long?, zone: ZoneId): Result {
        when (target) {
            is FeedEntry.Own ->
                items.update(form.applyTo(target.item, zone))?.let { return Result.Failed(it) }
            is FeedEntry.Proposal -> pending.updatePayload(target.actionId, form.draft(zone).toJson())
            is FeedEntry.Departure -> departures.update(form.plan(target.plan, zone))
            is FeedEntry.Event -> error("Un événement se modifie dans l'app d'agenda.")
            null -> when (form.kind) {
                EntryKind.NOTE, EntryKind.ACTION -> items.create(form.newItem(parentId, zone))
                EntryKind.DEPARTURE -> departures.create(form.plan(null, zone))
                EntryKind.EVENT -> return Result.ToConfirm(
                    pending.insert(
                        PendingActionEntity(
                            type = PendingActionType.CALENDAR_EVENT,
                            payloadJson = form.draft(zone).toJson(),
                            createdAt = now(),
                        )
                    )
                )
            }
        }
        return Result.Saved
    }

    /** Renvoie un message d'erreur, ou null. */
    suspend fun delete(entry: FeedEntry): String? {
        when (entry) {
            is FeedEntry.Own -> return items.delete(entry.item.id)
            is FeedEntry.Proposal -> pending.delete(entry.actionId)
            is FeedEntry.Departure -> departures.cancel(entry.plan)
            is FeedEntry.Event -> error("Un événement se supprime dans l'app d'agenda.")
        }
        return null
    }
}
