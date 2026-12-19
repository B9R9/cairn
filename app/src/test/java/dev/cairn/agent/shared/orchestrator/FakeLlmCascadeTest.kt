package dev.cairn.agent.shared.orchestrator

import dev.cairn.agent.shared.llm.FakeLocalLlmEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests d'intégration du cascade avec FakeLocalLlmEngine (sans natif). */
class FakeLlmCascadeTest {

    private fun router(vararg routes: DeterministicRoute) = DeterministicRouter(routes.toList())

    @Test fun `cascade note simple va au LLM fake`() = runTest {
        val fakeLlm = FakeLocalLlmEngine()
        val orchestrator = WaterfallOrchestrator(
            router = router(),
            llm = fakeLlm,
            noteFallback = { "saved:$it" },
        )

        val result = orchestrator.execute(UserInput("une note qualquer"))

        assertTrue(result is CairnResult.NoteSaved || result is CairnResult.Success)
    }

    @Test fun `cascade porvoo declenche actions voyage`() = runTest {
        val fakeLlm = FakeLocalLlmEngine()
        val orchestrator = WaterfallOrchestrator(
            router = router(),
            llm = fakeLlm,
        )

        val result = orchestrator.execute(UserInput("voyage a Porvoo demain"))

        assertTrue(result is CairnResult.Success)
        val success = result as CairnResult.Success
        assertTrue(success.message.contains("Itinéraire") || success.message.contains("Porvoo"))
    }

    @Test fun `cascade route deterministe prioritaire sur LLM`() = runTest {
        val fakeLlm = FakeLocalLlmEngine()
        val deterministicRoute = object : DeterministicRoute {
            override fun match(input: String) = if ("rdv" in input) RouteMatch(input) else null
            override suspend fun run(match: RouteMatch) = CairnResult.Success("route deterministe")
        }

        val orchestrator = WaterfallOrchestrator(
            router = router(deterministicRoute),
            llm = fakeLlm,
        )

        val result = orchestrator.execute(UserInput("rdv dentiste demain"))

        assertEquals(CairnResult.Success("route deterministe"), result)
    }

    @Test fun `cascade LLM en echec fallback sur CREATE_NOTE`() = runTest {
        val failingLlm = object : LlmEnginePort {
            override suspend fun generate(request: LlmRequest): Result<dev.cairn.agent.shared.llm.contracts.ActionIntent> =
                Result.failure(Exception("LLM indisponible"))
        }

        val orchestrator = WaterfallOrchestrator(
            router = router(),
            llm = failingLlm,
            noteFallback = { "fallback:$it" },
        )

        val result = orchestrator.execute(UserInput("texte quelconque"))

        assertEquals(CairnResult.NoteSaved("fallback:texte quelconque"), result)
    }

    @Test fun `cascade achat declenche ADD_TO_SHOPPING_LIST`() = runTest {
        val fakeLlm = FakeLocalLlmEngine()
        val orchestrator = WaterfallOrchestrator(
            router = router(),
            llm = fakeLlm,
        )

        val result = orchestrator.execute(UserInput("acheter du pain et du lait"))

        assertTrue(result is CairnResult.Success)
        val success = result as CairnResult.Success
        assertTrue(success.message.contains("liste") || success.message.contains("pain"))
    }
}
