package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.FieldKind.DATE
import dev.cairn.agent.domains.modules.FieldKind.NUMBER
import dev.cairn.agent.shared.ui.SkyMood
import java.time.LocalDate

private val DOCUMENT = CardType(
    "papiers.document", "Document", "Documents", listOf(Field("montant", "Montant", NUMBER, unit = "€"), Field("rangement", "Où est l'original")),
    due = "Valable jusqu'au", remindDays = 30, photo = true,
)
private val VEHICLE = CardType(
    "papiers.vehicule", "Entretien d'un véhicule", "Véhicules", listOf(Field("vehicule", "Véhicule"), Field("km", "Kilométrage", NUMBER, unit = "km"), Field("prix", "Prix", NUMBER, unit = "€")),
    titleLabel = "Quoi", due = "À faire le", remindDays = 14, repeats = true, checkable = true, photo = true,
)
private val OBJECT = CardType(
    "papiers.objet", "Objet et garantie", "Objets et garanties", listOf(Field("prix", "Valeur", NUMBER, unit = "€"), Field("achat", "Acheté le", DATE), Field("magasin", "Magasin")),
    due = "Fin de garantie", remindDays = 30, photo = true, unique = true,
)
private val WORKER = CardType(
    "papiers.prestataire", "Prestataire", "Prestataires", listOf(Field("metier", "Métier"), Field("phone", "Téléphone", FieldKind.PHONE), Field("prix", "Dernier prix", NUMBER, unit = "€")), unique = true,
)
private val ANIMAL = CardType(
    "papiers.animal", "Soin d'un animal", "Animaux", listOf(Field("animal", "Animal"), Field("prix", "Prix", NUMBER, unit = "€")),
    titleLabel = "Soin", due = "À faire le", remindDays = 7, repeats = true, checkable = true, photo = true,
)
private val GARDEN = CardType("papiers.jardin", "Travail au jardin", "Jardin", titleLabel = "Quoi", due = "À faire le", repeats = true, checkable = true)

/** Papiers et entretien : ce qui expire, ce qui s'entretient, et qui appeler. */
internal object PapersModule : Module(MiniApp.PAPERS, listOf(DOCUMENT, VEHICLE, OBJECT, WORKER, ANIMAL, GARDEN), "La voiture passe au contrôle en mai") {
    private const val PAPER = "passeport|carte d'identité|carte nationale d'identité|permis(?: de conduire)?|titre de séjour|carte vitale|carte bancaire|carte européenne|visa|" +
        "abonnement|contrat|assurance|mutuelle|bail|licence|carte de transport|attestation|certificat"
    private val EXPIRES = rx("^$ARTICLE((?:$PAPER)(?: .+?)?) (?:expire|périme|est valable|est valide|se termine|finit|s'arrête|est à renouveler|arrive à échéance)(?: (?:jusqu'(?:au|en|à)|le|en|fin))?$")
    private const val CAR = "voiture|auto|moto|scooter|camion|camionnette|camping-car|caravane|remorque|vélo|gravel|trottinette"
    private const val CARE = "contrôle technique|contrôle|vidange|révision|assurance|vignette|pneus(?: (?:neige|hiver|été))?|freins|batterie|courroie|plaquettes|climatisation|entretien"
    private val CAR_FIRST = rx("^$ARTICLE($CAR) (?:passe|est|va|a rendez-vous)(?: à)? ?(?:au |en |à la |pour le |pour la )?($CARE)$")
    private val CARE_FIRST = rx("^$ARTICLE($CARE) (?:de la |du |de l'|des |de ma |de mon )($CAR)(?: (?:est|c'est|tombe|à faire|à refaire))?(?: (?:en|le|pour|avant))?$")
    private val CARE_ALONE = rx("^$ARTICLE(contrôle technique|vidange)(?: (?:est|c'est|tombe|à faire|à refaire))?(?: (?:en|le|pour|avant))?$")
    private val WARRANTY = rx("^(?:la )?garantie (?:de la |du |de l'|des |de )(.+?) (?:est de |dure |: ?|de )?(\\d{1,2}) (ans?|mois)$")
    private val GUARANTEED = rx("^$ARTICLE(.+?) est (?:sous garantie|garantie?s?)(?: pour| pendant)? (\\d{1,2}) (ans?|mois)$")
    private const val TRADE = "plombier|électricien|chauffagiste|serrurier|peintre|maçon|menuisier|couvreur|jardinier|ramoneur|garagiste|mécanicien|vétérinaire|" +
        "femme de ménage|assureur|comptable|notaire|déménageur|carreleur|nounou|baby-sitter|baby-sitteur"
    private val WORKER_IS = rx("^$ARTICLE($TRADE)(?: (?:c'est|est|s'appelle)|,|:| :)? (?:(?:le |au )?($PHONE)|(.+?)(?:,? (?:le |au )?($PHONE))?)$")
    private val WORKER_NUMBER = rx("^(?:le )?(?:numéro|téléphone) (?:du |de la |de l'|de mon |de ma )($TRADE),? ?(?:est|c'est|:)?(?: le)? ?($PHONE)$")
    private const val PET = "chat|chatte|chien|chienne|lapin|cheval|poney|hamster|cochon d'inde|poules?|perroquet|furet|chaton|chiot"
    private val PET_CARE = rx("^$ARTICLE(vaccins?|rappel de vaccin|vermifuge|antipuces?|anti-puces|antiparasitaire|toilettage|croquettes|stérilisation|litière) (?:de la |du |de l'|des |de mon |de ma |pour le |pour la |de |d')($PET|(?!grippe|tétanos|covid|rougeole|coqueluche|hépatite|méningite|zona|rage|dtp|ror)\\p{L}+)(?: (?:est|c'est|à faire))?(?: (?:en|le|pour|avant))?$")
    private val GARDEN_WORK = rx("^(?:il faut )?((?:tondre|tailler|arroser|semer|planter|désherber|ramasser|traiter|rentrer|ratisser) (?:.*)(?:haies?|pelouse|gazon|rosiers?|jardin|potager|tomates|arbres?|feuilles|fruitiers|géraniums|oliviers?|massifs?))$")

