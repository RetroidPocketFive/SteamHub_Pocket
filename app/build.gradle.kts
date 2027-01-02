import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = Properties().apply {
    val propertiesFile = rootProject.file("local.properties")
    if (propertiesFile.exists()) propertiesFile.inputStream().use { load(it) }
}
fun kotlinStringLiteral(value: String): String = value
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\r", "\\r")
    .replace("\n", "\\n")

val tmdbReadAccessToken = (
    localProperties.getProperty("TMDB_READ_ACCESS_TOKEN")
        ?: providers.gradleProperty("TMDB_READ_ACCESS_TOKEN").orNull
        ?: System.getenv("TMDB_READ_ACCESS_TOKEN")
        ?: ""
).trim()
val defaultStremioAddons = (
    localProperties.getProperty("STREAMHUB_DEFAULT_ADDONS")
        ?: providers.gradleProperty("STREAMHUB_DEFAULT_ADDONS").orNull
        ?: System.getenv("STREAMHUB_DEFAULT_ADDONS")
        ?: ""
).trim()

android {
    namespace = "com.streamhub.pocket"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.streamhub.pocket"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "0.5.0"
        val tmdbBuildConfigLiteral = "\"" + kotlinStringLiteral(tmdbReadAccessToken) + "\""
        val addonsBuildConfigLiteral = "\"" + kotlinStringLiteral(defaultStremioAddons) + "\""
        buildConfigField("String", "TMDB_READ_ACCESS_TOKEN", tmdbBuildConfigLiteral)
        buildConfigField("String", "DEFAULT_STREMIO_ADDONS", addonsBuildConfigLiteral)
    }

    // A fixed key lets a new build install over the old one without losing data.
    System.getenv("SIGNING_KEYSTORE")?.let { path ->
        signingConfigs.getByName("debug") { storeFile = file(path) }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.media3:media3-exoplayer:1.5.1")

    // Optional VLC playback engine for device compatibility testing.
    implementation("org.videolan.android:libvlc-all:3.7.8")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.5.1")
    implementation("androidx.media3:media3-exoplayer-smoothstreaming:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-datasource:1.5.1")
    implementation("androidx.media3:media3-database:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
