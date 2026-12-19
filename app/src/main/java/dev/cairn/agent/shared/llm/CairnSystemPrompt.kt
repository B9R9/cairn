package dev.cairn.agent.shared.llm

/**
 * Prompt système ultra-court pour Cairn (30–60 tokens max).
 * Optimisé pour un time-to-first-token bas sur CPU (Dimensity 7300).
 * Ton sobre, faits d'abord, JSON strict.
 */
object CairnSystemPrompt {
    val VALUE = """
Tu es Cairn. Réponds en français, sobre, faits d'abord.
Si JSON demandé, respecte strictement le schéma.
""".trimIndent()
}
