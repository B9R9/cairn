package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.home.DEMO_HOME
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.foodKey
import dev.cairn.agent.domains.kitchen.mealFrom
import dev.cairn.agent.domains.kitchen.shoppingFrom
import dev.cairn.agent.domains.modules.MODULES
import dev.cairn.agent.domains.modules.ModuleReader
import dev.cairn.agent.domains.modules.ModuleView
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertTrue
import org.junit.Test

/** Passe des centaines de phrases au moteur. Pour couvrir une nouvelle tournure, ajoute une ligne à phrases.txt. */
class PhrasesTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val understand =
        Understand(Clock.fixed(LocalDateTime.of(2026, 12, 30, 17, 0).atZone(zone).toInstant(), zone))
    private val day = DateTimeFormatter.ofPattern("dd/MM")

    @Test fun `les phrases de reference sont comprises`() = check("phrases.txt")
    @Test fun `les phrases de controle sont comprises`() = check("phrases-controle.txt")

    @Test fun `les phrases de la troisieme serie sont comprises`() = check("phrases-3.txt")

    @Test fun `les repetitions sont comprises`() = check("phrases-repetitions.txt")

    /** Toutes les apps du catalogue activées : elles ne doivent pas prendre ce qui revient aux notes, à l'agenda ou à Coursy. */
    @Test fun `les apps du catalogue laissent les autres phrases tranquilles`() {
        val modules = ModuleReader(MODULES, ModuleView(emptyList(), LocalDateTime.of(2026, 12, 30, 17, 0)))
        val taken = FILES.flatMap(::lines).mapNotNull { line ->
            val (phrase, expected) = line.split(" => ")
            val found = understand.understand(phrase, ItemSource.MANUAL, KitchenState(), modules = modules)
            if (same(expected, found) || phrase in BETTER) null else "« $phrase »\n    attendu : $expected\n    compris : ${show(found)}"
        }
        assertTrue("${taken.size} phrases prises\n" + taken.joinToString("\n"), taken.isEmpty())
    }

    private fun lines(file: String) = javaClass.getResource("/chat/$file")!!.readText().lines().filter { " => " in it && !it.startsWith("#") }

    private fun check(file: String) {
        val lines = lines(file)
        val wrong = lines.mapNotNull { line ->
            val (phrase, expected) = line.split(" => ")
            val found = understand.understand(phrase, ItemSource.MANUAL, KitchenState(), devices = DEMO_HOME)
            if (same(expected, found)) null else "« $phrase »\n    attendu : $expected\n    compris : ${show(found)}"
        }
        assertTrue("${wrong.size} phrases sur ${lines.size} mal comprises\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    private fun same(expected: String, found: Understood): Boolean {
        if (expected == "-") return found == Understood()
        val parts = expected.split(" | ")
        val (questions, forms) = parts.partition { it.startsWith("?") }
        return questions == found.questions.map(::show) && forms.size == found.forms.size &&
            forms.zip(found.forms).all { (text, form) -> same(text, form) }
    }

    private fun same(expected: String, form: EntryForm): Boolean {
        val (what, at) = (expected + " @").split(" @").let { it[0] to it[1] }
        val kind = EntryKind.valueOf(what.substringBefore(':'))
        val title = what.substringAfter(':')
        return kind == form.kind && at == time(form) && (title == "*" || content(form) == if (form.kind.kitchen == null) title else
            title.split(',').map(::foodKey).sorted().joinToString(","))
    }

    private fun content(form: EntryForm) = when (form.kind) {
        EntryKind.SHOPPING -> shoppingFrom(form.text, emptyList()).let { it.present + it.gone }.map { it.food }.sorted().joinToString(",")
        EntryKind.MEAL -> mealFrom(form.text, emptyList())?.let { foodKey(it.name) }.orEmpty()
        else -> form.title
    }

    private fun time(form: EntryForm) =
        listOfNotNull(form.date?.format(day), form.time?.toString(), form.repeat?.label()?.lowercase()).joinToString(" ").takeUnless { form.kind == EntryKind.SHOPPING }.orEmpty()

    private fun show(question: Question) = when (question) {
        is Question.Agenda -> "?AGENDA " + listOf(question.from, question.to).distinct().joinToString(" ") { d: LocalDate -> d.format(day) }
        Question.Meals -> "?MEALS"
        Question.Shopping -> "?SHOPPING"
        is Question.Answer -> "?ANSWER"
        Question.What -> "?WHAT"
        Question.Unknown -> "?UNKNOWN"
    }

    private fun show(found: Understood) = (found.questions.map(::show) + found.forms.map {
        "${it.kind}:${content(it)}" + time(it).let { at -> if (at.isEmpty()) "" else " @$at" }
    }).joinToString(" | ").ifEmpty { "-" }

    private companion object {
        val FILES = listOf("phrases.txt", "phrases-controle.txt", "phrases-3.txt", "phrases-repetitions.txt")
        /** Une app du catalogue fait mieux qu'une note ou une action. */
        val BETTER = setOf(
            "hier j'ai couru 10 km", "on a fait 12 km de vélo aujourd'hui", "Marc préfère le thé vert", "Léa chausse du 28", "Tom adore les dinosaures",
            "tous les lundis sortir la poubelle", "sortir la poubelle jaune un jeudi sur deux", "il faut appeler Paul lundi et sortir les poubelles tous les jeudis",
            "la taille de Tom c'est du 32", "prendre mes vitamines tous les matins à 8h", "prendre mes vitamines tous les soirs à 8h",
        )
    }
}
