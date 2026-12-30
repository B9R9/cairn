package dev.cairn.agent.domains.kitchen

/** Quantités pour [people] personnes. */
data class Recipe(val name: String, val moment: Moment, val ingredients: List<Ingredient>, val people: Int)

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

internal fun proteinOf(ingredients: List<Ingredient>): Protein? = ingredients.firstNotNullOfOrNull { FOODS[it.food]?.protein }

private const val BOOK_PEOPLE = 4

/**
 * Plats simples, courants et peu chers, cuisinés le jour même. Pour 4 personnes ; les petits déjeuners sont pour la semaine.
 * L'aliment principal vient en premier : il sert à varier les protéines.
 */
internal val RECIPE_BOOK: List<Recipe> = listOf(
    Moment.DINNER to """
        Poulet à la crème et aux poireaux : 500 g poulet, 3 poireaux, 200 ml crème, 300 g riz, moutarde
        Soupe de poireaux et pommes de terre : 3 poireaux, 600 g pommes de terre, 100 ml crème, 4 tranches pain complet, bouillon
        Quiche aux poireaux : 4 œufs, 1 pâte brisée, 2 poireaux, 200 ml crème, 100 g fromage râpé
        Dhal de lentilles corail aux épinards : 300 g lentilles corail, 200 g épinards, 400 ml lait de coco, 300 g riz, 1 oignon, curry
        Curry de pois chiches aux épinards : 2 boîtes pois chiches, 200 g épinards, 400 ml lait de coco, 300 g riz, 1 oignon, curry
        Omelette aux champignons et salade : 8 œufs, 250 g champignons, 1 salade, 4 tranches pain complet
        Pâtes aux champignons et à la crème : 400 g pâtes, 250 g champignons, 200 ml crème, 1 oignon, parmesan
        Bolognaise aux légumes cachés : 400 g bœuf haché, 400 g spaghettis, 2 boîtes tomates concassées, 3 carottes, 1 oignon
        Chili aux haricots rouges : 2 boîtes haricots rouges, 1 boîte tomates concassées, 2 poivrons, 1 boîte maïs, 300 g riz, 1 oignon, cumin
        Chili au bœuf : 300 g bœuf haché, 1 boîte haricots rouges, 1 boîte tomates concassées, 1 poivron, 300 g riz, 1 oignon, cumin
        Tortillas au poulet et aux poivrons : 400 g poulet, 8 tortillas, 2 poivrons, 100 g fromage râpé, 1 oignon, paprika
        Saumon, brocoli et pommes de terre : 500 g saumon, 1 brocoli, 800 g pommes de terre, 1 citron
        Pâtes au saumon et au brocoli : 300 g saumon, 400 g pâtes, 1 brocoli, 200 ml crème
        Gratin de brocoli et pommes de terre : 1 brocoli, 800 g pommes de terre, 200 ml crème, 100 g fromage râpé, 4 œufs
        Poisson au four et ratatouille : 500 g colin, 2 courgettes, 2 poivrons, 1 boîte tomates concassées, 300 g riz, 1 oignon
        Parmentier de poisson : 500 g colin, 1 kg pommes de terre, 200 ml lait, 3 carottes, 100 g fromage râpé
        Shakshuka : 8 œufs, 2 boîtes tomates concassées, 2 poivrons, 1 oignon, 4 tranches pain complet, cumin
        Nouilles sautées au poulet : 400 g poulet, 250 g nouilles, 3 carottes, 1 brocoli, sauce soja
        Nouilles sautées au tofu : 300 g tofu, 250 g nouilles, 3 carottes, 1 chou, sauce soja
        Riz sauté aux œufs et petits pois : 5 œufs, 300 g riz, 200 g petits pois, 2 carottes, sauce soja
        Couscous aux légumes et pois chiches : 1 boîte pois chiches, 300 g couscous, 2 courgettes, 3 carottes, 1 boîte tomates concassées, cumin
        Boulettes de bœuf, purée et carottes : 500 g bœuf haché, 1 kg pommes de terre, 200 ml lait, 4 carottes, 1 œuf
        Soupe de courge et lentilles corail : 200 g lentilles corail, 1 courge, 200 ml lait de coco, 1 oignon, 4 tranches pain complet
        Poulet rôti aux légumes : 600 g poulet, 800 g pommes de terre, 4 carottes, 2 oignons, paprika
        Lentilles vertes aux carottes et œufs : 300 g lentilles vertes, 4 œufs, 4 carottes, 1 oignon, moutarde
        Gratin de pâtes aux courgettes : 400 g pâtes, 2 courgettes, 200 ml crème, 125 g mozzarella, 4 œufs
        Pizza maison aux champignons : 400 g farine, 1 boîte tomates concassées, 250 g mozzarella, 250 g champignons, levure
        Escalopes de dinde, champignons et riz : 500 g dinde, 250 g champignons, 200 ml crème, 300 g riz""",
    Moment.LUNCH to """
        Salade de pâtes au thon : 2 boîtes thon, 300 g pâtes, 3 tomates, 1 concombre, 1 boîte maïs
        Salade de riz aux œufs : 4 œufs, 250 g riz, 3 tomates, 1 concombre, 1 boîte maïs
        Pitas aux pois chiches et crudités : 1 boîte pois chiches, 4 pains pita, 1 concombre, 2 tomates, 1 pot yaourt nature
        Salade grecque et pain : 200 g feta, 1 concombre, 4 tomates, 4 tranches pain complet, huile d'olive
        Pommes de terre, thon et fromage blanc : 2 boîtes thon, 800 g pommes de terre, 250 g fromage blanc, 1 concombre
        Œufs brouillés aux épinards : 8 œufs, 200 g épinards, 4 tranches pain complet
        Croque-monsieur et salade : 4 tranches jambon, 8 tranches pain complet, 100 g fromage râpé, 1 salade
        Soupe de tomates et lentilles corail : 150 g lentilles corail, 2 boîtes tomates concassées, 1 oignon, 4 tranches pain complet
        Soupe de carottes au lait de coco : 6 carottes, 200 ml lait de coco, 1 oignon, 4 tranches pain complet, curry
        Quesadillas aux haricots rouges : 1 boîte haricots rouges, 8 tortillas, 100 g fromage râpé, 1 poivron
        Wraps au poulet et crudités : 300 g poulet, 4 tortillas, 1 salade, 2 tomates, 1 pot yaourt nature
        Taboulé aux pois chiches : 1 boîte pois chiches, 250 g couscous, 3 tomates, 1 concombre, 1 citron
        Salade de lentilles à la feta : 250 g lentilles vertes, 200 g feta, 2 carottes, 2 tomates, moutarde
        Pâtes aux petits pois et fromage frais : 300 g pâtes, 200 g petits pois, 150 g fromage frais
        Tartines à l'avocat et œufs : 4 œufs, 2 avocats, 8 tranches pain complet, 1 citron
        Quinoa, brocoli et feta : 250 g quinoa, 1 brocoli, 200 g feta, 1 citron
        Galettes de courgettes et yaourt : 3 œufs, 3 courgettes, 100 g farine, 1 pot yaourt nature
        Patates douces rôties et pois chiches : 1 boîte pois chiches, 800 g patates douces, 1 pot yaourt nature, paprika""",
    Moment.BREAKFAST to """
        Porridge aux pommes : 600 g flocons d'avoine, 2 l lait, 6 pommes, cannelle
        Porridge aux bananes : 600 g flocons d'avoine, 2 l lait, 7 bananes
        Muesli et yaourt : 700 g muesli, 4 pots yaourt nature, 6 bananes
        Tartines beurre et confiture : 28 tranches pain complet, 1 pot confiture, 250 g beurre
        Œufs et pain complet : 14 œufs, 28 tranches pain complet, 100 g beurre
        Fromage blanc aux fruits rouges : 1,5 kg fromage blanc, 500 g fruits rouges, 300 g flocons d'avoine
        Tartines fromage et concombre : 28 tranches pain complet, 300 g fromage, 2 concombres
        Tartines beurre de cacahuète et banane : 28 tranches pain complet, 1 pot beurre de cacahuète, 7 bananes""",
).flatMap { (moment, book) ->
    book.lines().filter { it.isNotBlank() }.map { line ->
        val (name, ingredients) = line.split(" : ")
        Recipe(name.trim(), moment, parseIngredients(ingredients), BOOK_PEOPLE)
    }
}
