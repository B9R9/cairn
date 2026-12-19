package dev.cairn.agent.shared.llm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.orchestrator.LlmEnginePort
import dev.cairn.agent.shared.orchestrator.LlmRequest
import kotlinx.coroutines.launch

data class ChatMessage(
    val prompt: String,
    val response: ActionIntent?,
    val error: String? = null,
)

/**
 * Écran de chat pour tester le LLM.
 * Envoie un prompt au moteur LLM et affiche l'ActionIntent parsé.
 */
@Composable
fun LlmChatScreen(
    llmEngine: LlmEnginePort,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Test LLM", style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Prompt de test") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            placeholder = { Text("Ex: RDV dentiste demain à 14h") },
        )

        Button(
            onClick = {
                if (prompt.isBlank() || loading) return@Button
                val currentPrompt = prompt
                loading = true
                scope.launch {
                    val result = llmEngine.generate(LlmRequest(currentPrompt))
                    val message = result.fold(
                        onSuccess = { ChatMessage(currentPrompt, it) },
                        onFailure = { ChatMessage(currentPrompt, null, it.message ?: "Erreur") },
                    )
                    messages = listOf(message) + messages
                    prompt = ""
                    loading = false
                }
            },
            enabled = prompt.isNotBlank() && !loading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (loading) "Envoi…" else "Envoyer au LLM")
        }

        if (messages.isNotEmpty()) {
            Text("Historique", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                messages.forEach { msg ->
                    Card {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("You: ${msg.prompt}", style = MaterialTheme.typography.bodySmall)
                            msg.response?.let { intent ->
                                Text(
                                    "LLM: ${intent.category.name} → ${intent.actions.map { it.name }.joinToString(", ")} (conf: ${"%.2f".format(intent.confidence)})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                intent.params?.let { p ->
                                    Text(
                                        buildString {
                                            p.title?.let { append("title=$it ") }
                                            p.datetimeIso?.let { append("datetime=$it ") }
                                            p.destination?.let { append("dest=$it ") }
                                            p.items?.let { append("items=${it.joinToString(",")} ") }
                                            p.tags?.let { append("tags=${it.joinToString(",")} ") }
                                            p.rawText?.let { append("raw=$it") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            msg.error?.let {
                                Text("Erreur: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
