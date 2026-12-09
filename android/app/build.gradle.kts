plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "tw.bandlink"

    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        applicationId = "tw.bandlink"
        minSdk = 31
        targetSdk = 36
        versionCode = 30
        versionName = "8.5"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":proto"))
    implementation(libs.bouncycastle.prov)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
