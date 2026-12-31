package dev.cairn.agent.shared.net

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Lit une adresse, sans rien envoyer d'autre qu'elle. Échoue sans réseau ou si la réponse n'est pas bonne.
 * Tout ce que Cairn lit sur Internet passe ici ; `network_security_config.xml` liste les seuls sites acceptés.
 */
fun download(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        // Sans cela, Android enverrait le modèle du téléphone.
        connection.setRequestProperty("User-Agent", "Cairn")
        check(connection.responseCode == 200) { "Réponse ${connection.responseCode}" }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

internal fun urlText(text: String): String = URLEncoder.encode(text.trim(), "UTF-8")
