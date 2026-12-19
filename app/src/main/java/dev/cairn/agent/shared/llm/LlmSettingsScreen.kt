package dev.cairn.agent.shared.llm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Écran Réglages LLM : configuration du modèle .gguf et diagnostic RAM.
 * Permet de pointer un fichier .gguf, régler la contexte, tester le modèle.
 */
@Composable
fun LlmSettingsScreen(
    lifecycle: LlmLifecycleController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("cairn_llm", android.content.Context.MODE_PRIVATE)
    }

    var modelPath by remember { mutableStateOf(prefs.getString("model_path", "") ?: "") }
    var ctxSize by remember { mutableStateOf(prefs.getInt("ctx_size", 2048)) }
    var status by remember { mutableStateOf<String?>(null) }
    var isLoaded by remember { mutableStateOf(lifecycle.isLoaded) }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Moteur LLM local", style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = modelPath,
            onValueChange = {
                modelPath = it
                prefs.edit().putString("model_path", it).apply()
                lifecycle.configureModel(it)
            },
            label = { Text("Chemin du modèle .gguf") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        OutlinedTextField(
            value = ctxSize.toString(),
            onValueChange = {
                val v = it.toIntOrNull() ?: ctxSize
                ctxSize = v
                prefs.edit().putInt("ctx_size", v).apply()
            },
            label = { Text("Contexte (tokens)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    status = "Chargement…"
                    // TODO: lancer le test asynchrone
                    status = "Test non implémenté (stub)"
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Tester le modèle")
            }
            OutlinedButton(
                onClick = {
                    lifecycle.unload()
                    isLoaded = false
                    status = "Modèle déchargé"
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Décharger")
            }
        }

        Text(
            "État : ${if (isLoaded) "Chargé" else "Déchargé (0 Mo)"}",
            style = MaterialTheme.typography.bodyMedium,
        )
        status?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
