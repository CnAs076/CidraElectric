# Librerías externas — Cidra Electric

Este documento centraliza **todas** las dependencias externas usadas por la app,
explicando para cada una **por qué se eligió**, **dónde se usa** en el proyecto
y **qué licencia tiene** (todas son compatibles con uso comercial, según pide el
enunciado de la asignatura).

> El catálogo de versiones vive en `gradle/libs.versions.toml` y los
> `implementation`/`testImplementation` en `app/build.gradle.kts`. Este
> documento es la fuente única de **justificación**; los ficheros de Gradle se
> limitan a importarlas.

---

## 1. Plataforma y core de Android

| Librería | Versión | Por qué la usamos | Dónde se ve | Licencia |
|---|---|---|---|---|
| `androidx.core:core-ktx` | 1.10.1 | Extensiones Kotlin (`bundleOf`, `getColor`, `Context.startActivity { … }`) que evitan código repetitivo y NPEs. Es prácticamente obligatoria en cualquier proyecto Android moderno. | Todo el proyecto. | Apache 2.0 |
| `androidx.appcompat:appcompat` | 1.6.1 | Backport de APIs de UI (Theme, ActionBar, SearchView) a API 21+. Aunque nuestro `minSdk` es 26, AppCompat sigue siendo la base recomendada para `setSupportActionBar`, `MenuInflater` y el selector de idioma per-app (`AppCompatDelegate.setApplicationLocales`). | `MainActivity`, toolbar, idioma. | Apache 2.0 |
| `com.google.android.material:material` | 1.10.0 | Implementación oficial de Material 3 (chips, FAB, BottomSheet, MaterialToolbar, MaterialAlertDialogBuilder, MaterialSwitch). Cumple con la guía de diseño de Google exigida en el enunciado. | Todos los fragments. | Apache 2.0 |
| `androidx.activity:activity` | 1.8.0 | `OnBackPressedDispatcher` y `enableEdgeToEdge` modernos. Necesarios para el callback de cierre de `SlidingPaneLayout` y para que la app respete las barras del sistema. | `MainActivity`, `ListaPuntosFragment`. | Apache 2.0 |
| `androidx.constraintlayout:constraintlayout` | 2.1.4 | Layout principal de los fragments (jerarquías planas, `Barrier` para evitar solapamientos del operador en el detalle). Lo pide explícitamente el guion de la práctica. | Todos los XML. | Apache 2.0 |

## 2. Navegación

| Librería | Versión | Por qué la usamos | Licencia |
|---|---|---|---|
| `androidx.navigation:navigation-fragment-ktx` | 2.8.9 | Cubre el requisito "**API de Navegación + fragmentos para toda la interfaz**". Centraliza las transiciones en `nav_graph.xml`, gestiona el back stack y los argumentos type-safe (`bundleOf`). | Apache 2.0 |
| `androidx.navigation:navigation-ui-ktx` | 2.8.9 | Integra el `NavController` con la toolbar (`setupActionBarWithNavController`), generando la flecha de "atrás" y los títulos automáticamente desde el grafo. | Apache 2.0 |

## 3. Persistencia local

| Librería | Versión | Por qué la usamos | Licencia |
|---|---|---|---|
| `androidx.room:room-runtime` + `room-ktx` | 2.6.1 | El enunciado exige **Room** para acceso a datos. La usamos como caché local de puntos de carga (consultas `LIKE` con `COLLATE NOCASE` para la búsqueda de texto) y para el toggle de favoritos. | Apache 2.0 |
| `androidx.room:room-compiler` (`ksp`) | 2.6.1 | Procesador en tiempo de compilación que genera las implementaciones de los DAO. Usamos KSP (no kapt) porque es entre 2-3× más rápido y oficialmente recomendado por Google desde 2024. | Apache 2.0 |
| `androidx.datastore:datastore-preferences` | 1.1.1 | Persistencia ligera (clave-valor) para preferencias de usuario, query del buscador y posición de la cámara del mapa, sobreviviendo a process death. Sustituto moderno y type-safe de `SharedPreferences`, recomendado por Google. | Apache 2.0 |

## 4. Red

