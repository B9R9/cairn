package dev.cairn.agent.domains.kitchen

import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ce qui vient de se passer. [undo] : l'état d'avant. [rate] : repas à noter tout de suite. */
data class KitchenMessage(val text: String, val undo: KitchenState? = null, val rate: String? = null)

/** Repas, liste et placard. À utiliser sur le thread principal. */
class ManageKitchen(
    private val store: KitchenStore,
    private val random: Random = Random.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(store.load() ?: KitchenState())
    val state: StateFlow<KitchenState> = _state.asStateFlow()

    private val _message = MutableStateFlow<KitchenMessage?>(null)
    val message: StateFlow<KitchenMessage?> = _message.asStateFlow()

    private fun change(next: KitchenState, text: String? = null, rate: String? = null) {
        val before = _state.value
        _state.value = next
        _message.value = text?.let { KitchenMessage(it, before, rate) }
        if (!store.save(next)) _message.value = KitchenMessage("L'enregistrement a échoué : libère de la place sur le téléphone.")
    }

    private fun say(text: String) { _message.value = KitchenMessage(text) }
    fun dismiss() { _message.value = null }
    fun undo() { _message.value?.undo?.let { change(it) } }

    // Repas

    /** Renvoie faux si le texte est à compléter. */
    fun addRecipe(text: String, moment: Moment): Boolean {
        val s = _state.value
        val (name, written) = parseRecipe(text, s.known())
        if (name.isBlank()) return false
        if (written.isNotEmpty()) {
            val recipe = Recipe(name, moment, written, s.people)
            change(s.plan(listOf(recipe)), "${recipe.name} est au menu, la liste est à jour." + warning(s, recipe))
            return true
        }
        val exact = findRecipe(name, s)
        if (exact != null) return !refusedForAllergy(s, exact) && planOne(s, exact)
        val near = searchBook(s, name).let { found -> found.find { moment in it.moments } ?: found.firstOrNull() }
        if (near != null) return planOne(s, near.recipe)
        say("Je ne connais pas « $name ». Écris ses ingrédients après deux points : « Quiche : 4 œufs, 20 cl de crème ».")
        return false
    }

    private fun planOne(s: KitchenState, recipe: Recipe): Boolean {
        change(s.plan(listOf(recipe)), "${recipe.name} est au menu, la liste est à jour.")
        return true
    }

    fun planRecipe(recipe: Recipe) {
        val s = _state.value
        if (!refusedForAllergy(s, recipe)) planOne(s, recipe)
    }

    private fun refusedForAllergy(s: KitchenState, recipe: Recipe): Boolean {
        val alerts = s.rules.alerts(recipe.name, recipe.ingredients)
        if (alerts.isNotEmpty()) say("${recipe.name} : pas ajouté à cause d'une allergie, ${alerts.text()}.")
        return alerts.isNotEmpty()
    }

    private fun warning(s: KitchenState, recipe: Recipe): String =
        s.rules.alerts(recipe.name, recipe.ingredients).let { if (it.isEmpty()) "" else " Attention, allergie : ${it.text()}." }

    private fun warning(s: KitchenState, items: Collection<Ingredient>): String =
        items.mapNotNull { item -> s.rules.alerts(item.name).takeIf { it.isNotEmpty() }?.let { "${item.name} ${it.text()}" } }
            .let { if (it.isEmpty()) "" else " Attention, allergie : ${it.joinToString(". ")}." }

    private fun KitchenState.plan(recipes: List<Recipe>, day: LocalDate? = null): KitchenState {
        val first = (meals.maxOfOrNull { it.id } ?: 0) + 1
        return copy(meals = meals + recipes.mapIndexed { i, r ->
            Meal(first + i, r.name, r.moment, people, r.ingredients, r.people, day = day, baseSteps = r.steps, minutes = r.minutes)
        })
    }

    /** Pour un repas noté sans recette. Renvoie faux si aucun ingrédient n'est lu. */
    fun setIngredients(id: Long, text: String): Boolean {
        val s = _state.value
        val meal = s.meals.find { it.id == id } ?: return false
        val items = parseIngredients(text, s.known())
        if (items.isEmpty()) return false
        val next = meal.copy(base = items, basePeople = meal.people)
        change(s.copy(meals = s.meals.map { if (it.id == id) next else it }), "${meal.name} : la liste est à jour." + warning(s, next.asRecipe()))
        return true
    }

    // Notes

    /** Range une note prise ailleurs dans Cairn. Renvoie un message d'erreur, ou null. */
    fun addNote(target: KitchenTarget, text: String, day: LocalDate? = null): String? {
        val s = _state.value
        when (target) {
            KitchenTarget.LIST -> {
                val (wanted, gone) = shoppingFrom(text, s.known())
                val items = (wanted + gone).associateBy { it.key }
                if (items.isEmpty()) return "Je ne lis aucun article dans cette note."
                val finished = gone.map { it.food }.toSet()
                change(
                    s.copy(
                        extras = s.extras.filter { it.key !in items } + items.values,
                        stock = s.stock.filter { it.food !in finished }, cart = s.cart - items.keys,
                    ),
                    items.values.joinToString { it.name } + " : sur la liste." + warning(s, items.values),
                )
            }
            KitchenTarget.PANTRY -> if (!takeStock(stockText(text))) return "Je ne lis aucun article dans cette note."
            KitchenTarget.MEAL -> {
                val meal = mealFrom(text, s.known()) ?: return "Je ne lis pas de plat dans cette note."
                val book = findRecipe(meal.name, s)
                val recipe = if (meal.ingredients.isEmpty() && book != null) book.copy(moment = meal.moment)
                else Recipe(meal.name, meal.moment, meal.ingredients, s.people)
                change(s.plan(listOf(recipe), day), "${recipe.name} est au menu." + warning(s, recipe))
            }
        }
        return null
    }

    fun setMealPeople(id: Long, people: Int) {
        if (people !in PEOPLE) return
        val s = _state.value
        change(s.copy(meals = s.meals.map { if (it.id == id) it.copy(people = people) else it }))
    }

    fun setPeople(people: Int) { if (people in PEOPLE) change(_state.value.copy(people = people)) }

    fun setAvoided(text: String) = change(_state.value.copy(avoided = text.words()))

    /** Les idées qui ne conviennent plus disparaissent ; les repas prévus restent, signalés. */
    fun setRules(rules: FoodRules) {
        val next = _state.value.copy(rules = rules)
        val filter = RecipeFilter(next)
        change(next.copy(ideas = next.ideas.filter { filter.accepts(it.recipe) }))
    }

    fun removeMeal(id: Long) {
        val s = _state.value
        val meal = s.meals.find { it.id == id } ?: return
        change(s.copy(meals = s.meals - meal), "${meal.name} est retiré, et ses ingrédients aussi.")
    }

    /** Les ingrédients quittent le placard, sans jamais passer sous zéro. */
    fun eat(id: Long) {
        val s = _state.value
        val meal = s.planned.find { it.id == id } ?: return
        val used = meal.ingredients.groupBy { it.key }.mapValues { (_, items) -> items.sumOf { it.quantity ?: 0.0 } }
        val stock = s.stock.mapNotNull { item ->
            val quantity = item.quantity ?: return@mapNotNull item
            val left = (quantity - (used[item.key] ?: 0.0)).tidy()
            if (left > 0) item.copy(quantity = left) else null
        }
        change(
            s.copy(meals = s.meals.map { if (it.id == id) it.copy(eatenAt = now()) else it }, stock = stock),
            "${meal.name} : mangé, le placard est à jour. Ça vous a plu ?", rate = meal.name,
        )
    }

    fun again(id: Long) {
        val s = _state.value
        val meal = s.meals.find { it.id == id } ?: return
        val recipe = meal.asRecipe()
        if (!refusedForAllergy(s, recipe)) change(s.plan(listOf(recipe)), "${meal.name} est de nouveau au menu.")
    }

    /** Toucher la note déjà donnée l'efface. */
    fun rate(name: String, stars: Int) {
        val s = _state.value
        val next = if (s.stars(name) == stars) 0 else stars
        val key = foodKey(name)
        val rating = _message.value?.rate
        change(s.copy(ratings = if (next == 0) s.ratings - key else s.ratings + (key to Rating(name, next))))
        // La question reste affichée : on peut se tromper d'étoile.
        if (rating == name) _message.value = KitchenMessage(if (next == 0) "$name : ça vous a plu ?" else "$name : $next sur 5.", rate = name)
    }

    // Idées

    fun suggest(moment: Moment) {
        val s = _state.value
        val ideas = suggestMeals(s, moment, now(), random)
        if (ideas.isEmpty()) return say("Aucune recette ne correspond. Change de régime, de temps ou d'aliments à éviter dans « Le foyer ».")
        change(s.copy(ideas = s.ideas.filter { it.recipe.moment != moment } + ideas))
    }

    fun pick(name: String, picked: Boolean) {
        val s = _state.value
        change(s.copy(ideas = s.ideas.map { if (it.recipe.name == name) it.copy(picked = picked) else it }))
    }

    fun refuse(name: String) {
        val s = _state.value
        change(
            s.copy(
                ideas = s.ideas.filter { it.recipe.name != name },
                ratings = s.ratings + (foodKey(name) to Rating(name, refused = true)),
            ),
            "$name ne sera plus proposé.",
        )
    }

    fun allowAgain(key: String) = change(_state.value.let { it.copy(ratings = it.ratings - key) })

    fun planPicked() {
        val s = _state.value
        val picked = s.ideas.filter { it.picked }.map { it.recipe }
        if (picked.isEmpty()) return
        change(
            s.plan(picked).copy(ideas = s.ideas.filter { !it.picked }),
            if (picked.size == 1) "1 repas ajouté, la liste est à jour." else "${picked.size} repas ajoutés, la liste est à jour.",
        )
    }

    fun clearIdeas() = change(_state.value.copy(ideas = emptyList()))

    // Liste

    /** La nouvelle quantité remplace l'ancienne. */
    fun addExtras(text: String): Boolean {
        val s = _state.value
        val items = parseIngredients(text, s.known()).associateBy { it.key }
        if (items.isEmpty()) return false
        change(
            s.copy(extras = s.extras.filter { it.key !in items } + items.values, cart = s.cart - items.keys),
            items.values.joinToString { it.name } + " : sur la liste." + warning(s, items.values),
        )
        return true
    }

    fun check(key: String, checked: Boolean) {
        val s = _state.value
        change(s.copy(cart = if (checked) s.cart + key else s.cart - key))
    }

    /** On l'a déjà : l'ajout s'efface, et le placard couvre ce que demandent les repas. */
    fun alreadyHave(key: String) {
        val s = _state.value
        val name = shoppingList(s).toBuy.find { it.key == key }?.item?.name ?: return
        val rest = s.copy(extras = s.extras.filter { it.key != key }, cart = s.cart - key)
        val needed = shoppingList(rest.copy(stock = emptyList())).toBuy.find { it.key == key }
        if (needed == null) return change(rest, "$name est retiré de la liste.")
        change(
            rest.copy(stock = rest.stock.filter { it.key != key } + needed.item.copy(quantity = needed.quantity)),
            "$name : noté comme déjà à la maison.",
        )
    }

    /** Au retour des courses : les articles cochés passent au placard. */
    fun putAway() {
        val s = _state.value
        val bought = shoppingList(s).toBuy.filter { it.key in s.cart }
        if (bought.isEmpty()) return
        val keys = bought.map { it.key }.toSet()
        change(
            s.copy(stock = store(s.stock, bought.map { it.item.copy(quantity = it.quantity) }), extras = s.extras.filter { it.key !in keys }, cart = emptySet()),
            if (bought.size == 1) "1 article rangé au placard." else "${bought.size} articles rangés au placard.",
        )
    }

    // Ticket

    private val _receipt = MutableStateFlow<List<ReceiptLine>?>(null)
    /** Articles lus sur le ticket, à relire. Null : pas de ticket en cours. */
    val receipt: StateFlow<List<ReceiptLine>?> = _receipt.asStateFlow()

    /** [rows] null : la photo n'a pas pu être lue. */
    fun readReceipt(rows: List<String>?) {
        val lines = rows?.let { parseReceipt(it, _state.value) }.orEmpty()
        if (lines.isEmpty()) return say("Je ne lis aucun article sur cette photo. Reprends-la bien à plat, avec de la lumière.")
        _message.value = null
        _receipt.value = lines
    }

    fun editReceipt(line: ReceiptLine) { _receipt.value = _receipt.value?.map { if (it.id == line.id) line else it } }
    fun removeReceiptLine(id: Int) { _receipt.value = _receipt.value?.filter { it.id != id } }
    fun dropReceipt() { _receipt.value = null }

    /** Les achats s'ajoutent au placard ; ce qui manque encore reste sur la liste. */
    fun storeReceipt() {
        val s = _state.value
        val bought = _receipt.value.orEmpty().mapNotNull { it.toIngredient(s.known()) }
        if (bought.isEmpty()) return
        _receipt.value = null
        val foods = bought.map { it.food }.toSet()
        val missing = shoppingList(s).toBuy.associateBy { it.key }
        val extras = s.extras.filter { extra ->
            val same = bought.filter { it.key == extra.key && it.quantity != null }
            extra.food !in foods || (same.isNotEmpty() && (missing[extra.key]?.quantity ?: 0.0) > same.sumOf { it.quantity!! })
        }
        change(
            s.copy(stock = store(s.stock, bought), extras = extras, cart = s.cart.filter { it.substringBefore('/') !in foods }.toSet()),
            (if (bought.size == 1) "1 article au placard." else "${bought.size} articles au placard. La liste garde ce qui manque.") + warning(s, bought),
        )
    }

    private fun store(stock: List<Ingredient>, bought: List<Ingredient>): List<Ingredient> {
        val next = LinkedHashMap(stock.associateBy { it.key })
        bought.forEach { item ->
            val before = next[item.key]
            next[item.key] = when {
                before == null -> item
                item.quantity == null || before.quantity == null -> before
                else -> before.copy(quantity = (before.quantity + item.quantity).tidy())
            }
        }
        return next.values.toList()
    }

    // Placard

    /** Ce qui est dit remplace ce qu'on savait de ces aliments, le reste ne bouge pas. */
    fun takeStock(text: String): Boolean {
        val s = _state.value
        val (present, gone) = parseInventory(text, s.known())
        if (present.isEmpty() && gone.isEmpty()) return false
        val foods = (present + gone).map { it.food }.toSet()
        change(
            s.copy(stock = s.stock.filter { it.food !in foods } + present.associateBy { it.key }.values),
            listOfNotNull(
                present.takeIf { it.isNotEmpty() }?.joinToString { it.name }?.plus(" : à la maison."),
                gone.takeIf { it.isNotEmpty() }?.joinToString { it.name }?.plus(" : fini."),
            ).joinToString(" ") + warning(s, present),
        )
        return true
    }

    /** Un cran de plus ou de moins ; à zéro, l'aliment quitte le placard. */
    fun adjust(key: String, up: Boolean) {
        val s = _state.value
        val item = s.stock.find { it.key == key } ?: return
        val quantity = item.quantity ?: return
        val step = when {
            !item.unit.isMeasured -> 1.0
            quantity > 200 || (up && quantity == 200.0) -> 100.0
            else -> 50.0
        }
        val next = (quantity + if (up) step else -step).tidy()
        if (next <= 0) finish(key)
        else change(s.copy(stock = s.stock.map { if (it.key == key) it.copy(quantity = next) else it }))
    }

    fun finish(key: String) {
        val s = _state.value
        val item = s.stock.find { it.key == key } ?: return
        change(s.copy(stock = s.stock - item), "${item.name} : fini.")
    }

    private companion object {
        val PEOPLE = 1..20
    }
}

/** « fraise, kiwi » : un mot ou une expression par virgule. */
internal fun String.words() = split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
