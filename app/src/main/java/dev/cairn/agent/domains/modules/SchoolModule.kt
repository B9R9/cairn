package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.chat.readTiming
import dev.cairn.agent.domains.items.durationLabel
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

private val TODO = CardType(
    "ecole.afaire", "À rendre ou à préparer", "À rendre ou à préparer", listOf(Field("enfant", "Enfant"), Field("prix", "Montant", NUMBER, unit = "€")),
    titleLabel = "Quoi", due = "Pour le", remindDays = 1, checkable = true, photo = true,
)
private val DATED = CardType(
    "ecole.date", "Date de l'école", "Dates de l'école", listOf(Field("enfant", "Enfant"), Field("heure", "Heure"), Field("lieu", "Lieu")),
    titleLabel = "Quoi", due = "Le", remindDays = 2, photo = true,
)
private val BABY = CardType(
    "ecole.bebe", "Moment de bébé", "Bébé", listOf(
        Field("jour", "Jour", DATE), Field("heure", "Heure"), Field("ml", "Quantité", NUMBER, unit = "ml"), Field("minutes", "Durée", NUMBER, unit = "min"),
    ), titleLabel = "Biberon, sieste, couche…",
)

/** École et enfants : le mot de l'école devient des dates et des choses à préparer ; les moments de bébé se dictent d'une main. */
internal object SchoolModule : Module(MiniApp.SCHOOL, listOf(TODO, DATED, BABY), "Mot de l'école : sortie jeudi, apporter un pique-nique") {
    private val NOTE_HEAD = rx("^(?:(?:le |un )?mot (?:de l'école|de la maîtresse|du maître|de la crèche|du collège|du cahier)|(?:message|info|mail) (?:de l'école|de la maîtresse|du maître|de la crèche|du collège)|école)(?: (?:de|pour) (\\p{L}+))? ?[:,.]?\\s+")
    private val PREPARE = rx("$START_OF(?:merci d['e] ?|veuillez |pensez à |penser à |prévoir |il faut |n'oubliez pas (?:de |d')?|à )*(apporter|rapporter|prévoir|rendre|signer|remettre|remplir|fournir|retourner|payer|régler|compléter|donner|acheter|mettre|préparer) (.+)$")
    private val BRING = rx("$START_OF(?:prévoir|n'oubliez pas) (.+)$")
    private val PIECES = Regex("(?<=[.!;])\\s+|\\n+|,\\s*(?=(?:merci|veuillez|prévoir|apporter|rapporter|rendre|signer|pensez|penser|il faut|remettre|remplir|payer|régler))|\\s+et (?=(?:apporter|rapporter|rendre|signer|remettre|remplir|payer|régler|prévoir) )", RegexOption.IGNORE_CASE)
    private val BOTTLE = rx("^(?:.*? )?(?:biberon|bib|tétée)(?: (?:de )?(\\d{2,3}) ?(?:ml|millilitres?)?)?$")
    private val SIDE = rx("^(?:.*? )?tétée (?:à |du côté |au sein |sein )?(gauche|droite?)$")
    private val NAP = rx("^(?:.*? )?(?:sieste|dodo|a dormi|dort)(?: (?:pendant |de |durant )?(?:(\\d{1,2}) ?(?:h|heures?)(?: ?(\\d{2}))?|(\\d{1,3}) ?(?:min|minutes?)))?$")
    private val DIAPER = rx("^(?:.*? )?couche(?: (?:changée|sale|mouillée|pipi|caca))?$")

    override fun readWhole(text: String, now: LocalDateTime): List<Card>? {
        val head = NOTE_HEAD.find(text.trim()) ?: return null
        return readNote(text.trim().drop(head.value.length), now, head.groupValues[1])
    }

    /** Une date donnée au début vaut pour ce qu'il faut préparer ensuite. */
    internal fun readNote(text: String, now: LocalDateTime, child: String = ""): List<Card> {
        var day: java.time.LocalDate? = null
        return text.split(PIECES).map { it.trim(' ', ',', '.', '!') }.filter { it.count(Char::isLetter) > 3 }.mapNotNull { piece ->
            val timing = readTiming(piece, now)
            val prepare = PREPARE.groups(timing.rest)
            val date = timing.date
            if (prepare == null && date != null) day = date
            val price = money(piece)
            when {
                prepare != null -> Card(TODO.id, title("${prepare[0]} ${prepare[1]}"), due = date ?: day).with("enfant" to child, "prix" to price)
                date != null && timing.rest.length > 2 -> Card(DATED.id, title(timing.rest), due = date).with("enfant" to child, "heure" to timing.time)
                BRING.containsMatchIn(piece) -> Card(TODO.id, title(piece), due = day).with("enfant" to child)
                else -> null
            }
        }
    }

