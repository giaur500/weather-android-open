import emsoft.weather.buildlogic.addUnitTestDependencies
import emsoft.weather.buildlogic.catalog
import emsoft.weather.buildlogic.configureKotlinJvmToolchain
import emsoft.weather.buildlogic.lib

// Moduł czystego Kotlina/JVM: bez Androida, testy uruchamiane bez emulatora i Robolectrica.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

configureKotlinJvmToolchain()

dependencies {
    add("implementation", catalog.lib("kotlinx-coroutines-core"))
}

addUnitTestDependencies()
