package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.weather.City
import dev.cairn.agent.shared.net.urlText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }
/** org.json écrit « null » pour un champ nul. */
private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key).trim()

// Linked Events : l'agenda ouvert d'Helsinki et de ses voisines, sans clé, licence CC BY 4.0.

private val HELSINKI: ZoneId = ZoneId.of("Europe/Helsinki")
private const val DAYS = 14L

/** Thèmes du vocabulaire YSO de la Bibliothèque nationale de Finlande. */
internal enum class Theme(val label: String, val keywords: String) {
    CONCERTS("Concerts", "yso:p11185"), MUSEUMS("Musées et expos", "yso:p4934,yso:p5121"), FILMS("Cinéma", "yso:p1235"), THEATRE("Théâtre", "yso:p2625")
}

/** L'agenda ne couvre que la région d'Helsinki. */
internal fun covered(city: City) = abs(city.latitude - 60.2) < 0.35 && abs(city.longitude - 24.9) < 0.8

/** Dans les deux semaines, ce qui finit bientôt d'abord. La position est arrondie à une dizaine de kilomètres. */
internal fun eventsAsk(theme: Theme, city: City, today: LocalDate) = OnlineAsk(
    MiniApp.OUTINGS, theme.label,
    listOf(
        String.format(
            Locale.ROOT, "https://api.hel.fi/linkedevents/v1/event/?keyword=%s&start=%s&end=%s&sort=end_time&include=location&page_size=60&dwithin_origin=%.1f,%.1f&dwithin_metres=20000",
            theme.keywords, today, today.plusDays(DAYS), city.longitude, city.latitude,
        ),
    ),
) { (json) -> readEvents(json, today) }

internal fun readEvents(json: String, today: LocalDate): List<Find> = JSONObject(json).getJSONArray("data").objects().mapNotNull { event ->
    if (event.text("event_status") in setOf("EventCancelled", "EventPostponed")) return@mapNotNull null
    val name = plain(event.said("name")).ifEmpty { return@mapNotNull null }
    val start = moment(event.text("start_time"))
    // Une fin à minuit veut dire « la veille au soir ».
    val last = (moment(event.text("end_time"))?.minusSeconds(1) ?: start)?.toLocalDate()
    if (last != null && last < today) return@mapNotNull null
    val place = event.optJSONObject("location")?.said("name").orEmpty()
    val offer = event.optJSONArray("offers")?.objects()?.firstOrNull()
    val price = offer?.let { if (it.optBoolean("is_free")) "gratuit" else plain(it.said("price")).take(40) }.orEmpty()
    val running = start == null || start.toLocalDate() < today
    val whenText = if (running) last?.let { "Jusqu'à ${shortDay(it, today)}" } else shortDay(start!!.toLocalDate(), today).capitalized() + clock(start.toLocalTime())
    val link = webLink(event.said("info_url")) ?: webLink(offer?.said("info_url"))
    val card = Card("sorties.idee", name, due = if (running) last else start!!.toLocalDate(), notes = listOfNotNull(whenText.takeIf { !running && start!!.toLocalTime() != LocalTime.MIDNIGHT }?.let { "À ${clock(start!!.toLocalTime()).removePrefix(" à ")}" }, link).joinToString("\n"))
    Find(card.with("ou" to place, "abri" to OutingsModule.shelter(name)), listOf(listOfNotNull(whenText, place, price).filter { it.isNotEmpty() }.joinToString(" · ")).filter { it.isNotEmpty() }, link)
}.distinctBy { nameKey(it.card.title) }

/** Les textes sont en plusieurs langues : la première que la personne a une chance de lire. */
private fun JSONObject.said(key: String): String {
    val texts = optJSONObject(key) ?: return ""
    return listOf("fr", "en", "fi", "sv").firstNotNullOfOrNull { texts.text(it).ifEmpty { null } }.orEmpty()
}
private fun moment(text: String): LocalDateTime? = runCatching { OffsetDateTime.parse(text).atZoneSameInstant(HELSINKI).toLocalDateTime() }.getOrNull()
    ?: runCatching { LocalDate.parse(text).atStartOfDay() }.getOrNull()
private fun clock(time: LocalTime) = if (time == LocalTime.MIDNIGHT) "" else " à ${time.hour} h" + if (time.minute == 0) "" else " %02d".format(time.minute)

// TVmaze : les séries, sans clé, licence CC BY-SA 4.0.

/** Les séries et saisons commencées ces quatre derniers jours en streaming. */
internal fun seriesAsk(today: LocalDate) = OnlineAsk(MiniApp.SCREEN, "Nouvelles séries", (0L..3L).map { "https://api.tvmaze.com/schedule/web?date=${today.minusDays(it)}" }) { days -> days.flatMap(::readSeries).sortedByDescending { it.first }.map { it.second }.distinctBy { nameKey(it.card.title) }.take(20) }

/** Les premiers épisodes de saison, avec leur popularité. */
private fun readSeries(json: String): List<Pair<Int, Find>> = JSONArray(json).objects().filter { it.optInt("number") == 1 }.mapNotNull { episode ->
    val show = episode.optJSONObject("_embedded")?.optJSONObject("show") ?: return@mapNotNull null
    val name = plain(show.text("name")).ifEmpty { return@mapNotNull null }
    val service = show.optJSONObject("webChannel")?.text("name").orEmpty()
    val season = episode.optInt("season")
    val facts = listOf(if (season > 1) "Saison $season" else "Nouvelle série", service, LANGUAGES[show.text("language")].orEmpty())
    show.optInt("weight") to Find(Card("ecran.titre", name).with("genre" to "Série", "service" to service), listOf(facts.filter { it.isNotEmpty() }.joinToString(" · ")), webLink(show.text("url")))
}
private val LANGUAGES = mapOf("English" to "en anglais", "French" to "en français", "Finnish" to "en finnois", "Swedish" to "en suédois", "Korean" to "en coréen", "Japanese" to "en japonais", "Spanish" to "en espagnol", "German" to "en allemand", "Italian" to "en italien")

// Open Library : les livres, sans clé.

internal fun booksAsk(author: String) = OnlineAsk(
    MiniApp.LIBRARY, "De $author",
    listOf("https://openlibrary.org/search.json?q=${urlText("author:\"${author.replace("\"", "")}\" language:fre")}&fields=key,title,author_name,first_publish_year&sort=new&limit=40"),
) { (json) -> readBooks(json, author) }

internal fun readBooks(json: String, author: String): List<Find> = JSONObject(json).getJSONArray("docs").objects().mapNotNull { book ->
    val name = plain(book.text("title")).ifEmpty { return@mapNotNull null }
    val year = book.optInt("first_publish_year").takeIf { it > 0 }
    Find(Card("biblio.livre", name).with("auteur" to author, "etat" to "À lire"), listOf(listOfNotNull(author, year?.toString()).joinToString(", ")), book.text("key").takeIf { it.startsWith("/works/") }?.let { "https://openlibrary.org$it" })
}.distinctBy { nameKey(it.card.title) }
