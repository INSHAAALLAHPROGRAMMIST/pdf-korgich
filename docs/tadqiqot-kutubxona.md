# Kutubxona tadqiqoti: Pdfium, PdfBox-Android, Android API'lari

Sana: 2026-12-17. Faqat o'qish va tadqiq; kod özgartirilmadi, hech narsa yiğilmadi (kompyuterda JDK/SDK yöq).

Usul: `io.legere:pdfiumandroid:1.0.35` (sources.jar va .aar) hamda `com.tom-roush:pdfbox-android:2.0.27.0` (sources.jar, .aar, .pom) Maven Central'dan yuklab ö'qildi. `libpdfiumandroid.so` va `libpdfium.so` ichidagi eksport qilingan nomlar ham tekşirildi. Ilovaning `NotoSans-Regular.ttf` şrifti fontTools bilan tekşirildi. Kod ö'qilgani bilan hech qaysi qurilmada işga tuşirib körilmadi: «kodda bor» degani «qurilmada ishlaydi» degani emas.

Ishonç darajasi: YUQORI (manba kodining özida körilgan), O'RTA (kod + ma'lum hisobotlar, qurilmada sinalmagan), PAST (taxmin yaqin; shunday yozilgan), NOMA'LUM.

Ilova hozir nimadan foydalanadi (engine/ ichida kuzatilgan):
- Pdfium: `PdfiumCore.newDocument(fd, password)`, `openPage`, `getPageSize`, `renderPageBitmap` (ARGB_8888), matn qatlami, bookmark, `PdfPasswordException`. `saveAsCopy`, `deletePage` hali ishlatilmaydi.
- PdfBox: `PDDocument.load(file[, password])` (faqat main-memory rejimi), `JPEGFactory`, `LosslessFactory`, `PDType0Font.load(doc, font, true)` (Noto Sans, subset), `PDFStreamEngine`, annotatsiyalar. `PDFMergerUtility`, `protect`, `MemoryUsageSetting`, `importPage` hali ishlatilmaydi.

---

## A) pdfiumandroid 1.0.35 Kotlin API'si

Muhim topilma: `libpdfium.so` (Google'ning asl Pdfium'i) `FPDF_ImportPages`, `FPDF_ImportPagesByIndex`, `FPDF_CreateNewDocument`, `FPDFPage_SetRotation`, `FPDFPage_SetCropBox`, `FPDFPage_New`, `FPDFPageObj_CreateTextObj`, `FPDFPageObj_NewImageObj`, `FPDFPage_GenerateContent`, `FPDF_SaveAsCopy` va forma funksiyalarini eksport qiladi. LEKIN Kotlin'ga ulangan JNI qatlami (`libpdfiumandroid.so`) ulardan faqat ozini çaqiradi: `FPDFPage_Delete`, `FPDF_SaveAsCopy`, `FPDFPage_Get*Box`, `FPDFPage_GetRotation`, render, matn, bookmark, link, `FPDFDOC_InitFormFillEnvironment`/`FPDF_FFLDraw`. Ya'ni bu amallar «libpdfium'da bor, Kotlin'da yöq». Ularni ișlatiş uçun ö'z JNI kodi (NDK) kerak bö'lardi; bu kompyuterda yiğib bö'lmaydi.

