plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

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
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "0.2.$run"
        // Telefonlar uçun yetarli; x86 faqat emulyator. APK ~17 MB kichrayadi
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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
            // Pdfium (JNI) va PdfBox (reflection) uçun R8 qoidalarini yozmaslik uçun öçirilgan
            isMinifyEnabled = false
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
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST")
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
