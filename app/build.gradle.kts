plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.kitsuri.pelauncher"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.kitsuri.pelauncher"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.26.60.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    packaging {
        jniLibs.useLegacyPackaging = true
        resources.excludes.addAll(
            setOf(
                "DebugProbesKt.bin"
            )
        )
        resources.pickFirsts.addAll(
            setOf(
                "META-INF/INDEX.LIST",
                "META-INF/DEPENDENCIES"
            )
        )
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)
    implementation(project(":minecraft"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.apk.parser)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.conscrypt.android)
    implementation(libs.androidx.games.activity.v122)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation("com.github.RaphiMC:MinecraftAuth:main-SNAPSHOT")
    implementation("com.google.code.gson:gson:2.11.0")
}

