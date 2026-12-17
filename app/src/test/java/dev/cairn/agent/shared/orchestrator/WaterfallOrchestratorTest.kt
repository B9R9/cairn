package dev.cairn.agent.shared.orchestrator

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

    private class FakeEngine(private val reply: Result<String>) : LlmEnginePort, RemoteFallbackPort {
        var calls = 0
        override suspend fun generate(request: LlmRequest): Result<String> {
            calls++
            return reply
        }
    }

    private fun router(vararg routes: DeterministicRoute) = DeterministicRouter(routes.toList())

    @Test fun `si une route matche, aucun LLM n'est invoque`() = runTest {
        val llm = FakeEngine(Result.success("llm"))
        val remote = FakeEngine(Result.success("distant"))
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
        val llm = FakeEngine(Result.success("llm"))
        val orchestrator = WaterfallOrchestrator(router(), llm)

        listOf("", "  \n\t").forEach {
            assertTrue(orchestrator.execute(UserInput(it)) is CairnResult.Error)
        }
        assertEquals(0, llm.calls)
    }

    @Test fun `sans route ni moteur, la reponse est une erreur claire`() = runTest {
        val result = WaterfallOrchestrator(router()).execute(UserInput("bonjour")) as CairnResult.Error

        assertTrue(result.message.isNotBlank())
    }

    @Test fun `sans route, le LLM local repond et le distant reste inutilise`() = runTest {
        val remote = FakeEngine(Result.success("distant"))

        val result = WaterfallOrchestrator(router(), FakeEngine(Result.success("local")), remote)
            .execute(UserInput("bonjour"))

        assertEquals(CairnResult.LlmFallback("local"), result)
        assertEquals(0, remote.calls)
    }

    @Test fun `si le LLM local echoue, le distant prend le relais`() = runTest {
        val llm = FakeEngine(Result.failure(IllegalStateException("timeout")))

        val result = WaterfallOrchestrator(router(), llm, FakeEngine(Result.success("distant")))
            .execute(UserInput("bonjour"))

        assertEquals(CairnResult.LlmFallback("distant"), result)
    }

    @Test fun `si tous les moteurs echouent, la derniere cause est conservee`() = runTest {
        val cause = IllegalStateException("timeout")

        val result = WaterfallOrchestrator(router(), FakeEngine(Result.failure(cause)))
            .execute(UserInput("bonjour")) as CairnResult.Error

        assertSame(cause, result.cause)
    }

    @Test fun `une route qui echoue donne une erreur, sans passer au LLM`() = runTest {
        val cause = IllegalStateException("agenda indisponible")
        val llm = FakeEngine(Result.success("llm"))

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
