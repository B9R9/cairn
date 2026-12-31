package dev.cairn.agent.domains.home

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadHomeTest {
    private val now = LocalDateTime.of(2026, 12, 30, 17, 0)
    private fun read(text: String) = readHome(text, DEMO_HOME, now)
    private fun ids(vararg ids: String) = ids.toSet()
    private val on = HomeChange.Switch(true)
    private val off = HomeChange.Switch(false)
    private fun all(vararg kinds: DeviceKind) = DEMO_HOME.filter { it.kind in kinds }.map { it.id }.toSet()
    private val salon = ids("salon-plafonnier", "salon-lecture")

    @Test fun `chaque ordre touche les bons appareils`() {
        val expected = mapOf(
            "éteins la lumière du salon" to HomeRequest.Do(salon, off),
            "éteindre la lumière du salon" to HomeRequest.Do(salon, off),
            "éteins la lumière maintenant" to HomeRequest.Do(all(DeviceKind.LIGHT), off),
            "Allume le plafonnier" to HomeRequest.Do(ids("salon-plafonnier"), on),
            "allume la lampe de chevet de la chambre" to HomeRequest.Do(ids("chambre-chevet"), on),
            "allume le salon et la cuisine" to HomeRequest.Do(salon + "cuisine-suspension", on),
            "allume la cafetière" to HomeRequest.Do(ids("cuisine-cafetiere"), on),
            "éteins tout" to HomeRequest.Do(all(DeviceKind.LIGHT, DeviceKind.PLUG), off),
            "éteins tout sauf le salon" to HomeRequest.Do(all(DeviceKind.LIGHT, DeviceKind.PLUG) - salon, off),
            "éteins toutes les lumières sauf la lampe de lecture" to HomeRequest.Do(all(DeviceKind.LIGHT) - "salon-lecture", off),
            "baisse la lumière du salon à 30 %" to HomeRequest.Do(salon, HomeChange.Level(30.0)),
            "ferme les volets" to HomeRequest.Do(all(DeviceKind.SHUTTER), off),
            "ouvre les volets à moitié" to HomeRequest.Do(all(DeviceKind.SHUTTER), HomeChange.Level(50.0)),
            "mets le chauffage à 19 degrés" to HomeRequest.Do(all(DeviceKind.HEATING), HomeChange.Level(19.0)),
            "mets le chauffage à 19,5" to HomeRequest.Do(all(DeviceKind.HEATING), HomeChange.Level(19.5)),
            "mets le chauffage de la chambre à dix-neuf degrés et demi" to HomeRequest.Do(ids("chambre-chauffage"), HomeChange.Level(19.5)),
            "mets 21 degrés dans le salon" to HomeRequest.Do(ids("salon-chauffage"), HomeChange.Level(21.0)),
            "monte le chauffage de deux degrés" to HomeRequest.Do(all(DeviceKind.HEATING), HomeChange.Step(2.0)),
            "monte un peu le chauffage du salon" to HomeRequest.Do(ids("salon-chauffage"), HomeChange.Step(1.0)),
        )
        for ((phrase, request) in expected) assertEquals(phrase, HomeReading(listOf(request)), read(phrase))
    }

    @Test fun `plusieurs ordres se suivent, et le reste va aux autres apps`() {
        assertEquals(
            HomeReading(listOf(HomeRequest.Do(ids("cuisine-suspension"), off), HomeRequest.Do(salon, on))),
            read("éteins la lumière de la cuisine et allume celle du salon"),
        )
        assertEquals(HomeReading(listOf(HomeRequest.Do(salon, off)), rest = "appelle Paul"), read("éteins la lumière du salon et appelle Paul"))
    }

    @Test fun `un ordre pour plus tard ne s'execute pas`() {
        for (phrase in listOf(
            "ferme les volets de la chambre à 22h", "demain matin ouvre les volets", "dans 10 minutes, éteins la lumière",
            "éteins la lumière et ferme les volets demain à 8h", "allume la lumière du salon ce soir",
        )) assertEquals(HomeReading(later = phrase), read(phrase))
    }

    @Test fun `ce qui n'est pas un ordre a la maison ne la touche pas`() {
        for (phrase in listOf(
            "il faut éteindre la lumière", "éteins pas la lumière", "n'allume pas la lumière", "éteins la lumière quand je pars", "éteins le four",
            "allume les bougies", "ferme la porte", "monte la lampe au grenier", "mets la lampe dans la liste de courses", "passe à la pharmacie",
            "règle la facture", "ouvre un compte", "et si on changeait la lampe",
        )) assertEquals(HomeReading(rest = phrase), read(phrase))
    }

    @Test fun `un ordre impossible est refuse, sans rien changer`() {
        for (phrase in listOf("allume la lumière du garage", "mets le chauffage à 45 degrés", "mets la lumière à 20 degrés", "ouvre les volets de la cuisine", "éteins tout sauf le garage")) {
            assertTrue(phrase, read(phrase).requests.single() is HomeRequest.Refuse)
        }
    }

    @Test fun `une question lit l'etat`() {
        assertEquals(HomeRequest.Ask(all(DeviceKind.LIGHT), true), readHomeQuestion("quelles lumières sont allumées ?", DEMO_HOME))
        assertEquals(HomeRequest.Ask(all(DeviceKind.SHUTTER)), readHomeQuestion("est-ce que les volets sont fermés ?", DEMO_HOME))
        assertEquals(HomeRequest.Ask(ids("salon-chauffage")), readHomeQuestion("le chauffage du salon est réglé sur combien ?", DEMO_HOME))
        for (other in listOf("qui a éteint la lumière ?", "pourquoi le chauffage est en panne ?", "Tout va bien ?", "Qu'est-ce que j'ai demain ?")) {
            assertNull(other, readHomeQuestion(other, DEMO_HOME))
        }
    }

    @Test fun `chaque appareil change selon ce qu'il est`() {
        fun device(id: String) = DEMO_HOME.first { it.id == id }
        val lamp = device("salon-lecture")
        assertEquals("arrêt", lamp.with(off).state())
        assertEquals("marche, 60 %", lamp.with(off).with(on).state())
        assertEquals("marche, 40 %", lamp.with(HomeChange.Step(-20.0)).state())
        assertEquals("marche, 60 %", lamp.with(HomeChange.Level(0.0)).with(on).state())
        assertEquals("arrêt", device("salon-plafonnier").with(HomeChange.Step(-20.0)).state())
        assertEquals("fermé", device("salon-volet").with(off).state())
        assertEquals("ouvert à 50 %", device("salon-volet").with(HomeChange.Level(50.0)).state())
        assertEquals("réglé sur 20,5°", device("salon-chauffage").with(HomeChange.Step(0.5)).state())
        assertEquals("réglé sur 30°", device("salon-chauffage").with(HomeChange.Step(50.0)).state())
    }
}
