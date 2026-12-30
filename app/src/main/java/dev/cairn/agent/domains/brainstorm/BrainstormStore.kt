package dev.cairn.agent.domains.brainstorm

import android.util.AtomicFile
import android.util.Log
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.kitchen.KitchenTarget
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Séance non enregistrée, dans un fichier privé de l'app. Effacé dès qu'elle est enregistrée ou abandonnée. */
class BrainstormStore(file: File) {
    private val file = AtomicFile(file)

    fun load(): BrainstormState? {
        if (!file.baseFile.exists()) return null
        return try {
            read(JSONObject(String(file.readFully())))
        } catch (e: Exception) {
            Log.w("Cairn", "Séance de brainstorming illisible", e)
            null
        }
    }

    fun save(state: BrainstormState) {
        if (!state.hasContent) return
        val out = try {
            file.startWrite()
        } catch (e: java.io.IOException) {
            Log.w("Cairn", "Séance de brainstorming non sauvegardée", e)
            return
        }
        try {
            out.write(write(state).toString().toByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
            Log.w("Cairn", "Séance de brainstorming non sauvegardée", e)
        }
    }

    fun clear() = file.delete()

    private fun write(state: BrainstormState) = JSONObject()
        .put("startedAt", state.startedAt)
        .put("keepTranscript", state.keepTranscript)
        .put("others", JSONArray(state.others))
        .put("transcript", JSONArray(state.transcript))
        .put("ideas", JSONArray(state.ideas.map { proposed ->
            JSONObject()
                .put("id", proposed.id)
                .put("selected", proposed.selected)
                .put("kind", proposed.idea.kind.name)
                .put("title", proposed.idea.title)
                .put("details", proposed.idea.details)
                .put("important", proposed.idea.important)
                .put("dueAt", proposed.idea.dueAt)
                .put("dueHasTime", proposed.idea.dueHasTime)
                .put("kitchen", proposed.idea.kitchen?.name)
        }))

    private fun read(json: JSONObject) = BrainstormState(
        startedAt = json.longOrNull("startedAt"),
        keepTranscript = json.getBoolean("keepTranscript"),
        others = json.getJSONArray("others").strings(),
        transcript = json.getJSONArray("transcript").strings(),
        ideas = json.getJSONArray("ideas").let { array ->
            List(array.length()) { i ->
                val idea = array.getJSONObject(i)
                ProposedIdea(
                    id = idea.getLong("id"),
                    selected = idea.getBoolean("selected"),
                    idea = Idea(
                        kind = ItemKind.valueOf(idea.getString("kind")),
                        title = idea.getString("title"),
                        details = idea.getString("details"),
                        important = idea.getBoolean("important"),
                        dueAt = idea.longOrNull("dueAt"),
                        dueHasTime = idea.getBoolean("dueHasTime"),
                        kitchen = if (idea.has("kitchen")) KitchenTarget.valueOf(idea.getString("kitchen")) else null,
                    ),
                )
            }
        },
    )
}

private fun JSONObject.longOrNull(name: String) = if (has(name)) getLong(name) else null
private fun JSONArray.strings() = List(length()) { getString(it) }
