package dev.cairn.agent.domains.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.domains.home.ManageHome
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.shared.llm.LocalLlm
import dev.cairn.agent.shared.llm.ModelFile
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val CAT = "Léa m'a demandé si on pouvait garder son chat samedi, j'ai dit oui"
private const val KEEP_CAT = """[{"type":"ACTION","titre":"garder le chat de Léa","quand":"samedi"}]"""

@RunWith(RobolectricTestRunner::class)
class SecondReadingTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val model = ModelFile(context)
    private val store by lazy { ChatStore(File(folder.root, "chat.json")) }
    private val chat by lazy { ChatSession(Understand(), store, Misreadings(File(folder.root, "misread.json")), ManageHome(File(folder.root, "home.json"))) }

    private class FakeLlm(val answer: () -> String) : LocalLlm {
        var loaded = false
        var asked = 0
        override suspend fun load(model: File, gpu: Boolean) { loaded = true }
        override suspend fun reply(model: File, gpu: Boolean, instructions: String, message: String): String {
            loaded = true
            asked++
            return answer()
        }
        override fun interrupt() = Unit
        override suspend fun release() { loaded = false }
    }

    @Before fun ready() = model.file.writeText("modele")

    private fun TestScope.reader(llm: LocalLlm) =
        SecondReading(chat, model, llm, context.getSharedPreferences("modele", Context.MODE_PRIVATE), scope = backgroundScope)

    private suspend fun TestScope.say(text: String, reader: SecondReading): ChatMessage {
        chat.send(text, ItemSource.VOICE, KitchenState()) { "réponse" }
        val id = chat.messages.value.last().id
        reader.consider(id)
        runCurrent()
        return chat.messages.value.first { it.id == id }
    }

    @Test fun `une simple note est relue, et l'action ajoutee la remplace sans perdre la phrase`() = runTest {
        val reply = say(CAT, reader(FakeLlm { KEEP_CAT }))

        assertEquals(listOf(EntryKind.NOTE, EntryKind.ACTION), reply.proposals.map { it.form.kind })
        assertEquals(listOf(false, true), reply.proposals.map { it.suggested })
        val action = reply.proposals[1].form
        assertEquals("Garder le chat de Léa", action.title)
        assertEquals("« $CAT »", action.details)
        assertEquals(ItemSource.VOICE, action.source)
        assertEquals(chat.messages.value, store.load())

        chat.take(reply.id, 1)
        assertEquals(listOf(ProposalStatus.DROPPED, ProposalStatus.ADDED), chat.messages.value.last().proposals.map { it.status })
    }

    @Test fun `des courses relues laissent la note en place`() = runTest {
        val reply = say("On est à sec côté café et le frigo est tristement vide de beurre", reader(FakeLlm { """[{"type":"COURSES","titre":"beurre","quand":""}]""" }))

        assertEquals("Courses : beurre", reply.proposals[1].form.text)
        chat.take(reply.id, 1)
        assertEquals(ProposalStatus.PENDING, chat.messages.value.last().proposals[0].status)
    }

    @Test fun `le modele n'est pas appele quand les regles suffisent ou quand la note est demandee`() = runTest {
        val llm = FakeLlm { KEEP_CAT }
        val reader = reader(llm)
        say("il faut appeler Paul", reader)
        say("note que le code est 4512", reader)
        say("Qu'est-ce que j'ai demain ?", reader)
        say("Qu'est-ce que j'ai demain ? Le chat de Léa est gris.", reader)
        assertEquals(0, llm.asked)

        reader.enable(false)
        say(CAT, reader)
        assertEquals(0, llm.asked)

        reader.enable(true)
        model.delete()
        say(CAT, reader)
        assertEquals(0, llm.asked)
    }

    @Test fun `une panne, une note ou une reponse inutilisable ne changent rien`() = runTest {
        for (answer in listOf<() -> String>({ throw UnsatisfiedLinkError() }, { "Bonjour" }, { "[]" }, { """[{"type":"NOTE","titre":"chat"}]""" })) {
            val reader = reader(FakeLlm(answer))
            assertEquals(1, say(CAT, reader).proposals.size)
            assertEquals(null, reader.reading.value)
        }
    }

    @Test fun `une note deja traitee ou une conversation effacee n'est pas completee`() = runTest {
        val id = say(CAT, reader(FakeLlm { "[]" })).id
        val found = ReadModelReply().read(KEEP_CAT)!!.forms
        chat.take(id, 0)
        chat.suggest(id, found)
        assertEquals(1, chat.messages.value.last().proposals.size)

        chat.clear()
        chat.suggest(id, found)
        assertTrue(chat.messages.value.isEmpty())
    }

    @Test fun `la memoire est rendue apres trois minutes sans relecture`() = runTest {
        val llm = FakeLlm { "[]" }
        val reader = reader(llm)
        say(CAT, reader)
        advanceTimeBy(2.minutes)
        say(CAT, reader)
        advanceTimeBy(2.minutes)
        assertTrue(llm.loaded)
        advanceTimeBy(2.minutes)
        assertFalse(llm.loaded)
    }
}
