# Flujo de Ejecución de CidraElectric

Este documento describe paso a paso qué sucede desde que el usuario abre la aplicación hasta que puede interactuar con ella.

---

## 📱 1. Inicio de la Aplicación

Cuando Android lanza CidraElectric, se ejecuta la siguiente secuencia:

```mermaid
sequenceDiagram
    participant Android
    participant App as CidraElectricApp
    participant Prefs as PreferenciasUsuario
    participant Net as NetworkMonitor
    participant DB as CidraDatabase
    participant Repo as PuntosRepository
    participant API as RestApi

    Android->>App: onCreate()
    
    Note over App: 1. Inicialización de dependencias
    App->>Prefs: new PreferenciasUsuario(context)
    Prefs-->>App: instancia creada
    
    App->>Net: new NetworkMonitor(context)
    Net-->>App: instancia creada
    
    App->>DB: CidraDatabase.build(context)
    DB-->>App: instancia Room
    
    Note over App: 2. Creación del repositorio
    App->>Repo: new PuntosRepository(api, dao, prefs)
    API-->>Repo: servicio Retrofit
    DB-->>Repo: PuntosDao
    Prefs-->>Repo: preferencias
    Repo-->>App: repositorio listo
    
    Note over App: 3. Aplicación del tema guardado
    App->>Prefs: getTemaSincrono()
    Prefs-->>App: MODE_NIGHT_*
    App->>App: setDefaultNightMode(tema)
    
    Note over App: App inicializada, lista para crear Activities
```

### Componentes Inicializados

| Componente | Propósito | Vive en |
|------------|-----------|---------|
| `PreferenciasUsuario` | DataStore para filtros, favoritos, tema, idioma | Application |
| `NetworkMonitor` | Verifica conectividad antes de llamadas de red | Application |
| `CidraDatabase` | Room database (cache local) | Application |
| `PuntosRepository` | Fuente única de verdad para datos | Application |

---

## 🏠 2. Creación de MainActivity

Después de inicializar la `Application`, Android crea la `MainActivity`:

```mermaid
sequenceDiagram
    participant Android
    participant Activity as MainActivity
    participant App as CidraElectricApp
    participant VM as PuntosViewModel
    participant Toolbar
    participant NavHost as NavHostFragment

    Android->>Activity: onCreate()
    
    Activity->>Activity: enableEdgeToEdge()
    Activity->>Activity: setContentView(R.layout.activity_main)
    
    Note over Activity: Obtener repositorio de Application
    Activity->>App: application as CidraElectricApp
    App-->>Activity: app
    
    Note over Activity: Crear ViewModel compartido
    Activity->>VM: ViewModelProvider.get(PuntosViewModel)
    VM->>App: puntosRepository, preferencias, networkMonitor
    VM->>VM: init { restaurar preferencias }
    VM-->>Activity: viewModel listo
    
    Note over Activity: Configurar Toolbar
    Activity->>Toolbar: findViewById(R.id.toolbar)
    Activity->>Activity: setSupportActionBar(toolbar)
    
    Note over Activity: Configurar Navigation
    Activity->>NavHost: fragmentManager.findFragment()
    NavHost-->>Activity: navController
    Activity->>Activity: setupActionBarWithNavController()
    Activity->>Activity: navController.addOnDestinationChangedListener()
    
    Note over Activity: MainActivity lista, muestra primer Fragment
```

### Restauración de Preferencias en ViewModel

Cuando se crea el `PuntosViewModel`, automáticamente restaura:

```mermaid
graph TD
    A[PuntosViewModel.init] --> B{Leer DataStore}
    B --> C[Query de búsqueda]
    B --> D[Ciudad seleccionada]
    B --> E[Ordenar por cercanía]
    B --> F[Filtro carga rápida]
    B --> G[Solo operativos]
    B --> H[Solo favoritos]
    B --> I[Tipos de conector]
    
    C --> J[_searchQuery.value = ...]
    D --> J
    E --> J
    F --> J
    G --> J
    H --> J
    I --> J
    
    J --> K[restaurando = false]
    
    style A fill:#e1f5ff
    style K fill:#c8e6c9
```

