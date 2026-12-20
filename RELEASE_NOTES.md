# PDF Körgiç: versiyalar tarixi

## v0.2.81 (pre-release, 2026-12-20)

APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.81). CI testlari ötgan; telefonda hali sinalmagan.

- **OCR:** yozuv tanlanadi: eski lotin, kirill yoki yangi alifbo (ö ğ ş ç, ozarbayjon tili modeli bilan; o'zbekça matnda aniqligi o'lçanmagan). Tanilgan matnni ulaşişda yangi alifboga ögiriş mumkin.
- **Parol:** AES-256 tanlovi qö'şildi (standart AES-128).
- **Qoraytiriş:** forma maydonlari (/CO bilan), mundarija, fayl xossalari, nomli manzillar va tuzilma daraxti ham tozalanadi, natija tekşiriladi. Biriktirilgan fayllar tozalanmaydi: ilova bu haqda ogohlantiradi.

## v0.2.73 (pre-release, 2026-12-19)

APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.73). CI testlari ötgan; muallifning telefonida sinalgan, boşqa telefonlarda sinalmagan. v0.2.46'dan keyingi özgarişlar:

- **Asboblar** bölimi, 17 ta asbob: birlaştiriş, böliş va ajratiş, sahifalar tartibi, qirqiş; rasmlardan PDF, PDF'dan rasm, skaner; sahifa raqamlari, suv belgisi, imzo, matn va eslatma, qoraytiriş; siqiş, parol, HTML va jadvaldan PDF, soliştiriş, tuzatiş.
- **Kamera:** ilova içida (CameraX), hujjat burçaklarini avtomatik topiş. Activity qayta tuzilganda yoki jarayon qayta boşlanganda surat yöqolmaydi.
- **Körinişi:** yagona ikonka tizimi, kunduz va tun ranglari, qulash xatosi oynasi.
- Yangi ruxsat: kamera (faqat skaner uçun).

## v0.2.46 (pre-release, 2026-12-16)

APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.46). CI testlari ötgan; telefonda hali sinalmagan.

- **Markdown (.md)** fayllar endi bezakli oçiladi: sarlavha, qalin va qiya yozuv, röyxat va katakçalar, jadval, iqtibos, kod bölagi, bosiladigan havolalar. Rasmlar körsatilmaydi (örnida nomi turadi).

## v0.2.44 (pre-release, 2026-12-16)

APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.44). CI testlari ötgan; bu versiyadagi yangiliklar telefonda hali keng sinalmagan.

- **Ulaşiş tugmasi** (yuqori panelda): PDF faylning özini yoki tanlangan sahifalar matnini boşqa ilovaga yuboradi. Juda uzun matn .txt fayl bölib ketadi.
- **Jadval fayllari:** CSV, TSV, XLSX va ODS faqat öqiş uçun oçiladi: ikki tomonga suriş, birinçi qator tepada, varaqlar, qidiriş, katakni nusxalaş. Çegara: varaqda 20 000 qator va 256 ustun.
- **Matn fayllari** (TXT, MD, LOG, JSON, kod) PDF sahifalariga aylantirib oçiladi (600 KB gaça).
- Eski `.xls`, `.doc`, hamda DOCX va PPTX oçilmaydi: ilova buni xabar bilan aytadi.

## v0.2.40 (pre-release, 2026-12-07)

v0.2.37'dan keyingi özgarişlar. Ilova endi **uç APK** bölib çiqadi: `arm64-v8a`, `armeabi-v7a`, `universal` (qaysini olişni bilmasangiz, universal). APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.40).

### Hajm

| APK | Hajm | Kimga |
|---|---|---|
| `arm64-v8a` | 25,0 MB | 2017-yildan keyingi telefonlarning köpçiligi |
| `armeabi-v7a` | 21,2 MB | eski 32-bitli telefonlar |
| `universal` | 34,0 MB | bilmasangiz, şuni oling |

Oldingi bitta APK 45,4 MB edi. Kiçrayişga sabab: har telefon uçun faqat özining native kutubxonalari, **R8** (işlatilmagan kodni olib taşlaş: kod qismi 9,7 → 2,6 MB) va PdfBox içidagi işlatilmaydigan BouncyCastle jadvallarini olib taşlaş. Sertifikat v0.1.9 va v0.2.37 bilan bir xil, yangilaş eski versiya ustiga örnatiladi. `versionCode` = yiğiş raqami × 10 + ABI; şuning uçun universal'dan arm64'ga (yoki aksinça) almaştirişda Android «eski versiya» deyişi mumkin: öçirib qayta örnating.

### Yaxşilandi

