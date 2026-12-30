package dev.cairn.agent.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.R
import dev.cairn.agent.shared.ui.DawnScene
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Look

private const val RISE = 1100
private const val LEAVE = 350

/**
 * L'app et, à son ouverture, la page qui la précède : le jour se lève derrière le cairn jusqu'à l'heure qu'il est.
 * L'app se charge dessous pendant ce temps. Un toucher passe la page, et sans animations système elle ne s'arrête pas.
 */
@Composable
internal fun WithLaunchScreen(enabled: Boolean, content: @Composable () -> Unit) {
    var shown by rememberSaveable { mutableStateOf(enabled) }
    Box(Modifier.fillMaxSize()) {
        content()
        if (shown) LaunchScreen { shown = false }
    }
}

@Composable
private fun LaunchScreen(onDone: () -> Unit) {
    val rise = remember { Animatable(0f) }
    val leave = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        rise.animateTo(1f, tween(RISE, easing = FastOutSlowInEasing))
        leave.animateTo(1f, tween(LEAVE))
        onDone()
    }
    val ground = MaterialTheme.colorScheme.background
    val height = LocalConfiguration.current.screenHeightDp.dp
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1 - leave.value }
            .background(colorResource(R.color.launch))
            .pointerInput(Unit) { detectTapGestures { onDone() } }
            .clearAndSetSemantics { },
        Alignment.Center,
    ) {
        if (LocalLook.current == Look.DAWN) {
            val sky = LocalSky.current
            val top = with(LocalDensity.current) { (height * 0.12f).toPx() }
            DawnScene(
                sky.copy(course = sky.course * rise.value), ground, height * 0.55f, Modifier.fillMaxSize().alpha(rise.value),
            ) { top }
        } else Box(Modifier.fillMaxSize().alpha(rise.value).background(ground))
        // Même image, même taille et même place que sur l'écran de démarrage d'Android : le passage ne se voit pas.
        Image(painterResource(R.drawable.launch_cairn), null, Modifier.size(288.dp))
        Text(
            "Cairn", Modifier.offset(y = height * 0.3f).alpha(rise.value),
            color = if (LocalLook.current == Look.DAWN) Color.White else MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.displayMedium,
        )
    }
}
