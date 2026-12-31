package dev.cairn.agent.domains.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.ui.Drawing
import dev.cairn.agent.shared.ui.Inks
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.PEBBLE_COLORS
import dev.cairn.agent.shared.ui.PebbleShape
import dev.cairn.agent.shared.ui.Pen
import dev.cairn.agent.shared.ui.RidgeTile
import dev.cairn.agent.shared.ui.byNight
import dev.cairn.agent.shared.ui.compactHeader

@Composable
private fun inksOf(app: MiniApp): Inks {
    val pebbles = LocalLook.current == Look.PEBBLES
    val night = LocalSky.current.night && !pebbles
    return remember(app, pebbles, night) {
        if (pebbles) PEBBLE_COLORS.filter { it != app.color }.let { others ->
            Inks(Color(0xFF14352A), others[0], others[1], Color(0xFFFFFDF6), Color(0xFFF0765A), Color(0xFFFFE08A))
        } else {
            fun shade(color: Color) = if (night) lerp(color, Color(0xFF2A2250), 0.16f) else color
            Inks(if (night) lerp(app.scene[4], Color.White, 0.2f) else app.scene[4], shade(app.scene[3]), shade(app.scene[2]), shade(Color(0xFFFFFAF0)), shade(Color(0xFFF0826B)), shade(Color(0xFFFFCB66)))
        }
    }
}

/** Le dessin d'une app, dans un carré. Il ne dit rien de plus que le nom écrit à côté. */
@Composable
internal fun AppArt(app: MiniApp, modifier: Modifier = Modifier) {
    val inks = inksOf(app)
    val draw = ART[app] ?: return
    Drawing(inks, modifier, draw)
}

/** Le grand dessin en haut d'une app. Il laisse la place au contenu sur un petit écran. */
@Composable
internal fun AppBanner(app: MiniApp, modifier: Modifier = Modifier) {
    if (compactHeader()) return
    val pebbles = LocalLook.current == Look.PEBBLES
    val night = LocalSky.current.night && !pebbles
    Box(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(152.dp)
            .clip(if (pebbles) PebbleShape(app.pebble) else MaterialTheme.shapes.extraLarge).background(app.color),
        Alignment.BottomCenter,
    ) {
        if (!pebbles) RidgeTile(if (night) app.scene.map { it.byNight() } else app.scene, app.pebble.toFloat(), night, Modifier.matchParentSize())
        AppArt(app, Modifier.fillMaxHeight().padding(top = 12.dp, bottom = 6.dp))
    }
}

