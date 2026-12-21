plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "0").toInt()
val keystoreFile = System.getenv("KEYSTORE_FILE")
val repository = System.getenv("GITHUB_REPOSITORY") ?: "W0nez/Weight-tracking-for-the-gym-2"
android {
    namespace = "com.example.gymweights"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.gymweights"
        minSdk = 28; targetSdk = 35
        versionCode = 100 + run
        versionName = "2.0.$run"
        buildConfigField("String", "REPO", "\\\"$repository\\\"")
    }
    signingConfigs { create("release") {
        if (keystoreFile != null) {
            storeFile = file(keystoreFile)
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    } }
    buildTypes { release {
        if (keystoreFile != null) signingConfig = signingConfigs.getByName("release")
    } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
}
composeCompiler { featureFlags.add(org.jetbrains.kotlin.compose.compiler.gradle.ComposeFeatureFlag.StrongSkipping.disabled()) }
