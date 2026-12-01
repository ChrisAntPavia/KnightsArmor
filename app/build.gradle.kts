import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// The Maps API key lives in local.properties (gitignored) so it never reaches GitHub.
// A missing key still builds; the map just stays blank.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.example.knightsarmor"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.knightsarmor"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["MAPS_API_KEY"] = localProperties.getProperty("MAPS_API_KEY", "")
    }

    buildFeatures { buildConfig = true }
    buildTypes {
        // Shared report server (server/reports.py). 10.0.2.2 is the computer running the emulator;
        // override with reportServerUrl in your Gradle properties for a real phone.
        val endpoint = providers.gradleProperty("reportServerUrl")
        fun endpointField(url: String) = "\"" + URI(url).toASCIIString() + "\""
        debug {
            buildConfigField("String", "REPORT_SERVER", endpointField(endpoint.getOrElse("http://10.0.2.2:8765")))
        }
        release {
            buildConfigField("String", "REPORT_SERVER", endpointField(endpoint.getOrElse("")))
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)
    testImplementation(libs.junit)
    // Android's built-in org.json is stubbed out in JVM unit tests
    testImplementation(libs.json)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}