---

## 📋 3. Primer Fragment: ListaPuntosFragment

El destino inicial de navegación (`nav_graph.xml`) es `ListaPuntosFragment`:

```mermaid
sequenceDiagram
    participant NavHost
    participant Fragment as ListaPuntosFragment
    participant VM as PuntosViewModel
    participant Repo as PuntosRepository
    participant Net as NetworkMonitor
    participant API as OpenChargeMapService
    participant Room as PuntosDao
    participant Adapter as PuntosAdapter
    participant RecyclerView

    NavHost->>Fragment: onCreate()
    Fragment->>Fragment: onCreateView()
    Fragment->>Fragment: viewBinding = inflate()
    
    Fragment->>Fragment: onViewCreated()
    
    Note over Fragment: 1. Obtener ViewModel compartido
    Fragment->>VM: ViewModelProvider(requireActivity())
    VM-->>Fragment: puntosViewModel
    
    Note over Fragment: 2. Configurar RecyclerView
    Fragment->>Adapter: new PuntosAdapter(callbacks)
    Fragment->>RecyclerView: layoutManager = LinearLayoutManager
    Fragment->>RecyclerView: adapter = puntosAdapter
    
    Note over Fragment: 3. Observar LiveData
    Fragment->>VM: uiState.observe(viewLifecycleOwner)
    Fragment->>VM: puntosVisibles.observe(viewLifecycleOwner)
    Fragment->>VM: busquedaTexto.observe(viewLifecycleOwner)
    Fragment->>VM: filtros*.observe(viewLifecycleOwner)
    
    Note over Fragment: 4. Primera carga de datos
    Fragment->>VM: refreshPuntos()
    
    VM->>Net: hayConexion()
    alt Sin conexión
        Net-->>VM: false
        VM->>VM: _uiState = Error(SIN_CONEXION)
        VM-->>Fragment: LiveData emite Error
        Fragment->>Fragment: mostrar Snackbar("Sin conexión")
    else Con conexión
        Net-->>VM: true
        VM->>VM: _uiState = Loading
        VM-->>Fragment: LiveData emite Loading
        Fragment->>Fragment: mostrar ProgressBar
        
        VM->>Repo: actualizarPuntosDesdeRed(bbox)
        
        Repo->>API: getPuntosRecarga(key, bbox, maxResults)
        Note over API: HTTP GET a OpenChargeMap
        API-->>Repo: List<PuntoRecarga> (JSON)
        
        Repo->>Repo: filtrar solo Asturias
        Repo->>Repo: cruzar con favoritos (DataStore)
        Repo->>Repo: extraer URLs de mediaItems
        
        Repo->>Room: dao.replaceAll(entidades)
        Room-->>Repo: guardado en cache
        
        Repo->>Repo: ordenarParaMostrar(favoritos primero)
        Repo->>Repo: _cacheCompleta.value = resultado
        Repo-->>VM: ApiResult.Success(puntos)
        
        VM->>VM: _uiState = Success(puntos)
        VM->>VM: actualizarCatalogoCiudades()
        VM->>VM: actualizarCatalogoConectores()
        VM->>VM: relanzarBusqueda()
        
        Note over VM: Búsqueda inicial (query vacío)
        VM->>Repo: buscarPuntos("", null, null, false)
        Repo->>Repo: devuelve cacheCompleta
        Repo-->>VM: List<PuntoRecarga>
        
        VM->>VM: _conjuntoBusqueda.value = resultado
        VM->>VM: recalcularPuntosVisibles()
        
        Note over VM: Aplicar filtros UI (todos desactivados)
        VM->>VM: aplicarFiltrosUi(base, ∅, false, false, false)
        VM->>VM: _puntosVisibles.value = resultado
        
        VM-->>Fragment: LiveData emite Success + puntosVisibles
        
        Fragment->>Fragment: ocultar ProgressBar
        Fragment->>Adapter: submitList(puntos)
        Adapter->>RecyclerView: notifyDataSetChanged()
        RecyclerView->>RecyclerView: mostrar lista de puntos
    end
```

