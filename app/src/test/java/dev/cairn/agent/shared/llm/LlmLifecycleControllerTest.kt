package dev.cairn.agent.shared.llm

import android.content.ComponentCallbacks2
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Fake bridge pour les tests du cycle de vie. */
private class FakeLlmBridge : LlmBridge {
    var loadCount = 0
    var unloadCount = 0
    var generateCount = 0

    override fun loadModel(path: String, ctxSize: Int, threads: Int): Long {
        loadCount++
        return 1L
    }

    override fun generate(
        handle: Long,
        systemPrompt: String,
        userPrompt: String,
        temp: Float,
        maxTokens: Int,
    ): String {
        generateCount++
        return "{\"tool\":\"test\"}"
    }

    override fun abort(handle: Long) = Unit

    override fun unloadModel(handle: Long) {
        unloadCount++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LlmLifecycleControllerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun makeController(
        bridge: FakeLlmBridge,
        scheduler: TestCoroutineScheduler,
        unloadDelayMs: Long = 45_000L,
    ) = LlmLifecycleController(
        context = context,
        bridge = bridge,
        scope = CoroutineScope(StandardTestDispatcher(scheduler)),
        dispatcher = StandardTestDispatcher(scheduler),
        unloadDelayMs = unloadDelayMs,
        minFreeMemBytes = 0,
        modelPathProvider = { "/fake/model.gguf" },
    )

    @Test fun `modele charge a la demande puis decharge apres 45s`() = runTest {
        val scheduler = TestCoroutineScheduler()
        val bridge = FakeLlmBridge()
        val controller = makeController(bridge, scheduler, unloadDelayMs = 45_000L)

        assertFalse(controller.isLoaded)
        assertEquals(0, bridge.loadCount)

        controller.generate("sys", "user")
        scheduler.runCurrent()
        assertTrue(controller.isLoaded)
        assertEquals(1, bridge.loadCount)

        scheduler.advanceTimeBy(44_000L)
        scheduler.runCurrent()
        assertTrue(controller.isLoaded)
        assertEquals(0, bridge.unloadCount)

        scheduler.advanceTimeBy(1_000L)
        scheduler.runCurrent()
        assertFalse(controller.isLoaded)
        assertEquals(1, bridge.unloadCount)
    }

    @Test fun `onTrimMemory decharge immediatement`() = runTest {
        val scheduler = TestCoroutineScheduler()
        val bridge = FakeLlmBridge()
        val controller = makeController(bridge, scheduler)

        controller.generate("sys", "user")
        scheduler.runCurrent()
        assertTrue(controller.isLoaded)

        controller.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        scheduler.runCurrent()

        assertFalse(controller.isLoaded)
        assertEquals(1, bridge.unloadCount)
    }

    @Test fun `chemin modele null retourne null sans crash`() = runTest {
        val scheduler = TestCoroutineScheduler()
        val bridge = FakeLlmBridge()
        val controller = LlmLifecycleController(
            context = context,
            bridge = bridge,
            scope = CoroutineScope(StandardTestDispatcher(scheduler)),
            dispatcher = StandardTestDispatcher(scheduler),
            modelPathProvider = { null },
        )

        val result = controller.generate("sys", "user")
        scheduler.runCurrent()
        assertEquals(null, result)
        assertEquals(0, bridge.loadCount)
    }
}
