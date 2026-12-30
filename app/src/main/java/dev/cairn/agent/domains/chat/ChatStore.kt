package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.items.EntryForm
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Conversation, dans un fichier privé de l'app exclu des sauvegardes. */
internal class ChatStore(file: File) {
    private val file = JsonListFile<ChatMessage>(file, ::write, ::read)

    fun load(): List<ChatMessage> = file.load()

    fun save(messages: List<ChatMessage>) {
        file.save(messages)
    }
}

private fun write(message: ChatMessage) = JSONObject()
    .put("id", message.id).put("mine", message.mine).put("text", message.text)
    .put("misread", message.misread)
    .put("proposals", JSONArray(message.proposals.map {
        JSONObject().put("status", it.status.name).put("suggested", it.suggested).put("form", JSONArray(it.form.toStrings()))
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
                ProposalStatus.valueOf(proposal.getString("status")), proposal.optBoolean("suggested"),
            )
        },
        if (json.has("misread")) json.getLong("misread") else null,
    )
}
