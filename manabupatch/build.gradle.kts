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
}
