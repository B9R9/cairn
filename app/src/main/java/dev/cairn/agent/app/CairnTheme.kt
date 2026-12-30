package dev.cairn.agent.app

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import dev.cairn.agent.R
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.LocalMood
import dev.cairn.agent.shared.ui.LocalNow
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.Place
import dev.cairn.agent.shared.ui.SkyMood
import dev.cairn.agent.shared.ui.placeOf
import dev.cairn.agent.shared.ui.skyAt
import java.time.Instant
import java.time.ZoneId

private val PLUM = Color(0xFF3A1B45)

/** Aube, le jour : prune et magenta sur fond pêche très clair. */
private val DawnDay = lightColorScheme(
    primary = Color(0xFF7A2F62), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9CC), onPrimaryContainer = PLUM,
    secondary = Color(0xFFA95C86), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9CC), onSecondaryContainer = PLUM,
    tertiary = Color(0xFFE88A6A), onTertiary = PLUM,
    tertiaryContainer = Color(0xFFF3CFE0), onTertiaryContainer = PLUM,
    background = Color(0xFFFFF3EE), onBackground = PLUM,
    surface = Color(0xFFFFF3EE), onSurface = PLUM,
    surfaceVariant = Color(0xFFF7DDD9), onSurfaceVariant = Color(0xFF6B4F70),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    outline = Color(0xFF94718F), outlineVariant = Color(0xFFE9C5C4),
)

/** Aube, la nuit : bleu-violet profond, accents pêche. */
private val DawnNight = darkColorScheme(
    primary = Color(0xFFFFC3A6), onPrimary = PLUM,
    primaryContainer = Color(0xFF5A2F66), onPrimaryContainer = Color(0xFFFFE3D6),
    secondary = Color(0xFFD9A3C4), onSecondary = PLUM,
    secondaryContainer = Color(0xFF4A3470), onSecondaryContainer = Color(0xFFFBE6F0),
    tertiary = Color(0xFFFFE0B0), onTertiary = PLUM,
    tertiaryContainer = Color(0xFF5E3A63), onTertiaryContainer = Color(0xFFFFE3D6),
    background = Color(0xFF16122F), onBackground = Color(0xFFF4EAF5),
    surface = Color(0xFF16122F), onSurface = Color(0xFFF4EAF5),
    surfaceVariant = Color(0xFF3A3160), onSurfaceVariant = Color(0xFFC9B9D6),
    surfaceContainerLowest = Color(0xFF100D24), surfaceContainerLow = Color(0xFF1E1A3D), surfaceContainer = Color(0xFF221D44),
    surfaceContainerHigh = Color(0xFF29234F), surfaceContainerHighest = Color(0xFF29234F),
    outline = Color(0xFF9A8BB0), outlineVariant = Color(0xFF443B6A),
)

private val FOREST = Color(0xFF12372A)

private val Pebbles = lightColorScheme(
    primary = FOREST, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFCB3D), onPrimaryContainer = FOREST,
    secondary = Color(0xFF2D6A52), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFCB3D), onSecondaryContainer = FOREST,
    tertiary = Color(0xFFE0588F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFA9CC), onTertiaryContainer = FOREST,
    background = Color(0xFFF4F5EF), onBackground = FOREST,
    surface = Color(0xFFF4F5EF), onSurface = FOREST,
    surfaceVariant = Color(0xFFE3E7DC), onSurfaceVariant = Color(0xFF4A6257),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    outline = Color(0xFF6C8076), outlineVariant = Color(0xFFCFD7CC),
)

private fun typography(family: FontFamily): Typography {
    fun TextStyle.set(weight: FontWeight) = copy(fontFamily = family, fontWeight = weight, letterSpacing = 0.sp)
    val bold = FontWeight.ExtraBold
    val medium = FontWeight.SemiBold
    val regular = FontWeight.Normal
    return with(Typography()) {
        Typography(
            displayLarge.set(bold), displayMedium.set(bold), displaySmall.set(bold),
            headlineLarge.set(bold).copy(fontSize = 34.sp, lineHeight = 38.sp), headlineMedium.set(bold), headlineSmall.set(bold),
            titleLarge.set(bold), titleMedium.set(bold), titleSmall.set(bold),
            bodyLarge.set(regular), bodyMedium.set(regular), bodySmall.set(regular),
            labelLarge.set(medium), labelMedium.set(medium), labelSmall.set(medium),
        )
    }
}

private val DawnType = typography(
    FontFamily(
        Font(R.font.nunito_400, FontWeight.Normal), Font(R.font.nunito_600, FontWeight.SemiBold),
        Font(R.font.nunito_800, FontWeight.ExtraBold),
    )
)
private val PebblesType = typography(
    FontFamily(
        Font(R.font.rethink_sans_400, FontWeight.Normal), Font(R.font.rethink_sans_600, FontWeight.SemiBold),
        Font(R.font.rethink_sans_800, FontWeight.ExtraBold),
    )
)

private val RoundShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp),
)

/** L'heure du téléphone, relue chaque minute, à chaque changement d'heure et quand [refresh] change. */
@Composable
internal fun rememberNow(refresh: Int): Instant {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(refresh) { now = Instant.now() }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { now = Instant.now() }
        }
        val events = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, events, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return now
}

/** [city] : là où regarder le ciel, sinon la ville du fuseau horaire. [mood] : la météo, si elle est connue. */
@Composable
internal fun CairnTheme(
    look: Look, now: Instant, city: Place? = null, mood: SkyMood = SkyMood.CLEAR, content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val place = remember(zone, city) { city ?: placeOf(context, zone) }
    val sky = remember(now, place) { skyAt(now, place) }
    val dark = look == Look.DAWN && sky.night
    val colors: ColorScheme = when {
        look == Look.PEBBLES -> Pebbles
        dark -> DawnNight
        else -> DawnDay
    }

    // Les icônes du système doivent rester lisibles sur le ciel, quel que soit le réglage du téléphone.
    val view = LocalView.current
    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalLook provides look, LocalSky provides sky, LocalMood provides mood, LocalNow provides now) {
        MaterialTheme(colors, RoundShapes, if (look == Look.PEBBLES) PebblesType else DawnType, content)
    }
}
