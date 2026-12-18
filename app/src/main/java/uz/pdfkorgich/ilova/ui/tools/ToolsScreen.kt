package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.R
import uz.pdfkorgich.ilova.ToolGroup
import uz.pdfkorgich.ilova.ToolId
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.ui.toolPalette

/** Asboblar: 4 guruh, plitkalar ekran kengligiga qarab 2 yoki 3 ustunda. Tayyor bölmagan asbob xira va «Tez kunda» deb belgilanadi. */
@Composable
fun ToolsScreen(t: ToolsController) {
    val dark = isSystemInDarkTheme()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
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
                GroupHeader(g, dark)
            }
            items(tools, key = { it.name }) { id -> ToolTile(id, dark) { t.choose(id) } }
        }
        item(key = "end", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun GroupHeader(group: ToolGroup, dark: Boolean) {
    val p = toolPalette(group, dark)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 14.dp, bottom = 0.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 6.dp, height = 20.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(p.accent),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            group.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ToolTile(id: ToolId, dark: Boolean, onClick: () -> Unit) {
    val p = toolPalette(id.group, dark)
    val soon = if (id.implemented) "" else ". Tez kunda"
    Surface(
        onClick = onClick,
        enabled = id.implemented,
        shape = RoundedCornerShape(24.dp),
        color = p.container,
        contentColor = p.onContainer,
        border = BorderStroke(1.dp, p.accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp)
            .alpha(if (id.implemented) 1f else 0.5f)
            .semantics { contentDescription = "${id.title}. ${id.hint}$soon" },
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(p.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconOf(id)),
                    contentDescription = null,
                    tint = p.onAccent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                id.title,
                style = MaterialTheme.typography.titleSmall,
                color = p.onContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (id.implemented) id.hint else "Tez kunda",
                style = MaterialTheme.typography.bodySmall,
                color = p.onContainer,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun iconOf(id: ToolId): Int = when (id) {
    ToolId.Merge -> R.drawable.ic_tool_merge
    ToolId.Split -> R.drawable.ic_tool_split
    ToolId.PageOrder -> R.drawable.ic_tool_page_order
    ToolId.Crop -> R.drawable.ic_tool_crop
    ToolId.ImagesToPdf -> R.drawable.ic_tool_images_to_pdf
    ToolId.PdfToImages -> R.drawable.ic_tool_pdf_to_images
    ToolId.Scan -> R.drawable.ic_tool_scan
    ToolId.PageNumbers -> R.drawable.ic_tool_page_numbers
    ToolId.Watermark -> R.drawable.ic_tool_watermark
    ToolId.Sign -> R.drawable.ic_tool_sign
    ToolId.Annotate -> R.drawable.ic_tool_annotate
    ToolId.Redact -> R.drawable.ic_tool_redact
    ToolId.Compress -> R.drawable.ic_tool_compress
    ToolId.Password -> R.drawable.ic_tool_password
    ToolId.SheetToPdf -> R.drawable.ic_tool_sheet_to_pdf
    ToolId.Compare -> R.drawable.ic_tool_compare
    ToolId.Repair -> R.drawable.ic_tool_repair
}
