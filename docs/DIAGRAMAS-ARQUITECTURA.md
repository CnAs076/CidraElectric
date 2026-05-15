# 🏗️ Diagramas de Arquitectura - CidraElectric

## 📐 Arquitectura General (MVVM)

```
┌─────────────────────────────────────────────────────────────┐
│                         UI LAYER                            │
│                                                             │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐    │
│  │  MainActivity │  │ ListaPuntos  │  │  MapaPuntos  │    │
│  │              │  │   Fragment   │  │   Fragment   │    │
│  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘    │
│         │                 │                  │             │
│         └─────────────────┼──────────────────┘             │
│                           │ observa                        │
│                           ▼                                │
│                  ┌─────────────────┐                       │
│                  │ PuntosViewModel │                       │
│                  └────────┬────────┘                       │
└───────────────────────────┼────────────────────────────────┘
                            │ consulta
                            ▼
┌─────────────────────────────────────────────────────────────┐
│                       DATA LAYER                            │
│                                                             │
│                  ┌─────────────────┐                       │
│                  │ PuntosRepository│                       │
│                  │ (Single Source  │                       │
│                  │   of Truth)     │                       │
│                  └────┬─────┬─────┬┘                       │
│                       │     │     │                        │
│         ┌─────────────┘     │     └──────────────┐         │
│         ▼                   ▼                    ▼         │
│  ┌────────────┐    ┌──────────────┐    ┌──────────────┐  │
│  │  Room DB   │    │  DataStore   │    │  Retrofit    │  │
│  │ (PuntosDao)│    │(Preferencias)│    │   (API)      │  │
│  └────────────┘    └──────────────┘    └──────────────┘  │
│   - Búsqueda        - Favoritos         - Puntos de      │
│     offline         - Filtros             OpenChargeMap  │
│   - Metadatos       - Cámara mapa                        │
│                     - Tema                               │
└─────────────────────────────────────────────────────────────┘
```

---

## 🔄 Flujo de Datos Completo

### Búsqueda de Puntos

```
Usuario escribe "Oviedo" en SearchView
           │
           ▼
┌──────────────────────────────────────────────────┐
│ MainActivity.SearchView.OnQueryTextListener      │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosViewModel.actualizarBusqueda("Oviedo")    │
│   • _searchQuery.value = "Oviedo"               │
│   • preferencias.setQueryBusqueda("Oviedo")     │  ← Persiste
│   • relanzarBusqueda()                          │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosRepository.buscarPuntos(query="Oviedo")   │
│   • puntosDao.buscarIdsLibre("%Oviedo%")        │  ← Room SQL
│   • ids.mapNotNull { cacheCompleta[it] }        │  ← Cruza con caché
│   • Filtra por ciudad si hay filtro             │
│   • Ordena por cercanía si activo               │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ ViewModel: _conjuntoBusqueda = resultado        │
│           recalcularPuntosVisibles()             │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ ViewModel: aplicarFiltrosUi()                   │
│   • Filtra por tipos de conector                │
│   • Filtra por carga rápida (≥50kW)             │
│   • Filtra por solo operativos                  │
│   • Filtra por solo favoritos                   │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ ViewModel: _puntosVisibles = listaFiltrada      │
└───────────────────┬──────────────────────────────┘
                    │ LiveData emite
                    ▼
┌──────────────────────────────────────────────────┐
│ ListaPuntosFragment.observe(puntosVisibles)     │
│   • adapter.submitList(visibles)                │
│   • DiffUtil calcula cambios                    │
│   • RecyclerView anima transiciones             │
└──────────────────────────────────────────────────┘
```

---

## 🌐 Flujo de Red (Refresh)

