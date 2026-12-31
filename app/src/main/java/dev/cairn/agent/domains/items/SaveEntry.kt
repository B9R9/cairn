package dev.cairn.agent.domains.items

import dev.cairn.agent.domains.departure.ManageDepartures
import dev.cairn.agent.domains.kitchen.ManageKitchen
import dev.cairn.agent.domains.modules.ManageModules
import dev.cairn.agent.domains.sharing.ManageSharing
import dev.cairn.agent.domains.sharing.PersonRole
import dev.cairn.agent.shared.db.PendingActionDao
import dev.cairn.agent.shared.db.PendingActionEntity
import dev.cairn.agent.shared.db.PendingActionType
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Envoie chaque type d'entrée vers son propre stockage. */
internal class SaveEntry(
    private val items: ItemRepository,
    private val pending: PendingActionDao,
    private val departures: ManageDepartures,
    private val sharing: ManageSharing,
    private val kitchen: ManageKitchen? = null,
    private val now: () -> Long = System::currentTimeMillis,
    private val modules: ManageModules? = null,
) {
    sealed interface Result {
        data object Saved : Result
        /** Rendez-vous enregistré dans Cairn, à écrire dans l'agenda. */
        data class ToConfirm(val actionId: Long) : Result
        data class Failed(val message: String) : Result
    }

    /**
     * [target] null : nouvelle entrée, rattachée à la note [parentId] si elle est donnée.
     * [people] ne concerne que les notes et les actions.
     */
    suspend fun save(
        form: EntryForm, target: FeedEntry?, parentId: Long?, zone: ZoneId, people: Map<Long, PersonRole>,
    ): Result {
        when (target) {
            is FeedEntry.Own -> {
                val item = form.applyTo(target.item, zone)
                items.update(item)?.let { return Result.Failed(it) }
                // Accepter pour samedi n'engage pas pour dimanche, et une réponse ne survit pas au retour en privé.
                val moved = item.dueAt != target.item.dueAt || item.dueHasTime != target.item.dueHasTime
                sharing.setPeople(item.id, people, askAgain = moved || !item.shared)
            }
            is FeedEntry.Proposal -> pending.updatePayload(target.actionId, form.draft(zone).toJson())
            is FeedEntry.Departure -> departures.update(form.plan(target.plan, zone))
            is FeedEntry.Event, is FeedEntry.Reminder -> error("Se modifie dans son app.")
            null -> when (form.kind) {
                EntryKind.SHOPPING, EntryKind.MEAL, EntryKind.PANTRY -> withContext(Dispatchers.Main.immediate) {
                    checkNotNull(kitchen).addNote(form.kind.kitchen!!, form.text, form.date)
                }?.let { return Result.Failed(it) }
                EntryKind.NOTE, EntryKind.ACTION -> {
                    val id = items.create(form.newItem(parentId, zone))
                    sharing.setPeople(id, people, askAgain = false)
                }
                EntryKind.CARD -> withContext(Dispatchers.Main.immediate) { checkNotNull(modules).add(form.card!!) }?.let { return Result.Failed(it) }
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
            is FeedEntry.Event, is FeedEntry.Reminder -> error("Se supprime dans son app.")
        }
        return null
    }
}
