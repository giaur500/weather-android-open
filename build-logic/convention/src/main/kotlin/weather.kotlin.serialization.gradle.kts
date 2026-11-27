import emsoft.weather.buildlogic.catalog
import emsoft.weather.buildlogic.lib

// kotlinx.serialization: wtyczka kompilatora + biblioteka JSON.
plugins {
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies.add("implementation", catalog.lib("kotlinx-serialization-json"))
