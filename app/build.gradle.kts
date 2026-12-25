plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nokk.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nokk.mobile"
        // Prova su emulatore: l'app deve aprirsi senza errori.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 35
        versionCode = 45
        versionName = "1.44"
    }

    // Firma stabile e pubblica: ogni APK (locale o dalla CI) ha la stessa
    // chiave, altrimenti Android rifiuta l'aggiornamento sopra l'installazione
    // esistente con "pacchetto in conflitto". La chiave è deliberatamente nel
    // repository perché gli aggiornamenti funzionino senza segreti in CI.
    signingConfigs {
        create("nokk") {
            storeFile = rootProject.file("signing/nokk-release.jks")
            storePassword = "nokk-mobile"
            keyAlias = "nokk"
            keyPassword = "nokk-mobile"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("nokk")
        }
        release {
            signingConfig = signingConfigs.getByName("nokk")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // Voce in cuffia: riconoscimento offline della parola "hey nokk" con Vosk.
    implementation("com.alphacephei:vosk-android:0.3.47@aar")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    // Mappa della sezione Sci: base vettoriale OpenFreeMap + piste OpenSnowMap.
    implementation("org.maplibre.gl:android-sdk:11.13.5")
    // Motore locale opzionale per le domande offline (MediaPipe LLM Inference).
    implementation("com.google.mediapipe:tasks-genai:0.10.35")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
