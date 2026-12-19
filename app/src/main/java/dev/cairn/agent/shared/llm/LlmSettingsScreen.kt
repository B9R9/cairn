package dev.cairn.agent.shared.llm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import java.io.File
import kotlinx.coroutines.launch

/**
 * Écran Réglages LLM : configuration du modèle .gguf, téléchargement,
 * test du modèle, et diagnostic RAM.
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
    var downloadingModelId by remember { mutableStateOf<String?>(null) }
    var availableModels by remember { mutableStateOf<List<ModelInfo>>(emptyList()) }
    var installedModelIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var testing by remember { mutableStateOf(false) }

    // Charge le manifest et la liste des modèles installés
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val manifestJson = loadEmbeddedManifest(context)
        if (manifestJson != null) {
            availableModels = downloader.parseManifest(manifestJson)
        }
        installedModelIds = downloader.installedModels().map { it.nameWithoutExtension }.toSet()
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Moteur LLM local", style = MaterialTheme.typography.headlineSmall)

        // Liste des modèles
        if (availableModels.isNotEmpty()) {
            Text("Modèles", style = MaterialTheme.typography.titleMedium)
            availableModels.forEach { model ->
                val isInstalled = model.id in installedModelIds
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
                    if (isInstalled) {
                        Text("✓ Téléchargé", color = MaterialTheme.colorScheme.primary)
                    } else {
                        Button(
                            onClick = {
                                scope.launch {
                                    downloadingModelId = model.id
                                    status = "Téléchargement ${model.name}…"
                                    try {
                                        val file = downloader.downloadModel(model) { progress ->
                                            downloadProgress = progress
                                        }
                                        modelPath = file.absolutePath
                                        prefs.edit().putString("model_path", file.absolutePath).apply()
                                        installedModelIds = installedModelIds + model.id
                                        status = "Modèle téléchargé : ${file.name}"
                                    } catch (e: Exception) {
                                        status = "Échec : ${e.message}"
                                    } finally {
                                        downloadProgress = null
                                        downloadingModelId = null
                                    }
                                }
                            },
                            enabled = downloadingModelId == null,
                        ) {
                            Text("Télécharger")
                        }
                    }
                }
                if (downloadingModelId == model.id) {
                    downloadProgress?.let {
                        LinearProgressIndicator(progress = { it })
                    }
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
                    if (testing || modelPath.isBlank()) return@Button
                    testing = true
                    status = "Chargement et test…"
                    scope.launch {
                        try {
                            val loaded = lifecycle.ensureLoaded()
                            if (loaded) {
                                val response = lifecycle.generate(
                                    systemPrompt = CairnSystemPrompt.VALUE,
                                    userPrompt = "Réponds seulement OK",
                                    temp = 0.1f,
                                )
                                status = "Test OK — réponse: $response"
                                isLoaded = lifecycle.isLoaded
                            } else {
                                status = "Échec du chargement (RAM ou fichier)"
                            }
                        } catch (e: Exception) {
                            status = "Erreur: ${e.message}"
                        } finally {
                            testing = false
                        }
                    }
                },
                enabled = !testing && modelPath.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) {
                Text(if (testing) "Test…" else "Tester le modèle")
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
        android.util.Log.e("CairnLlm", "Erreur chargement manifest: ${e.message}")
        null
    }
}

/** Extension pour obtenir le nom sans extension. */
private val File.nameWithoutExtension: String
    get() = name.substringBeforeLast(".")
