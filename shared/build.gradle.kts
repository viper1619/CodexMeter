plugins { id("com.android.library") }
android {
    namespace = "dev.viper.meter.shared"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig { minSdk = 30 }
}
dependencies {
    api(libs.play.services.wearable)
    testImplementation(libs.junit)
}
