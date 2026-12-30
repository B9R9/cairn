package dev.cairn.agent.domains.kitchen

/** Quantités et étapes pour [people] personnes. */
data class Recipe(
    val name: String,
    val moment: Moment,
    val ingredients: List<Ingredient>,
    val people: Int,
    val steps: List<String> = emptyList(),
    val minutes: Int? = null,
)

internal enum class Protein { EGG, LEGUME, FISH, POULTRY, MEAT, TOFU }

internal class Food(val name: String, val aisle: Aisle, val finnish: String, val perishable: Boolean, val protein: Protein?, val aliases: List<String>)

/** Autres mots finnois lus sur les tickets, abrégés ou au radical quand la fin change (« tomaatit »). */
internal val RECEIPT_WORDS: Map<String, List<String>> = mapOf(
    "Œufs" to "muna, munia", "Lait" to "maitojuoma", "Crème" to "kerma, vispikerma, kuohukerma", "Beurre" to "voita, oivariini",
    "Poulet" to "broileri, kana, kanan, fileesuikale", "Dinde" to "kalkkuna", "Bœuf haché" to "jauheliha", "Saumon" to "lohi, kirjolohi",
    "Colin" to "seiti", "Jambon" to "kinkku, kinkkuleikkele", "Saucisses" to "makkara, nakkeja", "Tomates" to "tomaat",
    "Pommes de terre" to "perunoita", "Champignons" to "sieni, herkkusien", "Salade" to "jaavuorisalaatti, rucola",
    "Pain" to "patonki, sampyla, paahtoleipa", "Pain complet" to "taysjyvapaahto, kauraleipa", "Pain de seigle" to "ruis, ruispala",
    "Fromage" to "edam, gouda, emmental, juustoviipale, juustosiivu", "Fromage râpé" to "raaste, pizzajuusto", "Fromage blanc" to "rahka",
    "Yaourt nature" to "jogurtti, jugurtti, turkkilainen", "Pâtes" to "makaroni, penne, fusilli, tagliatelle", "Farine" to "jauho",
    "Flocons d'avoine" to "kaurahiutal", "Muesli" to "mysli, granola", "Pois chiches" to "kikhern", "Petits pois" to "hernet, herneet",
    "Lentilles vertes" to "linssi, linssit", "Haricots blancs" to "papu, pavut", "Tomates concassées" to "murska",
    "Riz" to "basmati, jasmiini", "Tortillas" to "tortillalei, vehnatortilla", "Jus" to "tuoremehu", "Oranges" to "appelsiin",
    "Bonbons" to "makeis", "Eau gazeuse" to "vichy, kivennaisve", "Papier toilette" to "wc paperi, vessapaperi",
    "Lait de coco" to "kookosmait", "Chips" to "perunalast, sipsi", "Glace" to "jaatel", "Frites" to "ranskanperun",
    "Biscuits" to "keksej", "Brocoli" to "parsakaal", "Chou" to "keraakaali", "Avocats" to "avocado", "Couches" to "vaipat",
    "Moutarde" to "sinapp", "Poivre" to "mustapippur", "Riz rond" to "puuroriis", "Sacs poubelle" to "jatesakki",
).mapValues { (_, words) -> words.split(", ") }

