import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-kapt")
    kotlin("kapt")
    id("com.google.devtools.ksp")
}

// The API address for each build lives in environments.properties (#206).
val environments = Properties().apply {
    rootProject.file("environments.properties").inputStream().use { load(it) }
}
fun apiBaseUrl(name: String): String {
    val url = environments.getProperty("$name.apiBaseUrl")
        ?: error("environments.properties has no $name.apiBaseUrl")
    require(url.startsWith("https://") && url.endsWith("/")) { "$name.apiBaseUrl must start with https:// and end with /: $url" }
    return "\"$url\""
}

android {
    namespace = "com.tudorEnterprises.bagofholding"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tudorEnterprises.bagofholding"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "0.3.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Release and debug builds use the production API; the uat build type overrides it.
        buildConfigField("String", "API_BASE_URL", apiBaseUrl("release"))
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.3"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // The UAT app (#206): a release build pointed at the UAT server, with its own application id and name
        // ("Bag Of Holding UAT", src/uat/res) so it installs next to the store app. Built by an app_uat_v* tag.
        create("uat") {
            initWith(getByName("release"))
            applicationIdSuffix = ".uat"
            versionNameSuffix = "-uat"
            buildConfigField("String", "API_BASE_URL", apiBaseUrl("uat"))
            matchingFallbacks += listOf("release")
            // Signed with the debug key so the uat variant runs straight from Android Studio (#214). The
            // app_uat_v* release workflow passes -PunsignedUat and signs the APK with the upload key instead.
            // The two signatures differ: uninstall one before installing the other.
            if (!project.hasProperty("unsignedUat")) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    // Screenshot tests render screens in the JVM with Robolectric, so they need the app's resources (fonts, icons).
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Screenshots only run when asked for: ./gradlew :app:testDebugUnitTest -Pscreenshots --tests '*Screenshot*'
        unitTests.all {
            if (project.hasProperty("screenshots")) {
                it.systemProperty("screenshots", "true")
                it.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.work.runtime.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.runtime)
    implementation(libs.retrofit)
    implementation(libs.converter.gson)
    implementation(libs.coroutines.android)
    implementation(libs.androidx.security)
    implementation(libs.systemUI.controller)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.signalr)
    ksp(libs.androidx.room.compiler)
}

// 🪄 Custom task to rename signed release APK
tasks.register<Copy>("renameSignedReleaseApk") {
    val signedApkDir = File("${project.projectDir}/release")
    val originalApk = File(signedApkDir, "app-release.apk")

    val appName = project.findProperty("appName")?.toString() ?: "BagOfHolding"
    val versionName = android.defaultConfig.versionName
    val renamedApkName = "$appName-$versionName-release.apk"

    from(originalApk)
    into(signedApkDir)
    rename { renamedApkName }
}




afterEvaluate {
    tasks.named("renameSignedReleaseApk") {
        finalizedBy("renameSignedReleaseApk")
    }
}

