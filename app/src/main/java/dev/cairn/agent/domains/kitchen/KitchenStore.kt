package dev.cairn.agent.domains.kitchen

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Repas, liste et placard, dans un seul fichier privé de l'app : une modification est enregistrée en entier ou pas du tout. */
class KitchenStore(private val target: File) {
    private val file = AtomicFile(target)

    fun load(): KitchenState? {
        val text = try {
            String(file.readFully())
        } catch (e: IOException) {
            return null
        }
        return try {
            decode(text)
        } catch (e: Exception) {
            Log.w("Cairn", "Données de cuisine illisibles", e)
            // Mis de côté : la prochaine écriture effacerait tout.
            target.copyTo(File(target.path + ".illisible"), overwrite = true)
            null
        }
    }

    /** Renvoie faux si rien n'a été écrit. */
    fun save(state: KitchenState): Boolean {
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w("Cairn", "Cuisine non enregistrée", e)
            return false
        }
        return try {
            out.write(encode(state).toByteArray())
            file.finishWrite(out)
            true
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w("Cairn", "Cuisine non enregistrée", e)
            false
        }
    }

    internal companion object {
        fun encode(state: KitchenState): String = write(state).toString()
        /** Échoue si le texte ne vient pas de [encode]. */
        fun decode(text: String): KitchenState = read(JSONObject(text))
    }
}

private fun write(s: KitchenState) = JSONObject()
    .put("people", s.people)
    .put("meals", array(s.meals) { meal ->
        JSONObject().put("id", meal.id).put("name", meal.name).put("moment", meal.moment.name).put("people", meal.people)
            .put("base", array(meal.base, ::write)).put("basePeople", meal.basePeople).put("eatenAt", meal.eatenAt).put("day", meal.day?.toString())
            .put("steps", JSONArray(meal.baseSteps)).put("minutes", meal.minutes)
    })
    .put("stock", array(s.stock, ::write))
    .put("extras", array(s.extras, ::write))
    .put("cart", JSONArray(s.cart))
    .put("ratings", array(s.ratings.values) { JSONObject().put("name", it.name).put("stars", it.stars).put("refused", it.refused) })
    .put("avoided", JSONArray(s.avoided))
    .put("ideas", array(s.ideas) { (recipe, picked, passed) ->
        JSONObject().put("name", recipe.name).put("moment", recipe.moment.name).put("people", recipe.people)
            .put("ingredients", array(recipe.ingredients, ::write)).put("picked", picked).put("passed", passed)
            .put("steps", JSONArray(recipe.steps)).put("minutes", recipe.minutes)
    })
    .put("rules", JSONObject()
        .put("diet", s.rules.diet.name).put("without", JSONArray(s.rules.without.map { it.name }))
        .put("allergies", JSONArray(s.rules.allergies.map { it.name })).put("otherAllergies", JSONArray(s.rules.otherAllergies))
        .put("maxMinutes", s.rules.maxMinutes))
    .put("learned", array(s.learned.entries) { JSONObject().put("ticket", it.key).put("name", it.value) })

private fun write(i: Ingredient) = JSONObject()
    .put("name", i.name).put("quantity", i.quantity).put("unit", i.unit.name).put("aisle", i.aisle.name)

private fun read(json: JSONObject) = KitchenState(
    people = json.getInt("people"),
    meals = json.getJSONArray("meals").objects { meal ->
        Meal(
            meal.getLong("id"), meal.getString("name"), Moment.valueOf(meal.getString("moment")), meal.getInt("people"),
            meal.getJSONArray("base").objects(::ingredient), meal.getInt("basePeople"),
            if (meal.has("eatenAt")) meal.getLong("eatenAt") else null,
            if (meal.has("day")) LocalDate.parse(meal.getString("day")) else null,
            meal.steps(), meal.minutes(),
        )
    },
    stock = json.getJSONArray("stock").objects(::ingredient),
    extras = json.getJSONArray("extras").objects(::ingredient),
    cart = json.getJSONArray("cart").strings().toSet(),
    ratings = json.getJSONArray("ratings").objects { Rating(it.getString("name"), it.getInt("stars"), it.getBoolean("refused")) }
        .associateBy { foodKey(it.name) },
    avoided = json.getJSONArray("avoided").strings(),
    ideas = json.getJSONArray("ideas").objects {
        Idea(
            Recipe(
                it.getString("name"), Moment.valueOf(it.getString("moment")),
                it.getJSONArray("ingredients").objects(::ingredient), it.getInt("people"),
                it.steps(), it.minutes(),
            ),
            it.getBoolean("picked"), it.optBoolean("passed"),
        )
    },
    // Absent des fichiers d'avant les régimes et les allergies.
    rules = json.optJSONObject("rules")?.let { rules ->
        FoodRules(
            Diet.valueOf(rules.getString("diet")),
            rules.getJSONArray("without").strings().map(Without::valueOf).toSet(),
            rules.getJSONArray("allergies").strings().map(Allergen::valueOf).toSet(),
            rules.getJSONArray("otherAllergies").strings(),
            if (rules.has("maxMinutes")) rules.getInt("maxMinutes") else null,
        )
    } ?: FoodRules(),
    learned = json.optJSONArray("learned")?.objects { it.getString("ticket") to it.getString("name") }.orEmpty().toMap(),
)

private fun ingredient(json: JSONObject) = Ingredient(
    json.getString("name"), if (json.has("quantity")) json.getDouble("quantity") else null,
    MeasureUnit.valueOf(json.getString("unit")), Aisle.valueOf(json.getString("aisle")),
)

private fun <T> array(items: Collection<T>, write: (T) -> JSONObject) = JSONArray(items.map(write))
private fun <T> JSONArray.objects(read: (JSONObject) -> T) = List(length()) { read(getJSONObject(it)) }
private fun JSONArray.strings() = List(length()) { getString(it) }
private fun JSONObject.steps() = optJSONArray("steps")?.strings().orEmpty()
private fun JSONObject.minutes() = if (has("minutes")) getInt("minutes") else null
