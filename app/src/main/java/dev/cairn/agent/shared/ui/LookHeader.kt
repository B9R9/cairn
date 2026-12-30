package dev.cairn.agent.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Vrai quand l'image doit laisser la place au contenu : petit écran, paysage ou clavier ouvert. */
@Composable
internal fun compactHeader(): Boolean =
    LocalConfiguration.current.screenHeightDp < 600 || WindowInsets.ime.getBottom(LocalDensity.current) > 0

/**
 * Le haut d'un écran, avec l'image du thème, dessinée jusque sous la barre d'état.
 * [picture] : place laissée à l'image sous le titre. [content] se pose sur le bas de l'image.
 */
@Composable
internal fun LookHeader(
    title: String, picture: Dp, modifier: Modifier = Modifier, pile: Boolean = false,
    subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit = {},
) {
    val dawn = LocalLook.current == Look.DAWN
    val room = if (compactHeader()) 0.dp else picture
    var titleBottom by remember { mutableFloatStateOf(0f) }
    Box(modifier.fillMaxWidth()) {
        if (dawn) DawnScene(
            LocalSky.current, MaterialTheme.colorScheme.background, room.coerceAtLeast(24.dp), Modifier.matchParentSize(),
        ) { titleBottom }
        Column {
            Row(
                Modifier.onSizeChanged { titleBottom = it.height.toFloat() }.statusBarsPadding()
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                    if (subtitle != null) Text(subtitle, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
                }
                actions()
            }
            when {
                dawn -> Spacer(Modifier.height(room))
                pile && room > 0.dp -> PebblePile(Modifier.fillMaxWidth().height(room))
            }
            content()
            if (dawn) Spacer(Modifier.height(24.dp))
        }
    }
}

/** Case à cocher ronde. */
@Composable
internal fun RoundCheck(checked: Boolean, onChange: (Boolean) -> Unit, description: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.onPrimary
    Canvas(
        modifier.size(48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = description },
    ) {
        val radius = 11.dp.toPx()
        if (!checked) return@Canvas drawCircle(color, radius, style = Stroke(2.5.dp.toPx()))
        drawCircle(color, radius + 1.dp.toPx())
        val tick = Path().apply {
            moveTo(center.x - 5.dp.toPx(), center.y)
            lineTo(center.x - 1.5.dp.toPx(), center.y + 4.dp.toPx())
            lineTo(center.x + 5.dp.toPx(), center.y - 4.dp.toPx())
        }
        drawPath(tick, mark, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
