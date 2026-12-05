plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-kapt")
    kotlin("kapt")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.tudorEnterprises.bagofholding"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tudorEnterprises.bagofholding"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

