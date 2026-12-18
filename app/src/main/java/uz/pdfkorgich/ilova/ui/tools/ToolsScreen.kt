package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.ToolGroup
import uz.pdfkorgich.ilova.ToolId
import uz.pdfkorgich.ilova.ToolsController

/** Asboblar: 4 guruh, har guruhda ikki ustunli plitkalar. Tayyor bölmagan asbob xira va «Tez kunda» deb belgilanadi. */
@Composable
fun ToolsScreen(t: ToolsController) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        t.inputs.firstOrNull()?.takeIf { t.fromDocument }?.let { doc ->
            item(key = "doc", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Hujjat: ${doc.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
        for (g in ToolGroup.entries) {
            val tools = ToolId.entries.filter { it.group == g }
            if (tools.isEmpty()) continue
            item(key = "g-${g.name}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    g.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 0.dp),
                )
            }
            items(tools, key = { it.name }) { id -> ToolTile(id) { t.choose(id) } }
        }
        item(key = "end", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ToolTile(id: ToolId, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val (container, onContainer) = when (id.group) {
        ToolGroup.Pages -> scheme.primaryContainer to scheme.onPrimaryContainer
        ToolGroup.Images -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        ToolGroup.Marks -> scheme.secondaryContainer to scheme.onSecondaryContainer
        ToolGroup.Files -> scheme.surfaceVariant to scheme.onSurfaceVariant
    }
    val soon = if (id.implemented) "" else ". Tez kunda"
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp)
            .alpha(if (id.implemented) 1f else 0.5f)
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .clickable(enabled = id.implemented, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${id.title}. ${id.hint}$soon" }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(scheme.surface.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(iconOf(id), contentDescription = null, tint = onContainer, modifier = Modifier.size(24.dp))
        }
        Text(
            id.title,
            style = MaterialTheme.typography.titleSmall,
            color = onContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (id.implemented) id.hint else "Tez kunda",
            style = MaterialTheme.typography.bodySmall,
            color = onContainer.copy(alpha = 0.8f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun iconOf(id: ToolId): ImageVector = when (id) {
    ToolId.Merge -> Icons.Filled.AddCircle
    ToolId.Split -> Icons.Filled.ExitToApp
    ToolId.PageOrder -> Icons.Filled.List
    ToolId.Crop -> Icons.Filled.Create
    ToolId.ImagesToPdf -> Icons.Filled.AccountBox
    ToolId.PdfToImages -> Icons.Filled.Share
    ToolId.Scan -> Icons.Filled.Place
    ToolId.PageNumbers -> Icons.Filled.Menu
    ToolId.Watermark -> Icons.Filled.Info
    ToolId.Sign -> Icons.Filled.Edit
    ToolId.Annotate -> Icons.Filled.MailOutline
    ToolId.Redact -> Icons.Filled.Delete
    ToolId.Compress -> Icons.Filled.KeyboardArrowDown
    ToolId.Password -> Icons.Filled.Lock
    ToolId.SheetToPdf -> Icons.Filled.DateRange
    ToolId.Compare -> Icons.Filled.Search
    ToolId.Repair -> Icons.Filled.Build
}
