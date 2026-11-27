// Wtyczki (AGP, Kotlin, KSP, Hilt, Room) trafiają na ścieżkę klas przez build-logic;
// moduły stosują wyłącznie wtyczki konwencji `weather.*` z build-logic/convention.
plugins {
    id("weather.plugins")
}
