// ManabuPatch module: standalone patch layer on top of AlphaLemuroid.
// Keep all ManabuPatch code here so upstream updates stay easy to merge.
plugins {
    id("com.android.library")
    id("kotlin-android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "id.manabupatch"
    compileSdk = deps.android.compileSdkVersion

    defaultConfig {
        minSdk = deps.android.minSdkVersion
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = deps.versions.kotlinExtension
    }
}

dependencies {
    implementation(platform(deps.libs.androidx.compose.composeBom))
    implementation(deps.libs.androidx.compose.runtime)
    implementation(deps.libs.androidx.compose.ui)
    implementation(deps.libs.androidx.compose.material3)
    implementation(deps.libs.kotlinxCoroutinesAndroid)
    // Bundled offline Japanese OCR for the Learning Screen.
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:common:18.11.0")
}
