package dev.cairn.agent.shared.llm

/** Infos d'un modèle GGUF dans le manifest. */
data class ModelInfo(
    val id: String,
    val name: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val ramEstimateBytes: Long = 1_200L * 1024 * 1024,
    val level: Int = 1, // 1 = routeur rapide, 2 = cerveau différé
    val nCtx: Int = 1024, // contexte tokens (1024–2048)
    val threads: Int = 4, // threads CPU (4 pour Dimensity 7300)
)

/** Manifest des modèles disponibles au téléchargement. */
data class ModelManifest(
    val models: List<ModelInfo>,
)
