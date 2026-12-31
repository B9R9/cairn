package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.LONG
import dev.cairn.agent.domains.modules.FieldKind.NUMBER

/** Carnet : les proches, leurs anniversaires, les adresses, les poubelles et les cartes de fidélité. */
internal object PeopleModule : Module(MiniApp.PEOPLE, listOf(PERSON_TYPE, PLACE_TYPE, BIN_TYPE, LOYALTY_TYPE), "L'anniversaire de Léa est le 12 mai") {
    val PERSON get() = PERSON_TYPE

    private const val WHO = "((?:mon |ma |notre )?[\\p{L}-]+(?: \\p{Lu}[\\p{L}-]+)?)"
    private val BIRTHDAY = rx("^(?:c'est )?(?:l')?anniversaire (?:de |d')$WHO(?: (?:est|c'est|tombe))?$")
    private val BIRTHDAY_SURE = rx("(?:est|c'est|tombe) |\\d{1,2}(?:er)? (?:janvier|février|mars|avril|mai|juin|juillet|août|septembre|octobre|novembre|décembre)")
    private val BORN = rx("^$WHO est née?(?: en)?$")
    private val ALLERGY = rx("^$WHO est allergique (?:à la |à l'|au |aux |à )(.+)$")
    private val LIKES = rx("^$WHO (?:aime(?: bien| beaucoup)?|adore|préfère) (?!pas )(.+)$")
    private val SIZE = rx("^$WHO (?:fait|porte|chausse) (?:du |une taille |un )(\\d{2,3}|xxs|xs|s|m|l|xl|xxl|\\d{1,2} ans)(?: en (.+))?$")
    private val NUMBER_OF = rx("^(?:le )?(?:numéro|téléphone|tél|portable)(?: de téléphone)? (?:de |du |d')$WHO,? ?(?:est|c'est|:)?(?: le)? ?($PHONE)$")
    private val LIVES = rx("^$WHO habite (?:maintenant )?(?:au |à |à l'adresse )?(\\d.+)$")
    private val ADDRESS = rx("^(?:l')?adresse (?:de |du |d')(.+?),? ?(?:est|c'est|:)(?: le| au)? ?(.+)$")
    private val BIN = rx("^(?:(?:il faut |penser à )?(?:sortir|sors|mettre dehors) )?(?:la |les |le )?(poubelles?|bacs?|ordures|encombrants|verre|recyclage|compost)$|^(?:(?:il faut |penser à )?(?:sortir|sors) )?(?:la |les |le )?((?:poubelles?|bacs?) (?:\\p{L}+|des? \\p{L}+))(?: passe)?$")

    override fun read(said: Said): Card? {
        val view = said.view
        fun person(name: String, vararg values: Pair<String, Any?>) = personName(name, view)?.let { Card(PERSON.id, it).with(*values) }
        if (said.repeat != null && said.time == null) BIN.groups(said.rest)?.let { (one, two) ->
            return Card(BIN_TYPE.id, title(one.ifEmpty { two }), due = said.date, repeat = said.repeat)
        }
        NUMBER_OF.groups(said.clause)?.let { (who, phone) -> return Card(PERSON.id, bare(who)).with("phone" to phone) }
        ADDRESS.groups(said.clause)?.let { (what, where) ->
            return person(what, "adresse" to where) ?: Card(PLACE_TYPE.id, bare(what)).with("adresse" to where)
        }
        LIVES.groups(said.clause)?.let { (who, where) -> return person(who, "adresse" to where) }
        ALLERGY.groups(said.rest)?.let { (who, what) -> return person(who, "allergies" to what) }
        SIZE.groups(said.rest)?.let { (who, size, of) -> return person(who, "tailles" to if (of.isEmpty()) size else "$size en $of") }
        if (said.date == null && said.time == null) LIKES.groups(said.rest)?.let { (who, what) -> return person(who, "gouts" to what) }
        if (said.date == null || said.time != null || said.repeat != null) return null
        val who = BIRTHDAY.groups(said.rest)?.takeIf { BIRTHDAY_SURE.containsMatchIn(said.clause) }?.get(0) ?: BORN.groups(said.rest)?.get(0) ?: return null
        // Une date de naissance donne aussi l'année ; l'anniversaire est le prochain.
        val born = said.date.takeIf { it < said.today }
        val next = born?.let { YEARLY.next(it, said.today) } ?: said.date
        return person(who, "naissance" to born?.year)?.copy(due = next, repeat = YEARLY)
    }