    override fun read(said: Said): Card? {
        val whole = said.clause.trimEnd('.', '!')
        WORKER_NUMBER.groups(whole)?.let { (trade, phone) -> return Card(WORKER.id, bare(trade)).with("metier" to trade.lowercase(), "phone" to phone) }
        if (!said.asked && said.date == null) WORKER_IS.groups(whole)?.let { (trade, only, name, phone) ->
            val named = personName(name, said.view)
            if (only.isNotEmpty() || named != null) return Card(WORKER.id, named ?: bare(trade)).with("metier" to trade.lowercase(), "phone" to only.ifEmpty { phone })
        }
        (WARRANTY.groups(whole) ?: GUARANTEED.groups(whole))?.let { (what, count, unit) ->
            val end = if (unit.startsWith("m", true)) said.today.plusMonths(count.toLong()) else said.today.plusYears(count.toLong())
            return Card(OBJECT.id, bare(what), due = end).with("achat" to said.today)
        }
        // Avec une heure, c'est un rendez-vous ; sans date, rien à rappeler.
        if (said.date == null || said.time != null) return null
        if (said.repeat != null) GARDEN_WORK.groups(said.rest)?.let { return Card(GARDEN.id, title(it[0]), due = said.date, repeat = said.repeat) }
        if (said.asked) return null
        EXPIRES.groups(said.rest)?.let { return Card(DOCUMENT.id, bare(it[0]), due = said.date) }
        CAR_FIRST.groups(said.rest)?.let { (car, care) -> return vehicle(care, car, said) }
        CARE_FIRST.groups(said.rest)?.let { (care, car) -> return vehicle(care, car, said) }
        CARE_ALONE.groups(said.rest)?.let { return vehicle(it[0], "voiture", said) }
        PET_CARE.groups(said.rest)?.let { (care, pet) -> return Card(ANIMAL.id, title(care), due = said.date, repeat = said.repeat).with("animal" to pet) }
        return null
    }

    private fun vehicle(care: String, car: String, said: Said) =
        Card(VEHICLE.id, title(if (care.equals("contrôle", true)) "contrôle technique" else care), due = said.date, repeat = said.repeat).with("vehicule" to car.lowercase())

    override fun answer(question: String, view: ModuleView): String? {
        if (!Regex("^(?:c'est quand|quand|jusqu'a quand|est-ce que|mon|ma|le|la)").containsMatchIn(question)) return null
        val card = view.cards.firstOrNull { it.type in setOf(DOCUMENT.id, VEHICLE.id, OBJECT.id, ANIMAL.id) && it.due != null && !it.done && (mentions(question, it.title) || mentions(question, it.title.substringBefore(' '))) } ?: return null
        return "${card.title} : ${card.line(view.today)}"
    }

    override fun highlights(view: ModuleView): List<Highlight> {
        val soon = view.cards.filter { card -> types.any { it.id == card.type } && !card.done && card.nextDue(view.today)?.let { it in view.today..view.today.plusDays(90) } == true }
            .sortedBy { it.nextDue(view.today) }
        val value = view.of(OBJECT).mapNotNull { it.number("prix") }.sum()
        val wet = view.weather?.mood in setOf(SkyMood.RAIN, SkyMood.STORM)
        val watering = view.open(GARDEN).any { it.title.startsWith("Arroser", true) && it.due?.let { day -> day <= view.today } == true }
        return listOfNotNull(
            Highlight("Dans les trois mois", soon.take(4).map { "${it.title}${it["vehicule"].ifEmpty { it["animal"] }.let { of -> if (of.isEmpty()) "" else " ($of)" }}, ${inDays(it.nextDue(view.today)!!, view.today)}" }).takeIf { soon.isNotEmpty() },
            Highlight("Jardin", listOf("Il pleut aujourd'hui : l'arrosage peut attendre.")).takeIf { wet && watering },
            Highlight("Pour l'assurance", listOf("${view.of(OBJECT).size} objets notés, ${euros(value)} au total")).takeIf { value > 0 && view.of(OBJECT).size > 1 },
        )
    }

    override fun readPhoto(card: Card, lines: List<String>, today: LocalDate): Card {
        val dates = printedDates(lines)
        val price = printedPrices(lines).maxOrNull()
        val read = card.copy(title = card.title.ifBlank { printedTitle(lines).orEmpty() }, due = card.due ?: dates.filter { it > today }.maxOrNull())
        return when (card.type) {
            DOCUMENT.id -> read.with("montant" to read["montant"].ifEmpty { price })
            OBJECT.id -> read.with("prix" to read["prix"].ifEmpty { price }, "achat" to read["achat"].ifEmpty { dates.filter { it <= today }.maxOrNull() })
            else -> read.with("prix" to read["prix"].ifEmpty { price })
        }
    }
}
