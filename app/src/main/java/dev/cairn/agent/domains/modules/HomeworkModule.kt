package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.shared.net.urlText
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.LONG
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import java.time.LocalDate

private val SUBJECTS = listOf("Maths", "Français", "Histoire", "Géographie", "Sciences", "Anglais", "Autre")
private val HOMEWORK = CardType(
    "devoirs.devoir", "Devoir", "Devoirs", listOf(Field("matiere", "Matière", CHOICE, SUBJECTS), Field("enfant", "Enfant")), titleLabel = "Quoi", due = "Pour le", remindDays = 1, checkable = true, photo = true,
)
private val FLASHCARD = CardType(
    "devoirs.carte", "Carte de révision", "Cartes de révision", listOf(
        Field("reponse", "Réponse", LONG), Field("matiere", "Matière", CHOICE, SUBJECTS), Field("enfant", "Enfant"), Field("niveau", "Fois où c'était su", NUMBER), Field("revoir", "À revoir le", DATE),
    ), titleLabel = "Question", unique = true,
)

/** Devoirs : ce qu'il y a à faire, et des cartes pour réviser, lues à voix haute. Les explications se lisent sur Vikidia, l'encyclopédie des 8-13 ans, dans le navigateur. */
internal object HomeworkModule : Module(MiniApp.HOMEWORK, listOf(HOMEWORK, FLASHCARD), "Devoir de maths pour lundi : exercice 4") {
    private const val SUBJECT = "maths?|mathématiques|français|histoire|géographie|géo|sciences|svt|physique|chimie|anglais|allemand|espagnol|finnois|suédois|musique|techno|philo"
    private val WORK = rx("^(?:$ARTICLE)?(?:devoirs?|exercices?|leçon|dm|contrôle|interro) (?:de |d'|en )($SUBJECT)(?: (?:de |d'|pour )(\\p{Lu}\\p{L}+))?(?: pour)? ?:? ?(.*)$")
    private val CARD = rx("^(?:carte|révision|réviser|question)(?: (?:de |d')?($SUBJECT))? ?: ?(.+?) ?(?:=|→|, réponse ?:?|, c'est| réponse ?:?) ?(.+)$")
    private val BY_SUBJECT = mapOf("Maths" to "math", "Français" to "fran", "Histoire" to "hist", "Géographie" to "géo", "Anglais" to "angl", "Sciences" to "scien|svt|physi|chim")
    private fun subject(text: String) = if (text.isEmpty()) "" else BY_SUBJECT.entries.firstOrNull { rx("^(?:${it.value})").containsMatchIn(text) }?.key ?: "Autre"

    override fun read(said: Said): Card? {
        CARD.groups(said.clause)?.let { (subject, question, answer) -> return Card(FLASHCARD.id, title(question)).with("reponse" to title(answer), "matiere" to subject(subject)) }
        if (said.time != null) return null
        val (subject, child, what) = WORK.groups(said.rest) ?: return null
        val kind = rx("contrôle|interro|leçon").find(said.rest)?.value
        return Card(HOMEWORK.id, title(what.ifEmpty { "${kind ?: "Devoir"} ${if (subject.first().lowercaseChar() in "aeiouhé") "d'" else "de "}$subject" }), due = said.date).with("matiere" to subject(subject), "enfant" to child)
    }

    /** Su : on y revient de plus en plus tard. Pas su : demain. */
    internal fun reviewed(card: Card, known: Boolean, today: LocalDate): Card {
        val level = if (known) ((card.number("niveau") ?: 0.0).toInt() + 1).coerceAtMost(6) else 0
        return card.with("niveau" to level, "revoir" to today.plusDays(listOf(1L, 2, 4, 8, 16, 30, 60)[level]))
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val todo = view.open(HOMEWORK).sortedWith(compareBy(nullsLast()) { it.due }).take(4)
        val ready = view.of(FLASHCARD).filter { it.date("revoir")?.let { day -> day <= view.today } != false }.sortedBy { it["revoir"] }
        val a = 2 + (view.turn * 7 + view.today.dayOfYear) % 8
        val b = 2 + (view.turn * 5 + view.today.dayOfMonth) % 8
        return listOfNotNull(
            Highlight("À faire", todo.map { it.title + (it.due?.let { day -> ", pour ${shortDay(day, view.today)}" } ?: "") }).takeIf { todo.isNotEmpty() },
            ready.firstOrNull()?.let { card ->
                Highlight(card.title, listOf(card["matiere"].ifEmpty { "Révision" }), listOf(
                    HighlightAction("Lire", Does.Say(card.title)), HighlightAction("Je savais", Does.Save(reviewed(card, true, view.today)), afterReveal = true), HighlightAction("À revoir", Does.Save(reviewed(card, false, view.today)), afterReveal = true),
                ), hidden = card["reponse"])
            },
            Highlight("$a × $b ?", listOf("Calcul mental"), listOf(HighlightAction("Lire", Does.Say("$a fois $b ?")), HighlightAction("Suivant", Does.Next)), hidden = "${a * b}"),
            todo.firstOrNull()?.let { Highlight("Une leçon à comprendre ?", listOf("Vikidia, l'encyclopédie des 8-13 ans, s'ouvre dans ton navigateur."), listOf(HighlightAction("Chercher « ${it.title} »", Does.Open(QuickLink("Vikidia", "https://fr.vikidia.org/w/index.php?search=" + urlText(it.title)))))) },
        )
    }

    override fun answer(question: String, view: ModuleView): String? =
        if ("devoir" !in question && "lecon" !in question) null
        else view.open(HOMEWORK).sortedWith(compareBy(nullsLast()) { it.due }).joinToString("\n") { "• ${it.title}" + (it.due?.let { day -> ", pour ${shortDay(day, view.today)}" } ?: "") }.ifEmpty { "Aucun devoir noté." }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card =
        card.copy(title = card.title.ifBlank { printedTitle(lines).orEmpty() }, notes = card.notes.ifBlank { lines.joinToString("\n") })
}
