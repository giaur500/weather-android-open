# Pogoda — otwarta aplikacja Android

Aplikacja pogodowa w Jetpack Compose z wbudowanym otwartym źródłem danych **Open-Meteo** (CC BY 4.0, bez klucza API) oraz wbudowanym silnikiem zewnętrznych wtyczek dostawców pogody (`.wplug` / QuickJS), do którego dołączono kompletną wtyczkę demonstracyjną offline ([`tools/plugins/demo/`](tools/plugins/demo/)).

## Co potrafi

| Ekran | Zawartość |
|---|---|
| **Lista lokalizacji** | aktualna lokalizacja z urządzenia i zapisane miejscowości: warunki, maksimum i minimum doby, temperatura, pasek ostrzeżeń; dla miejsc nieobsługiwanych przez wybrane źródło danych — wyszarzona, nieklikalna karta „Brak danych”; przycisk szukania, wejście do ustawień |
| **Szukanie** | wyszukiwarka miejscowości działająca w trakcie pisania; stuknięcie wyniku pokazuje jego prognozę bez zapisywania, a przycisk „+” przy wyniku dodaje miejscowość do listy |
| **Szczegóły** | animowane tło nieba dobrane do pogody i pory doby (deszcz, śnieg, mgła, burza, gwiazdy, chmury), warunki bieżące („Stan na:”), karty ostrzeżeń pogodowych i komentarza synoptyka, kafelek „Nadchodzące zmiany”, prognoza godzinowa (kwadranse i godziny, z przełącznikiem temperatury powietrza i gruntu min/śr./max, gdy dostawca je udostępnia), prognoza wielodniowa, kafelki (opady, wiatr, słońce, indeks UV, jakość powietrza, widoczność, wilgotność z punktem rosy, ciśnienie zredukowane i na poziomie gruntu) oraz podgląd mapy (dla dostawców z warstwami mapy) |
| **Prognoza wielodniowa** | wszystkie dni podawane przez źródło danych (do 15 dni): wybór dnia, jego godziny i kafelki |
| **Godzina po godzinie** | szczegółowy wykres jednej miary: wiatr (z porywami), opady, indeks UV, wilgotność (z punktem rosy), ciśnienie (z ciśnieniem stacyjnym) albo widoczność |
| **Wschód i zachód słońca** | droga słońca, kąt elewacji, długość dnia i nocy oraz godziny świtu, wschodu, południa słonecznego, zachodu i zmierzchu wybranego dnia |
| **Jakość powietrza** | skala EAQI / kategoryczna, główne zanieczyszczenie oraz opisy dla populacji ogólnej i osób wrażliwych |
| **Mapa pogodowa** | pełnoekranowa mapa wektorowa MapLibre z nakładką kafelków pogodowych, osią czasu (obserwacje i prognoza), przełącznikiem warstw i legendą (aktywna dla źródeł udostępniających warstwy mapy, np. zewnętrznej wtyczki `demo`) |
| **Ustawienia** | jednostki (według regionu, metryczne, imperialne), wybór, konfiguracja i import zewnętrznych źródeł danych (`.wplug`), motyw (zgodny z systemem, jasny, ciemny) oraz skalowanie interfejsu (80–150%) |

Motyw aplikacji wybiera się w ustawieniach (domyślnie zgodny z systemem). W jasnym motywie ekrany
lokalizacji zależą od pory doby **w miejscu prognozy** — nocą ciemne, w dzień jasne — więc o tej
samej porze jedno miasto wygląda nocnie, a drugie dziennie. W ciemnym motywie są ciemne zawsze:
za dnia niebo jest przyciemnione, a karty ciemne, bez jaskrawego okna. Skalowanie interfejsu działa
jak zmiana DPI w systemie, ale tylko dla aplikacji: gęstość ekranu mnożona przez wybraną skalę
obejmuje każdy rozmiar i każdą czcionkę. Język danych pogodowych (opisy warunków, nazwy miejsc)
jest zawsze językiem systemu.