### Estados de UI

```mermaid
stateDiagram-v2
    [*] --> Inicial
    Inicial --> Loading: refreshPuntos()
    Loading --> Success: Datos recibidos
    Loading --> Error: Fallo de red
    Loading --> SinConexion: No hay internet
    
    Success --> Loading: Pull-to-refresh
    Error --> Loading: Reintentar
    SinConexion --> Loading: Conectado + Reintentar
    
    Success --> Success: Búsqueda/Filtros
    
    note right of Success
        Lista mostrada
        Búsquedas y filtros
        no cambian el estado
    end note
```

---

## 🔍 4. Búsqueda por Texto

Cuando el usuario escribe en el `SearchView`:

```mermaid
sequenceDiagram
    participant User
    participant SearchView
    participant Activity as MainActivity
    participant VM as PuntosViewModel
    participant Repo as PuntosRepository
    participant Room as PuntosDao
    participant Fragment as ListaPuntosFragment
    participant Adapter

    User->>SearchView: escribe "Gijón"
    SearchView->>Activity: onQueryTextChange("Gijón")
    
    Note over Activity: Evitar loops programáticos
    alt colapsoProgramatico == true
        Activity->>Activity: return (ignorar)
    else Usuario real
        Activity->>VM: actualizarBusqueda("Gijón")
        
        VM->>VM: normalizar texto ("Gijón" trimmed)
        alt Texto igual al anterior
            VM->>VM: return (sin cambios)
        else Texto nuevo
            VM->>VM: _searchQuery.value = "Gijón"
            VM->>VM: preferencias.setQueryBusqueda("Gijón")
            
            Note over VM: Cancelar búsqueda anterior
            VM->>VM: jobBusqueda?.cancel()
            
            VM->>VM: relanzarBusqueda()
            Note over VM: Coroutine en Dispatchers.IO
            
            VM->>Repo: buscarPuntos("Gijón", null, null, false)
            
            Repo->>Room: buscarIdsLibre("%Gijón%")
            Note over Room: SELECT id WHERE title LIKE<br/>OR addressLine1 LIKE<br/>OR town LIKE
            Room-->>Repo: Set<Int> ids coincidentes
            
            Repo->>Repo: mapear IDs a PuntoRecarga (cache)
            Repo->>Repo: ordenarParaMostrar(resultado)
            Repo-->>VM: List<PuntoRecarga> filtrada
            
            VM->>VM: _conjuntoBusqueda.value = resultado
            
            Note over VM: Recalcular con filtros UI activos
            VM->>VM: recalcularPuntosVisibles()
            VM->>VM: aplicarFiltrosUi(resultado, ...)
            VM->>VM: _puntosVisibles.value = filtrado
            
            VM-->>Fragment: LiveData emite nueva lista
            Fragment->>Adapter: submitList(nuevaLista)
            Adapter->>Adapter: DiffUtil calcula cambios
            Adapter->>User: Lista actualizada (animación)
        end
    end
```

---

## 🎛️ 5. Aplicar Filtros UI

Cuando el usuario abre el BottomSheet de "Filtros" y activa opciones:

