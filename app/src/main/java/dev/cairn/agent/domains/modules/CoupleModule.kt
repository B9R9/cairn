package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.NUMBER

private val GIFT = CardType(
    "adeux.cadeau", "Idée cadeau", "Idées cadeaux", listOf(Field("pour", "Pour"), Field("prix", "Prix", NUMBER, unit = "€"), Field("ou", "Où le trouver")),
    titleLabel = "Idée", checkable = true, photo = true,
)
private val DATE_IDEA = CardType("adeux.sortie", "Envie à deux", "Envies à deux", listOf(Field("ou", "Où")), titleLabel = "Envie", checkable = true)
private val MILESTONE = CardType("adeux.date", "Date à nous", "Dates à nous", listOf(Field("depuis", "Depuis l'année", NUMBER)), titleLabel = "Quoi", due = "Le", remindDays = 14, repeats = true, renews = true, unique = true)

/** À deux : les idées entendues au fil de l'année ressortent avant la date. */
internal object CoupleModule : Module(MiniApp.COUPLE, listOf(GIFT, DATE_IDEA, MILESTONE), "Léa aimerait un vélo bleu") {
    private val IDEA = rx("^(?:une )?idées? (?:de )?cadeaux? (?:pour |à )(.+?) ?[:,] ?(.+)$|^(?:une )?idées? (?:de )?cadeaux? ?: ?(.+?) pour (.+)$")
    private val WISHES = rx("^((?:mon |ma )?[\\p{L}-]+) (?:aimerait(?: bien)?|voudrait(?: bien)?|rêve (?:de |d')|a envie (?:de |d')|a repéré|veut) ?(?!(?:que|qu|venir|aller|partir|savoir|faire|voir|être|avoir)(?!\\p{L}))(.+)$")
    private val OFFER = rx("^(?:offrir|on pourrait offrir|je pourrais offrir) (.+?) à (\\p{L}+)$")
    private val TOGETHER = rx("^(?:(?:une )?(?:idée|envie) (?:de sortie )?à deux ?:? ?(.+)|(.+) (?:en amoureux|juste tous les deux|rien que nous deux))$")
    private val OURS = rx("^(?:c'est )?(?:notre |l')(anniversaire de (?:mariage|rencontre)|anniversaire de pacs)(?: (?:est|c'est|tombe))?$")
    private val MARRIED = rx("^(?:on s'est mariés|nous nous sommes mariés)$")

    override fun read(said: Said): Card? {
        IDEA.groups(said.rest)?.let { (who, what, what2, who2) -> return Card(GIFT.id, title(what.ifEmpty { what2 })).with("pour" to bare(who.ifEmpty { who2 }), "prix" to money(said.rest)) }
        OFFER.groups(said.rest)?.let { (what, who) -> personName(who, said.view)?.let { return Card(GIFT.id, title(what)).with("pour" to it) } }
        if (said.date == null) WISHES.groups(said.rest)?.let { (who, what) -> personName(who, said.view)?.let { return Card(GIFT.id, title(what)).with("pour" to it) } }
        if (said.date == null) TOGETHER.groups(said.rest)?.let { (a, b) -> return Card(DATE_IDEA.id, title(a.ifEmpty { b })) }
        val date = said.date ?: return null
        val name = OURS.groups(said.rest)?.get(0) ?: "anniversaire de mariage".takeIf { MARRIED.matches(said.rest) } ?: return null
        val since = date.takeIf { it < said.today }
        return Card(MILESTONE.id, title(name), due = since?.let { YEARLY.next(it, said.today) } ?: date, repeat = YEARLY).with("depuis" to since?.year)
    }

    private fun ideasFor(name: String, view: ModuleView) = view.open(GIFT).filter { sameName(it["pour"], name) }

    override fun answer(question: String, view: ModuleView): String? {
        if (!Regex("cadeau|offrir").containsMatchIn(question)) return null
        val asked = view.open(GIFT).filter { mentions(question, it["pour"]) }
        val likes = view.of(PeopleModule.PERSON).find { mentions(question, it.title) }?.get("gouts").orEmpty()
        val lines = asked.map { "• ${it.title}" + (it.number("prix")?.let { price -> " (${euros(price)})" } ?: "") } + listOfNotNull("Ce qui lui plaît : $likes".takeIf { likes.isNotEmpty() })
        return lines.joinToString("\n").ifEmpty { if (view.of(GIFT).isEmpty()) null else "Pas encore d'idée notée." }
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val birthdays = view.of(PeopleModule.PERSON).filter { it.nextDue(view.today)?.let { day -> day <= view.today.plusDays(60) } == true }.sortedBy { it.nextDue(view.today) }.take(2)
        val wishes = view.open(DATE_IDEA)
        val free = (0L..6L).map { view.today.plusDays(it) }.filter { it !in view.busyEvenings }.let { days -> days.firstOrNull { it.dayOfWeek.value in 5..6 } ?: days.firstOrNull() }
        return listOfNotNull(
            view.of(MILESTONE).minByOrNull { it.nextDue(view.today) ?: java.time.LocalDate.MAX }?.let { card ->
                val day = card.nextDue(view.today) ?: return@let null
                val years = card.number("depuis")?.let { " · ${day.year - it.toInt()} ans" }.orEmpty()
                Highlight(card.title, listOf("${shortDay(day, view.today)}, ${inDays(day, view.today)}$years"))
            },
            wishes.takeIf { it.isNotEmpty() }?.let { all ->
                val pick = all[view.turn.mod(all.size)]
                Highlight("Cette semaine, à deux", listOfNotNull(pick.title, free?.let { "Soir libre dans l'agenda : ${shortDay(it, view.today)}" }), listOf(HighlightAction("Une autre envie", Does.Next)).filter { all.size > 1 })
            },
        ) + birthdays.map { person ->
            val ideas = ideasFor(person.title, view)
            val likes = person["gouts"]
            Highlight(
                "${person.title}, anniversaire ${inDays(person.nextDue(view.today)!!, view.today)}",
                ideas.take(4).map { it.title }.ifEmpty { listOf(if (likes.isEmpty()) "Pas encore d'idée notée." else "Aime : $likes") },
            )
        }
    }
}