```
Usuario hace Pull-to-Refresh
           │
           ▼
┌──────────────────────────────────────────────────┐
│ SwipeRefreshLayout.OnRefreshListener             │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosViewModel.refreshPuntos()                  │
│   1. networkMonitor.hayConexion()                │  ← Comprueba red
│      ↓ false → Error "sin_conexion"              │
│   2. _uiState = Loading                          │
└───────────────────┬──────────────────────────────┘
                    │ true
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosRepository.actualizarPuntosDesdeRed()      │
│   1. openChargeMapService.getPuntosRecarga()     │  ← API HTTP
│   2. puntos.filter(cumpleAsturiasSeguro)         │  ← Filtro geográfico
│   3. preferencias.getFavoritos()                 │  ← Lee favoritos
│   4. puntosDao.replaceAll(entidades)             │  ← Guarda en Room
│   5. enriquecer con flags y URLs                 │
│   6. _cacheCompleta.value = resultado            │  ← StateFlow
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ ViewModel: ApiResult.Success                     │
│   • _uiState = Success(data)                     │
│   • actualizarCatalogoCiudades()                 │
│   • actualizarCatalogoConectores()               │
│   • relanzarBusqueda()                           │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ Fragment: uiState.observe                        │
│   • Success → swipeRefresh.isRefreshing = false  │
│   • Error → Snackbar con mensaje                 │
└──────────────────────────────────────────────────┘
```

---

## ⭐ Flujo de Favoritos

```
Usuario toca estrella en punto ID=123
           │
           ▼
┌──────────────────────────────────────────────────┐
│ PuntosAdapter: onFavoriteToggled(punto)          │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosViewModel.toggleFavorite(123, false)       │
│   • nuevo = !currentStatus = true                │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosRepository.toggleFavorite(123, true)       │
│   1. preferencias.setFavorito(123, true)         │  ← DataStore
│   2. _cacheCompleta.value = ordenarParaMostrar() │  ← Reordena
│      (favoritos primero)                         │
└───────────────────┬──────────────────────────────┘
                    │ StateFlow emite
                    ▼
┌──────────────────────────────────────────────────┐
│ DetallePuntoViewModel: observarPuntoPorId(123)   │
│   • switchMap recibe nuevo punto con estrella    │
│   • DetallePuntoFragment actualiza UI           │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ PuntosViewModel:                                 │
│   • Actualiza _uiState.data con nuevo flag       │
│   • relanzarBusqueda() → reordena lista          │
└───────────────────┬──────────────────────────────┘
                    │
                    ▼
┌──────────────────────────────────────────────────┐
│ ListaPuntosFragment: lista reordenada            │
│   • Punto 123 sube arriba (favoritos primero)   │
│   • Estrella llena visible                       │
└──────────────────────────────────────────────────┘
```

---

## 🗺️ Navegación en Tablet (SlidingPaneLayout)

```
┌─────────────────────────────────────────────────────────────┐
│                    MODO TABLET                              │
│                                                             │
│  Layout Horizontal (≥600dp ancho):                         │
│  ┌───────────────────────┬─────────────────────────────┐   │
│  │   Lista (panel 1)     │   Detalle (panel 2)         │   │
│  │                       │                             │   │
│  │  • RecyclerView       │  • Foto                     │   │
│  │  • Chips filtros      │  • Dirección                │   │
│  │  • [Punto A]          │  • Conectores               │   │
│  │  • [Punto B]  ←click  │  • Ubicación                │   │
│  │  • [Punto C]          │                             │   │
│  └───────────────────────┴─────────────────────────────┘   │
│           ▲                         ▲                       │
│           │                         │                       │
│      childFragmentManager.commit    │                       │
│      replace(detalleContainer)      │                       │
│                                     │                       │
│  Layout Vertical (tablet girado):                          │
│  ┌─────────────────────────────────────────────────┐       │
│  │               Lista (panel 1)                   │       │
│  │                                                 │       │
│  ├─────────────────────────────────────────────────┤       │
│  │             Detalle (panel 2)                   │       │
│  │             (desliza encima)                    │       │
│  │                                                 │       │
│  │  [Botón Atrás cierra panel, no sale de app]    │       │
│  └─────────────────────────────────────────────────┘       │
│                                                             │
└─────────────────────────────────────────────────────────────┘

MODO MÓVIL (sin SlidingPane):
┌───────────────────────┐       ┌───────────────────────┐
│   Lista completa      │       │    Detalle completo   │
│                       │ click │                       │
│  • RecyclerView       │──────→│  • Foto               │
│  • Chips filtros      │       │  • Dirección          │
│  • [Punto A]          │       │  • Conectores         │
│  • [Punto B]          │       │  [Botón Atrás vuelve] │
│  • [Punto C]          │       │                       │
└───────────────────────┘       └───────────────────────┘
        │                               │
        └───── NavController ───────────┘
```

