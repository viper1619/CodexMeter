plugins { id("com.android.library") }
android {
    namespace = "dev.viper.meter.shared"
    compileSdk = 37
    defaultConfig { minSdk = 30 }
}
dependencies {
    api("com.google.android.gms:play-services-wearable:19.0.0")
    testImplementation("junit:junit:4.13.2")
}
