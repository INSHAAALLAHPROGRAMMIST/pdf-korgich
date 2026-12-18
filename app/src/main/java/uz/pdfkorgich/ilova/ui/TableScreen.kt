@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package uz.pdfkorgich.ilova.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.PdfController
import uz.pdfkorgich.ilova.engine.CellRef
import uz.pdfkorgich.ilova.engine.Sheet

private val ROW_HEIGHT = 44.dp
private val NUMBER_WIDTH = 48.dp

/**
 * Jadval (CSV, XLSX, ODS): ikki tomonga suriladi, birinçi qator tepada turadi, qator raqamlari çapda turadi.
 * Katakni bosiş uni tanlaydi: tölik matni pastda körinadi va nusxalanadi.
 */
@Composable
fun TableScreen(c: PdfController) {
    val doc = c.table ?: return
    val index = c.tableSheet.coerceIn(0, doc.sheets.lastIndex)
    val sheet = doc.sheets[index]
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // varaq almaşsa, surilgan joy yangidan boşlanadi
            key(doc, index) { Grid(c, sheet, index) }
        }
        Surface(
            tonalElevation = 3.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.navigationBarsPadding(),
        ) {
            Column {
                val cell = c.tableCell
                if (cell != null && cell.sheet == index) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${cell.label}: ${sheet.cell(cell.row, cell.col)}",
                            modifier = Modifier.weight(1f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { c.copyCell(cell) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Nusxa") }
                    }
                }
                if (doc.sheets.size > 1) {
                    ScrollableTabRow(selectedTabIndex = index, edgePadding = 8.dp) {
                        doc.sheets.forEachIndexed { i, s ->
                            Tab(selected = i == index, onClick = { c.tableSheet = i; c.tableCell = null }, text = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Grid(c: PdfController, sheet: Sheet, index: Int) {
    if (sheet.rows.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "Bu varaq böş",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val widths = remember(sheet) { columnWidths(sheet) }
    // hamma qator bitta gorizontal holatni bölişadi: ular birga suriladi
    val horizontal = rememberScrollState()
    val vertical = rememberLazyListState()
    val density = LocalDensity.current

    // qidiriş natijasi yoki tanlangan katak körinib turmasa, unga suriladi
    val target = c.tableCell
    LaunchedEffect(c.tableHitIndex, c.tableHits) {
        if (target == null || target.sheet != index || c.tableHitIndex < 0) return@LaunchedEffect
        // 0-qator sarlavha bölib tepada turadi; qolganlari bittadan element
        if (target.row > 0) vertical.scrollToItem((target.row - 1).coerceAtLeast(0))
        val x = widths.take(target.col).fold(0.dp) { sum, w -> sum + w }
        horizontal.scrollTo(with(density) { x.roundToPx() })
    }

    LazyColumn(state = vertical, modifier = Modifier.fillMaxSize()) {
        stickyHeader { TableRow(c, sheet, index, 0, widths, horizontal, header = true) }
        items(sheet.rows.size - 1) { i -> TableRow(c, sheet, index, i + 1, widths, horizontal, header = false) }
    }
}

@Composable
private fun TableRow(
    c: PdfController,
    sheet: Sheet,
    index: Int,
    row: Int,
    widths: List<Dp>,
    horizontal: ScrollState,
    header: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    // katta shrift masştabida katak matni kesilmasin
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Row(
        Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT * scale)
            .background(if (header) colors.surfaceVariant else colors.surface),
    ) {
        Box(
            Modifier
                .width(NUMBER_WIDTH * scale)
                .fillMaxHeight()
                .background(colors.surfaceVariant)
                .border(0.5.dp, line),
            contentAlignment = Alignment.Center,
        ) {
            Text("${row + 1}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Row(Modifier.weight(1f).horizontalScroll(horizontal)) {
            for ((col, width) in widths.withIndex()) {
                val ref = CellRef(index, row, col)
                val selected = c.tableCell == ref
                Box(
                    Modifier
                        .width(width)
                        .fillMaxHeight()
                        .background(if (selected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .border(0.5.dp, line)
                        .semantics { this.selected = selected }
                        .clickable(onClickLabel = "Katakni tanla") { c.tableCell = ref }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        sheet.cell(row, col),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** Ustun eni birinçi 200 qatordagi eng uzun matnga qarab (56–240 dp). */
private fun columnWidths(sheet: Sheet): List<Dp> {
    val longest = IntArray(sheet.cols)
    for (row in sheet.rows.take(200)) {
        for ((i, text) in row.withIndex()) if (text.length > longest[i]) longest[i] = text.length
    }
    return longest.map { (it * 7 + 16).coerceIn(56, 240).dp }
}
