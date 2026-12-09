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
        versionCode = 29
        versionName = "8.4"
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
