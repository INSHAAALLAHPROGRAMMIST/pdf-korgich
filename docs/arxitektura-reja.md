# Asboblar: arxitektura rejasi (qisqartirilgan)

Manba: Me'mor agenti hisoboti (2026-12-17), `tadqiqot-kutubxona.md` va `ux-reja.md` asosida. Hammasi kod va manba o'qilib tuzilgan, qurilmada sinalmagan.

## Asosiy qarorlar

1. **Dvijok: PdfBox-Android.** Pdfium faqat render va «sahifani öçirib saqlaş» beradi; NDK qatlami hozir kerak emas (OOM yoki sekinlik çiqsagina qaytamiz).
2. **Alohida qatlam.** `engine/ops/` (sof «src → dst» funksiyalar), `ToolsController` (yangi ViewModel), `ui/tools/` (ekranlar). `PdfController` va `PdfScreen` ga faqat bir necha qator ulanadi.
3. **Kontrakt:** `PdfOp<P>.run(inputs, params, outDir, ctx, progress): OpOutput`. Xatolar: `NeedPassword`, `Unsupported`, `TooBig`, `Broken`, `Cancelled`. Ortiqça «PdfLibrary» qatlami qilinmaydi; faqat `PdfOp` va `PageRenderer` interfeysi.
4. **Xotira:** har yuklaş `PDDocument.load(file, pw, MemoryUsageSetting.setupTempFileOnly().setTempDir(cacheDir/tools/tmp))`. `OutOfMemoryError` ushlanadi. Çegaralar (80 MB fayl, 150 MB jami, 500 sahifa) taxmin: qurilmada ölçanadi. Foreground service yöq, `KeepScreenOn` bor.
5. **Kirish/çiqiş:** `OpenMultipleDocuments`, URI darrov keşga nusxalanadi; bitta natija `CreateDocument(pdf)`, ko'p natija ZIP (`java.util.zip`). `file_paths.xml` ga `tools/` qatori qö'şiladi.
6. **Hujjat bilan ulanış:** `PdfController.exportForTool(dst)` va `adoptResult(f)` (~45 qator). Ikki ViewModel bir-birini bilmaydi, bog'lovçi Compose qatlami.
7. **Tuzatişlar:** `PDAnnotationFreeText` PdfBox-Android'da YÖQ → matn qö'şiş sahifa mazmuniga yoziladi (+ «eslatma» uçun `PDAnnotationText`). `largeHeap` manifestda allaqaçon bor. `C:\Users\savdo\cc\CLAUDE.md` dagi Expo qoidalari bu loyihaga tegişli emas.

## Asboblar (API, tuzoq)

| Asbob | Yö'l | Eslatma |
|---|---|---|
| Birlaştiriş | `PDFMergerUtility` + tempFileOnly | Parolli manba avval deşifrlanadi; OOM'da `OPTIMIZE_RESOURCES` |
| Bölaq | `PageExtractor` (1-based, ikkala uç kiradi), `Splitter` | Mundarija va havola manzili yöqoladi: ogohlantiriş; ko'p fayl → ZIP |
| Sahifalar tartibi | `doc.pages` (`PDPageTree`) joyida, `importPage` yöq | Naqş sinalmagan: birinçi test tasdiqlasin |
| Ko'p rasm → PDF | `ImagePdf` ni umumlaştiriş | Bitta bitmap bir vaqtda, 30 mln piksel çegarasi |
| PDF → rasm | `PageRenderer` (Pdfium), dpi 72/150/300 | JVM'da soxta renderer |
| Sahifa raqami | APPEND stream + Noto subset + `Geometry.toUser` | Aylantirilgan sahifada ham töğri |
| Watermark | APPEND/PREPEND, `PDExtendedGraphicsState` alfa | `Overlay` ishlatilmaydi |
| Qirqiş | `cropBox` | Mazmunni öçirmaydi: UI'da aytiladi |
| Parol olib taşlaş | `load(pw)` + `setAllSecurityToBeRemoved(true)` | |
| Parol qö'yiş | `StandardProtectionPolicy` + `setPreferAES(true)` (AES-128) | AES-256 «tajribaviy»; natija qayta oçilib tekşiriladi |
| Siqiş | rasmlarni `JPEGFactory` bilan qayta kodlaş | JBIG2/JPX o'tkazib yuboriladi; kiçraymasa asl qoladi |
| Imzo | `Stroke` → vektor çizma (`PdfEditor.drawStrokes`) | Raqamli imzo emas |
| Matn/eslatma | Noto subset, `TextPdf.wrap` | |
| Qoraytiriş | sahifa → rasm → qora → sahifani almaştiriş (`RedactOp`), keyin `RedactScrub` (forma maydonlari, mundarija bandlari, öçirilgan sahifa lug'ati, xossalar) va natijani qayta tekşiriş | Faqat rasterlaş xavfsiz; sahifadan tashqarida qolgan matn (forma, mundarija, xossalar) alohida tozalanadi |
| Jadval → PDF | `TableReader` + yangi `SheetPdf` | |
| HTML → PDF | asosiy: Markdown yo'li; ixtiyoriy: WebView print (20 s limit, avtomatik zaxira) | WebView yo'li hujjatlanmagan |
| Skaner | `Matrix.setPolyToPoly` + `drawBitmap` + `PageClean` | Perspektiv faqat qurilmada tasdiqlanadi |
| Soliştiriş | `PDFTextStripper`, sahifa-sahifa so'z LCS | Skan PDF'da avval OCR |
| Tuzatiş | qayta yozib saqlaş → `load(InputStream)` → Pdfium rasterlaş | Nima yöqolgani hisobotda |

## Qurış tartibi

- **0-qadam (ketma-ket, bitta commit):** `OpContract`, `OpFiles`, `PageRanges`, `ToolsController` (17 `ToolId`, hammasi `enabled=false`), `ToolHost`, `ToolsScreen`, `ToolCommon`, ulanişlar, `PageRangesTest`, `TestPdfs`. Birga UX 0-qadam: imlo, menyu guruhlaş, 48dp, TalkBack, parol xavfsizligi.
- **1-bosqich:** Merge, Split, ImagesToPdf, PageNumbers, Crop parallel; PageOrder, PdfToImages, Watermark ketma-ket.
- **2-bosqich:** Password (ikkala yö'nalish), keyin parallel SheetPdf, Annotate, Sign, Redact; oxirida Compress va HtmlToPdf.
- **3-bosqich:** Compare, Repair, Scan.
- Har asbob: faqat ö'z `*Op.kt`, `*OpTest.kt`, `ToolParams` dagi bitta composable va bitta `enabled=true` qatori.

## Testlar

JVM'da PdfBox özi «orakul»: sahifa soni, `PDFTextStripper` matni, `rotation`, `cropBox`, content stream baytlari, `load(dst, userPw)`. Pdfium, Bitmap pikseli, perspektiv, WebView, kamera, SAF, R8, katta fayl va boşqa körgiçlarda oçilişi: faqat qurilmada.

## Qabul qilingan qarorlar (foydalanuvçi qarşi bölmasa)

ZIP ko'p natija uçun; AES-128 standart; HTML → PDF Markdown zaxirasi bilan oxirida; NDK yöq; BouncyCastle'ga tegilmaydi; asboblar ham bosh ekrandan, ham ochiq hujjat menyusidan.