---

## 📦 Estructura de Clases por Capas

```
es.imovil.cidraelectric/
│
├── ui/                              [UI LAYER]
│   ├── MainActivity                 - Toolbar, SearchView, Navegación
│   ├── view/
│   │   ├── ListaPuntosFragment     - RecyclerView + Filtros
│   │   ├── MapaPuntosFragment      - Google Maps + Marcadores
│   │   ├── DetallePuntoFragment    - Ficha del punto
│   │   ├── FiltrosBottomSheet      - Switches de filtros
│   │   └── ConectoresBottomSheet   - Selector multi de tipos
│   ├── adapter/
│   │   ├── PuntosAdapter           - Lista con DiffUtil
│   │   └── TiposConectorAdapter    - Multi-selección conectores
│   ├── viewmodel/
│   │   ├── PuntosViewModel         - Búsquedas + Filtros
│   │   └── DetallePuntoViewModel   - switchMap reactivo
│   └── util/
│       ├── ChargingUi              - Iconos, colores, estados
│       ├── OperatorLogos           - Logos operadores
│       └── CiudadFiltroDialog      - Diálogo de municipios
│
├── data/                            [DATA LAYER]
│   ├── PuntosRepository            - Single Source of Truth
│   ├── PreferenciasUsuario         - DataStore (filtros, favoritos)
│   └── local/
│       ├── CidraDatabase           - Room singleton
│       ├── PuntosDao               - Búsqueda SQL
│       └── PuntoRecargaEntity      - Entidad Room
│
├── network/                         [NETWORK LAYER]
│   ├── WebService                  - Retrofit + Moshi
│   └── NetworkMonitor              - Detecta conectividad
│
├── model/                           [MODELS]
│   ├── PuntoRecarga                - DTO de API
│   ├── Connection                  - Conexión de carga
│   ├── AddressInfo                 - Dirección y coords
│   ├── StatusType                  - Estado operativo
│   ├── OperatorInfo                - Operador
│   ├── TipoConectorOpcion          - Item del selector
│   ├── CiudadNormalizer            - Normalización municipios
│   └── ConnectionTypeLabels        - Etiquetas de tipos
│
├── state/                           [STATES]
│   ├── AppUIState                  - Loading/Success/Error
│   └── ApiResult                   - Resultado de API
│
└── CidraElectricApp                 [APPLICATION]
    - Singleton Repository
    - Singleton PreferenciasUsuario
    - Singleton NetworkMonitor
    - Aplica tema guardado
```

---

## 🔀 Separación: Búsqueda vs Filtros

```
┌────────────────────────────────────────────────────────┐
│              BÚSQUEDA (Repository)                     │
│     Modifica el conjunto BASE de datos                │
│                                                        │
│  • Texto libre (SearchView)                           │
│    → puntosDao.buscarIdsLibre("%texto%")              │
│    → Cruza con cacheCompleta                          │
│                                                        │
│  • Ciudad (Chip "Ciudad")                             │
│    → Filtra por CiudadNormalizer.clave                │
│                                                        │
│  • Cercanía (Chip "Cerca de mí")                      │
│    → Ordena por Location.distanceBetween()            │
│                                                        │
│  Resultado → _conjuntoBusqueda                        │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│              FILTRADO (ViewModel)                      │
│     Refina el conjunto SIN tocar Repository           │
│                                                        │
│  • Tipos de conector                                  │
│    → punto.connections.any { it.id in seleccionados } │
│                                                        │
│  • Carga rápida (≥50 kW)                              │
│    → punto.connections.any { it.powerKw >= 50 }       │
│                                                        │
│  • Solo operativos                                    │
│    → punto.statusType.id in [50, 75]                  │
│                                                        │
│  • Solo favoritos                                     │
│    → punto.isFavorite == true                         │
│                                                        │
│  Resultado → _puntosVisibles                          │
└────────────────────────────────────────────────────────┘
```

---

## 🔄 Patrón switchMap (DetallePuntoViewModel)

