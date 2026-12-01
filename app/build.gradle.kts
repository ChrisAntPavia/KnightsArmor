import java.net.URI

plugins {
    alias(libs.plugins.android.application)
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
    }

    buildFeatures { buildConfig = true }
    buildTypes {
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
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}