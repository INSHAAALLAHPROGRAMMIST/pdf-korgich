# PDF Körgiç: versiyalar tarixi

## v0.2.46 (pre-release, 2026-12-16)

APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.46). CI testlari ötgan; telefonda hali sinalmagan.

- **Markdown (.md)** fayllar endi bezakli oçiladi: sarlavha, qalin va qiya yozuv, röyxat va katakçalar, jadval, iqtibos, kod bö'lagi, bosiladigan havolalar. Rasmlar körsatilmaydi (ö'rnida nomi turadi).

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
| `arm64-v8a` | 25,0 MB | 2017-yildan keyingi telefonlarning ko'pçiligi |
| `armeabi-v7a` | 21,2 MB | eski 32-bitli telefonlar |
| `universal` | 34,0 MB | bilmasangiz, şuni oling |

Oldingi bitta APK 45,4 MB edi. Kiçrayişga sabab: har telefon uçun faqat özining native kutubxonalari, **R8** (ishlatilmagan kodni olib taşlaş: kod qismi 9,7 → 2,6 MB) va PdfBox ichidagi ishlatilmaydigan BouncyCastle jadvallarini olib taşlaş. Sertifikat v0.1.9 va v0.2.37 bilan bir xil, yangilaş eski versiya ustiga o'rnatiladi. `versionCode` = yiğiş raqami × 10 + ABI; şuning uçun universal'dan arm64'ga (yoki aksincha) almaştirişda Android «eski versiya» deyişi mumkin: o'çirib qayta o'rnating.

### Yaxşilandi

- **«Orqaga» va menyudagi «Yopiş» bir xil işlaydi.** Saqlanmagan özgarişlar bölsa, ikkalasi ham «Saqlaş / Bekor / Saqlamay yop» deb so'raydi. «Saqlaş» bosilsa, nusxa saqlanib, hujjat yopiladi (oldin oçiq qolardi). OCR yoki tozalaş ketayotganda yopib bölmaydi.
- **«Toza nusxa»ni töxtatiş mumkin** («Töxtat» tugmasi OCR'dagidek). Tayyor bölgan sahifalar saqlanadi.
- **Parol:** yozilganda yashirin (tugma bilan körsatiladi); noto'ğri parolda dialog yopilmaydi, yozilgan parol qoladi va xato körsatiladi.
- **Ekran aylanganda** dialoglar, qidiriş matni, OCR tillari va parol yöqolmaydi.
- **Kiçraytiriş:** masştab 25% gaça (oldin 100% dan kam bölmasdi), sahifalar o'rtada turadi. Yangi menyu bandi «Butun sahifa (ekranga siğdir)»: gorizontal telefonda butun sahifani körsatadi.

### Tekşirilgani va tekşirilmagani

- CI: testlar va uç APK yiğiş o'tdi; sertifikat va ABI tarkibi (x86 yö'q) avtomatik tekşirildi.
- R8 faqat release'da işlaydi, şuning uçun uning to'ğriligi telefonda tekşiriladi (PDF oçiş, parolli fayl, OCR, saqlaş). Muallifning telefonida keng sinalmagan: xato topsangiz, Issues'ga yozing.
- Zargarning (UX tekşiruvi) qolgan topilmalari (menyu guruhlaş, tugma ölçamlari, TalkBack, imlo bir xilligi va boşqalar) bu versiyada tuzatilmagan.

## v0.2.37 (pre-release, 2026-12-07)

Ilova versiyasi yiğiş raqami bilan belgilanadi (`0.2.<yiğiş>`). Quyidagilar v0.1.9'dan keyin qö'şilgan. APK: [release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases/tag/v0.2.37).

### Yangi

