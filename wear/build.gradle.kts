plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "dev.viper.meter"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "dev.viper.codexmeter"
        minSdk = 30
        targetSdk = 37
        versionCode = 2
        versionName = "1.1"
    }
    signingConfigs {
        create("personal") {
            storeFile = System.getenv("RELEASE_KEYSTORE_PATH")?.let { file(it) }
            storePassword = System.getenv("RELEASE_STORE_PASSWORD")
            keyAlias = System.getenv("RELEASE_KEY_ALIAS")
            keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release { signingConfig = signingConfigs.getByName("personal") }
    }
    buildFeatures { compose = true }
}
dependencies {
    implementation(project(":shared"))
    implementation(libs.guava)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.wear.compose.material)
    implementation(libs.wear.tiles)
    implementation(libs.wear.complications)
}