```mermaid
sequenceDiagram
    participant User
    participant Fragment as ListaPuntosFragment
    participant BottomSheet as FiltrosBottomSheet
    participant VM as PuntosViewModel
    participant Adapter

    User->>Fragment: clic en chip "Filtros"
    Fragment->>BottomSheet: show()
    BottomSheet->>BottomSheet: leer valores actuales del VM
    BottomSheet->>User: muestra switches
    
    User->>BottomSheet: activa "Solo operativos"
    BottomSheet->>VM: setFiltroSoloOperativos(true)
    
    VM->>VM: _filtroSoloOperativos.value = true
    VM->>VM: preferencias.setSoloOperativos(true)
    
    Note over VM: NO relanza búsqueda, solo recalcula
    VM->>VM: jobRecalculo?.cancel()
    VM->>VM: recalcularPuntosVisibles()
    
    Note over VM: Obtener conjunto base (sin cambios)
    VM->>VM: base = _conjuntoBusqueda.value
    
    Note over VM: Aplicar filtros en Dispatchers.Default
    VM->>VM: aplicarFiltrosUi(base, ..., soloOperativos=true)
    
    Note over VM: Filtrar por statusType
    loop cada punto en base
        alt isOperational == true OR id in [50,75]
            VM->>VM: incluir punto
        else
            VM->>VM: descartar punto
        end
    end
    
    VM->>VM: _puntosVisibles.value = resultado filtrado
    VM-->>Fragment: LiveData emite lista reducida
    
    Fragment->>Adapter: submitList(listaFiltrada)
    Adapter->>User: animación de remoción
    
    Fragment->>Fragment: actualizar chip contador
    Fragment->>User: "Filtros (1)"
```

### Pipeline de Filtros

```mermaid
graph LR
    A[Conjunto de búsqueda] --> B{Tipos de conector}
    B -->|seleccionados| C[Filtrar conexiones]
    B -->|vacío| D[Sin filtrar]
    
    C --> E{Carga rápida}
    D --> E
    E -->|activo| F[Filtrar ≥50kW]
    E -->|inactivo| G[Sin filtrar]
    
    F --> H{Solo operativos}
    G --> H
    H -->|activo| I[Filtrar statusType]
    H -->|inactivo| J[Sin filtrar]
    
    I --> K{Solo favoritos}
    J --> K
    K -->|activo| L[Filtrar isFavorite]
    K -->|inactivo| M[Sin filtrar]
    
    L --> N[puntosVisibles]
    M --> N
    
    style A fill:#e3f2fd
    style N fill:#c8e6c9
```

---

## 🗺️ 6. Navegación al Mapa

Cuando el usuario pulsa el FAB para ir al mapa:

```mermaid
sequenceDiagram
    participant User
    participant Fragment as ListaPuntosFragment
    participant NavController
    participant MapaFragment as MapaPuntosFragment
    participant VM as PuntosViewModel
    participant GoogleMap
    participant Location as FusedLocationProvider

    User->>Fragment: clic en FAB
    Fragment->>NavController: navigate(R.id.action_lista_to_mapa)
    NavController->>MapaFragment: onCreateView()
    
    MapaFragment->>MapaFragment: viewBinding = inflate()
    MapaFragment->>MapaFragment: onViewCreated()
    
    Note over MapaFragment: Obtener mismo ViewModel
    MapaFragment->>VM: ViewModelProvider(requireActivity())
    VM-->>MapaFragment: puntosViewModel (misma instancia)
    
    Note over MapaFragment: Inicializar Google Maps
    MapaFragment->>GoogleMap: getMapAsync()
    
    par Observar LiveData
        MapaFragment->>VM: puntosVisibles.observe()
        VM-->>MapaFragment: Lista actual (ya filtrada)
    and Pedir ubicación
        MapaFragment->>Location: getCurrentLocation()
    end
    
    Note over GoogleMap: Callback cuando mapa listo
    GoogleMap-->>MapaFragment: onMapReady(googleMap)
    
    MapaFragment->>GoogleMap: configurar UI settings
    MapaFragment->>GoogleMap: setMapType(NORMAL)
    
    alt Hay cámara guardada en DataStore
        MapaFragment->>VM: camaraMapaGuardada()
        VM-->>MapaFragment: (lat, lng, zoom)
        MapaFragment->>GoogleMap: moveCamera(posición guardada)
    else Primera vez
        MapaFragment->>GoogleMap: moveCamera(Asturias por defecto)
    end
    
    Note over MapaFragment: Colocar marcadores
    loop cada punto en puntosVisibles
        MapaFragment->>GoogleMap: addMarker(position, title, tag=puntoId)
    end
    
    Note over Location: Callback de ubicación
    Location-->>MapaFragment: lastLocation
    MapaFragment->>VM: actualizarUbicacionUsuario(location)
    
    alt Ordenar por cercanía activo
        VM->>VM: relanzarBusqueda() con ubicación
        VM-->>MapaFragment: nueva lista ordenada
        MapaFragment->>MapaFragment: redibujar marcadores
    end
    
    MapaFragment->>GoogleMap: agregar marcador azul (usuario)
    
    User->>GoogleMap: clic en marcador
    GoogleMap->>MapaFragment: onMarkerClick(marker)
    MapaFragment->>MapaFragment: puntoId = marker.tag
    MapaFragment->>NavController: navigate(R.id.detalle, args=puntoId)
```