private val ART: Map<MiniApp, Pen.() -> Unit> = mapOf(
    MiniApp.NOTIFICATIONS to {
        dot(74f, 26f, 13f, gold)
        fill("M50 14 C31 14 27 30 27 46 C27 62 20 68 16 74 L84 74 C80 68 73 62 73 46 C73 30 69 14 50 14 Z", mid)
        fill("M50 14 C31 14 27 30 27 46 C27 62 20 68 16 74 L36 74 C40 60 34 30 50 14 Z", light)
        box(14f, 72f, 72f, 8f, dark, 4f); dot(50f, 85f, 7f, coral); dot(50f, 13f, 5f, dark)
        line("M10 38 C6 46 6 54 9 61 M90 44 C93 50 93 56 91 62", dark)
    },
    MiniApp.PEOPLE to {
        fill("M8 92 C8 68 18 60 32 60 C46 60 56 68 56 92 Z", mid); dot(32f, 43f, 14f, paper)
        fill("M17 42 C16 26 48 24 47 42 C40 40 34 36 32 32 C28 38 24 41 17 42 Z", dark)
        fill("M46 92 C46 72 54 66 67 66 C80 66 90 72 90 92 Z", coral); dot(67f, 51f, 12f, paper)
        fill("M54 54 C50 34 84 34 80 54 C78 48 74 44 67 44 C60 44 56 48 54 54 Z", gold)
        heart(50f, 17f, 7f, coral)
    },
    MiniApp.PAPERS to {
        fill("M20 24 L60 16 L74 84 L34 92 Z", light)
        fill("M30 14 L66 14 L80 28 L80 90 L30 90 Z", paper); fill("M66 14 L66 28 L80 28 Z", mid)
        line("M40 38 L70 38 M40 48 L70 48 M40 58 L60 58", mid)
        dot(66f, 74f, 10f, coral); line("M61 74 L65 78 L72 70", paper)
        dot(20f, 66f, 9f, gold); dot(20f, 66f, 3.5f, dark); line("M20 75 L20 92 M20 86 L26 86 M20 92 L25 92", gold, 4f)
    },
    MiniApp.SCHOOL to {
        fill("M64 8 L74 12 L64 42 L54 38 Z", gold); fill("M64 8 L74 12 L72 2 Z", dark)
        box(30f, 12f, 8f, 34f, coral, 2f); line("M40 26 C40 14 60 14 60 26", dark, 4f)
        fill("M22 48 C22 30 34 24 50 24 C66 24 78 30 78 48 L78 84 C78 90 74 92 70 92 L30 92 C26 92 22 90 22 84 Z", mid)
        box(14f, 54f, 10f, 28f, dark, 5f); box(76f, 54f, 10f, 28f, dark, 5f)
        box(31f, 58f, 38f, 26f, light, 5f); line("M31 66 L69 66", dark, 2.5f); box(46f, 63f, 8f, 9f, gold, 2f)
        dot(41f, 42f, 3f, paper); dot(59f, 42f, 3f, paper); line("M44 48 C47 51 53 51 56 48", paper, 2.5f)
    },
    MiniApp.HOUSEHOLD to {
        box(66f, 18f, 9f, 22f, dark, 1f); line("M71 12 C67 7 75 5 71 0", light)
        box(20f, 42f, 60f, 50f, paper, 3f); fill("M10 48 L50 14 L90 48 Z", coral)
        box(43f, 64f, 16f, 28f, mid, 3f); dot(55f, 79f, 1.6f, gold)
        box(26f, 54f, 12f, 12f, gold, 2f); box(64f, 54f, 12f, 12f, gold, 2f); line("M32 54 L32 66 M26 60 L38 60 M70 54 L70 66 M64 60 L76 60", dark, 1.6f)
        dot(14f, 82f, 9f, mid, 10f); dot(88f, 84f, 8f, light, 8f)
    },
    MiniApp.COUPLE to {
        heart(36f, 18f, 9f, coral); heart(62f, 12f, 6f, light)
        box(20f, 52f, 60f, 40f, mid, 4f); box(15f, 42f, 70f, 14f, light, 4f); box(44f, 42f, 12f, 50f, gold)
        fill("M50 42 C36 22 18 30 28 40 C34 44 44 43 50 42 Z", coral); fill("M50 42 C64 22 82 30 72 40 C66 44 56 43 50 42 Z", coral); dot(50f, 41f, 5f, dark)
    },
    MiniApp.CUSTODY to {
        house(2f, 46f, 40f, paper, coral, dark); house(58f, 46f, 40f, paper, mid, dark)
        line("M22 38 C30 14 66 14 76 34", dark); fill("M80 28 L77 42 L68 32 Z", dark)
        dot(45f, 76f, 3f, gold); dot(55f, 76f, 3f, gold); dot(50f, 80f, 7f, gold); dot(50f, 91f, 6f, gold, 5f)
        dot(47.6f, 79f, 1f, dark); dot(52.4f, 79f, 1f, dark); heart(48f, 12f, 5f, coral)
    },
    MiniApp.HEALTH to {
        box(26f, 14f, 34f, 14f, dark, 4f); box(22f, 26f, 42f, 66f, mid, 9f); box(22f, 42f, 42f, 34f, paper)
        box(39f, 47f, 8f, 24f, coral, 2f); box(31f, 55f, 24f, 8f, coral, 2f)
        box(68f, 70f, 12f, 22f, gold, 6f); box(68f, 70f, 12f, 11f, coral, 5f); dot(88f, 86f, 6f, paper); line("M84 86 L92 86", light, 2f)
        heart(80f, 40f, 9f, light)
    },
    MiniApp.ELDERS to {
        line("M84 92 L84 34 M76 92 L92 92", dark); fill("M74 36 L79 16 L89 16 L94 36 Z", gold)
        fill("M20 60 C16 24 28 20 42 20 C56 20 68 24 64 60 Z", mid)
        box(8f, 50f, 16f, 36f, light, 8f); box(60f, 50f, 16f, 36f, light, 8f); box(20f, 60f, 44f, 26f, mid, 5f); box(20f, 60f, 44f, 10f, light, 5f)
        box(14f, 85f, 6f, 7f, dark, 1f); box(64f, 85f, 6f, 7f, dark, 1f)
        box(29f, 38f, 26f, 23f, paper, 6f); heart(42f, 49f, 7f, coral)
    },
    MiniApp.SPORT to {
        box(70f, 26f, 18f, 66f, light, 6f); box(73f, 16f, 12f, 12f, dark, 3f); box(70f, 48f, 18f, 20f, paper)
        fill("M8 60 C14 62 20 58 24 50 L40 56 C46 70 58 72 66 76 C70 79 69 86 66 86 L10 86 C6 80 6 68 8 60 Z", coral)
        box(6f, 84f, 62f, 8f, paper, 4f); line("M32 60 L38 55 M38 65 L44 60 M45 70 L50 65", paper, 2.6f); fill("M8 60 C14 62 20 58 24 50 L30 52 C28 66 18 72 7 72 Z", dark)
        line("M12 36 L34 36 M22 26 L48 26 M6 46 L16 46", gold, 3.4f)
    },
    MiniApp.CELLAR to {
        box(29f, 8f, 12f, 26f, dark, 3f); fill("M29 30 L41 30 C41 40 50 42 50 54 L50 88 C50 91 48 92 46 92 L24 92 C22 92 20 91 20 88 L20 54 C20 42 29 40 29 30 Z", mid)
        box(20f, 58f, 30f, 20f, paper); dot(35f, 68f, 5f, coral); box(28f, 8f, 14f, 8f, gold, 2f)
        fill("M60 38 L88 38 C89 56 84 64 74 64 C64 64 59 56 60 38 Z", paper); fill("M60.5 48 L87.5 48 C87 58 82 64 74 64 C66 64 61 58 60.5 48 Z", coral)
        line("M74 64 L74 89", paper, 3.4f); box(63f, 88f, 22f, 4f, paper, 2f)
    },
    MiniApp.WARDROBE to {
        line("M6 14 L94 14", dark, 4f); line("M34 24 C34 18 40 18 40 22 C40 26 34 25 34 30 M74 24 C74 18 80 18 80 22 C80 26 74 25 74 30", dark, 2.4f)
        fill("M24 32 L44 32 L62 44 L55 56 L48 52 L48 90 L20 90 L20 52 L13 56 L6 44 Z", mid); fill("M26 32 C28 40 40 40 42 32 Z", paper)
        line("M20 62 L48 62 M20 70 L48 70", light, 4f)
        fill("M67 32 L81 32 L82 50 L94 88 L56 88 L66 50 Z", coral); box(65f, 48f, 18f, 5f, gold, 2f)
    },
    MiniApp.LIBRARY to {
        box(14f, 78f, 72f, 14f, mid, 3f); box(20f, 81f, 66f, 8f, paper); box(20f, 64f, 62f, 14f, coral, 3f); box(20f, 67f, 56f, 8f, paper); box(12f, 78f, 10f, 14f, dark, 3f); box(74f, 64f, 10f, 14f, dark, 3f)
        fill("M50 28 C40 18 24 18 14 22 L14 58 C24 54 40 54 50 62 Z", paper); fill("M50 28 C60 18 76 18 86 22 L86 58 C76 54 60 54 50 62 Z", light)
        line("M22 30 C30 28 38 30 43 33 M22 39 C30 37 38 39 43 42 M57 33 C62 30 70 28 78 30 M57 42 C62 39 70 37 78 39", dark, 2f)
        fill("M66 20 L74 19 L74 38 L70 34 L66 38 Z", coral)
    },
    MiniApp.SCREEN to {
        line("M40 14 L50 24 L62 10", dark); box(6f, 22f, 76f, 54f, dark, 7f); box(12f, 28f, 64f, 42f, light, 4f)
        dot(62f, 40f, 6f, gold); fill("M12 62 C24 48 34 52 44 60 C54 52 66 54 76 62 L76 68 C76 70 74 70 72 70 L16 70 C13 70 12 69 12 66 Z", mid)
        fill("M37 38 L55 49 L37 60 Z", paper); box(26f, 76f, 6f, 14f, dark, 2f); box(56f, 76f, 6f, 14f, dark, 2f)
        dot(76f, 60f, 6f, paper); dot(85f, 57f, 6.5f, gold); dot(92f, 62f, 5.5f, paper); fill("M68 62 L98 62 L93 92 L73 92 Z", coral); fill("M76 62 L82 62 L81 92 L77.5 92 Z M88 62 L93 62 L89 92 L86 92 Z", paper)
    },
    MiniApp.MUSIC to {
        box(8f, 40f, 72f, 52f, mid, 8f); dot(40f, 64f, 22f, dark); dot(40f, 64f, 15f, mid, 15f); dot(40f, 64f, 13f, dark); dot(40f, 64f, 7f, coral); dot(40f, 64f, 1.8f, paper)
        dot(71f, 48f, 4f, gold); line("M71 48 L70 70 L60 76", paper); dot(71f, 84f, 3f, light)
        line("M66 30 L66 8 L88 3 L88 24", dark, 4f); dot(61f, 31f, 6f, dark, 4.6f); dot(83f, 25f, 6f, dark, 4.6f); line("M24 30 L24 16 C24 20 32 20 31 27", coral, 3f); dot(20f, 31f, 4.6f, coral, 3.6f)
    },
    MiniApp.PROJECTS to {
        line("M6 30 C22 34 34 28 46 20", paper, 2.4f); fill("M46 22 L84 6 C90 4 92 8 88 11 L76 18 L74 34 L69 35 L66 23 L55 27 L51 33 L47 33 Z", coral)
        line("M38 46 L38 38 L62 38 L62 46", dark, 4.5f); box(14f, 45f, 72f, 47f, mid, 8f); box(26f, 45f, 7f, 47f, dark); box(67f, 45f, 7f, 47f, dark)
        dot(50f, 62f, 9f, gold); fill("M38 84 L48 74 L52 78 L56 73 L64 84 Z", paper)
    },
    MiniApp.OUTINGS to {
        fill("M10 42 L46 20 L82 42 Z", coral); dot(46f, 34f, 4f, paper); box(10f, 42f, 72f, 7f, paper, 1f)
        box(16f, 49f, 9f, 34f, paper); box(33f, 49f, 9f, 34f, paper); box(50f, 49f, 9f, 34f, paper); box(67f, 49f, 9f, 34f, paper); box(8f, 83f, 76f, 9f, light, 1f)
        line("M46 20 L46 6", dark, 2.4f); fill("M46 5 L60 9 L46 14 Z", gold)
        line("M89 92 L89 66", dark); dot(89f, 60f, 10f, mid, 15f)
    },
    MiniApp.HOMEWORK to {
        fill("M58 40 L88 84 L30 84 Z", gold.copy(alpha = 0.45f)); line("M80 90 L88 56 L66 26", dark, 4f); fill("M50 30 L68 16 L78 34 L56 46 Z", coral); box(68f, 87f, 26f, 5f, dark, 2.5f)
        fill("M34 72 C26 66 14 66 6 69 L6 90 C14 87 26 87 34 92 Z", paper); fill("M34 72 C42 66 54 66 62 69 L62 90 C54 87 42 87 34 92 Z", light)
        line("M12 75 C18 73 24 74 28 77 M12 81 C18 79 24 80 28 83", mid, 1.8f); fill("M40 80 L58 58 L63 62 L45 84 L39 86 Z", mid); fill("M58 58 L63 62 L66 58 L61 54 Z", coral)
    },
)
