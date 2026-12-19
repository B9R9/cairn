package dev.cairn.agent.shared.llm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Écran Réglages LLM : configuration du modèle .gguf, téléchargement,
 * et diagnostic RAM.
 */
@Composable
fun LlmSettingsScreen(
    lifecycle: LlmLifecycleController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember {
        context.getSharedPreferences("cairn_llm", android.content.Context.MODE_PRIVATE)
    }
    val downloader = remember { ModelDownloader(context) }

    var modelPath by remember { mutableStateOf(prefs.getString("model_path", "") ?: "") }
    var ctxSize by remember { mutableStateOf(prefs.getInt("ctx_size", 1024)) }
    var status by remember { mutableStateOf<String?>(null) }
    var isLoaded by remember { mutableStateOf(lifecycle.isLoaded) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var availableModels by remember { mutableStateOf<List<ModelInfo>>(emptyList()) }

    // Charge le manifest embarqué au premier affichage
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val manifestJson = loadEmbeddedManifest(context)
        if (manifestJson != null) {
            availableModels = downloader.parseManifest(manifestJson)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Moteur LLM local", style = MaterialTheme.typography.headlineSmall)

        // Liste des modèles téléchargeables
        if (availableModels.isNotEmpty()) {
            Text("Modèles disponibles", style = MaterialTheme.typography.titleMedium)
            availableModels.forEach { model ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(model.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Niveau ${model.level} · ${model.ramEstimateBytes / 1024 / 1024} Mo RAM",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                status = "Téléchargement ${model.name}…"
                                try {
                                    val file = downloader.downloadModel(model) { progress ->
                                        downloadProgress = progress
                                    }
                                    modelPath = file.absolutePath
                                    prefs.edit().putString("model_path", file.absolutePath).apply()
                                    status = "Modèle téléchargé : ${file.name}"
                                    downloadProgress = null
                                } catch (e: Exception) {
                                    status = "Échec : ${e.message}"
                                    downloadProgress = null
                                }
                            }
                        },
                        enabled = downloadProgress == null,
                    ) {
                        Text("Télécharger")
                    }
                }
                downloadProgress?.let {
                    LinearProgressIndicator(progress = { it })
                }
            }
        }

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
                val v = it.toIntOrNull()?.coerceIn(1024, 2048) ?: ctxSize
                ctxSize = v
                prefs.edit().putInt("ctx_size", v).apply()
            },
            label = { Text("Contexte (tokens, 1024–2048)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    status = "Chargement…"
                    status = "Test non implémenté (stub JNI)"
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

/** Charge le manifest JSON embarqué dans les assets. */
private fun loadEmbeddedManifest(context: android.content.Context): String? {
    return try {
        context.assets.open("llm-models-manifest.json")
            .bufferedReader()
            .use { it.readText() }
    } catch (e: Exception) {
        null
    }
}