---

## 📄 7. Ver Detalle de un Punto

Cuando el usuario selecciona un punto:

```mermaid
sequenceDiagram
    participant User
    participant Fragment as ListaPuntosFragment
    participant NavController
    participant DetalleFragment as DetallePuntoFragment
    participant DetalleVM as DetallePuntoViewModel
    participant Repo as PuntosRepository
    participant Coil as ImageLoader

    User->>Fragment: clic en item RecyclerView
    Fragment->>Fragment: onPuntoClick(puntoId)
    Fragment->>NavController: navigate(R.id.detalle, Bundle(id))
    
    NavController->>DetalleFragment: onCreateView()
    DetalleFragment->>DetalleFragment: puntoId = arguments.getInt("puntoId")
    
    DetalleFragment->>DetalleVM: ViewModelProvider.get()
    Note over DetalleVM: Constructor recibe Repo
    DetalleVM->>DetalleVM: init
    DetalleVM->>DetalleVM: _puntoId = MutableLiveData<Int>()
    
    Note over DetalleVM: Crear flujo reactivo
    DetalleVM->>DetalleVM: punto = _puntoId.switchMap { id ->
    DetalleVM->>Repo: observarPuntoPorId(id).asLiveData()
    Repo-->>DetalleVM: Flow<PuntoRecarga?>
    DetalleVM->>DetalleVM: }
    
    DetalleFragment->>DetalleVM: seleccionar(puntoId)
    DetalleVM->>DetalleVM: _puntoId.value = puntoId
    
    Note over DetalleVM: switchMap dispara transformación
    DetalleVM->>Repo: observarPuntoPorId(puntoId)
    Repo->>Repo: _cacheCompleta.map { lista ->
    Repo->>Repo:   lista.firstOrNull { it.id == puntoId }
    Repo->>Repo: }
    Repo-->>DetalleVM: Flow emite PuntoRecarga
    
    DetalleVM-->>DetalleFragment: LiveData emite punto
    
    DetalleFragment->>DetalleFragment: punto.observe { p ->
    
    Note over DetalleFragment: Mostrar datos
    DetalleFragment->>DetalleFragment: binding.tvTitle.text = p.title
    DetalleFragment->>DetalleFragment: binding.tvAddress.text = p.address
    DetalleFragment->>DetalleFragment: binding.tvTown.text = p.town
    DetalleFragment->>DetalleFragment: binding.tvOperator.text = p.operator
    
    Note over DetalleFragment: Cargar imagen
    alt Hay fullImageUrl
        DetalleFragment->>Coil: load(p.fullImageUrl)
        Coil-->>DetalleFragment: imagen cargada
    else Sin imagen
        DetalleFragment->>DetalleFragment: placeholder
    end
    
    Note over DetalleFragment: Mostrar conectores
    loop cada conector en p.connections
        DetalleFragment->>DetalleFragment: inflar view_connector_cell
        DetalleFragment->>DetalleFragment: tvType = conector.type
        DetalleFragment->>DetalleFragment: tvPower = conector.powerKw
        DetalleFragment->>DetalleFragment: iconoTipo(conector.id)
    end
    
    Note over DetalleFragment: Botón favorito
    DetalleFragment->>DetalleFragment: btnFav.isChecked = p.isFavorite
    
    User->>DetalleFragment: clic en estrella
    DetalleFragment->>DetalleVM: toggleFavorito(puntoId, currentStatus)
    DetalleVM->>Repo: toggleFavorite(puntoId, !currentStatus)
    
    Repo->>Repo: preferencias.setFavorito(id, nuevoEstado)
    Repo->>Repo: _cacheCompleta.value = reordenar(...)
    
    Note over Repo: StateFlow emite cambio
    Repo-->>DetalleVM: Flow emite punto actualizado
    DetalleVM-->>DetalleFragment: LiveData emite p.copy(isFavorite=nuevo)
    
    DetalleFragment->>DetalleFragment: btnFav.isChecked = nuevo
    DetalleFragment->>User: animación de estrella
```

