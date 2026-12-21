import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)

    id("com.google.gms.google-services") version "4.6.0"
}

// Allow a checkout to build without checking Firebase credentials into Git.
// The plugin runs normally when a real app or source-set config is supplied.
tasks.matching { it.name.startsWith("process") && it.name.endsWith("GoogleServices") }.configureEach {
    val configPresent = file("google-services.json").exists() || fileTree("src") { include("**/google-services.json") }.files.isNotEmpty()
    onlyIf { configPresent }
}

val facebookConfig = Properties().apply {
    val config = rootProject.file("facebook.properties")
    if (config.exists()) config.inputStream().use { load(it) }
}
val facebookAppId = facebookConfig.getProperty("appId", "0").trim().ifBlank { "0" }
val facebookClientToken = facebookConfig.getProperty("clientToken", "").trim()

val pantryUrl = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("PANTRY_API_URL", "").trim().trimEnd('/') + "/"

android {
    namespace = "com.pantrymate"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.pantrymate"
        minSdk = 24
        targetSdk = 37
        buildConfigField("String", "PANTRY_API_URL", "\"$pantryUrl\"")
        versionCode = 1
        versionName = "1.0"
        resValue("string", "facebook_app_id", facebookAppId)
        resValue("string", "facebook_client_token", facebookClientToken)
        resValue("string", "fb_login_protocol_scheme", "fb$facebookAppId")

    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        resValues = true
        buildConfig = true
        compose = true
        viewBinding = true
    }
    bundle {
        language {
            // Both choices in Settings must be available without another download.
            enableSplit = false
        }
    }
}

dependencies {
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.navigation:navigation-fragment-ktx:2.9.8")
    implementation("androidx.navigation:navigation-ui-ktx:2.9.8")
    implementation("androidx.recyclerview:recyclerview:1.2.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    releaseImplementation("com.google.firebase:firebase-appcheck-playintegrity")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.googleid)
    implementation("com.facebook.android:facebook-login:19.0.1")
    debugImplementation(libs.androidx.compose.ui.tooling)
}
