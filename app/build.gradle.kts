import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
    alias(libs.plugins.roborazzi)
}

// App version is derived from the latest git tag (e.g. `v0.1.1`), never hardcoded.
// versionName = tag without the leading `v`; versionCode is packed from the semver
// (MAJOR*10000 + MINOR*100 + PATCH) so it increases monotonically across releases.
// Falls back to 0.0.0 when no tag is reachable (e.g. a shallow checkout without tags).
fun gitOutput(vararg args: String): String =
    try {
        ProcessBuilder(listOf("git", *args))
            .directory(rootDir)
            .apply { environment().remove("GIT_CONFIG_COUNT") }
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
            .inputStream.bufferedReader()
            .use { it.readText() }
            .trim()
    } catch (e: Exception) {
        ""
    }

val gitTag = gitOutput("describe", "--tags", "--abbrev=0").ifBlank { "v0.0.0" }
val appVersionName = gitTag.removePrefix("v")
val appVersionCode = appVersionName.substringBefore("-").split(".").let { parts ->
    (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 10000 +
        (parts.getOrNull(1)?.toIntOrNull() ?: 0) * 100 +
        (parts.getOrNull(2)?.toIntOrNull() ?: 0)
}.coerceAtLeast(1)

android {
    namespace = "com.kmnexus.codexmeter"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "dev.viper.codexmeter"
        minSdk = 31
        targetSdk = 37
        versionCode = maxOf(303, appVersionCode)
        versionName = if (appVersionCode < 303) "0.3.3" else appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    }

    signingConfigs {
        create("release") {
            // CI: all four env vars are injected by GitHub Actions.
            // Local: falls back to ~/.android/ properties file — behaviour unchanged.
            val envKeystorePath  = System.getenv("RELEASE_KEYSTORE_PATH")
            val envStorePassword = System.getenv("RELEASE_STORE_PASSWORD")
            val envKeyAlias      = System.getenv("RELEASE_KEY_ALIAS")
            val envKeyPassword   = System.getenv("RELEASE_KEY_PASSWORD")

            if (envKeystorePath != null && envStorePassword != null &&
                envKeyAlias != null && envKeyPassword != null) {
                storeFile     = file(envKeystorePath)
                storePassword = envStorePassword
                keyAlias      = envKeyAlias
                keyPassword   = envKeyPassword
            } else {
                val keystoreProps = Properties().also { props ->
                    val propsFile = file("${System.getProperty("user.home")}/.android/codexmeter-release-keystore.properties")
                    if (propsFile.exists()) props.load(propsFile.inputStream())
                }
                storeFile     = keystoreProps.getProperty("storeFile")?.let { file(it) }
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias      = keystoreProps.getProperty("keyAlias")
                keyPassword   = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isDebuggable = true
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // Both locales must be available when the user changes language offline.
    bundle.language.enableSplit = false
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "zh-rCN")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// ArchitectureGuardrailsTest scans main-source text, res XML, and gradle files at
// runtime. Gradle does not track those as test inputs by default (it only tracks
// compiled classes), so without this the guardrail tests could silently reuse a
// stale "passed" result when only imports or resources change.
tasks.withType<Test>().configureEach {
    // Android 17 tests require Java 21. On Windows, Robolectric's AtomicFile
    // also relies on renameTo replacing existing files, fixed in Java 25.
    javaLauncher.set(javaToolchains.launcherFor {
        val windows = System.getProperty("os.name").startsWith("Windows")
        languageVersion.set(JavaLanguageVersion.of(if (windows) 25 else 21))
    })
    inputs.dir("src/main/java").withPropertyName("guardrailsMainSources")
    inputs.dir("src/main/res").withPropertyName("guardrailsResources")
    inputs.files(
        file("build.gradle.kts"),
        file("src/main/AndroidManifest.xml"),
        rootProject.file("build.gradle.kts"),
        rootProject.file("settings.gradle.kts"),
        rootProject.file("gradle/libs.versions.toml"),
    ).withPropertyName("guardrailsGradleFiles")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}


// Detekt: static analysis gate for NEW/changed code. The baseline accepts the
// historical debt verbatim (config/detekt/baseline.xml, generated once); the five
// rules below are hard errors so anything written or edited from now on trips the
// build. Run with ./gradlew detekt; regenerate the baseline ONLY to shrink it.
tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = JavaVersion.VERSION_17.toString()
}

detekt {
    buildUponDefaultConfig = true
    baseline = file("$rootDir/config/detekt/baseline.xml")
    config.setFrom("$rootDir/config/detekt/detekt.yml")
    autoCorrect = false
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)
    implementation(libs.glance.appwidget)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.qm.liquidglass.core)
    implementation(libs.androidx.browser)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.turbine)
    // Roborazzi golden screenshots: test-only, never enters the release graph.
    testImplementation(libs.roborazzi.core)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
