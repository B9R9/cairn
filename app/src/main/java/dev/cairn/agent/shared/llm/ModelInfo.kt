package dev.cairn.agent.shared.llm

/** Infos d'un modèle GGUF dans le manifest. */
data class ModelInfo(
    val id: String,
    val name: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val ramEstimateBytes: Long = 1_200L * 1024 * 1024, // ~1,2 Go pour 1.7B Q4
)

/** Manifest des modèles disponibles au téléchargement. */
data class ModelManifest(
    val models: List<ModelInfo>,
)
