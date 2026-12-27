import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// A chave fica fora do projeto. local.properties aponta para ela em "chave.config".
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val chave = local.getProperty("chave.config")?.let { caminho ->
    file(caminho).takeIf { it.exists() }?.let { arq -> Properties().apply { arq.inputStream().use { load(it) } } }
}

android {
    namespace = "com.gabrielneto.cadence"
    compileSdk = 36

    defaultConfig {
        // Nunca mudar o applicationId: é ele que permite atualizar por cima.
        applicationId = "com.gabrielneto.cadence"
        minSdk = 26
        targetSdk = 36
        // Aumentar os dois a cada APK novo.
        versionCode = 11
        versionName = "2.1.1"
    }

    signingConfigs {
        if (chave != null) create("pessoal") {
            storeFile = file(chave.getProperty("arquivo"))
            storePassword = chave.getProperty("senha")
            keyAlias = chave.getProperty("alias")
            keyPassword = chave.getProperty("senha")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("pessoal")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
    }
}

kotlin { jvmToolchain(17) }

// Versão com teste reprovado não sai: o APK só é montado depois de todos os testes passarem.
tasks.matching { it.name in setOf("packageRelease", "packageReleaseBundle") }.configureEach { dependsOn("testDebugUnitTest") }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    // Backup no Google Drive.
    implementation("com.google.android.gms:play-services-auth:21.4.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
