# PDF Körgiç: yangi asboblar uçun UI/UX rejasi

Holat: reja (kod özgartirilmagan). Asos: `PdfScreen.kt`, `PageView.kt`, `PresentScreen.kt`, `TableScreen.kt`, `MainActivity.kt`, `PdfController.kt`, `Model.kt`, README va RELEASE_NOTES (v0.2.46).

## 0. Hozirgi UI'dan bilib olingani (reja şularga tayanadi)

- Bitta Activity, navigatsiya kutubxonasi yöq. `PdfApp` holatga qarab çizadi: `HomeScreen` / `DocumentView` / `TableScreen`; ustida `PresentScreen` kabi qatlam (`if (c.presenting)`). Yangi ekranlar ham şu usulda qöşiladi.
- Hujjat bitta ish nusxasi (`work.pdf`) bilan işlanadi. Amal (`pageOp`) uni özgartiradi, `dirty = true` bölib, «Saqlaş» yangi nusxa yozadi (`CreateDocument`). Asl fayl hiç qaçon özgarmaydi.
- Jarayon holati: `busy` (tepada çiziq), `message` (snackbar), `ocrProgress` / `cleanProgress` («n / m» + «Töxtat», pastki çapda). Çiqişda «Saqlaş / Bekor / Saqlamay yop» dialogi (`showExit`).
- Dialoglar `rememberSaveable` bilan (ekran aylansa yöqolmaydi). Parol dialogi: yaşirin, «Körsat / Yashir», xato `isError` bilan.
- Koordinatalar `NPt` / `NRect` hamma yerda sahifaga nisbatan 0..1 (masştab va aylantirişga boğliq emas). Bu qoida yangi qatlamlar (qirqiş, qoraytiriş, imzo, belgi) uçun ham saqlanadi.
- Pastki panelda uç çip: «Oqiş / matn», «Qalam», «Rasm» (`Tool.Select/Pen/Crop`). Mavjud `Tool.Crop` aslida «rasm nusxalaş»: yangi «Qirqiş» bilan adaşmasligi uçun çip nomi «Rasm nusxa» bölsin (enum nomi `CopyImage`).
- Çizma va belgi `undoStack` bilan qaytariladi; hujjat amallarini (aylantiriş, OCR, toza nusxa) qaytarib bölmaydi.
- Texnik çegara: `minSdk 26`, Compose BOM 2024.12.01 (`animateItem()` bor), faqat `material-icons-core` (kerakli ikonkalar `ImageVector` bilan qöşiladi), `allowBackup=false` (imzo saqlaş uçun muhim), `FileProvider` bor, Pdfium bitta oqimda (`ed`), yozişda PdfBox.

### Hozirgi UI'dagi muammolar (yangi ekranlar ularni takrorlamasin)

| Muammo | Qayerda | Tuzatiş |
|---|---|---|
| Menyu guruhlanmagan (14 band tekis) | `MainBar` | 1.3 |
| Bosiladigan elementlar 48dp'dan kiçik: qalam rangi 26dp, oçilganlardagi «×» 36dp, `PageIndicator` | `ToolBar`, `RecentTile` | 6.1 |
| TalkBack: sahifalar, rang çiplari, tutqiçlar tavsifsiz (`contentDescription = null`) | `PageView`, `ToolBar` | 6.2 |
| Imlo aralaş: `To'xtatildi`, `so'z`, `qö'şiş`, `bo'yiça`, `Qaranğı` / `qoronği` | `PdfController`, `PdfScreen` | 5.4 |
| «Ortga» (qaytar) va «Orqaga» (çiqiş) deyarli bir xil | `ToolBar` | «Qaytar» |
| OCR xabarida texnik matn: `Pdfium: 120 belgi, bosiş=…` | `startOcr` | foydalanuvçiga körsatmaslik, logga yozmaq |
| Xato xabarida xom `e.message` | `pageOp`, `saveTo` | 5.3 |
| Parol `rememberSaveable`da (holat `Bundle`ga yoziladi) | `PasswordDialog` | 6.5 |
| OCR va tozalaşda ekran öçib qolişi mumkin (`keepScreenOn` faqat taqdimotda) | `OcrStatus` | 6.4 |

## 1. Axborot arxitekturasi

### 1.1 Ikki tur asbob

Bitta qoida. **Bir necha fayl bilan işlaydigan yoki yangi fayl beradigan asbob: «fayl asbobi» (F1)**, alohida töliq ekran. **Bitta hujjatni sahifada körib özgartiradigan asbob: «hujjat asbobi» (F2)**, hozirgi körgiçning özida, pastki panelda.

| Asbob | Tur | Home'dan | Oçiq hujjatdan | Nega şu yerda |
|---|---|---|---|---|
| Birlaştiriş | F1 | bor | bor (hujjat birinçi qatorga qöyiladi) | köp fayl |
| Böliş va ajratiş | F1 | bor | bor (fayl oldindan tanlangan) | yangi fayl(lar) beradi |
| Rasmlardan PDF | F1 (Birlaştiriş bilan bir ekran, 7.1) | bor | yöq | hujjat kerak emas |
| PDF'dan rasm | F1 | bor | bor | yangi fayllar beradi |
| Siqiş | F1 | bor | bor | natija hajmi körsatiladi, asl faylga tegilmaydi |
| Parol (qöyiş / olib taşlaş) | F1 | bor | bor | yangi fayl beradi |
| HTML va jadvaldan PDF | F1 | bor | yöq | boşqa format kirişi |
| Skaner | F1 (özining qadamlari bor) | bor | yöq | hujjat kerak emas |
| Soliştiriş | F1 | bor | bor (oçiq hujjat «Eski fayl» bölib qöyiladi) | ikki fayl |
| Tuzatiş | F1 | bor | yöq (oçiladigan faylda kerak emas) | oçilmaydigan fayl uçun; «Faylni oçib bölmadi» xabarida ham tugma |
| Sahifalar tartibi | F2 (tör ekrani) | bor (fayl oçiladi, keyin tör) | bor | hujjatning özi özgaradi |
| Sahifaga belgi: Sahifa raqamlari, Suv belgisi | F2 (bitta panel, ikki yorliq) | bor (fayl oçiladi) | bor | jonli körinişi sahifada kerak |
| Qirqiş | F2 | bor (fayl oçiladi) | bor | soha sahifada tanlanadi |
| Qoraytiriş | F2 | bor (fayl oçiladi) | bor | soha sahifada tanlanadi |
| Imzo, Matn va eslatma | F2 | bor (fayl oçiladi) | bor | sahifada joylaştiriladi |
| Matnni tani (OCR), Toza nusxa | hozirgi dialoglar | yöq | bor | özgarmaydi, «Asboblar»ga köçadi |

F2 asbob Home'dan tanlansa: avval fayl tanlaş oynasi, fayl oçilgach asbob rejimi avtomatik yoqiladi. Foydalanuvçi asbobdan boşlay oladi.

### 1.2 Home ekrani

```
+------------------------------------------+
| PDF Körgiç                           [⋮] |
|------------------------------------------|
| Oçilganlar                               |
| [Fayl oç]  [Asboblar]                    |
|                                          |
| [plita][plita]                           |
| [plita][plita]     <- hozirgi plitalar   |
+------------------------------------------+
```

- «Fayl oç» (asosiy) va «Asboblar» (tonal) yonma-yon, ikkalasi ≥48dp.
- «Asboblar» `ToolsScreen`ni oçadi: töliq ekran, ikonka + nom + 1 qator izoh, har qator ≥56dp, 5 guruh (1.4).
- Oçilganlar röyxati boş bölsa: hozirgi uzun tavsif matni öçiriladi, öz örniga `ToolsScreen` röyxati bevosita körsatiladi (boş ekran bekor turmasin). Röyxat bölsa, asboblar «Asboblar» tugmasi orqali oçiladi: plitalar bilan aralaştirilmaydi.
- Yuqori paneldagi menyuda «Fayl oç» va «Asboblar» ikkalasi bor.

### 1.3 Hujjat menyusini guruhlaş

Hozirgi 14 bandli tekis menyu 11 bandga kamayadi: uç guruh (guruh sarlavhasi: kiçik, bosilmaydigan `labelSmall` matn; guruhlar `HorizontalDivider` bilan ajraladi).

```
FAYL
  Fayl oç
  Saqlaş (nusxa sifatida)
  Yopiş (oçilganlar röyxati)
KÖRINIŞ
  Sahifaga öt
  Mundarija
  Qoronği rejim: yoq / öçir
  Toza körinişi: …
  Butun sahifa (ekranga siğdir)
  Masştab 100%
  Taqdimot (ijro etiş)
ASBOBLAR
  Asboblar…           -> «Hujjat asboblari» quyi varaği
```

