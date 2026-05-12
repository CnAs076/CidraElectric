# Memoria de arquitectura — CidraElectric

> Aplicación Android (Kotlin) para localizar puntos de recarga de vehículo
> eléctrico en el Principado de Asturias. Práctica final de la asignatura
> *Informática Móvil*.

---

## 1. Resumen ejecutivo

CidraElectric es una app que consume la API pública de
[OpenChargeMap](https://openchargemap.org/) v3 para mostrar los puntos de
recarga de Asturias en dos vistas complementarias —lista y mapa— y permite
al usuario buscarlos, filtrarlos, marcarlos como favoritos y consultar su
detalle. Está construida siguiendo el patrón **MVVM** (Model — View —
ViewModel) recomendado por la guía de la asignatura, con una capa de datos
que combina **red** (Retrofit + Moshi), **caché local** (Room) y
**preferencias persistentes** (DataStore). Los cuatro pilares que las
prácticas de la asignatura enseñan por separado —Persistencia, Acceso a
Red, Arquitectura MVVM y Gráficos / Animaciones— quedan integrados en una
misma aplicación.

Por tamaño la app es modesta (≈ 31 ficheros Kotlin, un solo módulo Gradle),
pero está pensada para que cada componente tenga **una responsabilidad
clara** y para que la separación entre capas sea visible en el árbol de
paquetes y comprobable con tests unitarios e instrumentados.

### 1.1 Características principales

- Catálogo de puntos de Asturias filtrado en origen (CP 33, excluyendo
  León y Cantabria aunque la *bounding box* las roce).
- Lista con búsqueda libre (`SearchView` global en la *toolbar*), chips de
  filtros rápidos y un *bottom sheet* de filtros avanzados.
- Mapa de Google Maps con marcadores agrupados por estado y *info window*
  enlazada al detalle.
- Persistencia completa entre procesos: todos los filtros, la búsqueda
  activa, la cámara del mapa, el tema y los favoritos sobreviven a
  *process death*.
- Internacionalización (es / en) con selector dentro de la app.
- Adaptación a tablet con `SlidingPaneLayout` (lista a la izquierda,
  detalle a la derecha).
- Modo claro / oscuro / sistema.
- Pantalla "Acerca de".

---

## 2. Visión arquitectónica

### 2.1 MVVM con tres capas

La aplicación implementa el patrón MVVM exactamente como lo describe la
práctica de *Arquitectura*: la vista pide al *ViewModel*, el *ViewModel*
pide al *Repositorio*, y nadie de la capa de datos conoce la existencia de
la vista. El flujo de datos es unidireccional (UDF).

```
+--------------------+        observa         +--------------------+
|        View        | <--------------------- |     ViewModel      |
| (Activity/Fragment)|                        |  (UI logic & state)|
+--------------------+   eventos  / acciones  +--------------------+
                              -------------->         |
                                                      |  llama
                                                      v
                                            +--------------------+
                                            |     Repository     |
                                            |  (datos: SSOT)     |
                                            +--------------------+
                                              |        |       |
                                       Retrofit       Room    DataStore
                                       (red)        (cache)   (prefs)
```

- **View** (`MainActivity` y los `Fragment`s en `ui/view/`). Solo se
  encarga de *renderizar* el estado que recibe del ViewModel y de
  propagarle eventos del usuario. No tiene lógica de negocio ni acceso
  directo a Room o a Retrofit.
- **ViewModel** (`PuntosViewModel`, `DetallePuntoViewModel`). Mantiene el
  estado de la UI (`LiveData<AppUIState<…>>`, `LiveData<List<PuntoRecarga>>`,
  flags de filtros, etc.), aplica la lógica de presentación
  (búsqueda + filtros) y orquesta las llamadas al repositorio en su
  `viewModelScope`.
- **Repository** (`PuntosRepository`). Única puerta de entrada a los datos.
  Encapsula la decisión de "ir a red, ir a caché o leer DataStore" y expone
  flujos / *suspend functions* tipados con `ApiResult`.

### 2.2 Mapa de paquetes

```
es.imovil.cidraelectric
├── CidraElectricApp.kt          # Application: composición de dependencias
├── MainActivity.kt              # Toolbar, navegación, menús, idioma, tema
│
├── data/
│   ├── PuntosRepository.kt      # SSOT del catálogo (StateFlow + Room + Retrofit)
│   ├── PreferenciasUsuario.kt   # DataStore: filtros, favoritos, cámara, tema
│   └── local/
│       ├── CidraDatabase.kt     # Room (versión 6, schemas exportados)
│       ├── PuntosDao.kt         # CRUD + búsqueda LIKE
│       └── PuntoRecargaEntity.kt
│
├── network/
│   ├── WebService.kt            # Retrofit: OpenChargeMapService + RestApi
│   └── NetworkMonitor.kt        # ConnectivityManager wrapper (isOnline)
│
├── model/                       # Modelos de dominio (POJO/data classes)
│   ├── PuntoRecarga.kt          # Modelo principal (mapeo Moshi)
│   ├── ConnectionTypeLabels.kt
│   ├── CiudadNormalizer.kt
│   └── TipoConectorOpcion.kt
│
├── state/                       # Tipos de estado compartidos
│   ├── AppUIState.kt            # Loading / Success / Error(motivo)
│   ├── ApiResult.kt             # Success / Error / Loading (capa de datos)
│   └── AppState.kt              # enum genérico
│
└── ui/
    ├── view/                    # Fragments y BottomSheets
    │   ├── ListaPuntosFragment.kt
    │   ├── DetallePuntoFragment.kt
    │   ├── DetallePlaceholderFragment.kt
    │   ├── MapaPuntosFragment.kt
    │   ├── FiltrosBottomSheet.kt
    │   ├── ConectoresBottomSheet.kt
    │   └── AcercaDeFragment.kt
    ├── viewmodel/
    │   ├── PuntosViewModel.kt           (+ Factory)
    │   └── DetallePuntoViewModel.kt     (+ Factory)
    ├── adapter/
    │   ├── PuntosAdapter.kt             # ListAdapter + DiffUtil
    │   └── TiposConectorAdapter.kt
    └── util/                            # Helpers de presentación
        ├── ChargingUi.kt
        ├── OperatorLogos.kt
        └── CiudadFiltroDialog.kt
```

---

## 3. Arquitectura por capas (modelo recomendado)

La práctica de *Arquitectura* recomienda organizar la aplicación en cuatro
capas con jerarquía estricta: **Vistas → ViewModel → Repositorio →
Fuentes de datos** (modelo local y/o fuente remota). La regla principal
es que **cada clase solo mantiene referencias a clases de la capa
inmediatamente inferior**; no se permiten cortocircuitos (por ejemplo,
una vista que llame directamente al repositorio, o un ViewModel que
acceda directamente a Retrofit).

El diagrama siguiente reorganiza las clases de CidraElectric siguiendo
exactamente ese formato. Los colores marcan la capa a la que pertenece
cada clase:

```mermaid
flowchart TB
    classDef vista fill:#bfe5b4,stroke:#2f6b27,color:#000
    classDef vm fill:#bcd1ec,stroke:#1f4a78,color:#000
    classDef repo fill:#f1c084,stroke:#9c5817,color:#000
    classDef datos fill:#d4d4d4,stroke:#555,color:#000
    classDef app fill:#fff5b0,stroke:#7a6300,color:#000

    subgraph COMP ["COMPOSICION Y CICLO DE VIDA"]
        APP[CidraElectricApp]:::app
    end

    subgraph VISTAS ["VISTAS (Activities y Fragments)"]
        direction LR
        MA[MainActivity + NavHost]:::vista
        LF[ListaPuntosFragment]:::vista
        DF[DetallePuntoFragment]:::vista
        MF[MapaPuntosFragment]:::vista
        FBS[FiltrosBottomSheet]:::vista
        CBS[ConectoresBottomSheet]:::vista
        ACE[AcercaDeFragment]:::vista
        PA[PuntosAdapter]:::vista
    end

    subgraph VMS ["VIEWMODELS (estado de la UI)"]
        direction LR
        PVM[PuntosViewModel]:::vm
        DVM[DetallePuntoViewModel]:::vm
    end

    subgraph REPO ["REPOSITORIO (SSOT del catalogo)"]
        R[PuntosRepository]:::repo
    end

    subgraph FUENTES ["FUENTES DE DATOS"]
        direction LR
        ROOM[("Modelo local - Room<br/>CidraDatabase y PuntosDao")]:::datos
        DS[("Modelo local - DataStore<br/>PreferenciasUsuario")]:::datos
        API[("Fuente remota - Retrofit<br/>OpenChargeMapService")]:::datos
        NM[NetworkMonitor]:::datos
    end

    APP -.->|construye singletons| R
    APP -.->|construye singletons| DS
    APP -.->|construye singletons| NM
    APP -.->|construye singletons| ROOM

    MA --> PVM
    LF --> PVM
    LF --> PA
    DF --> PVM
    DF --> DVM
    MF --> PVM
    FBS --> PVM
    CBS --> PVM

    PVM --> R
    DVM --> R

    R --> ROOM
    R --> API
    R --> DS

    PVM -. salto justificado .-> DS
    PVM -. salto justificado .-> NM
```

**Leyenda de flechas**

| Estilo | Significado |
|---|---|
| `-->` (línea sólida) | Dependencia que respeta la jerarquía (la clase apunta a otra de la capa inmediatamente inferior). |
| `-. salto justificado .->` (línea discontinua) | Dependencia que salta una capa. Solo aparece dos veces en la app y ambas están documentadas en `docs/DECISIONES.md`. |
| `-.->\|construye singletons\|` desde `CidraElectricApp` | Inyección desde la *raíz de composición* (la `Application`) hacia los singletons que crea en `onCreate`. No es una "dependencia de capa" sino el *cableado* inicial; se dibuja punteado para distinguirlo del flujo de datos normal. |

### 3.1 Cumplimiento de la regla "solo capa inmediatamente inferior"

Todo el flujo principal de datos de la app respeta la jerarquía sin
excepciones:

- Cualquier Fragment / `MainActivity` solo conoce a `PuntosViewModel` o
  `DetallePuntoViewModel`. **No tienen acceso al repositorio**: si una
  vista necesita un dato, lo pide al ViewModel.
- Los ViewModels solo conocen a `PuntosRepository`. **No tienen acceso
  directo a Room, ni a Retrofit, ni a `OpenChargeMapService`**.
- El repositorio es la única clase que orquesta las fuentes de datos.

Los dos casos en los que el ViewModel toca una clase de la capa de
fuentes de datos directamente son deliberados y están justificados en
`docs/DECISIONES.md`:

1. **`PuntosViewModel` → `PreferenciasUsuario`** (DataStore). El
   ViewModel necesita persistir y restaurar los filtros y la búsqueda
   activa entre procesos. Modelarlo "puramente" obligaría a duplicar
   estado en el repositorio (que no tiene nada que decir sobre filtros
   de UI: son del dominio de presentación, no del catálogo). La solución
   de la práctica para estados como tema o idioma usa el mismo atajo
   (`AppCompatDelegate` lee SharedPreferences/DataStore directamente).
2. **`PuntosViewModel` → `NetworkMonitor`**. La sección 3 de la práctica
   de *Acceso a red* recomienda que el ViewModel sea quien decida si
   tiene sentido lanzar la petición. `NetworkMonitor` es un wrapper
   *stateless* del `ConnectivityManager` del sistema, no expone datos
   propios del dominio, así que no aporta nada hacerle pasar antes por
   el repositorio: sería un mero *passthrough*.

Ambos saltos quedan **marcados explícitamente** en el diagrama con la
flecha discontinua etiquetada "salto justificado", para que el revisor
pueda verlos a golpe de vista. El resto de la app es estrictamente de
"una capa a la siguiente".

### 3.2 Diagrama de clases detallado

Una vez asentada la organización por capas, este segundo diagrama añade
los detalles de cada clase (atributos, métodos públicos relevantes y
relaciones finas). Las flechas con `..>` indican *uso / dependencia
puntual*; las flechas sólidas `-->` indican *referencia almacenada*.

```mermaid
classDiagram
    direction LR

    class CidraElectricApp {
        +puntosRepository: PuntosRepository
        +preferenciasUsuario: PreferenciasUsuario
        +networkMonitor: NetworkMonitor
        +onCreate()
    }

    class MainActivity {
        -puntosViewModel: PuntosViewModel
        +onCreateOptionsMenu()
        +mostrarDialogoIdioma()
        +mostrarDialogoTema()
    }

    class ListaPuntosFragment {
        -adapter: PuntosAdapter
        -viewModel: PuntosViewModel
    }
    class DetallePuntoFragment {
        -detalleViewModel: DetallePuntoViewModel
        -viewModelCompartido: PuntosViewModel
    }
    class MapaPuntosFragment {
        -viewModel: PuntosViewModel
    }
    class FiltrosBottomSheet
    class ConectoresBottomSheet
    class AcercaDeFragment

    class PuntosViewModel {
        -repository: PuntosRepository
        -preferencias: PreferenciasUsuario
        -networkMonitor: NetworkMonitor
        +uiState: LiveData~AppUIState~
        +puntosVisibles: LiveData~List~
        +refreshPuntos()
        +actualizarBusqueda(text)
        +setFiltroCargaRapida(b)
        +toggleFavorite(id, current)
    }

    class DetallePuntoViewModel {
        -repository: PuntosRepository
        +puntoSeleccionado: LiveData~PuntoRecarga~
        +seleccionar(id)
    }

    class PuntosViewModelFactory
    class DetallePuntoViewModelFactory

    class PuntosRepository {
        -openChargeMapService: OpenChargeMapService
        -puntosDao: PuntosDao
        -preferencias: PreferenciasUsuario
        -_cacheCompleta: MutableStateFlow~List~
        +puntosFlow: Flow~List~
        +observarPuntoPorId(id) Flow
        +actualizarPuntosDesdeRed(bbox) ApiResult
        +buscarPuntos(q, ciudad, loc, cercania) List
        +toggleFavorite(id, isFavorite)
        +tiposConectorDisponibles()
        +ciudadesDisponibles()
    }

    class PreferenciasUsuario {
        +getQueryBusqueda()
        +setCiudad(v)
        +getFavoritos() Set~Int~
        +setFavorito(id, fav)
        +getCamaraMapa()
        +setTema(modo)
    }
    class NetworkMonitor {
        +hayConexion(): Boolean
    }

    class OpenChargeMapService {
        <<interface>>
        +getPuntosRecarga(key, bbox, max, cc)
    }
    class RestApi {
        <<object>>
        +openChargeMapService
    }

    class CidraDatabase {
        +puntosDao()
    }
    class PuntosDao {
        <<interface>>
        +replaceAll(entities)
        +getPuntos()
        +buscarIdsLibre(pattern)
    }
    class PuntoRecargaEntity

    class PuntoRecarga {
        +id: Int
        +addressInfo: AddressInfo
        +connections: List~Connection~
        +statusType: StatusType
        +isFavorite: Boolean
        +thumbnailUrl: String
    }

    class AppUIState {
        <<sealed>>
        +Loading
        +Success
        +Error
    }
    class ApiResult {
        <<sealed>>
        +Success
        +Error
        +Loading
    }

    class PuntosAdapter {
        +ListAdapter + DiffUtil
    }

    CidraElectricApp --> PuntosRepository
    CidraElectricApp --> PreferenciasUsuario
    CidraElectricApp --> NetworkMonitor
    CidraElectricApp --> CidraDatabase

    MainActivity --> PuntosViewModel
    MainActivity ..> CidraElectricApp

    ListaPuntosFragment --> PuntosViewModel
    ListaPuntosFragment --> PuntosAdapter
    MapaPuntosFragment --> PuntosViewModel
    DetallePuntoFragment --> PuntosViewModel
    DetallePuntoFragment --> DetallePuntoViewModel
    FiltrosBottomSheet --> PuntosViewModel
    ConectoresBottomSheet --> PuntosViewModel

    PuntosViewModelFactory ..> PuntosViewModel
    DetallePuntoViewModelFactory ..> DetallePuntoViewModel
    PuntosViewModel --> PuntosRepository
    PuntosViewModel --> PreferenciasUsuario
    PuntosViewModel --> NetworkMonitor
    PuntosViewModel ..> AppUIState
    DetallePuntoViewModel --> PuntosRepository

    PuntosRepository --> OpenChargeMapService
    PuntosRepository --> PuntosDao
    PuntosRepository --> PreferenciasUsuario
    PuntosRepository ..> ApiResult
    PuntosRepository ..> PuntoRecarga

    RestApi ..> OpenChargeMapService
    CidraDatabase --> PuntosDao
    PuntosDao ..> PuntoRecargaEntity

    PuntosAdapter ..> PuntoRecarga
```

> Los modelos auxiliares (`AddressInfo`, `Connection`, `StatusType`,
> `OperatorInfo`, `MediaItem`, `ConnectionType`) que componen
> `PuntoRecarga` se documentan en la sección 5 para no recargar la figura.

---

## 4. Capa de presentación (UI)

### 4.1 `MainActivity`

Anfitrión único de toda la navegación. Configura la `MaterialToolbar`,
delega en un `NavHostFragment` para mover entre destinos del
`nav_graph.xml`, y centraliza:

- El `SearchView` global (sólo visible en lista y mapa).
- El menú de opciones (`menu_main.xml`): idioma, tema, "Acerca de",
  refrescar y, sólo en tablet, "Mapa".
- Los diálogos de cambio de idioma (`AppCompatDelegate.setApplicationLocales`)
  y de tema (`setDefaultNightMode` + persistencia en DataStore).
- La restauración asíncrona de la búsqueda guardada cuando el LiveData
  `puntosViewModel.busquedaTexto` emite tras DataStore.

### 4.2 Fragments

| Fragmento | Función | ViewModels |
|---|---|---|
| `ListaPuntosFragment` | Lista con chips rápidos, FAB al mapa, navegación al detalle. En tablet usa `SlidingPaneLayout` con detalle a la derecha | `PuntosViewModel` (activity scope) |
| `DetallePuntoFragment` | Ficha completa del punto seleccionado | `DetallePuntoViewModel` (fragment) + `PuntosViewModel` (activity) |
| `DetallePlaceholderFragment` | Estado vacío del panel derecho en tablet cuando aún no hay punto seleccionado | — |
| `MapaPuntosFragment` | Google Map, marcadores y *info windows*, persistencia de cámara | `PuntosViewModel` |
| `FiltrosBottomSheet` | Filtros UI (carga rápida, operativos, favoritos) | `PuntosViewModel` |
| `ConectoresBottomSheet` | Selector múltiple de tipos de conector | `PuntosViewModel` |
| `AcercaDeFragment` | Pantalla "Acerca de" | — |

`MainActivity` y todos los fragmentos siguen un patrón uniforme para
instanciar `PuntosViewModel`. Por ejemplo, en `ListaPuntosFragment`:

```kotlin
// app/src/main/java/es/imovil/cidraelectric/ui/view/ListaPuntosFragment.kt
private val viewModel: PuntosViewModel by activityViewModels {
    val app = requireActivity().application as CidraElectricApp
    PuntosViewModelFactory(
        app.puntosRepository,
        app.preferenciasUsuario,
        app.networkMonitor,
    )
}
```

### 4.3 `PuntosAdapter`

`RecyclerView.Adapter` apoyado en `ListAdapter<PuntoRecarga, ViewHolder>` y
un `DiffUtil.ItemCallback`. Sigue el patrón "vista → ViewHolder → Adapter
→ Fragment" que recomienda la práctica de MVVM: el `ViewHolder` recibe
lambdas que **propagan la posición** (`(Int) -> Unit`) y es el adaptador
quien resuelve la posición a `PuntoRecarga` con `getItem(it)`. De esta
forma el ViewHolder no depende del modelo de dominio y la cadena de
responsabilidades queda separada.

---

## 5. Capa de modelo (`model/`)

Modelos de dominio anotados con `@Json` de Moshi para deserializar la
respuesta de OpenChargeMap directamente como `data class` de Kotlin (sin
necesidad de DTOs intermedios). El raíz es `PuntoRecarga`, que compone:

```mermaid
classDiagram
    class PuntoRecarga {
        +id: Int
        +isFavorite: Boolean
        +thumbnailUrl: String
        +fullImageUrl: String
    }
    class AddressInfo {
        +title: String
        +addressLine1: String
        +town: String
        +postcode: String
        +stateOrProvince: String
        +latitude: Double
        +longitude: Double
    }
    class OperatorInfo {
        +title: String
    }
    class Connection {
        +connectionTypeId: Int
        +levelId: Int
        +powerKw: Double
    }
    class ConnectionType {
        +title: String
    }
    class StatusType {
        +id: Int
        +isOperational: Boolean
        +title: String
    }
    class MediaItem {
        +itemURL: String
        +itemThumbnailURL: String
    }

    PuntoRecarga --> AddressInfo
    PuntoRecarga --> OperatorInfo
    PuntoRecarga --> "*" Connection
    Connection --> ConnectionType
    PuntoRecarga --> StatusType
    PuntoRecarga --> "*" MediaItem
```

> *Nota*: en el código Kotlin la mayoría de estos campos son `nullable`
> (`String?`, `Int?`...) porque la API de OpenChargeMap puede omitirlos.
> Se han representado sin `?` en el diagrama para simplificar la
> notación visual.

Los tres campos `isFavorite`, `thumbnailUrl` y `fullImageUrl` están
marcados con `@Json(ignore = true)` porque **no vienen** en la respuesta
de OpenChargeMap: los rellena el repositorio enriqueciendo el modelo a
partir de DataStore (favorito) y de `MediaItems` (URLs).

Auxiliares:

- `CiudadNormalizer`: agrupa grafías equivalentes (`Gijón`, `Gijon`,
  `Gijón/Xixón`) bajo una misma clave canónica.
- `ConnectionTypeLabels`: mapea IDs de OCM a *strings* localizadas.
- `TipoConectorOpcion`: opción mostrable en el selector de conectores
  (id + recurso de etiqueta + número de puntos).

---

## 6. Capa de ViewModel

### 6.1 `PuntosViewModel`

ViewModel principal, *scoped* a la Activity, compartido por lista, mapa,
*bottom sheets* y detalle. Su estado expuesto:

| LiveData | Tipo | Significado |
|---|---|---|
| `uiState` | `AppUIState<List<PuntoRecarga>>` | Loading / Success / Error global del último refresh |
| `puntosVisibles` | `List<PuntoRecarga>` | Resultado final tras búsqueda + filtros UI |
| `busquedaTexto` | `String` | Texto actual del SearchView |
| `filtroCiudad` | `String?` | Ciudad seleccionada |
| `filtroTiposConector` | `Set<Int>` | Tipos seleccionados en el bottom sheet |
| `filtroCargaRapida`, `filtroSoloOperativos`, `filtroSoloFavoritos` | `Boolean` | Flags rápidos |
| `ordenarPorCercania` | `Boolean` | Estado del chip "Cerca de mí" |
| `ciudadesDisponibles`, `tiposConectorDisponibles` | catálogos | Para los selectores |

Distingue dos conceptos clave que la práctica define con cuidado:

- **Búsqueda** (texto + ciudad + cercanía): *cambia* el conjunto base.
  Internamente llama a `repository.buscarPuntos(...)` que cruza la query
  contra Room con `LIKE` y devuelve un `List<PuntoRecarga>` nuevo, que se
  guarda en `_conjuntoBusqueda`.
- **Filtros UI** (carga rápida, operativos, favoritos, tipos de conector):
  se aplican sobre `_conjuntoBusqueda` *sin volver a tocar la red ni
  Room*, en `aplicarFiltrosUi`, y producen `_puntosVisibles`.

Para que pulsaciones rápidas (escribir en el `SearchView`) no provoquen
una *race condition*, mantiene un `Job` por cada operación y lo cancela
cuando llega una nueva:

```kotlin
// app/src/main/java/es/imovil/cidraelectric/ui/viewmodel/PuntosViewModel.kt
// Job de la última búsqueda. Las pulsaciones rápidas en el SearchView
// encadenan llamadas a relanzarBusqueda(); cancelamos el trabajo anterior
// para que un resultado lento no sobrescriba al de la última tecla.
private var jobBusqueda: Job? = null

// Job del último recálculo de filtros UI. Mismo motivo que jobBusqueda.
private var jobRecalculo: Job? = null
```

### 6.2 `DetallePuntoViewModel`

ViewModel pequeño *scoped* al fragmento del detalle. Implementa
literalmente el patrón que enseña la práctica de MVVM (sección 14):
`MutableLiveData<Int>` + `switchMap` para que cada vez que cambia el id
seleccionado se observe un flujo nuevo del repositorio sin que el
fragmento tenga que reinstalar observadores:

```kotlin
// app/src/main/java/es/imovil/cidraelectric/ui/viewmodel/DetallePuntoViewModel.kt
val puntoSeleccionado: LiveData<PuntoRecarga?> =
    _puntoIdSeleccionado.switchMap { id ->
        repository.observarPuntoPorId(id).asLiveData()
    }
```

### 6.3 Factories y ámbito

Las dos *factories* (`PuntosViewModelFactory`, `DetallePuntoViewModelFactory`)
implementan `ViewModelProvider.Factory` y reciben las dependencias por
constructor. Esto permite inyectar mocks en los tests unitarios
(`PuntosViewModelTest`) sin atajos.

- `PuntosViewModel` → `activityViewModels` (compartido entre lista, mapa
  y *bottom sheets*).
- `DetallePuntoViewModel` → `viewModels` (uno por instancia del fragment
  de detalle).

---

## 7. Capa de datos

### 7.1 `PuntosRepository` — *single source of truth*

Es el único objeto que sabe *de dónde* salen los datos. Su responsabilidad
principal es mantener una **caché reactiva en memoria** del catálogo
enriquecido:

```kotlin
// app/src/main/java/es/imovil/cidraelectric/data/PuntosRepository.kt
private val _cacheCompleta = MutableStateFlow<List<PuntoRecarga>>(emptyList())

// Snapshot síncrono del estado interno
private val cacheCompleta: List<PuntoRecarga>
    get() = _cacheCompleta.value

// Flujo público para observadores de capas superiores
val puntosFlow: Flow<List<PuntoRecarga>> = _cacheCompleta.asStateFlow()
```

Operaciones expuestas:

| Función | Tipo | Para qué |
|---|---|---|
| `actualizarPuntosDesdeRed(bbox)` | `suspend ApiResult<List>` | Trae datos de OCM, los filtra a Asturias, los enriquece con favoritos y URLs y reescribe Room + caché. |
| `buscarPuntos(query, ciudad, loc, cercania)` | `suspend List` | Búsqueda combinada texto + ciudad + ordenación. Resuelve el texto contra Room con `LIKE`. |
| `observarPuntoPorId(id)` | `Flow<PuntoRecarga?>` | Para `DetallePuntoViewModel`. |
| `toggleFavorite(id, isFavorite)` | `suspend` | Persiste en DataStore y reordena la caché. |
| `tiposConectorDisponibles()` / `ciudadesDisponibles()` | `List` | Catálogos para los selectores. |
| `ordenarParaMostrar(puntos)` | `List` | Orden canónico de UI (favoritos primero, luego alfabético). |

El filtro "**Asturias seguro**" (`cumpleAsturiasSeguro`) descarta puntos
de León / Cantabria que la *bounding box* devuelve por proximidad pero
están fuera de la región objetivo. Es la regla de dominio más específica
de la app.

### 7.2 Acceso a red (`network/`)

Dos piezas, justificadas en la práctica de *Acceso a red*:

1. **`OpenChargeMapService`** (interfaz Retrofit). Declara el endpoint
   `GET poi` y deja que Retrofit + Moshi resuelvan la conversión a
   `List<PuntoRecarga>`:

   ```kotlin
   // app/src/main/java/es/imovil/cidraelectric/network/WebService.kt
   interface OpenChargeMapService {

       @GET("poi")
       suspend fun getPuntosRecarga(
           @Query("key") key: String,
           @Query("boundingbox") bbox: String?,
           @Query("maxresults") maxResults: Int,
           @Query("countrycode") countryCode: String = "ES",
       ): List<PuntoRecarga>
   }
   ```

2. **`RestApi`** (objeto singleton). Construye `Moshi` con
   `KotlinJsonAdapterFactory` y `Retrofit` con base URL y converter
   factory. Expone el servicio listo para inyectar.

3. **`NetworkMonitor`**. Comprueba con `ConnectivityManager` si hay red
   **validada** antes de lanzar la petición, evitando el típico timeout
   de Retrofit cuando el dispositivo está sin conexión. Lo consume el
   `PuntosViewModel.refreshPuntos()` para devolver
   `AppUIState.Error(motivo = SIN_CONEXION)` sin tocar la red.

La clave de la API (`OPEN_CHARGE_MAP_API_KEY`) viene de `local.properties`
inyectada con `secrets-gradle-plugin`, así no entra al repositorio.

### 7.3 Persistencia local

#### Room (`data/local/`)

- `CidraDatabase` (versión 6, `exportSchema = true`) construida una sola
  vez desde `CidraElectricApp`. Estrategia
  `fallbackToDestructiveMigration` segura por diseño: los datos del
  usuario (favoritos) **no viven en Room**, sólo el catálogo descargable.
- `PuntosDao` con tres operaciones: `replaceAll` (insert masivo
  transaccional), `getPuntos` (orden alfabético) y `buscarIdsLibre`
  (búsqueda `LIKE COLLATE NOCASE` por `title`, `addressLine1` y `town`).
- `PuntoRecargaEntity` guarda sólo los campos necesarios para la búsqueda
  offline: `id, title, addressLine1, town, latitude, longitude,
  thumbnailUrl, fullImageUrl`.

#### DataStore (`PreferenciasUsuario`)

Encapsula todas las preferencias persistentes con DataStore Preferences:

- **Búsqueda y filtros**: `KEY_QUERY`, `KEY_CIUDAD`,
  `KEY_ORDEN_CERCANIA`, `KEY_CARGA_RAPIDA`, `KEY_SOLO_OPERATIVOS`,
  `KEY_SOLO_FAVORITOS`, `KEY_TIPOS_CONECTOR`.
- **Cámara del mapa**: `KEY_MAPA_LAT`, `KEY_MAPA_LNG`, `KEY_MAPA_ZOOM`.
- **Favoritos**: `KEY_FAVORITOS` como `Set<String>` de IDs.
- **Tema**: `KEY_TEMA` (int, los modos de `AppCompatDelegate`).

Una decisión deliberada del proyecto: los **favoritos viven en DataStore,
no en Room**, para que sobrevivan a `fallbackToDestructiveMigration`. Esa
decisión está justificada con detalle en `docs/DECISIONES.md` (D3).

---

## 8. Tipos compartidos: `state/`

Tres tipos sencillos que estructuran la comunicación entre capas:

- **`ApiResult<T>`** (`Success | Error | Loading`). Lo devuelve el
  repositorio para representar el resultado de una operación de red.
- **`AppUIState<T>`** (`Loading | Success | Error(message, cause, motivo)`).
  Lo expone el ViewModel a la View. El `motivo` (enum
  `GENERICO | SIN_CONEXION`) permite a la vista elegir el mensaje
  localizado adecuado sin parsear cadenas.
- **`AppState`** (enum `SUCCESS | ERROR | LOADING`). Estado genérico
  auxiliar.

La separación entre `ApiResult` y `AppUIState` no es accidental: el
primero es del *dominio de la capa de datos* (qué pasó técnicamente), el
segundo es del *dominio de la presentación* (qué tiene que pintar la
vista). El ViewModel hace de traductor.

---

## 9. Flujos de ejecución típicos

### 9.1 Carga inicial de datos

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuario
    participant MA as MainActivity
    participant LF as ListaPuntosFragment
    participant VM as PuntosViewModel
    participant R as PuntosRepository
    participant NM as NetworkMonitor
    participant API as OpenChargeMap
    participant DB as Room

    U->>MA: Abre la app
    MA->>LF: Inflado del fragment de lista
    LF->>VM: observa uiState, puntosVisibles
    LF->>VM: refreshPuntos()
    VM->>NM: hayConexion()?
    alt sin conexion
        NM-->>VM: false
        VM-->>LF: AppUIState.Error (SIN_CONEXION)
    else con conexion
        NM-->>VM: true
        VM-->>LF: AppUIState.Loading
        VM->>R: actualizarPuntosDesdeRed(bbox)
        R->>API: GET /poi (Retrofit)
        API-->>R: lista de PuntoRecarga (JSON)
        R->>R: filtrar Asturias y enriquecer con favoritos
        R->>DB: replaceAll(entities)
        R-->>VM: ApiResult.Success(lista)
        VM->>VM: relanzarBusqueda / recalcular
        VM-->>LF: AppUIState.Success y puntosVisibles
    end
```

### 9.2 Buscar texto

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuario
    participant MA as MainActivity
    participant VM as PuntosViewModel
    participant R as PuntosRepository
    participant DAO as PuntosDao

    U->>MA: Escribe en SearchView
    MA->>VM: actualizarBusqueda(texto)
    VM->>VM: cancelar jobBusqueda anterior
    VM->>R: buscarPuntos(query, ciudad, loc, cercania)
    R->>DAO: buscarIdsLibre(patron)
    DAO-->>R: lista de Int
    R->>R: mapear ids a PuntoRecarga y ordenar
    R-->>VM: lista de PuntoRecarga
    VM->>VM: aplicar filtros UI
    VM-->>U: puntosVisibles actualizado
```

### 9.3 Marcar favorito (estado reactivo)

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuario
    participant LF as ListaPuntosFragment
    participant VM as PuntosViewModel
    participant R as PuntosRepository
    participant P as PreferenciasUsuario
    participant DVM as DetallePuntoViewModel
    participant DF as DetallePuntoFragment

    U->>LF: Pulsa estrella
    LF->>VM: toggleFavorite(id, current)
    VM->>R: toggleFavorite(id, nuevo)
    R->>P: setFavorito(id, nuevo) en DataStore
    R->>R: actualiza _cacheCompleta (lista reordenada)
    par lista
        R-->>VM: emision de puntosFlow
        VM->>LF: puntosVisibles actualizado
    and detalle (si esta abierto)
        R-->>DVM: emision de observarPuntoPorId(id)
        DVM->>DF: puntoSeleccionado actualizado
    end
```

---

## 10. Inyección de dependencias

La app **no usa Hilt ni Dagger** por una decisión deliberada de tamaño:
el grafo de dependencias cabe en una sola pantalla y meter Hilt sólo
sumaría boilerplate y tiempo de build. La composición se hace
explícitamente en `CidraElectricApp.onCreate()`:

```kotlin
// app/src/main/java/es/imovil/cidraelectric/CidraElectricApp.kt
override fun onCreate() {
    super.onCreate()
    // El orden importa: las preferencias son una dependencia del
    // repositorio (los favoritos viven en DataStore), así que se
    // construyen primero.
    preferenciasUsuario = PreferenciasUsuario(this)
    networkMonitor = NetworkMonitor(this)
    val db = CidraDatabase.build(this)
    puntosRepository = PuntosRepository(
        openChargeMapService = RestApi.openChargeMapService,
        puntosDao = db.puntosDao(),
        preferencias = preferenciasUsuario,
    )

    // Aplicamos el modo de tema guardado ANTES de que se infle ninguna
    // Activity para evitar un parpadeo (la app arrancaría en claro y un
    // instante después saltaría a oscuro). setDefaultNightMode no se
    // persiste por sí mismo entre procesos, así que somos nosotros los
    // que reaplicamos el valor leído de DataStore en cada arranque.
    AppCompatDelegate.setDefaultNightMode(preferenciasUsuario.getTemaSincrono())
}
```

Las *factories* (`PuntosViewModelFactory`, `DetallePuntoViewModelFactory`)
toman como entrada esas mismas instancias singleton, garantizando que la
app entera comparte un único repositorio, un único `DataStore` y un único
`Room`.

---

## 11. Internacionalización, tema y accesibilidad

- **Idioma**: `AppCompatDelegate.setApplicationLocales(LocaleListCompat)`
  para per-app language. AppCompat se encarga de persistirlo en
  API 26-32; en API 33+ delega en la API del sistema (se ve en *Ajustes
  → Idioma de la app*). Los recursos viven en `values/` (es) y
  `values-en/` (en).
- **Tema**: `AppCompatDelegate.setDefaultNightMode` con persistencia
  manual en DataStore (`PreferenciasUsuario.setTema`) para reaplicar en
  cada arranque antes de inflar la primera Activity (`CidraElectricApp`).
- **Tablet**: recursos en `values-sw600dp/` (bool `is_tablet`, dimens) y
  layouts en `layout-sw600dp/` (lista con `SlidingPaneLayout` y detalle
  embebido en el panel derecho).
- **Modo nocturno**: variantes en `values-night/colors.xml` y
  `drawable-night-v24/`.

---

## 12. Decisiones de diseño documentadas aparte

`docs/DECISIONES.md` recoge ocho decisiones formales que se alejan del
patrón literal de la práctica, cada una con su justificación: Room como
caché (no SSOT reactiva), singleton del repositorio, favoritos en
DataStore, FAB para el mapa, factories *top-level*, pantalla "Acerca de",
adaptación tablet, y `suspend fun ApiResult<T>` *vs* `Flow<ApiResult<T>>`.

`docs/LIBRERIAS.md` documenta cada dependencia externa (Retrofit, Moshi,
Coil, Room, DataStore, Material, RecyclerView, SlidingPaneLayout, Maps,
Location, etc.) con su versión, justificación, uso y licencia.

---

## 13. Testing

La app incluye tres tipos de tests, siguiendo la guía universitaria:

- **Unitarios** (`app/src/test/`): `CiudadNormalizerTest`,
  `PuntosDaoTest` (con Robolectric e in-memory Room),
  `PuntosViewModelTest` (mocks de repositorio, preferencias y
  NetworkMonitor con Mockito; `InstantTaskExecutorRule` para LiveData;
  `MainCoroutineRule` para coroutines).
- **Instrumentados de UI** (`app/src/androidTest/`): `MainActivityTest`,
  `ListaPuntosUiTest` cubren los flujos críticos con Espresso + Barista.

---

## 14. Resumen ASCII de la arquitectura

```
         [Usuario]
             │ interacciones
             ▼
   ┌───────────────────────┐
   │      MainActivity     │  toolbar + nav + idioma/tema
   │  (NavHostFragment)    │
   └─────────┬─────────────┘
             │
   ┌─────────┴────────────────────────────────────────┐
   │  Lista │ Detalle │ Mapa │ Filtros / Conectores   │  ← capa View
   │     ↑                                            │
   │     │ observa LiveData (uiState, puntosVisibles) │
   └─────┼────────────────────────────────────────────┘
         │
   ┌─────┴──────────────┐         ┌────────────────────────┐
   │   PuntosViewModel  │◄────────┤ DetallePuntoViewModel  │  ← capa ViewModel
   │ (UI state, filtros)│         │  (switchMap por id)    │
   └─────────┬──────────┘         └────────────┬───────────┘
             │ refreshPuntos / busqueda /      │ observarPuntoPorId
             │ toggleFavorite                  │
             ▼                                 ▼
        ┌────────────────────────────────────────────┐
        │            PuntosRepository                │  ← capa Repository
        │   MutableStateFlow<List<PuntoRecarga>>     │
        │   (única SSOT del catálogo enriquecido)    │
        └─────┬───────────────┬────────────────┬─────┘
              │               │                │
              ▼               ▼                ▼
       ┌─────────────┐  ┌───────────┐  ┌──────────────────┐
       │ OpenCharge  │  │ Room DAO  │  │ PreferenciasUsuario│  ← fuentes
       │  Map API    │  │ (caché)   │  │  (DataStore)      │
       │ (Retrofit)  │  │           │  │                   │
       └─────────────┘  └───────────┘  └──────────────────┘
              ▲                                ▲
              │ NetworkMonitor.hayConexion()   │ favoritos, filtros,
              │ antes de lanzar la petición    │ cámara, tema, idioma
```

---

*Documento generado para la entrega de la práctica final de Informática
Móvil.* &nbsp;&nbsp;·&nbsp;&nbsp; Última revisión: mayo 2026.
