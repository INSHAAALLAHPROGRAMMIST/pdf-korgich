# PDF Körgiç

Kiçik Android ilova: PDF oçadi, matn va rasmni nusxalaydi, havolalarni oçadi, belgi va çizma qöşib saqlaydi. Reklamasiz, akkauntsiz, internetsiz işlaydi.

Sahifasi va yuklab oliş: [asqotar.uz/ilova/pdf-korgich](https://asqotar.uz/ilova/pdf-korgich/)

<img src="docs/ekran-bosh.png" width="260" alt="Oçilgan fayllar"> <img src="docs/ekran-asboblar.png" width="260" alt="Asboblar"> <img src="docs/ekran-belgilar.png" width="260" alt="Belgi va yozuv asboblari"> <img src="docs/ekran-fayl.png" width="260" alt="Fayl asboblari">

## Yuklab oliş

[Release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases): hozirgi versiya **v0.2.73** (sinov versiyasi, Android 8.0+). Uç fayl bor:

| Fayl | Hajm | Kimga |
|---|---|---|
| `…-arm64-v8a.apk` | 26 MB | 2017-yildan keyingi telefonlarning köpçiligi |
| `…-armeabi-v7a.apk` | 22 MB | eski 32-bitli telefonlar |
| `…-universal.apk` | 35 MB | qaysini olişni bilmasangiz, şuni oling |

APK'ni örnatişda Android «noma'lum manbadan örnatiş»ga ruxsat söraşi mumkin. Yangilaş eski versiya ustiga örnatiladi (sertifikat özgarmagan).

## Imkoniyatlar

- PDF oçiş: ilova içidan yoki boşqa ilovadan «Bu bilan oç»; parolli fayllar; vertikal aylantiriş; 2 barmoq bilan kattalaştiriş va kiçraytiriş (25% gaça), «Butun sahifa» (ekranga siğdiriş, gorizontal telefonda ham).
- Jadval: CSV, TSV, XLSX, ODS (faqat öqiş): ikki tomonga suriladi, birinçi qator tepada turadi, varaqlar pastda, qidiriş, katakni nusxalaş. Bezak, diagramma va rasm körsatilmaydi; formulaning saqlangan natijasi çiqadi.
- Markdown (.md): sarlavha, röyxat, jadval, iqtibos, kod va havolalar bezagi bilan oçiladi; rasmlar örnida nomi körsatiladi.
- Matn fayli (TXT, LOG, JSON va boşqalar): PDF sahifalariga aylantirib oçiladi.
- Matn: uzoq bosib söz tanlaş, ikkala uçidagi tutqiçni surib kengaytiriş; Nusxa, Hammasi, Ulaş. Nusxada qatorlar orasida probel, Enter esa faqat qator/abzas oxirida.
- Ulaşiş (yuqori paneldagi tugma): PDF faylning özi (saqlanmagan belgilar bilan) yoki tanlangan sahifalar matni. Matnni [Sinov](https://github.com/INSHAAALLAHPROGRAMMIST/sinov) ilovasiga yuborib, test qilsa böladi.
- Rasm: rasm ustida uzoq bosilsa, şu rasm tanlanadi (sahifa mazmunidagi rasmlarning joyi PdfBox bilan topiladi, Sumatra'dagi «Copy Image» kabi) va asl piksel ölçamida PNG sifatida nusxalanadi yoki ulaşiladi. Çizma va jadval uçun «Rasm» vositasida soha qölda tanlanadi.
- Havolalar: sayt havolalari brauzerda oçiladi (faqat http, https, mailto, tel); hujjat içidagi havolalar sahifaga ötadi.
- Taqdimot (ijro etiş): menyudan; töliq ekran, sahifa ekranga siğadi, ekran öçmaydi. Almaştiriş: surib, ekranning çap uçdan birini (orqaga) yoki qolgan qismini (oldinga) bosib, hajm tugmalari yoki klikker bilan. Animatsiya va özgarişlar (PowerPoint effektlari) PDF'da yöq: har sahifa tayyor surat sifatida körsatiladi.
- Qidiriş (o' va g' dagi apostrof turlari — ' ʻ ʼ ‘ ’ — farqlanmaydi), mundarija, sahifaga öt, qoronği rejim.
- OCR (offlayn, Tesseract): skanerlangan PDF yoki JPG/PNG rasm oçilib, menyudan «Matnni tani» tanlanadi (til: özbek lotin va kirill, rus, ingliz). Tanilgan matn PDF'ga körinmas qatlam bölib yoziladi: sahifa körinişi özgarmaydi, lekin matn tanlanadi, nusxalanadi va qidiriladi. Matni bor sahifalar ötkazib yuboriladi.
- Oçilganlar: ilova boş bölganda avval oçilgan fayllar plitalar bölib körinadi.
- Toza körinişi (faqat körsatiş) va Toza nusxa (faylga yozadi, matnsiz sahifalar uçun; ketayotganda «Töxtat» bilan töxtatiladi): soya va notekis yoritilişni tekislab, kulrang yoki qora-oq qiladi. Soyali suratni avval Toza nusxa, keyin OCR qiling.
- Çiqiş: «Orqaga» va menyudagi «Yopiş» hujjatni yopib oçilganlarga qaytaradi; saqlanmagan özgariş bölsa, «Saqlaş / Bekor / Saqlamay yop» deb söraydi.
- Tahrir: matnni belgilaş (haqiqiy PDF annotatsiyasi), qalam bilan çizma, sahifani aylantiriş va öçiriş. Asl fayl özgarmaydi: «Saqlaş» yangi nusxa yozadi.

## Çegaralar

- Mavjud matn va rasmni PDF içida özgartirib bölmaydi (PDF'da matn qatorlari emas, joylaştirilgan harflar bor).
- Matn tanlaş sahifalar aro davom etadi (surişda ekran özi aylanadi). Sahifa raqami, sarlavha va boşqa yön matnlar ham nusxaga tuşadi: ular olib taşlanmaydi.
- Skanerlangan (rasmli) PDF'da matn bölmasa, avval «Matnni tani» (OCR) kerak. OCR aniqligi suratning sifatiga boğliq (xira, qiyşiq, qölyozma matnda yomon), özbek modeli esa rusça va inglizça'dan kamroq tekşirilgan: natijani köz bilan tekşirib çiqing. Yozuv tanlanadi: «Eski lotin» (o', g', sh, ch), «Kirill» yoki «Yangi alifbo (ö ğ ş ç)». Yangi alifbo uçun ozarbayjon tili modeli (`aze`) işlatiladi: uning özbekça matndagi aniqligi haqiqiy skanlarda ölçanmagan. Eski imloda tanilgan matnni ulaşişda yangi alifboga ögiriş mumkin. Qidiriş tanilgan yozuvda işlaydi.
- OCR sekin: telefonga qarab bir sahifa 5–30 soniya; jarayonda ilovani yopmang. Yaxşi yoritilgan suratda natija yaxşi; soyali suratda quyi-çap qatorlar buzilişi mumkin, qisqa sözlarda kirill-lotin adaşuvi uçraydi.
- Toza nusxa tajribaviy: faqat matnsiz sahifalar, havola va çizmalar yöqoladi, rasm va diagramma qora-oq rejimda buzilişi mumkin.
- Rasm nusxasi «sahifada körinişi» bölib çiziladi (qirqilgan rasm qirqilgan holda), asl oqim (stream) köçirilmaydi. Qatorli (inline) rasmlar va rasm ustidagi matn bölsa, matn ustuvor.
- Çizmalar sahifa mazmuniga qöşiladi: saqlangandan keyin öçirib bölmaydi.

Versiyalar va özgarişlar: [`RELEASE_NOTES.md`](RELEASE_NOTES.md).

## Asboblar (v0.2.73 dan)

«Asboblar» bölimida 17 ta asbob bor. Muallifning telefonida sinalgan; boşqa telefonlarda sinalmagan.

- **Sahifalar bilan:** birlaştiriş, böliş va ajratiş, sahifalar tartibi (surib tartiblaş, aylantiriş, öçiriş), qirqiş.
- **Rasm bilan:** rasmlardan PDF, PDF'dan rasm (PNG yoki JPG), skaner (ilova içidagi kamera yoki rasm; hujjat burçaklari avtomatik topiladi).
- **Belgi va yozuv:** sahifa raqamlari, suv belgisi, imzo (qöl bilan çiziladi), matn va eslatma, qoraytiriş (maxfiy joyni qaytmas qilib).
- **Fayl:** siqiş, parol qöyiş va olib taşlaş, HTML va jadvaldan (CSV, XLSX) PDF, soliştiriş (ikki PDF'ning matn farqi), tuzatiş (buzilgan PDF'ni tiklab körish).
- Kamera ruxsati faqat skaner uçun söraladi; ilovada internet ruxsati yöq.
- Yagona ikonka tizimi, kunduz va tun ranglari, qulash xatosi oynasi.

## Litsenziya

Bu loyiha **Hippocratic License 3.0** (Copyleft va Military Activities modullari) hamda muallifning qöşimça şartlari ostida beriladi: [`LICENSE`](LICENSE) (huquqiy kuçi inglizça matnda), özbekça tuşuntirma: [`LICENSE-uz.md`](LICENSE-uz.md).

Qisqaça: kod bepul va oçiq, lekin **qurol va mudofaa sanoatida, insonlar hayotiga xavf soluvçi tizimlarda, harom oziq-ovqat sanoatida hamda inson axloqi, ta'limi va tarbiyasiga ziyon yetkazuvçi sohalarda işlatilmaydi.** Bu litsenziya işlatiş sohasini çeklagani uçun «oçiq manba» (OSI) litsenziyasi emas. Ilovadan oddiy foydalanuvçi sifatida bemalol foydalanaverasiz: reklama, kuzatuv va akkaunt yöq.

Uçinçi tomon kutubxonalari: [`NOTICE.md`](NOTICE.md).

## Yiğiş

Bu kompyuterda JDK/SDK yöq, şuning uçun yiğiş GitHub Actions'da (`.github/workflows/build.yml`):
push'da testlar, qölda işga tuşirilganda APK.

Uç APK çiqadi: `arm64-v8a` (2017-yildan keyingi telefonlarning köpçiligi), `armeabi-v7a` (eski 32-bitli telefonlar) va ikkalasini qamragan `universal` (qaysini olişni bilmasangiz, şuni oling; eng katta). Release'da R8 yoqilgan (kod kiçraytirilgan, nomlar özgartirilmagan): qoidalari `app/proguard-rules.pro`'da. R8 faqat release'da işlagani uçun uning töğriligi telefonda tekşiriladi. `versionCode` = yiğiş raqami × 10 + ABI (universal 0, v7a 1, arm64 2).

Kutubxonalar: Pdfium (`io.legere:pdfiumandroid`), PdfBox-Android, Tesseract4Android. OCR til modellari repoda yöq: `scripts/fetch-tessdata.sh` ularni yiğişdan oldin yuklaydi (CI buni özi qiladi; qölda yiğsangiz, özingiz işlating).
