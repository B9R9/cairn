package dev.cairn.agent.domains.home

import dev.cairn.agent.domains.chat.JsonListFile
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** La maison de démonstration. Son état est gardé sur le téléphone, et rien ne passe par le réseau. */
internal class ManageHome(file: File) {
    // Seul l'état est enregistré : les noms et les pièces viennent de [DEMO_HOME].
    private val file = JsonListFile<Pair<String, Pair<Boolean, Double>>>(
        file, { (id, state) -> JSONObject().put("id", id).put("on", state.first).put("level", state.second) },
        { it.getString("id") to (it.getBoolean("on") to it.getDouble("level")) },
    )
    private val _devices = MutableStateFlow(this.file.load().toMap().let { saved ->
        DEMO_HOME.map { device -> saved[device.id]?.let { (on, level) -> device.copy(on = on, level = level) } ?: device }
    })
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    fun change(ids: Set<String>, change: HomeChange) {
        _devices.value = _devices.value.map { if (it.id in ids) it.with(change) else it }
        file.save(_devices.value.map { it.id to (it.on to it.level) })
    }

    /** Exécute la demande, et dit ce qui a changé. */
    fun answer(request: HomeRequest): String = when (request) {
        is HomeRequest.Refuse -> request.why
        is HomeRequest.Do -> {
            change(request.ids, request.change)
            val done = _devices.value.filter { it.id in request.ids }
            if (done.size > MAX_LINES) "C'est fait pour ${done.size} appareils de la maison de démonstration."
            else "C'est fait dans la maison de démonstration :\n" + lines(done)
        }
        is HomeRequest.Ask -> {
            val found = _devices.value.filter { it.id in request.ids && (request.on == null || it.on == request.on) }
            if (found.isEmpty()) "Aucun appareil dans ce cas, dans la maison de démonstration."
            else "Dans la maison de démonstration :\n" + lines(found)
        }
    }

    private fun lines(devices: List<Device>) = devices.joinToString("\n") { "• ${it.room}, ${it.name.lowercase()} : ${it.state()}" }

    private companion object { const val MAX_LINES = 4 }
}