- **«Orqaga» va menyudagi «Yopiş» bir xil işlaydi.** Saqlanmagan özgarişlar bölsa, ikkalasi ham «Saqlaş / Bekor / Saqlamay yop» deb söraydi. «Saqlaş» bosilsa, nusxa saqlanib, hujjat yopiladi (oldin oçiq qolardi). OCR yoki tozalaş ketayotganda yopib bölmaydi.
- **«Toza nusxa»ni töxtatiş mumkin** («Töxtat» tugmasi OCR'dagidek). Tayyor bölgan sahifalar saqlanadi.
- **Parol:** yozilganda yaşirin (tugma bilan körsatiladi); notöğri parolda dialog yopilmaydi, yozilgan parol qoladi va xato körsatiladi.
- **Ekran aylanganda** dialoglar, qidiriş matni, OCR tillari va parol yöqolmaydi.
- **Kiçraytiriş:** masştab 25% gaça (oldin 100% dan kam bölmasdi), sahifalar örtada turadi. Yangi menyu bandi «Butun sahifa (ekranga siğdir)»: gorizontal telefonda butun sahifani körsatadi.

### Tekşirilgani va tekşirilmagani

- CI: testlar va uç APK yiğiş ötdi; sertifikat va ABI tarkibi (x86 yöq) avtomatik tekşirildi.
- R8 faqat release'da işlaydi, şuning uçun uning töğriligi telefonda tekşiriladi (PDF oçiş, parolli fayl, OCR, saqlaş). Muallifning telefonida keng sinalmagan: xato topsangiz, Issues'ga yozing.
- Zargarning (UX tekşiruvi) qolgan topilmalari (menyu guruhlaş, tugma ölçamlari, TalkBack, imlo bir xilligi va boşqalar) bu versiyada tuzatilmagan.

## v0.2.37 (pre-release, 2026-12-07)

Ilova versiyasi yiğiş raqami bilan belgilanadi (`0.2.<yiğiş>`). Quyidagilar v0.1.9'dan keyin qöşilgan. APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.37).

### Yangi

- **OCR (offlayn, Tesseract).** Skanerlangan PDF yoki JPG/PNG: menyudan «Matnni tani». Til: özbek (lotin, kirill), rus, ingliz. Tanilgan matn PDF'ga körinmas qatlam bölib yoziladi: sahifa körinişi özgarmaydi, matn tanlanadi, nusxalanadi, qidiriladi. Natija xabarida sözlar soni, taşlangan işonçsiz sözlar va tanlangan tillar körinadi.
- **JPG/PNG oçiş.** Rasm bir sahifali PDF qilinib oçiladi (150 dpi deb olinadi); EXIF aylantirişi hisobga olinadi.
- **Toza körinişi** (menyu): sahifa kulrang yoki qora-oq körsatiladi, soya va notekis yoritiliş tekislanadi. Fayl özgarmaydi.
- **Toza nusxa** (menyu, tajribaviy): matnsiz (skan, surat) sahifalarni tozalab, ~200 dpi rasm bölib faylga yozadi (kulrang yoki qora-oq; joriy sahifa yoki hammasi). Tavsiya tartibi: avval Toza nusxa, keyin OCR.
- **Taqdimot (ijro etiş).** Töliq ekran, hajm tugmalari va klikker bilan almaştiriş.
- **Oçilganlar tarixi.** Ilova boş bölganda avval oçilgan fayllar plita (miniatyura) bölib körinadi.
- **Matn tanlaş tutqiçlari.** Tanlanma ikkala uçida tutqiç: surib keyingi/oldingi sözlarni qöşiş.
- **Sahifalar aro matn tanlaş.** Tanlanma sahifadan sahifaga davom etadi; sahifa raqami va sarlavha ham nusxaga tuşadi.
- **Apostrofga befarq qidiriş.** o' va g' dagi ' ʻ ʼ ‘ ’ turlari farqlanmaydi.

### Yaxşilandi

- Nusxadagi qator ötişlari: kamida probel; Enter faqat haqiqiy qator/abzas oxirida. Katta harf yoki belgi bilan boşlanadigan qatorlar (fayl yöli, röyxat) alohida qatorda qoladi.
- OCR qatlami: sözlar geometriya böyiça qatorlarga ajratiladi; qiyşiq suratda har söz özining qatorida çiqadi.
- OCR: OCR bölgan qator bölaklari (soya çegarasida) bir qatorga qayta yiğiladi; ikki ustunli jadval ajralib qoladi. OCR qöygan soxta probellar (juda kiçik oraliq) olib taşlanadi; 1–2 belgili şovqin sözlarga yuqoriroq işonç talab qilinadi.
- Masştablangan sahifada matn tanlaş (oldin faqat rasm tanlanardi).
- «Orqaga» (çiqiş) tugmasi: hujjat oçiq bölsa, ilovadan çiqmaydi. Avval tanlanma/qidiriş/vosita yopiladi, keyin hujjat yopilib oçilganlar röyxatiga qaytiladi (saqlanmagan özgarişlar bölsa, «Saqlaş / Bekor / Saqlamay yop» söraladi; OCR va tozalaş ketayotganda kutişni söraydi). Röyxatda «orqaga» ilovadan çiqadi.

### Olib taşlandi

- «Kuçli soya» OCR rejimi (qora-oq çegara): sinovlarda har doim yomonlaştirdi.

### Hali yöq / çegaralar

- OCR yengil Tesseract modellari bilan işlaydi (`tessdata_fast`). Yaxşi yoritilgan bosma matnda deyarli mukammal; soyali yoki xira suratda quyi-çap qatorlar buzilişi mumkin. Qisqa sözlarda kirill-lotin adaşuvi uçraydi (masalan, `Нет` → `Het`).
- Toza nusxa: faqat matnsiz sahifalarga; sahifadagi havola va çizmalar yöqoladi; qaytarib bölmaydi (asl fayl özgarmaydi, «Saqlaş» yangi nusxa yozadi). Rasm va diagramma qora-oq rejimda buzilişi, soyali joyda esa suratdagi katta qora joylar oqarişi mumkin.
- Qurilmada faqat muallifning sinovlari bölgan: OCR natijalari, tanlaş va tutqiçlar tasdiqlangan; taqdimot rejimi va oçilganlar plitalari keng sinalmagan.
- APK ~45 MB (Tesseract va til modellari). ABI böyiça APK va R8 v0.2.40'da qilindi; ixtiyoriy til modellari hali yöq.

## v0.1.9 (pre-release)

Birinçi oçiq versiya: PDF oçiş (parolli ham), matn va rasm nusxalaş, havolalar, qidiriş, mundarija, belgi va qalam bilan çizma, sahifani aylantiriş/öçiriş, saqlaş (yangi nusxa), qoronği rejim.