```
┌────────────────────────────────────────────────────────┐
│  Fragment llama: detalleViewModel.seleccionar(123)    │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│  _puntoIdSeleccionado.value = 123                      │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│  switchMap { id ->                                     │
│    repository.observarPuntoPorId(id).asLiveData()      │
│  }                                                     │
│                                                        │
│  • Cancela flujo anterior (si había)                  │
│  • Inicia nuevo flujo para ID=123                     │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│  Repository._cacheCompleta (StateFlow)                 │
│    .map { lista -> lista.firstOrNull { it.id == 123 } }│
│    .distinctUntilChanged()                             │
└───────────────────┬────────────────────────────────────┘
                    │ emite PuntoRecarga
                    ▼
┌────────────────────────────────────────────────────────┐
│  puntoSeleccionado: LiveData<PuntoRecarga?>            │
└───────────────────┬────────────────────────────────────┘
                    │ Fragment observa
                    ▼
┌────────────────────────────────────────────────────────┐
│  DetallePuntoFragment.observe(puntoSeleccionado)       │
│    • Renderiza foto, dirección, conectores            │
│    • SI favorito cambia en otro sitio                 │
│      → StateFlow emite → switchMap propaga            │
│      → Fragment actualiza estrella automáticamente    │
└────────────────────────────────────────────────────────┘
```

**Ventaja**: Fragment solo observa una vez. Al cambiar ID, el ViewModel gestiona internamente el cambio de flujo.

---

## 💾 Persistencia Multi-Nivel

```
┌────────────────────────────────────────────────────────┐
│                  ROOM DATABASE                         │
│               (CidraDatabase v6)                       │
│                                                        │
│  Qué guarda:                                           │
│    • Metadatos de búsqueda offline                    │
│      (id, title, addressLine1, town, coords)          │
│                                                        │
│  Para qué:                                             │
│    • Búsqueda LIKE sin red                            │
│      puntosDao.buscarIdsLibre("%oviedo%")             │
│                                                        │
│  Estrategia:                                           │
│    • fallbackToDestructiveMigration                   │
│      (caché volátil, se puede borrar)                 │
└────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────┐
│                    DATASTORE                           │
│              (PreferenciasUsuario)                     │
│                                                        │
│  Qué guarda:                                           │
│    • Favoritos (Set<Int>)                             │
│    • Filtros activos (bool, Set<Int>)                 │
│    • Última búsqueda (String)                         │
│    • Última cámara mapa (lat, lng, zoom)              │
│    • Tema (MODE_NIGHT_*)                              │
│                                                        │
│  Para qué:                                             │
│    • Sobrevivir a process death                       │
│    • Restaurar estado del usuario                     │
│                                                        │
│  Estrategia:                                           │
│    • Async por diseño (suspend functions)            │
│    • Type-safe con Preferences API                    │
│    • Transaccional (edit { })                         │
└────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────┐
│              MEMORIA (StateFlow)                       │
│        (PuntosRepository._cacheCompleta)               │
│                                                        │
│  Qué guarda:                                           │
│    • Lista COMPLETA enriquecida:                      │
│      - Puntos con conexiones, operador, fotos         │
│      - Flags isFavorite cruzados con DataStore        │
│                                                        │
│  Para qué:                                             │
│    • UI lee datos completos sin volver a Room         │
│    • DetallePuntoViewModel observa cambios reactivos  │
│                                                        │
│  Estrategia:                                           │
│    • StateFlow hot (siempre tiene valor)              │
│    • Se reconstruye en cada refreshPuntos()           │
│    • Vive mientras dure el proceso                    │
└────────────────────────────────────────────────────────┘
```

---

## 🎨 Chips de Filtros y Búsqueda

```
┌─────────────────────────────────────────────────────┐
│              CHIPS DE BÚSQUEDA                      │
│         (modifican _conjuntoBusqueda)               │
│                                                     │
│  ┌─────────┐  ┌────────────────┐                  │
│  │ Ciudad  │  │ Cerca de mí   │                   │
│  └────┬────┘  └───────┬────────┘                  │
│       │                │                           │
│       │                └─ Pide GPS, ordena         │
│       └─ Filtra por CiudadNormalizer.clave        │
│                                                     │
│  → relanzarBusqueda()                              │
└─────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────┐
│             CHIPS DE FILTRADO                       │
│        (modifican _puntosVisibles)                  │
│                                                     │
│  ┌────────────┐  ┌─────────┐                      │
│  │ Conectores │  │ Filtros │                       │
│  └─────┬──────┘  └────┬────┘                      │
│        │              │                            │
│        │              └─ Abre FiltrosBottomSheet   │
│        │                 (Rápida, Operativos,      │
│        │                  Favoritos)               │
│        └─ Abre ConectoresBottomSheet              │
│           (Multi-selección tipos)                  │
│                                                     │
│  → recalcularPuntosVisibles()                      │
└─────────────────────────────────────────────────────┘

SearchView (Toolbar):
┌─────────────────────────────────────────────────────┐
│  "Buscar punto de recarga..."                      │
│  ▶ onQueryTextChange → actualizarBusqueda()        │
│  ▶ Persiste en DataStore                           │
│  ▶ Oculto en detalle, restaurado al volver         │
└─────────────────────────────────────────────────────┘
```

