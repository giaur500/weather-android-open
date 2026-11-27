import com.android.build.api.dsl.ApplicationExtension
import emsoft.weather.buildlogic.COMPILE_SDK
import emsoft.weather.buildlogic.MIN_SDK
import emsoft.weather.buildlogic.TARGET_SDK
import emsoft.weather.buildlogic.addComposeDependencies
import emsoft.weather.buildlogic.addUnitTestDependencies
import emsoft.weather.buildlogic.configureComposeCompiler
import emsoft.weather.buildlogic.configureKotlinJvmToolchain

// Moduł aplikacji: Compose, wspólne ustawienia SDK i testów.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

extensions.configure<ApplicationExtension> {
    compileSdk = COMPILE_SDK

    defaultConfig {
        minSdk = MIN_SDK
        targetSdk = TARGET_SDK
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

configureKotlinJvmToolchain()
configureComposeCompiler()
addComposeDependencies()
addUnitTestDependencies()
