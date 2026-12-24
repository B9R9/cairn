package dev.cairn.agent.domains.items

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)

/** Semaines complètes, du lundi au dimanche, qui couvrent [month]. */
internal fun monthDays(month: YearMonth): List<LocalDate> {
    val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    return generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()
}

@Composable
internal fun CalendarMonth(
    month: YearMonth,
    selected: LocalDate,
    today: LocalDate,
    countOn: (LocalDate) -> Int,
    onMonth: (YearMonth) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                MONTH.format(month).capitalized(),
                Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium,
            )
            if (month != YearMonth.from(today) || selected != today) {
                TextButton({ onSelect(today) }) { Text("Aujourd'hui") }
            }
            IconButton({ onMonth(month.minusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mois précédent")
            }
            IconButton({ onMonth(month.plusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mois suivant")
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach {
                Text(
                    it, Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        monthDays(month).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    DayCell(
                        day, day == selected, day == today, YearMonth.from(day) == month, countOn(day),
                        Modifier.weight(1f), { onSelect(day) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate, selected: Boolean, today: Boolean, inMonth: Boolean, count: Int,
    modifier: Modifier, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val content = when {
        selected -> colors.onPrimary
        inMonth -> colors.onSurface
        else -> colors.onSurfaceVariant.copy(alpha = 0.5f)
    }
    Box(modifier.height(48.dp), Alignment.Center) {
        Column(
            Modifier.size(44.dp).clip(CircleShape)
                .background(if (selected) colors.primary else Color.Transparent)
                .border(1.dp, if (today && !selected) colors.primary else Color.Transparent, CircleShape)
                .selectable(selected, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    contentDescription = longDayLabel(day) + when (count) {
                        0 -> ""
                        1 -> ", 1 élément"
                        else -> ", $count éléments"
                    }
                },
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Text(
                "${day.dayOfMonth}", Modifier.clearAndSetSemantics { },
                style = MaterialTheme.typography.bodyMedium, color = content,
            )
            Row(Modifier.height(6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
                repeat(count.coerceAtMost(3)) {
                    Box(Modifier.size(4.dp).background(if (selected) content else colors.primary, CircleShape))
                }
            }
        }
    }
}
