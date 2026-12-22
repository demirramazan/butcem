import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.butcem.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.butcem.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.4"

        // Telefonlar ARM işlemcili: yazı tanıma modelini sadece bunlar için paketle (APK ~yarı boyut)
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Kişisel kullanım için: release APK de debug anahtarıyla imzalanır, doğrudan telefona kurulabilir.
            // Play Store'a yüklemeden önce kendi imza anahtarını tanımla.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-ktx:1.11.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    // Compose kütüphanelerinin hazır "başlangıç profili" kurulur: uygulama daha hızlı açılır, listeler daha akıcı kayar
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Fiş okuma: Google ML Kit yazı tanıma (model uygulamanın içinde, internetsiz çalışır)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Otomatik yedek: kullanıcının seçtiği klasöre dosya yazmak için
    implementation("androidx.documentfile:documentfile:1.1.0")

    // Hatırlatma bildirimleri: her gün kontrol eden arka plan görevi
    implementation("androidx.work:work-runtime-ktx:2.10.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // birim testlerde gerçek JSON
}
