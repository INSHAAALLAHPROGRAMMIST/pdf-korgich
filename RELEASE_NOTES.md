# PDF Körgiç: versiyalar tarixi

## Keyingi versiya (yiğilmagan, sinovni kutmoqda)

- **Uç APK:** arm64-v8a, armeabi-v7a va universal. Faqat özingizning telefoningiz uçun APK ~9–13 MB kiçik bölişi kerak (taxmin, ölçanmagan).
- **R8 (kod kiçraytiriş)** va PdfBox ichidagi keraksiz BouncyCastle jadvallarini olib taşlaş. Ishlatilmagan kod olib taşlanadi; PDF oçiş, parolli fayl, OCR va saqlaş telefonda sinalmaguncha tasdiqlanmagan.
- **«Orqaga» va «Yopiş» bir xil işlaydi.** Saqlanmagan özgarişlar bölsa, ikkalasi ham «Saqlaş / Bekor / Saqlamay yop» deb so'raydi. «Saqlaş» bosilsa, nusxa saqlanib, hujjat yopiladi (oldin oçiq qolardi).
- **«Toza nusxa»ni töxtatiş mumkin** («Töxtat» tugmasi OCR'dagidek). Tayyor bölgan sahifalar saqlanadi.
- **Parol:** yozilganda yashirin (tugma bilan körsatiladi); noto'ğri parolda dialog yopilmaydi, parol saqlanadi va xato körsatiladi.
- **Ekran aylanganda** dialoglar, qidiriş matni, OCR tanlovi va parol yöqolmaydi.
- **Kiçraytiriş:** masştab 25% gaça (oldin 100% dan kam bölmasdi), sahifalar o'rtada turadi; yangi «Butun sahifa (ekranga siğdir)» menyu bandi gorizontal telefonda ham butun sahifani körsatadi.
- `versionCode` sxemasi özgardi (yiğiş raqami × 10 + ABI): o'rnatilgan eski versiya ustiga yangilanişi kerak, telefonda tasdiqlanmagan. Boşqa ABI'ga (masalan, universal → arm64) almaştirişda Android «eski versiya» deyişi mumkin: o'çirib qayta o'rnating.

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
- APK ~45 MB (Tesseract va til modellari). Kiçraytiriş (ABI bo'yiça APK, ixtiyoriy modellar) hali qilinmagan.

## v0.1.9 (pre-release)

Birinçi ochiq versiya: PDF oçiş (parolli ham), matn va rasm nusxalaş, havolalar, qidiriş, mundarija, belgi va qalam bilan çizma, sahifani aylantiriş/öçiriş, saqlaş (yangi nusxa), qaranğı rejim.
