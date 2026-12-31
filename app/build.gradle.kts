import java.time.Instant

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val releaseStoreFile = System.getenv("LAMPAN_RELEASE_STORE_FILE")
val releaseStorePassword = System.getenv("LAMPAN_RELEASE_STORE_PASSWORD")
val sourceRevisionEpoch = providers.environmentVariable("SOURCE_DATE_EPOCH")
    .orElse(
        providers.exec {
            commandLine("git", "log", "-1", "--format=%ct")
            isIgnoreExitValue = true
        }.standardOutput.asText.map(String::trim),
    )
    .getOrElse("")
    .toLongOrNull()
val lampanSourceRevisionUtc = sourceRevisionEpoch
    ?.let(Instant::ofEpochSecond)
    ?.toString()
    ?: "unknown"
val releaseSigningValues = listOf(releaseStoreFile, releaseStorePassword)
if (releaseSigningValues.any { !it.isNullOrBlank() } &&
    releaseSigningValues.any { it.isNullOrBlank() }
) {
    throw GradleException("Lampan release signing configuration is incomplete")
}

android {
    namespace = "com.egron.lampan"
    compileSdk = 36
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.egron.lampan"
        minSdk = 29
        targetSdk = 36
        versionCode = 35
        versionName = "0.9.0"
        buildConfigField(
            "String",
            "SOURCE_REVISION_TIME_UTC",
            "\"$lampanSourceRevisionUtc\"",
        )

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "features"
    productFlavors {
        create("standard") {
            dimension = "features"
            buildConfigField("boolean", "NOW_PLAYING_ENABLED", "false")
        }
        create("nowPlaying") {
            dimension = "features"
            buildConfigField("boolean", "NOW_PLAYING_ENABLED", "true")
        }
    }

    signingConfigs {
        if (releaseStoreFile != null && releaseStorePassword != null) {
            create("lampanRelease") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = "lampan"
                keyPassword = releaseStorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("lampanRelease")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

// AGP requests the unpublished compose-group-mapping:2.2.10 artifact.
// Disable optional Compose stack-trace mapping while retaining R8 optimization.
composeCompiler {
    includeComposeMappingFile.set(false)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.palette)
    implementation(libs.bouncycastle.prov)
//    implementation('org.bouncycastle:bcprov-jdk15on:1.70')
    implementation("com.googlecode.plist:dd-plist:1.32.0")
    
    testImplementation(libs.junit)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.vintage.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}
