package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.ToolId
import uz.pdfkorgich.ilova.ToolsController

/**
 * Asbobning sozlama bölimi (fayl tanlaş, parametrlar va pastki «Boşla» tugmasi).
 * Yangi asbob tayyor bölganda: shu yerdagi `when` ga bitta tarmoq qöşiladi va `ToolId.implemented = true` qilinadi.
 */
@Composable
fun ToolSetup(t: ToolsController, id: ToolId, onPick: () -> Unit) {
    when (id) {
        ToolId.Merge -> MergeSetup(t, onPick)
        ToolId.ImagesToPdf -> MergeSetup(t, onPick, imagesOnly = true)
        ToolId.Split -> SplitSetup(t, onPick)
        ToolId.PdfToImages -> PdfToImagesSetup(t, onPick)
        ToolId.PageOrder -> PageOrderSetup(t, onPick)
        ToolId.Crop -> CropSetup(t, onPick)
        ToolId.PageNumbers -> PageMarksSetup(t, onPick, watermark = false)
        ToolId.Watermark -> PageMarksSetup(t, onPick, watermark = true)
        ToolId.Password -> PasswordSetup(t, onPick)
        ToolId.Compress -> CompressSetup(t, onPick)
        ToolId.Sign -> SignSetup(t, onPick)
        ToolId.Annotate -> AnnotateSetup(t, onPick)
        ToolId.Redact -> RedactSetup(t, onPick)
        ToolId.SheetToPdf -> SheetToPdfSetup(t, onPick)
        ToolId.Scan -> ScanSetup(t, onPick)
        ToolId.Compare -> CompareSetup(t, onPick)
        ToolId.Repair -> RepairSetup(t, onPick)
        else -> NotReady()
    }
}

@Composable
private fun NotReady() {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("Bu asbob hali tayyor emas.")
    }
}
