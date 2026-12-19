package dev.cairn.agent.shared.orchestrator

import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.llm.contracts.ActionParams
import dev.cairn.agent.shared.llm.contracts.ActionType
import dev.cairn.agent.shared.llm.contracts.NoteCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterfallOrchestratorTest {

    private class KeywordRoute(
        private val keyword: String,
        private val action: suspend (RouteMatch) -> CairnResult,
    ) : DeterministicRoute {
        override fun match(input: String) = if (keyword in input) RouteMatch(input) else null
        override suspend fun run(match: RouteMatch) = action(match)
    }

    private fun noteIntent(text: String) = ActionIntent(
        category = NoteCategory.AUTRE,
        confidence = 0.95f,
        actions = listOf(ActionType.SAVE_NOTE),
        params = ActionParams(rawText = text),
    )

    private class FakeEngine(private val reply: Result<ActionIntent>) : LlmEnginePort, RemoteFallbackPort {
        var calls = 0
        override suspend fun generate(request: LlmRequest): Result<ActionIntent> {
            calls++
            return reply
        }
    }

    private fun router(vararg routes: DeterministicRoute) = DeterministicRouter(routes.toList())

    @Test fun `si une route matche, aucun LLM n'est invoque`() = runTest {
        val llm = FakeEngine(Result.success(noteIntent("llm")))
        val remote = FakeEngine(Result.success(noteIntent("distant")))
        val route = KeywordRoute("note") { CairnResult.Success(it.input) }

        val result = WaterfallOrchestrator(router(route), llm, remote).execute(UserInput("  note pain "))

        assertEquals(CairnResult.Success("note pain"), result)
        assertEquals(0, llm.calls)
        assertEquals(0, remote.calls)
    }

    @Test fun `la premiere route de la liste gagne`() = runTest {
        val first = KeywordRoute("rdv") { CairnResult.PendingAction(7, "À valider") }
        val second = KeywordRoute("rdv") { CairnResult.Success("seconde") }

        val result = WaterfallOrchestrator(router(first, second)).execute(UserInput("rdv demain"))

        assertEquals(CairnResult.PendingAction(7, "À valider"), result)
    }

    @Test fun `une entree vide est refusee sans invoquer le LLM`() = runTest {
        val llm = FakeEngine(Result.success(noteIntent("llm")))
        val orchestrator = WaterfallOrchestrator(router(), llm)

        listOf("", "  \n\t").forEach {
            assertTrue(orchestrator.execute(UserInput(it)) is CairnResult.Error)
        }
        assertEquals(0, llm.calls)
    }

    @Test fun `sans route ni moteur, fallback note si callback fourni`() = runTest {
        val result = WaterfallOrchestrator(router(), noteFallback = { "saved:$it" })
            .execute(UserInput("bonjour"))

        assertEquals(CairnResult.NoteSaved("saved:bonjour"), result)
    }

    @Test fun `sans route ni moteur ni callback, reponse succes simple`() = runTest {
        val result = WaterfallOrchestrator(router()).execute(UserInput("bonjour"))

        assertEquals(CairnResult.Success("Note : bonjour"), result)
    }

    @Test fun `sans route, le LLM local repond et le distant reste inutilise`() = runTest {
        val remote = FakeEngine(Result.success(noteIntent("distant")))

        val result = WaterfallOrchestrator(router(), FakeEngine(Result.success(noteIntent("local"))), remote)
            .execute(UserInput("bonjour"))

        assertTrue(result is CairnResult.Success || result is CairnResult.NoteSaved)
        assertEquals(0, remote.calls)
    }

    @Test fun `si le LLM local echoue, le distant prend le relais`() = runTest {
        val llm = FakeEngine(Result.failure(IllegalStateException("timeout")))

        val result = WaterfallOrchestrator(router(), llm, FakeEngine(Result.success(noteIntent("distant"))))
            .execute(UserInput("bonjour"))

        assertTrue(result is CairnResult.NoteSaved || result is CairnResult.Success)
    }

    @Test fun `une route qui echoue donne une erreur, sans passer au LLM`() = runTest {
        val cause = IllegalStateException("agenda indisponible")
        val llm = FakeEngine(Result.success(noteIntent("llm")))

        val result = WaterfallOrchestrator(router(KeywordRoute("rdv") { throw cause }), llm)
            .execute(UserInput("rdv")) as CairnResult.Error

        assertSame(cause, result.cause)
        assertEquals(0, llm.calls)
    }

    @Test fun `l'annulation de la coroutine n'est pas avalee`() {
        val route = KeywordRoute("rdv") { throw CancellationException("annulé") }

        assertThrows(CancellationException::class.java) {
            runTest { WaterfallOrchestrator(router(route)).execute(UserInput("rdv")) }
        }
    }
}
