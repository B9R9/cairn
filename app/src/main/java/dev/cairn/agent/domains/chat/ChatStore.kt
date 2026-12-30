package dev.cairn.agent.domains.chat

import android.util.AtomicFile
import android.util.Log
import dev.cairn.agent.domains.items.EntryForm
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/** Conversation, dans un fichier privé de l'app exclu des sauvegardes. */
internal class ChatStore(file: File) {
    private val file = AtomicFile(file)

    fun load(): List<ChatMessage> {
        if (!file.baseFile.exists()) return emptyList()
        return try {
            val array = JSONArray(String(file.readFully()))
            // Un message d'une ancienne version ne doit pas faire perdre les autres.
            (0 until array.length()).mapNotNull { runCatching { read(array.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            Log.w("Cairn", "Conversation illisible", e)
            emptyList()
        }
    }

    fun save(messages: List<ChatMessage>) {
        if (messages.isEmpty()) return file.delete()
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w("Cairn", "Conversation non enregistrée", e)
            return
        }
        try {
            out.write(JSONArray(messages.map(::write)).toString().toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w("Cairn", "Conversation non enregistrée", e)
        }
    }

    private fun write(message: ChatMessage) = JSONObject()
        .put("id", message.id).put("mine", message.mine).put("text", message.text)
        .put("proposals", JSONArray(message.proposals.map {
            JSONObject().put("status", it.status.name).put("form", JSONArray(it.form.toStrings()))
        }))

    private fun read(json: JSONObject): ChatMessage {
        val proposals = json.getJSONArray("proposals")
        return ChatMessage(
            json.getLong("id"), json.getBoolean("mine"), json.getString("text"),
            List(proposals.length()) { i ->
                val proposal = proposals.getJSONObject(i)
                val form = proposal.getJSONArray("form")
                Proposal(
                    EntryForm.fromStrings(List(form.length()) { form.getString(it) }),
                    ProposalStatus.valueOf(proposal.getString("status")),
                )
            },
        )
    }
}
