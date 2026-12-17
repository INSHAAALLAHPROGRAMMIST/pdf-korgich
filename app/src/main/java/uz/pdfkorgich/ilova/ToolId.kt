package uz.pdfkorgich.ilova

/** Asboblar röyxatidagi guruhlar (ux-reja.md 1.4). */
enum class ToolGroup(val title: String) {
    Pages("Sahifalar bilan"),
    Images("Rasm bilan"),
    Marks("Belgi va yozuv"),
    Files("Fayl"),
}

/**
 * 17 asbob. [implemented] — asbobning engine'i va ekrani tayyor: yöq bölsa, ro'yxatda xira körinadi.
 * Yangi asbob tayyor bölganda faqat şu bayroq `true` qilinadi.
 */
enum class ToolId(
    val title: String,
    val hint: String,
    val group: ToolGroup,
    val implemented: Boolean = false,
) {
    Merge("Birlaştiriş", "Bir necha PDF va rasmni bitta faylga yiğadi", ToolGroup.Pages),
    Split("Böliş va ajratiş", "Sahifalarni ajratadi yoki faylni bölaklarga böladi", ToolGroup.Pages),
    PageOrder("Sahifalar tartibi", "Sahifalarni surib tartiblaş, aylantiriş, öçiriş", ToolGroup.Pages),
    Crop("Qirqiş", "Sahifaning körinadigan qismini kiçraytiradi", ToolGroup.Pages),

    ImagesToPdf("Rasmlardan PDF", "Rasmlarni bitta PDF qiladi", ToolGroup.Images),
    PdfToImages("PDF'dan rasm", "Sahifalarni PNG yoki JPG rasmga aylantiradi", ToolGroup.Images),
    Scan("Skaner", "Kamera yoki rasmdan tuzatilgan PDF tayyorlaydi", ToolGroup.Images),

    PageNumbers("Sahifa raqamlari", "Sahifalarga raqam qöyadi", ToolGroup.Marks),
    Watermark("Suv belgisi", "Sahifalarga matn yoki rasm belgi qöyadi", ToolGroup.Marks),
    Sign("Imzo", "Qöl bilan çizilgan imzoni sahifaga qöyadi", ToolGroup.Marks),
    Annotate("Matn va eslatma", "Sahifaga matn yoki eslatma qöşadi", ToolGroup.Marks),
    Redact("Qoraytiriş", "Maxfiy joyni qaytmas qilib qoraytiradi", ToolGroup.Marks),

    Compress("Siqiş", "Fayl hajmini kamaytiradi", ToolGroup.Files),
    Password("Parol", "Faylga parol qöyadi yoki parolini olib taşlaydi", ToolGroup.Files),
    SheetToPdf("HTML va jadvaldan PDF", "HTML, CSV, XLSX faylni PDF qiladi", ToolGroup.Files),
    Compare("Soliştiriş", "Ikki PDF'ning matn farqini körsatadi", ToolGroup.Files),
    Repair("Tuzatiş", "Buzilgan PDF'ni tuzatib körish", ToolGroup.Files),
}
