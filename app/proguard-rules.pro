# Reguły R8/ProGuard dla aplikacji Pogoda.
# Większość bibliotek (Hilt, Room, Retrofit, OkHttp, kotlinx.serialization, Lifecycle, Compose)
# dostarcza własne reguły konsumenckie; tutaj dopisujemy to, czego R8 w trybie pełnym
# potrzebuje dla naszego kodu.

# Navigation 3 (rememberNavBackStack): klucze NavKey są serializowane polimorficznie
# przy obrocie ekranu i odtwarzaniu procesu (zapis pełnej nazwy klasy w SavedState oraz
# refleksyjne wyszukiwanie Companion.serializer() / INSTANCE przez kotlinx.serialization).
-keep class * implements androidx.navigation3.runtime.NavKey { *; }
-keep class emsoft.weather.feature.**.*Key$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}
-keep class emsoft.weather.feature.**.*Key$$serializer { *; }

# Wyliczenia serializowane po nazwie (MetricKey w SavedState, StoredSettings w DataStore).
-keep enum emsoft.weather.core.ui.model.MetricKind { *; }
-keep enum emsoft.weather.core.domain.model.HourlyRange { *; }
-keep enum emsoft.weather.core.domain.model.UnitSystem { *; }
-keep enum emsoft.weather.core.domain.model.ThemeMode { *; }
-keep enum emsoft.weather.core.domain.model.WeatherMapLayer { *; }

# Czytelne numery linii w logach awarii przy zachowaniu zwięzłej nazwy pliku źródłowego.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
