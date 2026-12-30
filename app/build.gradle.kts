import com.android.build.gradle.internal.cxx.configure.gradleLocalProperties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.serialization)
    alias(libs.plugins.google.services)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.ksp)
}

fun String?.asBuildConfigString() = this?.let { "\"$it\"" } ?: "null"

ktlint {
    version.set("2.0.0")
}

android {
    namespace = "friendly.android"

    defaultConfig {
        applicationId = "friendly.android"
        minSdk = 29
        targetSdk = 37
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        versionCode = 5
        versionName = "1.0"

        val ota = providers.gradleProperty("ota").orNull ?: "none"
        val buildNumber = providers.gradleProperty("buildNumber").orNull
            ?.toIntOrNull()
        val commit = providers.environmentVariable("GITHUB_SHA").orNull
        val appVersion = providers.gradleProperty("appVersion").orNull

        buildConfigField("String", "OTA", ota.asBuildConfigString())
        buildConfigField(
            "Integer",
            "BUILD_NUMBER",
            buildNumber?.toString() ?: "null",
        )
        buildConfigField("String", "COMMIT", commit.asBuildConfigString())
        buildConfigField("String", "VERSION", appVersion.asBuildConfigString())
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("keystore.jks")

            val localProperties =
                gradleLocalProperties(rootProject.projectDir, providers)

            storePassword = localProperties.getProperty("keystorePassword")
                ?: System.getenv("KEYSTORE_PASSWORD")
            keyAlias = localProperties.getProperty("keystoreKeyAlias")
                ?: System.getenv("KEYSTORE_KEY_ALIAS")
            keyPassword = localProperties.getProperty("keystoreKeyPassword")
                ?: System.getenv("KEYSTORE_KEY_PASSWORD")
        }
    }

    buildTypes {
        create("nightly") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            isDebuggable = true
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-unobfuscated.pro",
            )
        }

        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    flavorDimensions += "distribution"

    productFlavors {
        create("play") {
            dimension = "distribution"
        }
        create("standalone") {
            dimension = "distribution"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        freeCompilerArgs.add("-Xcontext-sensitive-resolution")
        optIn.add("kotlin.time.ExperimentalTime")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add(
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

dependencies {
    // Will use alpha version till the material3-expressive release
    implementation(platform(libs.firebase.bom))
    implementation(platform(libs.androidx.compose.bom.alpha))
    implementation(libs.firebase.messaging)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.molecule)
    implementation(libs.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor)
    implementation(libs.androidx.exifinterface)
    implementation(libs.zxing.core)
    implementation(libs.alexzhirkevich.qrose)
    implementation(libs.ktor.logging)
    implementation(libs.ktor.cio)
    implementation(libs.ktor.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.kotlinx.datetime)

    implementation(libs.androidx.work)

    implementation(libs.friendly.sdk)
    implementation(projects.cards)
    implementation(projects.query)

    implementation(libs.mikepenz.markdown)
    implementation(libs.mikepenz.markdown.m3)
    implementation(libs.mikepenz.markdown.coil3)
    implementation(libs.mikepenz.markdown.code)

    implementation(libs.snipme.highlights)

    ksp(libs.room.compiler)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.room.paging)

    implementation(libs.paging.common)
    implementation(libs.paging.compose)

    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.haze.blur.materials)
    implementation(libs.haze.glass)
}