/** Aliments connus : leur rayon, leur nom en finnois pour Prisma, et s'il faut les finir vite (« ! »). */
internal val RECEIPT_FOODS: Map<String, Food> = foods(mapOf(
    Aisle.PRODUCE to """
        Oignons=sipuli; Ail=valkosipuli; Carottes=porkkana; Pommes de terre=peruna; Patates douces=bataatti
        Poireaux=purjo!; Épinards=pinaatti!; Brocoli=parsakaali!; Courgettes=kesäkurpitsa!; Tomates=tomaatti!
        Poivrons=paprika!; Champignons=herkkusieni!; Chou=valkokaali!; Courge=myskikurpitsa!; Concombre=kurkku!
        Salade=salaatti!; Citrons=sitruuna; Pommes=omena; Bananes=banaani!; Avocats=avokado!; Gingembre=inkivääri
        Persil=persilja!; Poires=päärynä!; Oranges=appelsiini; Mandarines=mandariini; Fraises=mansikka!; Myrtilles=mustikka!
        Raisin=viinirypäle!; Betteraves=punajuuri""",
    Aisle.MEAT to """
        Poulet=broilerin fileesuikale!/POULTRY; Dinde=kalkkunan filee!/POULTRY; Bœuf haché=naudan jauheliha!/MEAT
        Saumon=lohifilee!/FISH; Colin=seitifilee!/FISH; Jambon=keittokinkku!/MEAT; Saucisses=nakki!/MEAT; Bacon=pekoni!/MEAT""",
    Aisle.FRESH to """
        Œufs=kananmuna/EGG; Lait=maito; Crème=ruokakerma!; Beurre=voi; Fromage râpé=juustoraaste!; Feta=feta!
        Mozzarella=mozzarella!; Yaourt nature=maustamaton jogurtti!; Fromage blanc=maitorahka!; Tofu=tofu!/TOFU
        Fromage frais=tuorejuusto!; Parmesan=parmesaani; Pâte brisée=piirakkataikina!; Fromage=juusto
        Yaourt aux fruits=hedelmäjogurtti!""",
    Aisle.GROCERY to """
        Riz=riisi; Pâtes=pasta; Spaghettis=spagetti; Nouilles=nuudeli; Couscous=couscous; Quinoa=kvinoa; Farine=vehnäjauho
        Lentilles corail=punaiset linssit/LEGUME; Lentilles vertes=vihreät linssit/LEGUME; Pois chiches=kikherne/LEGUME
        Haricots rouges=kidneypapu/LEGUME; Haricots blancs=valkoiset pavut/LEGUME; Thon=tonnikala/FISH; Maïs=maissi
        Tomates concassées=tomaattimurska; Lait de coco=kookosmaito; Bouillon=kasvisliemikuutio; Sauce soja=soijakastike
        Huile d'olive=oliiviöljy; Moutarde=sinappi; Curry=curry; Cumin=juustokumina; Paprika=paprikajauhe; Cannelle=kaneli
        Sel=suola; Poivre=mustapippuri; Sucre=sokeri; Levure=leivinjauhe; Pain complet=täysjyväleipä; Pain=leipä
        Tortillas=tortilla; Pains pita=pitaleipä; Flocons d'avoine=kaurahiutale; Muesli=mysli; Miel=hunaja; Confiture=hillo
        Raisins secs=rusina; Beurre de cacahuète=maapähkinävoi; Café=kahvi; Thé=tee; Riz rond=puuroriisi
        Chocolat=suklaa; Biscuits=keksi; Chips=perunalastu; Jus d'orange=appelsiinimehu; Jus=mehu; Pain de seigle=ruisleipä
        Ketchup=ketsuppi; Mayonnaise=majoneesi; Huile de colza=rypsiöljy; Amandes=manteli; Bonbons=karkki; Eau gazeuse=kivennäisvesi""",
    Aisle.FROZEN to "Petits pois=herne; Fruits rouges=marjasekoitus; Glace=jäätelö; Frites=ranskanperuna",
    Aisle.OTHER to """
        Papier toilette=wc-paperi; Essuie-tout=talouspaperi; Savon=saippua; Shampoing=shampoo; Dentifrice=hammastahna
        Lessive=pyykinpesuaine; Liquide vaisselle=astianpesuaine; Couches=vaippa; Sacs poubelle=roskapussi""",
))

/** Tous les aliments connus, avec ceux qui ne sont reconnus que dans une phrase. */
internal val FOODS: Map<String, Food> = foods(SPOKEN_FOODS) + RECEIPT_FOODS

