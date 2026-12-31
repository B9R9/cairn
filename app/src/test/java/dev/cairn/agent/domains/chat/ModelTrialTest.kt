package dev.cairn.agent.domains.chat

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.shared.llm.LocalLlm
import dev.cairn.agent.shared.llm.ModelFile
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModelTrialTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val clock = Clock.fixed(LocalDateTime.of(2026, 12, 30, 17, 0).atZone(zone).toInstant(), zone)
    private val read = ReadModelReply(clock)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val model = ModelFile(context)

    @Before fun clean() = model.delete()

    private class FakeLlm(val answer: suspend (String) -> String) : LocalLlm {
        var loaded = false
        override suspend fun load(model: File, gpu: Boolean) { loaded = true }
        override suspend fun reply(model: File, gpu: Boolean, instructions: String, message: String): String { loaded = true; return answer(message) }
        override fun interrupt() = Unit
        override suspend fun release() { loaded = false }
    }

    private suspend fun ModelTrial.idle() = withTimeout(5_000) { state.first { it.running == null && !it.importing } }

    @Test fun `le moment recopie par le modele devient une date calculee par Cairn`() {
        val found = read.read(
            """[{"type":"RDV","titre":"dentiste","quand":"demain à 14h"},{"type":"ACTION","titre":"sortir les poubelles","quand":"tous les lundis"},
               {"type":"COURSES","titre":"café, beurre","quand":""}]"""
        )!!.forms

        assertEquals(listOf(EntryKind.EVENT, EntryKind.ACTION, EntryKind.SHOPPING), found.map { it.kind })
        assertEquals("Dentiste", found[0].title)
        assertEquals(LocalDate.of(2026, 12, 31), found[0].date)
        assertEquals(LocalTime.of(14, 0), found[0].time)
        assertEquals(LocalDate.of(2027, 1, 4), found[1].date)
        assertTrue(found[1].repeat != null)
        assertEquals("Courses : café, beurre", found[2].title)
    }

    @Test fun `un moment illisible reste visible dans les details`() {
        val form = read.read("""[{"type":"ACTION","titre":"appeler Paul","quand":"quand il rentrera"}]""")!!.forms.single()

        assertNull(form.date)
        assertEquals("Quand il rentrera", form.details)
    }

    @Test fun `le JSON est lu meme entoure de texte, ou seul sans liste`() {
        val item = """{"type":"NOTE","titre":"code 4512","quand":null}"""

        assertEquals("Code 4512", read.read("Voici :\n```json\n[$item]\n```")!!.forms.single().title)
        assertEquals("", read.read(item)!!.forms.single().details)
        assertEquals(Understood(), read.read("[]"))
        assertEquals(1, read.read("""[{"type":"QUESTION","titre":"programme"}]""")!!.questions.size)
    }

    @Test fun `une reponse sans la forme demandee est refusee`() {
        listOf("Bien sûr !", "", "[{\"type\":\"ACTION\",\"titre\":", "[1, 2]", """[{"type":"MAIL","titre":"écrire"}]""", "} {").forEach {
            assertNull(it, read.read(it))
        }
    }

    @Test fun `la comparaison montre les deux lectures et la reponse inutilisable`() = runBlocking {
        val llm = FakeLlm { if ("Paul" in it) """[{"type":"ACTION","titre":"appeler Paul","quand":""}]""" else "Bonjour" }
        val trial = ModelTrial(model, llm, Understand(clock), read, CoroutineScope(coroutineContext))

        trial.compare(listOf("il faut appeler Paul", " ", "le code est 4512"))
        val state = trial.idle()

        assertEquals(listOf("le code est 4512", "il faut appeler Paul"), state.results.map { it.phrase })
        assertEquals("Action : Appeler Paul", state.results[1].model)
        assertEquals("Action : Appeler Paul", state.results[1].rules)
        assertEquals("Réponse inutilisable : Bonjour", state.results[0].model)
        assertTrue("« il faut appeler Paul »" in trialText(state))
    }

    @Test fun `une panne du moteur s'affiche au lieu de fermer l'app`() = runBlocking {
        val trial = ModelTrial(model, FakeLlm { throw UnsatisfiedLinkError("moteur absent") }, Understand(clock), read, CoroutineScope(coroutineContext))

        trial.compare(listOf("il faut appeler Paul"))

        assertEquals("Le modèle n'a pas pu répondre : moteur absent", trial.idle().problem)
    }

    @Test fun `quitter l'ecran arrete la lecture et rend la memoire`() = runBlocking {
        val llm = FakeLlm { awaitCancellation() }
        val trial = ModelTrial(model, llm, Understand(clock), read, this)

        trial.compare(listOf("il faut appeler Paul"))
        withTimeout(5_000) { trial.state.first { it.running?.startsWith("Lecture") == true } }
        trial.leave()
        trial.idle()
        kotlinx.coroutines.yield()

        assertFalse(llm.loaded)
        assertTrue(trial.state.value.results.isEmpty())
    }

    @Test fun `le fichier choisi est copie puis supprime`() = runBlocking {
        val source = File(context.cacheDir, "telecharge.litertlm").apply { writeText("modele") }
        val trial = ModelTrial(model, FakeLlm { "" }, Understand(clock), read, CoroutineScope(coroutineContext))

        trial.import(Uri.fromFile(source))
        assertEquals(6L, trial.idle().modelBytes)
        assertEquals("modele", model.file.readText())

        trial.deleteModel()
        assertNull(trial.idle().modelBytes)

        trial.import(Uri.fromFile(File(context.cacheDir, "absent")))
        assertTrue(trial.idle().problem!!.startsWith("Import impossible"))
        assertNull(trial.state.value.modelBytes)
    }
}
