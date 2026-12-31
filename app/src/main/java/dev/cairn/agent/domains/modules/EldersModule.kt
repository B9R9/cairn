package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.PHONE as PHONE_FIELD

private val ELDER = CardType(
    "aines.proche", "Proche à appeler", "Proches", listOf(Field("phone", "Téléphone", PHONE_FIELD), Field("appel", "Dernier échange", DATE), Field("aide", "Qui l'aide")), unique = true,
)
private val HELP = CardType(
    "aines.aide", "Rappel ou passage", "Rappels et passages", listOf(Field("proche", "Pour"), Field("heure", "Heure"), Field("qui", "Qui passe")), titleLabel = "Quoi", due = "Le", repeats = true, checkable = true,
)

/** Proches âgés : prendre des nouvelles, les passages, et un écran à très gros boutons. */
internal object EldersModule : Module(MiniApp.ELDERS, listOf(ELDER, HELP), "J'ai appelé Mamie") {
    private const val KIN = "mamie|papi|papy|mémé|pépé|mémère|pépère|mamy|maman|papa|grand-mère|grand-père|mon père|ma mère|ma grand-mère|mon grand-père|ma tante|mon oncle"
    private val CALLED = rx("^(?:j'ai|on a) (?:appelé|eu|vu|téléphoné à|parlé à|rendu visite à) ($KIN)(?: au téléphone)?$")
    private val VISIT = rx("^(?:(?:l'infirmière|l'aide à domicile|l'aide-soignante|la femme de ménage|le kiné|\\p{Lu}\\p{L}+) (?:passe|vient)) chez ($KIN)$")

    override fun read(said: Said): Card? {
        CALLED.groups(said.rest)?.let { return Card(ELDER.id, bare(it[0])).with("appel" to minOf(said.date ?: said.today, said.today)) }
        if (said.repeat != null || said.date != null) VISIT.groups(said.rest)?.let {
            return Card(HELP.id, title(said.rest.replace(rx(" chez .+$"), "")), due = said.date, repeat = said.repeat).with("proche" to bare(it[0]), "heure" to said.time)
        }
        return null
    }

    override fun answer(question: String, view: ModuleView): String? {
        if (!Regex("quand .*(?:appele|vu)|dernier appel|nouvelles").containsMatchIn(question)) return null
        return view.of(ELDER).firstOrNull { mentions(question, it.title) }?.let { "Dernier échange avec ${it.title} : ${it.date("appel")?.let { day -> inDays(day, view.today) } ?: "pas noté"}." }
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val visits = view.open(HELP).filter { it.due?.let { day -> day <= view.today.plusDays(2) } == true }.sortedBy { it.due }
        return listOfNotNull(
            Highlight("Bientôt", visits.map { "${it.title}${it["proche"].let { who -> if (who.isEmpty()) "" else " chez $who" }}, ${inDays(maxOf(it.due!!, view.today), view.today)} ${it["heure"]}".trim() }).takeIf { visits.isNotEmpty() },
        ) + view.of(ELDER).sortedBy { it["appel"] }.take(3).map { elder ->
            Highlight(elder.title, listOf(elder.date("appel")?.let { "Dernier échange ${inDays(it, view.today)}" } ?: "Aucun échange noté"), listOfNotNull(
                elder["phone"].ifEmpty { null }?.let { HighlightAction("Appeler", Does.Open(callLink(elder.title, it))) },
                HighlightAction("On s'est parlé", Does.Save(elder.with("appel" to view.today))),
            ))
        } + Highlight("Écran simple", listOf("De très gros boutons pour appeler et voir la journée, à ouvrir sur le téléphone d'un proche."), listOf(HighlightAction("Ouvrir", Does.Simple)))
    }
}

internal fun callLink(name: String, phone: String) = QuickLink("Appeler $name", "tel:" + phone.filter { it.isDigit() || it == '+' })
internal fun elders(cards: List<Card>) = cards.filter { it.type == ELDER.id && it["phone"].isNotEmpty() }
