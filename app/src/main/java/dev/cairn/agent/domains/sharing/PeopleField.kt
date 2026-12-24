package dev.cairn.agent.domains.sharing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Une personne sur un item, prête à afficher. */
data class Involved(val personId: Long, val name: String, val role: PersonRole, val response: Response) {
    /** Une réponse n'a de sens que si l'item est partagé. */
    fun label(shared: Boolean): String = when {
        personId == ME -> when {
            role == PersonRole.CONCERNED -> "Te concerne"
            response == Response.PENDING -> "On t'attend"
            response == Response.ACCEPTED -> "Tu as accepté"
            else -> "Tu as refusé"
        }
        role == PersonRole.CONCERNED || !shared -> role.label(name)
        response == Response.PENDING -> "$name n'a pas répondu"
        response == Response.ACCEPTED -> "$name accepte"
        else -> "$name ne peut pas"
    }
}

internal fun PersonRole.label(name: String) = when (this) {
    PersonRole.CONCERNED -> "Concerne $name"
    PersonRole.NEEDED -> "Il faut $name"
}

/** Toucher un nom change son rôle : aucun, concerne, il faut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleField(
    people: List<PersonEntity>,
    roles: Map<Long, PersonRole>,
    shared: Boolean,
    warnings: List<String>,
    onRole: (Long, PersonRole?) -> Unit,
    onShared: (Boolean) -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Personnes", style = MaterialTheme.typography.labelLarge, color = quiet)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            people.forEach { person ->
                val role = roles[person.id]
                val next = when (role) {
                    null -> PersonRole.CONCERNED
                    PersonRole.CONCERNED -> PersonRole.NEEDED
                    PersonRole.NEEDED -> null
                }
                FilterChip(role != null, { onRole(person.id, next) }, { Text(role?.label(person.name) ?: person.name) })
            }
        }
        warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(shared, role = Role.Switch, onValueChange = onShared),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Partager")
                Text(
                    if (shared) "Visible par " + people.joinToString { it.name } else "Privé : personne d'autre ne le voit.",
                    style = MaterialTheme.typography.bodySmall, color = quiet,
                )
            }
            Switch(shared, null)
        }
    }
}
