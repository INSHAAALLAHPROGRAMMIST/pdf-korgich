# R8 qoidalari. Maqsad: ishlatilmaydigan kodni olib taşlaş, lekin native (JNI) va reflection orqali
# çaqiriladigan kutubxonalarni buzmaslik. Nomlar özgartirilmaydi: xato jurnali ö'qiladigan qoladi.

-dontobfuscate
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# Pdfium: native kod Java sinflari, maydonlari va metodlarini nomi bilan çaqiradi
-keep class io.legere.pdfiumandroid.** { *; }
-keep class com.shockwave.pdfium.** { *; }

# Tesseract va Leptonica (JNI)
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# PdfBox-Android: şriftlar, filtrlar va resurslar nom bo'yiça yuklanadi
-keep class com.tom_roush.** { *; }

# BouncyCastle: parolli PDF uçun algoritmlar provayder orqali satr nomi bilan topiladi
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }

# Ixtiyoriy / yiğmada bölmagan kutubxonalar haqida ogohlantirişlar (PdfBox JPEG2000, BouncyCastle qo'şimçalari)
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-dontwarn javax.**
-dontwarn java.awt.**
-dontwarn org.apache.**
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
