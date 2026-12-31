package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.CHOICE
import dev.cairn.agent.domains.modules.FieldKind.DATE
import kotlin.math.roundToInt

private val PARTS = listOf("Haut", "Bas", "Robe", "Pull ou gilet", "Manteau ou veste", "Chaussures", "Accessoire")
private const val LIGHT = "Léger"
private const val MIDDLE = "Mi-saison"
private const val WARM = "Chaud"
private val GARMENT = CardType(
    "garderobe.vetement", "Vêtement", "Vêtements", listOf(
        Field("partie", "Catégorie", CHOICE, PARTS), Field("couleur", "Couleur"), Field("chaleur", "Chaleur", CHOICE, listOf(LIGHT, MIDDLE, WARM)),
        Field("pluie", "Va sous la pluie", CHOICE, listOf("Oui", "Non")), Field("porte", "Porté le", DATE), Field("a", "À qui"),
    ), titleLabel = "Vêtement", photo = true,
)

/** Garde-robe : les vêtements en photo, et une tenue selon la météo que Cairn connaît déjà. */
internal object WardrobeModule : Module(MiniApp.WARDROBE, listOf(GARMENT), "Ajoute mon pull bleu chaud à la garde-robe") {
    private val ADD = rx("^(?:(?:ajoute|range|mets|note) )?$ARTICLE(.+?) (?:à|dans) (?:la |ma )(?:garde-robe|penderie|armoire|dressing)$|^(?:garde-robe|penderie) ?:? (.+)$|^(?:j'ai (?:acheté|un nouveau|une nouvelle|de nouvelles|de nouveaux)|nouveau|nouvelle) $ARTICLE(.+)$")
    private val WORE = rx("^(?:j'ai mis|j'ai porté|je porte) (?:mon |ma |mes |le |la |les )(.+)$")
    private val KINDS = listOf(
        "Manteau ou veste" to word("manteaux?|vestes?|blousons?|doudounes?|parkas?|impers?|imperméables?|k-way|blazers?|trench"), "Pull ou gilet" to word("pulls?|gilets?|sweats?|cardigans?|polaires?|hoodies?"),
        "Chaussures" to word("chaussures?|baskets?|bottes?|bottines?|sandales?|escarpins?|mocassins?|tongs"), "Robe" to word("robes?|combinaisons?"),
        "Bas" to word("pantalons?|jeans?|shorts?|jupes?|leggings?|joggings?|bermudas?|chinos?"), "Haut" to word("t-shirts?|tee-shirts?|chemises?|chemisiers?|tops?|débardeurs?|polos?|blouses?|sous-pull"),
        "Accessoire" to word("écharpes?|bonnets?|gants|ceintures?|chapeaux?|casquettes?|foulards?|cravates?|sacs?"),
    )
    private val COLOR = word("noire?s?|blancs?|blanches?|bleue?s?|rouges?|verte?s?|jaunes?|roses?|grise?s?|beiges?|marrons?|bordeaux|violette?s?|orange|kaki|marine|crème|camel|dorée?s?|argentée?s?")

    internal fun garment(text: String): Card? {
        val part = KINDS.firstOrNull { it.second.containsMatchIn(text) }?.first ?: return null
        val warmth = when {
            word("chaude?s?|laine|fourrée?s?|doudounes?|hiver|polaires?|col roulé|bonnets?|gants|bottes").containsMatchIn(text) -> WARM
            word("légère?s?|léger|légers|lin|été|shorts?|sandales?|tongs|débardeurs?|t-shirts?|tee-shirts?|bermudas?").containsMatchIn(text) -> LIGHT
            else -> MIDDLE
        }
        val rain = if (word("imperméables?|impers?|k-way|parkas?|bottes?|bottines?|trench|de pluie").containsMatchIn(text)) "Oui" else null
        return Card(GARMENT.id, title(text.replace(word("chaude?s?|léger|légère"), "").replace(Regex("\\s+"), " "))).with("partie" to part, "couleur" to COLOR.find(text)?.value?.lowercase(), "chaleur" to warmth, "pluie" to rain)
    }

    override fun read(said: Said): Card? {
        if (said.asked) return null
        val text = said.clause.trimEnd('.', '!')
        ADD.groups(text)?.let { groups -> return garment(groups.first { it.isNotEmpty() }) }
        WORE.groups(said.rest)?.let { (what) -> return said.view.of(GARMENT).find { mentions(what, it.title) || mentions(it.title, what) }?.with("porte" to said.today) }
        return null
    }

    /** Une tenue pour [degrees] : ce qui a été porté récemment attend son tour. */
    internal fun outfit(view: ModuleView, degrees: Int, wet: Boolean): List<Card> {
        val fits = when { degrees >= 22 -> setOf(LIGHT); degrees >= 12 -> setOf(LIGHT, MIDDLE); degrees >= 5 -> setOf(MIDDLE, WARM); else -> setOf(WARM, MIDDLE) }
        fun pick(part: String, turn: Int = view.turn): Card? {
            val all = view.of(GARMENT).filter { it["partie"] == part }
            val good = all.filter { it["chaleur"].ifEmpty { MIDDLE } in fits }.ifEmpty { all }
            val dry = good.filter { !wet || it["pluie"] == "Oui" || part !in setOf("Manteau ou veste", "Chaussures") }.ifEmpty { good.filter { it["pluie"] != "Non" }.ifEmpty { good } }
            return dry.sortedWith(compareBy<Card> { it["porte"] }.thenBy { it.id }).let { if (it.isEmpty()) null else it[turn.mod(it.size)] }
        }
        val dress = pick("Robe").takeIf { view.turn % 2 == 1 || pick("Bas") == null }
        return listOfNotNull(
            dress, if (dress == null) pick("Haut") else null, if (dress == null) pick("Bas", view.turn / 2) else null,
            pick("Pull ou gilet").takeIf { degrees < 18 }, pick("Manteau ou veste").takeIf { degrees < 14 || wet }, pick("Chaussures"), pick("Accessoire").takeIf { degrees < 5 },
        )
    }

    private fun today(view: ModuleView): Highlight? {
        if (view.of(GARMENT).size < 2) return null
        val weather = view.weather
        val degrees = weather?.let { ((it.low + it.high) / 2 + it.temperature) / 2 }?.roundToInt()
        val wet = weather != null && (weather.rainChance ?: 0) >= 50
        val clothes = outfit(view, degrees ?: 15, wet)
        if (clothes.isEmpty()) return null
        val why = if (weather == null) "Choisis ta ville dans Réglages > Météo pour une tenue adaptée au temps." else weather.summary()
        return Highlight("Aujourd'hui", listOf(clothes.joinToString(" + ") { it.title }, why), listOf(
            HighlightAction("Je la porte", Does.Save(clothes.map { it.with("porte" to view.today) })), HighlightAction("Une autre", Does.Next),
        ))
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val forgotten = view.of(GARMENT).filter { it.createdAt > 0 && (it.date("porte") ?: java.time.Instant.ofEpochMilli(it.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()) < view.today.minusMonths(6) }
        return listOfNotNull(today(view), Highlight("Pas portés depuis six mois", forgotten.take(4).map { it.title }).takeIf { forgotten.isNotEmpty() })
    }

    override fun answer(question: String, view: ModuleView): String? =
        if (!Regex("(?:je mets|m'habille|mettre aujourd|quelle tenue|comment .*habill)").containsMatchIn(question)) null
        else today(view)?.lines?.joinToString("\n") ?: "Ajoute d'abord quelques vêtements dans Garde-robe."
}