| Librería | Versión | Por qué la usamos | Licencia |
|---|---|---|---|
| `com.squareup.retrofit2:retrofit` | 3.0.0 | Cliente HTTP declarativo basado en interfaces Kotlin. Permite definir el endpoint de [OpenChargeMap](https://api.openchargemap.io) con anotaciones (`@GET`, `@Query`) y `suspend fun`, integrándose limpiamente con corrutinas. | Apache 2.0 |
| `com.squareup.retrofit2:converter-moshi` | 3.0.0 | Adaptador Retrofit ↔ Moshi para que la respuesta JSON se deserialice automáticamente en nuestras data classes. | Apache 2.0 |
| `com.squareup.moshi:moshi-kotlin` | 1.15.2 | Parser JSON optimizado para Kotlin (entiende `data class`, valores por defecto, nulabilidad). Más rápido y seguro que Gson en proyectos Kotlin modernos. | Apache 2.0 |

## 5. Lifecycle / MVVM

| Librería | Versión | Por qué la usamos | Licencia |
|---|---|---|---|
| `androidx.lifecycle:lifecycle-viewmodel-ktx` | 2.8.7 | `ViewModel` + `viewModelScope` (alcance de corrutinas atado al ciclo de vida). Base de nuestra capa MVVM. | Apache 2.0 |
| `androidx.lifecycle:lifecycle-livedata-ktx` | 2.8.7 | `MutableLiveData` y `Transformations` para exponer estado observable al UI sin acoplar el ViewModel a Android. | Apache 2.0 |
| `androidx.lifecycle:lifecycle-runtime-ktx` | 2.8.7 | `repeatOnLifecycle`, `LifecycleOwner` y observación segura de `Flow`/`LiveData` en los fragments. | Apache 2.0 |

## 6. Multimedia y mapas

| Librería | Versión | Por qué la usamos | Licencia |
|---|---|---|---|
| `io.coil-kt:coil` | 2.7.0 | Carga de imágenes (miniatura en la lista, hero en el detalle, logos de operador como fallback). Es 100% Kotlin/Coroutines, soporta crossfade, placeholder/error, listener para cambiar `scaleType` dinámicamente, y pesa la mitad que Glide. | Apache 2.0 |
| `androidx.swiperefreshlayout:swiperefreshlayout` | 1.1.0 | Gesto "tirar para refrescar" en la lista, que dispara una recarga desde OCM. Patrón estándar Material y reconocible por cualquier usuario Android. | Apache 2.0 |
| `com.google.android.gms:play-services-maps` | 19.0.0 | Mapa de Google (`SupportMapFragment`, `Marker`, `CameraPosition`, `LatLngBounds`). Justificado por la "fragmentación geográfica" de los puntos OCM y por ser el SDK estándar en Android. La API key se gestiona con `secrets-gradle-plugin` para no commitearla. | [Términos Google Maps Platform](https://cloud.google.com/maps-platform/terms) (uso permitido en apps comerciales con consumo dentro de cuota) |
| `com.google.android.gms:play-services-location` | 21.3.0 | `FusedLocationProviderClient` para obtener la posición del usuario (búsqueda por proximidad, "Cerca de mí"). Es el API recomendado por Google sobre `LocationManager`, con menor consumo de batería. | Términos Google Play Services |

## 7. UI adaptativa

| Librería | Versión | Por qué la usamos | Licencia |
|---|---|---|---|
| `androidx.slidingpanelayout:slidingpanelayout` | 1.2.0 | Contenedor responsive lista/detalle. En tablet (≥ 600dp) muestra los dos paneles a la vez (master-detail), y en móvil alterna entre ellos con un deslizado. Es la solución canónica que recomienda Google desde 2021 para esta UX. | Apache 2.0 |
| `androidx.recyclerview:recyclerview` | 1.3.2 | Declarada explícitamente para fijar una versión moderna (≥ 1.2 ofrece `bindingAdapterPosition` y `absoluteAdapterPosition`, sustitutos del `adapterPosition` deprecado). Sin la declaración, otras librerías la arrastraban transitivamente en 1.1.0. | Apache 2.0 |

## 8. Pruebas

### Unitarias locales (`src/test`)

| Librería | Versión | Para qué | Licencia |
|---|---|---|---|
| `junit:junit` | 4.13.2 | Framework de tests, exigido por el enunciado. | EPL 1.0 |
| `org.mockito:mockito-core` | 5.14.2 | Mocks de `PuntosRepository`, `PreferenciasUsuario`, etc. para aislar el `PuntosViewModel`. | MIT |
| `org.mockito.kotlin:mockito-kotlin` | 5.4.0 | Sintaxis idiomática Kotlin sobre Mockito (`mock<T>()`, `whenever`, `argThat`). | MIT |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | 1.8.1 | `TestDispatcher`, `runTest`, control determinista del tiempo virtual. Necesario porque ViewModel/Repository usan corrutinas. | Apache 2.0 |
| `androidx.arch.core:core-testing` | 2.2.0 | `InstantTaskExecutorRule` para que `LiveData` se evalúe síncrono en los asserts. | Apache 2.0 |

### Instrumentadas y de UI (`src/androidTest`)

| Librería | Versión | Para qué | Licencia |
|---|---|---|---|
| `androidx.test.ext:junit` | 1.1.5 | Runner JUnit4 para tests instrumentados. | Apache 2.0 |
| `androidx.test:runner` + `rules` | 1.6.2 / 1.6.1 | Infraestructura del runner (`AndroidJUnitRunner`) y reglas `ActivityScenarioRule`. | Apache 2.0 |
| `androidx.test.espresso:espresso-core` | 3.5.1 | Aserciones y acciones de UI exigidas por el enunciado ("**pruebas de interfaz de usuario**"). | Apache 2.0 |
| `androidx.test.espresso:espresso-contrib` | 3.6.1 | Acciones específicas para `RecyclerView` (`actionOnItemAtPosition`), `NavigationView` y `DrawerLayout`. | Apache 2.0 |
| `com.adevinta.android:barista` | 4.3.0 | API más legible encima de Espresso (`clickOn(R.id…)`, `assertDisplayed(R.string…)`). Se excluye su `kotlin-stdlib` antiguo para evitar conflictos de versión. | Apache 2.0 |
| `androidx.room:room-testing` | 2.6.1 | `Room.inMemoryDatabaseBuilder` para tests de DAO sin escribir en disco. | Apache 2.0 |
| `org.mockito:mockito-android` | 5.14.2 | Variante de Mockito que funciona sobre Dalvik/ART para tests instrumentados. | MIT |

## 9. Plugins de Gradle

| Plugin | Versión | Por qué | Licencia |
|---|---|---|---|
| `com.android.application` | 8.7.3 | Android Gradle Plugin oficial. | Apache 2.0 |
| `org.jetbrains.kotlin.android` | 2.0.21 | Soporte Kotlin para Android. | Apache 2.0 |
| `com.google.devtools.ksp` | 2.0.21-1.0.27 | Kotlin Symbol Processing, alimenta el compilador de Room. | Apache 2.0 |
| `com.google.android.libraries.mapsplatform.secrets-gradle-plugin` | 2.0.1 | Inyecta la `MAPS_API_KEY` desde `local.properties` al manifest sin que aparezca en el repositorio. Buena práctica de seguridad. | Apache 2.0 |

---

## Resumen de licencias

- **Apache 2.0** y **MIT**: licencias permisivas que **permiten uso comercial,
  modificación y redistribución** con atribución. Cumplen el requisito del
  enunciado ("imágenes y recursos propios o con licencia que permita su uso
  incluso para fines comerciales") extendido a librerías.
- **EPL 1.0** (solo JUnit): igualmente permite uso comercial.
- **Google Maps Platform / Play Services**: uso comercial permitido dentro de
  los términos de Google. La API key personal se almacena en `local.properties`
  y nunca se commitea (gestionado por `secrets-gradle-plugin`).

## Recursos gráficos

Los iconos vectoriales (`drawable/ic_*.xml`) provienen de **Material Symbols**
(Apache 2.0, Google). Los logos de operadores (Iberdrola, EDP, PowerDot, Tesla,
Endesa, Repsol, Ibil, Zunder, Wenea, Mercadona, Ionity, Acciona) se usan como
marcas comerciales bajo el uso legítimo informativo permitido por la LPI
española (Art. 35), sin pretender afiliación. La aplicación es un proyecto
académico no comercial.
