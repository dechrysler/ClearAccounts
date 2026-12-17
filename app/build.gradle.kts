import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
// Backend al que apunta la app. Se elige en local.properties (no se sube a git), sin tocar
// el código:
//   clearaccounts.backend=prod   servidor desplegado, con HTTPS (valor por defecto)
//   clearaccounts.backend=local  backend en tu PC (emulador o móvil USB con adb reverse)
// Para una URL concreta (por ejemplo una IP de la wifi) se puede seguir usando
//   clearaccounts.apiBaseUrl=http://192.168.1.50:8080/
// que tiene prioridad sobre clearaccounts.backend.
val backendEnv = localProperties.getProperty("clearaccounts.backend", "prod").trim().lowercase()
val defaultApiBaseUrl = when (backendEnv) {
    "prod", "production", "produccion", "producción" -> "https://api-clearaccounts.marcoszhou.dev/"
    "local" -> "http://10.0.2.2:8080/"
    else -> throw GradleException(
        "clearaccounts.backend debe ser 'prod' o 'local' (valor recibido: \"$backendEnv\")"
    )
}
val rawApiBaseUrl = localProperties
    .getProperty("clearaccounts.apiBaseUrl", defaultApiBaseUrl)
    .trim()
val apiBaseUrl = if (rawApiBaseUrl.endsWith("/")) rawApiBaseUrl else "$rawApiBaseUrl/"

android {
    namespace = "es.upm.clearaccounts"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "es.upm.clearaccounts"
        minSdk = 30
        targetSdk = 37
        versionCode = 2
        versionName = "1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.swiperefreshlayout)
    implementation(libs.zxing.android.embedded)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}