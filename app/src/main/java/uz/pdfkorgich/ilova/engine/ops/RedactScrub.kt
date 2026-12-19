package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode

/**
 * Qoraytirilgan sahifalar almaştirilgandan keyin hujjatning BOŞQA joylarida qolib ketadigan matnni tozalaydi.
 * Sahifa rasmga almaştirilişi faqat sahifaning özini yo'q qiladi; quyidagilar esa sahifadan tashqarida yaşaydi:
 *  - forma maydonlari (`/AcroForm /Fields` → `/V`) va XFA nusxasi;
 *  - mundarija (`/Outlines`) bandlari (sarlavha matni);
 *  - öçirilgan sahifaning özi: boşqa joydan (mundarija, havola, nomli manzil) unga işora qolsa, PdfBox uni
 *    «tirik» deb faylga yozadi, `/Contents` bilan birga;
 *  - `/Info` va XMP metadata.
 * Hammasi sof PdfBox (COS) amallari: JVM'da to'liq sinaladi.
 */
object RedactScrub {

    /** [page] dagi forma maydoni (widget) lug'atlari. Sahifa almaştirilişidan OLDIN çaqiriladi. */
    fun widgetsOf(page: PDPage): List<COSDictionary> =
        runCatching { page.annotations.filterIsInstance<PDAnnotationWidget>().map { it.cosObject } }
            .getOrDefault(emptyList())

    /**
     * @param removedPages almaştirilgan eski sahifa lug'atlari (sahifa daraxtidan allaqaçon olib taşlangan);
     * @param widgets şu sahifalardagi forma maydoni lug'atlari ([widgetsOf]);
     * @param scrubInfo `true` bölsa `/Info` va XMP ham tozalanadi.
     */
    fun run(doc: PDDocument, removedPages: List<COSDictionary>, widgets: List<COSDictionary>, scrubInfo: Boolean) {
        val removed: Set<COSDictionary> = removedPages.toHashSet()
        removeFormFields(doc, widgets)
        pruneOutline(doc, removed)
        // öçirilgan sahifa boşqa joydan işora qilinsa ham undan matn çiqmasligi uçun lug'at bö'şatiladi
        for (p in removedPages) p.clear()
        if (scrubInfo) {
            doc.documentInformation = PDDocumentInformation()
            doc.documentCatalog.cosObject.removeItem(COSName.METADATA)
        }
    }

    // ---- forma ----

    private fun removeFormFields(doc: PDDocument, widgets: List<COSDictionary>) {
        if (widgets.isEmpty()) return
        val catalog = doc.documentCatalog.cosObject
        val form = catalog.getDictionaryObject(COSName.ACRO_FORM) as? COSDictionary ?: return
        // XFA — formaning töliq XML nusxasi: sahifa öçirilişi unga ta'sir qilmaydi
        form.removeItem(COSName.getPDFName("XFA"))
        val top = form.getDictionaryObject(COSName.FIELDS) as? COSArray
        val dropped = ArrayList<COSDictionary>()
        for (w in widgets) {
            var node: COSDictionary = w
            while (true) {
                dropped.add(node)
                val parent = node.getDictionaryObject(COSName.PARENT) as? COSDictionary
                val holder = if (parent == null) top else parent.getDictionaryObject(COSName.KIDS) as? COSArray
                holder?.removeObject(node)
                if (holder == null || parent == null) break
                if (holder.size() == 0) node = parent else break // bolalari qolmagan ota-maydon ham öçadi
            }
        }
        // /CO (hisoblash tartibi) maydonlarga havola saqlaydi: qolsa, PdfBox maydonni qiymati bilan faylga yozadi
        val co = form.getDictionaryObject(COSName.getPDFName("CO")) as? COSArray
        if (co != null) {
            for (d in dropped) co.removeObject(d)
            if (co.size() == 0) form.removeItem(COSName.getPDFName("CO"))
        }
        if (top == null || top.size() == 0) catalog.removeItem(COSName.ACRO_FORM)
    }

    // ---- mundarija ----

    private fun pruneOutline(doc: PDDocument, removed: Set<COSDictionary>) {
        val catalog = doc.documentCatalog
        val outline = catalog.documentOutline ?: return
        pruneChildren(doc, outline, removed)
        if (!outline.hasChildren()) catalog.cosObject.removeItem(COSName.OUTLINES)
    }

    private fun pruneChildren(doc: PDDocument, node: PDOutlineNode, removed: Set<COSDictionary>) {
        for (item in node.children().toList()) {
            val target = runCatching { item.findDestinationPage(doc) }.getOrNull()
            if (target != null && target.cosObject in removed) {
                unlink(item.cosObject) // ichki bandlari bilan birga
            } else {
                pruneChildren(doc, item, removed)
            }
        }
        recount(node.cosObject)
    }

    /** [item] ni aka-uka ro'yxatidan uzadi. Havolalar (`/Prev /Next /First /Last`) bilvosita obyekt bölib qoladi. */
    private fun unlink(item: COSDictionary) {
        val parent = item.getDictionaryObject(COSName.PARENT) as? COSDictionary ?: return
        val prevRef = item.getItem(COSName.PREV)
        val nextRef = item.getItem(COSName.NEXT)
        val prev = item.getDictionaryObject(COSName.PREV) as? COSDictionary
        val next = item.getDictionaryObject(COSName.NEXT) as? COSDictionary
        if (prev != null) put(prev, COSName.NEXT, nextRef) else put(parent, COSName.FIRST, nextRef)
        if (next != null) put(next, COSName.PREV, prevRef) else put(parent, COSName.LAST, prevRef)
    }

    private fun put(d: COSDictionary, key: COSName, v: COSBase?) {
        if (v == null) d.removeItem(key) else d.setItem(key, v)
    }

    /** `/Count`: körinadigan avlodlar soni (yopiq bölsa manfiy). */
    private fun recount(node: COSDictionary) {
        var total = 0
        var cur = node.getDictionaryObject(COSName.FIRST) as? COSDictionary
        var guard = 0
        while (cur != null && guard++ < 100_000) {
            total += 1
            val c = cur.getInt(COSName.COUNT, 0)
            if (c > 0) total += c
            cur = cur.getDictionaryObject(COSName.NEXT) as? COSDictionary
        }
        val old = node.getInt(COSName.COUNT, 0)
        if (total == 0) node.removeItem(COSName.COUNT) else node.setInt(COSName.COUNT, if (old < 0) -total else total)
    }
}
