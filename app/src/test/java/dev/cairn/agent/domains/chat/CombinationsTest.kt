package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.home.DEMO_HOME
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.kitchen.FOODS
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.foodKey
import dev.cairn.agent.domains.kitchen.shoppingFrom
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croise les tournures, les demandes et les moments : ce qui marche seul doit marcher ensemble. */
class CombinationsTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val today = LocalDate.of(2026, 12, 30)
    private val understand =
        Understand(Clock.fixed(LocalDateTime.of(today, LocalTime.of(17, 0)).atZone(zone).toInstant(), zone))

    private data class Case(val phrase: String, val kind: EntryKind, val title: String, val date: LocalDate? = null, val time: LocalTime? = null)
    private data class Moment(val said: String, val date: LocalDate?, val time: LocalTime? = null)

    private fun day(day: Int, month: Int = 1) = LocalDate.of(if (month == 12) 2026 else 2027, month, day)
    private val tomorrow = today.plusDays(1)

    private val days = listOf(
        Moment("demain", tomorrow), Moment("après-demain", day(1)), Moment("lundi", day(4)), Moment("mardi prochain", day(5)),
        Moment("samedi matin", day(2)), Moment("dimanche soir", day(3)), Moment("ce soir", today), Moment("ce week-end", day(2)),
        Moment("la semaine prochaine", day(4)), Moment("le 15 janvier", day(15)), Moment("le 1er février", day(1, 2)),
        Moment("avant vendredi", day(1)), Moment("d'ici mardi", day(5)), Moment("pour jeudi", tomorrow), Moment("le 12/02", day(12, 2)),
        Moment("dans trois jours", day(2)), Moment("dans une semaine", day(6)), Moment("dans deux mois", day(28, 2)),
        Moment("fin janvier", day(31)), Moment("lundi 11 janvier", day(11)), Moment("au plus tard samedi", day(2)),
        Moment("le mois prochain", day(1)), Moment("demain matin", tomorrow), Moment("demain après-midi", tomorrow),
    )
    private val hours = listOf(
        Moment("demain à 14h", tomorrow, LocalTime.of(14, 0)), Moment("lundi à 9h30", day(4), LocalTime.of(9, 30)),
        Moment("mardi à huit heures et demie", day(5), LocalTime.of(8, 30)), Moment("demain à midi", tomorrow, LocalTime.NOON),
        Moment("samedi vers 10h", day(2), LocalTime.of(10, 0)), Moment("à 20h", today, LocalTime.of(20, 0)), Moment("à 8h", tomorrow, LocalTime.of(8, 0)),
        Moment("le 20 janvier à 16 heures", day(20), LocalTime.of(16, 0)), Moment("demain à neuf heures moins le quart", tomorrow, LocalTime.of(8, 45)),
        Moment("demain soir à 8h", tomorrow, LocalTime.of(20, 0)), Moment("vendredi à dix-huit heures quinze", day(1), LocalTime.of(18, 15)),
        Moment("dans deux heures", today, LocalTime.of(19, 0)), Moment("dans 20 minutes", today, LocalTime.of(17, 20)),
        Moment("lundi à 7:45", day(4), LocalTime.of(7, 45)), Moment("jeudi à midi et demi", tomorrow, LocalTime.of(12, 30)),
    )

    /** Suivies de l'infinitif. */
    private val cues = listOf(
        "", "il faut ", "faut ", "il faudrait ", "il faudra ", "il va falloir ", "je dois ", "je devrais ", "on doit ", "on devrait ", "nous devons ",
        "je vais devoir ", "il faut absolument ", "il faut aussi ", "il me faut ", "j'aimerais ", "je voudrais ", "je veux ", "j'ai à ", "il me reste à ",
        "penser à ", "pense à ", "il faut penser à ", "il faut que je pense à ", "fais-moi penser à ", "à faire : ", "bon alors il faut ",
        "euh je dois ", "ok Cairn il faut ", "ajoute une tâche : ", "ajoute une action ", "crée un rappel pour ", "je pense qu'il faut ",
    )
    /** Suivies de « de » ou « d' ». */
    private val cuesDe = listOf(
        "rappelle-moi ", "rappelle moi ", "peux-tu me rappeler ", "tu peux me rappeler ", "n'oublie pas ", "ne pas oublier ", "il ne faut pas oublier ",
        "il ne faut pas que j'oublie ", "faut pas oublier ", "j'ai besoin ", "il est temps ", "s'il te plaît rappelle-moi ", "j'ai oublié ",
    )
    private val tasks = listOf(
        "appeler Paul", "envoyer le devis à Sophie", "payer la facture", "réserver le train", "ranger le garage", "écrire à Léa", "répondre au notaire",
        "rendre les livres", "prendre rendez-vous chez le dentiste", "faire la vaisselle", "sortir les poubelles", "changer les pneus", "arroser les plantes",
        "aller chercher le colis", "acheter un cadeau pour Tom", "nettoyer le four", "finir le rapport", "relire le contrat", "inscrire Léa au judo",
        "préparer la valise", "vérifier l'assurance", "imprimer les billets", "réparer le vélo", "passer à la pharmacie", "déposer le chèque", "peindre la porte",
        "tondre la pelouse", "choisir une école", "résilier l'abonnement", "remplir le dossier", "coudre un bouton", "faire réviser la voiture", "plier le linge",
        "descendre les cartons", "monter l'étagère", "trier les photos", "commander un taxi", "déclarer les impôts", "renouveler le passeport", "voir le banquier",
        "ouvrir un compte", "apprendre la leçon", "vendre le canapé", "mettre de l'essence", "relancer le client", "traduire la lettre", "tailler la haie",
        "s'inscrire à la piscine", "lui demander le code", "me renseigner sur les aides",
    )
    private val meetings = listOf(
        "dentiste", "rdv coiffeur", "rendez-vous chez le médecin", "réunion avec Sophie", "kiné", "cours de piano", "match de foot", "anniversaire de Tom",
        "concert", "visio avec l'équipe", "entretien annuel", "dîner chez Paul", "contrôle technique", "yoga", "cinéma avec Léa", "apéro chez Marc", "vétérinaire",
        "spectacle de Léa", "réunion parents-profs", "prise de sang",
    )

    private fun check(cases: List<Case>, content: (EntryForm) -> String = { it.title }) {
        val wrong = cases.mapNotNull { case ->
            val form = understand.understand(case.phrase, ItemSource.MANUAL, KitchenState(), devices = DEMO_HOME).let { it.forms.singleOrNull().takeIf { _ -> it.questions.isEmpty() } }
            val found = form?.let { Case(case.phrase, it.kind, content(it), it.date, it.time) }
            if (found == case) null else "$case\n    compris : $found"
        }
        assertTrue("${wrong.size} phrases sur ${cases.size} mal comprises\n" + wrong.take(60).joinToString("\n"), wrong.isEmpty())
    }

    private fun de(task: String) = if (task[0] in "aeiouyéèêh") "d'$task" else "de $task"
    private fun requests(task: String) = cues.map { it + task } + cuesDe.map { it + de(task) }
    private fun action(phrase: String, task: String, at: Moment?) = Case(phrase, EntryKind.ACTION, task.capitalized(), at?.date, at?.time)

    @Test fun `chaque tournure avec chaque demande, a tous les moments`() = check(buildList {
        val moments = listOf(null) + days + hours
        var turn = 0
        for (task in tasks) for (request in requests(task)) {
            val at = moments[turn++ % moments.size]
            add(action(listOfNotNull(request, at?.said).joinToString(" "), task, at))
        }
    })

    @Test fun `chaque moment se lit au debut comme a la fin`() = check((days + hours).flatMap { at ->
        tasks.flatMap { task -> listOf(action("$task ${at.said}", task, at), action("${at.said} il faut $task", task, at)) }
    })

    @Test fun `chaque repetition se lit au debut comme a la fin`() {
        val said = mapOf(
            "tous les lundis" to "Tous les lundis", "chaque mardi" to "Tous les mardis", "tous les mardis et vendredis" to "Tous les mardis et vendredis",
            "tous les jours" to "Tous les jours", "tous les matins" to "Tous les jours", "chaque soir" to "Tous les jours",
            "tous les deux jours" to "Tous les 2 jours", "toutes les deux semaines" to "Toutes les 2 semaines, le mercredi",
            "un jeudi sur deux" to "Toutes les 2 semaines, le jeudi", "une fois par semaine" to "Tous les mercredis",
            "le 5 de chaque mois" to "Tous les mois, le 5", "chaque premier lundi du mois" to "Tous les mois, le premier lundi",
            "tous les ans" to "Tous les ans", "tous les trois mois" to "Tous les 3 mois, le 30", "à chaque fin de mois" to "Tous les mois, le dernier jour",
        )
        val wrong = said.flatMap { (moment, label) ->
            tasks.flatMap { listOf("$it $moment", "$moment il faut $it", "$moment $it") }.mapNotNull { phrase ->
                val form = understand.understand(phrase, ItemSource.MANUAL, KitchenState(), devices = DEMO_HOME).forms.singleOrNull()
                val right = form?.kind == EntryKind.ACTION && form.repeat?.label() == label && form.date != null && tasks.any { it.capitalized() == form.title }
                if (right) null else "$phrase : ${form?.kind} ${form?.title} ${form?.date} ${form?.repeat?.label()}"
            }
        }
        assertTrue("${wrong.size} répétitions mal lues\n" + wrong.take(40).joinToString("\n"), wrong.isEmpty())
    }

    @Test fun `un rendez-vous a chaque heure`() = check(hours.flatMap { at ->
        meetings.flatMap { meeting ->
            val expected = meeting.capitalized()
            listOf("$meeting ${at.said}", "${at.said} $meeting", "j'ai $meeting ${at.said}", "ajoute dans mon agenda $meeting ${at.said}")
                .map { Case(it, EntryKind.EVENT, expected, at.date, at.time) }
        }
    })

    @Test fun `chaque aliment connu arrive dans les courses`() = check(
        FOODS.values.flatMap { food ->
            val name = food.name.lowercase()
            val some = when { name.endsWith("s") || name.endsWith("x") -> "des $name"; name[0] in "aeiouyéèêh" -> "de l'$name"; else -> "du $name" }
            val any = if (name[0] in "aeiouyéèêœ") "d'$name" else "de $name"
            listOf("acheter $some", "il faut $some", "il me faut $some", "on n'a plus $any", "ajoute $some à la liste", "penser à prendre $some demain", "j'ai besoin $any")
                .map { Case(it, EntryKind.SHOPPING, food.name.let(::foodKey)) }
        },
    ) { form -> shoppingFrom(form.text, emptyList()).let { it.present + it.gone }.joinToString(",") { it.food } }

    @Test fun `deux demandes sont separees`() {
        val wrong = tasks.indices.flatMap { i ->
            val (first, second) = tasks[i] to tasks[(i + 7) % tasks.size]
            listOf("il faut $first et $second", "$first puis $second", "$first, $second", "il faut $first il faut $second", "rappelle-moi ${de(first)} et ${de(second)}")
                .filter { phrase ->
                    understand.understand(phrase, ItemSource.MANUAL, KitchenState(), devices = DEMO_HOME).forms.map { it.kind to it.title } !=
                        listOf(first, second).map { EntryKind.ACTION to it.capitalized() }
                }
        }
        assertTrue("${wrong.size} mal séparées\n" + wrong.take(40).joinToString("\n"), wrong.isEmpty())
    }
}
