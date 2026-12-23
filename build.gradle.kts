import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Optional stable signing key (keystore.properties is written by CI from GitHub secrets).
// Without it the release APK is signed with the debug key, which is fine for sideloading.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties()
if (keystorePropsFile.exists()) {
    keystoreProps.load(FileInputStream(keystorePropsFile))
}

// Hand tracking (Vision) adds about 16 MB. Build without it with:  gradle assembleFullRelease -Pvision=false
val withVision = (project.findProperty("vision") as String? ?: "true") != "false"

android {
    namespace = "com.shery.leo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shery.leo"
        minSdk = 26
        targetSdk = 34
        versionCode = 23
        versionName = "9.5.2"
        // Only 64-bit phones: keeps the APK small (ML Kit ships native code for each ABI).
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // Two editions from one code base: "full" (website/APK, everything) and "lite" (Play Store style:
    // calm themes only).
    flavorDimensions += "edition"
    productFlavors {
        create("full") {
            dimension = "edition"
            buildConfigField("boolean", "FULL", "true")
        }
        create("lite") {
            dimension = "edition"
            applicationIdSuffix = ".lite"
            versionNameSuffix = "-lite"
            buildConfigField("boolean", "FULL", "false")
        }
    }

    // Real hand tracking only in the full edition with Vision; every other build gets a do-nothing version.
    sourceSets {
        getByName("full").java.srcDir(if (withVision) "src/visionReal/java" else "src/visionStub/java")
        getByName("lite").java.srcDir("src/visionStub/java")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("sigma") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("password")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("password")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystorePropsFile.exists()) {
                signingConfigs.getByName("sigma")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // App lock (fingerprint, face or phone PIN), owner face check and Guard mode.
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:face-detection:16.1.6")
    testImplementation("junit:junit:4.13.2")
    // The real org.json: the one inside android.jar does nothing in unit tests.
    testImplementation("org.json:json:20240303")
    // Hand tracking (the model itself is downloaded later, only when the user asks for it): full edition only.
    if (withVision) "fullImplementation"("com.google.mediapipe:tasks-vision:0.10.14")
}