    override fun read(said: Said): Card? {
        if (said.asked || said.repeat != null) return null
        // « sieste de 1h » : une durée, que la lecture des dates prend pour demain à 1h.
        val lasted = said.time != null && !word("demain").containsMatchIn(said.clause) && NAP.matches(said.clause.trimEnd('.'))
        if (!lasted && said.date != null && said.date > said.today) return null
        val time = said.time?.takeUnless { lasted } ?: said.view.now.toLocalTime()
        fun moment(what: String, vararg values: Pair<String, Any?>) =
            Card(BABY.id, what).with("jour" to said.today, "heure" to clock(time), *values)
        // Le jour déduit d'une heure passée est demain ; un moment de bébé est toujours déjà arrivé.
        SIDE.groups(said.rest)?.let { return moment("Tétée à ${it[0].lowercase().removeSuffix("e").let { side -> if (side == "gauch") "gauche" else "droite" }}") }
        BOTTLE.groups(said.rest)?.let { return moment("Biberon", "ml" to it[0]) }
        DIAPER.groups(said.rest)?.let { return moment("Couche") }
        val range = RANGE.groups(said.clause)
        if (range != null) {
            val from = LocalTime.of(range[0].toInt() % 24, range[1].toIntOrNull() ?: 0)
            val to = LocalTime.of(range[2].toInt() % 24, range[3].toIntOrNull() ?: 0)
            return Card(BABY.id, "Sieste").with("jour" to said.today, "heure" to clock(from), "minutes" to Duration.between(from, to).toMinutes().takeIf { it > 0 })
        }
        NAP.groups(said.clause.trimEnd('.'))?.let { (hours, more, minutes) ->
            val length = minutes.toIntOrNull() ?: hours.toIntOrNull()?.let { it * 60 + (more.toIntOrNull() ?: 0) }
            return moment("Sieste", "minutes" to length)
        }
        return null
    }
    private val RANGE = rx("^(?:.*? )?(?:sieste|dodo|a dormi) (?:de )?(\\d{1,2}) ?(?:h|heures?) ?(\\d{2})? (?:à|jusqu'à) (\\d{1,2}) ?(?:h|heures?) ?(\\d{2})?$")
    private fun clock(time: LocalTime) = "%02d:%02d".format(time.hour, time.minute)

    override fun answer(question: String, view: ModuleView): String? = when {
        Regex("biberon|bebe|couche|sieste").containsMatchIn(question) -> baby(view)?.lines?.joinToString("\n")
        Regex("ecole|cartable").containsMatchIn(question) -> next(view)?.lines?.joinToString("\n") ?: "Rien à préparer pour l'école."
        else -> null
    }

    private fun next(view: ModuleView): Highlight? {
        val cards = (view.open(TODO) + view.of(DATED)).filter { it.due == null || it.due >= view.today }.sortedWith(compareBy(nullsLast()) { it.due }).take(5)
        return Highlight("Prochainement", cards.map { card -> card.title + (card.due?.let { ", ${inDays(it, view.today)}" } ?: "") + card["enfant"].let { if (it.isEmpty()) "" else " ($it)" } }).takeIf { cards.isNotEmpty() }
    }

    private fun baby(view: ModuleView): Highlight? {
        val all = view.of(BABY).filter { it.date("jour") != null }.sortedBy { it["jour"] + it["heure"] }
        val today = all.filter { it.date("jour") == view.today }
        val last = all.lastOrNull { it.title == "Biberon" }
        if (today.isEmpty() && last == null) return null
        val bottles = today.filter { it.title == "Biberon" }
        val sleep = today.mapNotNull { it.number("minutes") }.sum().toLong()
        val quick = listOf("Biberon", "Sieste", "Couche").map { what ->
            HighlightAction(what, Does.Save(Card(BABY.id, what).with("jour" to view.today, "heure" to clock(view.now.toLocalTime()))))
        }
        return Highlight("Bébé aujourd'hui", listOfNotNull(
            last?.let { bottle ->
                val at = runCatching { bottle.date("jour")!!.atTime(LocalTime.parse(bottle["heure"])) }.getOrNull() ?: return@let null
                "Dernier biberon à ${bottle["heure"]}, il y a ${durationLabel(Duration.between(at, view.now).toMinutes().coerceAtLeast(0))}"
            },
            "${bottles.size} biberons, ${bottles.mapNotNull { it.number("ml") }.sum().toInt()} ml".takeIf { bottles.isNotEmpty() },
            "Sommeil : ${durationLabel(sleep)}".takeIf { sleep > 0 },
            "Couches : ${today.count { it.title == "Couche" }}".takeIf { today.any { it.title == "Couche" } },
        ), quick)
    }

    override fun highlights(view: ModuleView) = listOfNotNull(next(view), baby(view))

    override fun readPhoto(card: Card, lines: List<String>, today: java.time.LocalDate): Card {
        val found = readNote(lines.joinToString("\n"), today.atTime(8, 0)).ifEmpty { return card.copy(notes = card.notes.ifBlank { lines.joinToString("\n") }) }
        val best = found.find { it.type == card.type } ?: found.first()
        return card.copy(title = card.title.ifBlank { best.title }, due = card.due ?: best.due, notes = card.notes.ifBlank { lines.joinToString("\n") })
    }
}
private const val START_OF = "^(?:- ?|• ?)?"