    /** Un détail de plus s'ajoute à ceux déjà connus, sans les remplacer. */
    override fun store(card: Card, cards: List<Card>, today: java.time.LocalDate): List<Card> {
        val known = cards.find { it.type == PERSON.id && card.type == PERSON.id && sameName(it.title, card.title) } ?: return super.store(card, cards, today)
        val added = listOf("gouts", "tailles", "allergies").associateWith { key ->
            listOf(known[key], card[key]).filter { it.isNotEmpty() }.distinct().joinToString(", ")
        }.filterValues { it.isNotEmpty() }
        return super.store(card.copy(values = card.values + added), cards, today)
    }

    override fun answer(question: String, view: ModuleView): String? {
        fun find(key: String) = view.cards.firstOrNull { card -> card[key].isNotEmpty() && (mentions(question, card.title) || mentions(question, card["metier"])) }
        fun say(key: String, card: Card) = "${card.title} : ${card[key]}"
        return when {
            Regex("numero|telephone|portable").containsMatchIn(question) -> find("phone")?.let { say("phone", it) }
            Regex("adresse|ou habite|habite ou").containsMatchIn(question) -> find("adresse")?.let { say("adresse", it) }
            "allergi" in question -> find("allergies")?.let { say("allergies", it) }
            Regex("taille|pointure|chausse").containsMatchIn(question) -> find("tailles")?.let { say("tailles", it) }
            "anniversaire" in question -> {
                val known = view.of(PERSON).filter { it.due != null }.sortedBy { it.nextDue(view.today) }
                val asked = known.filter { mentions(question, it.title) }.ifEmpty { known.takeIf { Regex("quels?|prochain").containsMatchIn(question) }.orEmpty().take(3) }
                asked.joinToString("\n") { birthday(it, view) }.ifEmpty { null }
            }
            Regex("poubelle|ordures").containsMatchIn(question) ->
                view.of(BIN_TYPE).sortedBy { it.nextDue(view.today) }.joinToString("\n") { "${it.title} : ${inDays(it.nextDue(view.today) ?: return@joinToString it.title, view.today)}" }.ifEmpty { null }
            else -> null
        }
    }

    private fun birthday(card: Card, view: ModuleView): String {
        val day = card.nextDue(view.today)!!
        val age = card.number("naissance")?.let { ", ${day.year - it.toInt()} ans" }.orEmpty()
        return "${card.title} : ${shortDay(day, view.today)}$age"
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val soon = view.today.plusDays(45)
        val birthdays = view.of(PERSON).filter { it.nextDue(view.today)?.let { day -> day <= soon } == true }.sortedBy { it.nextDue(view.today) }.take(3)
        val bins = view.of(BIN_TYPE).filter { it.nextDue(view.today)?.let { day -> day <= view.today.plusDays(1) } == true }
        return listOfNotNull(
            Highlight("À sortir", bins.map { "${it.title}, passage ${inDays(it.nextDue(view.today)!!, view.today)}" }).takeIf { bins.isNotEmpty() },
            Highlight("Prochains anniversaires", birthdays.map { birthday(it, view) }).takeIf { birthdays.isNotEmpty() },
        )
    }

    override fun readPhoto(card: Card, lines: List<String>, today: java.time.LocalDate): Card =
        if (card.type != LOYALTY_TYPE.id) card
        else card.with("numero" to card["numero"].ifEmpty { lines.map { it.filter(Char::isDigit) }.filter { it.length in 8..19 }.maxByOrNull { it.length }.orEmpty() })
}

private val PERSON_TYPE = CardType(
    "carnet.personne", "Proche", "Proches",
    listOf(
        Field("naissance", "Année de naissance", NUMBER), Field("gouts", "Ce qu'il ou elle aime", LONG), Field("tailles", "Tailles"),
        Field("allergies", "Allergies et régime"), Field("phone", "Téléphone", FieldKind.PHONE), Field("adresse", "Adresse"),
    ),
    due = "Anniversaire", remindDays = 7, repeats = true, renews = true, unique = true,
)
private val PLACE_TYPE = CardType(
    "carnet.adresse", "Adresse", "Adresses", listOf(Field("adresse", "Adresse"), Field("phone", "Téléphone", FieldKind.PHONE)), titleLabel = "Lieu", unique = true,
)
private val BIN_TYPE = CardType("carnet.poubelle", "Poubelle", "Poubelles", titleLabel = "Laquelle", due = "Passage", remindDays = 1, repeats = true, renews = true, unique = true)
private val LOYALTY_TYPE = CardType("carnet.fidelite", "Carte de fidélité", "Cartes de fidélité", listOf(Field("numero", "Numéro")), titleLabel = "Magasin", photo = true, unique = true)
