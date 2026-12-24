package dev.cairn.agent.domains.sharing

import dev.cairn.agent.domains.items.ItemEntity
import dev.cairn.agent.domains.items.ItemRepository
import dev.cairn.agent.domains.items.NewItem

/**
 * Personnes, rôles et réponses. La connexion est simulée : les autres téléphones sont joués dans l'app
 * ([PeerScreen]) et rien ne quitte celui-ci.
 */
class ManageSharing(private val dao: SharingDao, private val items: ItemRepository) {
    val people = dao.observePeople()
    val links = dao.observeLinks()

    /** Renvoie un message d'erreur, ou null. */
    suspend fun savePerson(person: PersonEntity): String? {
        val clean = person.copy(name = person.name.trim(), nicknames = person.nicknames.trim())
        val wanted = searchable(clean.name)
        if (wanted.isEmpty()) return "Écris un prénom."
        if (dao.people().any { it.id != clean.id && searchable(it.name) == wanted }) return "${clean.name} existe déjà."
        dao.savePerson(clean)
        return null
    }

    suspend fun deletePerson(id: Long) = dao.deletePerson(id)

    /** Une réponse déjà donnée est gardée tant que le rôle ne change pas. [askAgain] : tout le monde doit répondre à nouveau. */
    suspend fun setPeople(itemId: Long, roles: Map<Long, PersonRole>, askAgain: Boolean) {
        val before = dao.links(itemId)
        val others = roles.map { (personId, role) ->
            val known = before.find { it.personId == personId && it.role == role }
            ItemPersonEntity(itemId, personId, role, if (known == null || askAgain) Response.PENDING else known.response)
        }
        dao.replaceLinks(itemId, others + before.filter { it.personId == ME })
    }

    suspend fun respond(itemId: Long, personId: Long, response: Response) = dao.respond(itemId, personId, response)

    /** Item envoyé par le téléphone (simulé) de [from]. */
    suspend fun receive(from: PersonEntity, item: NewItem, role: PersonRole) {
        val id = items.create(item.copy(shared = true, authorId = from.id))
        dao.insertLinks(listOf(ItemPersonEntity(id, ME, role)))
    }
}

/**
 * Ce que voit un autre membre, et rien de plus : ni la note d'origine, ni le fichier Obsidian.
 * C'est aussi ce qu'une vraie synchronisation enverra.
 */
data class SharedItem(
    val itemId: Long,
    val title: String,
    val details: String,
    val dueAt: Long?,
    val dueHasTime: Boolean,
    val done: Boolean,
    /** Null : le propriétaire de ce téléphone. */
    val authorId: Long?,
    val people: List<ItemPersonEntity>,
)

/** Les items privés n'y sont jamais. */
fun sharedItems(items: List<ItemEntity>, links: List<ItemPersonEntity>): List<SharedItem> {
    val byItem = links.groupBy { it.itemId }
    return items.filter { it.shared }.map {
        SharedItem(it.id, it.title, it.details, it.dueAt, it.dueHasTime, it.done, it.authorId, byItem[it.id].orEmpty())
    }
}
