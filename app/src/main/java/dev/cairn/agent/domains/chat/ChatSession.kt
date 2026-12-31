package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.home.ManageHome
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.modules.ModuleReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class ProposalStatus { PENDING, ADDED, DROPPED }

/** Une action déduite, à valider. Elle n'existe que dans la conversation tant qu'elle n'est pas ajoutée. */
internal data class Proposal(
    val form: EntryForm, val status: ProposalStatus = ProposalStatus.PENDING,
    /** Trouvée par le LLM en relisant la phrase, à côté de la note des règles. */
    val suggested: Boolean = false,
)

internal data class ChatMessage(
    val id: Long,
    val mine: Boolean,
    val text: String,
    val proposals: List<Proposal> = emptyList(),
    /** Signalement « Mal compris » de cette réponse, s'il y en a un. */
    val misread: Long? = null,
)

/** La conversation avec Cairn. Ne s'utilise que depuis le thread principal. */
internal class ChatSession(
    private val understand: Understand, private val store: ChatStore, private val misreadings: Misreadings,
    private val home: ManageHome,
) {
    private val _messages = MutableStateFlow(store.load())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private fun change(next: List<ChatMessage>) {
        _messages.value = next.takeLast(MAX_MESSAGES)
        store.save(_messages.value)
    }

    private fun say(mine: Boolean, text: String, proposals: List<Proposal> = emptyList()) =
        change(_messages.value + ChatMessage((_messages.value.lastOrNull()?.id ?: 0) + 1, mine, text, proposals))

    /** [answer] lit les données au moment de la question. */
    suspend fun send(
        text: String, source: ItemSource, kitchen: KitchenState, modules: ModuleReader = ModuleReader.NONE, answer: suspend (Question) -> String,
    ) {
        if (text.isBlank()) return
        // Seule la dernière réponse de Cairn peut attendre une précision.
        val last = _messages.value.lastOrNull()?.takeIf { !it.mine }
        val index = last?.proposals?.indexOfFirst { it.status == ProposalStatus.PENDING && it.form.incomplete } ?: -1
        val awaiting = if (index < 0) null else last!!.proposals[index].form

        say(true, text.trim())
        val found = understand.understand(text, source, kitchen, awaiting, home.devices.value, modules)
        if (last != null && (found.completes || found.cancels)) set(last.id, index, ProposalStatus.DROPPED)
        if (found.cancels) return say(false, "D'accord, je laisse tomber.")

        val answers = found.home.map(home::answer) + found.questions.map { answer(it) }
        val intro = when {
            found.forms.isEmpty() && answers.isEmpty() -> "Dis-moi ce que tu as à faire, à noter ou à acheter."
            found.forms.isEmpty() -> null
            else -> proposalText(found.forms, text, found.homeLater)
        }
        say(false, (answers + listOfNotNull(intro)).joinToString("\n\n"), found.forms.map(::Proposal))
    }

    fun form(message: Long, index: Int): EntryForm? = proposal(message, index)?.form

    /** Réserve la proposition, ou null si elle est déjà traitée : un double tap ne doit pas l'ajouter deux fois. */
    fun take(message: Long, index: Int): EntryForm? {
        val proposal = proposal(message, index)?.takeIf { it.status == ProposalStatus.PENDING } ?: return null
        set(message, index, ProposalStatus.ADDED)
        return proposal.form
    }

    fun set(message: Long, index: Int, status: ProposalStatus, form: EntryForm? = null) = change(
        _messages.value.map { m ->
            if (m.id != message) return@map m
            val chosen = m.proposals.getOrNull(index)
            // L'action relue garde la phrase entière dans ses détails : la note ferait double emploi.
            val replaces = status == ProposalStatus.ADDED && chosen?.suggested == true && (form ?: chosen.form).kind == EntryKind.ACTION
            m.copy(proposals = m.proposals.mapIndexed { i, p ->
                when {
                    i == index -> p.copy(form = form ?: p.form, status = status)
                    replaces && !p.suggested && p.status == ProposalStatus.PENDING -> p.copy(status = ProposalStatus.DROPPED)
                    else -> p
                }
            })
        }
    )

    /** La phrase à faire relire par le LLM, si [message] n'en a tiré qu'une note que personne n'a demandée ni traitée. */
    fun toReread(message: Long): String? {
        val at = _messages.value.indexOfFirst { it.id == message && !it.mine }
        val reply = _messages.value.getOrNull(at) ?: return null
        // Une réponse qui commence autrement a aussi répondu à une question ou commandé la maison : ne pas le refaire.
        if (!reply.text.startsWith(UNDERSTOOD)) return null
        val proposals = reply.proposals
        if (proposals.isEmpty() || proposals.any { it.suggested || it.form.kind != EntryKind.NOTE || it.status != ProposalStatus.PENDING }) return null
        return _messages.value.take(at).lastOrNull { it.mine }?.text?.takeIf { !Vocabulary.ORDER_NOTE.containsMatchIn(it) }
    }

    /** Ajoute à [message] ce que le LLM a trouvé. La note des règles reste : elle seule garde la phrase exacte. */
    fun suggest(message: Long, found: List<EntryForm>) {
        val phrase = toReread(message) ?: return
        val forms = found.filter { it.kind != EntryKind.NOTE }.map {
            if (it.kind == EntryKind.ACTION) it.copy(details = listOf(it.details, "« $phrase »").filter(String::isNotEmpty).joinToString("\n")) else it
        }
        if (forms.isEmpty()) return
        change(_messages.value.map { m ->
            if (m.id != message) m else m.copy(
                text = m.text + "\n" + (listOf("En relisant ta phrase, je te propose aussi autre chose.") + listOfNotNull(missing(forms))).joinToString(" "),
                proposals = m.proposals + forms.map { Proposal(it.copy(source = m.proposals.first().form.source), suggested = true) },
            )
        })
    }

    /** Garde la phrase à laquelle [message] répond, avec ce qui en a été compris. Faux si rien n'a pu être enregistré. */
    fun reportMisread(message: Long): Boolean {
        val at = _messages.value.indexOfFirst { it.id == message }
        val reply = _messages.value.getOrNull(at) ?: return false
        val phrase = _messages.value.take(at).lastOrNull { it.mine } ?: return false
        // Un double tap ne doit pas garder la phrase deux fois.
        if (reply.misread != null && misreadings.all.value.any { it.id == reply.misread }) return true
        val id = misreadings.add(phrase.text, understoodText(reply)) ?: return false
        change(_messages.value.map { if (it.id == message) it.copy(misread = id) else it })
        return true
    }

    /** Efface la conversation. Ce qui a été ajouté reste dans les apps. */
    fun clear() = change(emptyList())

    private fun proposal(message: Long, index: Int) = _messages.value.find { it.id == message }?.proposals?.getOrNull(index)

    private companion object {
        const val MAX_MESSAGES = 200
    }
}

private const val UNDERSTOOD = "Voilà ce que j'ai compris."
private val REMIND = Regex("rappelle[rz]?[- ]moi|me rappeler", RegexOption.IGNORE_CASE)

/** Ce qu'il reste à demander, ou null. */
private fun missing(forms: List<EntryForm>): String? = forms.firstOrNull { it.incomplete }
    ?.let { if (it.date == null) "Quel jour et à quelle heure ?" else "À quelle heure ?" }

private fun proposalText(forms: List<EntryForm>, request: String, homeLater: Boolean): String {
    val intro = if (forms.size == 1) UNDERSTOOD else "J'ai compris ${forms.size} choses."
    val more = missing(forms) ?: when {
        homeLater -> "Je ne sais pas encore programmer la maison : c'est une action à faire toi-même."
        // Le dire maintenant, plutôt que de laisser attendre une alarme qui ne viendra pas.
        REMIND.containsMatchIn(request) && forms.any { it.time != null } ->
            "Je ne sonne pas encore pour une action : tu la retrouveras dans Aujourd'hui."
        else -> null
    }
    return listOfNotNull(intro, more).joinToString(" ")
}
