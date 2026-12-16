# PDF Körgiç

Kiçik Android ilova: PDF oçadi, matn va rasmni nusxalaydi, havolalarni oçadi, belgi va çizma qöşib saqlaydi. Reklamasiz, akkauntsiz, internetsiz işlaydi.

## Yuklab olış

[Release sahifasi](https://github.com/INSHAAALLAHPROGRAMMIST/pdf-korgich/releases): hozirgi versiya **v0.2.44** (sinov versiyasi, Android 8.0+). Uç fayl bor:

| Fayl | Hajm | Kimga |
|---|---|---|
| `…-arm64-v8a.apk` | 25 MB | 2017-yildan keyingi telefonlarning ko'pçiligi |
| `…-armeabi-v7a.apk` | 21 MB | eski 32-bitli telefonlar |
| `…-universal.apk` | 34 MB | qaysini olişni bilmasangiz, şuni oling |

APK'ni o'rnatişda Android «noma'lum manbadan o'rnatiş»ga ruxsat so'rashi mumkin. Yangilaş eski versiya ustiga o'rnatiladi (sertifikat o'zgarmagan).

## Imkoniyatlar

- PDF oçiş: ilova ichidan yoki boşqa ilovadan «Bu bilan oç»; parolli fayllar; vertikal aylantiriş; 2 barmoq bilan kattalaştiriş va kiçraytiriş (25% gaça), «Butun sahifa» (ekranga siğdiriş, gorizontal telefonda ham).
- Jadval: CSV, TSV, XLSX, ODS (faqat öqiş): ikki tomonga suriladi, birinçi qator tepada turadi, varaqlar pastda, qidiriş, katakni nusxalaş. Bezak, diagramma va rasm körsatilmaydi; formulaning saqlangan natijasi çiqadi.
- Markdown (.md): sarlavha, röyxat, jadval, iqtibos, kod va havolalar bezagi bilan oçiladi; rasmlar ö'rnida nomi körsatiladi.
- Matn fayli (TXT, LOG, JSON va boşqalar): PDF sahifalariga aylantirib oçiladi.
- Matn: uzoq bosib so'z tanlaş, ikkala uçidagi tutqiçni sürib kengaytiriş; Nusxa, Hammasi, Ulaş. Nusxada qatorlar orasida probel, Enter esa faqat qator/abzas oxirida.
- Ulaşiş (yuqori paneldagi tugma): PDF faylning özi (saqlanmagan belgilar bilan) yoki tanlangan sahifalar matni. Matnni [Sinov](https://github.com/INSHAAALLAHPROGRAMMIST/sinov) ilovasiga yuborib, test qilsa böladi.
- Rasm: rasm ustida uzoq bosilsa, şu rasm tanlanadi (sahifa mazmunidagi rasmlarning joyi PdfBox bilan topiladi, Sumatra'dagi «Copy Image» kabi) va asl piksel o'lçamida PNG sifatida nusxalanadi yoki ulaşiladi. Çizma va jadval uçun «Rasm» vositasida soha qö'lda tanlanadi.
- Havolalar: sayt havolalari brauzerda oçiladi (faqat http, https, mailto, tel); hujjat ichidagi havolalar sahifaga ötadi.
- Taqdimot (ijro etiş): menyudan; to'liq ekran, sahifa ekranga siğadi, ekran öçmaydi. Almaştiriş: surib, ekranning çap üçdan birini (orqaga) yoki qolgan qismini (oldinga) bosib, hajm tugmalari yoki klikker bilan. Animatsiya va özgarişlar (PowerPoint effektlari) PDF'da yöq: har sahifa tayyor surat sifatida körsatiladi.
- Qidiriş (o' va g' dagi apostrof turlari — ' ʻ ʼ ‘ ’ — farqlanmaydi), mundarija, sahifaga öt, qaranğı rejim.
- OCR (offlayn, Tesseract): skanerlangan PDF yoki JPG/PNG rasm oçilib, menyudan «Matnni tani» tanlanadi (til: o'zbek lotin va kirill, rus, ingliz). Tanilgan matn PDF'ga körinmas qatlam bölib yoziladi: sahifa körinişi özgarmaydi, lekin matn tanlanadi, nusxalanadi va qidiriladi. Matni bor sahifalar o'tkazib yuboriladi.
- Oçilganlar: ilova boş bölganda avval oçilgan fayllar plitalar bölib körinadi.
- Toza körinişi (faqat körsatiş) va Toza nusxa (faylga yozadi, matnsiz sahifalar uçun; ketayotganda «Töxtat» bilan to'xtatiladi): soya va notekis yoritilişni tekislab, kulrang yoki qora-oq qiladi. Soyali suratni avval Toza nusxa, keyin OCR qiling.
- Çiqiş: «Orqaga» va menyudagi «Yopiş» hujjatni yopib oçilganlarga qaytaradi; saqlanmagan özgariş bölsa, «Saqlaş / Bekor / Saqlamay yop» deb so'raydi.
- Tahrir: matnni belgilaş (haqiqiy PDF annotatsiyasi), qalam bilan çizma, sahifani aylantiriş va öçiriş. Asl fayl özgarmaydi: «Saqlaş» yangi nusxa yozadi.

## Çegaralar

- Mavjud matn va rasmni PDF ichida özgartirib bölmaydi (PDF'da matn qatorlari emas, joylaştirilgan harflar bor).
- Matn tanlaş sahifalar aro davom etadi (sürişda ekran özi aylanadi). Sahifa raqami, sarlavha va boşqa yön matnlar ham nusxaga tuşadi: ular olib taşlanmaydi.
- Skanerlangan (rasmli) PDF'da matn bölmasa, avval «Matnni tani» (OCR) kerak. OCR aniqligi suratning sifatiga bog'liq (xira, qiyşiq, qo'lyozma matnda yomon), o'zbek modeli esa ruscha va inglizça'dan kamroq tekşirilgan: natijani köz bilan tekşirib çiqing.
- OCR sekin: telefonga qarab bir sahifa 5–30 soniya; jarayonda ilovani yopmang. Yaxşi yoritilgan suratda natija yaxşi; soyali suratda quyi-çap qatorlar buzilişi mumkin, qisqa so'zlarda kirill-lotin adaşuvi uçraydi.
- Toza nusxa tajribaviy: faqat matnsiz sahifalar, havola va çizmalar yö'qoladi, rasm va diagramma qora-oq rejimda buzilişi mumkin.
- Rasm nusxasi «sahifada körinişi» bölib çiziladi (qirqilgan rasm qirqilgan holda), asl oqim (stream) ko'çirilmaydi. Qatorli (inline) rasmlar va rasm üstidagi matn bölsa, matn ustuvor.
- Çizmalar sahifa mazmuniga qöşiladi: saqlangandan keyin öçirib bölmaydi.

Versiyalar va özgarişlar: [`RELEASE_NOTES.md`](RELEASE_NOTES.md).

## Litsenziya

Bu loyiha **Hippocratic License 3.0** (Copyleft va Military Activities modullari) hamda muallifning qö'şimça şartlari ostida beriladi: [`LICENSE`](LICENSE) (huquqiy kuçi inglizça matnda), özbekça tuşuntirma: [`LICENSE-uz.md`](LICENSE-uz.md).

Qisqaça: kod bepul va ochiq, lekin **qurol va mudofaa sanoatida, insonlar hayotiga xavf soluvçi tizimlarda, harom oziq-ovqat sanoatida hamda inson axloqi, ta'limi va tarbiyasiga ziyon yetkazuvçi sohalarda ishlatilmaydi.** Bu litsenziya ishlatiş sohasini çeklagani uçun «oçiq manba» (OSI) litsenziyasi emas. Ilovadan oddiy foydalanuvçi sifatida bemalol foydalanaverasiz: reklama, kuzatuv va akkaunt yöq.

Üçinçi tomon kutubxonalari: [`NOTICE.md`](NOTICE.md).

## Yiğiş

Bu kompyuterda JDK/SDK yöq, şuning uçun yiğiş GitHub Actions'da (`.github/workflows/build.yml`):
push'da testlar, qölda ishga tuşirilganda APK.

Uç APK çiqadi: `arm64-v8a` (2017-yildan keyingi telefonlarning ko'pçiligi), `armeabi-v7a` (eski 32-bitli telefonlar) va ikkalasini qamragan `universal` (qaysini olişni bilmasangiz, şuni oling; eng katta). Release'da R8 yoqilgan (kod kiçraytirilgan, nomlar özgartirilmagan): qoidalari `app/proguard-rules.pro`'da. R8 faqat release'da işlagani uçun uning to'ğriligi telefonda tekşiriladi. `versionCode` = yiğiş raqami × 10 + ABI (universal 0, v7a 1, arm64 2).

Kutubxonalar: Pdfium (`io.legere:pdfiumandroid`), PdfBox-Android, Tesseract4Android. OCR til modellari repoda yöq: `scripts/fetch-tessdata.sh` ularni yiğişdan oldin yuklaydi (CI buni özi qiladi; qölda yiğsangiz, o'zingiz işlating).