- **OCR (offlayn, Tesseract).** Skanerlangan PDF yoki JPG/PNG: menyudan «Matnni tani». Til: o'zbek (lotin, kirill), rus, ingliz. Tanilgan matn PDF'ga körinmas qatlam bölib yoziladi: sahifa körinişi özgarmaydi, matn tanlanadi, nusxalanadi, qidiriladi. Natija xabarida so'zlar soni, tashlangan ishonçsiz so'zlar va tanlangan tillar körinadi.
- **JPG/PNG oçiş.** Rasm bir sahifali PDF qilinib oçiladi (150 dpi deb olinadi); EXIF aylantirişi hisobga olinadi.
- **Toza körinişi** (menyu): sahifa kulrang yoki qora-oq körsatiladi, soya va notekis yoritiliş tekislanadi. Fayl özgarmaydi.
- **Toza nusxa** (menyu, tajribaviy): matnsiz (skan, surat) sahifalarni tozalab, ~200 dpi rasm bölib faylga yozadi (kulrang yoki qora-oq; joriy sahifa yoki hammasi). Tavsiya tartibi: avval Toza nusxa, keyin OCR.
- **Taqdimot (ijro etiş).** To'liq ekran, hajm tugmalari va klikker bilan almaştiriş.
- **Oçilganlar tarixi.** Ilova boş bölganda avval oçilgan fayllar plita (miniatyura) bölib körinadi.
- **Matn tanlaş tutqiçlari.** Tanlanma ikkala uçida tutqiç: sürib keyingi/oldingi so'zlarni qö'şiş.
- **Sahifalar aro matn tanlaş.** Tanlanma sahifadan sahifaga davom etadi; sahifa raqami va sarlavha ham nusxaga tuşadi.
- **Apostrofga befarq qidiriş.** o' va g' dagi ' ʻ ʼ ‘ ’ turlari farqlanmaydi.

### Yaxşilandi

- Nusxadagi qator o'tişlari: kamida probel; Enter faqat haqiqiy qator/abzas oxirida. Katta harf yoki belgi bilan boşlanadigan qatorlar (fayl yo'li, ro'yxat) alohida qatorda qoladi.
- OCR qatlami: so'zlar geometriya bo'yiça qatorlarga ajratiladi; qiyşiq suratda har so'z özining qatorida çiqadi.
- OCR: OCR bö'lgan qator bö'laklari (soya çegarasida) bir qatorga qayta yig'iladi; ikki ustunli jadval ajralib qoladi. OCR qö'ygan soxta probellar (juda kiçik oraliq) olib taşlanadi; 1–2 belgili shovqin so'zlarga yuqoriroq ishonç talab qilinadi.
- Masştablangan sahifada matn tanlaş (oldin faqat rasm tanlanardi).
- «Orqaga» (çiqiş) tugmasi: hujjat oçiq bölsa, ilovadan çiqmaydi. Avval tanlanma/qidiriş/vosita yopiladi, keyin hujjat yopilib oçilganlar röyxatiga qaytiladi (saqlanmagan özgarişlar bölsa, «Saqlaş / Bekor / Saqlamay yop» so'raladi; OCR va tozalaş ketayotganda kutişni so'raydi). Röyxatda «orqaga» ilovadan çiqadi.

### Olib taşlandi

- «Kuçli soya» OCR rejimi (qora-oq çegara): sinovlarda har doim yomonlaştirdi.

### Hali yö'q / çegaralar

- OCR yengil Tesseract modellari bilan işlaydi (`tessdata_fast`). Yaxşi yoritilgan bosma matnda deyarli mukammal; soyali yoki xira suratda quyi-çap qatorlar buzilişi mumkin. Qisqa so'zlarda kirill-lotin adaşuvi uçraydi (masalan, `Нет` → `Het`).
- Toza nusxa: faqat matnsiz sahifalarga; sahifadagi havola va çizmalar yö'qoladi; qaytarib bölmaydi (asl fayl özgarmaydi, «Saqlaş» yangi nusxa yozadi). Rasm va diagramma qora-oq rejimda buzilişi, soyali joyda esa suratdagi katta qora joylar oqarişi mumkin.
- Qurilmada faqat muallifning sinovlari bölgan: OCR natijalari, tanlaş va tutqiçlar tasdiqlangan; taqdimot rejimi va oçilganlar plitalari keng sinalmagan.
- APK ~45 MB (Tesseract va til modellari). ABI bo'yiça APK va R8 v0.2.40'da qilindi; ixtiyoriy til modellari hali yö'q.

## v0.1.9 (pre-release)

Birinçi ochiq versiya: PDF oçiş (parolli ham), matn va rasm nusxalaş, havolalar, qidiriş, mundarija, belgi va qalam bilan çizma, sahifani aylantiriş/öçiriş, saqlaş (yangi nusxa), qaranğı rejim.
