package dev.cairn.agent.domains.sharing

import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.plain
import kotlin.math.abs

/** Personnes citées dans [text], par leur nom ou un surnom. Nécessaire si la tournure lui demande quelque chose. */
internal fun recognizePeople(text: String, people: List<PersonEntity>): Map<Long, PersonRole> {
    val words = searchable(text)
    return buildMap {
        people.forEach { person ->
            val names = (listOf(person.name) + person.nicknames.split(',')).map(::searchable)
                .filter { it.isNotEmpty() && " $it " in " $words " }
            if (names.isNotEmpty()) {
                put(person.id, if (names.any { isNeeded(it, words) }) PersonRole.NEEDED else PersonRole.CONCERNED)
            }
        }
    }
}

/** Sans accents, majuscules ni ponctuation : « D'Éa » donne « d ea ». */
internal fun searchable(text: String): String =
    plain(text).replace("œ", "oe").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private const val ASKED =
    "(?:demander? a|confier a|proposer a|voir avec|besoin de|besoin d|depend de|depend d|faut|faut que|faudra|faudra que|attendre|relancer)"
private const val ACTS =
    "(?:doit|doivent|devra|devront|devrait|devraient|s occupe|s occupent|apporte|apportent|amene|amenent|" +
        "ramene|ramenent|prend|prennent|achete|achetent|reserve|reservent|prepare|preparent)"

private fun isNeeded(name: String, words: String): Boolean =
    // « Léa et Paul doivent », « demander à Léa et Paul » : les deux sont nécessaires.
    Regex("\\b$ASKED (?:\\w+ et )?$name\\b").containsMatchIn(words) ||
        Regex("\\b$name (?:et \\w+ )?$ACTS\\b").containsMatchIn(words)

private const val CLASH_WINDOW = 2 * 60 * 60 * 1000L

/** Item partagé d'une des personnes [people] à moins de deux heures de [at]. Les items privés ne comptent pas. */
internal fun clashes(feed: List<FeedEntry>, itemId: Long?, at: Long, people: Set<Long>): List<Pair<Long, FeedEntry.Own>> =
    feed.filterIsInstance<FeedEntry.Own>()
        .filter { (item) ->
            item.id != itemId && item.shared && !item.done && item.dueHasTime &&
                item.dueAt?.let { abs(it - at) < CLASH_WINDOW } == true
        }
        .flatMap { entry ->
            val busy = entry.people.filter { it.response != Response.DECLINED }.map { it.personId } + listOfNotNull(entry.item.authorId)
            people.intersect(busy.toSet()).map { it to entry }
        }