---

## 🔄 8. Flujo Completo: Búsqueda + Filtros + Favorito

Caso de uso completo:

```mermaid
graph TD
    Start([Usuario abre app]) --> Init[CidraElectricApp.onCreate]
    Init --> MainActivity[MainActivity.onCreate]
    MainActivity --> Lista[ListaPuntosFragment]
    Lista --> Refresh[refreshPuntos]
    
    Refresh --> CheckNet{¿Hay red?}
    CheckNet -->|No| ErrorNet[Mostrar error sin conexión]
    CheckNet -->|Sí| LoadAPI[Llamar API OpenChargeMap]
    
    LoadAPI --> FilterAsturias[Filtrar solo Asturias]
    FilterAsturias --> CombineFav[Combinar con favoritos DataStore]
    CombineFav --> SaveRoom[Guardar en Room cache]
    SaveRoom --> UpdateCache[Actualizar cache en memoria]
    
    UpdateCache --> InitSearch[Búsqueda inicial query='']
    InitSearch --> ApplyFilters[Aplicar filtros UI]
    ApplyFilters --> ShowList[Mostrar lista en RecyclerView]
    
    ShowList --> UserAction{Acción del usuario}
    
    UserAction -->|Escribe búsqueda| Search[actualizarBusqueda]
    Search --> RoomQuery[Consultar Room con LIKE]
    RoomQuery --> ApplyFilters
    
    UserAction -->|Abre filtros| OpenBS[FiltrosBottomSheet]
    OpenBS --> ToggleFilter[Cambiar switch]
    ToggleFilter --> Recalc[recalcularPuntosVisibles]
    Recalc --> ApplyFilters
    
    UserAction -->|Clic en punto| NavDetalle[Navegar a detalle]
    NavDetalle --> CreateDetalleVM[DetallePuntoViewModel]
    CreateDetalleVM --> ObserveFlow[Observar Flow por ID]
    ObserveFlow --> ShowDetalle[Mostrar DetallePuntoFragment]
    
    ShowDetalle --> UserDetalle{Acción en detalle}
    UserDetalle -->|Clic favorito| ToggleFav[toggleFavorite]
    ToggleFav --> SaveDataStore[Guardar en DataStore]
    SaveDataStore --> ReorderCache[Reordenar cache]
    ReorderCache --> EmitFlow[Flow emite cambio]
    EmitFlow --> UpdateUI[UI se actualiza reactiva]
    
    UserDetalle -->|Volver| BackToList[Volver a lista]
    BackToList --> ShowList
    
    UserAction -->|Ir a mapa| NavMapa[Navegar a mapa]
    NavMapa --> InitMap[MapaPuntosFragment]
    InitMap --> LoadMap[Google Maps getMapAsync]
    LoadMap --> PlaceMarkers[Colocar marcadores]
    PlaceMarkers --> GetLocation[Pedir ubicación GPS]
    GetLocation --> UpdateLocation[actualizarUbicacionUsuario]
    UpdateLocation --> ShowMap[Mostrar mapa]
    
    ShowMap --> UserMap{Acción en mapa}
    UserMap -->|Clic marcador| NavDetalle
    UserMap -->|Volver| BackToList
    
    style Start fill:#e1f5ff
    style ShowList fill:#c8e6c9
    style ShowDetalle fill:#c8e6c9
    style ShowMap fill:#c8e6c9
    style ErrorNet fill:#ffcdd2
```

