import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Volvo developer portal credentials: put them in local.properties (never committed), as
// volvo.clientId, volvo.clientSecret and volvo.apiKey. See the README.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun volvoValue(name: String): String =
    (localProperties.getProperty("volvo.$name") ?: providers.gradleProperty("volvo.$name").orNull ?: "")
        .replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.jesusm.volcontroller"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.jesusm.volcontroller"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "VOLVO_CLIENT_ID", "\"${volvoValue("clientId")}\"")
        buildConfigField("String", "VOLVO_CLIENT_SECRET", "\"${volvoValue("clientSecret")}\"")
        buildConfigField("String", "VOLVO_API_KEY", "\"${volvoValue("apiKey")}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}