---

## 🌐 NetworkMonitor - Detección de Conectividad

```
┌────────────────────────────────────────────────────────┐
│  networkMonitor.hayConexion()                          │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│  ConnectivityManager.activeNetwork                     │
│    ↓ null → return false                               │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│  NetworkCapabilities.hasCapability(INTERNET)           │
│    ↓ false → return false                              │
└───────────────────┬────────────────────────────────────┘
                    │
                    ▼
┌────────────────────────────────────────────────────────┐
│  NetworkCapabilities.hasCapability(VALIDATED)          │
│    ↓ false → return false (captive portal)             │
│    ↓ true → return true ✓                              │
└────────────────────────────────────────────────────────┘

VALIDATED descarta:
  • WiFi de hotel sin login
  • Redes corporativas con portal
  • Conexiones sin salida real a Internet

refreshPuntos():
  if (!networkMonitor.hayConexion())
    → Error "sin_conexion" inmediato
    → No espera timeout de Retrofit (30s)
```

---

## 📊 Estados de la UI (AppUIState)

```
sealed class AppUIState<out T> {

  ┌─────────────────────────────────────┐
  │  Loading                            │
  │  • SwipeRefresh.isRefreshing = true │
  │  • Texto "Cargando..."              │
  └─────────────────────────────────────┘

  ┌─────────────────────────────────────┐
  │  Success(data: List<PuntoRecarga>)  │
  │  • SwipeRefresh.isRefreshing = false│
  │  • Lista visible                    │
  │  • Mapa con marcadores              │
  └─────────────────────────────────────┘

  ┌─────────────────────────────────────┐
  │  Error(message, cause, motivo)      │
  │  • SwipeRefresh.isRefreshing = false│
  │  • Snackbar con mensaje             │
  │  • Lista vacía                      │
  │                                     │
  │  Motivo:                            │
  │    • SIN_CONEXION → "Sin Internet"  │
  │    • GENERICO → exception.message   │
  └─────────────────────────────────────┘
}
```

---

## 🎯 IDs Importantes de OpenChargeMap

### ConnectionTypeID (Tipos de Conector)
```
25   → Type 2 Socket (sin cable)
1036 → Type 2 Tethered (con cable fijo)
32   → CCS Combo Type 2 (DC)
33   → CCS Combo Type 2 (cable fijo)
2    → CHAdeMO (DC, estándar japonés)
13   → Schuko (enchufe doméstico)
27   → Tesla (Destination Charger)
30   → Tesla Supercharger
16   → CEE 3-pin
17   → CEE 5-pin
```

### StatusTypeID (Estados)
```
50 → Operativo (verde)
     • Disponible para usar

75 → En uso (azul)
     • Alguien cargando ahora

Resto → Mantenimiento/Desconocido (gris)
        • No confirmado operativo
```

### Niveles de Potencia (UI)
```
< 22 kW   → Carga lenta (gris)
            Schuko, Type 2 7kW

22-50 kW  → Carga rápida (azul)
            Type 2 22kW, 43kW

≥ 50 kW   → Carga ultra rápida (naranja/rojo)
            CCS 50-350kW, Tesla Supercharger
```

---

## 🔐 Permisos y Ubicación

