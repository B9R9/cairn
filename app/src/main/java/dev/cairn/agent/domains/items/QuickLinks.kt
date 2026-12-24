package dev.cairn.agent.domains.items

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Bouton d'action déduit du contenu d'un item. */
internal data class QuickLink(val label: String, val uri: String)

private val URL = Regex("https?://[^\\s<>\"]+")
private val EMAIL = Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+")

/** Numéros internationaux ou nationaux : au moins 8 chiffres, pour ne pas prendre une date ou un prix. */
private val PHONE = Regex("(?<![\\w/.-])(?:\\+|0)\\d(?:[ .-]?\\d){7,12}(?![\\w/-])")

/** Adresses web, numéros et e-mails écrits dans [text], sans doublon. */
internal fun quickLinks(text: String): List<QuickLink> {
    val urls = URL.findAll(text).map { it.value.trimEnd('.', ',', ')', ';', '!', '?') }.toList()
    val rest = URL.replace(text, " ")
    return urls.map { QuickLink("Ouvrir ${it.substringAfter("://").removePrefix("www.").substringBefore('/')}", it) }
        .plus(PHONE.findAll(rest).map { QuickLink("Appeler ${it.value}", "tel:" + it.value.filter { c -> c.isDigit() || c == '+' }) })
        .plus(EMAIL.findAll(rest).map { QuickLink("Écrire à ${it.value}", "mailto:${it.value}") })
        .distinctBy { it.uri }
}

internal fun directions(place: String) = QuickLink("Itinéraire", "geo:0,0?q=${Uri.encode(place)}")

internal fun Context.open(link: QuickLink) {
    val action = if (link.uri.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW
    open(Intent(action, Uri.parse(link.uri)))
}

internal fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
        .onFailure { Toast.makeText(this, "Aucune app ne peut ouvrir ce lien.", Toast.LENGTH_LONG).show() }
}
