package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.ToolGroup
import uz.pdfkorgich.ilova.ToolId
import uz.pdfkorgich.ilova.ToolsController

/** Asboblar röyxati: 4 guruh, har qator ≥56dp. Tayyor bölmagan asbob xira va «Tez kunda» deb belgilanadi. */
@Composable
fun ToolsScreen(t: ToolsController) {
    LazyColumn(Modifier.fillMaxSize()) {
        t.inputs.firstOrNull()?.takeIf { t.fromDocument }?.let { doc ->
            item(key = "doc") {
                Text(
                    "Hujjat: ${doc.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
        for (g in ToolGroup.entries) {
            val tools = ToolId.entries.filter { it.group == g }
            if (tools.isEmpty()) continue
            item(key = "g-${g.name}") {
                Text(
                    g.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            items(tools, key = { it.name }) { id -> ToolRow(id) { t.choose(id) } }
        }
    }
}

@Composable
private fun ToolRow(id: ToolId, onClick: () -> Unit) {
    val soon = if (id.implemented) "" else ". Tez kunda"
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .alpha(if (id.implemented) 1f else 0.5f)
                .clickable(enabled = id.implemented, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = "${id.title}. ${id.hint}$soon" }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(id.title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    id.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!id.implemented) {
                Text(
                    "Tez kunda",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider()
    }
}
