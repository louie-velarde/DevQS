plugins {
    alias(libs.plugins.android.application)
}

android {
    enableKotlin = false
    namespace = "me.velc.devqs"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "me.velc.devqs"
        minSdk = 26
        versionCode = 6
        versionName = "1.3.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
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
    implementation(libs.annotation)
    implementation(libs.shizuku.api)
}