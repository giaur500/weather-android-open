import androidx.room.gradle.RoomExtension
import emsoft.weather.buildlogic.catalog
import emsoft.weather.buildlogic.lib

// Room przez KSP; schematy bazy trafiają do katalogu `schemas` modułu.
plugins {
    id("com.google.devtools.ksp")
    id("androidx.room")
}

extensions.configure<RoomExtension> {
    schemaDirectory("$projectDir/schemas")
}

dependencies.add("implementation", catalog.lib("androidx-room-runtime"))
dependencies.add("ksp", catalog.lib("androidx-room-compiler"))
