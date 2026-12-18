import com.android.build.api.variant.FilterConfiguration

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Yiğiş raqami (CI'da GITHUB_RUN_NUMBER); versiya nomi va kodi şundan olinadi
val buildRun: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// Imzo kaliti faqat CI'da (GitHub sirlaridan) beriladi; bölmasa debug kaliti işlatiladi.
val keystorePath: String? = System.getenv("KEYSTORE_FILE")
val keystorePassword: String? = System.getenv("KEYSTORE_PASSWORD")
val hasKeystore = !keystorePath.isNullOrBlank() && !keystorePassword.isNullOrBlank()

android {
    namespace = "uz.pdfkorgich.ilova"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.pdfkorgich.ilova"
        minSdk = 26
        targetSdk = 35
        versionCode = buildRun
        versionName = "0.2.$buildRun"
    }

    // Uç APK: arm64-v8a, armeabi-v7a va ikkalasini qamragan universal. (ndk.abiFilters splits bilan birga bölmaydi,
    // şuning uçun x86 pastda packaging bilan olib taşlanadi: x86 faqat emulyator.)
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    signingConfigs {
        if (hasKeystore) {
            create("korgich") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = "korgich"
                keyPassword = keystorePassword
                storeType = "pkcs12"
            }
        }
    }

    buildTypes {
        release {
            // R8: ishlatilmaydigan kodni olib taşlaydi. Pdfium/Tesseract (JNI), PdfBox va BouncyCastle (reflection)
            // uçun qoidalar proguard-rules.pro'da. Nomlar özgartirilmaydi (xato jurnali ö'qiladigan qoladi).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasKeystore) "korgich" else "debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST",
                // BouncyCastle'ning post-kvant (PQC) jadvallari: ilova ishlatmaydi, ~2,7 MB
                "org/bouncycastle/pqc/**",
            )
        }
        jniLibs {
            excludes += setOf("**/x86/**", "**/x86_64/**")
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // CI jurnalida yiqilgan testning to'liq xabari köringan bölsin
            it.testLogging {
                events("failed")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
            // Robolectric Android kutubxonasini test paytida yuklaydi; CI'dan Maven Central
            // ba'zan javob bermaydi, şuning uçun Google'dagi nusxasidan olinadi
            it.systemProperty("robolectric.dependency.repo.id", "google-maven-mirror")
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        }
    }
}

// Har APK'ning versionCode'i özgaça: universal < armeabi-v7a < arm64-v8a (ikkalasini ham qo'llaydigan qurilma arm64'ni oladi).
// Eski kod = yiğiş raqami edi; yangisi uni 10 ga ko'paytiradi, şuning uçun o'rnatilgan eski versiya yangilanadi.
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
            val slot = when (abi) {
                "armeabi-v7a" -> 1
                "arm64-v8a" -> 2
                else -> 0
            }
            output.versionCode.set(buildRun * 10 + slot)
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Ilova ichidagi kamera (tizim kamerasi oçiq payti ilova yopilib qolmasligi uçun)
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.guava:guava:33.3.1-android")

    // PDF'ni körsatiş, matn va havolalarni oqiş (Google Pdfium)
    implementation("io.legere:pdfiumandroid:1.0.35")
    // PDF'ga yozuv (belgi, çizma) qöşiş va sahifalar bilan işlaş
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // OCR (Tesseract): skanerlangan sahifa va rasmdan matn tanişi
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