Ekrany zmieniają się od razu, bez animacji — w obie strony i także przy geście „wstecz”. Listę
i szczegóły odświeża się pociągnięciem w dół, a zapisaną lokalizację usuwa przesunięciem karty w lewo
albo w prawo — pod kartą pojawia się kosz, a komunikat po usunięciu przez 4 sekundy pozwala je cofnąć.
Kolejność zapisanych zmienia się przeciągnięciem po przytrzymaniu karty (czytniki ekranu mają w zamian
czynności „Przenieś wyżej” i „Przenieś niżej”).

**Start.** Uruchomiona od zera aplikacja od razu pokazuje szczegóły aktualnej lokalizacji — zapamiętanej
przy poprzednim ustalaniu pozycji, o ile aplikacja wciąż ma uprawnienie do lokalizacji, a aktywny
dostawca obsługuje prognozę po współrzędnych. Lista leży pod spodem, więc „wstecz” prowadzi na nią.
Bez aktualnej lokalizacji aplikacja zaczyna od listy.

**Skróty ikony.** Po przytrzymaniu ikony aplikacji launcher pokazuje skróty do zapisanych lokalizacji
w kolejności z listy. Skrót otwiera od razu szczegóły wybranej lokalizacji (bez tworzenia drugiej
instancji aktywności) i aktualizuje się automatycznie przy zmianach listy.

