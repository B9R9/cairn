package dev.cairn.agent.domains.capture

import android.content.ClipboardManager
import android.content.Context
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.DeterministicRoute
import dev.cairn.agent.shared.orchestrator.RouteMatch
import dev.cairn.agent.shared.vault.INBOX
import dev.cairn.agent.shared.vault.VaultGateway
import dev.cairn.agent.shared.vault.VaultNotConfigured
import dev.cairn.agent.shared.vault.VaultPermissionLost
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class CaptureSource { VOICE, TEXT, CLIPBOARD, BRAINSTORM }

sealed interface CaptureResult {
    data class Saved(val path: String, val uri: String) : CaptureResult
    sealed interface Failure : CaptureResult { val message: String }
    data object EmptyText : Failure { override val message = "Rien à enregistrer." }
    data object VaultMissing : Failure {
        override val message = "Choisis le vault dans Réglages → Diagnostic système."
    }
    data object VaultAccessLost : Failure {
        override val message = "Accès au vault perdu : choisis-le à nouveau dans Réglages → Diagnostic système."
    }
    data class WriteFailed(override val message: String) : Failure
}

/** Enregistre un texte comme nouvelle note dans « 00 - Inbox/ » et l'indexe. */
class CaptureQuickNote(
    private val vault: VaultGateway,
    private val index: IndexVaultNotes,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) {
    /** Sans verrou, deux captures de la même seconde choisiraient le même nom. */
    private val mutex = Mutex()

    suspend fun capture(text: String, source: CaptureSource): CaptureResult {
        if (text.isBlank()) return CaptureResult.EmptyText
        return try {
            mutex.withLock { write(text.trim(), source) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: VaultNotConfigured) {
            CaptureResult.VaultMissing
        } catch (e: VaultPermissionLost) {
            CaptureResult.VaultAccessLost
        } catch (e: Exception) {
            CaptureResult.WriteFailed("Écriture impossible : ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private suspend fun write(text: String, source: CaptureSource): CaptureResult {
        val time = now()
        val base = "${FILE_STAMP.format(time)} - Cairn"
        val taken = vault.fileNames(INBOX)
        var name = "$base.md"
        var suffix = 2
        while (name in taken) name = "$base-${suffix++}.md"

        // Seules des valeurs fixes vont dans le frontmatter ; le texte libre reste dans le corps.
        val content = """
            |---
            |created: ${CREATED.format(time)}
            |source: ${source.name.lowercase()}
            |tags: [cairn]
            |---
            |
            |""".trimMargin() + text + "\n"
        val note = vault.create(INBOX, name, content)
        // La note est écrite : un échec d'indexation sera rattrapé à la prochaine synchronisation.
        try {
            index.index(note, content)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Cairn", "Note non indexée", e)
        }
        return CaptureResult.Saved(note.path, note.uri)
    }
}

/** « note : acheter du pain » ou « capture idée… », sans LLM. */
class CaptureRoute(private val capture: CaptureQuickNote) : DeterministicRoute {
    override fun match(input: String): RouteMatch? =
        COMMAND.matchEntire(input)?.let { RouteMatch(input, mapOf("text" to it.groupValues[1])) }

    override suspend fun run(match: RouteMatch): CairnResult =
        when (val result = capture.capture(match.values.getValue("text"), CaptureSource.TEXT)) {
            is CaptureResult.Saved -> CairnResult.Success("Note enregistrée : ${result.path}")
            is CaptureResult.Failure -> CairnResult.Error(result.message)
        }
}

/** « note : … » demande seulement une note : l'analyser l'enregistrerait une seconde fois via [CaptureRoute]. */
fun isNoteCommand(text: String): Boolean = COMMAND.matches(text.trim())

/** Texte du presse-papiers, ou null s'il est vide ou non textuel (image, fichier). App au premier plan requise. */
fun clipboardText(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java)
        .primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)?.text?.toString()?.takeIf { it.isNotBlank() }

private val COMMAND = Regex("(?:note|noter|capture)(?:\\s*:\\s*|\\s+)(.+)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")
private val CREATED = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