- «Hujjat asboblari» (`ModalBottomSheet`, qatorlar ≥56dp, aylanadi). Tartib: **Sahifalar** (Sahifalar tartibi, Böliş va ajratiş, Qirqiş, Sahifani aylantir, Sahifani öçir) → **Belgi va yozuv** (Sahifa raqamlari, Suv belgisi, Imzo, Matn va eslatma, Qoraytiriş) → **Fayl** (Siqiş, Parol, Birlaştiriş, PDF'dan rasm, Soliştiriş) → **Matn tanişi** (Matnni tani (OCR), Toza nusxa).
- Yuqori panelda «Qidiriş» va «Ulaşiş» ikonkalari qoladi. Qöşimça «Asboblar» ikonkasi qöşilmaydi (panelda joy tor).
- Jadval körinişida (`c.table != null`) «Asboblar» yöq: menyuda faqat «Fayl oç» va «Yopiş» (hozirgidek).
- `busy`, `ocrProgress` yoki `cleanProgress` paytida «Asboblar…» öçiq (6.4).

### 1.4 Asboblar guruhlari (`ToolsScreen` va varaq uçun bir xil)

1. **Sahifalar bilan:** Birlaştiriş, Böliş va ajratiş, Sahifalar tartibi, Qirqiş
2. **Rasm bilan:** Rasmlardan PDF, PDF'dan rasm, Skaner
3. **Belgi va yozuv:** Sahifa raqamlari, Suv belgisi, Imzo, Matn va eslatma, Qoraytiriş
4. **Fayl:** Siqiş, Parol, HTML va jadvaldan PDF, Soliştiriş, Tuzatiş
5. **Matn tanişi:** Matnni tani (OCR), Toza nusxa (hozirgilar, köçirilgan)

Tartib ish mazmuni böyiça; «köp işlatiladigan» tartibi yöq (ilova foydalanuvçini kuzatmaydi).

### 1.5 Ekran holatini saqlaş

`c.activeTool: ToolId?` (enum nomi `rememberSaveable`da) va har asbobning kiçik holat sinfi `PdfController` içida (ViewModel: ekran aylansa saqlanadi). `ToolHost(c)` `PdfApp`da `Scaffold` ustida çiziladi (`PresentScreen` kabi). `ToolHost` oçiq bölsa, uning `BackHandler`i birinçi işlaydi.

## 2. Umumiy oqim shabloni

### 2.1 F1 shabloni: bitta ekran, tört holat

```
 SOZLAMA --[Boşla]--> JARAYON --(tugadi)--> NATIJA
    ^                    |  \                  |
    |                [Töxtat] \--(xato)--> XATO |
    +-----[Sozlamaga qayt]--------------------+
```

Bitta `ToolScaffold` (yuqori panel: «←» + asbob nomi; pastda yopişqoq asosiy tugma). Har asbob uçun alohida ekran emas: `ToolScaffold` + uç umumiy panel (`ProgressPanel`, `ResultPanel`, `ErrorPanel`) + asbobga xos sozlama bölagi.

**SOZLAMA** (tepadan pastga):
1. Fayl bölimi: `FileSlot` (bitta fayl) yoki `FileList` (köp fayl). Oçiq hujjatdan kelgan bölsa, tayyor qöyilgan, «Almaştir» bilan özgartiriladi. Boş holat: katta «Fayl tanla» kartasi.
2. Sozlamalar (asbobga xos, 3-bölim). Standart qiymatlar doim tanlangan: foydalanuvçi hiç narsa özgartirmay «Boşla»ni bossa, mantiqiy natija çiqadi.
3. Natija haqida bir qator: «12 sahifa → 3 ta fayl». Faqat aniq hisoblanadigan joyda.
4. Pastki yopişqoq tugma: asbob fe'li («Birlaştir», «Siq», «Böl»…). Shart bajarilmasa tugma öçiq va tepasida **sababi** yoziladi («Kamida 2 ta fayl kerak»): jim öçiq tugma yöq.

**JARAYON:** sozlama örniga `ProgressPanel`: asbob nomi, «n / m sahifa» (yoki «n / m fayl»), `LinearProgressIndicator`, «Töxtat» tugmasi (OCR'dagi bilan bir nom, ≥48dp), ekran öçmaydi (6.4). «Töxtat» xatti-harakati hamma yerda bir xil: tayyor bölgan qism saqlanadi va natija sifatida körsatiladi («Töxtatildi: 5 / 12 tayyor»); hiç narsa tayyor bölmasa «Töxtatildi: hiç narsa özgarmadi» (hozirgi xabar).

**NATIJA** (`ResultPanel`):
- birinçi sahifaning kiçik rasmi, fayl nomi, hajmi, sahifalar soni;
- asosiy tugma **«Oç»**: natija ish nusxasi bölib oçiladi va `dirty = true` bölib qoladi (yopilganda «Saqlaş / Bekor / Saqlamay yop» söraydi, ya'ni natija yöqolmaydi); ikkinçi darajada **«Saqlaş»** (`CreateDocument`) va **«Ulaş»** (`FileProvider`);
- «Sozlamaga qayt» (matn tugma): sozlamalar saqlanadi, qayta boşlaş mumkin (Siqiş'da daraja almaştiriş uçun muhim);
- asbobga xos qöşimça: hajm taqqoslaş, ogohlantiriş kartasi.
- Köp fayl natijasi (Böliş, PDF'dan rasm): fayllar röyxati, har birida «Oç / Ulaş», tepada «Papkaga saqlaş» va «Hammasini ulaş».

**XATO** (`ErrorPanel`): bir jumla sabab + bir jumla çora (5.3), «Qayta urin», «Sozlamaga qayt». Texnik tafsilot «Batafsil» ostida yaşirin; xom `e.message` birinçi qatorda körinmaydi.

### 2.2 Natija qayerda turadi

Natija `cacheDir/tools/` içida. Foydalanuvçi «Saqlaş», «Ulaş» yoki «Oç» demay çiqmoqçi bölsa, `showResultExit` dialogi (hozirgi `showExit` kabi):

> **Natija saqlanmadi**
> Çiqsangiz, tayyor fayl yöqoladi.
> [Saqlaş] [Bekor] [Saqlamay çiq]

Uç amaldan biri bajarilgan bölsa, dialog çiqmaydi. Keş ilova boşlanganda tozalanadi (`shareDir` kabi).

### 2.3 F2 shabloni (hujjat asboblari)

Asbob = körgiçning pastki panelidagi rejim. Panel: sarlavha (asbob nomi), sozlamalar, ikki tugma: **«Qöllaş»** (hujjatga yozadi, `dirty = true`) va **«Bekor»** (hiç narsa özgarmaydi). Qöllagandan keyin hujjat amali **«Qaytar»** bilan bir poğona qaytariladi (oxirgi `work.pdf` nusxasi `work.prev` da turadi; qöşimça disk hajmi ≈ hujjat hajmi). Natija «Saqlaş» (hozirgi) bilan faylga yoziladi. Alohida natija ekrani yöq: hujjatning özi natija.

«Orqaga» zanjiri 6.3'da.

## 3. Har asbob uçun reja

Qisqartma: **Kirish** (qayerdan oçiladi), **Oqim**, **Elementlar / standart**, **Köriniş** (oldindan körsatiş, jonli özgarişlar), **Xato va boş holat**.

### 3.1 Birlaştiriş (Rasmlardan PDF bilan bir ekran)

Kirish: Home → Asboblar; hujjat menyusi (oçiq hujjat birinçi qatorga qöyiladi). «Rasmlardan PDF» plitasi şu ekranni oçadi, lekin avval rasm tanlaş (galereya) oynasi çiqadi.

```
+------------------------------------------+
| ←  Birlaştiriş                           |
|------------------------------------------|
| Fayllar (3)              [+ PDF] [+ Rasm]|
| [≡][mini] hisobot.pdf     12 bet  1,2 MB [×]|
| [≡][mini] shartnoma.pdf    4 bet  0,3 MB [×]|
| [≡][mini] IMG_204.jpg      rasm   2,8 MB [⟳][×]|
|                                          |
| Rasm sahifalari (rasm bölsa körinadi)    |
| Sahifa ölçami:  (A4) ( Rasm ölçami )     |
| Yönaliş: (Avto)(Tik)(Yotiq)     <A4 uçun>|
| Çetlar:  (Yöq)(Kiçik)(Katta)             |
| [ sahifa körinişi: A4, rasm siğdirilgan ]|
|                                          |
| Jami: 17 sahifa, taxminan 4,3 MB         |
| [          Birlaştir          ]          |
+------------------------------------------+
```

- Qator: suriş tutqiçi `≡` (48dp), mini rasm, nom, sahifalar soni, hajm, «×». Rasm qatorida «⟳» (90° aylantir). Parolli PDF qatorida qulf ikonkasi va «Parol kiriting» (hozirgi `PasswordDialog`); parol kiritilmaguncha «Birlaştir» öçiq.
- Tartib: surib (`FileList`, 4.1 dagi algoritmning bir ustunli varianti) yoki qatorning accessibility amallari «Yuqoriga / Pastga siljit».
- Standart: A4, Yönaliş «Avto», Çetlar «Kiçik». «Rasm ölçami» tanlansa: sahifa rasm ölçamida (JPG/PNG oçişdagidek 150 dpi deb olinadi), «Yönaliş» va «Çetlar» yaşiriladi.
- Köriniş: «Rasm sahifalari» bölimi röyxatda kamida bitta rasm bölsagina körinadi. Sahifa körinişi: A4 nisbatli kiçik `Box`, ichida birinçi rasm siğdirilgan, çetlar jonli; sozlama özgarsa darhol özgaradi (rasm qayta yuklanmaydi).
- Sahifalar soni aniq; hajm «taxminan» (fayl hajmlari yiğindisi).
- Boş holat: röyxat boş: «Fayl qöşing» kartasi, «Birlaştir» öçiq: «Kamida 2 ta fayl kerak». Bitta rasm bölsa ruxsat (rasm → PDF).
- Xato: bitta fayl oçilmasa, qator qizil + «Oçilmadi» + «×»; qolganlar bilan davom etiş mumkin. Bir fayl ikki marta qöşilsa ruxsat.

### 3.2 Böliş va ajratiş (bitta ekran, ikki rejim)

```
| ←  Böliş va ajratiş                      |
| Fayl: hisobot.pdf  (48 sahifa)  [Almaştir]|
| (Oraliq böyiça)   (Har N sahifada)       |
|------------------------------------------|
| Oraliq böyiça:                           |
|  [ 1-3, 7                    ] [Rasmdan] |
|  5 sahifa: 1, 2, 3, 7, 9                 |
|  [Hammasi] [Joriy sahifa (7)]            |
|  [ ] Har bir bölak alohida fayl          |
|------------------------------------------|
| Har N sahifada:  [  5  ]                 |
|  48 sahifa → 10 ta fayl: 1–5, 6–10, …    |
| [            Ajrat / Böl           ]     |
```

- Rejim 1 «Oraliq böyiça»: `PageRangeField` (4.5). «Alohida fayl» **öçiq** bölsa, tanlangan sahifalar bitta yangi faylga yiğiladi (tugma **«Ajrat»**); **yoqiq** bölsa, oraliqning har bir bölagi («1-3», «7») alohida fayl (tugma **«Böl»**). Standart: öçiq.
- Rejim 2 «Har N sahifada»: N maydoni (standart boş, «Masalan: 5»), jonli xulosa «48 sahifa → 10 ta fayl: 1–5, 6–10, …». Tugma **«Böl»**. N ≥ sahifalar soni bölsa: «Bitta fayl bölib qoladi: N ni kiçikroq qiling».
- «Rasmdan» tugmasi `PageGrid`ni tanlaş rejimida oçadi (4.1); tanlangan sahifalar maydonga «1-3, 7» bölib yoziladi.
- Natija: 1 fayl bölsa `ResultPanel`, köp bölsa fayllar röyxati. Nomlar: `{asl}-1-3.pdf`, `{asl}-7.pdf`; bölaklar uçun `{asl}-1-5.pdf`.
- Çora: juda köp fayl çiqadigan bölsa («Böliş 80 ta fayl beradi»; çegara sinab belgilanadi) «Davom etasizmi?» tasdiqi.
- Xato: «Oraliq boş» → tugma öçiq + yordam matni; «12-sahifa yöq: hujjatda 10 sahifa bor».

### 3.3 Sahifalar tartibi (tör ekrani, F2)

```
+------------------------------------------+
| ←  Sahifalar tartibi (12)       [Tayyor] |
|------------------------------------------|
| [1 ✓][2   ][3   ]                        |
| [4   ][5 ⟳][6   ]   <- kiçik rasmlar     |
| [7   ][8   ][9   ]   uzoq bosib sur      |
+------------------------------------------+
Tanlaş rejimida (3 tanlandi):
| ✕  3 tanlandi  [⟳] [🗑] [←] [→] [Hammasi] |
```

- Hujjat sahifalari miniatyura bölib çiziladi. Har miniatyura: sahifa raqami (pastki çap), tanlaş doirasi (yuqori öng, 48dp bosiş maydoni), aylantirilgan bölsa «⟳» belgisi.
- **Surib tartiblaş:** uzoq bosib ushlab suriladi (tizim `longPressTimeout`). Qöyilganda ostidagi sahifalar `animateItem()` bilan siljiydi. Ushlaganda bir marta haptic.
- **Köp tanlaş:** doirani bossa, tanlanadi; birinçi tanlangandan keyin har bosiş tanlaydi / bekor qiladi. Yuqori panelda «N tanlandi» va amallar: **Aylantir** (90°), **Öçir**, **Çapga / Öngga siljit** (tanlanganlarni bir qadam: surişga muqobil va TalkBack uçun), **Hammasi**, «✕» tanlaşni bekor qiladi.
- **Öçiriş:** tasdiqsiz, lekin snackbar «3 sahifa öçirildi» + **«Qaytar»**. Hammasini öçirib bölmaydi: «Hujjatda kamida bitta sahifa qolişi kerak».
- **Qöllaş:** «Tayyor» özgariş bölgandagina yoqiq. Bosilsa bitta `pageOp` (yangi tartib, aylantiriş va öçirişlar birdaniga) → hujjat yangilanadi, `dirty = true`, tör yopiladi. Özgariş bölsa va «←» bosilsa: «Özgarişlar qöllanilmadi. Çiqasizmi?» [Qöllaş] [Bekor] [Qöllamay çiq].
- Holat sahifa raqami bilan emas, har sahifaning özgarmas `id`si bilan saqlanadi (aralaştirişdan keyin ham aniq).
- Birinçi relizda **qisqa bosiş = tanlaş** (sahifani katta körişi yöq).
- Miniatyuralar tayyor bölgunça kulrang plita; aylantirişda faqat körinayotganlar çiziladi.

### 3.4 PDF'dan rasm

```
| ←  PDF'dan rasm                          |
| Fayl: hisobot.pdf (48 sahifa) [Almaştir]  |
| Sahifalar: (Hammasi)(Joriy)(Tanlangan)   |
|   [ 1-3, 7                  ] [Rasmdan]  |
| Format:  (PNG) (JPG)         Sifat: ●──── <JPG>|
| Aniqlik: (Oddiy)(Yuqori)(Juda aniq)      |
| 5 ta rasm                                |
| [   Rasmga aylantir   ]                  |
```

- Standart: Hammasi, PNG, Oddiy. «Tanlangan» tanlansa `PageRangeField` va «Rasmdan» körinadi. «Sifat» faqat JPG'da körinadi.
- Jonli qator: «5 ta rasm». Aniqlik: «Oddiy: ekran uçun», «Yuqori: çop uçun», «Juda aniq: mayda yozuvli çizmalar uçun» (aniq dpi qiymatlari sinab belgilanadi). Sahifa uzun tomoni çegaradan oşsa, hozirgi OCR/tozalaşdagidek kiçraytiriladi va natijada «Katta sahifalar kiçraytirildi» qatori çiqadi.
- Natija: rasmlar töri (miniatyura), asosiy tugma **«Galereyaga saqlaş»** (`MediaStore`, albom «PDF Körgiç»; Android 10+ da ruxsat söralmaydi, Android 8–9 da yozuv ruxsati söraladi). Ikkinçi darajada «Papkaga saqlaş» va «Ulaş». Saqlangach snackbar «12 ta rasm galereyaga saqlandi» + **«Galereyani oç»**.
- Töxtatilsa: tayyor rasmlar saqlanadi (2.1).
- Xato: «Xotira yetmadi: aniqlikni pasaytiring».

### 3.5 Sahifaga belgi: Sahifa raqamlari va Suv belgisi (F2, bitta panel)

Panel ikki yorliq: **Raqam** | **Suv belgisi**. Umumiy qismlar: `PositionPicker`, `PageRangeField`, jonli ustki qatlam.

```
Panel (pastki, ekranning ~40%i; ustida sahifa körinadi)
| Belgi qöyiş                    [Bekor] |
| (Raqam) (Suv belgisi)                  |
| Joy:  [ ][ ][ ]   Format: (1)(1 / N)   |
|       [ ][ ][ ]            (Sahifa 1)  |
|       [x][ ][ ]   Boşlanğiç: [ 1 ]     |
| Kattalik: (Kiçik)(Oddiy)(Katta)        |
| Sahifalar: (Hammasi) (Oraliq…)         |
| [ ] Birinçi sahifaga qöyma             |
| [               Qöllaş              ]  |
```

**Raqam:** joy 6 variant (yuqori / pastki × çap / markaz / öng), standart pastki markaz. Boşlanğiç raqam standart 1. Format: `1`, `1 / N`, `Sahifa 1`, `- 1 -`, standart `1`. Kattalik standart «Oddiy». «Birinçi sahifaga qöyma» standart öçiq. Oraliq tanlangan bölsa, raqam faqat şu sahifalarga qöyiladi va boşlanğiç raqamdan oşib boradi.

**Suv belgisi:** Tur: **Matn** | **Rasm**. Matn: maydon (standart boş, «Masalan: MAXFIY»), rang (Kulrang standart, Qora, Qizil, Kök). Rasm: «Rasm tanla» (PNG şaffofligi saqlanadi). Hajm (sahifa enining uluşi, standart 40%), **Şaffoflik** (standart 30%), **Joy** (3×3, standart markaz) va **Burçak** (0° yoki 45°; matn uçun markazda 45° standart). «Burçak» sözi ikki ma'noda tuşunilişi mumkin: joy (sahifa burçaklari) va qiyşiqlik darajasi; ikkalasi alohida elementlar.

- Köriniş: panel oçilganda sahifada **jonli ustki qatlam** (Canvas) har özgarişda darhol yangilanadi. Çizilişi va yozilişi bitta `layout` funksiyasidan olinadi (aks holda körinişi va natija farqlanadi). «Hammasi (12 sahifa)» qatori boşqa sahifalarga qöyilişini eslatadi.
- Boş holat: Suv belgisida matn boş va rasm tanlanmagan bölsa «Qöllaş» öçiq: «Matn kiriting yoki rasm tanlang».
- «Qöllaş»dan keyin snackbar «Raqamlar qöyildi» + «Qaytar». Suv belgisi mazmunga qöşiladi (çizma kabi): saqlangandan keyin öçirib bölmaydi. Panelda bir qator: «Saqlangandan keyin öçirib bölmaydi».

### 3.6 Qirqiş (F2)

```
| Qirqiş                          [Bekor]|
| Sahifada sohani tanlang                |
| Qöllaş: (Hamma sahifaga)(Faqat shu sahifaga)|
| ⓘ Qirqilgan qism faylda qoladi.        |
| [ Boşidan ]               [  Qöllaş  ] |
```

- Soha: sahifada surib tanlanadi (hozirgi `Tool.Crop` kabi), keyin 4 burçak va ichini surib köçirib tuzatiladi (tutqiç ≥48dp). Soha tashqarisi xira, ichi aniq.
- Standart: **Hamma sahifaga** («Faqat shu sahifaga» ham bor). Sahifa ölçamlari farq qilsa, soha nisbatan (0..1) qöyiladi; panelda qator: «Ölçami boşqa sahifalarda nisbat saqlanadi».
- Ogohlantiriş (doim körinadi): «Qirqilgan qism faylda qoladi, faqat körinmaydi. Maxfiy joy uçun «Qoraytiriş»ni işlating.»
- Boş holat: soha tanlanmagan bölsa «Qöllaş» öçiq. Juda kiçik soha: «Soha juda kiçik» (hozirgi `r.width > 0.03f` çegarasi bilan mos).

### 3.7 Parol (F1: Parol qöyiş | Parolni olib taşlaş)

```
| ←  Parol                                 |
| Fayl: hisobot.pdf        [Almaştir]      |
| (Parol qöyiş)  (Parolni olib taşlaş)     |
|------------------------------------------|
| Parol:      [•••••••]       [Körsat]     |
| Takrorlang: [•••••••]                    |
| ┌ Ogohlantiriş ───────────────────────┐  |
| │ Parolni unutsangiz, faylni oçib      │  |
| │ bölmaydi. Tiklaş yöq: ilova ham,     │  |
| │ boşqa dastur ham yordam bera olmaydi.│  |
| └──────────────────────────────────────┘  |
| [ ] Tuşundim: parolni yöqotsam, fayl     |
|     oçilmaydi                            |
| [          Parol qöy           ]         |
```

**Parol qöyiş:** ikki maydon (yaşirin; bitta «Körsat / Yashir» ikkalasini boşqaradi), jonli tekşiruv («Parollar bir xil emas»). Ogohlantiriş kartasi yopilmaydi. **Tasdiq katakçasi majburiy**: «Parol qöy» tugmasi uni belgilamaguncha öçiq (qaytmas amal). Natija kartasida: «Asl fayl parolsiz qoldi: kerak bölmasa, özingiz öçiring».

**Parolni olib taşlaş:** sarlavha ostida qator: «Parolni bilsangiz, parolsiz nusxa tuziladi. Parolni topib bermaydi.» Fayl parolli bölsa, parol kiritiladi (hozirgi `PasswordDialog`); parolsiz bölsa «Bu faylda parol yöq» va tugma öçiq. Natijada: «Yangi fayl parolsiz: uni kim oçsa, körà oladi».

- Standart yorliq: «Parol qöyiş». Fayl allaqaçon parolli bölib, biz oçgan bölsak, «Parolni olib taşlaş» yorliği taklif qilinadi (majburlanmaydi).
- Xato: «Parol töğri kelmadi» (hozirgi), «Parol boş bölmasin».
- Parol xavfsizligi: parol faqat ViewModel xotirasida (6.5).

### 3.8 Siqiş (F1)

```
| ←  Siqiş                                 |
| Fayl: skan.pdf   48 sahifa   31,4 MB     |
| Daraja:                                  |
| (○) Yengil   sifat deyarli özgarmaydi    |
| (●) Örta     tavsiya                     |
| (○) Kuçli    hajm eng kam, rasmlar xiralaşadi |
| Hozirgi hajm: 31,4 MB                    |
| [            Siq              ]          |
```

Natija:
```
| 31,4 MB → 6,2 MB   (−80%)                |
| [Asl] [Siqilgan]  <- 1-sahifa yonma-yon  |
| [Oç] [Saqlaş] [Ulaş]    Boşqa daraja     |
```

- Standart: «Örta». Darajalar = rasm aniqligi va JPEG sifati juftligi; aniq qiymatlar real fayllarda sinab belgilanadi (reja ular uçun raqam bermaydi).
- **Oldindan:** faqat aniq narsa: hozirgi hajm, sahifalar soni, tezkor tahlildan bir qator: «Fayl asosan rasm: yaxşi siqiladi» yoki «Fayl asosan matn: kam siqiladi». Natija hajmi taxmini körsatilmaydi (öylab topilgan raqam foydalanuvçini aldaydi).
- **Keyin:** «Asl → Yangi (−X%)», 1-sahifa «Asl | Siqilgan» yonma-yon (bosib kattalaştiriş mumkin). Yangi fayl asldan **kiçik bölmasa**: «Fayl allaqaçon ixçam: kiçraymadi», asosiy tugma «Boşqa daraja», «Saqlaş» ikkinçi darajaga tuşadi. Asl fayl hiç qaçon almaştirilmaydi.
- Qayta siqiş doim asl fayldan boşlanadi (siqilgan faylni yana siqmaymiz). «Boşqa daraja» sozlamaga qaytaradi.
- Ogohlantiriş: «Rasmlar qayta kodlanadi: yangi fayldagi sifatni qaytarib bölmaydi (asl fayl özgarmaydi)».
- Xabarlar: «Xotira yetmadi», «Fayl oçilmadi», «Faylda siqiladigan rasm yöq» (neytral xabar).

### 3.9 Imzo (F2)

```
Panel:
| Imzo                           [Bekor] |
| [ imzo1 ][ imzo2 ][ + Yangi ]          |
| Imzo 3-sahifaga qöyiladi               |
| (ramka içida: surib köçir, burçagidan kattalaştir) |
| [ ✕ Bekor ]                [ ✓ Qöy ]   |
```

Yangi imzo: töliq ekran dialog (4.2): çizma maydoni, [Tozala] [Qaytar] [Tayyor], «Saqlab qöyilsin» katakçasi (standart yoqiq).

- Oqim: «Imzo» rejimi → saqlangan imzo çipini bosiş (yoki «+ Yangi» bilan çizadi) → imzo ramka bölib hozir körinib turgan sahifa markaziga qöyiladi → surib köçiriladi, ramka burçagi (≥48dp tutqiç) bilan nisbati saqlanib kattalaştiriladi → **«Qöy»** (✓). Şu sahifada yana bir marta qöyiş mumkin: panel «Yana qöy» bilan qoladi.
- «Qöy»da imzo mavjud `Stroke` çizmalariga aylanadi (`c.strokes`: sahifa va nisbiy koordinata) va bitta `undo` qadami bölib qöşiladi. Yangi saqlaş mantiqi kerak emas: «Qaytar» işlaydi, «Saqlaş» özi yozadi.
- Saqlangan imzolar: ilovaning xususiy papkasida (vektor çizma; `allowBackup=false`, ya'ni zaxira nusxaga tuşmaydi). Çipni uzoq bossa «Öçir» (tasdiq dialogi bilan). Birinçi relizda bitta saqlangan imzo yetadi; keyin röyxat gorizontal aylanadi.
- Birinçi marta ochilganda kiçik kart: «Bu qöl çizmasi: raqamli imzo (sertifikat) emas».
- Qoronği rejimda ham imzo maydoni oq fonda, çizma qora yoki kök (`invert` ta'sir qilmaydi).
- Boş holat: saqlangan imzo yöq bölsa röyxatda faqat «+ Yangi». Çizma boş bölsa «Tayyor» öçiq: «Imzo çizing».

### 3.10 Matn va eslatma (F2)

```
| Matn va eslatma                [Bekor] |
| (Matn) (Eslatma)                       |
| Kattalik: (Kiçik)(Oddiy)(Katta)        |
| Rang: ● ● ● ●   (48dp bosiş maydoni)   |
| Sahifada yozmoqçi bölgan joyni bosing  |
```

- **Matn:** sahifada bosilgan joyda yozuv maydoni (klaviatura darhol), «Tayyor» yoki boşqa joyni bosiş mazmunga qöşadi. Surib köçiriladi, eni burçak tutqiçi bilan özgartiriladi. Sahifa mazmuniga yoziladi (Noto Sans: özbek harflari bor).
- **Eslatma:** sahifada kiçik ikonka; bosilsa matn oynasi oçiladi (haqiqiy PDF eslatma annotatsiyasi: boşqa körgiçlarda ham oçiladi). Saqlangunça tahrir qilinadi.
- Rang: mavjud `PEN_COLORS` (tört rang), standart qora (matn) / sariq (eslatma). Kattalik standart «Oddiy».
- Saqlanmagan matn va eslatma `c.highlights` / `c.strokes` kabi `c.notes` röyxatida, `undo` (bitta qadam) bilan qaytariladi. Saqlangandan keyin tahrir qilib bölmaydi (çizma bilan bir xil qoida).
- Boş matn bilan «Tayyor»: hiç narsa qöşilmaydi (jim).

### 3.11 Qoraytiriş (F2): eng nozik asbob

Maqsad: foydalanuvçi **nima bölayotganini aniq bilsin**. Uç qatlam: panel matni, tasdiq dialogi, natija tekşiruvi.

```
Panel:
| Qoraytiriş                     [Bekor] |
| Qoraytiriladigan joyni sahifada surib belgilang |
| 3 joy, 2 sahifada          [Qaytar]    |
| [ ] Töliq qora körinişi (tekşiriş uçun) |
| ⓘ Qoraytirilgan sahifalar rasmga aylanadi: |
|   matn tanlanmaydi va qidirilmaydi.    |
| [Topilganlarni qoraytir…]  [Qoraytir]  |
```

- **Belgilaş:** sahifada surib törtburçak çiziladi (hozirgi qirqiş qatlamining özi). Çizilganni bosib tanlaş → burçak tutqiçlari (≥48dp) va «Öçir» belgisi. Bir sahifada bir necha joy mumkin. Belgilangan joy: yarim şaffof qora + diagonal çiziq (matn körinib turadi: tekşirişga yordam). «Töliq qora körinişi» yoqilsa, tam qora (natija qanday bölişini körsatadi).
- **«Topilganlarni qoraytir…»:** hozirgi qidiriş natijalarini (`SearchHit.rects`) qoraytiriş belgilariga aylantiradi (hammasi yoki tanlangani). Qidiriş mavjud, shuning uçun ish kam. TalkBack uçun ham yaroqli yagona yöl (4.4).
- **«Qoraytir»** bosilganda har safar dialog:

> **Qoraytiriş qaytmaydi**
> • Belgilangan sahifalar rasmga aylantiriladi, qora joylar rasm içiga qötilib qoladi: matn, qidiriş va nusxalaş şu sahifalarda butunlay yöqoladi.
> • Qolgan sahifalar özgarmaydi.
> • Asl fayl özgarmaydi. Ulaşişdan oldin «Saqlaş»ni bosib, **yangi** faylni ulaşing.
> [ ] Tuşundim  *(birinçi marta majburiy; keyin dialogda qisqa matn)*
> [Bekor]  [Qoraytir]

- **Natija tekşiruvi (haqiqiy):** saqlangan fayl qayta oçilib, rasmga aylangan sahifalarda matn qolmaganini tekşiradi. Xabar: «2 sahifa rasmga aylantirildi. Tekşirildi: bu sahifalarda matn qolmadi.» Tekşiruv muvaffaqiyatsiz bölsa natija fayli öçiriladi va «Tekşiruv ötmadi: … Bu faylni ulaşmang» çiqadi. Qoraytirilgan sahifalardagi forma maydonlari va ularga olib boruvçi mundarija bandlari hamişa öçiriladi; fayl xossalari (`/Info`, XMP) esa tasdiq dialogidagi katakça bö'yiça (standart: tozalanadi). Qolgan sahifalar tegilmaydi. Qoraytirilgan sahifaga ishora qiluvçi nomli manzillar, tuzilma daraxti (`/StructTreeRoot`, `/Alt`, `/ActualText`) va `/MarkInfo` ham olib taşlanadi (tuzilma butun hujjatdan, ya'ni qolgan sahifalarning ekran öqigiç belgilari ham ketadi). Biriktirilgan fayllar tozalanmaydi: natija xabarida ogohlantiriladi.
- Saqlaş uçun taklif nomi: `{asl}-qoraytirilgan.pdf`.
- Qalam bilan qora çizma qoraytiriş emas (matn ostida qoladi). Qalam panelida bir marta çiqadigan maslahat: «Maxfiy joyni Qalam bilan yopmang: «Qoraytiriş»ni işlating».
- «Qaytar» hujjat amalini qaytaradi (saqlanmagan bölsa; asl fayl diskda özgarmagan).

### 3.12 HTML va jadvaldan PDF (F1)

```
| ←  HTML va jadvaldan PDF                 |
| Fayl: hisobot.xlsx        [Almaştir]     |
| (jadval bölsa)                           |
| Varaqlar: [x] Varaq1  [ ] Varaq2         |
| Yönaliş: (Avto)(Tik)(Yotiq)  Kegl: (Kiçik)(Oddiy)|
| [x] Birinçi qator har sahifada           |
| [x] Katak çiziqlari                      |
| (HTML bölsa) Sahifa: A4  Çetlar: (Kiçik)(Katta)|
|  ⓘ Ilova internetsiz: tashqi rasm va uslublar çiqmaydi |
| [         PDF qil          ]             |
```

- Fayl turi avtomatik aniqlanadi (`FileKind`): CSV, TSV, XLSX, ODS uçun jadval sozlamalari; HTML uçun HTML sozlamalari. Boşqa tur: «Bu fayl turi qöllab-quvvatlanmaydi» (DOC, DOCX, PPTX oçilmaydi: hozirgi xabar bilan bir xil).
- Standart: Yönaliş «Avto» (ustunlar köp bölsa yotiq), Kegl «Oddiy», birinçi qator takrorlanadi, çiziqlar yoqiq, birinçi varaq tanlangan, qolganlari ixtiyoriy.
- Çegara (jadval körgiçi bilan bir xil): varaqda 20 000 qator va 256 ustun; oşsa «Jadval juda katta: bir qismi qöşildi».
- Köriniş: natijaning birinçi sahifasi `ResultPanel`da; yoqmasa «Sozlamaga qayt». Alohida oldindan köriniş ekrani qöşilmaydi.
- Xato: «Faylni oçib bölmadi»; CSV'da «Matn kodlaşi aniqlanmadi».

### 3.13 Skaner (F1, özining qadamlari bor)

```
Boşlanğiç:
| ←  Skaner                                |
| [ Kamera ]   [ Galereya (bir nechta) ]   |

Sahifa tahriri (bitta ekran, yorliqlar pastda):
| ←  Skaner    3 sahifa           [Tayyor] |
|  ┌──────────────────────────────┐        |
|  │  ◯────────────────◯          │  <- lupa|
|  │  │   rasm        │           │        |
|  │  ◯────────────────◯          │        |
|  └──────────────────────────────┘        |
| (Burçaklar) (Tozalaş)                    |
| [Butun surat] [⟳ Aylantir]               |
| [▢1][▢2*][▢3] [+ Kamera][+ Galereya]     |
```

- **Qadamlar bitta ekranda:** «Burçaklar» yorliği: `CornerPicker` (4.3). «Tozalaş» yorliği: **Asl | Kulrang | Qora-oq** (hozirgi «Toza nusxa» rejimlari, standart «Kulrang»); sahifa körinişi kiçik nusxada jonli yangilanadi. Köp sahifa: pastda sahifalar qatori (miniatyura), bosib tanlanadi, uzoq bosib surib tartiblanadi, tanlangan sahifada «Öçir».
- Kamera: tizim kamera ilovasi (`TakePicture` + `FileProvider`): ilova kamera ruxsatini söramaydi. Suratga olingach ilovaga qaytadi, «+ Kamera» bilan davom etadi. Ichki kamera (CameraX) keyingi bosqichda: yangi kutubxona va ruxsat kerak.
- Burçaklar standart: butun surat (avtomatik aniqlaş birinçi relizda yöq). Tartib: yuqori-çap, yuqori-öng, pastki-öng, pastki-çap; törtburçak notöğri (kesişgan) bölsa çiziq qizil + «Burçaklar tartibi notöğri», «Tayyor» öçiq.
- «Tayyor»: har sahifa perspektiva tuzatilib (`Matrix.setPolyToPoly`) va tanlangan toza rejim bilan PDF'ga yoziladi. Sahifa ölçami: tuzatilgan rasm nisbati. Jarayon: «n / m sahifa» + «Töxtat».
- Natija: `ResultPanel`; qöşimça tugma **«Matnni tani (OCR)»**. Tartib README'ga mos: avval «Toza nusxa», keyin OCR.
- Boş va xato: galereyada rasm tanlanmasa jim qaytadi; rasm oçilmasa «“IMG_204.jpg” oçilmadi. Boşqa rasm tanlang.»; xotira yetmasa körsatiş kiçraytirilgan nusxada, yozişda asl ölçamda, kerak bölsa kiçraytirib davom etadi va xabar beradi.
- Holat: suratlar `cacheDir/scan/`da, burçaklar va rejim ViewModel'da: ekran aylansa va kameradan qaytganda yöqolmaydi.

### 3.14 Soliştiriş (F1, ikki PDF matn farqi)

```
| ←  Soliştiriş                            |
| Eski fayl: v1.pdf (12 bet)   [Almaştir]  |
| Yangi fayl: v2.pdf (13 bet)  [Almaştir]  |
| [          Soliştir          ]           |

Natija:
| 14 qöşildi · 6 öçirildi                  |
| (Hammasi)(Qöşildi)(Öçirildi)             |
| 3-sahifa (yangi)                         |
|  − eski jumla…                           |
|  + yangi jumla…                          |
| [Hisobotni ulaş]                         |
```

- Natija fayl emas, röyxat. Har qator: `+` (qöşildi) yoki `−` (öçirildi) belgisi va matn; rang faqat qöşimça belgi (rangga yolğiz tayanilmaydi). Qator bosilsa tegişli sahifa hujjatda oçiladi (oçiq hujjat bölsa).
- Matn bir uzluksiz oqim sifatida soliştiriladi (sahifa siljişi farqni buzmasin); sahifa raqami har qator uçun belgilanadi.
- Doim körinadigan ogohlantiriş: «Faqat matn soliştiriladi. Rasm, jadval joylaşuvi va format hisobga olinmaydi. Skan (matnsiz) sahifalar soliştirilmaydi: avval OCR qiling».
- Boş holat: farq yöq: «Matnda farq topilmadi». Matnsiz fayl: «Bu faylda matn yöq. Avval OCR qiling.»
- «Hisobotni ulaş»: `.txt` (qatorlar `+` / `−` bilan).

### 3.15 Tuzatiş (F1)

```
| ←  Tuzatiş                               |
| Fayl: buzilgan.pdf          [Almaştir]   |
| Buzilgan faylning tuzilmasini qayta yiğadi. |
| Natija kafolatlanmaydi.                  |
| [           Tuzat            ]           |
```

- Kirişlar: Home → Asboblar → Tuzatiş; shuningdek «Faylni oçib bölmadi» snackbar'ida **«Tuzatib körish»** tugmasi (şu fayl oldindan tanlangan).
- Natija: «N sahifa qaytarildi» (qançasi yöqolganini bilmaymiz va aytmaymiz). `ResultPanel`da birinçi sahifa körinadi. Qöşimça qator: «Natijani köz bilan tekşiring».
- Fayl normal oçilsa: «Bu fayl buzilmagan, lekin yana tuzatib körişingiz mumkin».
- Xato: «Fayl butunlay buzilgan: tuzatib bölmadi».

## 4. Maxsus murakkab komponentlar

### 4.1 `PageGrid`: surib tartiblaş va köp tanlaş (kutubxonasiz)

Asos: `LazyVerticalGrid(GridCells.Adaptive(96.dp), state)`; element kaliti sahifaning özgarmas `id`si (`key = { it.id }`), shuning uçun `animateItem()` siljişlarni özi animatsiya qiladi. Holat: `items: SnapshotStateList<PageItem(id, src, rot)>`, `selected: Set<Int>`, `draggingId`, `dragOffset`.

Suriş algoritmi:
1. Surişni **butun törning bitta** `pointerInput(Unit)`i qabul qiladi (har element uçun alohida emas: surilayotgan element qayta tuzilsa ham jest uzilmaydi). `detectDragGesturesAfterLongPress`.
2. `onDragStart(pos)`: `gridState.layoutInfo.visibleItemsInfo` içidan bosilgan nuqta joylaşgan elementni topadi → `draggingId`, `dragOffset = 0`, haptic.
3. `onDrag(delta)`: `dragOffset += delta`. Surilayotgan element markazi = `item.offset + item.size / 2 + dragOffset`. Markaz boşqa elementning törtburçagiga tuşsa → `items.move(from, to)` (kalit özgarmagani uçun animatsiya); `dragOffset` yangi joyga nisbatan tuzatiladi (`-= yangiOffset - eskiOffset`), ya'ni element barmoq ostida qoladi.
4. Surilayotgan element `Modifier.graphicsLayer { translationX/Y = dragOffset; scale 1.05 }` va `zIndex(1f)` bilan ustda çiziladi; `animateItem()` uni siltamaydi (`draggingId` uçun çiqarib qöyiladi).
5. Avtomatik aylantiriş: barmoq törning yuqori/pastki 72dp qismiga yaqinlaşsa, `LaunchedEffect` sikli `gridState.scrollBy(...)` qiladi (`DocumentView`dagi matn tanlaş usuli bilan bir xil, `edge = 72.dp`).
6. `onDragEnd/Cancel`: `draggingId = null`. Holat `rememberSaveable` + `Saver` (`ArrayList<Int>`: id va aylantiriş) bilan saqlanadi.

Tanlaş: tanlaş doirasi 48dp; tanlangan sahifa rangli çegara + ✓ belgisi (rangdan tashqari belgi bor). Tanlaş rejimida surişga ruxsat yöq (köp sahifani surib bölmaydi: ular uçun «Çapga / Öngga siljit» tugmalari). Tanlanmalar bir sahifa surilganda saqlanadi.

Miniatyuralar: `PageThumb` Pdfium bilan ~200px enida çizadi (doim oq fon), `LruCache` (çegaralangan, bitmap `recycle` qilinadi), faqat körinib turganlar uçun `LaunchedEffect` (aylantirişda bekor). Pdfium bitta oqimda bölgani uçun tör oçiq paytida hujjat körinişining render'lari kutadi; bu ekran özi töliq ekran.

TalkBack: har sahifa `semantics { contentDescription = "5-sahifa, tanlanmagan"; role = Role.Checkbox; stateDescription }` + `customActions`: «Oldinga siljit», «Orqaga siljit», «Aylantir», «Öçir».

### 4.2 Imzo paneli (`SignaturePad`)

- Töliq ekran dialog (yotiq holatda ham işlaydi): oq maydon (3:1 nisbat, ekran enini egallaydi), pastda «imzo çiziği» (faqat yönaliş, natijaga kirmaydi).
- Çizma: `pointerInput` + `detectDragGestures` → `List<List<NPt>>` (har çiziq alohida, hozirgi `Stroke` modeliga mos). Silliq çiziq uçun `quadraticBezierTo` örtaçalari (hozirgi `drawStroke` `lineTo` işlatadi; imzo uçun yumşoqroq bölishi kerak). Qalinlik bitta, nisbiy (sahifada kattalaştirilsa nisbat saqlanadi).
- Tugmalar: **Tozala**, **Qaytar** (oxirgi çiziq), **Tayyor** (≥1 çiziq bölsa yoqiq). Rang: qora (standart) va kök.
- «Tayyor»: çiziq çegarasi (bounding box) bilan kesilib normallaştiriladi (u, v ∈ 0..1, nisbat saqlanadi); «Saqlab qöyilsin» yoqiq bölsa `filesDir/imzolar/`ga yoziladi. Sahifaga qöyişda ramka şu normallaştirilgan çizmani çizadi.
- Sahifaga qöyiş: `SignatureOverlay` (surib köçir, burçak tutqiçi bilan nisbatni saqlab kattalaştir, sahifadan çiqib ketmaydi). «Qöy» → `c.strokes`ga qöşiladi (3.9).

### 4.3 `CornerPicker`: 4 tutqiç + lupa

- `Box(aspect = rasm nisbati)` içida rasm (`ImageBitmap`, kiçraytirilgan nusxa), ustida `Canvas`: törtburçak çiziği (2dp), tashqarisi 40% qora, tutqiçlar (vizual 24dp, bosiş maydoni 48dp). Burçaklar `NPt` (rasmga nisbatan 0..1).
- Jest: bitta `pointerInput`; `awaitFirstDown`da eng yaqin tutqiç (≤56dp) tanlanadi; surilganda `corner = (pos / size).coerceIn(0..1)`. Tutqiç tanlanmasa, jest e'tiborsiz.
- **Lupa** (surilayotganda): 100dp doira, barmoq ostida emas: barmoqdan ~80dp yuqori-çapga qöyiladi; çetga yaqin bölsa qarama-qarşi tomonga almaşadi. Ichida tutqiç nuqtasi atrofining 3× kattalaştirilgan bölagi (`drawImage(srcOffset, srcSize, dstSize)`, asl nusxadan), markazda nişon (+). Barmoq köterilganda yöqoladi.
- Töğrilik: törtburçak qavariq bölmasa yoki yuzi juda kiçik bölsa, çiziq qizil + xabar, «Tayyor» öçiq.
- TalkBack: har tutqiç `semantics { contentDescription = "Yuqori çap burçak"; customActions = [Yuqoriga, Pastga, Çapga, Öngga] }` (har bosiş rasm enining 1%).
- Perspektiva: çiqiş ölçami = törtburçak yuqori/pastki eni va çap/öng böyining kattasi; `Matrix.setPolyToPoly(src, dst, 4)` bilan çiziladi (OpenCV kerak emas).

### 4.4 Qoraytiriş ustki qatlami (`RedactOverlay`)

- `PageView` Canvas'iga qatlam (hozirgi `crop` çizişi kabi) + `pointerInput(c.tool)`: boş joyda surib yangi törtburçak (`NRect`, minimal ölçam hozirgi 0.03×0.02 kabi); mavjud törtburçakni bosiş: tanlaş (burçak tutqiçlari ≥48dp, ichini surib köçiriş, yuqori öng burçakda «Öçir»).
- Holat: `redactions: SnapshotStateList<Redaction(page, rect)>`, `undo` (bir özgariş = bir qadam).
- Köriniş: yarim şaffof qora + diagonal çiziq; «Töliq qora körinişi» yoqilsa qora. Pinch-zoom işlaydi (koordinatalar nisbiy).
- «Topilganlarni qoraytir»: `c.hits`dan `Redaction`lar tuzadi (`SearchHit.rects`); foydalanuvçi har birini alohida öçira oladi.
- Qöllaş: har belgilangan sahifa ~200 dpi rasmga çiziladi (`renderForClean` ölçami), qora törtburçaklar pikselga yoziladi, sahifa almaştiriladi (`PageClean.replacePages` kabi); qolgan sahifalar özgarmaydi. Keyin tekşiruv (3.11).
- Hozirgi `Tool.Crop` (rasm nusxalaş) ham törtburçak çizadi: Qirqiş, Qoraytiriş va Rasm nusxa bitta `RectOverlay`ni böliştiradi (7.1).

### 4.5 `PageRangeField`: sahifa oraliği maydoni

Grammatika (faqat şu): `N` yoki `N-M`, vergul bilan ajratilgan; probellar e'tiborsiz; `–` va `—` tire sifatida qabul qilinadi. Natija hujjat tartibida, takrorsiz (`7, 1-3` → 1, 2, 3, 7): tartibni özgartirişni «Sahifalar tartibi» bajaradi. Boş qiymat: «tanlanmagan» (xato emas).

- Klaviatura: `KeyboardType.Text`, `ImeAction.Done`; kiritiladigan belgilar `0-9 , - – —` va probelga filtrlanadi (`Number` klaviaturasida ba'zi qurilmalarda vergul va tire yöq).
- Pastdagi qator (`supportingText`) jonli:
  - töğri: «5 sahifa: 1, 2, 3, 7, 9» (6 tadan köp bölsa «…»);
  - tugallanmagan («1-», «3,»): neytral «Davom eting…» (xato emas);
  - xatolar (5.3): «8-5: boşi oxiridan katta», «12: hujjatda 10 sahifa bor», «a: faqat raqam, vergul va tire».
- Xato bölsa `isError`, asbob tugmasi öçiq. Matn `rememberSaveable`, tekşiruv `derivedStateOf`.
- Tez çiplar: «Hammasi» (`1-{N}`), «Joriy sahifa ({n})»; «Rasmdan» (`PageGrid` tanlaş rejimi): tanlanganlar maydonga normallaştirilgan matn bölib yoziladi («1, 2, 3, 7» → «1-3, 7»).
- Sof funksiya, birlik testi (har grammatika holati va xato matni) CI'ga kiradi.

### 4.6 Qöşimça umumiy komponentlar

| Komponent | Vazifasi |
|---|---|
| `ToolScaffold` | yuqori panel, orqaga, `keepScreenOn`, snackbar, pastki yopişqoq tugma |
| `FileSlot` / `FileList` | fayl tanlaş, nom/hajm/sahifalar soni, parolli fayl, surib tartiblaş |
| `OptionRow` | `FilterChip` yoki `SegmentedButton` guruhi, 48dp, yorlig' bilan |
| `PositionPicker` | 3×3 (yoki 2×3) joy tanlagiç, har katak `RadioButton` kabi |
| `ProgressPanel`, `ResultPanel`, `ErrorPanel` | 2.1 |
| `PageThumb` | miniatyura çizişi va keşi (tör, Skaner, natija) |
| `RectOverlay` | törtburçak çizişi, tutqiç, köçiriş (Qirqiş, Qoraytiriş, Rasm nusxa) |

## 5. Matnlar (yangi alifbo: ö ğ ş ç; ilovaning hozirgi yozuvi)

### 5.1 Qoidalar

- Harflar: `o'` → `ö`, `g'` → `ğ`, `sh` → `ş`, `ch` → `ç` (`oç`, `saqlaş`, `öçir`, `siğ`). Tutuq belgisi faqat ot + qöşimçada: `PDF'ga`, `Sinov'da`.
- Tugma: buyruq fe'li (`Birlaştir`, `Siq`, `Böl`, `Qoraytir`); sarlavha: ot (`Birlaştiriş`). Hozirgi `Saqlaş`, `Boşla`, `Bekor`, `Töxtat`, `Ulaş` saqlanadi.
- «yarat-» fe'li yöq: `tuz`, `işlab çiq`, `tayyorla`, `qil`, `yoz`.
- Kalka yöq: «tasdiqlang» örniga «Davom etasizmi?»; «xatolik yuz berdi» örniga aniq sabab.
- Jumla qisqa: birinçisi sabab, ikkinçisi çora.

### 5.2 Asboblar jadvali

| Nom | Qisqa izoh (1 qator) | Asosiy tugma |
|---|---|---|
| Birlaştiriş | Bir necha PDF va rasmni bitta faylga yiğadi | Birlaştir |
| Böliş va ajratiş | Sahifalarni ajratadi yoki faylni bölaklarga böladi | Ajrat / Böl |
| Sahifalar tartibi | Sahifalarni surib tartiblaş, aylantiriş, öçiriş | Tayyor |
| Rasmlardan PDF | Rasmlarni bitta PDF qiladi | Birlaştir |
| PDF'dan rasm | Sahifalarni PNG yoki JPG rasmga aylantiradi | Rasmga aylantir |
| Sahifa raqamlari | Sahifalarga raqam qöyadi | Qöllaş |
| Suv belgisi | Sahifalarga matn yoki rasm belgi qöyadi | Qöllaş |
| Qirqiş | Sahifaning körinadigan qismini kiçraytiradi | Qöllaş |
| Parol | Faylga parol qöyadi yoki parolini olib taşlaydi | Parol qöy / Parolni olib taşla |
| Siqiş | Fayl hajmini kamaytiradi | Siq |
| Imzo | Qöl bilan çizilgan imzoni sahifaga qöyadi | Qöy |
| Matn va eslatma | Sahifaga matn yoki eslatma qöşadi | Tayyor |
| Qoraytiriş | Maxfiy joyni qaytmas qilib qoraytiradi | Qoraytir |
| HTML va jadvaldan PDF | HTML, CSV, XLSX faylni PDF qiladi | PDF qil |
| Skaner | Kamera yoki rasmdan tuzatilgan PDF tayyorlaydi | Tayyor |
| Soliştiriş | Ikki PDF'ning matn farqini körsatadi | Soliştir |
| Tuzatiş | Buzilgan PDF'ni tuzatib körish | Tuzat |

Mavjud, özgarmaydi: «Matnni tani (OCR)» («Skan sahifalardan qidiriladigan matn tayyorlaydi»), «Toza nusxa» («Soya va notekis yoritilişni tekislaydi»).

### 5.3 Xato va xabarlar

| Holat | Matn |
|---|---|
| Umumiy xato | Amal bajarilmadi. Qayta urining. (Batafsil ▸) |
| Fayl oçilmadi | «{nom}» oçilmadi. Fayl buzilgan bölişi mumkin: «Tuzatiş»ni sinang. |
| Fayl parolli | «{nom}» parolli. Parolni kiriting. |
| Parol töğri kelmadi | Parol töğri kelmadi |
| Xotira yetmadi | Xotira yetmadi. Sahifalar sonini kamaytiring yoki aniqlikni pasaytiring. |
| Joy yetmadi | Telefonda joy yetmadi. Keraksiz fayllarni öçirib, qayta urining. |
| Töxtatildi (qismi tayyor) | Töxtatildi: {n} / {m} tayyor |
| Töxtatildi (hiç narsa) | Töxtatildi: hiç narsa özgarmadi |
| Saqlandi | Saqlandi |
| Saqlab bölmadi | Saqlab bölmadi. Boşqa joyga saqlab körin. |
| Birlaştiriş: kam fayl | Kamida 2 ta fayl kerak |
| Birlaştiriş: parol | «{nom}»: parol kerak |
| Oraliq: boş | Sahifa oraliğini kiriting. Masalan: 1-3, 7 |
| Oraliq: boşi > oxiri | «8-5»: boşi oxiridan katta |
| Oraliq: yöq sahifa | «12»: hujjatda 10 sahifa bor |
| Oraliq: belgi | «a»: faqat raqam, vergul va tire |
| Har N: katta | Bitta fayl bölib qoladi: N ni kiçikroq qiling |
| Parol: bir xil emas | Parollar bir xil emas |
| Parol: boş | Parol boş bölmasin |
| Parol: yöq | Bu faylda parol yöq |
| Parol: tasdiq | Tasdiq belgisi qöyilmaguncha parol qöyib bölmaydi |
| Siqiş: kiçraymadi | Fayl allaqaçon ixçam: kiçraymadi |
| Siqiş: rasm yöq | Faylda siqiladigan rasm yöq |
| Qirqiş: kiçik soha | Soha juda kiçik |
| Belgi: boş | Matn kiriting yoki rasm tanlang |
| Belgi: rasm | Rasm oçilmadi. Boşqa rasm tanlang. |
| Imzo: boş | Imzo çizing |
| Qoraytiriş: boş | Qoraytiriladigan joyni belgilang |
| Qoraytiriş: tayyor | {n} sahifa qoraytirildi. Matn qatlami tekşirildi: bu sahifalarda matn qolmadi. |
| Qoraytiriş: tekşiruv | Tekşiruv muvaffaqiyatsiz: faylni ulaşmang. |
| Skaner: burçak | Burçaklar tartibi notöğri |
| Skaner: rasm | «{nom}» oçilmadi. Boşqa rasm tanlang. |
| Soliştiriş: matn yöq | Bu faylda matn yöq. Avval OCR qiling. |
| Soliştiriş: farq yöq | Matnda farq topilmadi |
| Tuzatiş: bölmadi | Fayl butunlay buzilgan: tuzatib bölmadi |
| Tuzatiş: natija | {n} sahifa qaytarildi. Natijani köz bilan tekşiring. |
| Jadval: katta | Jadval juda katta: bir qismi qöşildi |
| Qöllanmaydigan tur | Bu fayl turi qöllab-quvvatlanmaydi |

`{…}` kodda qiymat bilan almaştiriladi; «8-5», «12», «a» — misol, kodda foydalanuvçi yozgani qöyiladi.

### 5.4 Mavjud matnlardagi imlo tuzatişlari

| Hozir | Bölsin |
|---|---|
| `To'xtatildi` | `Töxtatildi` |
| `so'z`, `ta so'z tanildi` | `söz`, `ta söz tanildi` |
| `Qö'lyozma` | `Qölyozma` |
| `qö'şiş`, `qö'yiş` | `qöşiş`, `qöyiş` |
| `bo'yiça`, `yö'li`, `o'zgarişlar`, `o'lçam` | `böyiça`, `yöli`, `özgarişlar`, `ölçam` |
| `ishonçsiz` | `işonçsiz` |
| `Qaranğı rejim` / `qoronği rejim` | `Qoronği rejim` (README bilan bir xil) |
| `Ortga` (qaytar) | `Qaytar` |
| `Ulaş` va `Ulaşiş` | tugma `Ulaş`, ot `Ulaşiş` (hozirgidek) |

Bu bitta imlo ötişi bölib bajariladi: kod va README'dagi barcha körinadigan matn qayta öqib çiqiladi (`muharrir` agenti bilan).

## 6. Foydalaniş qulayligi

### 6.1 48dp
- Har bosiladigan element uçun bosiş maydoni ≥48dp (vizual kiçik bölsa ham): `Modifier.minimumInteractiveComponentSize()` yoki 48dp `Box`. Qöl bilan çizilgan (`clickable Box`, `pointerInput`) elementlarni özimiz tekşiramiz. Tuzatiladi: qalam rangi (26dp çip + 48dp maydon), oçilganlardagi «×» (36 → 48dp), `PageIndicator`.
- Elementlar orasida ≥8dp. Tutqiçlar (burçak, qoraytiriş, imzo ramkasi) vizual kiçik, ushlaş maydoni 48dp.

### 6.2 TalkBack
- Har ikonka tugmasida `contentDescription` (özbekça, buyruq: «Qidiriş», «Ulaşiş»…).
- Sahifa miniatyuralari, çiplar, tanlaş: `semantics { stateDescription / role }`; tanlangan holat matn bilan aytiladi.
- Surişga muqobil amallar: `customActions` («Oldinga siljit», «Orqaga siljit», «Yuqoriga», «Pastga»): tör, fayl röyxati va burçak tutqiçlari uçun.
- Progress: `liveRegion = Polite`; har sahifada emas, taxminan har 10% da va «Tayyor»da e'lon qilinadi. Natija va xato snackbar'i ham e'lon qilinadi.
- Sahifa rasmi (`PageView`): `contentDescription = "5-sahifa, 12 dan"`.
- Çizma asboblari (Imzo, Qoraytiriş çizişi, Skaner burçaklari) tabiatan körişga tayanadi. Muqobil: Qoraytiriş uçun «Topilganlarni qoraytir» (matn qidirişi); Skaner burçaklari uçun tutqiçning siljit amallari; Imzo uçun muqobil yöq (bu çegara README'ga yoziladi).
- Rangga yolğiz tayanmaslik: xato = ikonka + matn, tanlangan = belgi, soliştiriş = `+` / `−`.

### 6.3 Orqaga tugmasi

Mavjud zanjir (`BackHandler`) saqlanadi va uzaytiriladi:
- **F1 ekran:** jarayon ketayotganda «Amal ketyapti. Töxtatib çiqilsinmi?» [Davom et] [Töxtat va çiq]; natija saqlanmagan bölsa `showResultExit` (2.2); sozlamada jim çiqadi (fayllar tanlangan bölsa ham: qayta tanlaş oson, dialog bilan bezovta qilmaymiz).
- **F2 rejim:** 1) tanlanma / tanlangan törtburçak / imzo ramkasi bekor; 2) panel yopiladi (sozlamalar özgarmaydi); 3) rejim `Select`ga; 4) hujjat yopiş (`requestClose`).
- **Sahifalar tartibi:** özgariş bölsa «Qöllaş / Bekor / Qöllamay çiq».
- **Qoraytiriş:** belgilangan joylar bölsa «Belgilar yöqoladi. Çiqasizmi?» (ikki tugma).

### 6.4 Ekran, uzoq amallar, katta fayl
- `KeepScreenOn` composable (`DisposableEffect` + `view.keepScreenOn`, `PresentScreen`dagi usul): `ProgressPanel` körinib turganda va OCR / «Toza nusxa» ketayotganda yoqiladi, tugasa öçiriladi.
- Uzoq ishlar `viewModelScope`da (hozirgidek). Ilova uzoq fonda qolsa, Android jarayonni töxtatişi mumkin. 1-reliz: README'dagi «jarayonda ilovani yopmang» + `keepScreenOn`; keyinroq uzun ishlar uçun foreground xizmat köriladi (bildirişnoma va ruxsat kerak böladi).
- Xotira: sahifalar ketma-ket çiziladi (bir vaqtda 1–2 bitmap), `recycle`; `OutOfMemoryError` 5.3'dagi xabarga aylanadi (hozirgi `Throwable` ushlaş saqlanadi).
- Saqlaşdan oldin joy yetmasa «Joy yetmadi».
- `busy` paytida «Asboblar…», «Ulaşiş» va ikkinçi asbob boşlaş öçiq (bir vaqtda bitta jarayon: Pdfium bitta oqimda).

### 6.5 Qoronği rejim va holat saqlaş
- Ranglar `MaterialTheme.colorScheme`dan (hozirgi dinamik sxema). Qöl bilan `Color(...)` faqat sahifa, miniatyura, imzo maydoni (doim oq fon, hozirgi `PageView` kabi) va çizma ranglari uçun.
- Ustki qatlamlar (xira, belgi, qoraytiriş çiziği) ikkala rejimda körinişi tekşiriladi.
- Ekran aylanişi: oddiy sozlamalar `rememberSaveable`; fayllar va tartib röyxatlari `PdfController`da. **Parol hamma yerda faqat xotirada** (ViewModel maydon, ish tugagach tozalanadi): `rememberSaveable` parolni `Bundle`ga yozadi, hozirgi `PasswordDialog`da şu holat bor. Qayta işlanadi: ekran aylansa yozilgan parol yöqolmaydi, lekin Bundle'ga tuşmaydi.
- Jarayon öldirilsa (xotira yetmaganda) sozlamalar yöqolişi mumkin; yarim qolgan natija keşda saqlanmaydi. Ilova qayta oçilganda jim boş Home ekran.

## 7. Tanqidiy körib çiqiş

### 7.1 Birlaştirilgan asboblar (ekran soni kamayadi)

| Birlaştiriladi | Qaror |
|---|---|
| Birlaştiriş + Rasmlardan PDF | Bitta ekran, röyxatda PDF va rasm aralaş. «Rasmlardan PDF»: alohida plita, lekin şu ekranni oçadi (avval rasm tanlaş). Rasm sozlamalari faqat rasm bölsa körinadi |
| Böliş + Ajratiş | Bitta ekran, ikki rejim (3.2) |
| Sahifa raqamlari + Suv belgisi | Bitta panel, ikki yorliq: umumiy joy, oraliq, jonli qatlam |
| Parol qöyiş + olib taşlaş | Bitta ekran, ikki yorliq |
| Qirqiş + Qoraytiriş + Rasm nusxa | **Bitta `RectOverlay` komponenti**, lekin **alohida asboblar**: Qirqiş körinişni kiçraytiradi (ma'lumot qoladi), Qoraytiriş ma'lumotni öçiradi. Bitta tugma ostida birlaştirilsa, foydalanuvçi «Qirqiş xavfsiz» deb adaşadi |
| Sahifalar tartibi + «Sahifani aylantir / öçir» | Tör köp sahifa uçun, menyudagi ikki band bitta sahifa uçun tezkor yöl: ikkalasi qoladi, «Hujjat asboblari»da bir guruhda |
| Imzo + Matn | Ikki alohida çip; umumiy qismi: surib köçiriş, tutqiç, `undo` |

### 7.2 Foydalanuvçini adaştirişi mumkin bölgan joylar

1. **Qoraytiriş:** eng xavfli. Foydalanuvçi qalam bilan qora çizsa yoki Qirqiş qilsa, «maxfiy yöqoldi» deb öylaydi. Çora: 3.11 (matn, majburiy tasdiq, haqiqiy tekşiruv), Qalam va Qirqiş panellarida maslahat, asl fayl özgarmasligi haqida aniq qator.
2. **Parol qöyiş:** unutsa tiklaş yöq. Çora: yopilmaydigan ogohlantiriş kartasi, majburiy tasdiq katakçasi, ikki marta kiritiş.
3. **Parolni olib taşlaş:** «parolni buzadi» deb tuşunilişi mumkin. Çora: yorliq nomi «Parolni olib taşlaş», izohda «Parolni topib bermaydi».
4. **Siqiş:** hajm kiçraymasligi mumkin, sifat tuşadi. Çora: natija taxmini körsatilmaydi (aldamaymiz), aniq natija körsatiladi, kiçraymasa asosiy tugma özgaradi, asl fayl almaştirilmaydi.
5. **Qirqiş:** sahifa kiçrayadi, ma'lumot faylda qoladi. Çora: panelda doimiy qator.
6. **Suv belgisi, Imzo, Matn:** saqlangandan keyin öçirib bölmaydi (hozirgi çizma kabi). Çora: panelda qisqa qator + saqlaşdan oldin «Qaytar».
7. **Imzo:** raqamli imzo emas. Çora: birinçi oçilişda bir qator.
8. **Soliştiriş:** faqat matn. Çora: doimiy qator, matnsiz fayl uçun «OCR qiling».
9. **Tuzatiş:** kafolat yöq. Çora: «Natija kafolatlanmaydi», faqat qaytarilgan sahifalar soni aytiladi.
10. **Natijada «Oç»:** natija vaqtinçalik. Çora: oçilgan hujjat doim `dirty = true`, yopişda `showExit` söraydi.

### 7.3 Birinçi relizda qoldirib ketiş mumkin

Birinçi relizga tavsiya (kam xavf, aniq foyda): **Birlaştiriş (rasm bilan), Böliş va ajratiş, Sahifalar tartibi, PDF'dan rasm, Sahifa raqamlari** + 0-qadam tayyorgarlik (8).

Keyinga qoldirsa böladi:
- **Qoraytiriş:** yarim tayyor qoraytiriş qoraytirişning yöqligidan xavfliroq. Tekşiruv va dialog tayyor bölmaguncha çiqarilmasin.
- **HTML → PDF:** HTML körsatuvçi kerak (katta qism, internetsiz çegaralar). Jadvaldan PDF'ni oldinroq, HTML'ni keyin.
- **Soliştiriş, Tuzatiş:** nisbatan kam kerak; Tuzatiş arzon (PdfBox), lekin natijasi noaniq.
- **Skaner:** avtomatik burçak aniqlaş, ichki kamera (CameraX), köp sahifa tartibini surişi. 1-versiyada: qöl bilan burçak, tizim kamerasi, galereya.
- **Suv belgisi:** «Rasm» turi (1-versiyada faqat matn); 9 joy örniga markaz + 4 burçak.
- **PDF'dan rasm:** JPG «Sifat» surgiçi (bitta yaxşi standart yetarli).
- **Sahifa raqamlari:** format 4 emas, 2 ta (`1`, `1 / N`).
- **Sahifalar tartibi:** sahifani katta körişi, köp sahifani birdaniga surişi (tanlanganlar uçun faqat «Çapga / Öngga» tugmalari).
- **Imzo:** bir necha saqlangan imzo (1-versiyada bitta).
- **Foreground xizmat** va yagona ikonka töplami (`cc\dizayn\ikonkalar` hali ilovaga qöyilmagan).

Qoldirib bölmaydigan asos: `ToolScaffold`, natija / xato / progress paneli, ekran aylanişi holati, 48dp, TalkBack asosi, menyu guruhlaş, imlo tuzatişi.

## 8. Ish tartibi (quriş ketma-ketligi)

**0-qadam. Tayyorgarlik (yangi asbobsiz):** imlo ötişi (5.4); menyu guruhlaş (1.3); 48dp va TalkBack tuzatişlari (6.1, 6.2); `KeepScreenOn` (6.4); xom `e.message` örniga xabarlar (5.3); parolni ViewModel'ga köçiriş (6.5); «Rasm» çipi → «Rasm nusxa», «Ortga» → «Qaytar». Bu qadam Zargar topilmalarini yöq qiladi va yangi ekranlar yangi andozadan boşlanadi.

**1-qadam. Asos (körinadigan yangi asbobsiz):**
1. `ToolId` + `PdfController.activeTool`, `ToolHost`, `BackHandler` tartibi.
2. `ToolScaffold` + `ProgressPanel` / `ResultPanel` / `ErrorPanel` + `showResultExit`.
3. Saqlaş va ulaşiş yordamchilari: `CreateDocument`, papka (`OpenDocumentTree`), `MediaStore` galereya, `FileProvider` ulaşiş.
4. `FileSlot` / `FileList` (parolli fayl bilan), `PageThumb` + keş.
5. `ToolsScreen`, Home'dagi «Asboblar» tugmasi, hujjat menyusidagi «Asboblar…» varaği (hozircha mavjud OCR / Toza nusxa / Sahifani aylantir / öçir bilan).
6. Hujjat uçun bir poğonali «Qaytar» (`work.prev`).

**2-qadam. 1-bosqich asboblari** (har biri avvalgisining komponentini qayta işlatadi):
1. Birlaştiriş (+ Rasmlardan PDF): shablon va `FileList` surişini sinaydi.
2. `PageRangeField` (+ birlik testi) → Böliş va ajratiş.
3. `PageGrid` → Sahifalar tartibi → `PageRangeField`ning «Rasmdan» tugmasi.
4. PDF'dan rasm (`PageRangeField`, `MediaStore`).
5. `PositionPicker` + jonli ustki qatlam → Sahifa raqamlari + Suv belgisi.
6. `RectOverlay` → Qirqiş.

**3-qadam. 2-bosqich:** Parol; Siqiş (hajm taqqoslaş); Matn va eslatma; `SignaturePad` + Imzo; Qoraytiriş (`RectOverlay` + qidiriş + tekşiruv); jadvaldan PDF (HTML oxirida).

**4-qadam. 3-bosqich:** `CornerPicker` + Skaner (kamera, galereya, toza nusxa, PDF); Soliştiriş; Tuzatiş (+ «Faylni oçib bölmadi» snackbar'idagi tugma).

Har qadamdan keyin: CI testlari (sof funksiyalar: oraliq, sahifa tartibi, joylaşuv hisobi, farq algoritmi), qurilmada qöl bilan tekşiruv; telefonda sinalmagan asboblar RELEASE_NOTES'da «sinalmagan» deb belgilanadi (hozirgi tartib).