| Savol | Javob | Dalil | Ishonç |
|---|---|---|---|
| Yangi bo'ş hujjat tuzish | YO'Q | `PdfiumCore.newDocument(...)` faqat mavjud faylni (fd / ByteArray / PdfiumSource) açadi. JNI'da `FPDF_CreateNewDocument` çaqirilmaydi (`libpdfiumandroid.so` nomlari ro'yxatida yöq). | YUQORI |
| Boşqa hujjatdan sahifa import (merge) | YO'Q | `FPDF_ImportPages` libpdfium.so'da bor, lekin `nativeImportPages`/shunga o'xşaş JNI funksiya `PdfDocument.kt`da ham, `libpdfiumandroid.so`da ham yöq. `PdfDocument`ning ochiq metodlari quyida. | YUQORI |
| Sahifani o'çirish | HA | `PdfDocument.deletePage(pageIndex: Int)` → `nativeDeletePage` → `FPDFPage_Delete`. | YUQORI |
| Sahifani aylantirish | YO'Q (faqat o'qish) | `PdfPage.getPageRotation()` bor. `FPDFPage_SetRotation` JNI'da çaqirilmaydi. Render uçun `renderPageBitmap(bitmap, matrix, clipRect, ...)` matritsa bilan körinişni aylantirişi mumkin, lekin faylga yozilmaydi. | YUQORI |
| cropBox / mediaBox o'rnatish | YO'Q (faqat o'qish) | `getPageCropBox/MediaBox/BleedBox/TrimBox/ArtBox/BoundingBox` bor; `FPDFPage_SetCropBox` JNI'da yöq. | YUQORI |
| Sahifaga matn yoki rasm ob'ekti qo'şiş | YO'Q | `FPDFPageObj_CreateTextObj`, `FPDFPageObj_NewImageObj`, `FPDFPage_InsertObject`, `FPDFPage_GenerateContent` libpdfium'da bor, JNI'da çaqirilmaydi. | YUQORI |
| Saqlaş (saveAsCopy) | HA | `PdfDocument.saveAsCopy(callback: PdfWriteCallback, flags = FPDF_NO_INCREMENTAL)`; bayt blokları `PdfWriteCallback.WriteBlock(ByteArray?): Int` orqali keladi; flags: `FPDF_INCREMENTAL=1`, `FPDF_NO_INCREMENTAL=2`, `FPDF_REMOVE_SECURITY=3`. Yangi hujjat tuzib bö'lmagani uçun amalda «deletePage + saveAsCopy» yetadi. | YUQORI (kod); O'RTA (saqlangan fayl sifati sinalmagan) |
| Bitmap'ga render | HA | `PdfPage.renderPageBitmap(bitmap, startX, startY, drawSizeX, drawSizeY, renderAnnot=false, textMask=false, canvasColor=0xFF848484, pageBackgroundColor=0xFFFFFFFF)`. Ikkinçi shakli: `(bitmap, matrix, clipRect, ...)`. Hujjatda «ARGB_8888 — eng yaxşi sifat; RGB_565 — yarim xotira, lekin render qimmatroq» deb yozilgan. Surface'ga ham render bor (`renderPage(surface, ...)`). Bitmap'ni ö'zimiz beramiz, o'lcham = pikselda ö'zimiz belgilaymiz. | YUQORI |
| Forma to'ldirish | YO'Q | Faqat chizish: `renderAnnot=true` bilan annotatsiya/forma maydonlari çiziladi (JNI'da `FPDF_FFLDraw`, `FPDFDOC_InitFormFillEnvironment`). Kiritiş, fokus, `FORM_On*`, maydon qiymatini ö'zgartiriş Kotlin API'da yöq. | YUQORI |
| Ko'p oqimlilik kafolati | KAFOLAT YO'Q, lekin ichki qulf bor | Barça native çaqiriqlar `synchronized(PdfiumCore.lock)` ichida (companion `val lock = Any()`), shuning uçun bir vaqtda faqat bitta oqim ișlaydi (xavfsiz, lekin parallel emas). `PdfDocument.close()`dan keyin ishlatsa `error("Already closed")` (yoki `AlreadyClosedBehavior.IGNORE`). README'da ko'p oqim haqida va'da yöq. Init kutubxona yuklaşi alohida oqimda; `PdfiumCore` konstruktori `isReady.waitForReady()` bilan kutadi. | YUQORI (kod), kafolat haqida NOMA'LUM |

Ochiq jamoat API ro'yxati (1.0.35 manbasidan):

`PdfiumCore(context: Context? = null, config: Config = Config())`:
`newDocument(fd: ParcelFileDescriptor[, password])`, `newDocument(data: ByteArray?[, password])`, `newDocument(data: PdfiumSource[, password])`; eski uslubdagi yordamçilar: `getPageCount`, `closeDocument`, `getTableOfContents`, `openPage`, `closePage`, `openTextPage`, `closeTextPage`, `getPageWidth/Height(+Point)`, `getPageSize`, `getPageMediaBox`, `getDocumentMeta`, `renderPage`, `renderPageBitmap`, `getPageLinks`, `mapRectToDevice`, `mapPageCoordsToDevice`, `mapRectToPage`, `textPageCountChars`, `textPageGetText`, `textPageGetRect`, `textPageGetBoundedText`, `textPageCountRects`. Alohida `suspend` paket (`PdfiumCoreKt`, `PdfDocumentKt`, `PdfPageKt`, ...) va sahifa keşi (`PdfPageCache`) ham bor.

`PdfDocument`: `getPageCount()`, `getPageCharCounts()`, `openPage(i)`, `openPages(from, to)`, `deletePage(i)`, `renderPages(...)` (ikki shakl, matritsa/clip bilan), `getDocumentMeta()` (title, author, subject, keywords, creator, producer, creationDate, modDate), `getTableOfContents()` (`Bookmark`: children, title, pageIdx), `openTextPage(page)`, `openTextPages(...)`, `saveAsCopy(callback, flags)`, `close()`. `Link(bounds, destPageIdx, uri)`.

`PdfPage`: `openTextPage()`, `getPageWidth/Height(screenDpi)`, `getPageWidthPoint/HeightPoint()`, `getPageMatrix()`, `getPageRotation()`, `getPageCropBox/MediaBox/BleedBox/TrimBox/ArtBox/BoundingBox()`, `getPageSize(screenDpi)`, `renderPage(...)` (surface), `renderPageBitmap(...)` (ikki shakl), `getPageLinks()`, `mapPageCoordsToDevice`, `mapDeviceCoordsToPage`, `mapRectToDevice`, `mapRectToPage`, `close()`.

`PdfTextPage`: `textPageCountChars`, `textPageGetText`, `textPageGetUnicode`, `textPageGetCharBox`, `textPageGetCharIndexAtPos`, `textPageCountRects`, `textPageGetRect`, `textPageGetRectsForRanges`, `textPageGetBoundedText`, `getFontSize`, `findStart(...)` (qidiruv), `loadWebLink()`.

Qo'şimça: `AndroidManifest` minSdk 24 (bizniki 26 — mos). AAR'dagi native kutubxonalar: arm64 libpdfium 4,74 MB + libpdfiumandroid 0,44 MB; armeabi-v7a 3,12 MB + 0,28 MB (bizning splits shularni oladi).

Manbalar: `https://repo1.maven.org/maven2/io/legere/pdfiumandroid/1.0.35/pdfiumandroid-1.0.35-sources.jar` va `...-1.0.35.aar`; asl GitHub README (`johngray1965/PdfiumAndroid`) eski barteksc API'si haqida, 1.0.35 uçun to'liq emas.

---

## B) PdfBox-Android 2.0.27.0

(Eslatma: 2.0.27.0 — Maven'dagi eng so'nggi reliz, 2023-01-02; Apache PDFBox 2.0.27 asosida.)

1. **PDFMergerUtility** — HA. `com.tom_roush.pdfbox.multipdf.PDFMergerUtility` bor: `addSource(File|String|InputStream)`, `setDestinationFileName/Stream`, `mergeDocuments(MemoryUsageSetting)`, `appendDocument(dest, src)`. Ikki rejim: `PDFBOX_LEGACY_MODE` (standart; barcha manba hujjatlar ochiq qoladi) va `OPTIMIZE_RESOURCES_MODE` (hujjatlarni erta yopadi, lekin faqat sahifa mazmuni va resurslar ko'çiriladi). Legacy rejim cloner orqali ko'çiradi: sahifa, annotatsiya, nomlangan manzillar (`Dests`), bookmark (outline: manba outline'i dest outline oxiriga ulanadi), AcroForm (rejim tanlanadi), StructTree, OCProperties. Stream'lar xom (raw) nusxalanadi (`PDFCloneUtility`: `createRawInputStream`/`createRawOutputStream`), qayta kodlanmaydi. Ishonç: YUQORI (kod), Android'da ishlashi O'RTA (qurilmada sinalmagan; boshqa jamoat misollari bor).
   - Cheklov: JBIG2Decode filtri Android portida yöq (`FilterFactory`da `//TODO: PdfBox-Android` izohi). Raw ko'çirish uçun kerak bö'lmasa ham, shu filtr bilan o'qiladigan rasmni render/qayta kodlaşda xato çiqadi. JPXDecode faqat ixtiyoriy `com.gemalto.jp2:jp2-android` bilan (bizda yöq; proguard'da `-dontwarn com.gemalto.jp2.**` — ya'ni kutubxona qasddan qo'şilmagan). Ishonç: YUQORI.
2. **AES-256** — HA, ishlaydi (kod bo'yiça). `ProtectionPolicy.setEncryptionKeyLength` 40, 128 yoki 256'ni qabul qiladi (boşqasi `IllegalArgumentException`). `SecurityHandler.computeVersionNumber()`: 40 → V1 (RC4-40); 128 va `preferAES=true` → V4 (AES-128); 128 va `preferAES=false` → V2 (RC4-128, AES emas!); 256 → V5, revision 6 (AES-256; `preferAES` ta'sir qilmaydi). Şunday qilib: AES-128 uçun `setPreferAES(true)` albatta kerak (standart `false`). AES-256 yo'li `StandardSecurityHandler.prepareEncryptionDictRev6` (Algorithm 2.B, SHA-256/384/512 + AES/CBC/NoPadding), `SecureRandom` va JCA standart provayderidan foydalanadi. 2017-yilgi issue #102 («256 ishlamaydi») eski 1.8 bazasi haqida edi, hozirgi 2.0.x asosida emas. Qurilmada hozirgi versiya bilan haqiqiy sinaş bajarilmadi: Adobe/Foxit/Pdfium bilan ochilişi NOMA'LUM. Ishonç: YUQORI (kod), amalda O'RTA.
   - `PDDocument.protect(policy)` hujjatni saqlaşdan oldin çaqiriladi; yuklangan şifrlangan hujjatni parolsiz saqlaş uçun `setAllSecurityToBeRemoved(true)` kerak (`COSWriter` şuni tekşiradi), `protect()` esa uni `false`ga qaytaradi.
3. **BouncyCastle talab qilinadimi** — parolli (standart) şifrlaş uçun YO'Q, sertifikatli (public-key) şifrlaş uçun HA. `SecurityProvider` (BouncyCastleProvider'ni ro'yxatga oladi) faqat `PublicKeySecurityHandler`da ișlatiladi. `StandardSecurityHandler` va `SecurityHandler` standart `Cipher/MessageDigest`dan foydalanadi. Biroq `.pom` baribir `bcprov/bcpkix/bcutil-jdk15to18:1.72`ni bog'liqlik qilib tortadi (bizda `org/bouncycastle/pqc/**` olib taşlangan, demak BC bor). BC jar o'lchamlari (Maven): bcprov 9,34 MB, bcpkix 1,02 MB, bcutil 0,68 MB. BC'ni butunlay `exclude` qilişning xavfsizligi tekşirilmadi (PublicKeySecurityHandler reflection orqali ro'yxatda, sinfni ART yuklasa xato çiqişi mumkin): NOMA'LUM. Ishonç: YUQORI (BC talabi haqida), `exclude` haqida NOMA'LUM.
4. **MemoryUsageSetting / vaqtinchalik fayl** — HA. `com.tom_roush.pdfbox.io.MemoryUsageSetting` bor: `setupMainMemoryOnly()`, `setupTempFileOnly()`, `setupMixed(bytes)`, `setTempDir(File)`. `PDDocument.load(File, MemoryUsageSetting)`, `load(File, password, MemoryUsageSetting)`, `load(InputStream, ..., MemoryUsageSetting)` bor. Muhim: `PDDocument.load(File)` (hozirgi kodimiz ișlatayotgani) standart ravişda `setupMainMemoryOnly()` — ya'ni stream'lar xotirada saqlanadi. `ScratchFile` vaqtinçalik faylni `File.createTempFile("PDFBox", ".tmp", dir)` bilan tuzadi; `dir=null` bö'lsa `java.io.tmpdir` ishlatiladi. Android'da bu odatda ilovaning keş papkasi bo'lişi kutiladi (Android ish muhiti şunday belgilaydi), lekin bu qurilmada tekşirilmadi: O'RTA/PAST. Ishonçli yo'l: `MemoryUsageSetting.setupTempFileOnly().setTempDir(cacheDir)` va `PDFMergerUtility.mergeDocuments(...)`ga ham şuni berish.
5. **Katta fayllarda OOM** — ma'lum muammo. GitHub issue #276 («OutOfMemory»): 45 MB + 50 MB ikki PDF merge qilinganda OOM, qurilma SM-T295 (2 GB RAM); muallif #257'ga o'xşaş deb javob berdi, hal qilinmagan (open). Bu faqat bitta hisobot; umumiy chegarani aytib bö'lmaydi (NOMA'LUM). Tavsiya: `setupTempFileOnly`, bir vaqtda bitta hujjat (OPTIMIZE_RESOURCES_MODE), `Bitmap`larni darrov `recycle()`, `largeHeap`ni şart emas. Ishonç: O'RTA.
6. **Ichki rasmlarni qayta kodlash** — HA. `PDImageXObject.getImage()` (Bitmap) → `JPEGFactory.createFromImage(doc, bitmap, quality[, dpi])` yoki `LosslessFactory.createFromImage(doc, bitmap)` → `PDResources.put(COSName, PDImageXObject)` bilan almaştiriş (hozirgi kod `PageClean.kt`da shu çaqiriqlarni ișlatadi). Çiqarilgan rasm keyin yangi `PDImageXObject` bö'lib, eskisini resurslarda almaştiriladi; sahifa mazmunidagi `Do` o'zgarmaydi. Cheklov: JPX/JBIG2 rasmlarni o'qiy olmaymiz (yuqorida); alfa/SMask alohida qayta ishlanadi (JPEGFactory alfa uçun `createAlphaFromARGBImage` ni ișlatadi). Ishonç: YUQORI.
7. **Sahifa import (merge/split) paytida annotatsiya, bookmark, resurslar**:
   - `PDDocument.importPage(page)` yangi `PDPage` tuzadi: `COSDictionary`ni nusxalaydi, sahifa mazmunini yangi stream'ga ko'çiradi, `CropBox/MediaBox/Rotation`ni saqlaydi. Resurslar: sahifa lug'atida to'g'ridan-to'g'ri `/Resources` bo'lsa ko'çadi; MEROS olingan (inherited) resurslar IMPORT QILINMAYDI (`Log.w` ogohlantirişi), `setResources(page.getResources())` qo'lda kerak. Javadoc ogohlantiradi: annotatsiya (link) boşqa sahifalarga işora qilsa, yangi hujjat juda katta bö'lib ketişi mumkin; manba hujjat saqlaş tugaguncha ochiq qolişi kerak.
   - `Splitter.processPage` meros resurslarni qo'lda qo'şadi va barça annotatsiyalarning sahifa havolasini (`setPage(null)`) hamda link manzillarini o'çiradi, ya'ni linklar saqlanadi, lekin ularning ichki manzili yo'qoladi (kodda `TODO preserve links`). `Splitter`/`PageExtractor` kodida outline/bookmark bilan ishlaş yö'q: bö'lingan hujjatda bookmark saqlanmaydi (kod bo'yiça, qo'lda tekşirilmadi). Ishonç: YUQORI.
   - `PDFMergerUtility` esa bookmark (outline), `Dests`, AcroForm va StructTree'ni ko'çiradi (yuqorida, 1-band) — shuning uçun bookmark/forma kerak bö'lsa `importPage` emas, `PDFMergerUtility` yoki `appendDocument` ma'qul.
8. **PDType0Font.load(subset=true) + Noto Sans, kirill va `ö ğ ş ç ʻ`** — kodda to'siq körinmadi. `PDType0Font.load(doc, InputStream, embedSubset=true)` TrueType (glyf) şriftni subset qiladi; CFF (OTF) va variatsiyali şriftlar PDFBox 2.0'da muammoli. Bizning `assets/fonts/NotoSans-Regular.ttf` (621 572 bayt): jadvallar `glyf`, `GSUB`, `GPOS` bor, `CFF `/`fvar` yöq, ya'ni statik TrueType. fontTools bilan cmap tekşirildi (2965 belgi): `ö ğ ş ç` va bosh harflar `Ö Ğ Ş Ç`, `ı İ`, `ʻ` (U+02BB), `ʼ` (U+02BC), `’ ‘`, `ʿ`, kirill `ў қ ғ ҳ ё` (+ qolganlari) — HAMMASI bor. Qoldi: PDFBox GSUB/GPOS'dan foydalanmaydi (tugallanmagan layout), shuning uçun kombinatsion belgilar (U+0301 va b.) alohida glif bö'lib, joylaşuvi qo'lda to'g'rilanmaydi: matn chizilganda ȯ kabi birikmalar yomon körinişi mumkin; bizning şrift tayyor `ö ğ ş ç` glif'lariga ega bö'lgani uçun bu şakllar muammo emas. Sinaş: `OcrLayer`/`TextPdf`/`MarkdownPdf` allaqaçon ișlatadi; saqlangan PDF'dan Pdfium bilan matn ço'zib olib tekşirib körilmadi: NOMA'LUM. Ishonç: YUQORI (glif bor), O'RTA (ko'rinişi/ğiçqarilgan matn).

Manbalar: `pdfbox-android-2.0.27.0-sources.jar` / `.aar` / `.pom` (Maven Central); `https://github.com/TomRoush/PdfBox-Android/issues/276`, `/issues/102`, `/issues/194`; README (`https://github.com/TomRoush/PdfBox-Android`, `PDFBoxResourceLoader.init(context)` talab qilinadi).

---

## C) Hajm ta'siri

Aniq «R8'dan keyin APK'ga qo'şadigan MB»: NOMA'LUM (yiğib ö'lçab bö'lmadi, taxmin qilinmadi). O'lçangan kirişlar:
- `pdfbox-android-2.0.27.0.aar` — 3,25 MB (siqilgan); ichida `classes.jar` 1,76 MB, assets xom 4,63 MB (siqilgan taxminan 1,62 MB): asosan CJK `cmap` jadvallari (har biri 0,2-0,33 MB) va `LiberationSans-Regular.ttf` 0,41 MB. Assets'ni R8 olib taşlamaydi (shrinkResources assets'ni kamaytirmaydi).
- Proguard'da `-keep class com.tom_roush.** { *; }` turibdi, shuning uçun R8 PdfBox kodini deyarli qisqartira olmaydi.
- BouncyCastle: bcprov 9,34 MB + bcpkix 1,02 MB + bcutil 0,68 MB jar (bundan `pqc/**` ~2,7 MB build.gradle izohi bo'yiça olib taşlangan); `-keep class org.bouncycastle.jcajce.provider.** , jce.provider.**` ham bor. Parolli şifrlaş uçun BC kerak emasligi (B-3) tufayli bu qismni olib taşlaş hajmni anchagina kamaytirişi mumkin, lekin xavfsizligi tekşirilmagan.
- Pdfium (hozirgi): arm64 4,74 + 0,44 MB; armeabi-v7a 3,12 + 0,28 MB (so'ralmagan; solishtirişga).

---

## D) Android'ning ö'z API'lari (minSdk 26)

- `android.graphics.pdf.PdfRenderer` (API 21+): faqat render. Konstruktor seekable `ParcelFileDescriptor` talab qiladi; parolli faylda `SecurityException` otadi (parol bilan `LoadParams` konstruktori va `write()`, forma turi, qidiruv/tanlaş yangi Android'da, ya'ni minSdk 26'da kafolatlanmaydi); bir vaqtda faqat bitta sahifa ochiq bö'la oladi; ichki qulf tufayli parallel emas. Matn qatlami (tanlaş/qidiruv), bookmark ro'yxati, link'lar, saqlaş/merge/o'çiriş uçun API yöq (eski versiyalarda). Pdfium oldidagi kamçilik: matn ço'zib olmaydi, parolni qabul qilmaydi (eski Android), sahifa tuzatişga yaramaydi, qurilma ishlab çiqaruvçisiga bog'liq xatti-harakat; ustunligi — APK'ga native qo'shmaydi.
- `android.graphics.pdf.PdfDocument` (API 19+): Canvas'ga çizib yangi PDF tuzadi; mavjud PDF'ni açolmaydi, import/merge yöq; thread-safe emas; bir vaqtda bitta sahifa. Rasmdan PDF uçun yaraydi, lekin PDFBox'dagi kabi rasmni JPEG sifatida nazorat qilib joylaş (ratio, DPI, sahifa o'lçami) imkoniyati kam; haqiqiy matn qatlami va şrift subsetlari boşqarilmaydi. Bu qisqa baho ofitsial hujjatlarga asoslangan; PDF hajmi/sifati bo'yiça taqqoslaş sinalmagan: PAST.

Manbalar: `https://developer.android.com/reference/android/graphics/pdf/PdfRenderer`, `.../PdfDocument`.

---

## E) HTML → PDF: WebView + PrintDocumentAdapter

- Rasmiy yo'l `PrintManager.print()` orqali (`https://developer.android.com/training/printing/html-docs`): dialog çiqadi. Fayl yozişning rasmiy, hujjatlangan yo'li yöq.
- Ma'lum qo'l ostidagi usul: `webView.createPrintDocumentAdapter(name)`ni oling, so'ng `adapter.onLayout(null, PrintAttributes, null, LayoutResultCallback, null)`, uning `onLayoutFinished`ida `adapter.onWrite(arrayOf(PageRange.ALL_PAGES), ParcelFileDescriptor, CancellationSignal(), WriteResultCallback)` çaqiriladi. Muammo: `LayoutResultCallback`/`WriteResultCallback` konstruktorlari package-private, shuning uçun jamoat misollari (masalan gist `sahujaunpuri/0cf0c4b5790a86ebb94d7facb4ac1a4e`) yordamçi sinfni ilovaning `android.print` paketida tuzadi. Bu «ko'p loyihada ishlatiladi», lekin hujjatlanmagan; yangi Android (14/15) va yangi WebView'da ishonçliligi qurilmada tekşirilmagan: O'RTA/PAST.
- Cheklovlar: WebView va `createPrintDocumentAdapter` asosiy (UI) oqimda bö'lişi kerak; kontent to'liq yuklangandan keyin (`onPageFinished`) çaqirilişi kerak; fayl ParcelFileDescriptor'i yozişga ochiq (`MODE_READ_WRITE`, kerak bö'lsa `MODE_TRUNCATE`) bö'lişi kerak; muvaffaqiyatsizlik çaqiriqlari (`onLayoutFailed`, `onWriteFailed`) ham ö'z qo'lda ishlanişi kerak (gist'da yöq); sahifa o'lçami va margin `PrintAttributes` (`MediaSize`, `Resolution`, `Margins`) orqali beriladi. Chromium WebView 86.0.4240.75 (2020) da `createPrintDocumentAdapter` buzilgani haqida hisobot bor edi (crbug 1137016, tuzatildi) — ya'ni WebView yangilanişi bilan sinişi mumkin bö'lgan bog'liqlik. Natija vektorli PDF (matn saqlanadi), lekin kirill/ö/ğ/ş/ç WebView'ning sistem şriftlariga bog'liq: NOMA'LUM, qurilmada tekşirilsin.
- Alternativ: kontent Markdown/matn bö'lsa, hozirgi `MarkdownPdf.kt` (PdfBox) yo'li WebView'ga bog'liq emas va şriftni özimiz embed qilamiz.

Manbalar: `https://developer.android.com/training/printing/html-docs`; `https://gist.github.com/sahujaunpuri/0cf0c4b5790a86ebb94d7facb4ac1a4e`; `https://groups.google.com/a/chromium.org/g/android-webview-dev/c/14c3NXy1V1U/m/K6U-1anYAQAJ`.

---

## F) 4 burchakli perspektiva to'g'rilash (OpenCV'siz)

Tavsiya: `Matrix.setPolyToPoly` YETARLI. Hujjat: `setPolyToPoly(src, srcIndex, dst, dstIndex, pointCount)`, `pointCount` 0..4; 4 nuqta (4 burchak) berilsa matritsa to'liq proyektiv (perspektiv) bö'ladi (`isAffine()` false, `MPERSP_*` nolga teng emas). Reja:
1. Foydalanuvchi bergan 4 burchakni (TL, TR, BR, BL) manba nuqta, çiqiş to'rtburçakni `0,0 → W,0 → W,H → 0,H` qilib belgilang (W,H = qarama-qarşi tomonlar uzunligining o'rtasi; aspektni saqlaş uçun yuqori/pastki va çap/o'ng tomonlarni o'rtaçalang).
2. `m.setPolyToPoly(src, 0, dst, 0, 4)`; `false` qaytsa (burçaklar chiziqda yoki ko'pburçak aylanib ketgan) xato körsatiladi.
3. `Canvas(outBitmap).drawBitmap(srcBitmap, m, Paint(FILTER_BITMAP_FLAG or ANTI_ALIAS_FLAG))` — programmali (Bitmap'ga) Canvas perspektiv matritsani qo'llab-quvvatlaydi; qo'lda sinaş zarur (O'RTA). `drawBitmapMesh` shart emas (u egri/buzilgan to'r uçun; ortiqça murakkab).
4. Katta rasmlarda xotira: manba va natija Bitmap'lar birga turadi — manbani `inSampleSize`/`BitmapRegionDecoder` bilan kamaytirib oling; natijani ko'rsatiş uçun kichik, saqlaş uçun to'liq o'lçamda qayta çizing.
5. Burçak nuqtalari tartibi va tasvir çegarasidan çiqib ketişi (clamp) tekşirilsin. Sifat OpenCV `warpPerspective` bilan taxminan teng; Android'da bilinear filtrlash `FILTER_BITMAP_FLAG` bilan.

Manba: `https://developer.android.com/reference/android/graphics/Matrix` (setPolyToPoly, isAffine). Perspektivli drawBitmap haqida rasmiy bayon yöq: qurilmada sinaş kerak.

---

## Xulosa (10 qatordan oshmaydi)

1. Pdfium (io.legere 1.0.35) merge/split uçun YETMAYDI: `importPages`, yangi hujjat, aylantiriş saqlaş, cropBox o'rnatiş, matn/rasm qo'şiş Kotlin API'da yöq (libpdfium.so'da bor, JNI'da ulanmagan).
2. Pdfium bilan faqat `deletePage` + `saveAsCopy` (sahifalarni olib taşlab saqlaş) va render/matn/bookmark ishonçli.
3. Merge, split, aylantiriş, çiqiş PDF yig'iş, şifrlaş — PdfBox'da bajariladi (`PDFMergerUtility`, `importPage`, `protect`).
4. PdfBox AES-256: kodda ishlaydi (V5/R6, BC kerak emas), lekin qurilmada va boşqa o'quvçilarda ochiliş sinalmagan; AES-128 uçun `setPreferAES(true)` shart, aks holda RC4.
5. Shubhali: katta fayl merge'da OOM (issue #276, standart main-memory rejimi) — `setupTempFileOnly().setTempDir(cacheDir)` va tmp papka Android'da tekşirilsin.
6. Shubhali: `Splitter`/`importPage` bookmark va link manzillarini saqlamaydi, meros resurslarni tashlab ketadi; merge bookmark/forma'ni ko'çiradi.
7. Shubhali: JBIG2 filtri yö'q, JPX uçun jp2-android yö'q — shunday sahifalarni qayta kodlab bö'lmaydi.
8. Hajm: PdfBox+BC o'sişi NOMA'LUM (o'lçov yö'q); `-keep class com.tom_roush.**` va BC provayder qoidalari qisqartişga to'sqinlik qiladi.
9. HTML→PDF: android.print paketidagi yordamçi bilan mumkin, lekin hujjatlanmagan va WebView'ga bog'liq; Markdown yo'li xavfsizroq. Perspektiva: `setPolyToPoly` (4 nuqta) yetadi.
10. Hamma «ishlaydi» fikrlari kod/hujjat bo'yicha; qurilmada sinaş qolgan.