Wszystkie grafiki są własne i odtwarzalne ze skryptu (patrz [Grafiki](#grafiki)), a czcionka jest
systemowa.

## Założenia

1. **GUI jest niezależne od backendu.** Moduły ekranów znają tylko domenę (modele i interfejsy)
   oraz warstwę prezentacji. Nie mogą sięgnąć po kod sieciowy, bazę ani lokalizację urządzenia —
   taka zależność przerywa budowanie (`forbidProjectDependencies`).
2. **Wszystko jest testowalne bez urządzenia.** Wbudowany backend to czysty Kotlin/JVM, silnik
   wtyczek uruchamia prawdziwy QuickJS na JVM, a ekrany testuje się na JVM z gotowym stanem.
3. **Otwarty kontrakt dostawców.** Aplikacja działa od razu na otwartym **Open-Meteo**, a nowe
   źródła można dodawać zarówno jako moduły Kotlin/JVM (`:backend:*`), jak i instalować w runtime
   z plików `.wplug` (JavaScript / QuickJS).

## Architektura

```text
:app ─────────────────────── kompozycja: Hilt, nawigacja, rejestracja backendu i silnika .wplug
 ├─ :feature:locations ─┐
 ├─ :feature:forecast   │
 ├─ :feature:daily      ├──► :core:ui ──► :core:designsystem    motyw, ikony, tła, kształty
 ├─ :feature:metric     │       └──────► :core:domain           modele, porty, przypadki użycia ◄──┐
 ├─ :feature:sun        │                                                                          │
 ├─ :feature:airquality │                                                                          │
 ├─ :feature:map ───────┼──► :core:map ──► :core:backend-api    kontrakt wtyczek (SPI) ◄───────────┤
 ├─ :feature:settings ──┘                                                                          │
 ├─ :core:data ───────────► :core:backend-api (orkiestracja, rejestr aktywnej wtyczki, delegacja)  │
 ├─ :core:storage ────────► :core:data, :core:backend-api (Room + DataStore)                       │
 ├─ :core:location ───────► :core:data (Android LocationManager, bez Google Play Services)         │
 ├─ :core:plugin-quickjs ─► :core:backend-api, :core:domain (silnik zewnętrznych wtyczek .wplug)   │
 └─ :backend:openmeteo ───► :core:backend-api, :core:domain (czysty Kotlin/JVM, Open-Meteo) ───────┘
```

| Moduł | Rodzaj | Zawartość |
|---|---|---|
| `core:domain` | Kotlin/JVM | modele prognozy (`WeatherCondition`, `Forecast`, `SynopticCommentary`), porty repozytoriów (w tym `BackendRepository`), schemat konfiguracji wtyczek, wykrywanie trendów (`ForecastTrends`), przypadki użycia |
| `core:backend-api` | Kotlin/JVM | jednolity kontrakt wtyczek (`WeatherBackendPlugin`, `ForecastBackend`, `GeocodingBackend`, `RadarMapBackend`, `TileHttpRule`, `SingleEndpointForecastBackend`, `CustomBackendLoader`, izolowane `BackendEnvironment`) |
| `core:plugin-quickjs` | Android / JVM | silnik zewnętrznych wtyczek dostawców w JavaScript (QuickJS): walidator paczek `.wplug`/`.zip`, obsługa modułów ES6, piaskownica sieciowa OkHttp (`allowedHosts` + ochrona SSRF) i adapter `QuickJsBackendPlugin` |
| `backend:openmeteo` | Kotlin/JVM | wbudowana wtyczka **Open-Meteo** (CC BY 4.0, bez klucza): klient OkHttp (`forecast`, `minutely_15`, `air-quality` EAQI, `geocoding`), mapery WMO i lokalna astronomia NOAA (bez Androida, Hilta i KSP) |
| `core:data` | Kotlin/JVM | rejestr aktywnej wtyczki (`WeatherBackendRegistry`) i repozytoria delegujące do SPI (bez zależności od konkretnych dostawców ani HTTP) |
| `core:storage` | Android | Room (cache odpowiedzi partycjonowany po `backend_id`), DataStore (ustawienia, lokalizacje z `providerKeys`, konfiguracje i stan roboczy wtyczek) |
| `core:location` | Android | pozycja urządzenia dla „aktualnej lokalizacji” (systemowy `LocationManager`) |
| `core:data-fake` | Kotlin/JVM | atrapy repozytoriów i przykładowe modele — wyłącznie dla testów (`testImplementation`) |
| `core:designsystem` | Android + Compose | paleta, typografia, ikony warunków i interfejsu, tła nieba, kształty kafelków |
| `core:ui` | Android + Compose | warstwa prezentacji wspólna dla ekranów: formatowanie, modele UI, mapowanie domeny na modele UI, karty i kafelki, źródło stanu ekranów lokalizacji |
| `core:map` | Android + Compose | silnik map wektorowych MapLibre + generyczny `MapTileInterceptor` sterowany `TileHttpRule` z wtyczek |
| `core:testing` | Kotlin/JVM | reguła dyspozytora i zegar testowy |
| `feature:locations` | Android + Compose | lista lokalizacji i wyszukiwarka; przestawianie kart — biblioteka [Reorderable](https://github.com/Calvin-LL/Reorderable) (Apache 2.0) |
| `feature:forecast` | Android + Compose | szczegóły prognozy z dynamiczną atrybucją i obsługą niepełnych danych (*graceful degradation*) |
| `feature:daily` | Android + Compose | prognoza wielodniowa |
| `feature:metric` | Android + Compose | ekran „godzina po godzinie” |
| `feature:sun` | Android + Compose | ekran „Wschód i zachód słońca” |
| `feature:airquality` | Android + Compose | ekran „Jakość powietrza” |
| `feature:map` | Android + Compose | pełnoekranowa mapa pogodowa z generyczną legendą (`MapLegendSpec`) i dynamiczną listą warstw |
| `feature:settings` | Android + Compose | ustawienia, sekcja „Źródło danych” (wbudowane i niestandardowe `.wplug`) oraz generyczny ekran konfiguracji dostawcy (`BackendConfigScreen`) |
| `app` | Android | aktywność, nawigacja, skróty ikony aplikacji, konfiguracja budowania w Gradle |

Reguły granic zależności:

- `core:domain` i `core:backend-api` nie zależą od Androida ani od bibliotek sieciowych.
- Wtyczki `:backend:*` to czysty Kotlin/JVM (bez Androida, Hilta i KSP), zależny wyłącznie od `:core:domain` i `:core:backend-api`.
- `core:data`, `core:ui`, `core:map`, `core:storage`, `core:location` i `feature:*` nie mogą zależeć od żadnego modułu `:backend:*` — pilnuje tego `forbidProjectDependencies` w `build-logic`.
- `app` ma pojedynczy domyślny wariant budowania (`debug` / `release`) z wbudowanym dostawcą `:backend:openmeteo` oraz włączonym silnikiem zewnętrznych wtyczek `.wplug`.

### Przełączniki kompilacji w Gradle

Konfigurację wygenerowanej klasy `RegisteredBackends` w `app/build.gradle.kts` można opcjonalnie dostosować właściwościami `-P` (albo w `local.properties` / `gradle.properties`):

```bash
# Domyślne budowanie (wbudowany Open-Meteo + silnik zewnętrznych wtyczek .wplug):
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease

# Zablokowanie edycji konfiguracji dostawców w Ustawieniach (zostaje samo przełączanie źródeł):
./gradlew :app:assembleDebug -Pweather.allowBackendConfigEdit=false

# Wyłączenie silnika zewnętrznych wtyczek (.wplug / QuickJS):
./gradlew :app:assembleDebug -Pweather.enableCustomBackends=false
```

### Warstwa UI

- **Jednokierunkowy przepływ danych.** `ViewModel` wystawia jeden `StateFlow<UiState>`, zdarzenia
  przychodzą jako wywołania metod, ekran odbiera stan przez `collectAsStateWithLifecycle`.
- **`Route` i `Screen`.** `Route` pobiera `ViewModel`, bezstanowy `Screen(uiState, …lambdy)` tylko
  rysuje. Podglądy i testy ekranów nie potrzebują więc niczego poza stanem.
- **`UiState` to model prezentacji z gotowymi napisami.** Kompozycje nie importują modeli domeny.
  Zamianą domeny na napisy zajmuje się `core:ui`: `WeatherFormatter` (jednostki, liczby, daty
  i godziny według języka i ustawień) oraz `WeatherUiMapper` (godziny, dni, kafelki, serie miar,
  ikona i scena nieba dla `WeatherCondition`). Obie klasy są czyste — testuje się je na JVM.
- **Wspólne źródło stanu ekranów lokalizacji.** Szczegóły, prognoza wielodniowa oraz ekrany
  godzinowy i słońca pokazują tę samą prognozę, więc korzystają z jednego `ForecastFeed`: obserwuje
  cache, odświeża oszczędnie przy każdym wejściu na ekran i w całości na życzenie, zgłasza błędy.
- **Nawigacja Navigation 3.** Klucze (`ForecastKey(locationId)`, `DailyKey(locationId, date)`,
  `MetricKey(locationId, metric, date)`, `SunKey(locationId, date)`, …) i funkcje `…Entry()` są
  w modułach ekranów, a stos i przejścia między ekranami w `app`, więc ekrany nie zależą od
  siebie nawzajem. `ViewModel` dostaje klucz przez wstrzykiwanie wspomagane Hilta.
- **Układ adaptacyjny.** Siatka kafelków i lista lokalizacji dokładają kolumny na szerszych
  ekranach, a treść ekranów lokalizacji ma ograniczoną szerokość.

## Dodawanie nowego wbudowanego backendu (Kotlin/JVM)

Każdy wbudowany dostawca to niezależny moduł Kotlin/JVM w katalogu `backend/<id>/` (bez Androida,
Hilta i KSP), komunikujący się z aplikacją wyłącznie przez kontrakt `:core:backend-api` oraz modele
z `:core:domain`. Pełnym wzorcem produkcyjnym jest [`OpenMeteoBackendPlugin.kt`](backend/openmeteo/src/main/kotlin/emsoft/weather/backend/openmeteo/OpenMeteoBackendPlugin.kt)
oraz [`OpenMeteoDefaults.kt`](backend/openmeteo/src/main/kotlin/emsoft/weather/backend/openmeteo/OpenMeteoDefaults.kt).

### Kontrakt `WeatherBackendPlugin`

1. **Publiczny obiekt fabryki** wystawia:
   - `val ID: BackendId` — stabilny, unikalny identyfikator wtyczki (np. `BackendId("openmeteo")`),
   - `val DESCRIPTOR: BackendDescriptor` — nazwa wyświetlana, opis (`LocalizedText`), atrybucja
     (`BackendAttribution`), deklaracja możliwości (`BackendCapabilities`) i schemat formularza
     (`BackendConfigSchema`),
   - `fun create(environment: BackendEnvironment): WeatherBackendPlugin` — fabryka instancji
     z odizolowanym środowiskiem (`cache`, `config`, `state`, `clock`, dyspozytory).
2. **Wymagane i opcjonalne porty:**

| Element | Wymagany? | Rola i zachowanie aplikacji przy braku |
|---|---|---|
| `descriptor: BackendDescriptor` | **Tak** | Nazwa, opis, atrybucja („Zobacz źródło”), możliwości (`BackendCapabilities`) i schemat formularza (`BackendConfigSchema`). |
| `forecast: ForecastBackend` | **Tak** | `observeForecast(query): Flow<Forecast?>` (odczyt z `cache`) oraz `refresh(query, mode): RefreshOutcome`. Dla prostych 1-endpointowych API z TTL można użyć `SingleEndpointForecastBackend`. |
| `geocoding: GeocodingBackend?` | Opcjonalny (`null`) | `search(query, languageTag)` i `reverseGeocode(geocode, languageTag)`. |
| `radar: RadarMapBackend?` | Opcjonalny (`null`) | `supportedLayers`, opcjonalna reguła `tileHttpRule: TileHttpRule?`, `legend(layer): MapLegendSpec?` oraz `loadTimeline(...)`. Gdy `null` lub `mapLayers` puste, kafelek mapy jest ukrywany. |
| `configSchema: BackendConfigSchema` + `validateConfig(values)` | Opcjonalny (`Empty`) | Deklaratywna lista pól (`ConfigField.Text`, `Toggle`, `Select`, `Notice`) renderowana przez `BackendConfigScreen`. |
| `supportsConnectionTest` + `testConnection(values)` | Opcjonalny (`false`) | Przycisk „Sprawdź połączenie” na ekranie konfiguracji. |
| `forecastUrl(location, languageTag)` | Opcjonalny | Adres strony WWW źródła dla danej lokalizacji. |

3. **Rejestracja nowego modułu:** dodaj `include(":backend:<id>")` w `settings.gradle.kts`, dopisz
   wpis w `availableBackends` w `app/build.gradle.kts` i wskaż listę przez `-Pweather.backends=openmeteo,<id>`
   (albo w `defaultIds`).

## Zewnętrzne wtyczki dostawców (`.wplug` / QuickJS)

Aplikacja pozwala instalować dodatkowych dostawców pogody bez rekompilacji APK — z poziomu
**Ustawienia → Źródło danych → Niestandardowe → Dodaj źródło z pliku**:

- **Jednorazowy import:** paczka `.wplug` (`.zip`, do 2 MB) jest kopiowana do prywatnego katalogu
  aplikacji (`noBackupFilesDir/custom_backends/`).
- **Dwie oddzielne sekcje:** **Wbudowane** (nieusuwalne) oraz **Niestandardowe** (każdy wpis
  pokazuje wersję `vX.Y.Z` i ikonę kosza). Usunięcie aktualnie aktywnego dostawcy jest zablokowane.
- **Obsługa wersji:** identyfikator wewnętrzny to `custom:<id>@<version>` (nie koliduje z wbudowanymi).
  Inna wersja dodaje się obok; nadpisanie tej samej wersji **zachowuje konfigurację użytkownika**
  (czyszcząc tylko cache prognoz).
- **Piaskownica:** skrypt działa w QuickJS z limitem 16 MB pamięci, 1 MB stosu i 15 s timeoutu;
  ruch sieciowy dopuszcza wyłącznie `https://` na hosty z `allowedHosts` (z blokadą prywatnych/lokalnych
  IP i przekierowań poza `allowedHosts`). Odczyt cache (`observeForecast`) działa w czystym Kotlinie
  bez wybudzania QuickJS.

### Format paczki `.wplug`

Paczka to archiwum ZIP zawierające `manifest.json`, opcjonalny `defaults.json` oraz punkt wejścia
wskazany w `entry` (domyślnie `plugin.js`) wraz z modułami `.js`/`.mjs`:

- **`manifest.json`**: `pluginApiVersion: 1`, `id`, `version`, `displayName`, `attribution`,
  `entry`, `allowedHosts`, `capabilities`, opcjonalne `configSchema`, `supportsConnectionTest`,
  `forecastUrlTemplate`, `radar` (`tileHttpRule`, `legends`).
- **`defaults.json`** *(opcjonalny)*: `{ "allowUserEdit": true|false, "values": { ... } }` —
  ustawia domyślne wartości pól formularza i udostępnia wszystkie wpisy w JS jako niemutowalny obiekt `host.defaults`.
- **Moduły ES6 (`import` / `export default`)**: punkt wejścia eksportuje obiekt
  `{ refreshForecast, searchLocations?, reverseGeocode?, loadRadarTimeline?, testConnection? }`.
- **Host API w JS**: `host.defaults`, `host.http.get(url, headers?)`,
  `host.http.request({ method, url, headers, body })`, `host.config.read()`,
  `host.state.read/write/remove(...)`, `host.nowEpochMs()`, `host.error(code, message, httpCode?)`.

### Dołączona wtyczka demonstracyjna (`tools/plugins/demo/`)

W katalogu [`tools/plugins/demo/`](tools/plugins/demo/) znajduje się kompletna, działająca w 100%
**offline** wtyczka demonstracyjna (`Demo (offline)`, `custom:demo@1.0.0`), która stanowi zarówno
referencyjny przykład pisania modułowej wtyczki `.wplug`, jak i narzędzie do pełnego przeglądu GUI
aplikacji bez dostępu do sieci:

- **8 największych polskich miast** (`Warszawa`, `Białystok`, `Wrocław`, `Poznań`, `Łódź`,
  `Szczecin`, `Kraków`, `Gdańsk`) oraz miasta w innych strefach czasowych — każde z odmiennym
  profilem pogodowym;
- **Pełne pokrycie pól GUI:** 15 dni z `DayPart` i fazami księżyca, do 360 godzin i 28 kwadransów,
  temperatury gruntu (`min` / `śr.` / `max`), ciśnienie zredukowane i na poziomie gruntu, wszystkie
  8 kafelków i 6 ekranów miar, jakość powietrza (`EAQI` / `US_EPA`), świt/zmierzch/południe słoneczne,
  ostrzeżenia wszystkich stopni, wieloakapitowy komentarz synoptyka, 14 wzorników scen nieba
  (dzień/noc), 10 wzorników trendów „Nadchodzące zmiany” oraz specjalna lokalizacja
  `Biegun Południowy (brak danych)` testująca obsługę `LOCATION_NOT_SUPPORTED`;
- **11 warstw mapy** z dwujęzycznymi legendami (PL/EN, metryczne i imperialne) i offline'ową regułą
  kafelków (`demo.invalid`, `shortCircuitNoContent: true`);
- **Wszystkie 4 typy pól konfiguracji** (`notice`, `select`, `toggle`, `text` z walidacją regex
  i `secret: true`) oraz `testConnection` (sukces + symulowane błędy dla tokenów `invalid`, `offline`, `server`).

### Budowanie wtyczek `.wplug`

**Przez Gradle** (wtyczka konwencji `weather.plugins`, deterministyczny wynik w `build/plugins/`):

```bash
# Lista zadań wtyczek:
./gradlew tasks --group="weather plugins"

# Spakowanie wtyczki demo (wynik: build/plugins/demo-1.0.0.wplug):
./gradlew packageDemoPlugin

# Spakowanie wszystkich wtyczek z tools/plugins/:
./gradlew packageAllPlugins

# Spakowanie wszystkich wtyczek + uruchomienie testów silnika QuickJS:
./gradlew verifyPlugins

# Spakowanie własnego katalogu wtyczki spoza tools/plugins/:
./gradlew packageCustomPlugin -Pplugin.dir=/sciezka/do/mojej-wtyczki
```

Dostępne parametry nadpisywania (`-P`): `-Pplugin.version`, `-Pplugin.displayName`,
`-Pplugin.defaults`, `-Pplugin.allowUserEdit=true|false`, `-Pplugin.apiKey`, `-Pplugin.out`,
`-Pplugin.dir`.

**Alternatywnie przez `make` (bez Gradle, wymaga `make` i `python3`):**

```bash
# Lista dostępnych wtyczek i pomoc:
make -C tools/plugins

# Zbudowanie wtyczki demo lub wszystkich wtyczek do build/plugins/:
make -C tools/plugins demo
make -C tools/plugins all

# Nadpisanie wersji / parametrów / katalogu wyjściowego:
make -C tools/plugins demo VERSION=1.1.0 ALLOW_USER_EDIT=false
make -C tools/plugins demo OUT=/tmp/demo-custom.wplug

# Czyszczenie zbudowanych paczek *.wplug:
make -C tools/plugins clean
```

## Wbudowane źródło danych (`Open-Meteo`)

| Dane | Endpoint |
|---|---|
| warunki bieżące, 15 dni, godziny (do 360 h) i kwadranse (`minutely_15`) | `https://api.open-meteo.com/v1/forecast` |
| jakość powietrza (skala europejska EAQI) | `https://air-quality-api.open-meteo.com/v1/air-quality` |
| wyszukiwarka miejscowości | `https://geocoding-api.open-meteo.com/v1/search` |
| świt, zmierzch i południe słoneczne | obliczane lokalnie (algorytm NOAA w `SolarTwilightCalculator`) |

Open-Meteo jest udostępniane na licencji CC BY 4.0 i nie wymaga klucza API. Dane są zawsze pobierane
w jednostkach metrycznych (jeden cache niezależnie od jednostek wyświetlania), a czasy są czasem
lokalnym miejsca prognozy. Aplikacja działa w modelu *offline-first*: ekrany czytają wyłącznie
lokalny cache Room, lista lokalizacji pobiera skrót (`SUMMARY`), a ekrany szczegółów komplet (`FULL`);
nieudane odświeżenie zachowuje poprzednie dane i informuje o błędzie.

### Aktualna lokalizacja

Aplikacja prosi o lokalizację dokładną i przybliżoną naraz (Android 12+ pozwala użytkownikowi
wybrać; przy samej przybliżonej karta informuje o przybliżeniu i proponuje podniesienie do dokładnej)
i korzysta wyłącznie z systemowego `LocationManager` (bez Usług Google Play). Bez uprawnienia lista
pokazuje kartę z prośbą o jego włączenie; reszta aplikacji działa normalnie.

## Grafiki

Ikony warunków, ikony interfejsu i tła nieba są własne i powstają ze skryptu — w repozytorium
jest zarówno wynik, jak i sposób jego odtworzenia:

```bash
python3 tools/graphics/gen_graphics.py                      # zapisuje zasoby core:designsystem
python3 tools/graphics/gen_graphics.py --preview <katalog>  # dodatkowo arkusze poglądowe PNG
```

Wymaga Pythona z pakietami `pycairo` i `Pillow`. Skrypt tworzy:

- **ikony warunków** — rysunki wektorowe w trzech paletach (`_light`, `_dark`, `_sky`); kody
  `WeatherCondition` przypisuje do nich `WeatherIcons` w `core:ui`;
- **ikony interfejsu** — jednobarwne wektory barwione motywem;
- **tła nieba** — obrazy WebP dla siedmiu scen (pogodnie, częściowo pochmurno, pochmurno, deszcz,
  śnieg, mgła, burza), każda w wersji dziennej i nocnej; animowane krople deszczu, płatki śniegu,
  mgłę, błyskawice i gwiazdy rysuje Compose (`Precipitation` / `SkyBackdrop` w `core:designsystem`).

Kształty kafelków (falbanka, strzałka wiatru, fala wilgotności, łuk ciśnienia, droga słońca) to
ścieżki rysowane bezpośrednio w Compose.

## Budowanie

Wymagania: JDK 17, Android SDK z platformą 37 oraz — do pracy w IDE — Android Studio
Rabbit 2 (2026.2.2) lub nowsze. Budowanie z wiersza poleceń nie wymaga IDE.

```bash
./gradlew :app:assembleDebug       # wariant debugowy
./gradlew :app:assembleRelease     # wariant produkcyjny (R8 + shrinkResources)
./gradlew :app:installDebug        # instalacja na podłączonym urządzeniu lub emulatorze
```

Wersje wszystkich bibliotek i wtyczek są w jednym pliku: `gradle/libs.versions.toml`.

## Testy

```bash
./gradlew check      # wszystkie testy i lint, bez urządzenia i bez sieci
./gradlew test       # same testy jednostkowe
```

| Co | Gdzie | Jak |
|---|---|---|
| przypadki użycia, oś godzinowa, trendy, jednostki, modele domeny | `core:domain` | czysty JVM, atrapy repozytoriów |
| kontrakt SPI wtyczek, `SingleEndpointForecastBackend`, `TileHttpRule` | `core:backend-api` | czysty JVM |
| silnik wtyczek JS (`.wplug`, moduły ES6, piaskownica HTTP, limity/timeout, wtyczka referencyjna `demo`) | `core:plugin-quickjs` | natywny QuickJS na JVM + MockWebServer |
| rejestr wtyczek, przełączanie backendów, delegacja repozytoriów, polityka edycji | `core:data` | czysty JVM, atrapy wtyczek |
| DTO, mapery WMO/EAQI/NOAA, cache offline-first (`SUMMARY`→`FULL`), wyszukiwarka | `backend:openmeteo` | czysty JVM + prawdziwy OkHttp na MockWebServerze |
| Room (cache partycjonowany po `backend_id`) i DataStore | `core:storage` | baza w pamięci (Robolectric), plik tymczasowy |
| pozycja urządzenia | `core:location` | menedżer lokalizacji Robolectrica |
| interceptor kafelków mapy sterowany `TileHttpRule`, patcher stylu mapy | `core:map` | czysty JVM / Robolectric |
| zasoby graficzne i kształty | `core:designsystem` | każda ikona i każde tło się wczytuje |
| formatowanie (PL/EN, metryczne/imperialne), mapowanie `WeatherCondition` na modele UI, wspólne komponenty | `core:ui` | czysty JVM + testy Compose na JVM |
| `ViewModel`, składanie stanu i ekrany | `feature:*` | atrapy repozytoriów + testy Compose na JVM z gotowym `UiState` |
| cała aplikacja | `app` | test dymny na atrapach (Hilt + Robolectric): nawigacja przez wszystkie ekrany, ekran startowy, skróty ikony |

## Praca nad interfejsem

Zewnętrzna wtyczka offline `tools/plugins/demo/` (importowana w Ustawieniach) oraz podglądy
`@Preview` pozwalają rozwijać i testować każdy stan GUI bez sieci i bez zewnętrznych kluczy API.
Każdy ekran ma podglądy zbudowane z przykładowych modeli (`SampleUi` w `core:ui` i `…SampleStates`
w modułach ekranów) — tych samych, których używają testy.

Zmiana istniejącego ekranu:

1. kompozycje są w `feature/<nazwa>/…/ui/` i dostają wyłącznie `UiState`;
2. nowe dane na ekranie = nowe pole w `UiState` + uzupełnienie `…UiStateMapper` + przykładowy
   stan w `…SampleStates`;
3. test ekranu ustawia stan i sprawdza, co widać — bez `ViewModelu`.

Nowy kafelek albo element wspólny dla kilku ekranów trafia do `core:ui`: model w `model/`,
wypełnienie w `WeatherUiMapper`, kompozycja w `component/`.

Nowy ekran:

1. nowy moduł `feature:<nazwa>` z wtyczką `weather.android.feature`;
2. klucz `@Serializable … : NavKey` i funkcja `EntryProviderScope<NavKey>.…Entry()`;
3. rejestracja w `app/…/navigation/WeatherNavDisplay.kt`.