```
Chip "Cerca de mí" activado
           │
           ▼
┌────────────────────────────────────────────────────────┐
│  checkSelfPermission(ACCESS_FINE_LOCATION)             │
└───────┬────────────────────────┬───────────────────────┘
        │ GRANTED                │ DENIED
        ▼                        ▼
┌───────────────────┐  ┌─────────────────────────────────┐
│ actualizarUbicacion│  │ locationPermissionLauncher.     │
│ ParaOrden()        │  │ launch(ACCESS_FINE_LOCATION)    │
└────────┬──────────┘  └──────────┬──────────────────────┘
         │                        │
         ▼                        ▼
┌───────────────────┐  ┌─────────────────────────────────┐
│ fusedClient.      │  │ Usuario acepta/rechaza          │
│ lastLocation      │  └──────────┬──────────────────────┘
│   ↓ null          │             │ Acepta
│ getCurrentLocation│             ▼
└────────┬──────────┘  ┌─────────────────────────────────┐
         │             │ Granted → actualizarUbicacion   │
         │             │ Denied → chip.isChecked = false │
         │             │          Snackbar "denegado"    │
         │             └─────────────────────────────────┘
         ▼
┌───────────────────────────────────────────────────────┐
│ viewModel.actualizarUbicacionUsuario(location)        │
│   • _ubicacionUsuario.value = location                │
│   • Si ordenarPorCercania activo → relanzarBusqueda() │
│   • Repository ordena por distanceBetween()           │
└───────────────────────────────────────────────────────┘
```

---

## 📱 Ciclo de Vida y Persistencia

```
┌────────────────────────────────────────────────────────┐
│               APERTURA DE LA APP                       │
│                                                        │
│  1. CidraElectricApp.onCreate()                       │
│     • Construye Repository, PreferenciasUsuario       │
│     • Aplica tema guardado (getTemaSincrono)          │
│                                                        │
│  2. MainActivity.onCreate()                           │
│     • Obtiene ViewModel compartido                    │
│     • Configura NavController                         │
│                                                        │
│  3. PuntosViewModel.init                              │
│     • restaurando = true                              │
│     • Carga async de DataStore:                       │
│       - Query búsqueda                                │
│       - Ciudad seleccionada                           │
│       - Ordenar por cercanía                          │
│       - Filtros (rápida, operativos, favoritos)       │
│       - Tipos de conector                             │
│     • restaurando = false                             │
│                                                        │
│  4. ListaPuntosFragment.onViewCreated()               │
│     • Si uiState != Success → refreshPuntos()         │
│                                                        │
│  5. Observadores sincronizan UI                       │
│     • busquedaTexto → restaura SearchView             │
│     • ordenarPorCercania → marca chip                 │
│     • filtroCiudad → actualiza chip Ciudad            │
└────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────┐
│               ROTACIÓN DE PANTALLA                     │
│                                                        │
│  1. Fragment destruido                                │
│     • onDestroyView() → _binding = null               │
│                                                        │
│  2. ViewModel SOBREVIVE (scope = activity)            │
│     • _puntosVisibles mantiene valor                  │
│     • _uiState mantiene Success                       │
│                                                        │
│  3. Fragment recreado                                 │
│     • onViewCreated() → observadores reinstalados     │
│     • observe(puntosVisibles) recibe último valor     │
│     • adapter.submitList() repinta lista              │
│                                                        │
│  NO se vuelve a llamar a refreshPuntos()              │
│  (uiState ya es Success)                              │
└────────────────────────────────────────────────────────┘

┌────────────────────────────────────────────────────────┐
│             PROCESS DEATH (Sistema mata app)           │
│                                                        │
│  1. Android mata proceso por baja memoria             │
│     • ViewModel destruido                             │
│     • _cacheCompleta perdida                          │
│                                                        │
│  2. Usuario vuelve a la app                           │
│     • CidraElectricApp.onCreate() reconstruye todo    │
│     • PuntosViewModel.init restaura de DataStore:     │
│       - Query: "Oviedo"                               │
│       - Ciudad: "Gijón"                               │
│       - Favoritos: [12, 45, 78]                       │
│                                                        │
│  3. Fragment lanza refreshPuntos()                    │
│     • Fetch de API                                    │
│     • Cruza favoritos de DataStore                   │
│     • Relanza búsqueda con criterios restaurados      │
│                                                        │
│  Usuario encuentra la app "como la dejó" ✓            │
└────────────────────────────────────────────────────────┘
```

---

**Este documento visual complementa el Cheat Sheet detallado. Úsalos juntos para preparar tu defensa.** 🚀
