import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}

val permanentKeystorePath = System.getenv("AZMUSIC_KEYSTORE_PATH")
val permanentKeystorePassword = System.getenv("AZMUSIC_KEYSTORE_PASSWORD")
val permanentKeyAlias = System.getenv("AZMUSIC_KEY_ALIAS")
val permanentKeyPassword = System.getenv("AZMUSIC_KEY_PASSWORD")
val hasPermanentSigning = listOf(
    permanentKeystorePath,
    permanentKeystorePassword,
    permanentKeyAlias,
    permanentKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.wavelength.music"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.wavelength.music"
        minSdk = 24
        targetSdk = 34
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.takeIf { it > 0 } ?: 1
        // Start at 1.0.0 for build 1 and roll patch and minor over after 9.
        val versionStep = buildNumber - 1
        versionCode = buildNumber
        versionName = "${1 + versionStep / 100}.${versionStep / 10 % 10}.${versionStep % 10}"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val jioSaavnBaseUrl = localProperties.getProperty("JIOSAAVN_BASE_URL")
            ?: "https://jiosaavn-api.azeemzahira111.workers.dev/api/"
        buildConfigField("String", "JIOSAAVN_BASE_URL", "\"$jioSaavnBaseUrl\"")

        // Point this at the HTTPS backend that owns activation state. The mobile app contains no
        // admin secret; admin authentication/approval must remain server-side.
        val activationBaseUrl = localProperties.getProperty("ACTIVATION_BASE_URL")
            ?: "https://activation-api.azeemzahira111.workers.dev/"
        buildConfigField("String", "ACTIVATION_BASE_URL", "\"$activationBaseUrl\"")
    }

    signingConfigs {
        if (hasPermanentSigning) {
            create("permanentRelease") {
                storeFile = file(permanentKeystorePath!!)
                storePassword = permanentKeystorePassword
                keyAlias = permanentKeyAlias
                keyPassword = permanentKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasPermanentSigning) {
                signingConfigs.getByName("permanentRelease")
            } else {
                null
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    constraints {
        implementation("com.google.guava:guava:33.7.2-android") {
            because("Media3's transitive Guava version is affected by GHSA-xxph-c9ww-hj94")
        }
    }

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    implementation(libs.androidx.core.ktx)
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.security.crypto)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.moshi)
    ksp(libs.moshi.codegen)
    implementation(libs.okhttp.logging)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)
    implementation(libs.media3.transformer)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coil.compose)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)

    implementation(libs.haze)

    implementation(libs.kotlinx.coroutines.android)
}

// Do not produce a distributable release without the official signing credentials.
tasks.configureEach {
    if (name == "packageRelease" || name == "bundleRelease") {
        doFirst { check(hasPermanentSigning) { "Permanent AZ Music signing credentials required for release." } }
    }
}
