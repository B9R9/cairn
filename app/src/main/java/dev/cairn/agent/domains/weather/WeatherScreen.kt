package dev.cairn.agent.domains.weather

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Le choix de la ville. C'est aussi là que la météo se coupe. */
@Composable
internal fun WeatherScreen(weather: ReadWeather, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val state by weather.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(emptyList<City>()) }
    var message by remember { mutableStateOf<String?>(null) }
    fun search() {
        if (query.isBlank() || searching) return
        searching = true
        scope.launch {
            val cities = weather.search(query)
            found = cities.orEmpty()
            message = when {
                cities == null -> "La recherche n'a pas abouti. Vérifie la connexion et réessaie."
                cities.isEmpty() -> "Aucune ville trouvée. Vérifie l'orthographe."
                else -> null
            }
            searching = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            Text("Météo", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            state.city?.let { city ->
                ListItem(
                    headlineContent = { Text(city.name) },
                    supportingContent = {
                        Text(state.latest?.takeIf { it.isFresh(System.currentTimeMillis()) }?.summary() ?: "Météo pas encore reçue")
                    },
                    trailingContent = {
                        TextButton({ scope.launch { weather.choose(null, System.currentTimeMillis()) } }) { Text("Retirer") }
                    },
                )
            }
            OutlinedTextField(
                query, { query = it; message = null }, Modifier.fillMaxWidth(),
                label = { Text(if (state.city == null) "Ta ville" else "Changer de ville") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { search() },
            )
            Button(::search, enabled = query.isNotBlank() && !searching) { Text(if (searching) "Recherche…" else "Chercher") }
            message?.let { Text(it) }
            found.forEach { city ->
                ListItem(
                    headlineContent = { Text(city.name) },
                    supportingContent = { Text(city.region) },
                    modifier = Modifier.clickable {
                        found = emptyList()
                        query = ""
                        scope.launch { weather.choose(city, System.currentTimeMillis()) }
                    },
                )
            }
            Text(
                "Cairn envoie à Open-Meteo le nom que tu cherches, puis la position de la ville, arrondie à une dizaine de kilomètres. " +
                    "Open-Meteo voit aussi ton adresse IP. Tes notes, tes tâches et tes rendez-vous restent sur le téléphone.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Données météo : Open-Meteo.com, licence CC BY 4.0.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