---

## 📊 Resumen de Flujos de Datos

### Dirección de Datos (Arquitectura MVVM)

```
┌─────────────────────────────────────────────────┐
│                  UI Layer                       │
│  Fragment observa LiveData (read-only)         │
│  Fragment llama métodos del ViewModel (write)  │
└─────────────┬─────────────────────────▲─────────┘
              │ llamadas               │ LiveData
              │                        │
┌─────────────▼────────────────────────┴─────────┐
│                ViewModel Layer                  │
│  Expone LiveData<T> (immutable)                │
│  Llama métodos del Repository                 │
│  Aplica lógica de presentación (filtros UI)   │
└─────────────┬─────────────────────────▲────────┘
              │ suspend fun            │ Flow/return
              │                        │
┌─────────────▼────────────────────────┴─────────┐
│              Repository Layer                   │
│  Coordina Room + Retrofit + DataStore         │
│  Expone Flow<T> para datos reactivos          │
│  Maneja cache en memoria (StateFlow)          │
└─────────────┬─────────────────────────▲────────┘
              │                        │
       ┌──────┴────┐           ┌──────┴──────┐
       │   Room    │           │  Retrofit   │
       │  (Local)  │           │  (Remote)   │
       └───────────┘           └─────────────┘
```

### Jerarquía de Búsqueda vs Filtrado

```
┌──────────────────────────────────────────────────────┐
│             BÚSQUEDA (Repository)                    │
│  - Modifica el "conjunto de datos base"             │
│  - Se ejecuta en Room (I/O)                         │
│  - Dimensiones:                                      │
│    • Texto libre (SearchView)                       │
│    • Ciudad (selector)                              │
│    • Proximidad (GPS + ordenación)                  │
└──────────────────┬───────────────────────────────────┘
                   │ Resultado: _conjuntoBusqueda
                   ▼
┌──────────────────────────────────────────────────────┐
│            FILTRADO (ViewModel)                      │
│  - Refina el conjunto base sin tocarlo              │
│  - Se ejecuta en memoria (CPU)                      │
│  - Dimensiones:                                      │
│    • Tipos de conector                              │
│    • Carga rápida (≥50kW)                           │
│    • Solo operativos                                │
│    • Solo favoritos                                 │
└──────────────────┬───────────────────────────────────┘
                   │ Resultado: _puntosVisibles
                   ▼
            ┌──────────────┐
            │   UI muestra │
            └──────────────┘
```

---

## 🎯 Puntos Clave

1. **Inicialización lazy**: Room y Retrofit se crean solo una vez en `CidraElectricApp`

2. **ViewModel compartido**: `PuntosViewModel` sobrevive a rotaciones y se comparte entre Lista/Mapa

3. **Búsqueda ≠ Filtrado**: 
   - Búsqueda cambia el dataset (Room query)
   - Filtrado refina en memoria (sin I/O)

4. **Persistencia multicapa**:
   - Room: cache offline (búsquedas sin red)
   - DataStore: preferencias + favoritos
   - StateFlow: cache en memoria (mientras vive el proceso)

5. **Flujo reactivo**: El detalle usa `Flow` + `switchMap` para mantenerse sincronizado con la cache cuando cambia un favorito

6. **Optimización de red**: `NetworkMonitor` evita timeouts cuando no hay conexión

7. **Restauración de estado**: Al recrearse tras process death, `PuntosViewModel.init` restaura filtros desde DataStore

---

## 🔗 Archivos Relacionados

- **Diagrama de Arquitectura**: `docs/diagrama-arquitectura.drawio`
- **Decisiones Técnicas**: `docs/DECISIONES.md`
- **Librerías Utilizadas**: `docs/LIBRERIAS.md`
- **Memoria del Proyecto**: `docs/MEMORIA.md`
