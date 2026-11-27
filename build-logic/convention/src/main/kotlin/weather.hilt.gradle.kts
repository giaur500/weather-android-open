import emsoft.weather.buildlogic.catalog
import emsoft.weather.buildlogic.lib

// Hilt przez KSP. W modułach Androida dochodzi wtyczka Gradle Hilta, w modułach JVM wystarcza hilt-core.
plugins {
    id("com.google.devtools.ksp")
}

pluginManager.withPlugin("com.android.base") {
    pluginManager.apply("com.google.dagger.hilt.android")
    dependencies.add("implementation", catalog.lib("hilt-android"))
}

pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
    dependencies.add("implementation", catalog.lib("hilt-core"))
}

dependencies.add("ksp", catalog.lib("hilt-compiler"))