private fun foods(aisles: Map<Aisle, String>): Map<String, Food> = aisles.entries.flatMap { (aisle, foods) ->
    foods.split(';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { entry ->
        val (name, rest) = entry.split('=')
        val protein = rest.substringAfter('/', "").ifEmpty { null }?.let(Protein::valueOf)
        val finnish = rest.substringBefore('/')
        Food(name, aisle, finnish.removeSuffix("!"), finnish.endsWith("!"), protein, RECEIPT_WORDS[name].orEmpty())
    }
}.associateBy { foodKey(it.name) }

private const val BOOK_PEOPLE = 4

/** Une recette du livre. [recipe] porte le premier de ses [moments]. */
internal class BookRecipe(
    val recipe: Recipe,
    val moments: Set<Moment>,
    /** Combinaison écrite par une règle, et non une recette du livre. */
    val combined: Boolean,
    /** Famille de plat (« soupe », « gratin »), pour varier. */
    val kind: String,
    val facts: List<FoodFacts>,
) {
    val key = foodKey(recipe.name)
    val traits = facts.flatMapTo(HashSet()) { it.contains }
    /** [wanted] si le plat s'y prête, sinon son moment habituel. */
    fun at(wanted: Moment) = if (wanted in moments) wanted else recipe.moment
}

private val MOMENTS = mapOf('s' to Moment.DINNER, 'm' to Moment.LUNCH, 'p' to Moment.BREAKFAST, 'd' to Moment.DESSERT)

/** Le livre, écrit par tools/coursy/export.js. Long à lire : CairnApp le prépare en arrière-plan. */
internal val RECIPE_BOOK: List<BookRecipe> by lazy {
    val texts = HashMap<String, String>()
    bookLines("recettes.txt") { f ->
        val quantities = f[5].split(',').map { it.substringBefore(' ') to it.substringAfter(' ', "").toDoubleOrNull() }
        val facts = quantities.map { FACTS_BY_ID.getValue(it.first) }
        val ingredients = quantities.mapIndexed { i, (_, quantity) ->
            facts[i].ingredient(quantity?.takeUnless { facts[i].cupboard })
        }
        val at = f[1].map(MOMENTS::getValue)
        val recipe = Recipe(f[0], at.first(), ingredients, BOOK_PEOPLE, f[6].split('/').map { step -> texts.getOrPut(step.trim()) { step.trim() } }, f[2].toInt())
        BookRecipe(recipe, at.toSet(), f[3].isNotEmpty(), f[4], facts)
    }
}

private val BOOK_BY_KEY by lazy { RECIPE_BOOK.associateBy { it.key } }

internal fun bookRecipe(name: String): BookRecipe? = BOOK_BY_KEY[foodKey(name)]

internal fun <T> bookLines(file: String, read: (List<String>) -> T): List<T> =
    checkNotNull(BookRecipe::class.java.getResourceAsStream("/coursy/$file")) { "Livre absent : $file" }
        .bufferedReader().useLines { lines -> lines.filter { it.isNotEmpty() }.map { read(it.split('|')) }.toList() }

/** Les étapes parlent en g, cl et l pour les personnes de la recette : ramenées à [to] personnes. */
internal fun scaleSteps(steps: List<String>, from: Int, to: Int): List<String> = if (from == to) steps else steps.map { step ->
    STEP_QUANTITY.replace(step) { m ->
        val (number, unit) = m.destructured
        val grain = when (unit) { "g" -> 10.0; "cl" -> 5.0; else -> 0.1 }
        val exact = number.replace(',', '.').toDouble() * to / from
        "${decimal(maxOf(grain, Math.round(exact / grain) * grain))} $unit"
    }
}
private val STEP_QUANTITY = Regex("(\\d+(?:,\\d+)?) (kg|g|cl|l)(?!\\p{L})")

/** La recette de la famille d'abord, puis celle du livre. */
internal fun findRecipe(name: String, state: KitchenState): Recipe? {
    val key = foodKey(name)
    return state.meals.filter { it.base.isNotEmpty() && foodKey(it.name) == key }.maxByOrNull { it.id }?.asRecipe() ?: bookRecipe(name)?.recipe
}

fun prepareRecipes() { bookRecipe("") }
