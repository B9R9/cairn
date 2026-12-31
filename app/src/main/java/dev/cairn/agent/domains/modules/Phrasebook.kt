package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp

/** Une autre façon de dire ce que [app] comprend déjà. */
private class Turn(val app: MiniApp, val said: Regex, val means: String)

/** Le dictionnaire des tournures, dans `resources/modules/tournures.txt`. */
internal object Phrasebook {
    private val SHORT = mapOf(
        "{qui}" to "((?:mon |ma |notre )?\\p{L}[\\p{L}-]*(?: \\p{Lu}[\\p{L}-]+)?)", "{tel}" to PHONE, "{art}" to ARTICLE,
        "{jour}" to "(?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)",
        "{bete}" to "chat|chatte|chien|chienne|lapin|cheval|poney|hamster|furet|chaton|chiot",
        "{matiere}" to "maths?|mathématiques|français|histoire|géographie|géo|sciences|svt|physique|chimie|anglais|allemand|espagnol|finnois|suédois|musique|techno|philo",
        "{remede}" to "antibiotiques?|doliprane|paracétamol|ibuprofène|efferalgan|dafalgan|aspirine|sirop|vitamines?(?: \\p{Lu}\\d*)?|fer|magnésium|cortisone|ventoline|" +
            "amoxicilline|augmentin|pilule|gouttes|spasfon|smecta|antihistaminiques?|levothyrox|traitement|burana|panadol|médicaments?",
        "{vin}" to "bordeaux|bourgogne|chablis|chinon|sancerre|champagne|crémant|beaujolais|côtes|médoc|riesling|muscadet|rosé|gigondas|chianti|rioja",
    )

    private val turns: List<Turn> by lazy {
        var app = MiniApp.PEOPLE
        javaClass.getResource("/modules/tournures.txt")!!.readText().lines().mapNotNull { line ->
            if (line.startsWith("[")) app = MiniApp.valueOf(line.trim(' ', '[', ']'))
            if (line.startsWith("#") || " => " !in line) return@mapNotNull null
            val (said, means) = line.split(" => ")
            Turn(app, rx("^(?:" + SHORT.entries.fold(said) { text, (key, value) -> text.replace(key, value) } + ")$"), means)
        }
    }

    /** Les phrases équivalentes à [clause], avec l'app qui les comprendra peut-être. Une tournure peut en amener une autre. */
    fun others(clause: String, modules: List<Module>): Sequence<Pair<Module, String>> = modules.asSequence().flatMap { module ->
        sequence {
            var text = clause.trimEnd('.', '!', ' ')
            for (turn in turns) if (turn.app == module.app && turn.said.matches(text)) {
                text = turn.said.replace(text, turn.means).replace(SPACES, " ").trim()
                yield(module to text)
            }
        }
    }
    private val SPACES = Regex(" {2,}")

    /** « une heure et demie » devient « 1h30 » : les apps ne lisent que des chiffres. « dans une heure » est un moment, pas une durée. */
    fun durations(text: String): String = DURATIONS.fold(text) { said, (words, digits) -> words.replace(said, digits) }
    private val DURATIONS = listOf("une heure et demie" to "1h30", "deux heures et demie" to "2h30", "(?:trois quarts|3/4) d'heure" to "45 minutes", "une demi[- ]heure" to "30 minutes", "un quart d'heure" to "15 minutes", "(?:une petite|une bonne|une) heure" to "1h", "deux heures" to "2h")
        .map { (words, digits) -> rx("(?<!dans )(?<!\\p{L})d'(?=$words(?!\\p{L}))") to "de " to (rx("(?<!dans )(?<!\\p{L})$words(?!\\p{L})") to digits) }.flatMap { listOf(it.first, it.second) }
}
