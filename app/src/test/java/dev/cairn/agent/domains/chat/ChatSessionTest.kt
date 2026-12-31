package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.home.ManageHome
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChatSessionTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "chat.json") }
    private val home by lazy { ManageHome(File(folder.root, "home.json")) }
    private fun misreadings() = Misreadings(File(folder.root, "misread.json"))
    private fun session(kept: Misreadings = misreadings()) = ChatSession(Understand(), ChatStore(file), kept, home)
    private suspend fun ChatSession.say(text: String) = send(text, ItemSource.MANUAL, KitchenState()) { "réponse" }

    @Test fun `une proposition ne s'ajoute qu'une fois`() = runTest {
        val chat = session()
        chat.say("appeler Paul")
        val reply = chat.messages.value.last()

        assertNotNull(chat.take(reply.id, 0))
        assertNull(chat.take(reply.id, 0))
    }

    @Test fun `un ordre a la maison s'execute, le reste se valide`() = runTest {
        val chat = session()
        chat.say("éteins la lampe de lecture et appelle Paul")
        val reply = chat.messages.value.last()

        assertTrue(home.devices.value.none { it.name == "Lampe de lecture" && it.on })
        assertTrue(reply.text, "• Salon, lampe de lecture : arrêt" in reply.text)
        assertEquals("Appelle Paul", reply.proposals.single().form.title)
    }

    @Test fun `un ordre donne pour plus tard ne change rien maintenant`() = runTest {
        val chat = session()
        val before = home.devices.value
        chat.say("ferme les volets demain à 22h")
        val reply = chat.messages.value.last()

        assertEquals(before, home.devices.value)
        assertTrue(reply.text, "Je ne sais pas encore programmer la maison" in reply.text)
        assertEquals("Ferme les volets", reply.proposals.single().form.title)
        assertEquals(LocalTime.of(22, 0), reply.proposals.single().form.time)
    }

    @Test fun `la conversation survit a la fermeture, puis s'efface`() = runTest {
        val chat = session()
        chat.say("il faut acheter du pain et appeler Paul demain à 14h")
        assertEquals(2, chat.messages.value.last().proposals.size)

        val again = session()
        assertEquals(chat.messages.value, again.messages.value)

        again.clear()
        assertTrue(session().messages.value.isEmpty())
    }

    @Test fun `la proposition completee remplace celle qui attendait`() = runTest {
        val chat = session()
        chat.say("rdv dentiste demain")
        chat.say("14h30")

        val (first, second) = chat.messages.value.filter { !it.mine }.map { it.proposals.single() }
        assertEquals(ProposalStatus.DROPPED, first.status)
        assertEquals(ProposalStatus.PENDING, second.status)
        assertEquals(first.form.date, second.form.date)
        assertTrue(!second.form.incomplete)
    }

    @Test fun `une phrase mal comprise est gardee une fois, meme apres avoir efface la conversation`() = runTest {
        val kept = misreadings()
        val chat = session(kept)
        chat.say("rappeler Paul demain à 14h")
        val reply = chat.messages.value.last()
        assertTrue(chat.reportMisread(reply.id))
        assertTrue(chat.reportMisread(reply.id))

        val misreading = kept.all.value.single()
        assertEquals("rappeler Paul demain à 14h", misreading.phrase)
        assertTrue(misreading.understood, misreading.understood.startsWith("Action : Rappeler Paul, "))
        assertTrue("« rappeler Paul demain à 14h »" in shareText(kept.all.value))
        assertEquals(misreading.id, session().messages.value.last().misread)

        chat.clear()
        assertEquals(listOf(misreading), misreadings().all.value)
        kept.remove(misreading.id)
        assertTrue(misreadings().all.value.isEmpty())
    }

    @Test fun `la reponse dite finit par la question`() {
        val today = LocalDate.of(2026, 12, 30)
        fun reply(text: String, vararg forms: EntryForm) =
            spokenReply(ChatMessage(1, false, text, forms.map { Proposal(it) }), KitchenState(), today)
        val dentist = EntryForm(EntryKind.EVENT, "Dentiste", date = today.plusDays(1))

        assertEquals(
            "Voilà ce que j'ai compris. Dans Agenda : Dentiste, demain. À quelle heure ?",
            reply("Voilà ce que j'ai compris. À quelle heure ?", dentist),
        )
        assertEquals(
            "Voilà ce que j'ai compris. Dans Agenda : Dentiste, demain, à 14 heures 30.",
            reply("Voilà ce que j'ai compris.", dentist.copy(time = LocalTime.of(14, 30))),
        )
        assertEquals("Demain : 9 heures Dentiste. Appeler Paul", reply("Demain :\n• 09:00 Dentiste\n• Appeler Paul"))
    }

    @Test fun `un rappel a heure fixe dit qu'il ne sonnera pas`() = runTest {
        val chat = session()
        chat.say("rappelle-moi d'appeler Paul demain à 14h")
        assertTrue("Je ne sonne pas" in chat.messages.value.last().text)
    }
}
